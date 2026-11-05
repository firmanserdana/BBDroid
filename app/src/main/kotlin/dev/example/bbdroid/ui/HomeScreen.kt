package dev.example.bbdroid.ui

import android.app.SearchManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.GestureConfig
import dev.example.bbdroid.domain.HomePages
import dev.example.bbdroid.domain.paginate
import dev.example.bbdroid.ui.theme.BB
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** 4 columns like BB10; 5 rows fits the Note10's tall 19:9 screen. */
private const val GRID_COLUMNS = 4
private const val GRID_ROWS = 5

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    homePressed: Flow<Unit>,
    onAddWidget: (AppWidgetProviderInfo) -> Unit,
) {
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val frames by viewModel.frames.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val widgetIds by viewModel.widgetIds.collectAsStateWithLifecycle()
    val editMode by viewModel.editMode.collectAsStateWithLifecycle()
    val pickerOpen by viewModel.pickerOpen.collectAsStateWithLifecycle()
    // Before apps finish loading, `frames` is empty; fall back to the saved state.
    val hasFrames = if (apps == null) viewModel.startsWithFrames else frames.isNotEmpty() || widgetIds.isNotEmpty()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appPages = remember(apps) { paginate(apps.orEmpty(), GRID_COLUMNS * GRID_ROWS) }
    val pager = rememberPagerState(initialPage = HomePages.landing(if (hasFrames) 1 else 0)) {
        HomePages.count(appPages.size)
    }
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    fun goHome() {
        searchOpen = false
        viewModel.setQuery("")
        viewModel.setEditMode(false)
        scope.launch { pager.animateScrollToPage(HomePages.landing(if (hasFrames) 1 else 0)) }
    }
    fun launch(app: AppEntry) {
        if (viewModel.launch(app)) { searchOpen = false; viewModel.setQuery("") }
    }

    LaunchedEffect(homePressed) { homePressed.collect { goHome() } }
    BackHandler {
        when {
            pickerOpen -> viewModel.setPickerOpen(false)
            editMode -> viewModel.setEditMode(false)
            else -> goHome()
        }
    }

    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { GestureConfig.SWIPE_UP_THRESHOLD_DP.dp.toPx() }

    Box(Modifier.fillMaxSize().background(BB.Background)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                beyondViewportPageCount = 1,
                userScrollEnabled = !editMode,
            ) { page ->
                when (page) {
                    HomePages.HUB -> HubPage()
                    HomePages.FRAMES -> FramesPage(
                        widgetIds = widgetIds,
                        frames = frames,
                        editMode = editMode,
                        apps = viewModel.repository,
                        widgets = viewModel.widgets,
                        onOpen = ::launch,
                        onClose = viewModel::closeFrame,
                        onEdit = viewModel::setEditMode,
                        onRemoveWidget = viewModel::removeWidget,
                        onMoveWidget = viewModel::moveWidget,
                        onOpenPicker = { viewModel.setPickerOpen(true) },
                    )
                    else -> AppGridPage(
                        apps = appPages.getOrElse(page - HomePages.FIRST_APPS) { emptyList() },
                        loading = apps == null,
                        columns = GRID_COLUMNS,
                        rows = GRID_ROWS,
                        repository = viewModel.repository,
                        onOpen = ::launch,
                    )
                }
            }
            // Bottom swipe-up on the indicator + bar returns to Frames (BB10 "swipe up to minimise").
            // Detected on the bar itself so taps still reach the buttons. With Android gesture navigation
            // the system owns the very bottom edge; the full BB10 gesture needs 3-button nav or the ROM tiers.
            Column(
                Modifier.pointerInput(Unit) {
                    var travelled = 0f
                    detectVerticalDragGestures(
                        onDragStart = { travelled = 0f },
                        onDragEnd = { if (-travelled > swipeThresholdPx) goHome() },
                        onVerticalDrag = { _, dy -> travelled += dy },
                    )
                },
            ) {
            PageIndicator(
                pageCount = pager.pageCount,
                current = pager.currentPage,
                onSelect = { scope.launch { pager.animateScrollToPage(it) } },
            )
            BottomBar(
                onPhone = { context.startSafely(Intent(Intent.ACTION_DIAL)) },
                onSearch = { searchOpen = true },
                onCamera = { context.startSafely(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
            )
            }
        }

        AnimatedVisibility(
            visible = searchOpen,
            enter = slideInVertically(tween(GestureConfig.PANEL_ANIM_MS)) { it / 3 } + fadeIn(tween(GestureConfig.PANEL_ANIM_MS)),
            exit = slideOutVertically(tween(GestureConfig.PANEL_ANIM_MS)) { it / 3 } + fadeOut(tween(GestureConfig.PANEL_ANIM_MS)),
        ) {
            SearchPanel(
                query = query,
                results = results,
                repository = viewModel.repository,
                onQueryChange = viewModel::setQuery,
                onOpen = ::launch,
                onWebSearch = { q ->
                    context.startSafely(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q))
                },
                onClose = ::goHome,
            )
        }

        if (pickerOpen) {
            WidgetPicker(
                widgets = viewModel.widgets,
                onPick = onAddWidget,
                onClose = { viewModel.setPickerOpen(false) },
            )
        }
    }
}

internal fun Context.startSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.w("BBDroid", "No activity for ${intent.action}", e)
        android.widget.Toast.makeText(this, "No app available for this action", android.widget.Toast.LENGTH_SHORT).show()
    }
}
