package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.theme.BBShapes
import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.example.bbdroid.data.AppRepository
import dev.example.bbdroid.data.ContactEntry
import dev.example.bbdroid.data.ContactsRepository
import dev.example.bbdroid.data.QuickSettings
import dev.example.bbdroid.data.LayoutBackup
import dev.example.bbdroid.data.hub.HubSettings
import dev.example.bbdroid.data.WidgetRepository
import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.data.hub.HubLive
import dev.example.bbdroid.data.hub.HubRepository
import dev.example.bbdroid.domain.HubKind
import kotlinx.coroutines.launch
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.AppSearch
import dev.example.bbdroid.domain.FrameStack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

class HomeViewModel(app: Application) : AndroidViewModel(app) {

    val repository = AppRepository(app)
    val widgets = WidgetRepository.get(app)
    private val prefs = app.getSharedPreferences("home", Context.MODE_PRIVATE)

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

    // --- Hub ---
    val hub = HubRepository(app)
    val hubItems: StateFlow<List<HubItem>> = hub.items.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _hubAccess = MutableStateFlow(hub.hasAccess())
    val hubAccess: StateFlow<Boolean> = _hubAccess.asStateFlow()
    val hubConnected: StateFlow<Boolean> = HubLive.connected
    fun refreshHubAccess() { _hubAccess.value = hub.hasAccess() }

