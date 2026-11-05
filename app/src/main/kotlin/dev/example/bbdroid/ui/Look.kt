package dev.example.bbdroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.example.bbdroid.ui.components.BBIcon
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.theme.BB

/** Draw app icons from their monochrome layer (uniform grid). */
val LocalMonoIcons = compositionLocalOf { false }

/** Where the last tapped app tile/frame was on screen, so the app can zoom open from it. */
class LaunchSource { var bounds: androidx.compose.ui.geometry.Rect? = null }
val LocalLaunchSource = staticCompositionLocalOf { LaunchSource() }

/** Tracks one element's bounds; call [mark] from its click handler before launching. */
class LaunchTracker(private val source: LaunchSource) {
    private var coords: LayoutCoordinates? = null
    val modifier: Modifier = Modifier.onGloballyPositioned { coords = it }
    fun mark() { source.bounds = coords?.takeIf { it.isAttached }?.boundsInWindow() }
}

@Composable
fun rememberLaunchTracker(): LaunchTracker {
    val source = LocalLaunchSource.current
    return remember(source) { LaunchTracker(source) }
}

/** BB10-style options sheet for the look of Home. Opened from Edit Frames. */
@Composable
fun LookSheet(
    monoIcons: Boolean,
    onMonoIcons: (Boolean) -> Unit,
    wallpaper: Boolean,
    onWallpaper: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = null, indication = null, onClick = onClose),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier.fillMaxWidth().background(BB.panelBrush)
                .clickable(interactionSource = null, indication = null) { }
                .navigationBarsPadding(),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                BBIcon(BBIcons.palette, null, tint = BB.Accent, size = 20.dp)
                Text("Look", color = BB.Text, fontSize = 20.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f).padding(start = 12.dp))
                IconAction(BBIcons.close, "Close", tint = BB.Muted, size = 16.dp, onClick = onClose)
            }
            HorizontalDivider(color = BB.Accent, thickness = 2.dp)
            Option("App icons", "Monochrome uses each app's single-colour icon (Android 13+) where it has one.") {
                Choice("Colour", !monoIcons) { onMonoIcons(false) }
                Choice("Monochrome", monoIcons) { onMonoIcons(true) }
            }
            HorizontalDivider(color = BB.Divider)
            Option("Wallpaper behind Active Frames", "Shows your system wallpaper, dimmed.") {
                Choice("On", wallpaper) { onWallpaper(true) }
                Choice("Off", !wallpaper) { onWallpaper(false) }
            }
        }
    }
}

@Composable
private fun Option(title: String, hint: String, choices: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, color = BB.Text, fontSize = 15.sp)
        Text(hint, color = BB.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { choices() }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) BB.Accent else BB.TextIcon,
        fontSize = 13.sp,
        modifier = Modifier
            .background(if (selected) BB.Accent.copy(alpha = 0.18f) else BB.Header, PanelShape)
            .border(1.dp, if (selected) BB.Accent else BB.PanelBorder, PanelShape)
            .clickable(onClick = onClick)
            .semantics { role = Role.RadioButton; this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}
