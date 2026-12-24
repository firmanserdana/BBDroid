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
import dev.example.bbdroid.data.mail.Outbox
import dev.example.bbdroid.data.mail.SecretStore
import dev.example.bbdroid.data.hub.ReplyResult
import dev.example.bbdroid.domain.HubKind
import kotlinx.coroutines.launch
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.AppSearch
import dev.example.bbdroid.domain.FrameStack
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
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

    /** Hub filters: by app (null = all accounts), by kind (null = all), Priority only, and a search query. */
    val hubPackage = MutableStateFlow<String?>(null)
    val hubKind = MutableStateFlow<HubKind?>(null)
    val hubPriorityOnly = MutableStateFlow(false)
    val hubQuery = MutableStateFlow("")
    val hubSearchOpen = MutableStateFlow(false)
    fun closeHubSearch() { hubSearchOpen.value = false; hubQuery.value = "" }

    // Priority Hub: senders whose items are marked and can be listed on their own.
    private val _priority = MutableStateFlow(HubSettings.priority(app))
    val priority: StateFlow<Set<String>> = _priority.asStateFlow()
    fun isPriority(item: HubItem) = HubSettings.priorityKey(item) in _priority.value
    fun togglePriority(item: HubItem) {
        val key = HubSettings.priorityKey(item)
        val next = _priority.value.let { if (key in it) it - key else it + key }
        _priority.value = next; HubSettings.setPriority(getApplication(), next)
        hubMessage.value = if (key in next) "${item.title} is now in Priority" else "${item.title} removed from Priority"
    }

    /** Mail conversations: key of the newest mail -> number of mails in its conversation (only when > 1), plus precomputed priority item keys. */
    private data class Threads(val visible: List<HubItem>, val counts: Map<String, Int>, val priorityKeys: Set<String>)

    @OptIn(kotlinx.coroutines.FlowPreview::class)
    private val hubThreads: StateFlow<Threads> = combine(
        combine(hubItems, hubPackage, hubKind, ::Triple), hubPriorityOnly, hubQuery.debounce(150), _priority,
    ) { (items, pkg, kind), priorityOnly, query, priority ->
        val priorityKeys = if (priority.isEmpty()) emptySet() else
            items.asSequence().filter { HubSettings.priorityKey(it) in priority }.map { it.key }.toSet()
        val q = query.trim()
        val filtered = items.filter { item ->
            (pkg == null || item.packageName == pkg) && (kind == null || item.kind == kind.name) &&
                (!priorityOnly || item.key in priorityKeys) &&
                (q.isEmpty() || item.title.contains(q, true) || item.text.contains(q, true) || item.body.contains(q, true))
        }
        if (q.isNotEmpty()) return@combine Threads(filtered, emptyMap(), priorityKeys) // search shows every hit
        // Collapse each mail conversation to its newest mail (items arrive newest first).
        val counts = mutableMapOf<String, Int>()
        val newestOf = mutableMapOf<String, String>()
        val visible = filtered.filter { item ->
            val conv = dev.example.bbdroid.data.mail.MailMeta.decode(item.meta)?.conversation?.takeIf { it.isNotBlank() }
                ?: return@filter true
            val group = item.packageName + "|" + conv
            val head = newestOf[group]
            if (head == null) { newestOf[group] = item.key; counts[item.key] = 1; true }
            else { counts[head] = counts.getValue(head) + 1; false }
        }
        Threads(visible, counts.filterValues { it > 1 }, priorityKeys)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default) // JSON-heavy; keep it off the main thread
        .stateIn(viewModelScope, SharingStarted.Eagerly, Threads(emptyList(), emptyMap(), emptySet()))

    val hubVisible: StateFlow<List<HubItem>> = hubThreads.map { it.visible }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val hubThreadCounts: StateFlow<Map<String, Int>> = hubThreads.map { it.counts }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())
    val hubPriorityKeys: StateFlow<Set<String>> = hubThreads.map { it.priorityKeys }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())
    val hubUnread: StateFlow<Int> = hubItems.map { items -> items.count { it.unread } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun openHubItem(item: HubItem, activityContext: android.content.Context) =
        viewModelScope.launch { hub.open(item, activityContext) }

    /** Item open in the Hub reader (by key, so it follows updates and closes if the item goes away). */
    val hubReadingKey = MutableStateFlow<String?>(null)
    val hubReading: StateFlow<HubItem?> = combine(hubItems, hubReadingKey) { items, key -> key?.let { k -> items.firstOrNull { it.key == k } } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** All mails of the open mail's conversation, oldest first (just the item itself otherwise). */
    val hubConversation: StateFlow<List<HubItem>> = combine(hubItems, hubReading) { items, item ->
        if (item == null) emptyList() else hub.conversationOf(item, items)
    }.flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    fun readHubItem(item: HubItem) { hubReadingKey.value = item.key; markHubSeen(item) }
    /** Opened: the item and, for mail, the rest of its conversation are read. */
    fun markHubSeen(item: HubItem) = viewModelScope.launch {
        hub.conversationOf(item, hubItems.value).forEach { if (it.unread || hub.isMail(it)) hub.markSeen(it) }
    }
    fun closeHubReader() { hubReadingKey.value = null }
    suspend fun hubHtml(item: HubItem) = hub.html(item)

    /** Asks Home to show the Hub (a notification was tapped); [key] opens that item in the reader. */
    private val _showHubRequests = Channel<Unit>(Channel.CONFLATED)
    val showHubRequests = _showHubRequests.receiveAsFlow()
    fun showHub(key: String?) {
        if (key != null) { hubReadingKey.value = key; hubItems.value.firstOrNull { it.key == key }?.let(::markHubSeen) }
        _showHubRequests.trySend(Unit)
    }

    /** Row tap: read inside the Hub (default) or jump to the app, per Settings. */
    fun tapHubItem(item: HubItem, activityContext: android.content.Context) {
        if (readInHub.value) readHubItem(item) else openHubItem(item, activityContext)
    }
    fun runHubAction(item: HubItem, action: dev.example.bbdroid.data.hub.HubAction) = hubTry {
        if (hub.isMail(item) && action.removes) {
            val thread = hub.conversationOf(item, hubItems.value)
            val removedKeys = mutableSetOf<String>()
            for (m in thread) {
                if (hub.runAction(m, action)) removedKeys += m.key
            }
            if (hubReadingKey.value in removedKeys) closeHubReader()
        } else if (hub.runAction(item, action) && action.removes) {
            closeHubReader()
        }
    }
    private val _readInHub = MutableStateFlow(HubSettings.readInHub(app))
    val readInHub: StateFlow<Boolean> = _readInHub.asStateFlow()
    fun setReadInHub(value: Boolean) { _readInHub.value = value; HubSettings.setReadInHub(getApplication(), value) }
    fun setHubRead(item: HubItem, read: Boolean) = hubTry {
        if (hub.isMail(item) && read) {
            hub.conversationOf(item, hubItems.value).forEach { hub.setRead(it, true) }
        } else {
            hub.setRead(item, read)
        }
    }
    fun deleteHubItem(item: HubItem) = hubTry {
        if (hub.isMail(item)) {
            val thread = hub.conversationOf(item, hubItems.value)
            val keys = thread.map { it.key }.toSet()
            thread.forEach { hub.delete(it) }
            if (hubReadingKey.value in keys) closeHubReader()
        } else {
            hub.delete(item)
            if (hubReadingKey.value == item.key) closeHubReader()
        }
    }
    fun markAllHubRead() = viewModelScope.launch { hub.markAllRead() }
    fun replyHub(item: HubItem, text: String, done: (Boolean) -> Unit) = viewModelScope.launch {
        val result = try { hub.reply(item, text) } catch (e: MailException) { hubMessage.value = e.message; ReplyResult.FAILED }
        val ok = result != ReplyResult.FAILED
        if (ok && hub.isMail(item)) {
            val outboxResult = if (result == ReplyResult.QUEUED) Outbox.Result.QUEUED else Outbox.Result.SENT
            hubMessage.value = sentMessage(outboxResult, "Reply")
        }
        done(ok)
    }
    private fun sentMessage(result: dev.example.bbdroid.data.mail.Outbox.Result, what: String) =
        if (result == dev.example.bbdroid.data.mail.Outbox.Result.SENT) "$what sent"
        else "No connection: $what waits in the outbox and goes out when you're back online"

    // --- Mail accounts (IMAP / Outlook / Gmail API) ---
    private var lastMailSync = 0L
    /** Called when the Hub is shown; at most once a minute unless [force]. */
    fun syncMail(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (mailAccounts.accounts.value.isEmpty() || (!force && now - lastMailSync < 60_000)) return
        lastMailSync = now
        viewModelScope.launch { MailSync.syncAll(getApplication()) }
    }
    val mailBusy = MutableStateFlow(false)
    /** Result line for the Settings mail section (sign-in errors, "Added ..."). */
    val mailSettingsMessage = MutableStateFlow<String?>(null)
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
    /** Browser address that starts Microsoft sign-in (null when no client id is configured in this build). */
    fun microsoftSignInUri(emailHint: String): android.net.Uri? =
        if (!dev.example.bbdroid.data.mail.MicrosoftAuth.configured) null
        else dev.example.bbdroid.data.mail.MicrosoftAuth.startUri(getApplication(), emailHint)
    /** The browser came back from Microsoft: finish sign-in and add the account. */
    fun finishMicrosoft(redirect: android.net.Uri) = viewModelScope.launch {
        val app = getApplication<Application>()
        mailBusy.value = true
        mailSettingsMessage.value = try {
            val grant = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                dev.example.bbdroid.data.mail.MicrosoftAuth.finish(app, redirect)
            }
            val account = MailAccount.outlook(grant.email, grant.name)
                .copy(hidePackage = OUTLOOK_APP.takeIf { appInstalled(it) })
            SecretStore.put(app, account.id, grant.refreshToken)
            dev.example.bbdroid.data.mail.MicrosoftAuth.remember(account.id, grant)
            MailProvider.of(app, account).test()
            mailAccounts.save(account); MailSync.sync(app, account); MailSync.schedule(app)
            "Added ${grant.email}"
        } catch (e: MailException) { e.message }
        mailBusy.value = false
        setSettingsOpen(true)
    }
    fun removeMailAccount(account: MailAccount) = viewModelScope.launch {
        mailAccounts.remove(account.id)
        Outbox.purgeAccount(getApplication(), account.id)
        hub.removeAccountItems(account)
        MailSync.schedule(getApplication())
        dev.example.bbdroid.data.mail.MicrosoftAuth.forget(account.id)
    }
    fun setMailHidePackage(account: MailAccount, pkg: String?) = mailAccounts.update(account.id) { it.copy(hidePackage = pkg) }
    fun setMailNotify(account: MailAccount, on: Boolean) = mailAccounts.update(account.id) { it.copy(notify = on) }
    fun syncAccountNow(account: MailAccount) = viewModelScope.launch { MailSync.sync(getApplication(), account) }

    // --- Agenda strip (upcoming events at the top of the Hub) ---
    val agenda = MutableStateFlow<List<dev.example.bbdroid.data.people.AgendaEvent>>(emptyList())
    val agendaAccess = MutableStateFlow(dev.example.bbdroid.data.people.Agenda.canRead(app))
    val showAgenda = MutableStateFlow(prefs.getBoolean(KEY_AGENDA, true))
    fun setShowAgenda(on: Boolean) { showAgenda.value = on; prefs.edit().putBoolean(KEY_AGENDA, on).apply(); refreshAgenda() }
    fun refreshAgenda() = viewModelScope.launch {
        val app = getApplication<Application>()
        agendaAccess.value = dev.example.bbdroid.data.people.Agenda.canRead(app)
        agenda.value = if (showAgenda.value) dev.example.bbdroid.data.people.Agenda.upcoming(app) else emptyList()
    }

    // --- Outbox (mail written while offline) ---
    val outboxCount: StateFlow<Int> = hub.outbox.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    /** First problem in the outbox, if a waiting mail failed for good (bad address, account removed...). */
    val outboxProblem = MutableStateFlow<String?>(null)
    fun refreshOutbox() = viewModelScope.launch {
        outboxProblem.value = hub.outboxEntries().firstOrNull { it.lastError.startsWith(dev.example.bbdroid.data.mail.Outbox.PERMANENT) }
            ?.lastError?.removePrefix(dev.example.bbdroid.data.mail.Outbox.PERMANENT)
    }
    fun retryOutbox() = viewModelScope.launch {
        dev.example.bbdroid.data.mail.Outbox.retryAll(getApplication()); outboxProblem.value = null
    }
    fun discardOutbox() = viewModelScope.launch {
        hub.outboxEntries().forEach { dev.example.bbdroid.data.mail.Outbox.discard(getApplication(), it) }; outboxProblem.value = null
    }

    // --- Compose (new, reply all, forward) with a saved draft ---
    /** The compose screen, when open. Changes only when it opens; typing goes to [savedDraft]. */
    val composeDraft = MutableStateFlow<ComposeDraft?>(null)
    /** The draft kept on the device (survives Back, Home and restarts) until sent or discarded. */
    val savedDraft = MutableStateFlow(ComposeDraft.decode(prefs.getString(KEY_DRAFT, null)))
    private var draftSave: kotlinx.coroutines.Job? = null
    fun updateDraft(draft: ComposeDraft) {
        savedDraft.value = draft
        draftSave?.cancel()
        draftSave = viewModelScope.launch { kotlinx.coroutines.delay(400); prefs.edit().putString(KEY_DRAFT, draft.encode()).apply() }
    }
    /** Compose button: reopens the saved draft if there is one. */
    fun compose(defaultAccount: String) {
        // A draft from an account that was removed since moves to the current one.
        val draft = savedDraft.value?.let { d -> if (mailAccounts.get(d.accountId) == null) d.copy(accountId = defaultAccount) else d }
        openCompose(draft ?: ComposeDraft(defaultAccount))
    }
    private fun openCompose(draft: ComposeDraft) {
        val old = savedDraft.value
        if (old != null && old != draft && !old.isEmpty) hubMessage.value = "Your earlier draft was replaced"
        composeDraft.value = draft; updateDraft(draft)
    }
    /** Back / Home: closes the screen, keeps the draft (unless nothing was written). */
    fun closeCompose() {
        composeDraft.value = null
        if (savedDraft.value?.isEmpty == true) discardDraft()
    }
    fun discardCompose() { composeDraft.value = null; discardDraft() }
    private fun discardDraft() { draftSave?.cancel(); savedDraft.value = null; prefs.edit().remove(KEY_DRAFT).apply() }

    fun forward(item: HubItem) {
        val meta = dev.example.bbdroid.data.mail.MailMeta.decode(item.meta) ?: return
        val date = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(item.postedAt))
        openCompose(ComposeDraft(
            accountId = meta.accountId,
            subject = if (meta.subject.startsWith("fwd:", true)) meta.subject else "Fwd: ${meta.subject}",
            body = "\n\n---------- Forwarded message ----------\nFrom: ${item.title} <${meta.fromAddress}>\nDate: $date\n" +
                "Subject: ${meta.subject}\n\n${item.body}",
            forwardKey = item.key,
            forwardedFiles = meta.attachments,
        ))
    }

    /** Reply to everyone: the sender (or Reply-To) in To, the other recipients minus this account in Cc. */
    fun replyAll(item: HubItem) {
        val meta = dev.example.bbdroid.data.mail.MailMeta.decode(item.meta) ?: return
        val me = mailAccounts.get(meta.accountId)?.email?.lowercase()
        val to = meta.replyAddresses
        val cc = (meta.to + meta.cc).filter { it.lowercase() != me && it.lowercase() !in to.map(String::lowercase) }.distinctBy { it.lowercase() }
        openCompose(ComposeDraft(
            accountId = meta.accountId, to = to.joinToString(", "), cc = cc.joinToString(", "),
            subject = dev.example.bbdroid.data.mail.replySubject(meta.subject),
            body = "\n\n" + hub.quote(item),
            inReplyTo = meta.messageId, references = meta.references, threadId = meta.threadId,
        ))
    }
    /** Reply all is offered when the mail went to more people than this account. */
    fun canReplyAll(item: HubItem): Boolean {
        val meta = dev.example.bbdroid.data.mail.MailMeta.decode(item.meta) ?: return false
        val me = mailAccounts.get(meta.accountId)?.email?.lowercase()
        return (meta.to + meta.cc).any { it.lowercase() != me }
    }

    val composeSending = MutableStateFlow(false)

    fun sendCompose(draft: ComposeDraft, done: (Boolean) -> Unit) = viewModelScope.launch {
        if (composeSending.value) return@launch
        composeSending.value = true
        val opened = composeDraft.value
        val account = mailAccounts.get(draft.accountId)
        var result = Outbox.Result.SENT
        val ok = try {
            if (account == null) throw MailException("That account was removed.")
            val original = draft.forwardKey?.let { k -> hubItems.value.firstOrNull { it.key == k } }
            if (draft.forwardKey != null && draft.forwardedFiles.isNotEmpty() && original == null)
                throw MailException("The original mail is gone, so its attachments can't be forwarded.")
            result = hub.compose(
                account,
                dev.example.bbdroid.data.mail.OutgoingMail(
                    to = draft.to, cc = draft.cc, bcc = draft.bcc, subject = draft.subject, body = draft.body,
                    inReplyTo = draft.inReplyTo, references = draft.references, threadId = draft.threadId,
                ),
                original,
            )
            true
        } catch (e: MailException) { hubMessage.value = e.message; false } finally {
            composeSending.value = false
        }
        if (ok) {
            hubMessage.value = sentMessage(result, if (draft.inReplyTo != null) "Reply" else "Mail")
            if ((opened != null && composeDraft.value === opened) || (composeDraft.value == null && savedDraft.value == draft)) {
                discardCompose()
            }
        }
        done(ok)
    }

    /** Hands the draft to a mail app (the account's linked app if it has one), for attachments or anything the Hub can't do. */
    fun composeInApp(draft: ComposeDraft) {
        val app = getApplication<Application>()
        fun list(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toTypedArray()
        val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
            .putExtra(android.content.Intent.EXTRA_EMAIL, list(draft.to))
            .putExtra(android.content.Intent.EXTRA_CC, list(draft.cc))
            .putExtra(android.content.Intent.EXTRA_BCC, list(draft.bcc))
            .putExtra(android.content.Intent.EXTRA_SUBJECT, draft.subject)
            .putExtra(android.content.Intent.EXTRA_TEXT, draft.body)
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        mailAccounts.get(draft.accountId)?.hidePackage?.let { pkg ->
            if (intent.setPackage(pkg).resolveActivity(app.packageManager) == null) intent.setPackage(null)
        }
        try { app.startActivity(intent); discardCompose() }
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

    /** Opens a link from a mail in the browser. Only allows http, https and mailto schemes. */
    fun openLink(url: String) {
        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        if (uri == null || !dev.example.bbdroid.data.mail.isSafeMailUrl(url) || scheme !in setOf("http", "https", "mailto")) {
            hubMessage.value = "Blocked unsafe link."
            return
        }
        val app = getApplication<Application>()
        runCatching {
            app.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { hubMessage.value = "No app opens this link." }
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
        // Anything waiting in the outbox gets another go when the launcher comes back.
        if (outboxCount.value > 0) dev.example.bbdroid.data.mail.Outbox.schedule(app)
        refreshOutbox()
        mailWatch = viewModelScope.launch {
            mailAccounts.accounts
                .map { list -> list.map { it.copy(lastSync = 0, error = null, window = 0, hasOlder = false, generation = null, notify = true) } }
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
        const val OUTLOOK_APP = "com.microsoft.office.outlook"
        private const val KEY_DRAFT = "mail_draft"
        private const val KEY_AGENDA = "hub_agenda"
        const val GMAIL_APP = "com.google.android.gm"
        private const val KEY_FRAMES = "frames"
        private const val KEY_MONO_ICONS = "mono_icons"
        private const val KEY_WALLPAPER = "wallpaper"
        private const val KEY_CORNER_RADIUS = "corner_radius"
        private const val KEY_SHADOWS = "shadows"
    }
}
