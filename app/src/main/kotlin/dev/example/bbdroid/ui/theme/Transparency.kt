package dev.example.bbdroid.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import kotlin.math.abs

/**
 * Per-surface wallpaper transparency settings (Settings > Look > Transparency).
 * Each value is in 0f..1f where 0f = solid (opaque) and 1f = fully transparent.
 * When [wallpaper] is false, every effective value collapses to 0f (classic solid dark BB10 theme).
 */
data class BBTransparency(
    val wallpaper: Boolean = true,
    val launcher: Float = DEFAULT_LAUNCHER,
    val frames: Float = DEFAULT_FRAMES,
    val hub: Float = DEFAULT_HUB,
) {
    private val l: Float = if (wallpaper) launcher.coerceIn(0f, 1f) else 0f
    private val f: Float = if (wallpaper) frames.coerceIn(0f, 1f) else 0f
    private val h: Float = if (wallpaper) hub.coerceIn(0f, 1f) else 0f

    val launcherTranslucent: Boolean get() = l > 0.01f
    val framesTranslucent: Boolean get() = f > 0.01f
    val hubTranslucent: Boolean get() = h > 0.01f

    val launcherBgAlpha: Float get() = 1f - l
    val iconTileAlpha: Float get() = (1f - l * 0.70f).coerceIn(0.30f, 1f)
    val bottomScrimBottomAlpha: Float get() = ((1f - l) * 1.15f).coerceIn(0f, 1f)

    val frameBgAlpha: Float get() = 1f - f
    val frameStripAlpha: Float get() = (0.85f * (1f - f * 0.74f)).coerceIn(0.22f, 0.85f)
    val frameContentAlpha: Float get() = (1f - f * 0.55f).coerceIn(0.45f, 1f)

    val hubBgAlpha: Float get() = 1f - h
    val hubHeaderAlpha: Float get() = (1f - h * 0.85f).coerceIn(0.15f, 1f)
    val hubRailAlpha: Float get() = (1f - h * 0.90f).coerceIn(0.10f, 1f)

    // Precomputed reusable drawing objects so tiles, frames, and Hub rows avoid per-recomposition allocations.
    val iconTileBrush: Brush = if (launcherTranslucent) {
        Brush.linearGradient(listOf(BB.IconTop.copy(alpha = iconTileAlpha), BB.IconBottom.copy(alpha = iconTileAlpha)))
    } else {
        BB.iconBrush
    }

    val frameBrush: Brush = Brush.verticalGradient(
        listOf(BB.FrameTop.copy(alpha = frameBgAlpha), BB.FrameBottom.copy(alpha = frameBgAlpha)),
    )

    val bottomChromeBrush: Brush = Brush.verticalGradient(
        listOf(BB.GridBackground.copy(alpha = launcherBgAlpha), Color.Black.copy(alpha = bottomScrimBottomAlpha)),
    )

    val labelShadowStyle: TextStyle = if (launcherTranslucent) {
        TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1.5f), blurRadius = 4f))
    } else {
        TextStyle.Default
    }

    val hubHighContrastText: Boolean = hubBgAlpha < 0.70f

    val hubTitleStyle: TextStyle = if (hubHighContrastText) {
        TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.75f), offset = Offset(0f, 1f), blurRadius = 3f))
    } else {
        TextStyle.Default
    }

    fun matches(preset: Preset): Boolean =
        abs(launcher.coerceIn(0f, 1f) - preset.launcher) < 0.02f &&
            abs(frames.coerceIn(0f, 1f) - preset.frames) < 0.02f &&
            abs(hub.coerceIn(0f, 1f) - preset.hub) < 0.02f

    data class Preset(val name: String, val launcher: Float, val frames: Float, val hub: Float)

    companion object {
        const val DEFAULT_LAUNCHER = 0.75f
        const val DEFAULT_FRAMES = 0.25f
        const val DEFAULT_HUB = 0.25f

        val PRESETS = listOf(
            Preset("Solid", 0f, 0f, 0f),
            Preset("Glass", 0.75f, 0.25f, 0.25f),
            Preset("Clear", 0.92f, 0.55f, 0.65f),
        )

        fun clamp(value: Float): Float = (Math.round(value * 100f) / 100f).coerceIn(0f, 1f)
    }
}

val LocalBBTransparency = staticCompositionLocalOf { BBTransparency() }
