package dev.example.bbdroid.data.mail

import dev.example.bbdroid.ui.mobileHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.FileNotFoundException
import java.io.IOException

class MailLogicTest {
    private fun msg(
        ref: String = "42",
        body: String? = "hello",
        messageId: String? = "<m1@example.com>",
        references: String? = "<root@example.com> <prev@example.com>",
        inReplyTo: String? = "<prev@example.com>",
        threadId: String? = "t123",
        attachments: List<String> = listOf("a.pdf"),
        html: String? = "<p>hi</p>",
        replyTo: List<String> = listOf("reply@example.com"),
        to: List<String> = listOf("me@example.com"),
        cc: List<String> = listOf("team@example.com"),
    ) = MailMsg(
        ref = ref, fromName = "Alice", fromAddress = "alice@example.com", subject = "Hi",
        body = body, receivedAt = 1000L, seen = false,
        messageId = messageId, references = references, threadId = threadId,
        attachments = attachments, html = html, replyTo = replyTo, to = to, cc = cc, inReplyTo = inReplyTo,
    )

    @Test fun conversationIdPrecedence() {
        assertEquals("t1", MailMeta.conversationOf(msg(threadId = "t1")))
        assertEquals("<root@example.com>", MailMeta.conversationOf(msg(threadId = null)))
        assertEquals("<prev@example.com>", MailMeta.conversationOf(msg(threadId = null, references = "not-a-msgid")))
        assertEquals("<m1@example.com>", MailMeta.conversationOf(msg(threadId = null, references = null, inReplyTo = null)))
        assertEquals("99", MailMeta.conversationOf(msg(ref = "99", threadId = null, references = null, inReplyTo = null, messageId = null)))
    }

    @Test fun mergeMetaPreservesHeadersOnSubsequentMetadataSync() {
        val account = MailAccount(id = "acct1", type = MailType.GMAIL, email = "me@gmail.com")
        val old = MailSync.mergeMeta(account, msg(), old = null)

        // Second sync for a known message: body=null and metadata omits messageId/references/attachments/etc.
        val metadataOnly = msg(
            body = null, messageId = null, references = null, inReplyTo = null,
            threadId = null, attachments = emptyList(), html = null,
            replyTo = emptyList(), to = emptyList(), cc = emptyList(),
        )
        val merged = MailSync.mergeMeta(account, metadataOnly, old)
        assertEquals("<m1@example.com>", merged.messageId)
        assertEquals("<root@example.com> <prev@example.com>", merged.references)
        assertEquals("t123", merged.threadId)
        assertEquals(listOf("a.pdf"), merged.attachments)
        assertEquals(listOf("reply@example.com"), merged.replyTo)
        assertEquals(listOf("me@example.com"), merged.to)
        assertEquals(listOf("team@example.com"), merged.cc)
        assertEquals("t123", merged.conversation)
        assertTrue(merged.hasHtml)
    }

    @Test fun mergeMetaUsesNewValuesWhenBodyIsFetched() {
        val account = MailAccount(id = "acct1", type = MailType.IMAP, email = "me@example.com")
        val old = MailSync.mergeMeta(account, msg(messageId = "<old@example.com>", html = "<p>old</p>"), old = null)
        val updated = MailSync.mergeMeta(account, msg(messageId = "<new@example.com>", html = null, attachments = emptyList()), old)
        assertEquals("<new@example.com>", updated.messageId)
        assertEquals(emptyList<String>(), updated.attachments)
        assertFalse(updated.hasHtml)
    }

    @Test fun replySubjectAddsPrefixOnceCaseInsensitive() {
        assertEquals("Re: Hello", replySubject("Hello"))
        assertEquals("Re: Hello", replySubject("Re: Hello"))
        assertEquals("re: Hello", replySubject("re: Hello"))
    }

    @Test fun isSafeMailUrlAllowsOnlyWebAndMailto() {
        assertTrue(isSafeMailUrl("https://example.com/a?b=1"))
        assertTrue(isSafeMailUrl("http://example.com"))
        assertTrue(isSafeMailUrl("HTTPS://EXAMPLE.COM"))
        assertTrue(isSafeMailUrl("mailto:alice@example.com"))
        assertFalse(isSafeMailUrl("javascript:alert(1)"))
        assertFalse(isSafeMailUrl("intent://scan/#Intent;end"))
        assertFalse(isSafeMailUrl("file:///etc/passwd"))
        assertFalse(isSafeMailUrl("content://com.android.contacts/contacts"))
        assertFalse(isSafeMailUrl("tel:+1234567890"))
        assertFalse(isSafeMailUrl("customapp://open"))
        assertFalse(isSafeMailUrl("https://example.com\nfoo"))
        assertFalse(isSafeMailUrl(""))
        assertFalse(isSafeMailUrl("relative/path"))
    }

