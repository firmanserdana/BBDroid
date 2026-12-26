package dev.example.bbdroid.data.mail

import android.util.Log
import jakarta.mail.AuthenticationFailedException
import jakarta.mail.FetchProfile
import jakarta.mail.Flags
import jakarta.mail.Folder
import jakarta.mail.Message
import jakarta.mail.MessagingException
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.Store
import jakarta.mail.UIDFolder
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MailDateFormat
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeUtility
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.eclipse.angus.mail.imap.IMAPFolder
import org.eclipse.angus.mail.imap.IMAPMessage
import java.util.Properties

private const val TAG = "BBDroid"

/**
 * IMAP (read, flags, move) + SMTP (send) through Angus Mail. One short connection per operation, plus one long-lived
 * IDLE connection from [watch] while the launcher is on screen.
 */
class ImapProvider(
    private val account: MailAccount,
    /** Signs in with an OAuth access token (XOAUTH2) instead of a password; [password] then returns the token. */
    private val oauth: Boolean = false,
    private val password: () -> String,
) : MailProvider {

    private val imapProtocol = if (account.imapSecurity == Security.SSL) "imaps" else "imap"
    private val smtpProtocol = if (account.smtpSecurity == Security.SSL) "smtps" else "smtp"

    private val session: Session by lazy {
        val p = Properties()
        fun proto(name: String, security: Security) {
            p["mail.$name.connectiontimeout"] = "15000"
            p["mail.$name.timeout"] = "30000"
            p["mail.$name.writetimeout"] = "30000"
            p["mail.$name.ssl.checkserveridentity"] = "true"
            if (security == Security.STARTTLS) {
                p["mail.$name.starttls.enable"] = "true"
                p["mail.$name.starttls.required"] = "true"
            }
        }
        proto(imapProtocol, account.imapSecurity)
        proto(smtpProtocol, account.smtpSecurity)
        p["mail.$smtpProtocol.auth"] = "true"
        if (oauth) {
            p["mail.$imapProtocol.auth.mechanisms"] = "XOAUTH2"
            p["mail.$smtpProtocol.auth.mechanisms"] = "XOAUTH2"
        }
        p["mail.$imapProtocol.partialfetch"] = "false"
        Session.getInstance(p)
    }

    private fun <T> withStore(block: (Store) -> T): T {
        val store = session.getStore(imapProtocol)
        try {
            store.connect(account.imapHost, account.imapPort, account.username, password())
            return block(store)
        } catch (e: AuthenticationFailedException) {
            throw MailException(
                if (oauth) "Microsoft refused the sign-in. Remove the account and sign in again."
                else "Sign-in failed: wrong email or password. Gmail, Yahoo and iCloud need an app password.", e,
            )
        } catch (e: MailException) {
            throw e
        } catch (e: MessagingException) {
            throw MailException("Can't reach ${account.imapHost}:${account.imapPort} (${e.message?.take(120)})", e, retryable = isNetwork(e))
        } finally {
            runCatching { store.close() }
        }
    }

    private fun <T> withInbox(mode: Int, block: (IMAPFolder) -> T): T = withStore { store ->
        val inbox = store.getFolder("INBOX") as IMAPFolder
        inbox.open(mode)
        try { block(inbox) } finally { runCatching { inbox.close(mode == Folder.READ_WRITE) } }
    }

    override suspend fun test() = withContext(Dispatchers.IO) {
        withInbox(Folder.READ_ONLY) { it.messageCount }
        val transport = session.getTransport(smtpProtocol)
        try {
            transport.connect(account.smtpHost, account.smtpPort, account.username, password())
        } catch (e: AuthenticationFailedException) {
            throw MailException("Reading works, but sending was refused by ${account.smtpHost}. Check the SMTP settings.", e)
        } catch (e: MessagingException) {
            throw MailException("Reading works, but can't reach ${account.smtpHost}:${account.smtpPort} for sending.", e)
        } finally { runCatching { transport.close() } }
    }

    override suspend fun inbox(limit: Int, known: Set<String>): Inbox = withContext(Dispatchers.IO) {
        withInbox(Folder.READ_ONLY) { inbox ->
            val generation = inbox.uidValidity.toString()
            val count = inbox.messageCount
            if (count == 0) return@withInbox Inbox(emptyList(), generation)
            val messages = inbox.getMessages(maxOf(1, count - limit + 1), count)
            inbox.fetch(messages, FetchProfile().apply {
                add(FetchProfile.Item.ENVELOPE); add(FetchProfile.Item.FLAGS); add(UIDFolder.FetchProfileItem.UID)
                add("References")
            })
            Inbox(messages.reversed().mapNotNull { m ->
                m as IMAPMessage
                m.peek = true // never set \Seen just by syncing
                try { read(inbox, m, known) } catch (e: MessagingException) {
                    // One mail the library can't parse must not stop the whole inbox. A lost connection still does.
                    if (isNetwork(e) || !inbox.isOpen) throw e
                    Log.w(TAG, "Unusual mail, reading its plain headers instead: ${e.message}")
                    try { readFromHeaders(inbox, m, known) } catch (e: MessagingException) {
                        if (isNetwork(e) || !inbox.isOpen) throw e
                        null
                    }
                }
            }, generation)
        }
    }

    private fun read(inbox: IMAPFolder, m: IMAPMessage, known: Set<String>): MailMsg {
        val ref = inbox.getUID(m).toString()
        val from = m.from?.firstOrNull() as? InternetAddress
        val content = if (ref in known) null else extract(m)
        return MailMsg(
            ref = ref,
            fromName = from?.personal ?: from?.address.orEmpty(),
            fromAddress = from?.address.orEmpty(),
            subject = m.subject.orEmpty(),
            body = content?.plain,
            html = content?.html,
            receivedAt = (m.receivedDate ?: m.sentDate)?.time ?: 0L,
            seen = m.isSet(Flags.Flag.SEEN),
            messageId = m.messageID,
            references = m.getHeader("References")?.firstOrNull(),
            inReplyTo = m.getHeader("In-Reply-To")?.firstOrNull(),
            attachments = content?.files.orEmpty(),
            replyTo = addressList(m.replyTo).filter { it != from?.address }, // replyTo defaults to From
            to = addressList(m.getRecipients(Message.RecipientType.TO)),
            cc = addressList(m.getRecipients(Message.RecipientType.CC)),
        )
    }

    /** For mail with broken address headers, which the library refuses to turn into an envelope. */
    private fun readFromHeaders(inbox: IMAPFolder, m: IMAPMessage, known: Set<String>): MailMsg {
        fun header(name: String) = m.getHeader(name)?.firstOrNull()
        fun date(text: String?) = text?.let { runCatching { MailDateFormat().parse(it.trim())?.time }.getOrNull() }
        val ref = inbox.getUID(m).toString()
        val rawFrom = header("From").orEmpty()
        val from = runCatching { InternetAddress.parseHeader(rawFrom, false).firstOrNull() }.getOrNull()
        val content = if (ref in known) null else extract(m)
        return MailMsg(
            ref = ref,
            fromName = from?.personal ?: from?.address ?: rawFrom,
            fromAddress = from?.address.orEmpty(),
            subject = header("Subject")?.let { runCatching { MimeUtility.decodeText(MimeUtility.unfold(it)) }.getOrDefault(it) }.orEmpty(),
            body = content?.plain,
            html = content?.html,
            receivedAt = date(header("Received")?.substringAfterLast(';')) ?: date(header("Date")) ?: 0L,
            seen = m.isSet(Flags.Flag.SEEN),
            messageId = header("Message-ID"),
            references = header("References"),
            inReplyTo = header("In-Reply-To"),
            attachments = content?.files.orEmpty(),
        )
    }

    override suspend fun setSeen(ref: String, seen: Boolean) = withContext(Dispatchers.IO) {
        withInbox(Folder.READ_WRITE) { it.getMessageByUID(ref.toLong())?.setFlag(Flags.Flag.SEEN, seen) }
        Unit
    }

    override suspend fun archive(ref: String): Boolean = withContext(Dispatchers.IO) {
        moveTo(ref, listOf("\\Archive", "\\All"), fallbackNames = listOf("Archive", "Archives"), create = "Archive")
    }

    override suspend fun delete(ref: String) = withContext(Dispatchers.IO) {
        if (!moveTo(ref, listOf("\\Trash"), fallbackNames = listOf("Trash", "Deleted Items", "Deleted Messages"), create = "Trash")) {
            // No trash folder and the server refused to create one: delete for good.
            withInbox(Folder.READ_WRITE) { inbox ->
                inbox.getMessageByUID(ref.toLong())?.setFlag(Flags.Flag.DELETED, true)
                inbox.expunge()
            }
        }
    }

    /**
     * Moves an inbox message to the first folder with one of the special-use flags (RFC 6154), or a well-known name.
     * If there is none, creates [create] at the top level (as desktop clients do); false if that fails too.
     */
    private fun moveTo(ref: String, specialUse: List<String>, fallbackNames: List<String>, create: String): Boolean = withStore { store ->
        val folders = store.defaultFolder.list("*").filterIsInstance<IMAPFolder>()
        val target = folders.firstOrNull { f -> f.attributes.any { it in specialUse } }
            ?: folders.firstOrNull { f -> fallbackNames.any { it.equals(f.fullName, ignoreCase = true) } }
            ?: folders.firstOrNull { f -> fallbackNames.any { it.equals(f.name, ignoreCase = true) } }
            ?: (store.defaultFolder.getFolder(create) as IMAPFolder).takeIf { f ->
                runCatching { f.exists() || f.create(Folder.HOLDS_MESSAGES) }.getOrDefault(false)
            }
            ?: return@withStore false
        val inbox = store.getFolder("INBOX") as IMAPFolder
        inbox.open(Folder.READ_WRITE)
        try {
            val m = inbox.getMessageByUID(ref.toLong()) ?: return@withStore true // already gone
            runCatching { inbox.moveMessages(arrayOf(m), target) }.getOrElse {
                // Server without MOVE: copy, then delete from the inbox.
                inbox.copyMessages(arrayOf(m), target)
                m.setFlag(Flags.Flag.DELETED, true)
            }
            true
        } finally { runCatching { inbox.close(true) } }
    }

    override suspend fun send(mail: OutgoingMail) = withContext(Dispatchers.IO) {
            val message = composeMessage(session, account, mail)
            val transport = session.getTransport(smtpProtocol)
            try {
                transport.connect(account.smtpHost, account.smtpPort, account.username, password())
                transport.sendMessage(message, message.allRecipients)
            } catch (e: jakarta.mail.SendFailedException) {
                throw MailException("Not sent: the server refused an address (${e.message?.take(100)})", e)
            } catch (e: AuthenticationFailedException) {
                throw MailException("Not sent: ${account.smtpHost} refused the sign-in.", e)
            } catch (e: MessagingException) {
                throw MailException("Not sent: ${e.message?.take(120)}", e, retryable = isNetwork(e))
            } finally { runCatching { transport.close() } }
            // Gmail and Outlook/Microsoft 365 file sent mail themselves; other servers need a copy in Sent.
            val serverFilesSent = account.type == MailType.OUTLOOK ||
                account.imapHost.endsWith("gmail.com", true) ||
                account.imapHost.endsWith("office365.com", true) ||
                account.imapHost.endsWith("outlook.com", true)
            if (!serverFilesSent) runCatching {
                withStore { store ->
                    val folders = store.defaultFolder.list("*").filterIsInstance<IMAPFolder>()
                    val sentNames = listOf("Sent", "Sent Items", "Sent Messages")
                    val sent = folders.firstOrNull { f -> "\\Sent" in f.attributes }
                        ?: folders.firstOrNull { f -> sentNames.any { it.equals(f.fullName, true) } }
                        ?: folders.firstOrNull { f -> sentNames.any { it.equals(f.name, true) } }
                        ?: (store.defaultFolder.getFolder("Sent") as IMAPFolder).takeIf { it.exists() || it.create(Folder.HOLDS_MESSAGES) }
                    sent?.appendMessages(arrayOf(message.apply { setFlag(Flags.Flag.SEEN, true) }))
                }
            }
            Unit
        }

    override suspend fun downloadAttachment(ref: String, index: Int, dest: java.io.File): String = withContext(Dispatchers.IO) {
        withInbox(Folder.READ_ONLY) { inbox ->
            val m = inbox.getMessageByUID(ref.toLong()) as? IMAPMessage ?: throw MailException("This mail is no longer in the inbox.")
            m.peek = true
            val part = attachmentParts(m).getOrNull(index) ?: throw MailException("Attachment not found.")
            dest.parentFile?.mkdirs()
            part.inputStream.use { input -> dest.outputStream().use { copyBounded(input, it) } }
            part.contentType.substringBefore(';').trim().lowercase()
        }
    }

    override suspend fun watch(onChange: () -> Unit): Boolean = coroutineScope {
        val store = session.getStore(imapProtocol)
        // idle() blocks in socket I/O and ignores interrupts; closing the store from here is what ends it.
        val closeOnCancel = coroutineContext[Job]?.invokeOnCompletion { runCatching { store.close() } }
        try {
            withContext(Dispatchers.IO) {
                try {
                    store.connect(account.imapHost, account.imapPort, account.username, password())
                } catch (e: MessagingException) {
                    throw MailException("Push: can't connect (${e.message?.take(80)})", e)
                }
                if (!(store as org.eclipse.angus.mail.imap.IMAPStore).hasCapability("IDLE")) return@withContext false
                val inbox = store.getFolder("INBOX") as IMAPFolder
                inbox.open(Folder.READ_ONLY)
                inbox.addMessageCountListener(object : jakarta.mail.event.MessageCountAdapter() {
                    override fun messagesAdded(e: jakarta.mail.event.MessageCountEvent) = onChange()
                    override fun messagesRemoved(e: jakarta.mail.event.MessageCountEvent) = onChange()
                })
                inbox.addMessageChangedListener { onChange() }
                // Servers drop IDLE after ~30 min and NAT boxes sooner; any other command on the folder ends the current
                // IDLE (Angus sends DONE), so a NOOP every 9 minutes keeps the connection fresh.
                val keepAlive = launch {
                    while (isActive) { delay(9 * 60_000L); runCatching { inbox.doCommand { it.simpleCommand("NOOP", null); null } } }
                }
                try {
                    while (isActive && inbox.isOpen) inbox.idle()
                } catch (e: MessagingException) {
                    if (isActive) throw MailException("Push connection dropped (${e.message?.take(80)})", e)
                } finally { keepAlive.cancel() }
                true
            }
        } finally {
            closeOnCancel?.dispose()
            runCatching { store.close() }
        }
    }

    private class Content(val plain: String, val html: String?, val files: List<String>)

    /** Plain-text body (from HTML if that's all there is), the HTML version, and attachment names. */
    private fun extract(part: Part): Content {
        var plain: String? = null
        var html: String? = null
        val files = runCatching { attachmentParts(part) { p ->
            if (p.isMimeType("text/plain") && plain == null) plain = p.content as? String
            else if (p.isMimeType("text/html") && html == null) html = p.content as? String
        } }.getOrDefault(emptyList()).map { it.fileName }
        return Content(plain?.trim() ?: html?.let(::htmlToText) ?: "", html, files)
    }

    /** Attachments in document order (the order the Hub numbers them); [onText] sees every other leaf part. */
    private fun attachmentParts(root: Part, onText: (Part) -> Unit = {}): List<Part> {
        val out = mutableListOf<Part>()
        fun walk(p: Part) {
            val disposition = p.disposition
            when {
                p.fileName != null && (disposition == null || disposition.equals(Part.ATTACHMENT, true) || !p.isMimeType("text/*")) -> out += p
                p.isMimeType("multipart/*") -> (p.content as? Multipart)?.let { mp -> for (i in 0 until mp.count) walk(mp.getBodyPart(i)) }
                p.isMimeType("message/rfc822") -> (p.content as? Part)?.let(::walk)
                else -> onText(p)
            }
        }
        walk(root)
        return out
    }
}

