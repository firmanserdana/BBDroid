package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.theme.LocalBBShapes
import dev.example.bbdroid.ui.theme.LocalBBTransparency
import dev.example.bbdroid.ui.components.BBTextField
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.BBIcon
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.example.bbdroid.data.AppRepository
import dev.example.bbdroid.data.AppShortcut
import dev.example.bbdroid.data.ContactEntry
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.AppFolder
import dev.example.bbdroid.domain.GridSlot
import dev.example.bbdroid.domain.InstantAction
import dev.example.bbdroid.domain.TileSizing
import dev.example.bbdroid.ui.theme.BB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fixed shapes; adjustable ones (frames, tiles, controls, icons) come from LocalBBShapes (Settings > Look > Corners). */
internal val PillShape = RoundedCornerShape(50)

@Composable
fun AppIconImage(app: AppEntry, repository: AppRepository, size: Dp, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val mono = LocalMonoIcons.current
    val iconRev = LocalIconRevision.current
    var bitmap by remember(app.key, px, mono, iconRev) { mutableStateOf(repository.cachedIcon(app, px, mono)) }
    LaunchedEffect(app.key, px, mono, iconRev) {
        if (bitmap == null) bitmap = withContext(Dispatchers.IO) { repository.icon(app, px, mono) }
    }
    Box(modifier.size(size)) {
        bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

/** BB10-style icon tile: rounded dark gradient square with the app's icon inside, label below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: AppEntry,
    repository: AppRepository,
    isPinned: Boolean = false,
    unreadCount: Int = 0,
    sizing: TileSizing = TileSizing.STANDARD,
    onOpen: (AppEntry) -> Unit,
    onLongPress: () -> Unit = {},
) {
    val t = LocalBBTransparency.current
    val translucent = t.launcherTranslucent
    val labelPad = if (sizing.outerDp <= 50) 2.dp else 4.dp
    val tracker = rememberLaunchTracker()
    Column(
        Modifier
            .then(tracker.modifier)
            .combinedClickable(
                onClick = { tracker.mark(); onOpen(app) },
                onLongClick = onLongPress,
                onClickLabel = "Open ${app.label}",
                onLongClickLabel = "App options for ${app.label}",
            )
            .padding(vertical = sizing.verticalPadDp.dp)
            .semantics { contentDescription = app.label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(sizing.outerDp.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(sizing.boxDp.dp)
                    .background(t.iconTileBrush, LocalBBShapes.current.icon)
                    .border(
                        1.dp,
                        when {
                            isPinned -> BB.Accent.copy(alpha = 0.85f)
                            translucent -> BB.IconBorderGlass
                            else -> BB.IconBorder
                        },
                        LocalBBShapes.current.icon,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AppIconImage(app, repository, sizing.iconDp.dp)
                if (isPinned && unreadCount <= 0) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(7.dp)
                            .background(BB.Accent, CircleShape),
                    )
                }
            }
            if (unreadCount > 0) {
                Text(
                    if (unreadCount > 99) "99+" else unreadCount.toString(),
                    color = BB.Background,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .background(BB.Accent, PillShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(sizing.labelGapDp.dp))
        Text(
            app.label,
            color = if (translucent) Color.White else BB.TextIcon,
            fontSize = sizing.labelSp.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = t.labelShadowStyle,
            modifier = Modifier.padding(horizontal = labelPad),
        )
    }
}

@Composable
fun FolderTile(
    folder: AppFolder,
    apps: List<AppEntry>,
    repository: AppRepository,
    unreadCount: Int = 0,
    sizing: TileSizing = TileSizing.STANDARD,
    onOpen: () -> Unit,
) {
    val t = LocalBBTransparency.current
    val translucent = t.launcherTranslucent
    val labelPad = if (sizing.outerDp <= 50) 2.dp else 4.dp
    Column(
        Modifier
            .clickable(onClick = onOpen)
            .padding(vertical = sizing.verticalPadDp.dp)
            .semantics { contentDescription = "Folder ${folder.name}" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(sizing.outerDp.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .size(sizing.boxDp.dp)
                    .background(t.iconTileBrush, LocalBBShapes.current.icon)
                    .border(
                        1.dp,
                        if (translucent) BB.IconBorderGlass else BB.IconBorder,
                        LocalBBShapes.current.icon,
                    )
                    .padding(sizing.folderPadDp.dp),
                verticalArrangement = Arrangement.spacedBy(sizing.folderGapDp.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (r in 0 until 2) {
                    Row(horizontalArrangement = Arrangement.spacedBy(sizing.folderGapDp.dp)) {
                        for (c in 0 until 2) {
                            val member = apps.getOrNull(r * 2 + c)
                            if (member != null) {
                                AppIconImage(member, repository, sizing.folderIconDp.dp)
                            } else {
                                Spacer(Modifier.size(sizing.folderIconDp.dp))
                            }
                        }
                    }
                }
            }
            if (unreadCount > 0) {
                Text(
                    if (unreadCount > 99) "99+" else unreadCount.toString(),
                    color = BB.Background,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .background(BB.Accent, PillShape)
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        Spacer(Modifier.height(sizing.labelGapDp.dp))
        Text(
            folder.name,
            color = if (translucent) Color.White else BB.TextIcon,
            fontSize = sizing.labelSp.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = t.labelShadowStyle,
            modifier = Modifier.padding(horizontal = labelPad),
        )
    }
}

@Composable
fun FolderSheet(
    folder: AppFolder,
    apps: List<AppEntry>,
    repository: AppRepository,
    unreadByPackage: Map<String, Int>,
    onOpenApp: (AppEntry) -> Unit,
    onRemoveApp: (AppEntry) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editingName by remember(folder.id) { mutableStateOf(false) }
    var nameDraft by remember(folder.id, folder.name) { mutableStateOf(folder.name) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.9f)
                .background(BB.Header, LocalBBShapes.current.frame)
                .border(1.dp, BB.Accent.copy(alpha = 0.6f), LocalBBShapes.current.frame)
                .clickable(interactionSource = null, indication = null) {}
                .padding(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (editingName) {
                    BBTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it },
                        placeholder = "Folder name",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            onRename(nameDraft)
                            editingName = false
                        }),
                        modifier = Modifier.weight(1f),
                    )
                    IconAction(BBIcons.done, "Save name", tint = BB.Accent, onClick = {
                        onRename(nameDraft)
                        editingName = false
                    })
                } else {
                    Text(
                        folder.name,
                        color = BB.Text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f).clickable { editingName = true },
                    )
                    IconAction(BBIcons.delete, "Delete folder", tint = BB.Danger, size = 18.dp, onClick = onDelete)
                    IconAction(BBIcons.close, "Close folder", tint = BB.Muted, size = 16.dp, onClick = onDismiss)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text("Tap to open · Long-press an app to remove from folder", color = BB.Muted, fontSize = 11.sp)
            HorizontalDivider(color = BB.Accent, thickness = 1.dp, modifier = Modifier.padding(vertical = 8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.fillMaxWidth().height(260.dp),
            ) {
                items(apps, key = { it.key }) { app ->
                    AppTile(
                        app = app,
                        repository = repository,
                        unreadCount = unreadByPackage[app.packageName] ?: 0,
                        onOpen = { onDismiss(); onOpenApp(it) },
                        onLongPress = { onRemoveApp(app) },
                    )
                }
            }
        }
    }
}

@Composable
fun AppGridPage(
    slots: List<GridSlot>,
    loading: Boolean,
    columns: Int,
    rows: Int,
    repository: AppRepository,
    pinnedKeys: Set<String> = emptySet(),
    unreadByPackage: Map<String, Int> = emptyMap(),
    onOpen: (AppEntry) -> Unit,
    onOpenFolder: (GridSlot.FolderSlot) -> Unit = {},
    onLongPressApp: (AppEntry) -> Unit = {},
) {
    val t = LocalBBTransparency.current
    val sizing = remember(columns, rows) { TileSizing.forGrid(columns, rows) }
    val cellAlignment = if (rows >= 6) Alignment.Center else Alignment.TopCenter
    Column(
        Modifier
            .fillMaxSize()
            .background(if (t.wallpaper) BB.GridBackground.copy(alpha = t.launcherBgAlpha) else BB.GridBackground)
            .padding(horizontal = sizing.gridHorizontalPadDp.dp, vertical = sizing.gridVerticalPadDp.dp),
    ) {
        if (loading) return@Column
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                for (c in 0 until columns) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = cellAlignment) {
                        when (val slot = slots.getOrNull(r * columns + c)) {
                            is GridSlot.AppSlot -> androidx.compose.runtime.key(slot.app.key) {
                                AppTile(
                                    app = slot.app,
                                    repository = repository,
                                    isPinned = slot.app.key in pinnedKeys,
                                    unreadCount = unreadByPackage[slot.app.packageName] ?: 0,
                                    sizing = sizing,
                                    onOpen = onOpen,
                                    onLongPress = { onLongPressApp(slot.app) },
                                )
                            }
                            is GridSlot.FolderSlot -> androidx.compose.runtime.key("f:${slot.folder.id}") {
                                FolderTile(
                                    folder = slot.folder,
                                    apps = slot.apps,
                                    repository = repository,
                                    unreadCount = slot.apps.sumOf { unreadByPackage[it.packageName] ?: 0 },
                                    sizing = sizing,
                                    onOpen = { onOpenFolder(slot) },
                                )
                            }
                            null -> Unit
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppActionSheet(
    app: AppEntry,
    repository: AppRepository,
    isPinned: Boolean,
    canUninstall: Boolean,
    folders: List<AppFolder> = emptyList(),
    assignedShortcut: Char? = null,
    hasCustomIcon: Boolean = false,
    onTogglePin: () -> Unit,
    onAddToFolder: (String) -> Unit = {},
    onCreateFolder: (String) -> Unit = {},
    onAssignShortcut: (Char?) -> Unit = {},
    onShortcut: (AppShortcut) -> Unit = {},
    onImportIcon: () -> Unit = {},
    onResetIcon: () -> Unit = {},
    onAppInfo: () -> Unit,
    onHide: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    val shortcutIconPx = with(androidx.compose.ui.platform.LocalDensity.current) { 24.dp.roundToPx() }
    val shortcuts by produceState(emptyList<AppShortcut>(), app.key) { value = repository.shortcuts(app, shortcutIconPx) }
    var folderMode by remember(app.key) { mutableStateOf(false) }
    var newFolderName by remember(app.key) { mutableStateOf("") }
    var shortcutMode by remember(app.key) { mutableStateOf(false) }
    var shortcutDraft by remember(app.key, assignedShortcut) { mutableStateOf(assignedShortcut?.toString().orEmpty()) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .background(BB.Header, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .border(1.dp, BB.FrameBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(interactionSource = null, indication = null) {}
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconImage(app, repository, 40.dp, Modifier.clickable(onClick = onImportIcon))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(app.label, color = BB.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.packageName, color = BB.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconAction(BBIcons.close, "Close", tint = BB.Muted, size = 16.dp, onClick = onDismiss)
            }
            HorizontalDivider(color = BB.Accent, thickness = 1.dp)
            when {
                folderMode -> {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Add to folder", color = BB.Text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        if (folders.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                folders.forEach { folder ->
                                    Choice(folder.name, app.key in folder.appKeys) { onAddToFolder(folder.id) }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            BBTextField(
                                value = newFolderName,
                                onValueChange = { newFolderName = it },
                                placeholder = "New folder name",
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {
                                    if (newFolderName.isNotBlank()) onCreateFolder(newFolderName)
                                }),
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Create",
                                color = BB.Accent,
                                fontSize = 14.sp,
                                modifier = Modifier.clickable { onCreateFolder(newFolderName.ifBlank { "Folder" }) }.padding(10.dp),
                            )
                        }
                    }
                }
                shortcutMode -> {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Keyboard shortcut (long-press or Alt + letter)", color = BB.Text, fontSize = 14.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BBTextField(
                                value = shortcutDraft,
                                onValueChange = { raw ->
                                    shortcutDraft = raw.uppercase().filter { it in 'A'..'Z' }.take(1)
                                },
                                placeholder = "A–Z",
                                modifier = Modifier.width(88.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "Save",
                                color = BB.Accent,
                                fontSize = 14.sp,
                                modifier = Modifier.clickable { onAssignShortcut(shortcutDraft.firstOrNull()) }.padding(10.dp),
                            )
                            if (assignedShortcut != null) {
                                Text(
                                    "Clear",
                                    color = BB.Danger,
                                    fontSize = 14.sp,
                                    modifier = Modifier.clickable { onAssignShortcut(null) }.padding(10.dp),
                                )
                            }
                        }
                    }
                }
                // Scrolls on short screens (landscape, square phones), where shortcuts plus actions don't fit.
                else -> Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    shortcuts.forEach { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onShortcut(s) }.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.size(24.dp)) { s.icon?.let { Image(it, null, Modifier.fillMaxSize()) } }
                            Spacer(Modifier.width(14.dp))
                            Text(s.label, color = BB.Text, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (shortcuts.isNotEmpty()) HorizontalDivider(color = BB.Accent, thickness = 1.dp)
                    ActionSheetRow(BBIcons.star, if (isPinned) "Unpin from top" else "Pin to top", tint = BB.Accent, onClick = onTogglePin)
                    ActionSheetRow(BBIcons.widget, "Add to folder…", onClick = { folderMode = true })
                    ActionSheetRow(
                        BBIcons.settings,
                        assignedShortcut?.let { "Shortcut key: Alt+$it" } ?: "Assign shortcut key…",
                        onClick = { shortcutMode = true },
                    )
                    ActionSheetRow(
                        BBIcons.add,
                        if (hasCustomIcon) "Change custom icon…" else "Import custom icon…",
                        onClick = onImportIcon,
                    )
                    if (hasCustomIcon) {
                        ActionSheetRow(BBIcons.close, "Reset to default icon", onClick = onResetIcon)
                    }
                    ActionSheetRow(BBIcons.settings, "App info", onClick = onAppInfo)
                    ActionSheetRow(BBIcons.close, "Hide from App Grid", onClick = onHide)
                    if (canUninstall) {
                        ActionSheetRow(BBIcons.delete, "Uninstall", tint = BB.Danger, textColor = BB.Danger, onClick = onUninstall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionSheetRow(
    icon: Int,
    label: String,
    tint: Color = BB.TextIcon,
    textColor: Color = BB.Text,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BBIcon(icon, null, tint = tint, size = 20.dp)
        Spacer(Modifier.width(16.dp))
        Text(label, color = textColor, fontSize = 15.sp)
    }
    HorizontalDivider(color = BB.Divider)
}

@Composable
fun PageIndicator(
    pageCount: Int,
    current: Int,
    hubUnread: Int = 0,
    onSelect: (Int) -> Unit,
) {
    val t = LocalBBTransparency.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (t.wallpaper) Color.Transparent else BB.GridBackground)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until pageCount) {
            val active = i == current
            val showHubDot = i == 0 && hubUnread > 0 && !active
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(width = if (i < 2) 14.dp else 6.dp, height = 6.dp) // Hub and Frames get wider marks
                        .background(
                            when {
                                active -> BB.Accent
                                showHubDot -> BB.Accent.copy(alpha = 0.55f)
                                t.launcherTranslucent -> Color.White.copy(alpha = 0.42f)
                                else -> BB.PanelBorder
                            },
                            if (i < 2) PillShape else CircleShape,
                        ),
                )
                if (showHubDot) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .size(5.dp)
                            .background(BB.Accent, CircleShape),
                    )
                }
            }
        }
    }
}

/** BB10-style fixed bottom bar: Phone, Search, Camera. */
@Composable
fun BottomBar(
    onPhone: () -> Unit,
    onSearch: () -> Unit,
    onCamera: () -> Unit,
) {
    val t = LocalBBTransparency.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .background(if (t.wallpaper) Color.Transparent else BB.BarBackground),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton(BBIcons.phone, "Phone", onPhone, transparent = t.launcherTranslucent)
        BarButton(BBIcons.search, "Search", onSearch, accent = true, transparent = t.launcherTranslucent)
        BarButton(BBIcons.camera, "Camera", onCamera, transparent = t.launcherTranslucent)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BarButton(
    icon: Int, label: String, onClick: () -> Unit, accent: Boolean = false, transparent: Boolean = false,
) {
    Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        BBIcon(
            icon,
            label,
            tint = when {
                accent -> BB.Accent
                transparent -> Color.White.copy(alpha = 0.92f)
                else -> BB.TextIcon
            },
            size = 24.dp,
        )
    }
}

@Composable
fun SearchPanel(
    query: String,
    results: List<AppEntry>,
    repository: AppRepository,
    contacts: List<ContactEntry>,
    contactsAccess: Boolean,
    onQueryChange: (String) -> Unit,
    onOpen: (AppEntry) -> Unit,
    onOpenContact: (ContactEntry) -> Unit,
    onAllowContacts: () -> Unit,
    onWebSearch: (String) -> Unit,
    onInstantAction: (InstantAction) -> Unit = {},
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    val instantAction = remember(query) { InstantAction.parse(query) }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxSize().background(BB.AppBackground).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().background(BB.Header).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BBTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Search apps, contacts, math (25*4), call…",
                cursorAtEnd = true, // type-to-search opens with the first letter already there
                leadingIcon = BBIcons.search,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    when {
                        instantAction is InstantAction.Calculate -> onInstantAction(instantAction)
                        instantAction != null && results.isEmpty() -> onInstantAction(instantAction)
                        results.isNotEmpty() -> onOpen(results.first())
                        query.isNotBlank() -> onWebSearch(query)
                    }
                }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            IconAction(BBIcons.close, "Close search", tint = BB.Muted, size = 18.dp, onClick = onClose)
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        LazyColumn(Modifier.fillMaxSize()) {
            if (instantAction != null) {
                item(key = "instant") {
                    SectionHeader("Instant action")
                    val (title, subtitle, icon) = when (instantAction) {
                        is InstantAction.Calculate -> Triple("= ${instantAction.result}", "Tap to copy ${instantAction.expression}", BBIcons.done)
                        is InstantAction.Call -> Triple("Call ${instantAction.target}", "Open Phone dialer", BBIcons.phone)
                        is InstantAction.Mail -> Triple("Mail ${instantAction.target}", "Compose email", BBIcons.mail)
                        is InstantAction.Toggle -> Triple(instantAction.label, "Quick shortcut", BBIcons.settings)
                    }
                    Row(
                        Modifier.fillMaxWidth().background(BB.Accent.copy(alpha = 0.14f))
                            .clickable { onInstantAction(instantAction) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BBIcon(icon, null, tint = BB.Accent, size = 22.dp)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(title, color = BB.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(subtitle, color = BB.Muted, fontSize = 12.sp)
                        }
                    }
                    HorizontalDivider(color = BB.Divider)
                }
            }
            if (query.isNotBlank() && results.isNotEmpty()) item { SectionHeader("Apps") }
            items(results, key = { it.key }) { app ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(app) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppIconImage(app, repository, 36.dp)
                    Spacer(Modifier.width(14.dp))
                    Text(app.label, color = BB.Text, fontSize = 15.sp)
                }
                HorizontalDivider(color = BB.Divider)
            }
            if (query.isNotBlank() && contacts.isNotEmpty()) {
                item { SectionHeader("Contacts") }
                items(contacts, key = { "c${it.id}" }) { c ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpenContact(c) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(36.dp).background(BB.Header, CircleShape).border(1.dp, BB.PanelBorder, CircleShape), contentAlignment = Alignment.Center) {
                            Text(c.name.take(1).uppercase(), color = BB.Accent, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                        Spacer(Modifier.width(14.dp))
                        Text(c.name, color = BB.Text, fontSize = 15.sp)
                    }
                    HorizontalDivider(color = BB.Divider)
                }
            }
            if (query.isNotBlank() && !contactsAccess) {
                item {
                    Text(
                        "Allow BBDroid to search your contacts",
                        color = BB.Muted,
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onAllowContacts).padding(16.dp),
                    )
                    HorizontalDivider(color = BB.Divider)
                }
            }
            if (query.isNotBlank()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { onWebSearch(query) }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BBIcon(BBIcons.web, null, tint = BB.Accent, size = 22.dp, modifier = Modifier.padding(horizontal = 7.dp))
                        Spacer(Modifier.width(14.dp))
                        Text("Search the web for “$query”", color = BB.Accent, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        title.uppercase(),
        color = BB.Accent,
        fontSize = 11.sp,
        letterSpacing = 1.sp,
        modifier = Modifier.fillMaxWidth().background(BB.Header).padding(horizontal = 16.dp, vertical = 6.dp),
    )
}
