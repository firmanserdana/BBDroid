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
)

/** A file to attach to an outgoing mail. */
data class OutgoingFile(val file: java.io.File, val name: String, val mimeType: String)

class MailException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** What the Hub can do with a mailbox. All calls do network I/O; call off the main thread. */
interface MailProvider {
    /** Signs in (and checks sending, where possible). Throws [MailException] with a user-readable message. */
    suspend fun test()
    /** Newest [limit] inbox messages, newest first. Bodies are fetched only for refs not in [known]. */
    suspend fun inbox(limit: Int, known: Set<String>): List<MailMsg>
    suspend fun setSeen(ref: String, seen: Boolean)
    /** False when the server has no archive. */
    suspend fun archive(ref: String): Boolean
    suspend fun delete(ref: String)
    suspend fun send(
        to: String, subject: String, body: String, inReplyTo: String?, references: String?, threadId: String?,
        attachments: List<OutgoingFile> = emptyList(),
    )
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
            MailType.GMAIL -> GmailProvider(context, account)
        }
    }
}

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