/** True when [e] comes from the network (unreachable, timed out, dropped): worth retrying later. */
internal fun isNetwork(e: Throwable): Boolean =
    generateSequence(e) { it.cause }.take(8).any { it is java.io.IOException && it !is java.io.FileNotFoundException }

/** [buildMessage], with unusable addresses or files reported like any other sending problem. */
internal fun composeMessage(session: Session, account: MailAccount, mail: OutgoingMail): MimeMessage =
    try { buildMessage(session, account, mail) } catch (e: MessagingException) {
        throw MailException("Not sent: check the addresses (${e.message?.take(100)})", e)
    } catch (e: java.io.IOException) {
        throw MailException("Not sent: couldn't prepare the mail (${e.message?.take(100)})", e)
    }

internal fun buildMessage(session: Session, account: MailAccount, mail: OutgoingMail): MimeMessage = object : MimeMessage(session) {
    // Default ids end in "@localhost" on Android, which spam filters dislike; use the sender's domain.
    override fun updateMessageID() {
        val domain = account.email.substringAfter('@', "localhost")
        setHeader("Message-ID", "<${java.util.UUID.randomUUID()}@$domain>")
    }
}.apply {
    setFrom(InternetAddress(account.email, account.name.ifBlank { null }))
    setRecipients(Message.RecipientType.TO, InternetAddress.parse(mail.to))
    if (mail.cc.isNotBlank()) setRecipients(Message.RecipientType.CC, InternetAddress.parse(mail.cc))
    if (mail.bcc.isNotBlank()) setRecipients(Message.RecipientType.BCC, InternetAddress.parse(mail.bcc))
    setSubject(mail.subject, "UTF-8")
    if (mail.attachments.isEmpty()) setText(mail.body, "UTF-8")
    else setContent(jakarta.mail.internet.MimeMultipart().apply {
        addBodyPart(jakarta.mail.internet.MimeBodyPart().apply { setText(mail.body, "UTF-8") })
        mail.attachments.forEach { f ->
            addBodyPart(jakarta.mail.internet.MimeBodyPart().apply {
                attachFile(f.file, f.mimeType, null)
                fileName = jakarta.mail.internet.MimeUtility.encodeText(f.name, "UTF-8", null)
            })
        }
    })
    if (mail.inReplyTo != null) {
        setHeader("In-Reply-To", mail.inReplyTo)
        setHeader("References", listOfNotNull(mail.references, mail.inReplyTo).joinToString(" "))
    }
    sentDate = java.util.Date()
    saveChanges()
}
