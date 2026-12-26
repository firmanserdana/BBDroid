package dev.example.bbdroid.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class QsTileIdTest {
    @Test fun parseOrderFallsBackAndDeduplicates() {
        assertEquals(QsTileId.DEFAULT_ORDER, QsTileId.parseOrder(null))
        assertEquals(QsTileId.DEFAULT_ORDER, QsTileId.parseOrder(""))
        assertEquals(QsTileId.DEFAULT_ORDER, QsTileId.parseOrder("unknown"))
        assertEquals(
            listOf(QsTileId.FLASHLIGHT, QsTileId.BATTERY, QsTileId.WIFI),
            QsTileId.parseOrder("flashlight, battery, flashlight, bad, wifi"),
        )
    }

    @Test fun serializeAndMove() {
        val list = listOf(QsTileId.WIFI, QsTileId.BLUETOOTH, QsTileId.FLASHLIGHT)
        assertEquals("wifi,bluetooth,flashlight", QsTileId.serialize(list))
        assertEquals(listOf(QsTileId.WIFI, QsTileId.FLASHLIGHT, QsTileId.BLUETOOTH), QsTileId.move(list, QsTileId.FLASHLIGHT, -1))
        assertEquals(list, QsTileId.move(list, QsTileId.WIFI, -1))
        assertEquals(list, QsTileId.move(list, QsTileId.FLASHLIGHT, 1))
    }
}
