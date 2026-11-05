package dev.example.bbdroid.ui

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import dev.example.bbdroid.ui.components.ActionItem
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.BBIcon
import android.appwidget.AppWidgetProviderInfo
import android.os.Bundle
import android.util.SizeF
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import dev.example.bbdroid.data.AppRepository
import dev.example.bbdroid.data.WidgetRepository
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.ui.theme.BB
import dev.example.bbdroid.ui.widgets.LongPressWidgetHostView
import kotlin.math.ceil

/**
 * Active Frames: pinned widget frames first (live content via AppWidgetHost), then recently opened apps.
 * Long-press anywhere enters edit mode: add widgets, reorder or remove frames.
 */
@Composable
fun FramesPage(
    widgetIds: List<Int>,
    frames: List<AppEntry>,
    editMode: Boolean,
    apps: AppRepository,
    widgets: WidgetRepository,
    onOpen: (AppEntry) -> Unit,
    onClose: (AppEntry) -> Unit,
    onEdit: (Boolean) -> Unit,
    onRemoveWidget: (Int) -> Unit,
    onMoveWidget: (Int, Int) -> Unit,
    onOpenPicker: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val enterEdit = { onEdit(true) }
    Column(Modifier.fillMaxSize()) {
        if (editMode) EditBar(onAdd = onOpenPicker, onSettings = onOpenSettings, onDone = { onEdit(false) })

        if (widgetIds.isEmpty() && frames.isEmpty() && !editMode) {
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onLongPress = { enterEdit() }) }.padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No Active Frames\n\nApps you open appear here.\nLong-press to add widget frames.\n" +
                        "Swipe left for apps, right for the Hub.",
                    color = BB.Muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                )
            }
            return@Column
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize()
                .pointerInput(editMode) { if (!editMode) detectTapGestures(onLongPress = { enterEdit() }) }
                .padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(
                widgetIds,
                key = { "w$it" },
                span = { id -> GridItemSpan(if (isWide(widgets.info(id))) 2 else 1) },
            ) { id ->
                WidgetFrame(id, widgets, editMode, enterEdit, onRemoveWidget, onMoveWidget)
            }
            items(frames, key = { "a${it.key}" }) { app ->
                AppFrameCard(app, apps, editMode, onOpen, onClose, enterEdit)
            }
        }
    }
}

@Composable
private fun EditBar(onAdd: () -> Unit, onSettings: () -> Unit, onDone: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(BB.Header).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Edit Frames", color = BB.Text, fontSize = 18.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f))
        ActionItem(BBIcons.settings, "Settings", onClick = onSettings)
        ActionItem(BBIcons.widget, "Add widget", tint = BB.Accent, onClick = onAdd)
        ActionItem(BBIcons.done, "Done", onClick = onDone)
        Spacer(Modifier.width(6.dp))
    }
    HorizontalDivider(color = BB.Accent, thickness = 2.dp)
}

/** Wide widgets (3+ cells or >= 180 dp min width) take the full row. */
private fun isWide(info: AppWidgetProviderInfo?): Boolean {
    info ?: return false
    val density = android.content.res.Resources.getSystem().displayMetrics.density
    return info.targetCellWidth >= 3 || info.minWidth / density >= 180f
}

private fun frameHeight(info: AppWidgetProviderInfo, density: Float): Dp {
    val minHeightDp = info.minHeight / density
    val cells = maxOf(info.targetCellHeight, ceil(minHeightDp / 80f).toInt()).coerceIn(1, 4)
    return (cells * 100).coerceIn(120, 380).dp
}

@Composable
private fun WidgetFrame(
    id: Int,
    widgets: WidgetRepository,
    editMode: Boolean,
    onLongPress: () -> Unit,
    onRemove: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    val info = remember(id) { widgets.info(id) } ?: return
    val density = LocalDensity.current.density
    Box(
        Modifier.fillMaxWidth().height(frameHeight(info, density))
            .background(BB.panelBrush, PanelShape)
            .border(1.dp, if (editMode) BB.Accent else BB.PanelBorder, PanelShape),
    ) {
        AndroidView(
            factory = { ctx ->
                (widgets.host.createView(ctx, id, info) as LongPressWidgetHostView).apply {
                    setPadding(0, 0, 0, 0)
                    // Tell the widget its real size so it can pick the right layout (Android 12+ API).
                    addOnLayoutChangeListener { v, l, t, r, b, ol, ot, orr, ob ->
                        if (r - l != orr - ol || b - t != ob - ot) {
                            val d = v.resources.displayMetrics.density
                            (v as LongPressWidgetHostView).updateAppWidgetSize(
                                Bundle(), listOf(SizeF((r - l) / d, (b - t) / d)),
                            )
                        }
                    }
                }
            },
            update = { it.onLongPress = onLongPress },
            modifier = Modifier.fillMaxSize(),
        )
        if (editMode) {
            // Blocks touches to the widget while editing and shows the controls.
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))
                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                Row(
                    Modifier.align(Alignment.BottomEnd).background(BB.Background.copy(alpha = 0.85f)),
                ) {
                    IconAction(BBIcons.left, "Move earlier", size = 18.dp) { onMove(id, -1) }
                    IconAction(BBIcons.right, "Move later", size = 18.dp) { onMove(id, 1) }
                    IconAction(BBIcons.close, "Remove widget", size = 16.dp) { onRemove(id) }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppFrameCard(
    app: AppEntry,
    repository: AppRepository,
    editMode: Boolean,
    onOpen: (AppEntry) -> Unit,
    onClose: (AppEntry) -> Unit,
    onLongPress: () -> Unit,
) {
    val tracker = rememberLaunchTracker()
    Column(
        Modifier
            .then(tracker.modifier)
            .aspectRatio(0.62f) // tall cards, roughly the screen's shape like BB10 frames
            .background(BB.panelBrush, PanelShape)
            .border(1.dp, if (editMode) BB.Accent else BB.PanelBorder, PanelShape)
            .combinedClickable(
                onClick = { if (!editMode) { tracker.mark(); onOpen(app) } },
                onLongClick = onLongPress,
                onClickLabel = "Open ${app.label}",
                onLongClickLabel = "Edit frames",
            ),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            AppIconImage(app, repository, 56.dp)
        }
        Row(
            Modifier.fillMaxWidth().background(BB.Background.copy(alpha = 0.6f)).padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                app.label, color = BB.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            IconAction(BBIcons.close, "Close ${app.label}", tint = BB.TextIcon, size = 14.dp) { onClose(app) }
        }
    }
}
