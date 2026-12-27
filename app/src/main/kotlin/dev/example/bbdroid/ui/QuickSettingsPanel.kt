package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.theme.LocalBBShapes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.heightIn
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import dev.example.bbdroid.ui.components.BBIcon
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.BBSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.example.bbdroid.data.QsState
import dev.example.bbdroid.domain.QsTileId
import dev.example.bbdroid.ui.theme.BB
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

/** Callbacks for the quick settings panel. Kept in one holder so HomeScreen stays readable. */
@androidx.compose.runtime.Stable
class QsUi(
    val state: QsState,
    val tiles: List<QsTileId> = QsTileId.DEFAULT_ORDER,
    val onTorch: (Boolean) -> Unit,
    val onAutoRotate: (Boolean) -> Unit,
    val onDnd: (Boolean) -> Unit,
    val onBrightness: (Float) -> Unit,
    val onAutoBrightness: (Boolean) -> Unit,
    /** Opens a system screen or panel; the panel closes afterwards. */
    val onOpen: (Intent) -> Unit,
    val onGrantWriteSettings: () -> Unit,
    val onOpenLauncherSettings: () -> Unit = {},
    val onClose: () -> Unit,
)

/**
 * BB10-style pull-down quick settings: clock and battery header, a grid of square toggle tiles,
 * a brightness row, and a grab handle at the bottom. Tiles that Android won't let a normal app toggle
 * (Wi-Fi, Bluetooth, airplane mode) open the matching system panel.
 */