    /** Hub filters: by app (null = all accounts) and by kind (null = all). */
    val hubPackage = MutableStateFlow<String?>(null)
    val hubKind = MutableStateFlow<HubKind?>(null)
    val hubVisible: StateFlow<List<HubItem>> = combine(hubItems, hubPackage, hubKind) { items, pkg, kind ->
        items.filter { (pkg == null || it.packageName == pkg) && (kind == null || it.kind == kind.name) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val hubUnread: StateFlow<Int> = hubItems.map { items -> items.count { it.unread } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun openHubItem(item: HubItem, activityContext: android.content.Context) =
        viewModelScope.launch { hub.open(item, activityContext) }

    /** Item open in the Hub reader (by key, so it follows updates and closes if the item goes away). */
    val hubReadingKey = MutableStateFlow<String?>(null)
    val hubReading: StateFlow<HubItem?> = combine(hubItems, hubReadingKey) { items, key -> key?.let { k -> items.firstOrNull { it.key == k } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    fun readHubItem(item: HubItem) { hubReadingKey.value = item.key; viewModelScope.launch { hub.markSeen(item) } }
    fun markHubSeen(item: HubItem) = viewModelScope.launch { hub.markSeen(item) }
    fun closeHubReader() { hubReadingKey.value = null }
    /** Row tap: read inside the Hub (default) or jump to the app, per Settings. */
    fun tapHubItem(item: HubItem, activityContext: android.content.Context) {
        if (readInHub.value) readHubItem(item) else openHubItem(item, activityContext)
    }
    fun runHubAction(item: HubItem, action: dev.example.bbdroid.data.hub.HubAction) = viewModelScope.launch {
        if (hub.runAction(item, action) && action.removes) closeHubReader()
    }
    private val _readInHub = MutableStateFlow(HubSettings.readInHub(app))
    val readInHub: StateFlow<Boolean> = _readInHub.asStateFlow()
    fun setReadInHub(value: Boolean) { _readInHub.value = value; HubSettings.setReadInHub(getApplication(), value) }
    fun setHubRead(item: HubItem, read: Boolean) = viewModelScope.launch { hub.setRead(item, read) }
    fun deleteHubItem(item: HubItem) = viewModelScope.launch { hub.delete(item) }
    fun markAllHubRead() = viewModelScope.launch { hub.markAllRead() }
    fun replyHub(item: HubItem, text: String, done: (Boolean) -> Unit) =
        viewModelScope.launch { done(hub.reply(item, text)) }

    fun removeWidget(id: Int) = widgets.remove(id)
    fun moveWidget(id: Int, delta: Int) = widgets.move(id, delta)

    val apps: StateFlow<List<AppEntry>?> =
        repository.apps().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val frameStack = MutableStateFlow(
        FrameStack(prefs.getString(KEY_FRAMES, "")!!.split('\n').filter { it.isNotBlank() })
    )

    /** Frames resolved against installed apps (uninstalled apps drop out). */
    val frames: StateFlow<List<AppEntry>> = combine(apps, frameStack) { list, stack ->
        val byKey = list.orEmpty().associateBy { it.key }
        stack.keys.mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val results: StateFlow<List<AppEntry>> = combine(apps, _query) { list, q ->
        AppSearch.filter(list.orEmpty(), q)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Known synchronously at start (from saved state) so Home can open on the right page. */
    val startsWithFrames: Boolean = frameStack.value.keys.isNotEmpty() || widgets.ids.value.isNotEmpty()

    fun setQuery(q: String) { _query.value = q }

    // --- Search: contacts ---
    val contacts = ContactsRepository(app)
    private val _contactsAccess = MutableStateFlow(contacts.hasAccess())
    val contactsAccess: StateFlow<Boolean> = _contactsAccess.asStateFlow()
    fun refreshContactsAccess() { _contactsAccess.value = contacts.hasAccess() }

    @OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val contactResults: StateFlow<List<ContactEntry>> = combine(_query, _contactsAccess) { q, ok -> q to ok }
        .debounce(120)
        .mapLatest { (q, ok) -> if (ok) contacts.search(q) else emptyList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // --- Look (BB10 theme options) ---
    private val _monoIcons = MutableStateFlow(prefs.getBoolean(KEY_MONO_ICONS, false))
    val monoIcons: StateFlow<Boolean> = _monoIcons.asStateFlow()
    fun setMonoIcons(on: Boolean) { _monoIcons.value = on; prefs.edit().putBoolean(KEY_MONO_ICONS, on).apply() }

    private val _wallpaper = MutableStateFlow(prefs.getBoolean(KEY_WALLPAPER, true))
    /** Show the system wallpaper (dimmed) behind Active Frames. */
    val wallpaper: StateFlow<Boolean> = _wallpaper.asStateFlow()
    fun setWallpaper(on: Boolean) { _wallpaper.value = on; prefs.edit().putBoolean(KEY_WALLPAPER, on).apply() }

    // Corner style (Settings > Look > Corners): frame radius in dp drives every adjustable shape.
    private val _cornerRadius = MutableStateFlow(prefs.getFloat(KEY_CORNER_RADIUS, BBShapes.DEFAULT_RADIUS))
    val cornerRadius: StateFlow<Float> = _cornerRadius.asStateFlow()
    fun setCornerRadius(dp: Float) {
        val v = Math.round(dp).toFloat().coerceIn(BBShapes.MIN_RADIUS, BBShapes.MAX_RADIUS) // whole dp
        _cornerRadius.value = v; prefs.edit().putFloat(KEY_CORNER_RADIUS, v).apply()
    }
    private val _shadows = MutableStateFlow(prefs.getBoolean(KEY_SHADOWS, true))
    val shadows: StateFlow<Boolean> = _shadows.asStateFlow()
    fun setShadows(on: Boolean) { _shadows.value = on; prefs.edit().putBoolean(KEY_SHADOWS, on).apply() }

    // --- Settings (M6) ---
    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()
    fun setSettingsOpen(open: Boolean) { _settingsOpen.value = open }

    private val _retentionDays = MutableStateFlow(HubSettings.retentionDays(app))
    val retentionDays: StateFlow<Int> = _retentionDays.asStateFlow()
    fun setRetentionDays(days: Int) {
        HubSettings.setRetentionDays(getApplication(), days)
        _retentionDays.value = days
        viewModelScope.launch { hub.trimOlderThan(HubSettings.retentionMs(getApplication())) }
    }
    fun clearHub() = viewModelScope.launch { hub.clear() }

    /** Short message for the user after a backup action (null = none). */
    val backupMessage = MutableStateFlow<String?>(null)
    private val backup = LayoutBackup(app, widgets)

    fun exportLayout(uri: android.net.Uri) = viewModelScope.launch {
        backupMessage.value = runCatching {
            backup.export(
                uri, frameStack.value.keys,
                mapOf(
                    KEY_MONO_ICONS to _monoIcons.value, KEY_WALLPAPER to _wallpaper.value,
                    KEY_CORNER_RADIUS to _cornerRadius.value.toDouble(), KEY_SHADOWS to _shadows.value,
                ),
            )
            "Layout saved"
        }.getOrElse { "Couldn't save: ${it.message}" }
    }

    fun importLayout(uri: android.net.Uri) = viewModelScope.launch {
        backupMessage.value = runCatching {
            val parsed = backup.read(uri)
            updateFrames { FrameStack(parsed.frames) }
            setMonoIcons(parsed.look.optBoolean(KEY_MONO_ICONS, _monoIcons.value))
            setWallpaper(parsed.look.optBoolean(KEY_WALLPAPER, _wallpaper.value))
            setCornerRadius(parsed.look.optDouble(KEY_CORNER_RADIUS, _cornerRadius.value.toDouble()).toFloat())
            setShadows(parsed.look.optBoolean(KEY_SHADOWS, _shadows.value))
            val (added, skipped) = backup.restoreWidgets(parsed.widgetProviders)
            "Restored ${parsed.frames.size} frames and $added widgets" +
                if (skipped > 0) "; $skipped widgets need to be added again" else ""
        }.getOrElse { "Couldn't restore: ${it.message}" }
    }

    // --- Quick settings ---
    val quickSettings = QuickSettings(app)

    fun launch(app: AppEntry, sourceBounds: android.graphics.Rect? = null, options: android.os.Bundle? = null): Boolean {
        val ok = repository.launch(app, sourceBounds, options)
        if (ok) updateFrames { it.opened(app.key) }
        return ok
    }

    fun closeFrame(app: AppEntry) = updateFrames { it.closed(app.key) }

    private fun updateFrames(change: (FrameStack) -> FrameStack) {
        frameStack.update(change)
        prefs.edit().putString(KEY_FRAMES, frameStack.value.keys.joinToString("\n")).apply()
    }

    override fun onCleared() = quickSettings.close()

    private companion object {
        const val KEY_FRAMES = "frames"
        const val KEY_MONO_ICONS = "mono_icons"
        const val KEY_WALLPAPER = "wallpaper"
        const val KEY_CORNER_RADIUS = "corner_radius"
        const val KEY_SHADOWS = "shadows"
    }
}
