package dev.example.bbdroid.data.mail

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.example.bbdroid.data.hub.HubDatabase
import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.data.hub.MailHtml
import dev.example.bbdroid.domain.HubKind
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "BBDroid"

/** Server details a mailbox item needs for actions and replies; stored in [HubItem.meta]. */
data class MailMeta(
    val accountId: String, val ref: String, val fromAddress: String, val subject: String,
    val messageId: String?, val references: String?, val threadId: String?, val attachments: List<String>,
    val replyTo: List<String> = emptyList(),
    val to: List<String> = emptyList(),
    val cc: List<String> = emptyList(),
    /** Conversation this mail belongs to: Gmail thread, else the first Message-ID in References/In-Reply-To, else its own. */
    val conversation: String = "",
    val hasHtml: Boolean = false,
) {
    /** Where a reply goes: Reply-To if the sender set one (lists, newsletters), else the sender. */
    val replyAddresses get() = replyTo.ifEmpty { listOf(fromAddress) }

    fun encode(): String = JSONObject().put("acct", accountId).put("ref", ref).put("from", fromAddress).put("subject", subject)
        .put("msgId", messageId ?: "").put("refs", references ?: "").put("thread", threadId ?: "")
        .put("files", JSONArray(attachments)).put("replyTo", JSONArray(replyTo)).put("to", JSONArray(to)).put("cc", JSONArray(cc))
        .put("conv", conversation).put("html", hasHtml).toString()

    companion object {
        fun decode(json: String): MailMeta? = if (json.isBlank()) null else runCatching {
            val o = JSONObject(json)
            fun list(name: String) = o.optJSONArray(name)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            MailMeta(
                o.getString("acct"), o.getString("ref"), o.optString("from"), o.optString("subject"),
                o.optString("msgId").ifBlank { null }, o.optString("refs").ifBlank { null }, o.optString("thread").ifBlank { null },
                list("files"), list("replyTo"), list("to"), list("cc"), o.optString("conv"), o.optBoolean("html"),
            )
        }.getOrNull()

        fun conversationOf(m: MailMsg): String = m.threadId
            ?: m.references?.trim()?.split(Regex("\\s+"))?.firstOrNull { it.startsWith("<") }
            ?: m.inReplyTo?.trim()?.takeIf { it.startsWith("<") }
            ?: m.messageId
            ?: m.ref
    }
}

/** Pulls each account's newest inbox mail into the Hub. Server is the source of truth for read/unread. */
object MailSync {
    private val lock = Mutex()

    suspend fun syncAll(context: Context) = MailAccounts.get(context).accounts.value.forEach { sync(context, it) }

    suspend fun sync(context: Context, account: MailAccount): Boolean = lock.withLock {
        val accounts = MailAccounts.get(context)
        val dao = HubDatabase.get(context).dao()
        try {
            val existing = dao.byPackage(account.hubPackage).associateBy { MailMeta.decode(it.meta)?.ref }
            val inbox = MailProvider.of(context, account).inbox(account.window, existing.keys.filterNotNull().toSet())
            // The server renumbered the mailbox (IMAP UIDVALIDITY changed): every stored ref now points at the wrong mail.
            val renumbered = inbox.generation != null && account.generation != null && inbox.generation != account.generation
            if (renumbered) {
                Log.i(TAG, "Mail sync ${account.id}: mailbox renumbered, reloading")
                dao.deleteByPackage(account.hubPackage)
                return@withLock syncAgainWithBodies(context, account, inbox.generation)
            }
            val fresh = mutableListOf<HubItem>()
            for (m in inbox.messages) {
                val previous = existing[m.ref]
                val item = toItem(account, m, previous)
                dao.upsert(item)
                if (m.html != null) dao.upsertHtml(MailHtml(item.key, m.html))
                if (previous == null && !m.seen) fresh += item
            }
            // The Hub shows exactly the newest [window] inbox mails: anything else (archived or deleted elsewhere, or pushed
            // out of the window by newer mail) leaves the Hub.
            val fetched = inbox.messages.map { it.ref }.toSet()
            val gone = existing.filter { (ref, _) -> ref == null || ref !in fetched }.map { it.value.key }
            if (gone.isNotEmpty()) dao.deleteKeys(gone)
            accounts.update(account.id) {
                it.copy(
                    lastSync = System.currentTimeMillis(), error = null,
                    hasOlder = inbox.messages.size >= account.window, generation = inbox.generation,
                )
            }
            // No alert for the first sync of an account (that's the existing inbox, not news).
            if (account.lastSync > 0 && fresh.isNotEmpty()) MailNotifier.notifyNew(context, account, fresh)
            Log.i(TAG, "Mail sync ${account.id}: ${inbox.messages.size} messages, ${fresh.size} new, ${gone.size} removed")
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w(TAG, "Mail sync ${account.id} failed: ${e.message}")
            accounts.update(account.id) { it.copy(error = e.message ?: "Sync failed") }
            false
        }
    }

