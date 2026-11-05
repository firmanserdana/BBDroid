package dev.example.bbdroid.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.example.bbdroid.data.AppRepository
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.ui.theme.BB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val PanelShape = RoundedCornerShape(2.dp)
private val IconShape = RoundedCornerShape(12.dp)

@Composable
fun AppIconImage(app: AppEntry, repository: AppRepository, size: Dp, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState<ImageBitmap?>(null, app.key, px) {
        value = withContext(Dispatchers.IO) { repository.icon(app, px)?.asImageBitmap() }
    }
    Box(modifier.size(size)) {
        bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) }
    }
}

/** BB10-style icon tile: rounded dark gradient square with the app's icon inside, label below. */
@Composable
fun AppTile(app: AppEntry, repository: AppRepository, onOpen: (AppEntry) -> Unit) {
    Column(
        Modifier
            .clickable { onOpen(app) }
            .padding(vertical = 6.dp)
            .semantics { contentDescription = app.label },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(58.dp)
                .background(BB.iconBrush, IconShape)
                .border(1.dp, BB.IconBorder, IconShape),
            contentAlignment = Alignment.Center,
        ) {
            AppIconImage(app, repository, 42.dp)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            app.label,
            color = BB.TextIcon,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
    onOpen: (AppEntry) -> Unit,
) {
    Column(Modifier.fillMaxSize().background(BB.GridBackground).padding(horizontal = 8.dp, vertical = 14.dp)) {
        if (loading) return@Column
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth().weight(1f)) {
                for (c in 0 until columns) {
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                        apps.getOrNull(r * columns + c)?.let { AppTile(it, repository, onOpen) }
                    }
                }
            }
        }
    }
}

/** Hub placeholder until M3 (notification listener + Room). */
@Composable
fun HubPage() {
    Column(Modifier.fillMaxSize().background(BB.AppBackground)) {
        Text(
            "Hub",
            color = BB.Text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Light,
            modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
        )
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        Text(
            "Your messages and notifications will collect here.\n\n" +
                "Coming in milestone M3: needs Notification Access, which you grant in Android settings. " +
                "Nothing leaves the phone.",
            color = BB.Muted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
fun PageIndicator(pageCount: Int, current: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(BB.GridBackground).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until pageCount) {
            val active = i == current
            Box(
                Modifier
                    .padding(horizontal = 3.dp)
                    .size(width = if (i < 2) 14.dp else 6.dp, height = 6.dp) // Hub and Frames get wider marks
                    .background(if (active) BB.Accent else BB.PanelBorder, if (i < 2) PanelShape else CircleShape)
                    .clickable { onSelect(i) },
            )
        }
    }
}

/** BB10-style fixed bottom bar: Phone, Search, Camera. Text labels until original icons are drawn. */
@Composable
fun BottomBar(onPhone: () -> Unit, onSearch: () -> Unit, onCamera: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).background(BB.BarBackground),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarButton("Phone", onPhone)
        BarButton("Search", onSearch, accent = true)
        BarButton("Camera", onCamera)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.BarButton(label: String, onClick: () -> Unit, accent: Boolean = false) {
    Box(Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(label, color = if (accent) BB.Accent else BB.TextIcon, fontSize = 13.sp, letterSpacing = 1.sp)
    }
}

@Composable
fun SearchPanel(
    query: String,
    results: List<AppEntry>,
    repository: AppRepository,
    onQueryChange: (String) -> Unit,
    onOpen: (AppEntry) -> Unit,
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
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("Search apps and the web", color = BB.Muted) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    results.firstOrNull()?.let(onOpen) ?: if (query.isNotBlank()) onWebSearch(query) else Unit
                }),
                shape = PanelShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BB.Accent,
                    unfocusedBorderColor = BB.Muted,
                    cursorColor = BB.Accent,
                    focusedTextColor = BB.Text,
                    unfocusedTextColor = BB.Text,
                ),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            Box(
                Modifier.size(48.dp).clickable(onClick = onClose).semantics { contentDescription = "Close search" },
                contentAlignment = Alignment.Center,
            ) { Text("✕", color = BB.Muted, fontSize = 18.sp) }
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        LazyColumn(Modifier.fillMaxSize()) {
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
            if (query.isNotBlank()) {
                item {
                    Text(
                        "Search the web for “$query”",
                        color = BB.Accent,
                        fontSize = 15.sp,
                        modifier = Modifier.fillMaxWidth().clickable { onWebSearch(query) }.padding(16.dp),
                    )
                }
            }
        }
    }
}
