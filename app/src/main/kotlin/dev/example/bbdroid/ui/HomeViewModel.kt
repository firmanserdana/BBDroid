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
import dev.example.bbdroid.data.mail.MailAccount
import dev.example.bbdroid.data.mail.MailAccounts
import dev.example.bbdroid.data.mail.MailException
import dev.example.bbdroid.data.mail.MailProvider
import dev.example.bbdroid.data.mail.MailSync
import dev.example.bbdroid.data.mail.MailType
import dev.example.bbdroid.data.mail.SecretStore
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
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
    val mailAccounts = MailAccounts.get(app)
    /** Hub items, minus notifications from mail apps whose account is connected directly (no duplicates). */
    val hubItems: StateFlow<List<HubItem>> = combine(hub.items, mailAccounts.accounts) { items, accounts ->
        val hidden = accounts.mapNotNull { it.hidePackage }.toSet()
        if (hidden.isEmpty()) items else items.filterNot { it.packageName in hidden }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    /** Short-lived message shown in the Hub (mail errors, "Reply sent"). */
    val hubMessage = MutableStateFlow<String?>(null)
    private fun hubTry(block: suspend () -> Unit) = viewModelScope.launch {
        try { block() } catch (e: MailException) { hubMessage.value = e.message }
    }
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
    fun runHubAction(item: HubItem, action: dev.example.bbdroid.data.hub.HubAction) = hubTry {
        if (hub.runAction(item, action) && action.removes) closeHubReader()
    }
    private val _readInHub = MutableStateFlow(HubSettings.readInHub(app))
    val readInHub: StateFlow<Boolean> = _readInHub.asStateFlow()
    fun setReadInHub(value: Boolean) { _readInHub.value = value; HubSettings.setReadInHub(getApplication(), value) }
    fun setHubRead(item: HubItem, read: Boolean) = hubTry { hub.setRead(item, read) }
    fun deleteHubItem(item: HubItem) = hubTry { hub.delete(item); if (hubReadingKey.value == item.key) closeHubReader() }
    fun markAllHubRead() = viewModelScope.launch { hub.markAllRead() }
    fun replyHub(item: HubItem, text: String, done: (Boolean) -> Unit) = viewModelScope.launch {
        val ok = try { hub.reply(item, text) } catch (e: MailException) { hubMessage.value = e.message; false }
        if (ok && hub.isMail(item)) hubMessage.value = "Reply sent"
        done(ok)
    }

    // --- Mail accounts (IMAP / Gmail API) ---
    private var lastMailSync = 0L
    /** Called when the Hub is shown; at most once a minute unless [force]. */
    fun syncMail(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (mailAccounts.accounts.value.isEmpty() || (!force && now - lastMailSync < 60_000)) return
        lastMailSync = now
        viewModelScope.launch { MailSync.syncAll(getApplication()) }
    }
    val mailBusy = MutableStateFlow(false)
    fun addImapAccount(account: MailAccount, password: String, done: (String?) -> Unit) = viewModelScope.launch {
        mailBusy.value = true
        val app = getApplication<Application>()
        SecretStore.put(app, account.id, password)
        val error = try { MailProvider.of(app, account).test(); null } catch (e: MailException) { e.message ?: "Sign-in failed" }
        if (error == null) {
            mailAccounts.save(account); MailSync.sync(app, account); MailSync.schedule(app)
        } else SecretStore.delete(app, account.id)
        mailBusy.value = false
        done(error)
    }
    fun addGmailAccount(email: String, done: (String?) -> Unit) = viewModelScope.launch {
        val app = getApplication<Application>()
        val account = MailAccount(type = MailType.GMAIL, email = email, hidePackage = GMAIL_APP.takeIf { appInstalled(it) })
        mailAccounts.save(account); MailSync.sync(app, account); MailSync.schedule(app)
        done(mailAccounts.get(account.id)?.error)
    }
    fun removeMailAccount(account: MailAccount) = viewModelScope.launch {
        mailAccounts.remove(account.id); hub.removeAccountItems(account); MailSync.schedule(getApplication())
    }
    fun setMailHidePackage(account: MailAccount, pkg: String?) = mailAccounts.update(account.id) { it.copy(hidePackage = pkg) }
    fun syncAccountNow(account: MailAccount) = viewModelScope.launch { MailSync.sync(getApplication(), account) }

    // --- Compose, forward, attachments, older mail, live updates ---
    val composeDraft = MutableStateFlow<ComposeDraft?>(null)
    fun startCompose(draft: ComposeDraft) { composeDraft.value = draft }
    fun closeCompose() { composeDraft.value = null }

    fun forward(item: HubItem) {
        val meta = dev.example.bbdroid.data.mail.MailMeta.decode(item.meta) ?: return
        val date = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(item.postedAt))
        startCompose(ComposeDraft(
            accountId = meta.accountId,
            subject = if (meta.subject.startsWith("fwd:", true)) meta.subject else "Fwd: ${meta.subject}",
            body = "\n\n---------- Forwarded message ----------\nFrom: ${item.title} <${meta.fromAddress}>\nDate: $date\n" +
                "Subject: ${meta.subject}\n\n${item.body}",
            forwardKey = item.key,
            forwardedFiles = meta.attachments,
        ))
    }

    fun sendCompose(draft: ComposeDraft, done: (Boolean) -> Unit) = viewModelScope.launch {
        val account = mailAccounts.get(draft.accountId)
        val ok = try {
            if (account == null) throw MailException("That account was removed.")
            if (draft.to.isBlank()) throw MailException("Add someone to send to.")
            val original = draft.forwardKey?.let { k -> hubItems.value.firstOrNull { it.key == k } }
            if (draft.forwardKey != null && draft.forwardedFiles.isNotEmpty() && original == null)
                throw MailException("The original mail is gone, so its attachments can't be forwarded.")
            hub.compose(account, draft.to, draft.subject, draft.body, original); true
        } catch (e: MailException) { hubMessage.value = e.message; false }
        if (ok) hubMessage.value = "Sent"
        done(ok)
    }

    /** Hands the draft to a mail app (the account's linked app if it has one), for attachments or anything the Hub can't do. */
    fun composeInApp(draft: ComposeDraft) {
        val app = getApplication<Application>()
        val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
            .putExtra(android.content.Intent.EXTRA_EMAIL, draft.to.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toTypedArray())
            .putExtra(android.content.Intent.EXTRA_SUBJECT, draft.subject)
            .putExtra(android.content.Intent.EXTRA_TEXT, draft.body)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        mailAccounts.get(draft.accountId)?.hidePackage?.let { pkg ->
            if (intent.setPackage(pkg).resolveActivity(app.packageManager) == null) intent.setPackage(null)
        }
        try { app.startActivity(intent); closeCompose() }
        catch (_: android.content.ActivityNotFoundException) { hubMessage.value = "No mail app on this phone." }
    }

    fun openAttachment(item: HubItem, index: Int) = viewModelScope.launch {
        val app = getApplication<Application>()
        hubMessage.value = "Downloading…"
        try {
            val (uri, mime) = hub.attachment(item, index)
            hubMessage.value = null
            app.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, mime)
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: MailException) {
            hubMessage.value = e.message
        } catch (_: android.content.ActivityNotFoundException) {
            hubMessage.value = "No app on this phone opens this kind of file."
        } catch (e: Exception) {
            android.util.Log.w("BBDroid", "Attachment failed", e)
            hubMessage.value = "Couldn't open the attachment."
        }
    }

    val loadingOlder = MutableStateFlow(false)
    fun loadOlderMail() = viewModelScope.launch {
        if (loadingOlder.value) return@launch
        loadingOlder.value = true
        try { MailSync.loadOlder(getApplication()) } finally { loadingOlder.value = false }
    }

    /**
     * Live mail while the launcher is visible: one watcher per account (IMAP IDLE, else a 2-minute poll).
     * Restarts only when accounts or their servers change, not on every sync timestamp.
     */
    private var mailWatch: kotlinx.coroutines.Job? = null
    fun startMailWatch() {
        if (mailWatch?.isActive == true) return
        val app = getApplication<Application>()
        mailWatch = viewModelScope.launch {
            mailAccounts.accounts
                .map { list -> list.map { it.copy(lastSync = 0, error = null, window = 0, hasOlder = false) } }
                .distinctUntilChanged()
                .collectLatest { list ->
                    kotlinx.coroutines.coroutineScope { list.forEach { a -> launch { MailSync.watch(app, a) } } }
                }
        }
    }
    fun stopMailWatch() { mailWatch?.cancel(); mailWatch = null }
    private fun appInstalled(pkg: String) = runCatching { getApplication<Application>().packageManager.getPackageInfo(pkg, 0) }.isSuccess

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

    companion object {
        const val GMAIL_APP = "com.google.android.gm"
        private const val KEY_FRAMES = "frames"
        private const val KEY_MONO_ICONS = "mono_icons"
        private const val KEY_WALLPAPER = "wallpaper"
        private const val KEY_CORNER_RADIUS = "corner_radius"
        private const val KEY_SHADOWS = "shadows"
    }
}
