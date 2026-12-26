package dev.example.bbdroid.data.mail

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.example.bbdroid.data.hub.HubDatabase
import dev.example.bbdroid.data.hub.OutboxEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

private const val TAG = "BBDroid"

/**
 * Mail that couldn't go out because the network or server was unreachable waits here and is sent by [OutboxWorker]
 * as soon as there's a connection. Attachments are copied into the app's files dir (the attachment cache is pruned).
 * Errors that won't fix themselves (bad address, refused sign-in) are not queued: the user sees them right away.
 */
object Outbox {
    enum class Result { SENT, QUEUED }

    /** Entries that failed for a reason retrying won't fix are kept with this prefix so the Hub can show them. */
    const val PERMANENT = "!"
    private const val WORK = "mail-outbox"
    private const val MAX_ATTEMPTS = 20
    private val flushLock = Mutex()

    suspend fun send(context: Context, account: MailAccount, mail: OutgoingMail): Result {
        try {
            MailProvider.of(context, account).send(mail)
            return Result.SENT
        } catch (e: MailException) {
            if (!e.retryable) throw e
            queue(context, account.id, mail)
            Log.i(TAG, "Outbox: queued mail for ${account.id} (${e.message})")
            return Result.QUEUED
        }
    }

    private suspend fun queue(context: Context, accountId: String, mail: OutgoingMail) {
        val dir = File(context.filesDir, "outbox/${java.util.UUID.randomUUID()}").apply { mkdirs() }
        val kept = mail.attachments.mapIndexed { i, f -> f.copy(file = f.file.copyTo(File(dir, "$i-${f.file.name}"), overwrite = true)) }
        HubDatabase.get(context).dao().queue(OutboxEntry(accountId = accountId, payload = encode(mail.copy(attachments = kept), dir)))
        schedule(context)
    }

    fun schedule(context: Context) {
        val request = OneTimeWorkRequestBuilder<OutboxWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // Never REPLACE: cancelling a running flush mid-send could send the same mail twice. A queued run picks up
        // everything waiting; a running one gets a follow-up run chained after it.
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Sends what's waiting. True when something retryable is still left (the worker then retries with backoff). */
    suspend fun flush(context: Context): Boolean = flushLock.withLock {
        val dao = HubDatabase.get(context).dao()
        val accounts = MailAccounts.get(context)
        var retryLater = false
        for (entry in dao.outbox()) {
            if (entry.lastError.startsWith(PERMANENT)) continue
            val account = accounts.get(entry.accountId)
            if (account == null) { dao.failed(entry.id, "${PERMANENT}The account was removed."); continue }
            try {
                val (mail, dir) = decode(entry.payload)
                MailProvider.of(context, account).send(mail)
                dao.unqueue(entry.id)
                dir?.deleteRecursively()
                Log.i(TAG, "Outbox: sent queued mail ${entry.id}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: MailException) {
                val permanent = !e.retryable || entry.attempts + 1 >= MAX_ATTEMPTS
                dao.failed(entry.id, (if (permanent) PERMANENT else "") + (e.message ?: "Not sent"))
                if (!permanent) retryLater = true
            } catch (e: Exception) {
                Log.w(TAG, "Outbox: permanent error on entry ${entry.id}", e)
                dao.failed(entry.id, "${PERMANENT}${e.message ?: "Couldn't send"}")
            }
        }
        retryLater
    }

    /** Removes a waiting mail (user discarded it). */
    suspend fun discard(context: Context, entry: OutboxEntry) = flushLock.withLock {
        HubDatabase.get(context).dao().unqueue(entry.id)
        runCatching { decode(entry.payload).second?.deleteRecursively() }
    }

    /** Removes any queued mail and copied attachments belonging to a deleted account. */
    suspend fun purgeAccount(context: Context, accountId: String) = flushLock.withLock {
        val dao = HubDatabase.get(context).dao()
        dao.outbox().filter { it.accountId == accountId }.forEach { entry ->
            dao.unqueue(entry.id)
            runCatching { decode(entry.payload).second?.deleteRecursively() }
        }
    }

    /** Gives failed mail another go (user tapped Retry). */
    suspend fun retryAll(context: Context) {
        flushLock.withLock {
            val dao = HubDatabase.get(context).dao()
            dao.outbox().filter { it.lastError.startsWith(PERMANENT) }.forEach { e ->
                dao.unqueue(e.id); dao.queue(e.copy(id = 0, attempts = 0, lastError = ""))
            }
        }
        schedule(context)
    }

    internal fun encode(mail: OutgoingMail, dir: File?): String = JSONObject()
        .put("to", mail.to).put("cc", mail.cc).put("bcc", mail.bcc).put("subject", mail.subject).put("body", mail.body)
        .put("inReplyTo", mail.inReplyTo ?: "").put("references", mail.references ?: "").put("threadId", mail.threadId ?: "")
        .put("dir", dir?.path ?: "")
        .put("files", JSONArray(mail.attachments.map { JSONObject().put("path", it.file.path).put("name", it.name).put("mime", it.mimeType) }))
        .toString()

    internal fun decode(json: String): Pair<OutgoingMail, File?> {
        val o = JSONObject(json)
        val files = o.optJSONArray("files")
        val attachments = if (files == null) emptyList() else (0 until files.length()).map {
            val f = files.getJSONObject(it)
            OutgoingFile(File(f.getString("path")), f.getString("name"), f.getString("mime"))
        }
        return OutgoingMail(
            to = o.getString("to"), subject = o.optString("subject"), body = o.optString("body"),
            cc = o.optString("cc"), bcc = o.optString("bcc"),
            inReplyTo = o.optString("inReplyTo").ifBlank { null }, references = o.optString("references").ifBlank { null },
            threadId = o.optString("threadId").ifBlank { null }, attachments = attachments,
        ) to o.optString("dir").ifBlank { null }?.let(::File)
    }
}

class OutboxWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (Outbox.flush(applicationContext)) Result.retry() else Result.success()
}
