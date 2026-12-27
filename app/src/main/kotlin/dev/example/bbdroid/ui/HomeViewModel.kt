package dev.example.bbdroid.ui

import android.app.Application
import android.content.Context
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.example.bbdroid.data.AppRepository
import dev.example.bbdroid.data.ContactEntry
import dev.example.bbdroid.data.ContactsRepository
import dev.example.bbdroid.data.LayoutBackup
import dev.example.bbdroid.data.MediaFrameRepository
import dev.example.bbdroid.data.MediaFrameState
import dev.example.bbdroid.data.QuickSettings
import dev.example.bbdroid.data.RecentFrame
import dev.example.bbdroid.data.RecentsMode
import dev.example.bbdroid.data.RecentsRepository
import dev.example.bbdroid.data.UpdateCheckResult
import dev.example.bbdroid.data.UpdateChecker
import dev.example.bbdroid.data.WidgetRepository
import dev.example.bbdroid.quickstep.QuickstepService
import rikka.shizuku.Shizuku
import kotlinx.coroutines.Dispatchers
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.AppFolder
import dev.example.bbdroid.domain.AppGridOrder
import dev.example.bbdroid.domain.AppSearch
import dev.example.bbdroid.domain.AppSortMode
import dev.example.bbdroid.domain.FrameStack
import dev.example.bbdroid.domain.GridDensity
import dev.example.bbdroid.domain.GridSlot
import dev.example.bbdroid.domain.QsTileId
import dev.example.bbdroid.ui.theme.BBAccent
import dev.example.bbdroid.ui.theme.BBShapes
import dev.example.bbdroid.ui.theme.BBTransparency
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates launcher state: app list, Active Frames, widgets, search/contacts, look options, layout backup,
 * and quick settings. All Hub/Mail/Compose/Agenda state lives in [hub].
 */
class HomeViewModel(app: Application) : AndroidViewModel(app) {

    val repository = AppRepository(app)
    val widgets = WidgetRepository.get(app)
    private val prefs = app.getSharedPreferences("home", Context.MODE_PRIVATE)

    // --- Settings open state (needed by HubController after Microsoft OAuth redirect) ---
    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()
    fun setSettingsOpen(open: Boolean) { _settingsOpen.value = open }

    // --- Hub, Mail, Compose, Outbox, Agenda ---
    val hub = HubController(app, viewModelScope, prefs, onOpenSettings = { setSettingsOpen(true) })

    /** Pinned widget frames (AppWidget ids, in order). Shown before app frames. */
    val widgetIds: StateFlow<List<Int>> = widgets.ids

    private val _editMode = MutableStateFlow(false)
    val editMode: StateFlow<Boolean> = _editMode.asStateFlow()
    fun setEditMode(on: Boolean) { _editMode.value = on; if (!on) _pickerOpen.value = false }

    private val _pickerOpen = MutableStateFlow(false)
    val pickerOpen: StateFlow<Boolean> = _pickerOpen.asStateFlow()
    fun setPickerOpen(open: Boolean) { _pickerOpen.value = open }

    /** Widget id waiting for bind permission / configuration. Lives here so it survives recreation. */
    var pendingWidgetId: Int? = null

    fun removeWidget(id: Int) = widgets.remove(id)
    fun moveWidget(id: Int, delta: Int) = widgets.move(id, delta)

    val apps: StateFlow<List<AppEntry>?> =
        repository.apps().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // --- App Grid pin/hide/folders/sort/density ---
    private val _pinnedApps = MutableStateFlow(prefs.getString(KEY_PINNED_APPS, "").orEmpty().split('\n').filter { it.isNotBlank() })
    val pinnedApps: StateFlow<List<String>> = _pinnedApps.asStateFlow()

    private val _hiddenApps = MutableStateFlow(prefs.getString(KEY_HIDDEN_APPS, "").orEmpty().split('\n').filter { it.isNotBlank() }.toSet())
    val hiddenApps: StateFlow<Set<String>> = _hiddenApps.asStateFlow()

    private val _folders = MutableStateFlow(loadFolders(prefs.getString(KEY_FOLDERS, null)))
    val folders: StateFlow<List<AppFolder>> = _folders.asStateFlow()

    private val _gridDensity = MutableStateFlow(GridDensity.fromId(prefs.getString(KEY_GRID_DENSITY, null)))
    val gridDensity: StateFlow<GridDensity> = _gridDensity.asStateFlow()
    fun setGridDensity(density: GridDensity) {
        _gridDensity.value = density
        prefs.edit { putString(KEY_GRID_DENSITY, density.id) }
    }