@Composable
fun QuickSettingsPanel(ui: QsUi, modifier: Modifier = Modifier) {
    val s = ui.state
    // Rounded bottom corners and a soft shadow: the panel reads as a sheet dropped over Home.
    Column(
        modifier.fillMaxWidth()
            .shadow(LocalBBShapes.current.sheetShadow, LocalBBShapes.current.sheet, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(LocalBBShapes.current.sheet)
            .background(BB.panelBrush)
            .padding(top = 8.dp),
    ) {
        Header(s, ui.onOpenLauncherSettings)
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ui.tiles.chunked(4).forEach { rowTiles ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    rowTiles.forEach { tileId ->
                        RenderQsTile(tileId, s, ui)
                    }
                    repeat(4 - rowTiles.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        BrightnessRow(ui)
        // Grab handle: drag up (or tap) to close.
        Box(
            Modifier.fillMaxWidth().height(28.dp).clickable(onClick = ui.onClose).semantics { contentDescription = "Close quick settings" },
            contentAlignment = Alignment.Center,
        ) { Box(Modifier.size(width = 40.dp, height = 4.dp).background(BB.Muted, PillShape)) }
    }
}

@Composable
private fun RowScope.RenderQsTile(tileId: QsTileId, s: QsState, ui: QsUi) {
    when (tileId) {
        QsTileId.WIFI -> Tile(BBIcons.wifi, "Wi-Fi", s.wifiOn) {
            ui.onOpen(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        }
        QsTileId.BLUETOOTH -> Tile(BBIcons.bluetooth, "Bluetooth", s.bluetoothOn) {
            ui.onOpen(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        QsTileId.AIRPLANE -> Tile(BBIcons.airplane, "Airplane", s.airplaneOn) {
            ui.onOpen(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
        }
        QsTileId.FLASHLIGHT -> Tile(
            BBIcons.flashlight, "Flashlight", s.torchOn,
            enabled = s.torchAvailable,
            status = if (s.torchAvailable) null else "None",
        ) { ui.onTorch(!s.torchOn) }
        QsTileId.ROTATION -> Tile(
            BBIcons.rotate, "Rotation", s.autoRotate.takeIf { s.canWriteSettings },
            status = if (s.canWriteSettings) null else "Allow",
        ) {
            if (s.canWriteSettings) ui.onAutoRotate(!s.autoRotate) else ui.onGrantWriteSettings()
        }
        QsTileId.DND -> Tile(
            BBIcons.dnd, "Do not disturb", s.dndOn.takeIf { s.canControlDnd },
            status = if (s.canControlDnd) null else "Settings",
        ) {
            if (s.canControlDnd) ui.onDnd(!s.dndOn) else ui.onOpen(Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS))
        }
        QsTileId.VOLUME -> Tile(BBIcons.volume, "Volume", null) {
            ui.onOpen(Intent(Settings.Panel.ACTION_VOLUME))
        }
        QsTileId.SETTINGS -> Tile(BBIcons.settings, "Settings", null) {
            ui.onOpen(Intent(Settings.ACTION_SETTINGS))
        }
        QsTileId.HOTSPOT -> Tile(BBIcons.wifi, "Hotspot", null) {
            ui.onOpen(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        }
        QsTileId.DISPLAY -> Tile(BBIcons.brightness, "Display", null) {
            ui.onOpen(Intent(Settings.ACTION_DISPLAY_SETTINGS))
        }
        QsTileId.BATTERY -> Tile(
            BBIcons.settings, "Battery", null,
            status = if (s.batteryPercent >= 0) "${s.batteryPercent}%" else "Open",
        ) { ui.onOpen(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }
    }
}

@Composable
private fun Header(s: QsState, onOpenSettings: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1_000L * (60 - (now / 1000) % 60)); now = System.currentTimeMillis() } }
    val date = remember(now) { Date(now) }
    // Observable locale: the date pattern follows a language change without restarting.
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(DateFormat.getTimeInstance(DateFormat.SHORT).format(date), color = BB.Text, fontSize = 34.sp, fontWeight = FontWeight.Light)
        Spacer(Modifier.width(12.dp))
        Text(
            android.text.format.DateFormat.format(
                android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), date,
            ).toString(),
            color = BB.Muted, fontSize = 13.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(bottom = 6.dp),
        )
        if (s.batteryPercent >= 0) {
            Text(
                "${s.batteryPercent}%" + if (s.charging) " ⚡" else "",
                color = if (s.batteryPercent <= 15 && !s.charging) BB.Danger else BB.TextIcon,
                fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        dev.example.bbdroid.ui.components.IconAction(
            BBIcons.settings,
            "BBDroid settings",
            tint = BB.Accent,
            size = 18.dp,
            onClick = onOpenSettings,
        )
    }
}

/** Square BB10-style tile. `on == null` means a shortcut tile with no on/off state. */
@Composable
private fun RowScope.Tile(
    icon: Int,
    label: String,
    on: Boolean?,
    enabled: Boolean = true,
    status: String? = null,
    onClick: () -> Unit,
) {
    val active = on == true && enabled
    Column(
        Modifier
            .weight(1f)
            .heightIn(min = 84.dp) // grows with large system font sizes
            .clip(LocalBBShapes.current.tile)
            .background(if (active) BB.Accent.copy(alpha = 0.22f) else BB.Header, LocalBBShapes.current.tile)
            .border(1.dp, if (active) BB.Accent.copy(alpha = 0.8f) else BB.PanelBorder.copy(alpha = 0.6f), LocalBBShapes.current.tile)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics {
                contentDescription = label
                if (on != null) { role = Role.Switch; stateDescription = if (on) "On" else "Off" }
            }
            .padding(8.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        BBIcon(icon, null, tint = if (active) BB.Accent else if (enabled) BB.TextIcon else BB.Muted, size = 22.dp)
        Column {
            Text(label, color = if (enabled) BB.Text else BB.Muted, fontSize = 12.sp, maxLines = 2, lineHeight = 14.sp)
            Text(
                status ?: when (on) { null -> "Open"; true -> "On"; false -> "Off" },
                color = if (active) BB.Accent else BB.Muted, fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun BrightnessRow(ui: QsUi) {
    val s = ui.state
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        BBIcon(BBIcons.brightness, "Brightness", tint = BB.TextIcon, size = 22.dp, modifier = Modifier.padding(end = 12.dp))
        if (s.canWriteSettings) {
            var value by remember(s.brightness) { mutableFloatStateOf(s.brightness) }
            BBSlider(
                value = value,
                onValueChange = { value = it; ui.onBrightness(it) },
                modifier = Modifier.weight(1f),
                description = "Brightness",
            )
            Text(
                "Auto",
                color = if (s.autoBrightness) BB.Accent else BB.Muted,
                fontSize = 12.sp,
                modifier = Modifier
                    .clickable { ui.onAutoBrightness(!s.autoBrightness) }
                    .semantics { role = Role.Switch; stateDescription = if (s.autoBrightness) "On" else "Off" }
                    .padding(start = 10.dp, top = 12.dp, bottom = 12.dp),
            )
        } else {
            Text(
                "Allow BBDroid to change brightness",
                color = BB.Accent, fontSize = 13.sp,
                modifier = Modifier.weight(1f).clickable(onClick = ui.onGrantWriteSettings).padding(vertical = 14.dp),
            )
        }
    }
}
