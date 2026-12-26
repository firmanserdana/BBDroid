package dev.example.bbdroid.ui

import android.app.Application
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Log
import androidx.core.content.edit
import androidx.core.net.toUri
import dev.example.bbdroid.data.hub.HubAction
import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.data.hub.HubLive
import dev.example.bbdroid.data.hub.HubRepository
import dev.example.bbdroid.data.hub.HubSettings
import dev.example.bbdroid.data.hub.HubSnooze
import dev.example.bbdroid.data.hub.ReplyResult
import dev.example.bbdroid.data.hub.SnoozeDuration
import dev.example.bbdroid.data.hub.activeSnoozedCount
import dev.example.bbdroid.data.hub.hiddenBySnooze
import dev.example.bbdroid.data.hub.snoozesEndedByReply
import dev.example.bbdroid.data.hub.mailConversation
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import dev.example.bbdroid.data.mail.DraftFile
import dev.example.bbdroid.data.mail.DraftFiles
import dev.example.bbdroid.data.mail.MailAccount
import dev.example.bbdroid.data.mail.MailAccounts
import dev.example.bbdroid.data.mail.MailException
import dev.example.bbdroid.data.mail.MailMeta
import dev.example.bbdroid.data.mail.MailProvider
import dev.example.bbdroid.data.mail.MailSync
import dev.example.bbdroid.data.mail.MailType
import dev.example.bbdroid.data.mail.MicrosoftAuth
import dev.example.bbdroid.data.mail.Outbox
import dev.example.bbdroid.data.mail.OutgoingFile
import dev.example.bbdroid.data.mail.OutgoingMail
import dev.example.bbdroid.data.mail.SecretStore
import dev.example.bbdroid.data.mail.isSafeMailUrl
import dev.example.bbdroid.data.mail.replySubject
import dev.example.bbdroid.data.people.Agenda
import dev.example.bbdroid.data.people.AgendaEvent
import dev.example.bbdroid.domain.HubKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.text.DateFormat
import java.util.Date

/** Configurable left-to-right swipe action on Hub rows (Hub is page 0 so it won't fight Home pager swipes). */
enum class HubSwipeAction(val id: String, val label: String) {
    OFF("off", "Off"),
    MARK_READ("mark_read", "Mark read"),
    SNOOZE("snooze", "Snooze 1h"),
    DELETE("delete", "Delete"),
    ;

    companion object {
        fun fromId(id: String?): HubSwipeAction = entries.firstOrNull { it.id == id } ?: MARK_READ
    }
}

/** User-saved Hub filter tab pinned next to Priority / All / Unread. */
data class HubSavedView(
    val id: String,
    val name: String,
    val packageName: String?,
    val kind: HubKind?,
    val unreadOnly: Boolean,
    val query: String,
)

/**
 * Owns all Hub, Mail, Outbox, Compose/Draft, Priority, Hub Search, Retention, Snooze, Saved Views and Agenda state.
 */
