package dev.example.bbdroid.domain

import android.view.KeyEvent

sealed interface HardwareKeyAction {
    data class TypeChar(val ch: Char) : HardwareKeyAction
    data class SpeedDial(val letter: Char) : HardwareKeyAction
    data object OpenHub : HardwareKeyAction
    data object PrevPage : HardwareKeyAction
    data object NextPage : HardwareKeyAction
    data object Escape : HardwareKeyAction
}

/**
 * Pure key router for physical keyboards (e.g., Unihertz Titan 2 Elite or Bluetooth keyboards).
 * Supports BB10-style type-to-search, speed-dial shortcuts (long-press or Alt + A–Z),
 * Ctrl+H (Hub), Escape, and left/right page navigation.
 */
object HardwareKeyRouter {
    fun route(
        keyCode: Int,
        unicodeChar: Int,
        isCtrlPressed: Boolean,
        isAltPressed: Boolean,
        isMetaPressed: Boolean,
        isLongPress: Boolean = false,
    ): HardwareKeyAction? {
        val letter = letterFromKeyCode(keyCode)
        return when {
            keyCode == KeyEvent.KEYCODE_ESCAPE -> HardwareKeyAction.Escape
            isCtrlPressed && keyCode == KeyEvent.KEYCODE_H -> HardwareKeyAction.OpenHub
            letter != null && !isCtrlPressed && !isMetaPressed && (isLongPress || isAltPressed) ->
                HardwareKeyAction.SpeedDial(letter)
            !isCtrlPressed && !isAltPressed && !isMetaPressed && keyCode == KeyEvent.KEYCODE_DPAD_LEFT ->
                HardwareKeyAction.PrevPage
            !isCtrlPressed && !isAltPressed && !isMetaPressed && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ->
                HardwareKeyAction.NextPage
            !isCtrlPressed && !isAltPressed && !isMetaPressed && !isLongPress &&
                unicodeChar > 0 && Character.isLetterOrDigit(unicodeChar) ->
                HardwareKeyAction.TypeChar(unicodeChar.toChar())
            else -> null
        }
    }

    private fun letterFromKeyCode(keyCode: Int): Char? =
        if (keyCode in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z) {
            ('A' + (keyCode - KeyEvent.KEYCODE_A))
        } else {
            null
        }
}

/**
 * Tells a typed letter from a speed-dial long-press. A letter that has an app assigned is held back until its key goes
 * up (type-to-search) or repeats as a long-press (speed-dial); every other key acts at once. Order is always kept.
 */
class SpeedDialKeys(private val hasSpeedDial: (Char) -> Boolean) {
    private var heldKeyCode = KeyEvent.KEYCODE_UNKNOWN
    private var held: HardwareKeyAction.TypeChar? = null

    fun onDown(keyCode: Int, action: HardwareKeyAction?): List<HardwareKeyAction> {
        if (action is HardwareKeyAction.SpeedDial && keyCode == heldKeyCode) {
            clear()
            return listOf(action)
        }
        val before = flush()
        if (action is HardwareKeyAction.TypeChar && hasSpeedDial(action.ch)) {
            heldKeyCode = keyCode
            held = action
            return before
        }
        return before + listOfNotNull(action)
    }

    fun onUp(keyCode: Int): List<HardwareKeyAction> = if (keyCode == heldKeyCode) flush() else emptyList()

    fun clear() {
        heldKeyCode = KeyEvent.KEYCODE_UNKNOWN
        held = null
    }

    private fun flush(): List<HardwareKeyAction> = listOfNotNull(held).also { clear() }
}