    private val _appSortMode = MutableStateFlow(AppSortMode.fromId(prefs.getString(KEY_APP_SORT, null)))
    val appSortMode: StateFlow<AppSortMode> = _appSortMode.asStateFlow()
    fun setAppSortMode(mode: AppSortMode) {
        _appSortMode.value = mode
        prefs.edit { putString(KEY_APP_SORT, mode.id) }
    }

    private val _launchCounts = MutableStateFlow(loadLaunchCounts(prefs.getString(KEY_LAUNCH_COUNTS, null)))

    val gridApps: StateFlow<List<AppEntry>> = combine(apps, _pinnedApps, _hiddenApps) { list, pinned, hidden ->
        AppGridOrder.apply(list.orEmpty(), pinned, hidden)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val gridSlots: StateFlow<List<GridSlot>> = combine(
        apps, _pinnedApps, _hiddenApps, _folders, combine(_appSortMode, _launchCounts, ::Pair),
    ) { list, pinned, hidden, folderList, (sort, counts) ->
        AppGridOrder.buildSlots(list.orEmpty(), pinned, hidden, folderList, sort, counts)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun createFolder(name: String, initialApp: AppEntry): AppFolder {
        val clean = name.trim().ifBlank { "Folder" }
        val folder = AppFolder(UUID.randomUUID().toString(), clean, listOf(initialApp.key))
        updateFolders { list ->
            list.map { it.copy(appKeys = it.appKeys.filterNot { k -> k == initialApp.key }) } + folder
        }
        return folder
    }

    fun addAppToFolder(folderId: String, appKey: String) {
        updateFolders { list ->
            list.map { f ->
                val cleaned = f.appKeys.filterNot { it == appKey }
                if (f.id == folderId) f.copy(appKeys = cleaned + appKey) else f.copy(appKeys = cleaned)
            }
        }
    }

    fun removeAppFromFolder(folderId: String, appKey: String) {
        updateFolders { list ->
            list.mapNotNull { f ->
                if (f.id != folderId) f
                else {
                    val next = f.appKeys.filterNot { it == appKey }
                    if (next.isEmpty()) null else f.copy(appKeys = next)
                }
            }
        }
    }

    fun renameFolder(folderId: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        updateFolders { list -> list.map { if (it.id == folderId) it.copy(name = clean) else it } }
    }

    fun deleteFolder(folderId: String) {
        updateFolders { list -> list.filterNot { it.id == folderId } }
    }

    private fun updateFolders(change: (List<AppFolder>) -> List<AppFolder>) {
        val next = change(_folders.value)
        _folders.value = next
        prefs.edit { putString(KEY_FOLDERS, serializeFolders(next)) }
    }

    // --- Hardware keyboard speed-dial shortcuts (letter A–Z -> appKey) ---
    private val _speedDial = MutableStateFlow(loadSpeedDial(prefs.getString(KEY_SPEED_DIAL, null)))
    val speedDial: StateFlow<Map<Char, String>> = _speedDial.asStateFlow()

    fun setSpeedDial(letter: Char?, appKey: String) {
        val next = _speedDial.value.toMutableMap()
        next.entries.removeAll { it.value == appKey }
        if (letter != null && letter.uppercaseChar() in 'A'..'Z') {
            next[letter.uppercaseChar()] = appKey
        }
        _speedDial.value = next
        prefs.edit { putString(KEY_SPEED_DIAL, serializeSpeedDial(next)) }
    }

    fun speedDialLetterFor(appKey: String): Char? =
        _speedDial.value.entries.firstOrNull { it.value == appKey }?.key

    fun appForSpeedDial(letter: Char): AppEntry? {
        val key = _speedDial.value[letter.uppercaseChar()] ?: return null
        return apps.value.orEmpty().firstOrNull { it.key == key }
    }

    // --- Pinned Active Frames & Now Playing Media Frame ---
    val mediaFrames = MediaFrameRepository(app)
    val mediaFrame: StateFlow<MediaFrameState?> = mediaFrames.state

    private val _pinnedFrames = MutableStateFlow(
        prefs.getString(KEY_PINNED_FRAMES, "").orEmpty().split('\n').filter { it.isNotBlank() }.toSet(),
    )
    val pinnedFrames: StateFlow<Set<String>> = _pinnedFrames.asStateFlow()

    fun togglePinFrame(packageName: String) {
        _pinnedFrames.update { set ->
            val next = if (packageName in set) set - packageName else set + packageName
            prefs.edit { putString(KEY_PINNED_FRAMES, next.joinToString("\n")) }
            next
        }
    }

    fun togglePinApp(app: AppEntry) {
        _pinnedApps.update { list ->
            val next = if (app.key in list) list.filterNot { it == app.key } else listOf(app.key) + list
            prefs.edit { putString(KEY_PINNED_APPS, next.joinToString("\n")) }
            next
        }
    }

    fun hideApp(app: AppEntry) {
        _hiddenApps.update { set ->
            val next = set + app.key
            prefs.edit { putString(KEY_HIDDEN_APPS, next.joinToString("\n")) }
            next
        }
    }

    fun unhideApp(key: String) {
        _hiddenApps.update { set ->
            val next = set - key
            prefs.edit { putString(KEY_HIDDEN_APPS, next.joinToString("\n")) }
            next
        }
    }

    fun unhideAllApps() {
        _hiddenApps.value = emptySet()
        prefs.edit { putString(KEY_HIDDEN_APPS, "") }
    }

    private val frameStack = MutableStateFlow(
        FrameStack(prefs.getString(KEY_FRAMES, "").orEmpty().split('\n').filter { it.isNotBlank() }),
    )

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val results: StateFlow<List<AppEntry>> = combine(apps, _query) { list, q ->
        AppSearch.filter(list.orEmpty(), q)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // --- Multi-tier Recents / TaskSnapshot live app previews (priv-app, Shizuku no-root, UsageStats, or launcher-only) ---
    val recents = RecentsRepository(app)
    private val _recentsMode = MutableStateFlow(recents.mode())
    val recentsMode: StateFlow<RecentsMode> = _recentsMode.asStateFlow()
    private val _shizukuRunning = MutableStateFlow(recents.isShizukuRunning())
    val shizukuRunning: StateFlow<Boolean> = _shizukuRunning.asStateFlow()
    private val _usagePackages = MutableStateFlow<List<String>>(emptyList())
    private val _recentFrames = MutableStateFlow<List<RecentFrame>>(emptyList())
    val recentFrames: StateFlow<List<RecentFrame>> = _recentFrames.asStateFlow()
    private var recentsJob: Job? = null

    val hasLivePreviews: Boolean
        get() = _recentsMode.value == RecentsMode.PRIV_APP || _recentsMode.value == RecentsMode.SHIZUKU

    /** Frames resolved against installed apps (merges UsageStats recent packages when no-root Usage access is on). */
    val frames: StateFlow<List<AppEntry>> = combine(apps, frameStack, _usagePackages, _recentsMode) { list, stack, usagePkgs, mode ->
        val entries = list.orEmpty()
        val byKey = entries.associateBy { it.key }
        val launcherFrames = stack.keys.mapNotNull { byKey[it] }
        if (mode == RecentsMode.USAGE_STATS && usagePkgs.isNotEmpty()) {
            val firstByPkg = entries.groupBy { it.packageName }.mapValues { it.value.first() }
            val seen = mutableSetOf<String>()
            val merged = mutableListOf<AppEntry>()
            for (pkg in usagePkgs) {
                val entry = firstByPkg[pkg] ?: continue
                if (seen.add(entry.packageName)) merged += entry
            }
            for (entry in launcherFrames) {
                if (seen.add(entry.packageName)) merged += entry
            }
            merged.take(FrameStack.MAX_FRAMES)
        } else {
            launcherFrames
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { _, _ ->
        refreshRecents()
    }
    private val shizukuBinderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshRecents()
    }
    private val shizukuBinderDeadListener = Shizuku.OnBinderDeadListener {
        refreshRecents()
    }

    init {
        runCatching {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.addBinderReceivedListenerSticky(shizukuBinderReceivedListener)
            Shizuku.addBinderDeadListener(shizukuBinderDeadListener)
        }
    }

    fun requestShizuku() = recents.requestShizukuPermission()

    fun refreshRecents() {
        val running = recents.isShizukuRunning()
        val mode = recents.mode()
        _shizukuRunning.value = running
        _recentsMode.value = mode
        recentsJob?.cancel()
        when (mode) {
            RecentsMode.PRIV_APP, RecentsMode.SHIZUKU -> {
                recentsJob = viewModelScope.launch { _recentFrames.value = recents.load() }
            }
            RecentsMode.USAGE_STATS -> {
                _recentFrames.value = emptyList()
                recentsJob = viewModelScope.launch {
                    val launchable = apps.filterNotNull().first().map { it.packageName }.toSet() // cold start: not loaded yet
                    _usagePackages.value = recents.loadUsagePackages(launchable)
                }
            }
            RecentsMode.LAUNCHER_ONLY -> {
                _recentFrames.value = emptyList()
                _usagePackages.value = emptyList()
            }
        }
    }

    fun openRecent(frame: RecentFrame, options: Bundle? = null): Boolean = recents.openTask(frame, options)

    fun closeRecent(frame: RecentFrame) {
        _recentFrames.update { list -> list.filterNot { it.taskId == frame.taskId } }
        viewModelScope.launch(Dispatchers.IO) { recents.removeTask(frame.taskId) }
    }

    fun closeAllFrames() {
        val pinned = _pinnedFrames.value
        val currentRecents = _recentFrames.value.filterNot { it.packageName in pinned }
        _recentFrames.update { list -> list.filter { it.packageName in pinned } }
        if (currentRecents.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                currentRecents.forEach { recents.removeTask(it.taskId) }
            }
        }
        val toClose = frames.value.filterNot { it.packageName in pinned }
        toClose.forEach { recents.dismissUsagePackage(it.packageName) }
        _usagePackages.update { list -> list.filter { it in pinned } }
        val keepKeys = frames.value.filter { it.packageName in pinned }.map { it.key }
        updateFrames { FrameStack(keepKeys) }
    }

    /** Known synchronously at start (from saved state) so Home can open on the right page. */
    val startsWithFrames: Boolean =
        frameStack.value.keys.isNotEmpty() ||
            widgets.ids.value.isNotEmpty() ||
            _recentsMode.value != RecentsMode.LAUNCHER_ONLY

    fun setQuery(q: String) { _query.value = q }

    // --- Search: contacts ---
    val contacts = ContactsRepository(app)
    private val _contactsAccess = MutableStateFlow(contacts.hasAccess())
    val contactsAccess: StateFlow<Boolean> = _contactsAccess.asStateFlow()
    fun refreshContactsAccess() { _contactsAccess.value = contacts.hasAccess() }

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val contactResults: StateFlow<List<ContactEntry>> = combine(_query, _contactsAccess) { q, ok -> q to ok }
        .debounce(120)
        .mapLatest { (q, ok) -> if (ok) contacts.search(q) else emptyList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // --- Look (BB10 theme options) ---
    private val _monoIcons = MutableStateFlow(prefs.getBoolean(KEY_MONO_ICONS, false))
    val monoIcons: StateFlow<Boolean> = _monoIcons.asStateFlow()
    fun setMonoIcons(on: Boolean) { _monoIcons.value = on; prefs.edit { putBoolean(KEY_MONO_ICONS, on) } }

    // --- Custom imported icons (per-app image or .zip icon pack) ---
    private val _customIconKeys = MutableStateFlow(repository.customIcons.keys())
    val customIconKeys: StateFlow<Set<String>> = _customIconKeys.asStateFlow()
    private val _iconRevision = MutableStateFlow(0)
    val iconRevision: StateFlow<Int> = _iconRevision.asStateFlow()

    fun importAppIcon(app: AppEntry, uri: Uri, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                repository.customIcons.importFromUri(app.key, uri)
            }
            if (ok) {
                repository.evictApp(app.key)
                _customIconKeys.value = repository.customIcons.keys()
                _iconRevision.update { it + 1 }
            }
            onDone(ok)
        }
    }

    fun resetAppIcon(appKey: String) {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                repository.customIcons.remove(appKey)
            }
            repository.evictApp(appKey)
            _customIconKeys.value = repository.customIcons.keys()
            _iconRevision.update { it + 1 }
        }
    }

