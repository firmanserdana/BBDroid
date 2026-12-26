package dev.example.bbdroid.domain

import android.view.KeyEvent
import dev.example.bbdroid.domain.HardwareKeyAction.SpeedDial
import dev.example.bbdroid.domain.HardwareKeyAction.TypeChar
import org.junit.Assert.assertEquals
import org.junit.Test

class SpeedDialKeysTest {
    private val keys = SpeedDialKeys { it.uppercaseChar() == 'M' }
    private val none = emptyList<HardwareKeyAction>()

    @Test fun letterWithoutSpeedDialTypesAtOnce() {
        assertEquals(listOf(TypeChar('s')), keys.onDown(KeyEvent.KEYCODE_S, TypeChar('s')))
        assertEquals(none, keys.onUp(KeyEvent.KEYCODE_S))
    }

    @Test fun assignedLetterTypesOnRelease() {
        assertEquals(none, keys.onDown(KeyEvent.KEYCODE_M, TypeChar('m')))
        assertEquals(listOf(TypeChar('m')), keys.onUp(KeyEvent.KEYCODE_M))
        assertEquals(none, keys.onUp(KeyEvent.KEYCODE_M))
    }

    @Test fun longPressOpensTheAppAndTypesNothing() {
        assertEquals(none, keys.onDown(KeyEvent.KEYCODE_M, TypeChar('m')))
        assertEquals(listOf(SpeedDial('M')), keys.onDown(KeyEvent.KEYCODE_M, SpeedDial('M')))
        assertEquals(none, keys.onUp(KeyEvent.KEYCODE_M))
    }

    @Test fun overlappingKeysKeepTheirOrder() {
        keys.onDown(KeyEvent.KEYCODE_M, TypeChar('m'))
        assertEquals(listOf(TypeChar('m'), TypeChar('a')), keys.onDown(KeyEvent.KEYCODE_A, TypeChar('a')))
        assertEquals(none, keys.onUp(KeyEvent.KEYCODE_M))
    }
}
