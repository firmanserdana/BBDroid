package dev.example.bbdroid.data.mail

import android.content.Context

/** One inbox message as a provider returns it. [body] is null when the caller already has it (saves bandwidth). */
data class MailMsg(
    val ref: String,               // IMAP UID or Gmail message id
    val fromName: String,
    val fromAddress: String,
    val subject: String,
    val body: String?,
    val receivedAt: Long,
    val seen: Boolean,
    val messageId: String? = null,
    val references: String? = null,
    val threadId: String? = null,
    val attachments: List<String> = emptyList(),
    /** HTML version of the body when the mail has one (null when [body] is null). */
    val html: String? = null,
    val replyTo: List<String> = emptyList(),
    val to: List<String> = emptyList(),
    val cc: List<String> = emptyList(),
    val inReplyTo: String? = null,
)

/**
 * One sync's view of the inbox. [generation] changes when the server renumbers the mailbox (IMAP UIDVALIDITY), which
 * makes every stored ref meaningless; null when the provider has no such concept.
 */
data class Inbox(val messages: List<MailMsg>, val generation: String?)

/** A file to attach to an outgoing mail. */
data class OutgoingFile(val file: java.io.File, val name: String, val mimeType: String)

/** A mail to send. Address fields hold comma-separated addresses. */
data class OutgoingMail(
    val to: String,
    val subject: String,
    val body: String,
    val cc: String = "",
    val bcc: String = "",
    val inReplyTo: String? = null,
    val references: String? = null,
    val threadId: String? = null,
    val attachments: List<OutgoingFile> = emptyList(),
)

/** [retryable]: the network or server was unreachable, so trying again later can work (the outbox does). */
class MailException(message: String, cause: Throwable? = null, val retryable: Boolean = false) : Exception(message, cause)

/** What the Hub can do with a mailbox. All calls do network I/O; call off the main thread. */
interface MailProvider {
    /** Signs in (and checks sending, where possible). Throws [MailException] with a user-readable message. */
    suspend fun test()
    /** Newest [limit] inbox messages, newest first. Bodies are fetched only for refs not in [known]. */
    suspend fun inbox(limit: Int, known: Set<String>): Inbox
    suspend fun setSeen(ref: String, seen: Boolean)
    /** False when the server has no archive. */
    suspend fun archive(ref: String): Boolean
    suspend fun delete(ref: String)
    suspend fun send(mail: OutgoingMail)
    /**
     * Saves attachment number [index] (in the order of [MailMsg.attachments]) of message [ref] into [dest].
     * Returns its MIME type.
     */
    suspend fun downloadAttachment(ref: String, index: Int, dest: java.io.File): String
    /**
     * Keeps a connection open and calls [onChange] whenever the inbox changes, until cancelled or the connection drops
     * (then it throws). Returns false at once if the server can't push.
     */
    suspend fun watch(onChange: () -> Unit): Boolean = false

    companion object {
        fun of(context: Context, account: MailAccount): MailProvider = when (account.type) {
            MailType.IMAP -> ImapProvider(account) { SecretStore.get(context, account.id) ?: throw MailException("Password missing. Remove the account and add it again.") }
            MailType.OUTLOOK -> ImapProvider(account, oauth = true) { MicrosoftAuth.accessToken(context, account) }
            MailType.GMAIL -> GmailProvider(context, account)
        }
    }
}

private val QUOTE_START = Regex("^(On .+ wrote:|-{5,} Forwarded message -{5,})$", RegexOption.MULTILINE)

/** [body] with [signature] under what was written, above a quoted or forwarded original. */
internal fun withSignature(body: String, signature: String): String {
    if (signature.isBlank()) return body
    val sign = "-- \n${signature.trim()}" // "-- " on its own line: mail apps recognise it as a signature
    val quote = QUOTE_START.find(body)?.range?.first ?: return "${body.trimEnd()}\n\n$sign"
    return "${body.substring(0, quote).trimEnd()}\n\n$sign\n\n${body.substring(quote)}"
}

/** Typed, comma-separated addresses in clean form, or null if one is unusable (the parser accepts a bare "ann"). */
internal fun checkedAddresses(typed: String): String? =
    runCatching { jakarta.mail.internet.InternetAddress.parse(typed, true) }.getOrNull()
        ?.takeIf { list -> list.isNotEmpty() && list.all { it.isGroup || '@' in it.address.orEmpty() } }
        ?.joinToString(", ") { it.toString() }

/** Addresses in a header as plain "a@b" strings. */
internal fun addressList(header: Array<out jakarta.mail.Address>?): List<String> =
    header.orEmpty().mapNotNull { (it as? jakarta.mail.internet.InternetAddress)?.address }

/** Plain text for the Hub from an HTML mail: drops style/script, keeps paragraphs and links' text. */
internal fun htmlToText(html: String): String {
    val cleaned = html.replace(Regex("(?is)<(style|script|head)[^>]*>.*?</\\1>"), "")
    return android.text.Html.fromHtml(cleaned, android.text.Html.FROM_HTML_MODE_COMPACT).toString()
        .replace("￼", "")
        .replace(Regex("[ \\t\\u00A0]+\n"), "\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

internal fun replySubject(subject: String) = if (subject.startsWith("re:", ignoreCase = true)) subject else "Re: $subject"

/** Schemes a mail link is allowed to open in an external app. Blocks intent:, file:, content:, javascript:, custom schemes. */
internal fun isSafeMailUrl(url: String): Boolean {
    val trimmed = url.trim()
    val colon = trimmed.indexOf(':')
    if (colon <= 0) return false
    if (trimmed.any { it.isISOControl() }) return false
    val scheme = trimmed.substring(0, colon).lowercase()
    return scheme == "http" || scheme == "https" || scheme == "mailto"
}

internal const val MAX_ATTACHMENT_DOWNLOAD_BYTES = 25L * 1024L * 1024L

/** Copies [input] to [output] using an 8 KB buffer, throwing [MailException] if total exceeds [maxBytes]. */
internal fun copyBounded(
    input: java.io.InputStream,
    output: java.io.OutputStream,
    maxBytes: Long = MAX_ATTACHMENT_DOWNLOAD_BYTES,
): Long {
    val buffer = ByteArray(8 * 1024)
    var total = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        total += read
        if (total > maxBytes) {
            throw MailException("Attachment is too large to download (over ${maxBytes / (1024 * 1024)} MB).")
        }
        output.write(buffer, 0, read)
    }
    return total
}

/** Streams unpadded URL-safe Base64 to [output] with a byte limit, avoiding a full decoded [ByteArray] in RAM. */
internal fun decodeBase64UrlToStream(
    base64Url: String,
    output: java.io.OutputStream,
    maxBytes: Long = MAX_ATTACHMENT_DOWNLOAD_BYTES,
): Long = java.util.Base64.getUrlDecoder()
    .wrap(base64Url.byteInputStream(Charsets.US_ASCII))
    .use { decoded -> copyBounded(decoded, output, maxBytes) }