    @Test fun accountGuessOutlookAndNeedsOAuth() {
        val gmail = MailAccount.guess("user@gmail.com")
        assertEquals("imap.gmail.com", gmail.imapHost)
        assertEquals("smtp.gmail.com", gmail.smtpHost)
        assertEquals(Security.SSL, gmail.smtpSecurity)

        val icloud = MailAccount.guess("user@icloud.com")
        assertEquals(587, icloud.smtpPort)
        assertEquals(Security.STARTTLS, icloud.smtpSecurity)

        val custom = MailAccount.guess("user@mydomain.test")
        assertEquals("imap.mydomain.test", custom.imapHost)
        assertEquals("smtp.mydomain.test", custom.smtpHost)

        assertEquals("smtp-mail.outlook.com", MailAccount.outlook("a@hotmail.com").smtpHost)
        assertEquals("smtp.office365.com", MailAccount.outlook("a@company.com").smtpHost)

        assertTrue(MailAccount.needsOAuth("a@outlook.com"))
        assertTrue(MailAccount.needsOAuth("a@LIVE.COM"))
        assertFalse(MailAccount.needsOAuth("a@fastmail.com"))
    }

    @Test fun mobileHtmlInjectsViewportOnlyWhenMissing() {
        val withHead = "<html><head><title>x</title></head><body>hi</body></html>"
        val out1 = mobileHtml(withHead)
        assertTrue(out1.contains("name=\"viewport\""))
        assertTrue(out1.indexOf("viewport") > out1.indexOf("<head>"))

        val noHead = "<p>hello</p>"
        val out2 = mobileHtml(noHead)
        assertTrue(out2.startsWith("<meta name=\"viewport\""))

        val already = "<html><head><meta name='viewport' content='width=device-width'></head><body>ok</body></html>"
        assertEquals(already, mobileHtml(already))
    }

    @Test fun isNetworkDetectsIoExceptionButNotFileNotFound() {
        assertTrue(isNetwork(RuntimeException(IOException("timeout"))))
        assertFalse(isNetwork(FileNotFoundException("missing")))
        assertFalse(isNetwork(IllegalStateException("bad")))
    }

    @Test fun unusableAddressIsAMailErrorNotACrash() {
        val account = MailAccount(type = MailType.GMAIL, email = "me@example.com")
        val session = jakarta.mail.Session.getInstance(java.util.Properties())
        val error = org.junit.Assert.assertThrows(MailException::class.java) {
            composeMessage(session, account, OutgoingMail(to = "bad address@@", subject = "s", body = "b"))
        }
        org.junit.Assert.assertFalse(error.retryable)
    }

    @Test fun typedAddressesNeedAnAtSign() {
        assertEquals("ann@example.com, Bob <bob@example.com>", checkedAddresses("ann@example.com, Bob <bob@example.com>"))
        listOf("ann", "ann@example.com, bob", "ann@@bad..x", "a..b@example.com", " ").forEach { assertEquals(it, null, checkedAddresses(it)) }
    }

    @Test fun onlyTemporaryHttpErrorsAreRetried() {
        assertEquals(listOf(429, 503), listOf(400, 401, 403, 404, 429, 500, 503).filter(::isRetryableHttp))
    }

    @Test fun copyBoundedAllowsUpToLimitAndRejectsLarger() {
        val payload = ByteArray(100) { it.toByte() }
        val out = java.io.ByteArrayOutputStream()
        assertEquals(100L, copyBounded(payload.inputStream(), out, maxBytes = 100L))
        org.junit.Assert.assertArrayEquals(payload, out.toByteArray())

        val tooBig = org.junit.Assert.assertThrows(MailException::class.java) {
            copyBounded(payload.inputStream(), java.io.ByteArrayOutputStream(), maxBytes = 99L)
        }
        assertFalse(tooBig.retryable)
    }

    @Test fun decodeBase64UrlToStreamDecodesUnpaddedUrlSafeAndEnforcesLimit() {
        // Contains bytes that produce '-' and '_' in URL-safe Base64 and omits '=' padding.
        val original = byteArrayOf(0xFB.toByte(), 0xEF.toByte(), 0xBE.toByte(), 0xFF.toByte(), 0x01, 0x02)
        val encoded = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(original)
        val out = java.io.ByteArrayOutputStream()
        assertEquals(original.size.toLong(), decodeBase64UrlToStream(encoded, out, maxBytes = original.size.toLong()))
        org.junit.Assert.assertArrayEquals(original, out.toByteArray())

        org.junit.Assert.assertThrows(MailException::class.java) {
            decodeBase64UrlToStream(encoded, java.io.ByteArrayOutputStream(), maxBytes = (original.size - 1).toLong())
        }
    }
}
