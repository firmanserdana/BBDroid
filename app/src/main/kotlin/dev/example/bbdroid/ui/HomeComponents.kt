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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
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
import dev.example.bbdroid.data.ContactEntry
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.ui.theme.BB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fixed shapes; adjustable ones (frames, tiles, controls, icons) come from LocalBBShapes (Settings > Look > Corners). */
internal val PillShape = RoundedCornerShape(50)

@Composable
fun AppIconImage(app: AppEntry, repository: AppRepository, size: Dp, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val mono = LocalMonoIcons.current
    val initial = remember(app.key, px, mono) { repository.cachedIcon(app, px, mono) }
    val bitmap by produceState<ImageBitmap?>(initial, app.key, px, mono) {
        if (value == null) value = withContext(Dispatchers.IO) { repository.icon(app, px, mono) }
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
    onOpen: (AppEntry) -> Unit,
    onLongPress: () -> Unit = {},
) {
    val t = LocalBBTransparency.current
    val translucent = t.launcherTranslucent
    val tileBrush = if (translucent) {
        Brush.linearGradient(listOf(BB.IconTop.copy(alpha = t.iconTileAlpha), BB.IconBottom.copy(alpha = t.iconTileAlpha)))
    } else {
        BB.iconBrush
    }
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
            .padding(vertical = 6.dp)
            .semantics { contentDescription = app.label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(58.dp)
                .background(tileBrush, LocalBBShapes.current.icon)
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
            AppIconImage(app, repository, 42.dp)
            if (isPinned) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(7.dp)
                        .background(BB.Accent, CircleShape),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            app.label,
            color = if (translucent) Color.White else BB.TextIcon,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = if (translucent) {
                TextStyle(shadow = Shadow(color = Color.Black.copy(alpha = 0.85f), offset = Offset(0f, 1.5f), blurRadius = 4f))
            } else {
                TextStyle.Default
            },
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

@Composable
fun AppGridPage(
    apps: List<AppEntry>,
    loading: Boolean,
    columns: Int,
    rows: Int,
    repository: AppRepository,
    pinnedKeys: Set<String> = emptySet(),
    onOpen: (AppEntry) -> Unit,
    onLongPressApp: (AppEntry) -> Unit = {},
) {
    val t = LocalBBTransparency.current
    Column(
        Modifier
            .fillMaxSize()
            .background(if (t.wallpaper) BB.GridBackground.copy(alpha = t.launcherBgAlpha) else BB.GridBackground)
            .padding(horizontal = 8.dp, vertical = 14.dp),
    ) {
        if (loading) return@Column
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                for (c in 0 until columns) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                        apps.getOrNull(r * columns + c)?.let { app ->
                            AppTile(
                                app = app,
                                repository = repository,
                                isPinned = app.key in pinnedKeys,
                                onOpen = onOpen,
                                onLongPress = { onLongPressApp(app) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppActionSheet(
    app: AppEntry,
    repository: AppRepository,
    isPinned: Boolean,
    canUninstall: Boolean,
    onTogglePin: () -> Unit,
    onAppInfo: () -> Unit,
    onHide: () -> Unit,
    onUninstall: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(BB.Header, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .border(1.dp, BB.FrameBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                .clickable(interactionSource = null, indication = null) {}
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIconImage(app, repository, 40.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(app.label, color = BB.Text, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(app.packageName, color = BB.Muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconAction(BBIcons.close, "Close", tint = BB.Muted, size = 16.dp, onClick = onDismiss)
            }
            HorizontalDivider(color = BB.Accent, thickness = 1.dp)
            ActionSheetRow(BBIcons.star, if (isPinned) "Unpin from top" else "Pin to top", tint = BB.Accent, onClick = onTogglePin)
            ActionSheetRow(BBIcons.settings, "App info", onClick = onAppInfo)
            ActionSheetRow(BBIcons.close, "Hide from App Grid", onClick = onHide)
            if (canUninstall) {
                ActionSheetRow(BBIcons.delete, "Uninstall", tint = BB.Danger, textColor = BB.Danger, onClick = onUninstall)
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
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(Modifier.fillMaxSize().background(BB.AppBackground).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().background(BB.Header).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BBTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = "Search apps, contacts and the web",
                leadingIcon = BBIcons.search,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    results.firstOrNull()?.let(onOpen) ?: if (query.isNotBlank()) onWebSearch(query) else Unit
                }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            IconAction(BBIcons.close, "Close search", tint = BB.Muted, size = 18.dp, onClick = onClose)
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        LazyColumn(Modifier.fillMaxSize()) {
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
