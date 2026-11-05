package dev.example.bbdroid.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameStackTest {
    @Test fun openedMovesToFrontWithoutDuplicates() {
        val s = FrameStack().opened("a").opened("b").opened("a")
        assertEquals(listOf("a", "b"), s.keys)
    }
    @Test fun capsAtEightLikeBb10() {
        val s = (1..10).fold(FrameStack()) { acc, i -> acc.opened("app$i") }
        assertEquals(8, s.keys.size)
        assertEquals("app10", s.keys.first())
        assertEquals("app3", s.keys.last())
    }
    @Test fun closedAndRetain() {
        val s = FrameStack().opened("a").opened("b").opened("c")
        assertEquals(listOf("c", "a"), s.closed("b").keys)
        assertEquals(listOf("c"), s.retain(setOf("c", "x")).keys)
    }
}
