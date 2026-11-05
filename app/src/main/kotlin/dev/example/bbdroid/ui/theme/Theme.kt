package dev.example.bbdroid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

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
    val Accent = Color(0xFF00A8DF)
    val Divider = Color(0xFF23262B)
    val IconTop = Color(0xFF3A3F48)
    val IconBottom = Color(0xFF1C1F24)
    val IconBorder = Color(0xFF444A54)
    val BarBackground = Color(0xFF000000)
    val Danger = Color(0xFFE5484D)

    val panelBrush = Brush.linearGradient(listOf(PanelTop, PanelBottom))
    val iconBrush = Brush.linearGradient(listOf(IconTop, IconBottom))
}

@Composable
fun BBDroidTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = BB.Accent,
            background = BB.Background,
            surface = BB.PanelBottom,
            onBackground = BB.Text,
            onSurface = BB.Text,
            outline = BB.Divider,
        ),
        content = content,
    )
}
