package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.theme.LocalBBShapes
import dev.example.bbdroid.ui.theme.LocalBBTransparency
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.shadow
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.example.bbdroid.data.MediaFrameState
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
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import dev.example.bbdroid.data.AppRepository
import dev.example.bbdroid.data.RecentFrame
import dev.example.bbdroid.data.WidgetRepository
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.ui.theme.BB
import dev.example.bbdroid.ui.widgets.LongPressWidgetHostView
import dev.example.bbdroid.ui.widgets.WidgetTheme
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import kotlin.math.ceil

/**
 * Active Frames: pinned widget frames first (live content via AppWidgetHost), then recently opened apps.
 * Long-press anywhere enters edit mode: add widgets, reorder or remove frames.
 */
@Composable
fun FramesPage(
    widgetIds: List<Int>,
    frames: List<AppEntry>,
    recentFrames: List<RecentFrame> = emptyList(),
    editMode: Boolean,
    apps: AppRepository,
    widgets: WidgetRepository,
    onOpen: (AppEntry) -> Unit,
    onClose: (AppEntry) -> Unit,
    onOpenRecent: (RecentFrame) -> Unit = {},
    onCloseRecent: (RecentFrame) -> Unit = {},
    onEdit: (Boolean) -> Unit,
    onRemoveWidget: (Int) -> Unit,
    onMoveWidget: (Int, Int) -> Unit,
    onOpenPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseAll: () -> Unit = {},
    pinnedPackages: Set<String> = emptySet(),
    onTogglePinFrame: (String) -> Unit = {},
    mediaFrame: MediaFrameState? = null,
    onMediaPlayPause: () -> Unit = {},
    onMediaNext: () -> Unit = {},
    onMediaPrev: () -> Unit = {},
    onMediaOpen: () -> Unit = {},
    frameColumns: Int = 2,
    frameAspectRatio: Float = 0.62f,
    hubSummary: (String) -> FrameHub?,
) {
    val enterEdit = remember(onEdit) { { onEdit(true) } }
    val sortedRecents = remember(recentFrames, pinnedPackages) {
        recentFrames.sortedByDescending { it.packageName in pinnedPackages }
    }
    val sortedFrames = remember(frames, pinnedPackages) {
        frames.sortedByDescending { it.packageName in pinnedPackages }
    }
    val hasAppFrames = sortedRecents.isNotEmpty() || sortedFrames.isNotEmpty()
    Column(Modifier.fillMaxSize()) {
        if (editMode) {
            EditBar(
                showCloseAll = hasAppFrames,
                onCloseAll = onCloseAll,
                onAdd = onOpenPicker,
                onSettings = onOpenSettings,
                onDone = { onEdit(false) },
            )
        }

        if (widgetIds.isEmpty() && sortedFrames.isEmpty() && sortedRecents.isEmpty() && mediaFrame == null && !editMode) {
            val t = LocalBBTransparency.current
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onLongPress = { enterEdit() }) }.padding(32.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "No Active Frames\n\nApps you open appear here.\nLong-press to add widget frames.\n" +
                        "Swipe left for apps, right for the Hub.",
                    color = if (t.wallpaper) Color.White else BB.Muted,
                    fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center,
                    style = if (t.wallpaper) {
                        TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1.5f), blurRadius = 4f))
                    } else {
                        TextStyle.Default
                    },
                )
            }
            return@Column
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(frameColumns),
            modifier = Modifier.fillMaxSize()
                .pointerInput(editMode) { if (!editMode) detectTapGestures(onLongPress = { enterEdit() }) }
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (mediaFrame != null) {
                item(
                    key = "media_now_playing",
                    span = { GridItemSpan(frameColumns) },
                    contentType = { "media" },
                ) {
                    MediaFrameCard(
                        media = mediaFrame,
                        editMode = editMode,
                        onPlayPause = onMediaPlayPause,
                        onNext = onMediaNext,
                        onPrev = onMediaPrev,
                        onOpen = onMediaOpen,
                        onLongPress = enterEdit,
                    )
                }
            }
            items(
                widgetIds,
                key = { "w$it" },
                span = { id -> GridItemSpan(if (isWide(widgets.info(id))) frameColumns else 1) },
                contentType = { "widget" },
            ) { id ->
                WidgetFrame(id, widgets, editMode, enterEdit, onRemoveWidget, onMoveWidget)
            }
            if (sortedRecents.isNotEmpty()) {
                items(sortedRecents, key = { "r${it.taskId}" }, contentType = { "recent" }) { recent ->
                    val pinned = recent.packageName in pinnedPackages
                    Box(Modifier.animateItem()) {
                        SwipeToCloseFrame(enabled = editMode && !pinned, onClose = { onCloseRecent(recent) }) {
                            RecentFrameCard(
                                recent,
                                hubSummary(recent.packageName),
                                editMode,
                                pinned,
                                frameAspectRatio,
                                onOpenRecent,
                                onCloseRecent,
                                { onTogglePinFrame(recent.packageName) },
                                enterEdit,
                            )
                        }
                    }
                }
            } else {
                items(sortedFrames, key = { "a${it.key}" }, contentType = { "app" }) { app ->
                    val pinned = app.packageName in pinnedPackages
                    Box(Modifier.animateItem()) {
                        SwipeToCloseFrame(enabled = editMode && !pinned, onClose = { onClose(app) }) {
                            AppFrameCard(
                                app,
                                apps,
                                hubSummary(app.packageName),
                                editMode,
                                pinned,
                                frameAspectRatio,
                                onOpen,
                                onClose,
                                { onTogglePinFrame(app.packageName) },
                                enterEdit,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditBar(
    showCloseAll: Boolean,
    onCloseAll: () -> Unit,
    onAdd: () -> Unit,
    onSettings: () -> Unit,
    onDone: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().background(BB.Header).padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Edit Frames", color = BB.Text, fontSize = 18.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f))
        if (showCloseAll) ActionItem(BBIcons.delete, "Close all", tint = BB.Danger, onClick = onCloseAll)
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

/** Latest Hub activity for an app, shown live on its frame (BB10 frames showed the app's current content). */
@androidx.compose.runtime.Immutable
data class FrameHub(val unread: Int, val title: String, val text: String)

private val TitleStripHeight = 32.dp

/**
 * One BB10 Active Frame: dark bevelled card (light top edge, dark bottom edge), content clipped inside,
 * and a title strip along the bottom. Accent outline while editing. Used for widget and app frames alike.
 */
@Composable
private fun FrameShell(
    title: String,
    editMode: Boolean,
    modifier: Modifier = Modifier,
    badge: Int = 0,
    trailing: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val shapes = LocalBBShapes.current
    val t = LocalBBTransparency.current
    Column(
        modifier
            // Skip elevation shadow when translucent so Android doesn't render a dark rectangle behind glass cards.
            .then(
                if (!t.framesTranslucent) {
                    Modifier.shadow(shapes.frameShadow, shapes.frame, ambientColor = Color.Black, spotColor = Color.Black)
                } else {
                    Modifier
                },
            )
            .clip(shapes.frame)
            .background(t.frameBrush)
            .border(
                width = if (editMode) 1.5.dp else 1.dp,
                brush = if (editMode) SolidColor(BB.Accent) else BB.frameEdge,
                shape = shapes.frame,
            ),
    ) {
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .then(if (t.framesTranslucent) Modifier.graphicsLayer { alpha = t.frameContentAlpha } else Modifier),
            content = content,
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(TitleStripHeight)
                .background(Color(0xFF0A0B0D).copy(alpha = t.frameStripAlpha))
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title, color = BB.Text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (badge > 0) {
                Text(
                    if (badge > 99) "99+" else badge.toString(),
                    color = BB.Background, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(end = 4.dp).background(BB.Accent, PillShape).padding(horizontal = 7.dp, vertical = 1.dp),
                )
            }
            trailing()
        }
    }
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
    val context = LocalContext.current
    // Title like BB10 frames: the app's name (the widget's own label is often generic, e.g. "Digital").
    val label = remember(id) {
        runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString()
        }.getOrNull() ?: runCatching { info.loadLabel(context.packageManager) }.getOrNull() ?: "Widget"
    }
    val density = LocalDensity.current.density
    val t = LocalBBTransparency.current
    FrameShell(
        title = label,
        editMode = editMode,
        modifier = Modifier.fillMaxWidth().height(frameHeight(info, density) + TitleStripHeight),
    ) {
        AndroidView(
            factory = { ctx ->
                // Dark configuration + BB palette so the widget doesn't look like stock Material You.
                (widgets.host.createView(WidgetTheme.context(ctx), id, info) as LongPressWidgetHostView).apply {
                    setColorResources(WidgetTheme.colors)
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
            update = {
                it.onLongPress = onLongPress
                it.alpha = t.frameContentAlpha
            },
            modifier = Modifier.fillMaxSize().padding(6.dp),
        )
        if (editMode) {
            // Dims and blocks the widget while editing; controls sit on the frame so the title stays readable.
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditControl(BBIcons.left, "Move earlier") { onMove(id, -1) }
                    EditControl(BBIcons.right, "Move later") { onMove(id, 1) }
                    EditControl(BBIcons.close, "Remove widget", tint = BB.Danger) { onRemove(id) }
                }
            }
        }
    }
}

@Composable
private fun SwipeToCloseFrame(enabled: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    if (!enabled) {
        content()
        return
    }
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val thresholdPx = remember(density) { with(density) { 72.dp.toPx() } }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var crossed by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier
            .graphicsLayer {
                translationY = offsetY
                alpha = (1f - (kotlin.math.abs(offsetY) / (thresholdPx * 1.6f))).coerceIn(0.35f, 1f)
            }
            .pointerInput(enabled) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (kotlin.math.abs(offsetY) >= thresholdPx) onClose()
                        offsetY = 0f
                        crossed = 0f
                    },
                    onDragCancel = {
                        offsetY = 0f
                        crossed = 0f
                    },
                    onVerticalDrag = { _, dy ->
                        offsetY = (offsetY + dy).coerceIn(-thresholdPx * 1.8f, 0f)
                        val nowCrossed = if (-offsetY >= thresholdPx) 1f else 0f
                        if (nowCrossed != crossed) {
                            crossed = nowCrossed
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                    },
                )
            },
    ) { content() }
}

@Composable
private fun MediaFrameCard(
    media: MediaFrameState,
    editMode: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
) {
    FrameShell(
        title = "${media.appLabel} · Now Playing",
        editMode = editMode,
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .combinedClickable(onClick = { if (!editMode) onOpen() }, onLongClick = onLongPress),
    ) {
        media.artwork?.let { art ->
            Image(
                bitmap = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.28f },
            )
        }
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            media.artwork?.let { art ->
                Image(
                    bitmap = art,
                    contentDescription = "Album art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(64.dp).clip(LocalBBShapes.current.control),
                )
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(media.title, color = BB.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (media.artist.isNotBlank()) {
                    Text(media.artist, color = BB.TextIcon, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            IconAction(BBIcons.left, "Previous", tint = BB.Text, size = 18.dp, onClick = onPrev)
            Text(
                if (media.isPlaying) "❚❚" else "▶",
                color = BB.Accent,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clickable(onClick = onPlayPause)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics { contentDescription = if (media.isPlaying) "Pause" else "Play" },
            )
            IconAction(BBIcons.right, "Next", tint = BB.Text, size = 18.dp, onClick = onNext)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppFrameCard(
    app: AppEntry,
    repository: AppRepository,
    hub: FrameHub?,
    editMode: Boolean,
    isPinned: Boolean,
    aspectRatio: Float,
    onOpen: (AppEntry) -> Unit,
    onClose: (AppEntry) -> Unit,
    onTogglePin: () -> Unit,
    onLongPress: () -> Unit,
) {
    val tracker = rememberLaunchTracker()
    FrameShell(
        title = app.label,
        editMode = editMode,
        badge = hub?.unread ?: 0,
        modifier = Modifier
            .then(tracker.modifier)
            .aspectRatio(aspectRatio) // adapts for tall phones, square screens, and landscape
            .combinedClickable(
                onClick = { if (!editMode) { tracker.mark(); onOpen(app) } },
                onLongClick = onLongPress,
                onClickLabel = "Open ${app.label}",
                onLongClickLabel = "Edit frames",
            ),
        trailing = {
            if (editMode || isPinned) {
                IconAction(
                    BBIcons.star,
                    if (isPinned) "Unpin ${app.label}" else "Pin ${app.label}",
                    tint = if (isPinned) BB.Accent else BB.Muted,
                    size = 13.dp,
                    onClick = onTogglePin,
                )
            }
            IconAction(BBIcons.close, "Close ${app.label}", tint = BB.TextIcon, size = 13.dp) { onClose(app) }
        },
    ) {
        if (hub == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { AppIconImage(app, repository, 52.dp) }
        } else {
            // Live-ish content: the app's latest Hub item, like a BB10 frame showing the newest message.
            Column(Modifier.fillMaxSize().padding(10.dp)) {
                AppIconImage(app, repository, 30.dp)
                Spacer(Modifier.weight(1f))
                Text(hub.title, color = BB.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(hub.text, color = BB.TextIcon, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentFrameCard(
    frame: RecentFrame,
    hub: FrameHub?,
    editMode: Boolean,
    isPinned: Boolean,
    aspectRatio: Float,
    onOpen: (RecentFrame) -> Unit,
    onClose: (RecentFrame) -> Unit,
    onTogglePin: () -> Unit,
    onLongPress: () -> Unit,
) {
    val tracker = rememberLaunchTracker()
    FrameShell(
        title = frame.label,
        editMode = editMode,
        badge = hub?.unread ?: 0,
        modifier = Modifier
            .then(tracker.modifier)
            .aspectRatio(aspectRatio)
            .combinedClickable(
                onClick = { if (!editMode) { tracker.mark(); onOpen(frame) } },
                onLongClick = onLongPress,
                onClickLabel = "Open ${frame.label}",
                onLongClickLabel = "Edit frames",
            ),
        trailing = {
            if (editMode || isPinned) {
                IconAction(
                    BBIcons.star,
                    if (isPinned) "Unpin ${frame.label}" else "Pin ${frame.label}",
                    tint = if (isPinned) BB.Accent else BB.Muted,
                    size = 13.dp,
                    onClick = onTogglePin,
                )
            }
            IconAction(BBIcons.close, "Close ${frame.label}", tint = BB.TextIcon, size = 13.dp) { onClose(frame) }
        },
    ) {
        val thumbnail = frame.thumbnail
        when {
            thumbnail != null -> {
                Image(
                    bitmap = thumbnail,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            hub != null -> {
                Column(Modifier.fillMaxSize().padding(10.dp)) {
                    PackageIcon(frame.packageName, 30)
                    Spacer(Modifier.weight(1f))
                    Text(hub.title, color = BB.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(hub.text, color = BB.TextIcon, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PackageIcon(frame.packageName, 52) }
        }
    }
}

/** Square edit button drawn on a frame in edit mode. */
@Composable
private fun EditControl(icon: Int, description: String, tint: Color = BB.Text, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).background(BB.Header, LocalBBShapes.current.control).border(1.dp, BB.FrameBorder, LocalBBShapes.current.control)
            .clickable(onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { BBIcon(icon, null, tint = tint, size = 18.dp) }
}
