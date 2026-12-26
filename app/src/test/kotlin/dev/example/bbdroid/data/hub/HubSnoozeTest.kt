package dev.example.bbdroid.data.hub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

class HubSnoozeTest {
    @Test fun computesWakeAtDurations() {
        val cal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val now = cal.timeInMillis

        assertEquals(now + TimeUnit.HOURS.toMillis(1), computeSnoozeWakeAt(now, SnoozeDuration.ONE_HOUR))

        val tonight = Calendar.getInstance().apply { timeInMillis = computeSnoozeWakeAt(now, SnoozeDuration.TONIGHT) }
        assertEquals(26, tonight.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, tonight.get(Calendar.HOUR_OF_DAY))

        // After 19:45, Tonight rolls to next day 20:00.
        val late = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 26, 19, 55, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val rolledTonight = Calendar.getInstance().apply { timeInMillis = computeSnoozeWakeAt(late, SnoozeDuration.TONIGHT) }
        assertEquals(27, rolledTonight.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, rolledTonight.get(Calendar.HOUR_OF_DAY))

        val tomorrow = Calendar.getInstance().apply { timeInMillis = computeSnoozeWakeAt(now, SnoozeDuration.TOMORROW) }
        assertEquals(27, tomorrow.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, tomorrow.get(Calendar.HOUR_OF_DAY))
        assertTrue(tomorrow.timeInMillis > now)
    }

    private fun item(key: String) =
        HubItem(key = key, packageName = "p", title = key, text = "", postedAt = 0, kind = "MAIL", unread = true, active = true)

    /** Keys look like "conversation/number"; anything else is not a mail. */
    private fun hidden(keys: List<String>, snoozed: Map<String, Long>, now: Long = 100) =
        hiddenBySnooze(keys.map(::item), snoozed, now) { it.key.substringBefore('/', "").ifEmpty { null } }

    @Test fun snoozingTheNewestMailHidesItsConversation() {
        val hub = listOf("a/2", "chat", "a/1", "b/1") // newest first
        assertEquals(setOf("a/2", "a/1"), hidden(hub, mapOf("a/2" to 200L)))
        assertEquals(setOf("chat"), hidden(hub, mapOf("chat" to 200L)))
    }

    @Test fun newMailBringsASnoozedConversationBack() {
        assertEquals(emptySet<String>(), hidden(listOf("a/3", "a/2", "a/1"), mapOf("a/2" to 200L)))
    }

    @Test fun aNewerMailEndsTheSnooze() {
        fun ended(keys: List<String>, snoozed: Map<String, Long>) =
            snoozesEndedByReply(keys.map(::item), snoozed, 100) { it.key.substringBefore('/', "").ifEmpty { null } }
        val snoozed = mapOf("a/2" to 200L, "chat" to 200L, "old" to 50L, "gone" to 200L)
        assertEquals(emptySet<String>(), ended(listOf("a/2", "chat", "old", "a/1"), snoozed))
        assertEquals(setOf("a/2"), ended(listOf("a/3", "a/2", "chat", "old", "a/1"), snoozed))
    }

    @Test fun expiredSnoozeHidesNothing() {
        assertEquals(emptySet<String>(), hidden(listOf("a/2", "a/1"), mapOf("a/2" to 100L)))
    }

    @Test fun snoozeWorkNameIsDeterministicAndCollisionFree() {
        // "Aa" and "BB" share the same 32-bit String.hashCode() (2112).
        assertEquals("Aa".hashCode(), "BB".hashCode())
        val a = snoozeWorkName("Aa")
        val b = snoozeWorkName("BB")
        assertTrue(a.startsWith("hub_snooze_"))
        assertTrue(b.startsWith("hub_snooze_"))
        assertEquals(a, snoozeWorkName("Aa"))
        assertTrue(a != b)
    }

    @Test fun activeSnoozedCountIgnoresExpiredAndMissingItems() {
        val hub = listOf(item("a"), item("b"), item("c"))
        val snoozed = mapOf("a" to 200L, "b" to 100L, "missing" to 300L)
        assertEquals(1, activeSnoozedCount(hub, snoozed, now = 100L))
        assertEquals(0, activeSnoozedCount(hub, snoozed, now = 200L))
    }
}
