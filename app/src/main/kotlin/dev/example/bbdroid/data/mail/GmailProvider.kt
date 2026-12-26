package dev.example.bbdroid.data.mail

import android.accounts.Account
import android.content.Context
import android.util.Base64
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import jakarta.mail.Session
import jakarta.mail.internet.InternetAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Properties
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google sign-in for the Gmail API (Google Identity Services AuthorizationClient). Works only once an Android OAuth
 * client for this app's package name + signing certificate exists in a Google Cloud project: see docs/runbooks/gmail-api-setup.md.
 */
object GmailAuth {
    /** Read, label (read/unread, archive), trash and send. Not permanent delete. */
    const val SCOPE = "https://www.googleapis.com/auth/gmail.modify"

    fun request(email: String? = null): AuthorizationRequest = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope(SCOPE)))
        .apply { if (email != null) setAccount(Account(email, "com.google")) }
        .build()

    fun authorize(context: Context, email: String? = null): Task<AuthorizationResult> =
        Identity.getAuthorizationClient(context).authorize(request(email))

    fun resultFromIntent(context: Context, data: android.content.Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)

    /** The signed-in mailbox's address, using a token from the sign-in result. */
    suspend fun profileEmail(accessToken: String): String = withContext(Dispatchers.IO) {
        val conn = URL("https://gmail.googleapis.com/gmail/v1/users/me/profile").openConnection() as HttpURLConnection
        try {
            conn.setRequestProperty("Authorization", "Bearer $accessToken")
            conn.connectTimeout = 15_000; conn.readTimeout = 30_000
            if (conn.responseCode != 200) throw MailException("Gmail refused access (HTTP ${conn.responseCode}). Is the Gmail API enabled in the Cloud project?")
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getString("emailAddress")
        } catch (e: java.io.IOException) {
            throw MailException("Can't reach Gmail (${e.message?.take(80)})", e, retryable = true)
        } finally { conn.disconnect() }
    }

    /** Fresh access token without UI; throws if the user must sign in again. */
    suspend fun token(context: Context, email: String): String {
        val result = authorize(context, email).await()
        if (result.hasResolution()) throw MailException("Google needs you to sign in again: Settings > Mail accounts.")
        return result.accessToken ?: throw MailException("Google sign-in returned no access.")
    }
}

internal suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(MailException(gmailError(it), it, retryable = isGoogleOffline(it))) }
    addOnCanceledListener { cont.cancel() }
}

/** Play services couldn't reach Google: worth trying again later (so the mail waits in the outbox). */
internal fun isGoogleOffline(e: Exception): Boolean = (e as? com.google.android.gms.common.api.ApiException)?.statusCode in
    setOf(com.google.android.gms.common.api.CommonStatusCodes.NETWORK_ERROR, com.google.android.gms.common.api.CommonStatusCodes.TIMEOUT)

/** Google asks to slow down, or has a problem of its own. */
internal fun isRetryableHttp(code: Int): Boolean = code == 429 || code == 503

internal fun gmailError(e: Exception): String {
    val text = e.message.orEmpty()
    return when {
        // Status 10 = DEVELOPER_ERROR: no OAuth client matches this package + certificate.
        text.startsWith("10:") || "DEVELOPER_ERROR" in text ->
            "Gmail sign-in isn't set up for this build yet (no matching OAuth client). See docs/runbooks/gmail-api-setup.md."
        else -> "Google sign-in failed: ${text.take(120)}"
    }
}

/** Gmail REST API over plain HTTPS (no Google API client library, to keep the app small). */
class GmailProvider(private val context: Context, private val account: MailAccount) : MailProvider {

