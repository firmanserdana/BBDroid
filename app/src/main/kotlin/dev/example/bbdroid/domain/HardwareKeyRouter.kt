package dev.example.bbdroid.domain

import android.view.KeyEvent

sealed interface HardwareKeyAction {
    data class TypeChar(val ch: Char) : HardwareKeyAction
    data object OpenHub : HardwareKeyAction
    data object PrevPage : HardwareKeyAction
    data object NextPage : HardwareKeyAction
    data object Escape : HardwareKeyAction
}

/**
 * Pure key router for physical keyboards (e.g., Unihertz Titan 2 Elite or Bluetooth keyboards).
 * Supports BB10-style type-to-search, Ctrl+H (Hub), Escape, and left/right page navigation.
 */
object HardwareKeyRouter {
    fun route(
        keyCode: Int,
        unicodeChar: Int,
        isCtrlPressed: Boolean,
        isAltPressed: Boolean,
        isMetaPressed: Boolean,
    ): HardwareKeyAction? = when {
        keyCode == KeyEvent.KEYCODE_ESCAPE -> HardwareKeyAction.Escape
        isCtrlPressed && keyCode == KeyEvent.KEYCODE_H -> HardwareKeyAction.OpenHub
        !isCtrlPressed && !isAltPressed && !isMetaPressed && keyCode == KeyEvent.KEYCODE_DPAD_LEFT ->
            HardwareKeyAction.PrevPage
        !isCtrlPressed && !isAltPressed && !isMetaPressed && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT ->
            HardwareKeyAction.NextPage
        !isCtrlPressed && !isAltPressed && !isMetaPressed &&
            unicodeChar > 0 && Character.isLetterOrDigit(unicodeChar) ->
            HardwareKeyAction.TypeChar(unicodeChar.toChar())
        else -> null
    }
}
