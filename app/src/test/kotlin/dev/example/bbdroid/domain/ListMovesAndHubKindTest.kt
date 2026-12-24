package dev.example.bbdroid.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ListMovesAndHubKindTest {
    @Test fun movedForwardAndBackward() {
        assertEquals(listOf("b", "a", "c"), listOf("a", "b", "c").moved("a", 1))
        assertEquals(listOf("a", "c", "b"), listOf("a", "b", "c").moved("c", -1))
    }

    @Test fun movedClampsAtBounds() {
        assertEquals(listOf("a", "b", "c"), listOf("a", "b", "c").moved("a", -5))
        assertEquals(listOf("a", "b", "c"), listOf("a", "b", "c").moved("c", 5))
    }

    @Test fun movedLeavesMissingAndZeroDeltaUnchanged() {
        val list = listOf("a", "b", "c")
        assertEquals(list, list.moved("z", 1))
        assertEquals(list, list.moved("b", 0))
    }

    @Test fun classifyHubKinds() {
        assertEquals(HubKind.MESSAGES, HubKind.classify(category = null, isMessagingStyle = true))
        assertEquals(HubKind.MESSAGES, HubKind.classify(category = "msg", isMessagingStyle = false))
        assertEquals(HubKind.MESSAGES, HubKind.classify(category = "call", isMessagingStyle = false))
        assertEquals(HubKind.MAIL, HubKind.classify(category = "email", isMessagingStyle = false))
        assertEquals(HubKind.OTHER, HubKind.classify(category = "social", isMessagingStyle = false))
        assertEquals(HubKind.OTHER, HubKind.classify(category = null, isMessagingStyle = false))
    }
}
