package dev.example.bbdroid.data.mail

import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.ui.HubController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposeExtrasTest {
    @Test fun signatureGoesUnderTheTextAndAboveTheOriginal() {
        assertEquals("Hi", withSignature("Hi", "  "))
        assertEquals("Hi\n\n-- \nAnn", withSignature("Hi\n", " Ann \n"))
        assertEquals("Hi\n\n-- \nAnn\n\nOn 1 May, Bob wrote:\n> yo", withSignature("Hi\n\nOn 1 May, Bob wrote:\n> yo", "Ann"))
        val forwarded = "\n\n---------- Forwarded message ----------\nFrom: Bob"
        assertEquals("\n\n-- \nAnn\n\n---------- Forwarded message ----------\nFrom: Bob", withSignature(forwarded, "Ann"))
    }

    @Test fun pickedFileNamesCannotLeaveTheirFolder() {
        assertEquals("report.pdf", safeFileName("report.pdf"))
        assertFalse("/" in safeFileName("../../etc/passwd"))
        assertFalse(safeFileName("../x").startsWith("."))
        assertEquals("attachment", safeFileName("..."))
        assertTrue(safeFileName("a".repeat(300) + ".pdf").endsWith(".pdf"))
    }

    @Test fun aNewerMessageBringsADeletedChatBack() {
        fun chat(key: String, at: Long) =
            HubItem(key = key, packageName = "p", title = "", text = "", postedAt = at, kind = "OTHER", unread = true, active = true)
        val deleted = mapOf("chat" to 100L)
        assertTrue(HubController.isDeleted(chat("chat", 100), deleted))
        assertFalse(HubController.isDeleted(chat("chat", 101), deleted))
        assertFalse(HubController.isDeleted(chat("other", 1), deleted))
    }
}
