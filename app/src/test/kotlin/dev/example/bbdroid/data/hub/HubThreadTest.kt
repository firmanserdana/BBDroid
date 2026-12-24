package dev.example.bbdroid.data.hub

import org.junit.Assert.assertEquals
import org.junit.Test

class HubThreadTest {
    @Test fun mergesChronologicallyAndDeduplicatesExactMatches() {
        val old = listOf(HubMessage("Alice", "First", 1_000L, self = false))
        val incoming = listOf(
            HubMessage("Alice", "Second", 3_000L, self = false),
            HubMessage("Alice", "First", 1_000L, self = false),
            HubMessage("Me", "Middle", 2_000L, self = true),
        )
        val merged = HubThread.merge(old, incoming)
        assertEquals(listOf("First", "Middle", "Second"), merged.map { it.text })
    }

    @Test fun deduplicatesSelfReplyWithinMinuteOnly() {
        val local = listOf(HubMessage("Me", "On my way", 100_000L, self = true))
        val withinWindow = listOf(HubMessage("Me", "On my way", 145_000L, self = true))
        assertEquals(1, HubThread.merge(local, withinWindow).size)

        val outsideWindow = listOf(HubMessage("Me", "On my way", 170_000L, self = true))
        assertEquals(2, HubThread.merge(local, outsideWindow).size)
    }

    @Test fun keepsIdenticalIncomingMessagesAtDifferentTimestamps() {
        val old = listOf(HubMessage("Alice", "ok", 10_000L, self = false))
        val incoming = listOf(HubMessage("Alice", "ok", 15_000L, self = false))
        assertEquals(2, HubThread.merge(old, incoming).size)
    }

    @Test fun capsAtNewestHundredMessages() {
        val messages = (1..120).map { HubMessage("Alice", "m$it", it * 1_000L, self = false) }
        val merged = HubThread.merge(emptyList(), messages)
        assertEquals(100, merged.size)
        assertEquals("m21", merged.first().text)
        assertEquals("m120", merged.last().text)
    }
}
