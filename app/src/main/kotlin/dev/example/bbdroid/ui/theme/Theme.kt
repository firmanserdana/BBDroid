package dev.example.bbdroid.ui.theme

import android.content.Context
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** User-selectable accent colours (Settings > Look > Accent). */
enum class BBAccent(val id: String, val label: String, val color: Color) {
    CYAN("cyan", "BB Cyan", Color(0xFF00A8DF)),
    EMERALD("emerald", "Emerald", Color(0xFF28B485)),
    AMBER("amber", "Amber", Color(0xFFE5A02A)),
    CRIMSON("crimson", "Crimson", Color(0xFFE5484D)),
    VIOLET("violet", "Violet", Color(0xFF9B7BFF)),
    DYNAMIC("dynamic", "System", Color(0xFF00A8DF)),
    ;

    companion object {
        fun fromId(id: String?): BBAccent = entries.firstOrNull { it.id == id } ?: CYAN

        fun resolveColor(accent: BBAccent, context: Context): Color {
            if (accent != DYNAMIC) return accent.color
            return runCatching {
                Color(context.resources.getColor(android.R.color.system_accent1_200, context.theme))
            }.getOrDefault(CYAN.color)
        }
    }
}

/** Visual tokens from docs/reference/retro-shell.html (BB10 skin). Original values, no BlackBerry assets. */
object BB {
    val Background = Color(0xFF0C0D0F)
    val GridBackground = Color(0xFF0A0B0D)
    val PanelTop = Color(0xFF23262C)
    val PanelBottom = Color(0xFF15171B)
    val PanelBorder = Color(0xFF2F333A)
    val AppBackground = Color(0xFF101215)
    val Header = Color(0xFF1A1D22)
    val Text = Color(0xFFEAEAEA)
    val TextIcon = Color(0xFFCFD2D8)
    val Muted = Color(0xFF99AAAA)
    var Accent: Color by mutableStateOf(BBAccent.CYAN.color)
    val Divider = Color(0xFF23262B)
    val IconTop = Color(0xFF3A3F48)
    val IconBottom = Color(0xFF1C1F24)
    val IconBorder = Color(0xFF444A54)
    val IconTopGlass = Color(0x993A3F48)
    val IconBottomGlass = Color(0x991C1F24)
    val IconBorderGlass = Color(0x4DFFFFFF)
    val BarBackground = Color(0xFF000000)
    val Danger = Color(0xFFE5484D)

    // Active Frame cards: bevelled dark glass look.
    val FrameTop = Color(0xFF262A31)
    val FrameBottom = Color(0xFF14161A)
    val FrameBorder = Color(0xFF30353D)
    val FrameStrip = Color(0xCC0A0B0D)

    val panelBrush = Brush.linearGradient(listOf(PanelTop, PanelBottom))
    val iconBrush = Brush.linearGradient(listOf(IconTop, IconBottom))
    val iconGlassBrush = Brush.linearGradient(listOf(IconTopGlass, IconBottomGlass))
    val bottomBarScrim = Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f)))
    val frameBrush = Brush.verticalGradient(listOf(FrameTop, FrameBottom))
    /** Hairline frame edge: faint light at the top fading out towards the bottom (soft, not boxy). */
    val frameEdge = Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x0FFFFFFF), Color(0x00FFFFFF)))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BBDroidTheme(accent: Color = BBAccent.CYAN.color, content: @Composable () -> Unit) {
    BB.Accent = accent
    val ripple = remember(accent) {
        RippleConfiguration(
            color = accent,
            rippleAlpha = RippleAlpha(draggedAlpha = 0.16f, focusedAlpha = 0.24f, hoveredAlpha = 0.08f, pressedAlpha = 0.28f),
        )
    }
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = accent,
            background = BB.Background,
            surface = BB.PanelBottom,
            onBackground = BB.Text,
            onSurface = BB.Text,
            outline = BB.Divider,
        ),
    ) {
        // Flat edges like BB10: no stretch/glow when a list or the home strip hits its end.
        CompositionLocalProvider(LocalRippleConfiguration provides ripple, LocalOverscrollFactory provides null, content = content)
    }
}