    private suspend fun call(method: String, path: String, body: JSONObject? = null): JSONObject =
        try { callOnce(method, path, body) } catch (e: TokenRejected) {
            // A cached token can go bad before it expires: clear it and ask again (Google's documented recovery).
            runCatching { Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(e.token).build()).await() }
            try { callOnce(method, path, body) } catch (again: TokenRejected) {
                throw MailException("Google needs you to sign in again: Settings > Mail accounts.", again)
            }
        }

    private class TokenRejected(val token: String) : Exception()

    private suspend fun callOnce(method: String, path: String, body: JSONObject?): JSONObject = withContext(Dispatchers.IO) {
        val token = GmailAuth.token(context, account.email)
        val conn = URL("https://gmail.googleapis.com/gmail/v1/users/me/$path").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = conn.responseCode
            if (code == 401) throw TokenRejected(token)
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val message = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault("HTTP $code")
                throw MailException("Gmail: $message", retryable = isRetryableHttp(code))
            }
            if (text.isBlank()) JSONObject() else JSONObject(text)
        } catch (e: java.io.IOException) {
            throw MailException("Can't reach Gmail (${e.message?.take(80)})", e, retryable = true)
        } finally { conn.disconnect() }
    }

    suspend fun profileEmail(): String = call("GET", "profile").getString("emailAddress")

    override suspend fun test() { profileEmail() }

    override suspend fun inbox(limit: Int, known: Set<String>): Inbox {
        // Gmail pages at most 500 ids per call; the Hub's window is at most 400.
        val ids = call("GET", "messages?labelIds=INBOX&maxResults=${limit.coerceAtMost(500)}").optJSONArray("messages").objects().map { it.getString("id") }
        val sem = Semaphore(8)
        val messages = coroutineScope {
            ids.map { id ->
                async {
                    sem.withPermit {
                        val format = if (id in known) "metadata&metadataHeaders=From&metadataHeaders=Subject" else "full"
                        parse(call("GET", "messages/$id?format=$format"), withBody = id !in known)
                    }
                }
            }.awaitAll()
        }
        return Inbox(messages, generation = null) // Gmail ids never change
    }

    private fun parse(m: JSONObject, withBody: Boolean): MailMsg {
        val payload = m.optJSONObject("payload") ?: JSONObject()
        val headers = payload.optJSONArray("headers").objects().associate { it.getString("name").lowercase() to it.getString("value") }
        val from = runCatching { InternetAddress(headers["from"].orEmpty()) }.getOrNull()
        var plain: String? = null
        var html: String? = null
        val files = if (!withBody) emptyList() else attachmentParts(payload) { p ->
            val data = p.optJSONObject("body")?.optString("data").orEmpty()
            when {
                data.isEmpty() -> Unit
                p.optString("mimeType") == "text/plain" && plain == null -> plain = decode(data)
                p.optString("mimeType") == "text/html" && html == null -> html = decode(data)
            }
        }.map { it.optString("filename") }
        val labels = m.optJSONArray("labelIds").strings()
        return MailMsg(
            ref = m.getString("id"),
            fromName = from?.personal ?: from?.address ?: headers["from"].orEmpty(),
            fromAddress = from?.address.orEmpty(),
            subject = headers["subject"].orEmpty(),
            body = if (withBody) plain?.trim() ?: html?.let(::htmlToText) ?: m.optString("snippet") else null,
            receivedAt = m.optString("internalDate").toLongOrNull() ?: 0L,
            seen = "UNREAD" !in labels,
            messageId = headers["message-id"],
            references = headers["references"],
            inReplyTo = headers["in-reply-to"],
            html = if (withBody) html else null,
            replyTo = addresses(headers["reply-to"]).filter { it != from?.address },
            to = addresses(headers["to"]),
            cc = addresses(headers["cc"]),
            threadId = m.optString("threadId").ifBlank { null },
            attachments = files,
        )
    }

    /** Attachments in document order (how the Hub numbers them); [onText] sees every other part. */
    private fun attachmentParts(root: JSONObject, onText: (JSONObject) -> Unit = {}): List<JSONObject> {
        val out = mutableListOf<JSONObject>()
        fun walk(p: JSONObject) {
            if (p.optString("filename").isNotBlank()) out += p else onText(p)
            p.optJSONArray("parts").objects().forEach(::walk)
        }
        walk(root)
        return out
    }

    override suspend fun downloadAttachment(ref: String, index: Int, dest: java.io.File): String {
        val part = attachmentParts(call("GET", "messages/$ref?format=full").optJSONObject("payload") ?: JSONObject()).getOrNull(index)
            ?: throw MailException("Attachment not found.")
        val body = part.optJSONObject("body") ?: JSONObject()
        // Small attachments come inline; bigger ones by id.
        val data = body.optString("data").ifEmpty {
            call("GET", "messages/$ref/attachments/${body.getString("attachmentId")}").getString("data")
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            dest.parentFile?.mkdirs()
            try {
                dest.outputStream().use { decodeBase64UrlToStream(data, it) }
            } catch (e: Exception) {
                dest.delete()
                throw e
            }
        }
        return part.optString("mimeType").ifBlank { "application/octet-stream" }
    }

    private fun addresses(header: String?): List<String> =
        if (header.isNullOrBlank()) emptyList() else runCatching { addressList(InternetAddress.parseHeader(header, false)) }.getOrDefault(emptyList())

    private fun decode(data: String) = String(Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))

    private suspend fun modify(ref: String, add: List<String> = emptyList(), remove: List<String> = emptyList()) {
        call("POST", "messages/$ref/modify", JSONObject().put("addLabelIds", JSONArray(add)).put("removeLabelIds", JSONArray(remove)))
    }

    override suspend fun setSeen(ref: String, seen: Boolean) =
        if (seen) modify(ref, remove = listOf("UNREAD")) else modify(ref, add = listOf("UNREAD"))

    override suspend fun archive(ref: String): Boolean { modify(ref, remove = listOf("INBOX")); return true }

    override suspend fun delete(ref: String) { call("POST", "messages/$ref/trash") }

    override suspend fun send(mail: OutgoingMail) {
        val message = composeMessage(Session.getInstance(Properties()), account, mail)
        val raw = try { ByteArrayOutputStream().also { message.writeTo(it) }.toByteArray() } catch (e: Exception) {
            throw MailException("Not sent: couldn't read an attachment (${e.message?.take(100)})", e)
        }
        if (raw.size < SIMPLE_SEND_LIMIT) {
            val json = JSONObject().put("raw", Base64.encodeToString(raw, Base64.URL_SAFE or Base64.NO_WRAP))
            if (mail.threadId != null) json.put("threadId", mail.threadId)
            call("POST", "messages/send", json)
        } else upload(raw, mail.threadId)
    }

    /**
     * Big mails (forwarded attachments): the JSON send above is capped by Google at about 5 MB, so these go to the
     * upload endpoint as multipart/related (JSON metadata + the RFC 822 message), which takes up to 35 MB.
     */
    private suspend fun upload(raw: ByteArray, threadId: String?, retried: Boolean = false): Unit = withContext(Dispatchers.IO) {
        val token = GmailAuth.token(context, account.email)
        val boundary = "bbdroid-" + java.util.UUID.randomUUID()
        val meta = JSONObject().apply { if (threadId != null) put("threadId", threadId) }.toString()
        val conn = URL("https://gmail.googleapis.com/upload/gmail/v1/users/me/messages/send?uploadType=multipart")
            .openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"; conn.doOutput = true
            conn.connectTimeout = 15_000; conn.readTimeout = 120_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
            conn.outputStream.use { out ->
                out.write("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$meta\r\n".toByteArray())
                out.write("--$boundary\r\nContent-Type: message/rfc822\r\n\r\n".toByteArray())
                out.write(raw)
                out.write("\r\n--$boundary--\r\n".toByteArray())
            }
            val code = conn.responseCode
            if (code == 401 && !retried) {
                runCatching { Identity.getAuthorizationClient(context).clearToken(ClearTokenRequest.builder().setToken(token).build()).await() }
                return@withContext upload(raw, threadId, retried = true)
            }
            if (code !in 200..299) {
                val text = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val message = runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrDefault("HTTP $code")
                throw MailException("Gmail: $message", retryable = isRetryableHttp(code))
            }
        } catch (e: java.io.IOException) {
            throw MailException("Can't reach Gmail (${e.message?.take(80)})", e, retryable = true)
        } finally { conn.disconnect() }
    }

    private companion object { const val SIMPLE_SEND_LIMIT = 4_000_000 } // raw bytes; base64 grows it by a third
}

private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }
