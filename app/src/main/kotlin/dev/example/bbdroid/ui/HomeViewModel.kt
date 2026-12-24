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
import dev.example.bbdroid.data.QuickSettings
import dev.example.bbdroid.data.RecentFrame
import dev.example.bbdroid.data.RecentsRepository
import dev.example.bbdroid.data.WidgetRepository
import kotlinx.coroutines.Dispatchers
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.AppSearch
import dev.example.bbdroid.domain.FrameStack
import dev.example.bbdroid.ui.theme.BBShapes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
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

    private val frameStack = MutableStateFlow(
        FrameStack(prefs.getString(KEY_FRAMES, "")!!.split('\n').filter { it.isNotBlank() }),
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

    // --- Tier 2 privileged Recents / TaskSnapshot live app previews ---
    val recents = RecentsRepository(app)
    val hasLivePreviews: Boolean = recents.isPrivileged()
    private val _recentFrames = MutableStateFlow<List<RecentFrame>>(emptyList())
    val recentFrames: StateFlow<List<RecentFrame>> = _recentFrames.asStateFlow()

    fun refreshRecents() {
        if (!hasLivePreviews) return
        viewModelScope.launch { _recentFrames.value = recents.load() }
    }

    fun openRecent(frame: RecentFrame, options: Bundle? = null): Boolean = recents.openTask(frame, options)

    fun closeRecent(frame: RecentFrame) {
        _recentFrames.update { list -> list.filterNot { it.taskId == frame.taskId } }
        viewModelScope.launch(Dispatchers.IO) { recents.removeTask(frame.taskId) }
    }

    /** Known synchronously at start (from saved state) so Home can open on the right page. */
    val startsWithFrames: Boolean = frameStack.value.keys.isNotEmpty() || widgets.ids.value.isNotEmpty() || hasLivePreviews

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

    private val _wallpaper = MutableStateFlow(prefs.getBoolean(KEY_WALLPAPER, true))
    /** Show the system wallpaper (dimmed) behind Active Frames. */
    val wallpaper: StateFlow<Boolean> = _wallpaper.asStateFlow()
    fun setWallpaper(on: Boolean) { _wallpaper.value = on; prefs.edit { putBoolean(KEY_WALLPAPER, on) } }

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

    /** Short message for the user after a backup action (null = none). */
    val backupMessage = MutableStateFlow<String?>(null)
    private val backup = LayoutBackup(app, widgets)

    fun exportLayout(uri: Uri) = viewModelScope.launch {
        backupMessage.value = runCatching {
            backup.export(
                uri, frameStack.value.keys,
                mapOf(
                    KEY_MONO_ICONS to _monoIcons.value, KEY_WALLPAPER to _wallpaper.value,
                    KEY_CORNER_RADIUS to _cornerRadius.value.toDouble(), KEY_SHADOWS to _shadows.value,
                    KEY_SWIPE_UP_TO_APPS to _swipeUpToApps.value,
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
            setCornerRadius(parsed.look.optDouble(KEY_CORNER_RADIUS, _cornerRadius.value.toDouble()).toFloat())
            setShadows(parsed.look.optBoolean(KEY_SHADOWS, _shadows.value))
            setSwipeUpToApps(parsed.look.optBoolean(KEY_SWIPE_UP_TO_APPS, _swipeUpToApps.value))
            val (added, skipped) = backup.restoreWidgets(parsed.widgetProviders)
            "Restored ${parsed.frames.size} frames and $added widgets" +
                if (skipped > 0) "; $skipped widgets need to be added again" else ""
        }.getOrElse { "Couldn't restore: ${it.message}" }
    }

    // --- Quick settings ---
    val quickSettings = QuickSettings(app)

    fun launch(app: AppEntry, sourceBounds: Rect? = null, options: Bundle? = null): Boolean {
        val ok = repository.launch(app, sourceBounds, options)
        if (ok) updateFrames { it.opened(app.key) }
        return ok
    }

    fun closeFrame(app: AppEntry) = updateFrames { it.closed(app.key) }

    private fun updateFrames(change: (FrameStack) -> FrameStack) {
        frameStack.update(change)
        prefs.edit { putString(KEY_FRAMES, frameStack.value.keys.joinToString("\n")) }
    }

    override fun onCleared() = quickSettings.close()

    companion object {
        private const val KEY_FRAMES = "frames"
        private const val KEY_MONO_ICONS = "mono_icons"
        private const val KEY_WALLPAPER = "wallpaper"
        private const val KEY_CORNER_RADIUS = "corner_radius"
        private const val KEY_SHADOWS = "shadows"
        private const val KEY_SWIPE_UP_TO_APPS = "swipe_up_to_apps"
    }
}
