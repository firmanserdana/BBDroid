package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.theme.LocalBBShapes
import androidx.compose.ui.draw.clip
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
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

/** Bumped whenever custom app icons are imported or reset so tiles redraw immediately. */
val LocalIconRevision = compositionLocalOf { 0 }

/** Where the last tapped app tile/frame was on screen, so the app can zoom open from it. */
class LaunchSource { var bounds: androidx.compose.ui.geometry.Rect? = null }
val LocalLaunchSource = staticCompositionLocalOf { LaunchSource() }

/** Tracks one element's bounds; call [mark] from its click handler before launching. */
class LaunchTracker(private val source: LaunchSource) {
    private var coords: LayoutCoordinates? = null
    val modifier: Modifier = Modifier.onPlaced { coords = it }
    fun mark() { source.bounds = coords?.takeIf { it.isAttached }?.boundsInWindow() }
}

@Composable
fun rememberLaunchTracker(): LaunchTracker {
    val source = LocalLaunchSource.current
    return remember(source) { LaunchTracker(source) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun Option(title: String, hint: String?, choices: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(title, color = BB.Text, fontSize = 15.sp)
        if (hint != null) Text(hint, color = BB.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) { choices() }
    }
}

@Composable
internal fun Choice(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) BB.Accent else BB.TextIcon,
        fontSize = 13.sp,
        modifier = Modifier
            .clip(LocalBBShapes.current.control)
            .background(if (selected) BB.Accent.copy(alpha = 0.18f) else BB.Header, LocalBBShapes.current.control)
            .border(1.dp, if (selected) BB.Accent else BB.PanelBorder, LocalBBShapes.current.control)
            .clickable(onClick = onClick)
            .semantics { role = Role.RadioButton; this.selected = selected }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

/**
 * Bottom padding equal to how much the on-screen keyboard overlaps this element (edge-to-edge window).
 * Unlike imePadding, it accounts for whatever sits below the element (bottom bar, nav bar), so no gap opens up.
 */
fun Modifier.keyboardOverlapPadding(): Modifier = composed {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val view = androidx.compose.ui.platform.LocalView.current
    val ime = androidx.compose.foundation.layout.WindowInsets.ime.getBottom(density)
    var belowPx by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    this
        .onGloballyPositioned { belowPx = (view.rootView.height - it.boundsInWindow().bottom).toInt().coerceAtLeast(0) }
        .padding(bottom = with(density) { (ime - belowPx).coerceAtLeast(0).toDp() })
}
