package dev.example.bbdroid.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuickSwitchTest {
    /** Android's side: recents with the app on screen first; opening a task moves it to the front. */
    private class Phone(vararg tasks: Int) {
        var recents = tasks.toList()
        var now = 0L
        val quickSwitch = QuickSwitch()

        fun open(task: Int) { recents = listOf(task) + (recents - task) }
        fun swipe(older: Boolean, afterMs: Long = 5_000): Int {
            now += afterMs
            quickSwitch.next(recents, older, now)?.let(::open)
            return recents.first()
        }
    }

    @Test fun goesBackAndForth() {
        val phone = Phone(1, 2, 3)
        assertEquals(2, phone.swipe(older = true))
        assertEquals(1, phone.swipe(older = false))
        assertEquals(2, phone.swipe(older = true))
        assertEquals(3, phone.swipe(older = true))
        assertEquals(2, phone.swipe(older = false))
        assertEquals(1, phone.swipe(older = false))
    }

    @Test fun startsOverWhenAnAppWasOpenedAnotherWay() {
        val phone = Phone(1, 2, 3)
        phone.swipe(older = true) // on 2
        phone.open(3)
        assertEquals(2, phone.swipe(older = true)) // the app used just before 3
        phone.open(9) // new task
        assertEquals(2, phone.swipe(older = true))
    }

    @Test fun startsOverWhenATaskWasClosed() {
        val phone = Phone(1, 2, 3)
        phone.swipe(older = true) // on 2
        phone.recents = listOf(2, 3)
        assertEquals(3, phone.swipe(older = true))
    }

    @Test fun quickSwipesBeforeRecentsUpdateKeepGoing() {
        val quickSwitch = QuickSwitch()
        val stale = listOf(1, 2, 3)
        assertEquals(2, quickSwitch.next(stale, older = true, nowMs = 0))
        assertEquals(3, quickSwitch.next(stale, older = true, nowMs = 300))
        // Much later 1 is really on screen again: a new round.
        assertEquals(2, quickSwitch.next(stale, older = true, nowMs = 9_000))
    }

    @Test fun handlesNoneAndOne() {
        assertNull(QuickSwitch().next(emptyList(), older = true, nowMs = 0))
        assertEquals(7, QuickSwitch().next(listOf(7), older = true, nowMs = 0))
    }
}
