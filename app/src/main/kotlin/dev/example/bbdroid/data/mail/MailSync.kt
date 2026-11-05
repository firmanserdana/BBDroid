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
) {
    fun encode(): String = JSONObject().put("acct", accountId).put("ref", ref).put("from", fromAddress).put("subject", subject)
        .put("msgId", messageId ?: "").put("refs", references ?: "").put("thread", threadId ?: "")
        .put("files", JSONArray(attachments)).toString()

    companion object {
        fun decode(json: String): MailMeta? = if (json.isBlank()) null else runCatching {
            val o = JSONObject(json)
            val files = o.optJSONArray("files")
            MailMeta(
                o.getString("acct"), o.getString("ref"), o.optString("from"), o.optString("subject"),
                o.optString("msgId").ifBlank { null }, o.optString("refs").ifBlank { null }, o.optString("thread").ifBlank { null },
                if (files == null) emptyList() else (0 until files.length()).map { files.getString(it) },
            )
        }.getOrNull()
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
            val messages = MailProvider.of(context, account).inbox(account.window, existing.keys.filterNotNull().toSet())
            for (m in messages) {
                val previous = existing[m.ref]
                val body = m.body ?: previous?.body.orEmpty()
                dao.upsert(
                    HubItem(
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
                        meta = MailMeta(account.id, m.ref, m.fromAddress, m.subject, m.messageId, m.references, m.threadId,
                            if (m.body != null) m.attachments else MailMeta.decode(previous?.meta.orEmpty())?.attachments.orEmpty()).encode(),
                    ),
                )
            }
            // Gone from the inbox (archived/deleted elsewhere) within the window we fetched: remove from the Hub too.
            val fetched = messages.map { it.ref }.toSet()
            val oldest = if (messages.size < account.window) Long.MIN_VALUE else messages.minOf { it.receivedAt }
            val gone = existing.filter { (ref, item) -> ref != null && ref !in fetched && item.postedAt >= oldest }.map { it.value.key }
            if (gone.isNotEmpty()) dao.deleteKeys(gone)
            accounts.update(account.id) {
                it.copy(lastSync = System.currentTimeMillis(), error = null, hasOlder = messages.size >= account.window)
            }
            Log.i(TAG, "Mail sync ${account.id}: ${messages.size} messages, ${gone.size} removed")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Mail sync ${account.id} failed: ${e.message}")
            accounts.update(account.id) { it.copy(error = e.message ?: "Sync failed") }
            false
        }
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
