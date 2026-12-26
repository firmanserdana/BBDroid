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
}
