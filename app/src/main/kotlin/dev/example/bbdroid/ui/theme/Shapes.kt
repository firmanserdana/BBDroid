package dev.example.bbdroid.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * User-adjustable corner style (Settings > Look > Corners). One radius for Active Frames drives the rest,
 * so tiles, controls, icons and the quick settings sheet stay in proportion.
 */
data class BBShapes(val frameRadius: Float, val shadows: Boolean) {
    private fun r(f: Float): Dp = (frameRadius * f).coerceAtLeast(MIN_RADIUS).dp
    val frame = RoundedCornerShape(r(1f))
    val icon = RoundedCornerShape(r(0.8f))
    val tile = RoundedCornerShape(r(0.7f))
    val control = RoundedCornerShape(r(0.5f))
    val sheet = RoundedCornerShape(bottomStart = r(1.2f), bottomEnd = r(1.2f))
    val frameShadow: Dp = if (shadows) 10.dp else 0.dp
    val sheetShadow: Dp = if (shadows) 16.dp else 0.dp

    companion object {
        const val MIN_RADIUS = 2f
        const val MAX_RADIUS = 32f
        const val DEFAULT_RADIUS = 20f
        /** Presets shown as quick choices; the slider allows anything in between. */
        val PRESETS = listOf("Square" to 2f, "Soft" to 20f, "Round" to 30f)
    }
}

val LocalBBShapes = staticCompositionLocalOf { BBShapes(BBShapes.DEFAULT_RADIUS, shadows = true) }

