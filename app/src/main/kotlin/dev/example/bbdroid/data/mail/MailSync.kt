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
    const val INBOX_LIMIT = 40
    private val lock = Mutex()

    suspend fun syncAll(context: Context) = MailAccounts.get(context).accounts.value.forEach { sync(context, it) }

    suspend fun sync(context: Context, account: MailAccount): Boolean = lock.withLock {
        val accounts = MailAccounts.get(context)
        val dao = HubDatabase.get(context).dao()
        try {
            val existing = dao.byPackage(account.hubPackage).associateBy { MailMeta.decode(it.meta)?.ref }
            val messages = MailProvider.of(context, account).inbox(INBOX_LIMIT, existing.keys.filterNotNull().toSet())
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
            val oldest = if (messages.size < INBOX_LIMIT) Long.MIN_VALUE else messages.minOf { it.receivedAt }
            val gone = existing.filter { (ref, item) -> ref != null && ref !in fetched && item.postedAt >= oldest }.map { it.value.key }
            if (gone.isNotEmpty()) dao.deleteKeys(gone)
            accounts.update(account.id) { it.copy(lastSync = System.currentTimeMillis(), error = null) }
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