    /** After a renumbering the first fetch skipped bodies for refs we used to know; fetch again with none known. */
    private suspend fun syncAgainWithBodies(context: Context, account: MailAccount, generation: String?): Boolean {
        val dao = HubDatabase.get(context).dao()
        return try {
            val inbox = MailProvider.of(context, account).inbox(account.window, emptySet())
            for (m in inbox.messages) {
                val item = toItem(account, m, null)
                dao.upsert(item)
                if (m.html != null) dao.upsertHtml(MailHtml(item.key, m.html))
            }
            MailAccounts.get(context).update(account.id) {
                it.copy(lastSync = System.currentTimeMillis(), error = null, hasOlder = inbox.messages.size >= account.window, generation = generation)
            }
            true
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            MailAccounts.get(context).update(account.id) { it.copy(error = e.message ?: "Sync failed") }
            false
        }
    }

    private fun toItem(account: MailAccount, m: MailMsg, previous: HubItem?): HubItem {
        val body = m.body ?: previous?.body.orEmpty()
        val old = MailMeta.decode(previous?.meta.orEmpty())
        val fresh = m.body != null
        return HubItem(
            key = "${account.hubPackage}:${m.ref}",
            packageName = account.hubPackage,
            title = m.fromName.ifBlank { m.fromAddress },
            text = m.subject.ifBlank { "(no subject)" } + "\n" + preview(body),
            postedAt = m.receivedAt,
            kind = HubKind.MAIL.name,
            unread = !m.seen,
            active = true,
            body = body,
            account = account.email,
            meta = MailMeta(
                account.id, m.ref, m.fromAddress, m.subject, m.messageId, m.references, m.threadId,
                attachments = if (fresh) m.attachments else old?.attachments.orEmpty(),
                replyTo = if (fresh) m.replyTo else old?.replyTo.orEmpty(),
                to = if (fresh) m.to else old?.to.orEmpty(),
                cc = if (fresh) m.cc else old?.cc.orEmpty(),
                conversation = if (fresh) MailMeta.conversationOf(m) else old?.conversation ?: MailMeta.conversationOf(m),
                hasHtml = if (fresh) m.html != null else old?.hasHtml ?: false,
            ).encode(),
        )
    }

    private fun preview(body: String) = body.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith(">") }
        .take(3).joinToString(" ").take(160)

    /** Shows [MailAccount.WINDOW_STEP] more older mails for every account (up to [MailAccount.MAX_WINDOW]) and syncs. */
    suspend fun loadOlder(context: Context) {
        val accounts = MailAccounts.get(context)
        accounts.accounts.value.filter { it.hasOlder }.forEach { a ->
            accounts.update(a.id) { it.copy(window = (it.window + MailAccount.WINDOW_STEP).coerceAtMost(MailAccount.MAX_WINDOW)) }
        }
        syncAll(context)
    }

    /**
     * Live updates while the caller's scope is active (the launcher is on screen): IMAP accounts hold an IDLE
     * connection and sync when the inbox changes; servers without IDLE and Gmail are polled every 2 minutes.
     * Background updates stay with the 15-minute worker.
     */
    suspend fun watch(context: Context, account: MailAccount): Unit = coroutineScope {
        val changes = Channel<Unit>(Channel.CONFLATED)
        launch { for (c in changes) { delay(1500); sync(context, MailAccounts.get(context).get(account.id) ?: return@launch) } }
        var backoff = 30_000L
        while (isActive) {
            val started = System.currentTimeMillis()
            val pushed = runCatching { MailProvider.of(context, account).watch { changes.trySend(Unit) } }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; Log.i(TAG, "Mail push ${account.id}: ${it.message}") }
                .getOrDefault(true)
            if (!pushed) { delay(POLL_MS); changes.trySend(Unit); continue }
            // Connection ended: catch up on anything missed, then reconnect with backoff (max 5 min).
            changes.trySend(Unit)
            if (System.currentTimeMillis() - started > 120_000L) backoff = 30_000L // it had been working: retry soon
            delay(backoff); backoff = (backoff * 2).coerceAtMost(300_000L)
        }
    }

    private const val POLL_MS = 120_000L

    /** Every 15 minutes (WorkManager's minimum) while any account exists and there's a network. */
    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        if (MailAccounts.get(context).accounts.value.isEmpty()) { wm.cancelUniqueWork(WORK); return }
        val request = PeriodicWorkRequestBuilder<MailSyncWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private const val WORK = "mail-sync"
}

class MailSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result { MailSync.syncAll(applicationContext); return Result.success() }
}
