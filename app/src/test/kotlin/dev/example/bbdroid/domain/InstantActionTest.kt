package dev.example.bbdroid.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstantActionTest {
    @Test fun parsesArithmeticExpressions() {
        val a = InstantAction.parse("25 * 4") as InstantAction.Calculate
        assertEquals("100", a.result)
        val b = InstantAction.parse("(10 + 5) / 2") as InstantAction.Calculate
        assertEquals("7.5", b.result)
        val c = InstantAction.parse("2^8") as InstantAction.Calculate
        assertEquals("256", c.result)
        val d = InstantAction.parse("17 % 5") as InstantAction.Calculate
        assertEquals("2", d.result)
        assertNull(InstantAction.parse("10 / 0"))
        assertNull(InstantAction.parse("10 % 0"))
        assertNull(InstantAction.parse("42"))
    }

    @Test fun parsesCallAndMail() {
        assertEquals(InstantAction.Call("Alice"), InstantAction.parse("call Alice"))
        assertEquals(InstantAction.Call("+39 050 123456"), InstantAction.parse("+39 050 123456"))
        assertEquals(InstantAction.Mail("bob@example.com"), InstantAction.parse("bob@example.com"))
        assertEquals(InstantAction.Mail("team@example.com"), InstantAction.parse("mail team@example.com"))
    }

    @Test fun parsesQuickToggles() {
        assertEquals(QuickToggleKind.FLASHLIGHT, (InstantAction.parse("torch") as InstantAction.Toggle).kind)
        assertEquals(QuickToggleKind.DND, (InstantAction.parse("dnd") as InstantAction.Toggle).kind)
        assertEquals(QuickToggleKind.WIFI, (InstantAction.parse("wifi") as InstantAction.Toggle).kind)
        assertEquals(QuickToggleKind.BLUETOOTH, (InstantAction.parse("bt") as InstantAction.Toggle).kind)
        assertEquals(QuickToggleKind.ROTATION, (InstantAction.parse("rotation") as InstantAction.Toggle).kind)
        assertEquals(QuickToggleKind.SETTINGS, (InstantAction.parse("settings") as InstantAction.Toggle).kind)
        assertTrue(InstantAction.parse("chrome") == null)
    }

    @Test fun tellsSubtractionFromPhoneNumbers() {
        assertEquals("75", (InstantAction.parse("100-25") as InstantAction.Calculate).result)
        assertEquals("500", (InstantAction.parse("1000-500") as InstantAction.Calculate).result)
        assertEquals("5", (InstantAction.parse("(10)-(5)") as InstantAction.Calculate).result)
        assertEquals("990000", (InstantAction.parse("1000000 - 10000") as InstantAction.Calculate).result)
        listOf("555-1234", "(212) 555-1234", "050-1234", "+1 212-555-1234", "347 1234567").forEach {
            assertEquals(InstantAction.Call(it), InstantAction.parse(it))
        }
    }
}