class HubController(
    private val app: Application,
    private val scope: CoroutineScope,
    private val prefs: SharedPreferences,
    private val onOpenSettings: () -> Unit,
) {
    val repository = HubRepository(app)
    val mailAccounts = MailAccounts.get(app)

    /** Deleted items that can still be undone or are being deleted: key to the time of the message that was deleted. */
    private val deleting = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** Hub items, minus deleted ones and notifications from mail apps whose account is connected directly (no duplicates). */
    val items: StateFlow<List<HubItem>> = combine(repository.items, mailAccounts.accounts, deleting) { items, accounts, deleted ->
        val hidden = accounts.mapNotNull { it.hidePackage }.toSet()
        if (hidden.isEmpty() && deleted.isEmpty()) items
        else items.filterNot { it.packageName in hidden || isDeleted(it, deleted) }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Short-lived message shown in the Hub (mail errors, "Reply sent"). */
    val message = MutableStateFlow<String?>(null)
    private fun tryRun(block: suspend () -> Unit) = scope.launch {
        try { block() } catch (e: Exception) { message.value = problem(e) }
    }

    /** What to tell the user. Anything unexpected is logged and shown too: a mail problem must not crash the home screen. */
    private fun problem(e: Exception): String = when (e) {
        is CancellationException -> throw e
        is MailException -> e.message ?: "Mail problem"
        else -> { Log.w("BBDroid", "Hub action failed", e); "Something went wrong. Try again." }
    }

    private val _access = MutableStateFlow(repository.hasAccess())
    val access: StateFlow<Boolean> = _access.asStateFlow()
    val connected: StateFlow<Boolean> = HubLive.connected
    fun refreshAccess() { _access.value = repository.hasAccess() }

    /** Hub filters: by app (null = all accounts), by kind (null = all), Priority only, Unread only, and a search query. */
    val selectedPackage = MutableStateFlow<String?>(null)
    val selectedKind = MutableStateFlow<HubKind?>(null)
    val priorityOnly = MutableStateFlow(false)
    val unreadOnly = MutableStateFlow(false)
    val showSnoozed = MutableStateFlow(false)
    val query = MutableStateFlow("")
    val searchOpen = MutableStateFlow(false)
    fun closeSearch() { searchOpen.value = false; query.value = "" }

    // Hub swipe action preference
    private val _swipeAction = MutableStateFlow(HubSwipeAction.fromId(prefs.getString("hub_swipe_action", null)))
    val swipeAction: StateFlow<HubSwipeAction> = _swipeAction.asStateFlow()
    fun setSwipeAction(action: HubSwipeAction) {
        _swipeAction.value = action
        prefs.edit { putString("hub_swipe_action", action.id) }
    }

    // Snoozed items
    init { HubSnooze.ensureLoaded(app) }
    val snoozed: StateFlow<Map<String, Long>> = HubSnooze.snoozed
    fun snoozeItem(item: HubItem, duration: SnoozeDuration) {
        HubSnooze.snooze(app, item.key, item.title, duration)
        message.value = "Snoozed until ${duration.label}"
    }
    fun unsnoozeItem(item: HubItem) {
        HubSnooze.unsnooze(app, item.key)
    }
    fun unsnoozeAll() {
        HubSnooze.unsnoozeAll(app)
        showSnoozed.value = false
    }

    // Saved filter views
    private val _savedViews = MutableStateFlow(loadSavedViews(prefs.getString("hub_saved_views", null)))
    val savedViews: StateFlow<List<HubSavedView>> = _savedViews.asStateFlow()
    fun saveCurrentView(name: String? = null) {
        val label = name?.trim()?.takeIf { it.isNotEmpty() } ?: buildViewLabel()
        val view = HubSavedView(
            id = UUID.randomUUID().toString(),
            name = label,
            packageName = selectedPackage.value,
            kind = selectedKind.value,
            unreadOnly = unreadOnly.value,
            query = query.value.trim(),
        )
        val next = (_savedViews.value + view).takeLast(6)
        _savedViews.value = next
        prefs.edit { putString("hub_saved_views", serializeSavedViews(next)) }
        message.value = "Saved view \"$label\""
    }
    fun applySavedView(view: HubSavedView) {
        priorityOnly.value = false
        selectedPackage.value = view.packageName
        selectedKind.value = view.kind
        unreadOnly.value = view.unreadOnly
        query.value = view.query
        searchOpen.value = view.query.isNotEmpty()
    }
    fun deleteSavedView(id: String) {
        val next = _savedViews.value.filterNot { it.id == id }
        _savedViews.value = next
        prefs.edit { putString("hub_saved_views", serializeSavedViews(next)) }
    }
    private fun buildViewLabel(): String = buildList {
        if (unreadOnly.value) add("Unread")
        selectedKind.value?.let { add(it.name.lowercase().replaceFirstChar(Char::uppercase)) }
        query.value.trim().takeIf { it.isNotEmpty() }?.let { add("\"$it\"") }
    }.joinToString(" ").ifBlank { "View" }

    internal fun serializeSavedViews(list: List<HubSavedView> = _savedViews.value): String {
        val arr = JSONArray()
        list.forEach { v ->
            arr.put(
                JSONObject()
                    .put("id", v.id)
                    .put("name", v.name)
                    .put("pkg", v.packageName ?: "")
                    .put("kind", v.kind?.name ?: "")
                    .put("unread", v.unreadOnly)
                    .put("query", v.query),
            )
        }
        return arr.toString()
    }

    internal fun restoreSavedViews(raw: String?) {
        val restored = loadSavedViews(raw)
        _savedViews.value = restored
        prefs.edit { putString("hub_saved_views", serializeSavedViews(restored)) }
    }

    private fun loadSavedViews(raw: String?): List<HubSavedView> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val id = o.optString("id").ifBlank { continue }
                    val name = o.optString("name").ifBlank { continue }
                    val pkg = o.optString("pkg").takeIf { it.isNotBlank() }
                    val kind = o.optString("kind").takeIf { it.isNotBlank() }?.let {
                        runCatching { HubKind.valueOf(it) }.getOrNull()
                    }
                    add(HubSavedView(id, name, pkg, kind, o.optBoolean("unread", false), o.optString("query")))
                }
            }
        }.getOrDefault(emptyList())
    }

    // Priority Hub: senders whose items are marked and can be listed on their own.
    private val _priority = MutableStateFlow(HubSettings.priority(app))
    val priority: StateFlow<Set<String>> = _priority.asStateFlow()
    fun togglePriority(item: HubItem) {
        val key = HubSettings.priorityKey(item)
        val next = _priority.value.let { if (key in it) it - key else it + key }
        _priority.value = next; HubSettings.setPriority(app, next)
        message.value = if (key in next) "${item.title} is now in Priority" else "${item.title} removed from Priority"
    }

    /** Mail conversations: key of the newest mail -> number of mails in its conversation (only when > 1), plus precomputed priority item keys. */
    private data class Threads(val visible: List<HubItem>, val counts: Map<String, Int>, val priorityKeys: Set<String>)

    /** Hub items hidden by a snooze right now (whole mail conversations). */
    private val snoozedKeys: StateFlow<Set<String>> = combine(items, snoozed) { list, map ->
        hiddenBySnooze(list, map, System.currentTimeMillis(), ::mailConversation)
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** Items that aren't snoozed: what unread counts, badges and frames are about. */
    val awake: StateFlow<List<HubItem>> = combine(items, snoozedKeys) { list, hidden ->
        if (hidden.isEmpty()) list else list.filterNot { it.key in hidden }
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch {
            combine(items, snoozed, ::Pair).collect { (list, map) ->
                snoozesEndedByReply(list, map, System.currentTimeMillis(), ::mailConversation).forEach { HubSnooze.unsnooze(app, it) }
            }
        }
    }

    /** How many items (conversations count once) wait behind "snoozed". */
    val snoozedCount: StateFlow<Int> = combine(items, snoozed) { list, map ->
        activeSnoozedCount(list, map, System.currentTimeMillis())
    }.flowOn(Dispatchers.Default).stateIn(scope, SharingStarted.Eagerly, 0)

    private data class HubExtraFilter(
        val unreadOnly: Boolean,
        val showSnoozed: Boolean,
        val snoozedKeys: Set<String>,
    )

    @OptIn(FlowPreview::class)
    private val threads: StateFlow<Threads> = combine(
        combine(items, selectedPackage, selectedKind, ::Triple),
        priorityOnly,
        query.debounce(150),
        _priority,
        combine(unreadOnly, showSnoozed, snoozedKeys, ::HubExtraFilter),
    ) { (all, pkg, kind), onlyPriority, qRaw, prio, extra ->
        val priorityKeys = if (prio.isEmpty()) emptySet() else
            all.asSequence().filter { HubSettings.priorityKey(it) in prio }.map { it.key }.toSet()
        val q = qRaw.trim()
        val filtered = all.filter { item ->
            (extra.showSnoozed || item.key !in extra.snoozedKeys) &&
                (!extra.unreadOnly || item.unread) &&
                (pkg == null || item.packageName == pkg) && (kind == null || item.kind == kind.name) &&
                (!onlyPriority || item.key in priorityKeys) &&
                (q.isEmpty() || item.title.contains(q, true) || item.text.contains(q, true) || item.body.contains(q, true))
        }
        if (q.isNotEmpty()) return@combine Threads(filtered, emptyMap(), priorityKeys) // search shows every hit
        // Collapse each mail conversation to its newest mail (items arrive newest first).
        val counts = mutableMapOf<String, Int>()
        val newestOf = mutableMapOf<String, String>()
        val visible = filtered.filter { item ->
            val group = mailConversation(item) ?: return@filter true
            val head = newestOf[group]
            if (head == null) { newestOf[group] = item.key; counts[item.key] = 1; true }
            else { counts[head] = counts.getValue(head) + 1; false }
        }
        Threads(visible, counts.filterValues { it > 1 }, priorityKeys)
    }.flowOn(Dispatchers.Default) // JSON-heavy; keep it off the main thread
        .stateIn(scope, SharingStarted.Eagerly, Threads(emptyList(), emptyMap(), emptySet()))

    val visible: StateFlow<List<HubItem>> = threads.map { it.visible }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val threadCounts: StateFlow<Map<String, Int>> = threads.map { it.counts }.stateIn(scope, SharingStarted.Eagerly, emptyMap())
    val priorityKeys: StateFlow<Set<String>> = threads.map { it.priorityKeys }.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val unread: StateFlow<Int> = awake.map { list -> list.count { it.unread } }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, 0)

    /** Unread Hub count per package, used for cyan badges on App Grid icons & folders. */
    val unreadByPackage: StateFlow<Map<String, Int>> = awake.map { list ->
        list.filter { it.unread }.groupingBy { it.packageName }.eachCount()
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Newest Hub item and unread count per package, precomputed off the main thread for Active Frames. */
    val frameHub: StateFlow<Map<String, FrameHub>> = awake.map { list ->
        if (list.isEmpty()) emptyMap()
        else list.groupBy { it.packageName }.mapValues { (_, group) ->
            val latest = group.maxBy { it.postedAt }
            FrameHub(unread = group.count { it.unread }, title = latest.title, text = latest.text)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    // --- "Select more": several items at once ---
    private val picked = MutableStateFlow<Set<String>>(emptySet())

    /** Selected items that are still in the list. */
    val selection: StateFlow<Set<String>> = combine(visible, picked) { list, keys ->
        if (keys.isEmpty()) keys else list.mapNotNullTo(mutableSetOf()) { item -> item.key.takeIf { it in keys } }
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())
    fun toggleSelected(item: HubItem) { picked.value = selection.value.let { if (item.key in it) it - item.key else it + item.key } }
    fun selectAll() { picked.value = visible.value.mapTo(mutableSetOf()) { it.key } }
    fun clearSelection() { picked.value = emptySet() }
    private fun takeSelection(): List<HubItem> {
        val keys = selection.value
        clearSelection()
        return visible.value.filter { it.key in keys }
    }
    fun deleteSelected() = deleteItems(takeSelection())
    fun setSelectedRead(read: Boolean) = tryRun { takeSelection().forEach { markRead(it, read) } }

    fun openItem(item: HubItem, activityContext: android.content.Context) =
        scope.launch { repository.open(item, activityContext) }

    /** Item open in the Hub reader (by key, so it follows updates and closes if the item goes away). */
    val readingKey = MutableStateFlow<String?>(null)
    val reading: StateFlow<HubItem?> = combine(items, readingKey) { list, key -> key?.let { k -> list.firstOrNull { it.key == k } } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    /** All mails of the open mail's conversation, oldest first (just the item itself otherwise). */
    val conversation: StateFlow<List<HubItem>> = combine(items, reading) { list, item ->
        if (item == null) emptyList() else repository.conversationOf(item, list)
    }.flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    fun readItem(item: HubItem) { readingKey.value = item.key; markSeen(item) }

    /** Opened: the item and, for mail, the rest of its conversation are read. */
    fun markSeen(item: HubItem) = scope.launch {
        repository.conversationOf(item, items.value).forEach { if (it.unread || repository.isMail(it)) repository.markSeen(it) }
    }

    fun closeReader() { readingKey.value = null }
    suspend fun html(item: HubItem) = repository.html(item)

    /** Asks Home to show the Hub (a notification was tapped); [key] opens that item in the reader. */
    private val _showRequests = Channel<Unit>(Channel.CONFLATED)
    val showRequests = _showRequests.receiveAsFlow()
    fun show(key: String?) {
        if (key != null) {
            readingKey.value = key
            // Opened from a notification on a cold start: the Hub may still be loading.
            scope.launch {
                withTimeoutOrNull(5_000) { items.mapNotNull { list -> list.firstOrNull { it.key == key } }.first() }?.let(::markSeen)
            }
        }
        _showRequests.trySend(Unit)
    }

    /** Row tap: read inside the Hub (default) or jump to the app, per Settings. */
    fun tapItem(item: HubItem, activityContext: android.content.Context) {
        if (readInHub.value) readItem(item) else openItem(item, activityContext)
    }

    fun runAction(item: HubItem, action: HubAction) = tryRun {
        if (repository.isMail(item) && action.removes) {
            val thread = repository.conversationOf(item, items.value)
            val removedKeys = mutableSetOf<String>()
            for (m in thread) {
                if (repository.runAction(m, action)) removedKeys += m.key
            }
            if (readingKey.value in removedKeys) closeReader()
        } else if (repository.runAction(item, action) && action.removes) {
            closeReader()
        }
    }

    private val _readInHub = MutableStateFlow(HubSettings.readInHub(app))
    val readInHub: StateFlow<Boolean> = _readInHub.asStateFlow()
    fun setReadInHub(value: Boolean) { _readInHub.value = value; HubSettings.setReadInHub(app, value) }

    private val _retentionDays = MutableStateFlow(HubSettings.retentionDays(app))
    val retentionDays: StateFlow<Int> = _retentionDays.asStateFlow()
    fun setRetentionDays(days: Int) {
        HubSettings.setRetentionDays(app, days)
        _retentionDays.value = days
        scope.launch { repository.trimOlderThan(HubSettings.retentionMs(app)) }
    }

    fun clear() = scope.launch { repository.clear() }

    fun setRead(item: HubItem, read: Boolean) = tryRun { markRead(item, read) }
    private suspend fun markRead(item: HubItem, read: Boolean) {
        if (repository.isMail(item) && read) {
            repository.conversationOf(item, items.value).filter { it.unread }.forEach { repository.setRead(it, true) }
        } else if (item.unread == read) {
            repository.setRead(item, read)
        }
    }

    // --- Delete, with a few seconds to undo: until then nothing changes on the mail server or in the notification shade ---
    private var undoable: List<HubItem> = emptyList()
    private var undoTimer: Job? = null

    /** How many deleted items (conversations count once) Undo would bring back. */
    val undoCount = MutableStateFlow(0)

    fun deleteItem(item: HubItem) = deleteItems(listOf(item))

    private fun deleteItems(list: List<HubItem>) {
        finishDelete() // one undo at a time: the earlier one is final now
        val all = list.flatMap { if (repository.isMail(it)) repository.conversationOf(it, items.value) else listOf(it) }.distinctBy { it.key }
        if (all.isEmpty()) return
        undoable = all
        undoCount.value = list.size
        deleting.value += all.associate { it.key to it.postedAt }
        if (all.any { it.key == readingKey.value }) closeReader()
        undoTimer = scope.launch { delay(UNDO_MS); finishDelete() }
    }

    fun undoDelete() {
        undoTimer?.cancel()
        deleting.value -= undoable.map { it.key }.toSet()
        undoable = emptyList(); undoCount.value = 0
    }

    /** Really deletes what is waiting for an undo. */
    private fun finishDelete() {
        val batch = undoable.sortedBy { repository.isMail(it) } // notifications first: they don't need the network
        undoable = emptyList(); undoCount.value = 0
        if (batch.isEmpty()) return
        scope.launch {
            val gone = mutableSetOf<String>()
            try {
                for (item in batch) { repository.deleteIfUnchanged(item); gone += item.key }
            } catch (e: Exception) {
                message.value = problem(e)
            }
            deleting.value -= batch.map { it.key }.toSet() - gone // not deleted: back in the list
            delay(1_000) // the list still holds the deleted rows for a moment
            deleting.value -= gone
        }
        undoTimer?.cancel()
    }

    fun markAllRead() = scope.launch { repository.markAllRead() }

    fun reply(item: HubItem, text: String, done: (Boolean) -> Unit) = scope.launch {
        val result = try { repository.reply(item, text) } catch (e: Exception) { message.value = problem(e); ReplyResult.FAILED }
        val ok = result != ReplyResult.FAILED
        if (ok && repository.isMail(item)) {
            val outboxResult = if (result == ReplyResult.QUEUED) Outbox.Result.QUEUED else Outbox.Result.SENT
            message.value = sentMessage(outboxResult, "Reply")
        }
        done(ok)
    }

    private fun sentMessage(result: Outbox.Result, what: String) =
        if (result == Outbox.Result.SENT) "$what sent"
        else "No connection: $what waits in the outbox and goes out when you're back online"

    // --- Mail accounts (IMAP / Outlook / Gmail API) ---
    private var lastMailSync = 0L

    /** Called when the Hub is shown; at most once a minute unless [force]. */
    fun syncMail(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (mailAccounts.accounts.value.isEmpty() || (!force && now - lastMailSync < 60_000)) return
        lastMailSync = now
        scope.launch { MailSync.syncAll(app) }
    }

    val mailBusy = MutableStateFlow(false)

    /** Result line for the Settings mail section (sign-in errors, "Added ..."). */
    val mailSettingsMessage = MutableStateFlow<String?>(null)

    fun addImapAccount(account: MailAccount, password: String, done: (String?) -> Unit) = scope.launch {
        mailBusy.value = true
        val error = try {
            SecretStore.put(app, account.id, password)
            MailProvider.of(app, account).test()
            null
        } catch (e: Exception) { problem(e) }
        if (error == null) {
            mailAccounts.save(account); MailSync.sync(app, account); MailSync.schedule(app)
        } else SecretStore.delete(app, account.id)
        mailBusy.value = false
        done(error)
    }

    fun addGmailAccount(email: String, done: (String?) -> Unit) = scope.launch {
        val account = MailAccount(type = MailType.GMAIL, email = email, hidePackage = GMAIL_APP.takeIf { appInstalled(it) })
        mailAccounts.save(account); MailSync.sync(app, account); MailSync.schedule(app)
        done(mailAccounts.get(account.id)?.error)
    }

    /** Browser address that starts Microsoft sign-in (null when no client id is configured in this build). */
    fun microsoftSignInUri(emailHint: String): Uri? =
        if (!MicrosoftAuth.configured) null
        else MicrosoftAuth.startUri(app, emailHint)

    /** The browser came back from Microsoft: finish sign-in and add the account. */
    fun finishMicrosoft(redirect: Uri) = scope.launch {
        mailBusy.value = true
        mailSettingsMessage.value = try {
            val grant = withContext(Dispatchers.IO) { MicrosoftAuth.finish(app, redirect) }
            val account = MailAccount.outlook(grant.email, grant.name)
                .copy(hidePackage = OUTLOOK_APP.takeIf { appInstalled(it) })
            SecretStore.put(app, account.id, grant.refreshToken)
            MicrosoftAuth.remember(account.id, grant)
            MailProvider.of(app, account).test()
            mailAccounts.save(account); MailSync.sync(app, account); MailSync.schedule(app)
            "Added ${grant.email}"
        } catch (e: Exception) { problem(e) }
        mailBusy.value = false
        onOpenSettings()
    }

    fun removeMailAccount(account: MailAccount) = scope.launch {
        mailAccounts.remove(account.id)
        Outbox.purgeAccount(app, account.id)
        repository.removeAccountItems(account)
        MailSync.schedule(app)
        MicrosoftAuth.forget(account.id)
    }

    fun setMailHidePackage(account: MailAccount, pkg: String?) = mailAccounts.update(account.id) { it.copy(hidePackage = pkg) }
    fun setMailNotify(account: MailAccount, on: Boolean) = mailAccounts.update(account.id) { it.copy(notify = on) }
    fun setMailSignature(account: MailAccount, text: String) = mailAccounts.update(account.id) { it.copy(signature = text.trim()) }
    fun syncAccountNow(account: MailAccount) = scope.launch { MailSync.sync(app, account) }

    // --- Agenda strip (upcoming events at the top of the Hub) ---
    val agenda = MutableStateFlow<List<AgendaEvent>>(emptyList())
    val agendaAccess = MutableStateFlow(Agenda.canRead(app))
    val showAgenda = MutableStateFlow(prefs.getBoolean(KEY_AGENDA, true))
    fun setShowAgenda(on: Boolean) {
        showAgenda.value = on
        prefs.edit { putBoolean(KEY_AGENDA, on) }
        refreshAgenda()
    }

    fun refreshAgenda() = scope.launch {
        agendaAccess.value = Agenda.canRead(app)
        agenda.value = if (showAgenda.value) Agenda.upcoming(app) else emptyList()
    }

    // --- Outbox (mail written while offline) ---
    val outboxCount: StateFlow<Int> = repository.outbox.stateIn(scope, SharingStarted.Eagerly, 0)

    /** First problem in the outbox, if a waiting mail failed for good (bad address, account removed...). */
    val outboxProblem = MutableStateFlow<String?>(null)
    fun refreshOutbox() = scope.launch {
        outboxProblem.value = repository.outboxEntries().firstOrNull { it.lastError.startsWith(Outbox.PERMANENT) }
            ?.lastError?.removePrefix(Outbox.PERMANENT)
    }

    fun retryOutbox() = scope.launch { Outbox.retryAll(app); outboxProblem.value = null }
    fun discardOutbox() = scope.launch {
        repository.outboxEntries().forEach { Outbox.discard(app, it) }
        outboxProblem.value = null
    }

    // --- Compose (new, reply all, forward) with a saved draft ---
    /** The compose screen, when open. Changes only when it opens; typing goes to [savedDraft]. */
    val composeDraft = MutableStateFlow<ComposeDraft?>(null)

    /** The draft kept on the device (survives Back, Home and restarts) until sent or discarded. */
    val savedDraft = MutableStateFlow(ComposeDraft.decode(prefs.getString(KEY_DRAFT, null)))
    private var draftSave: Job? = null
    init { scope.launch { DraftFiles.prune(app, savedDraft.value?.attached.orEmpty()) } }

    /** Typing in the compose screen. The files belong to the saved draft, not to the text fields. */
    fun updateDraft(draft: ComposeDraft) = saveDraft(draft.copy(attached = savedDraft.value?.attached.orEmpty()))
    private fun saveDraft(draft: ComposeDraft) {
        savedDraft.value = draft
        draftSave?.cancel()
        draftSave = scope.launch { delay(400); prefs.edit { putString(KEY_DRAFT, draft.encode()) } }
    }

    /** Compose button: reopens the saved draft if there is one. */
    fun compose(defaultAccount: String) {
        // A draft from an account that was removed since moves to the current one.
        val draft = savedDraft.value?.let { d -> if (mailAccounts.get(d.accountId) == null) d.copy(accountId = defaultAccount) else d }
        openCompose(draft ?: ComposeDraft(defaultAccount))
    }

    private fun openCompose(draft: ComposeDraft) {
        val old = savedDraft.value
        if (old != null && old != draft && !old.isEmpty) message.value = "Your earlier draft was replaced"
        if (old != null) deleteFiles(old.attached - draft.attached.toSet())
        composeDraft.value = draft; saveDraft(draft)
    }

    /** Back / Home: closes the screen, keeps the draft (unless nothing was written). */
    fun closeCompose() {
        composeDraft.value = null
        if (savedDraft.value?.isEmpty == true) discardDraft()
    }

    fun discardCompose() { composeDraft.value = null; discardDraft() }
    private fun discardDraft() {
        draftSave?.cancel()
        deleteFiles(savedDraft.value?.attached.orEmpty())
        savedDraft.value = null
        prefs.edit { remove(KEY_DRAFT) }
    }
    private fun deleteFiles(files: List<DraftFile>) { if (files.isNotEmpty()) scope.launch { DraftFiles.delete(files) } }

    /** Files picked in the compose screen: copied in and added to the draft. */
    fun attach(uris: List<Uri>) = tryRun {
        for (uri in uris) {
            val room = DraftFiles.MAX_TOTAL - savedDraft.value?.attached.orEmpty().sumOf { it.size }
            val file = DraftFiles.add(app, uri, room)
            val draft = savedDraft.value
            if (draft == null) { DraftFiles.delete(listOf(file)); return@tryRun } // discarded meanwhile
            saveDraft(draft.copy(attached = draft.attached + file))
        }
    }
    fun detach(file: DraftFile) {
        savedDraft.value?.let { saveDraft(it.copy(attached = it.attached - file)) }
        deleteFiles(listOf(file))
    }

    fun forward(item: HubItem) {
        val meta = MailMeta.decode(item.meta) ?: return
        val date = DateFormat.getDateTimeInstance().format(Date(item.postedAt))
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
        val meta = MailMeta.decode(item.meta) ?: return
        val me = mailAccounts.get(meta.accountId)?.email?.lowercase()
        val to = meta.replyAddresses
        val cc = (meta.to + meta.cc).filter { it.lowercase() != me && it.lowercase() !in to.map(String::lowercase) }.distinctBy { it.lowercase() }
        openCompose(ComposeDraft(
            accountId = meta.accountId, to = to.joinToString(", "), cc = cc.joinToString(", "),
            subject = replySubject(meta.subject),
            body = "\n\n" + repository.quote(item),
            inReplyTo = meta.messageId, references = meta.references, threadId = meta.threadId,
        ))
    }

    /** Reply all is offered when the mail went to more people than this account. */
    fun canReplyAll(item: HubItem): Boolean {
        val meta = MailMeta.decode(item.meta) ?: return false
        val me = mailAccounts.get(meta.accountId)?.email?.lowercase()
        return (meta.to + meta.cc).any { it.lowercase() != me }
    }

    val composeSending = MutableStateFlow(false)

    fun sendCompose(draft: ComposeDraft, done: (Boolean) -> Unit) = scope.launch {
        if (composeSending.value) return@launch
        composeSending.value = true
        val opened = composeDraft.value
        val files = savedDraft.value?.attached.orEmpty()
        val account = mailAccounts.get(draft.accountId)
        var result = Outbox.Result.SENT
        val ok = try {
            if (account == null) throw MailException("That account was removed.")
            val original = draft.forwardKey?.let { k -> items.value.firstOrNull { it.key == k } }
            if (draft.forwardKey != null && draft.forwardedFiles.isNotEmpty() && original == null)
                throw MailException("The original mail is gone, so its attachments can't be forwarded.")
            result = repository.compose(
                account,
                OutgoingMail(
                    to = draft.to, cc = draft.cc, bcc = draft.bcc, subject = draft.subject, body = draft.body,
                    inReplyTo = draft.inReplyTo, references = draft.references, threadId = draft.threadId,
                    attachments = files.map { OutgoingFile(File(it.path), it.name, it.mimeType) },
                ),
                original,
            )
            true
        } catch (e: Exception) { message.value = problem(e); false } finally {
            composeSending.value = false
        }
        if (ok) {
            message.value = sentMessage(result, if (draft.inReplyTo != null) "Reply" else "Mail")
            if ((opened != null && composeDraft.value === opened) || (composeDraft.value == null && savedDraft.value == draft.copy(attached = files))) {
                discardCompose()
            }
        }
        done(ok)
    }

    /** Hands the draft to a mail app (the account's linked app if it has one), for attachments or anything the Hub can't do. */
    fun composeInApp(draft: ComposeDraft) {
        fun list(s: String) = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toTypedArray()
        val intent = Intent(Intent.ACTION_SENDTO, "mailto:".toUri())
            .putExtra(Intent.EXTRA_EMAIL, list(draft.to))
            .putExtra(Intent.EXTRA_CC, list(draft.cc))
            .putExtra(Intent.EXTRA_BCC, list(draft.bcc))
            .putExtra(Intent.EXTRA_SUBJECT, draft.subject)
            .putExtra(Intent.EXTRA_TEXT, draft.body)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        mailAccounts.get(draft.accountId)?.hidePackage?.let { pkg ->
            if (intent.setPackage(pkg).resolveActivity(app.packageManager) == null) intent.setPackage(null)
        }
        try { app.startActivity(intent); discardCompose() }
        catch (_: android.content.ActivityNotFoundException) { message.value = "No mail app on this phone." }
    }

    fun openAttachment(item: HubItem, index: Int) = scope.launch {
        message.value = "Downloading…"
        try {
            val (uri, mime) = repository.attachment(item, index)
            message.value = null
            app.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: MailException) {
            message.value = e.message
        } catch (_: android.content.ActivityNotFoundException) {
            message.value = "No app on this phone opens this kind of file."
        } catch (e: Exception) {
            Log.w("BBDroid", "Attachment failed", e)
            message.value = "Couldn't open the attachment."
        }
    }

    /** Opens a link from a mail in the browser. Only allows http, https and mailto schemes. */
    fun openLink(url: String) {
        val uri = runCatching { url.toUri() }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        if (uri == null || !isSafeMailUrl(url) || scheme !in setOf("http", "https", "mailto")) {
            message.value = "Blocked unsafe link."
            return
        }
        runCatching {
            app.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { message.value = "No app opens this link." }
    }

    val loadingOlder = MutableStateFlow(false)
    fun loadOlderMail() = scope.launch {
        if (loadingOlder.value) return@launch
        loadingOlder.value = true
        try { MailSync.loadOlder(app) } finally { loadingOlder.value = false }
    }

    /**
     * Live mail while the launcher is visible: one watcher per account (IMAP IDLE, else a 2-minute poll).
     * Restarts only when accounts or their servers change, not on every sync timestamp.
     */
    private var mailWatch: Job? = null
    fun startMailWatch() {
        HubSnooze.purgeExpired(app)
        if (mailWatch?.isActive == true) return
        // Anything waiting in the outbox gets another go when the launcher comes back.
        if (outboxCount.value > 0) Outbox.schedule(app)
        refreshOutbox()
        mailWatch = scope.launch {
            mailAccounts.accounts
                .map { list -> list.map { it.copy(lastSync = 0, error = null, window = 0, hasOlder = false, generation = null, notify = true, signature = "") } }
                .distinctUntilChanged()
                .collectLatest { list ->
                    coroutineScope { list.forEach { a -> launch { MailSync.watch(app, a) } } }
                }
        }
    }

    /** The launcher left the screen: no more live mail, and no Undo button to press. */
    fun stopMailWatch() { mailWatch?.cancel(); mailWatch = null; finishDelete() }
    private fun appInstalled(pkg: String) = runCatching { app.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    companion object {
        const val UNDO_MS = 5_000L

        /** A newer message in a deleted chat brings it back. */
        internal fun isDeleted(item: HubItem, deleted: Map<String, Long>) = deleted[item.key]?.let { item.postedAt <= it } == true
        const val OUTLOOK_APP = "com.microsoft.office.outlook"
        const val GMAIL_APP = "com.google.android.gm"
        private const val KEY_DRAFT = "mail_draft"
        private const val KEY_AGENDA = "hub_agenda"
    }
}