    fun resetAllCustomIcons() {
        viewModelScope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                repository.customIcons.clearAll()
            }
            repository.evictAllIcons()
            _customIconKeys.value = repository.customIcons.keys()
            _iconRevision.update { it + 1 }
        }
    }

    fun importIconPackZip(uri: Uri) {
        viewModelScope.launch {
            val count = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                repository.customIcons.importFromZip(uri, apps.value.orEmpty())
            }
            if (count > 0) {
                repository.evictAllIcons()
                _customIconKeys.value = repository.customIcons.keys()
                _iconRevision.update { it + 1 }
            }
            backupMessage.value = when (count) {
                0 -> "No matching icons found in ZIP"
                1 -> "Imported 1 custom icon"
                else -> "Imported $count custom icons"
            }
        }
    }

    private val _wallpaper = MutableStateFlow(prefs.getBoolean(KEY_WALLPAPER, true))
    /** Show the system wallpaper behind Home, Active Frames, and the Hub. */
    val wallpaper: StateFlow<Boolean> = _wallpaper.asStateFlow()
    fun setWallpaper(on: Boolean) { _wallpaper.value = on; prefs.edit { putBoolean(KEY_WALLPAPER, on) } }

    // Per-surface transparency (0f = solid, 1f = fully transparent) when wallpaper is enabled.
    private val _launcherTransparency = MutableStateFlow(
        BBTransparency.clamp(prefs.getFloat(KEY_LAUNCHER_TRANSPARENCY, BBTransparency.DEFAULT_LAUNCHER)),
    )
    val launcherTransparency: StateFlow<Float> = _launcherTransparency.asStateFlow()
    fun setLauncherTransparency(v: Float) {
        val c = BBTransparency.clamp(v)
        _launcherTransparency.value = c
        prefs.edit { putFloat(KEY_LAUNCHER_TRANSPARENCY, c) }
    }

    private val _framesTransparency = MutableStateFlow(
        BBTransparency.clamp(prefs.getFloat(KEY_FRAMES_TRANSPARENCY, BBTransparency.DEFAULT_FRAMES)),
    )
    val framesTransparency: StateFlow<Float> = _framesTransparency.asStateFlow()
    fun setFramesTransparency(v: Float) {
        val c = BBTransparency.clamp(v)
        _framesTransparency.value = c
        prefs.edit { putFloat(KEY_FRAMES_TRANSPARENCY, c) }
    }

    private val _hubTransparency = MutableStateFlow(
        BBTransparency.clamp(prefs.getFloat(KEY_HUB_TRANSPARENCY, BBTransparency.DEFAULT_HUB)),
    )
    val hubTransparency: StateFlow<Float> = _hubTransparency.asStateFlow()
    fun setHubTransparency(v: Float) {
        val c = BBTransparency.clamp(v)
        _hubTransparency.value = c
        prefs.edit { putFloat(KEY_HUB_TRANSPARENCY, c) }
    }

    fun applyTransparencyPreset(preset: BBTransparency.Preset) {
        setLauncherTransparency(preset.launcher)
        setFramesTransparency(preset.frames)
        setHubTransparency(preset.hub)
    }

    // Corner style (Settings > Look > Corners): frame radius in dp drives every adjustable shape.
    private val _cornerRadius = MutableStateFlow(prefs.getFloat(KEY_CORNER_RADIUS, BBShapes.DEFAULT_RADIUS))
    val cornerRadius: StateFlow<Float> = _cornerRadius.asStateFlow()
    fun setCornerRadius(dp: Float) {
        val v = Math.round(dp).toFloat().coerceIn(BBShapes.MIN_RADIUS, BBShapes.MAX_RADIUS) // whole dp
        _cornerRadius.value = v; prefs.edit { putFloat(KEY_CORNER_RADIUS, v) }
    }

    private val _shadows = MutableStateFlow(prefs.getBoolean(KEY_SHADOWS, true))
    val shadows: StateFlow<Boolean> = _shadows.asStateFlow()
    fun setShadows(on: Boolean) { _shadows.value = on; prefs.edit { putBoolean(KEY_SHADOWS, on) } }

    // Optional Android-style behavior: swiping up while already on Active Frames opens the App Grid.
    private val _swipeUpToApps = MutableStateFlow(prefs.getBoolean(KEY_SWIPE_UP_TO_APPS, false))
    val swipeUpToApps: StateFlow<Boolean> = _swipeUpToApps.asStateFlow()
    fun setSwipeUpToApps(on: Boolean) { _swipeUpToApps.value = on; prefs.edit { putBoolean(KEY_SWIPE_UP_TO_APPS, on) } }

    // System-wide Peek gesture from inside other apps (QuickstepService).
    private val _systemPeek = MutableStateFlow(prefs.getBoolean(QuickstepService.KEY_SYSTEM_PEEK, true))
    val systemPeek: StateFlow<Boolean> = _systemPeek.asStateFlow()
    fun setSystemPeek(on: Boolean) {
        _systemPeek.value = on
        prefs.edit { putBoolean(QuickstepService.KEY_SYSTEM_PEEK, on) }
    }

    // Accent colour & optional Android 12+ cross-window backdrop blur.
    private val _accentId = MutableStateFlow(prefs.getString(KEY_ACCENT, BBAccent.CYAN.id) ?: BBAccent.CYAN.id)
    val accentId: StateFlow<String> = _accentId.asStateFlow()
    fun setAccent(accent: BBAccent) {
        _accentId.value = accent.id
        prefs.edit { putString(KEY_ACCENT, accent.id) }
    }

    private val _blurRadius = MutableStateFlow(prefs.getInt(KEY_BLUR_RADIUS, 0))
    val blurRadius: StateFlow<Int> = _blurRadius.asStateFlow()
    fun setBlurRadius(radius: Int) {
        val c = radius.coerceIn(0, 80)
        _blurRadius.value = c
        prefs.edit { putInt(KEY_BLUR_RADIUS, c) }
    }

    // Customizable Quick Settings tiles.
    private val _qsTiles = MutableStateFlow(QsTileId.parseOrder(prefs.getString(KEY_QS_TILES, null)))
    val qsTiles: StateFlow<List<QsTileId>> = _qsTiles.asStateFlow()
    fun toggleQsTile(id: QsTileId) {
        val cur = _qsTiles.value
        val next = if (id in cur) {
            if (cur.size > 1) cur - id else cur
        } else {
            cur + id
        }
        _qsTiles.value = next
        prefs.edit { putString(KEY_QS_TILES, QsTileId.serialize(next)) }
    }

    fun moveQsTile(id: QsTileId, delta: Int) {
        val next = QsTileId.move(_qsTiles.value, id, delta)
        _qsTiles.value = next
        prefs.edit { putString(KEY_QS_TILES, QsTileId.serialize(next)) }
    }

    // On-demand GitHub Releases update check state.
    private val _updateState = MutableStateFlow<UpdateCheckResult?>(null)
    val updateState: StateFlow<UpdateCheckResult?> = _updateState.asStateFlow()
    private val _checkingUpdate = MutableStateFlow(false)
    val checkingUpdate: StateFlow<Boolean> = _checkingUpdate.asStateFlow()

    fun checkForUpdates(currentVersion: String) {
        if (_checkingUpdate.value) return
        _checkingUpdate.value = true
        viewModelScope.launch {
            _updateState.value = UpdateChecker.checkLatest(currentVersion)
            _checkingUpdate.value = false
        }
    }

    /** Short message for the user after a backup action (null = none). */
    val backupMessage = MutableStateFlow<String?>(null)
    private val backup = LayoutBackup(app, widgets)

    fun exportLayout(uri: Uri) = viewModelScope.launch {
        backupMessage.value = runCatching {
            backup.export(
                uri, frameStack.value.keys,
                mapOf(
                    KEY_MONO_ICONS to _monoIcons.value, KEY_WALLPAPER to _wallpaper.value,
                    KEY_LAUNCHER_TRANSPARENCY to _launcherTransparency.value.toDouble(),
                    KEY_FRAMES_TRANSPARENCY to _framesTransparency.value.toDouble(),
                    KEY_HUB_TRANSPARENCY to _hubTransparency.value.toDouble(),
                    KEY_CORNER_RADIUS to _cornerRadius.value.toDouble(), KEY_SHADOWS to _shadows.value,
                    KEY_SWIPE_UP_TO_APPS to _swipeUpToApps.value,
                    QuickstepService.KEY_SYSTEM_PEEK to _systemPeek.value,
                    KEY_ACCENT to _accentId.value,
                    KEY_BLUR_RADIUS to _blurRadius.value,
                    KEY_GRID_DENSITY to _gridDensity.value.id,
                    KEY_APP_SORT to _appSortMode.value.id,
                    KEY_FOLDERS to serializeFolders(_folders.value),
                    KEY_PINNED_FRAMES to _pinnedFrames.value.joinToString("\n"),
                    KEY_SPEED_DIAL to serializeSpeedDial(_speedDial.value),
                    KEY_QS_TILES to QsTileId.serialize(_qsTiles.value),
                    KEY_PINNED_APPS to _pinnedApps.value.joinToString("\n"),
                    KEY_HIDDEN_APPS to _hiddenApps.value.joinToString("\n"),
                    "hub_swipe_action" to hub.swipeAction.value.id,
                    "hub_saved_views" to hub.serializeSavedViews(),
                ),
            )
            "Layout saved"
        }.getOrElse { "Couldn't save: ${it.message}" }
    }

    fun importLayout(uri: Uri) = viewModelScope.launch {
        backupMessage.value = runCatching {
            val parsed = backup.read(uri)
            updateFrames { FrameStack(parsed.frames) }
            setMonoIcons(parsed.look.optBoolean(KEY_MONO_ICONS, _monoIcons.value))
            setWallpaper(parsed.look.optBoolean(KEY_WALLPAPER, _wallpaper.value))
            setLauncherTransparency(parsed.look.optDouble(KEY_LAUNCHER_TRANSPARENCY, _launcherTransparency.value.toDouble()).toFloat())
            setFramesTransparency(parsed.look.optDouble(KEY_FRAMES_TRANSPARENCY, _framesTransparency.value.toDouble()).toFloat())
            setHubTransparency(parsed.look.optDouble(KEY_HUB_TRANSPARENCY, _hubTransparency.value.toDouble()).toFloat())
            setCornerRadius(parsed.look.optDouble(KEY_CORNER_RADIUS, _cornerRadius.value.toDouble()).toFloat())
            setShadows(parsed.look.optBoolean(KEY_SHADOWS, _shadows.value))
            setSwipeUpToApps(parsed.look.optBoolean(KEY_SWIPE_UP_TO_APPS, _swipeUpToApps.value))
            if (parsed.look.has(QuickstepService.KEY_SYSTEM_PEEK)) {
                setSystemPeek(parsed.look.optBoolean(QuickstepService.KEY_SYSTEM_PEEK, _systemPeek.value))
            }
            if (parsed.look.has(KEY_ACCENT)) {
                setAccent(BBAccent.fromId(parsed.look.optString(KEY_ACCENT)))
            }
            if (parsed.look.has(KEY_BLUR_RADIUS)) {
                setBlurRadius(parsed.look.optInt(KEY_BLUR_RADIUS, _blurRadius.value))
            }
            if (parsed.look.has(KEY_GRID_DENSITY)) {
                setGridDensity(GridDensity.fromId(parsed.look.optString(KEY_GRID_DENSITY)))
            }
            if (parsed.look.has(KEY_APP_SORT)) {
                setAppSortMode(AppSortMode.fromId(parsed.look.optString(KEY_APP_SORT)))
            }
            if (parsed.look.has(KEY_FOLDERS)) {
                val restoredFolders = loadFolders(parsed.look.optString(KEY_FOLDERS))
                _folders.value = restoredFolders
                prefs.edit { putString(KEY_FOLDERS, serializeFolders(restoredFolders)) }
            }
            if (parsed.look.has(KEY_PINNED_FRAMES)) {
                val pf = parsed.look.optString(KEY_PINNED_FRAMES).split('\n').filter { it.isNotBlank() }.toSet()
                _pinnedFrames.value = pf
                prefs.edit { putString(KEY_PINNED_FRAMES, pf.joinToString("\n")) }
            }
            if (parsed.look.has(KEY_SPEED_DIAL)) {
                val sd = loadSpeedDial(parsed.look.optString(KEY_SPEED_DIAL))
                _speedDial.value = sd
                prefs.edit { putString(KEY_SPEED_DIAL, serializeSpeedDial(sd)) }
            }
            if (parsed.look.has(KEY_QS_TILES)) {
                val tiles = QsTileId.parseOrder(parsed.look.optString(KEY_QS_TILES))
                _qsTiles.value = tiles
                prefs.edit { putString(KEY_QS_TILES, QsTileId.serialize(tiles)) }
            }
            if (parsed.look.has("hub_swipe_action")) {
                hub.setSwipeAction(HubSwipeAction.fromId(parsed.look.optString("hub_swipe_action")))
            }
            if (parsed.look.has("hub_saved_views")) {
                hub.restoreSavedViews(parsed.look.optString("hub_saved_views"))
            }
            if (parsed.look.has(KEY_PINNED_APPS)) {
                val pinned = parsed.look.optString(KEY_PINNED_APPS).split('\n').filter { it.isNotBlank() }
                _pinnedApps.value = pinned
                prefs.edit { putString(KEY_PINNED_APPS, pinned.joinToString("\n")) }
            }
            if (parsed.look.has(KEY_HIDDEN_APPS)) {
                val hidden = parsed.look.optString(KEY_HIDDEN_APPS).split('\n').filter { it.isNotBlank() }.toSet()
                _hiddenApps.value = hidden
                prefs.edit { putString(KEY_HIDDEN_APPS, hidden.joinToString("\n")) }
            }
            val (added, skipped) = backup.restoreWidgets(parsed.widgetProviders)
            "Restored ${parsed.frames.size} frames and $added widgets" +
                if (skipped > 0) "; $skipped widgets need to be added again" else ""
        }.getOrElse { "Couldn't restore: ${it.message}" }
    }

    // --- Quick settings ---
    val quickSettings = QuickSettings(app)

    fun launch(app: AppEntry, sourceBounds: Rect? = null, options: Bundle? = null): Boolean {
        val ok = repository.launch(app, sourceBounds, options)
        if (ok) noteOpened(app)
        return ok
    }

    fun launchShortcut(app: AppEntry, shortcut: dev.example.bbdroid.data.AppShortcut): Boolean {
        val ok = repository.launchShortcut(shortcut)
        if (ok) noteOpened(app)
        return ok
    }

    private fun noteOpened(app: AppEntry) {
        updateFrames { it.opened(app.key) }
        _launchCounts.update { map ->
            val next = map + (app.key to ((map[app.key] ?: 0) + 1))
            prefs.edit { putString(KEY_LAUNCH_COUNTS, serializeLaunchCounts(next)) }
            next
        }
    }

    fun closeFrame(app: AppEntry) {
        recents.dismissUsagePackage(app.packageName)
        _usagePackages.update { list -> list.filterNot { it == app.packageName } }
        updateFrames { it.closed(app.key) }
    }

    private fun updateFrames(change: (FrameStack) -> FrameStack) {
        frameStack.update(change)
        prefs.edit { putString(KEY_FRAMES, frameStack.value.keys.joinToString("\n")) }
    }

    override fun onCleared() {
        runCatching {
            Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener)
            Shizuku.removeBinderReceivedListener(shizukuBinderReceivedListener)
            Shizuku.removeBinderDeadListener(shizukuBinderDeadListener)
        }
        quickSettings.close()
        mediaFrames.close()
    }

    private fun loadFolders(raw: String?): List<AppFolder> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id").ifBlank { continue }
                    val name = o.optString("name").ifBlank { "Folder" }
                    val keysArr = o.optJSONArray("apps") ?: continue
                    val keys = buildList {
                        for (j in 0 until keysArr.length()) {
                            keysArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                        }
                    }
                    if (keys.isNotEmpty()) add(AppFolder(id, name, keys))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeFolders(folders: List<AppFolder>): String {
        val arr = JSONArray()
        folders.forEach { f ->
            val keys = JSONArray()
            f.appKeys.forEach(keys::put)
            arr.put(JSONObject().put("id", f.id).put("name", f.name).put("apps", keys))
        }
        return arr.toString()
    }

    private fun loadLaunchCounts(raw: String?): Map<String, Int> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            buildMap {
                o.keys().forEach { k -> put(k, o.optInt(k, 0)) }
            }
        }.getOrDefault(emptyMap())
    }

    private fun serializeLaunchCounts(counts: Map<String, Int>): String {
        val o = JSONObject()
        counts.forEach { (k, v) -> o.put(k, v) }
        return o.toString()
    }

    private fun loadSpeedDial(raw: String?): Map<Char, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val o = JSONObject(raw)
            buildMap {
                o.keys().forEach { k ->
                    val ch = k.firstOrNull()?.uppercaseChar() ?: return@forEach
                    val v = o.optString(k)
                    if (ch in 'A'..'Z' && v.isNotBlank()) put(ch, v)
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun serializeSpeedDial(map: Map<Char, String>): String {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k.toString(), v) }
        return o.toString()
    }

    companion object {
        private const val KEY_FRAMES = "frames"
        private const val KEY_MONO_ICONS = "mono_icons"
        private const val KEY_WALLPAPER = "wallpaper"
        private const val KEY_LAUNCHER_TRANSPARENCY = "launcher_transparency"
        private const val KEY_FRAMES_TRANSPARENCY = "frames_transparency"
        private const val KEY_HUB_TRANSPARENCY = "hub_transparency"
        private const val KEY_CORNER_RADIUS = "corner_radius"
        private const val KEY_SHADOWS = "shadows"
        private const val KEY_SWIPE_UP_TO_APPS = "swipe_up_to_apps"
        private const val KEY_PINNED_APPS = "pinned_apps"
        private const val KEY_HIDDEN_APPS = "hidden_apps"
        private const val KEY_FOLDERS = "folders"
        private const val KEY_GRID_DENSITY = "grid_density"
        private const val KEY_APP_SORT = "app_sort"
        private const val KEY_LAUNCH_COUNTS = "launch_counts"
        private const val KEY_SPEED_DIAL = "speed_dial"
        private const val KEY_PINNED_FRAMES = "pinned_frames"
        private const val KEY_ACCENT = "accent"
        private const val KEY_BLUR_RADIUS = "blur_radius"
        private const val KEY_QS_TILES = "qs_tiles"
    }
}
