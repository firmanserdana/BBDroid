package dev.example.bbdroid.data.mail

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.example.bbdroid.data.hub.HubDatabase
import dev.example.bbdroid.data.hub.HubMessage
import dev.example.bbdroid.data.hub.HubThread
import dev.example.bbdroid.data.hub.OutboxEntry
import dev.example.bbdroid.ui.ComposeDraft
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MailAndSecurityInstrumentedTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun secretStoreKeystoreRoundTrip() {
        val id = "test-secret-${System.nanoTime()}"
        try {
            SecretStore.put(context, id, "s3cr3t-p@ssword-✓")
            assertEquals("s3cr3t-p@ssword-✓", SecretStore.get(context, id))

            SecretStore.put(context, id, "rotated-token-42")
            assertEquals("rotated-token-42", SecretStore.get(context, id))

            SecretStore.delete(context, id)
            assertNull(SecretStore.get(context, id))
        } finally {
            SecretStore.delete(context, id)
        }
    }

    @Test
    fun jsonRoundTripsWithRealOrgJson() {
        val thread = listOf(
            HubMessage("Alice", "Hey", 1000L, self = false),
            HubMessage("Me", "Hi there", 2000L, self = true),
        )
        assertEquals(thread, HubThread.decode(HubThread.encode(thread)))

        val meta = MailMeta(
            accountId = "acct1", ref = "101", fromAddress = "alice@example.com", subject = "Test",
            messageId = "<m1@example.com>", references = "<r0@example.com>", threadId = "t1",
            attachments = listOf("a.pdf", "b.png"), replyTo = listOf("reply@example.com"),
            to = listOf("me@example.com"), cc = listOf("cc@example.com"),
            conversation = "t1", hasHtml = true,
        )
        assertEquals(meta, MailMeta.decode(meta.encode()))

        val account = MailAccount.outlook("user@outlook.com", "User").copy(window = 80, generation = "999", notify = false)
        assertEquals(account, MailAccount.fromJson(account.toJson()))

        val mail = OutgoingMail(
            to = "a@b.com", subject = "Sub", body = "Body", cc = "c@d.com", bcc = "e@f.com",
            inReplyTo = "<1@b.com>", references = "<0@b.com>", threadId = "th1",
            attachments = listOf(OutgoingFile(File("/tmp/a.txt"), "a.txt", "text/plain")),
        )
        val (decodedMail, decodedDir) = Outbox.decode(Outbox.encode(mail, File("/tmp/outbox1")))
        assertEquals(mail.to, decodedMail.to)
        assertEquals(mail.cc, decodedMail.cc)
        assertEquals(mail.bcc, decodedMail.bcc)
        assertEquals(mail.subject, decodedMail.subject)
        assertEquals(mail.attachments.single().name, decodedMail.attachments.single().name)
        assertEquals("/tmp/outbox1", decodedDir?.path)

        val draft = ComposeDraft(
            accountId = "a1", to = "to@x.com", subject = "S", body = "B",
            forwardKey = "mail:a1:1", forwardedFiles = listOf("doc.pdf"),
            cc = "cc@x.com", bcc = "bcc@x.com",
            inReplyTo = "<irt@x.com>", references = "<ref@x.com>", threadId = "t9",
        )
        assertEquals(draft, ComposeDraft.decode(draft.encode()))

        val text = htmlToText("<html><head><style>body{color:red}</style><script>alert(1)</script></head><body><p>Hello</p><p>World</p></body></html>")
        assertTrue(text.contains("Hello"))
        assertTrue(text.contains("World"))
        assertFalse(text.contains("alert(1)"))
        assertFalse(text.contains("color:red"))
    }

    @Test
    fun outboxPurgeAccountDeletesDbAndFiles() = runBlocking {
        val dao = HubDatabase.get(context).dao()
        val acctId = "purge-${System.nanoTime()}"
        val otherId = "keep-${System.nanoTime()}"
        val dir = File(context.filesDir, "outbox/test-$acctId").apply { mkdirs() }
        val file = File(dir, "0-note.txt").apply { writeText("hello") }
        val payload = Outbox.encode(
            OutgoingMail(to = "x@y.z", subject = "s", body = "b", attachments = listOf(OutgoingFile(file, "note.txt", "text/plain"))),
            dir,
        )
        val purgedId = dao.queue(OutboxEntry(accountId = acctId, payload = payload))
        val keptId = dao.queue(OutboxEntry(accountId = otherId, payload = Outbox.encode(OutgoingMail("k@y.z", "k", "b"), null)))
        try {
            assertTrue(dir.exists())
            Outbox.purgeAccount(context, acctId)
            assertFalse(dir.exists())
            assertTrue(dao.outbox().none { it.id == purgedId })
            assertTrue(dao.outbox().any { it.id == keptId })
        } finally {
            dao.unqueue(purgedId)
            dao.unqueue(keptId)
            dir.deleteRecursively()
        }
    }

    @Test fun draftKeepsItsFiles() {
        val draft = ComposeDraft("acct", to = "a@b.c", attached = listOf(DraftFile("/data/x/a.pdf", "a.pdf", "application/pdf", 12)))
        assertEquals(draft, ComposeDraft.decode(draft.encode()))
        assertFalse(ComposeDraft("acct", attached = draft.attached).isEmpty)
        assertTrue(ComposeDraft.decode("""{"acct":"old"}""")!!.isEmpty) // saved before files existed
    }

    @Test fun accountKeepsItsSignature() {
        val account = MailAccount(type = MailType.IMAP, email = "me@example.com", signature = "Ann\nLondon")
        assertEquals("Ann\nLondon", MailAccount.fromJson(account.toJson()).signature)
    }
}
