package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.theme.LocalBBShapes
import dev.example.bbdroid.ui.theme.BBShapes
import dev.example.bbdroid.ui.theme.BBTransparency
import dev.example.bbdroid.ui.theme.LocalBBTransparency
import android.app.SearchManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import android.util.Log
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.example.bbdroid.data.RecentFrame
import dev.example.bbdroid.domain.AppEntry
import dev.example.bbdroid.domain.GestureConfig
import dev.example.bbdroid.domain.GridSpec
import dev.example.bbdroid.domain.GridSlot
import dev.example.bbdroid.domain.HardwareKeyAction
import dev.example.bbdroid.domain.HomePages
import dev.example.bbdroid.domain.InstantAction
import dev.example.bbdroid.domain.QuickToggleKind
import dev.example.bbdroid.domain.TileSizing
import dev.example.bbdroid.domain.paginate
import dev.example.bbdroid.ui.theme.BB
import dev.example.bbdroid.ui.widgets.LongPressWidgetHostView
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    homePressed: Flow<Boolean>,
    hardwareKeys: Flow<HardwareKeyAction> = emptyFlow(),
    onAddWidget: (AppWidgetProviderInfo) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val windowSize = LocalWindowInfo.current.containerSize
    val screenWidthDp = if (windowSize.width > 0) with(density) { windowSize.width.toDp().value.toInt() } else 360
    val screenHeightDp = if (windowSize.height > 0) with(density) { windowSize.height.toDp().value.toInt() } else 640
    val gridDensity by viewModel.gridDensity.collectAsStateWithLifecycle()
    val gridSpec = remember(screenWidthDp, screenHeightDp, gridDensity) {
        GridSpec.forScreen(screenWidthDp, screenHeightDp, gridDensity)
    }
    val scope = rememberCoroutineScope()
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val gridApps by viewModel.gridApps.collectAsStateWithLifecycle()
    val gridSlots by viewModel.gridSlots.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val speedDial by viewModel.speedDial.collectAsStateWithLifecycle()
    val pinnedKeys by viewModel.pinnedApps.collectAsStateWithLifecycle()
    val pinnedKeySet = remember(pinnedKeys) { pinnedKeys.toSet() }
    val pinnedFrames by viewModel.pinnedFrames.collectAsStateWithLifecycle()
    val mediaFrame by viewModel.mediaFrame.collectAsStateWithLifecycle()
    val qsTiles by viewModel.qsTiles.collectAsStateWithLifecycle()
    val blurRadius by viewModel.blurRadius.collectAsStateWithLifecycle()
    val frames by viewModel.frames.collectAsStateWithLifecycle()
    val recentFrames by viewModel.recentFrames.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val widgetIds by viewModel.widgetIds.collectAsStateWithLifecycle()
    val editMode by viewModel.editMode.collectAsStateWithLifecycle()
    val pickerOpen by viewModel.pickerOpen.collectAsStateWithLifecycle()
    val hub = viewModel.hub
    val hubItems by hub.items.collectAsStateWithLifecycle()
    val hubVisible by hub.visible.collectAsStateWithLifecycle()
    val hubUnread by hub.unread.collectAsStateWithLifecycle()
    val unreadByPackage by hub.unreadByPackage.collectAsStateWithLifecycle()
    val frameHub by hub.frameHub.collectAsStateWithLifecycle()
    val hubAccess by hub.access.collectAsStateWithLifecycle()
    val hubPackage by hub.selectedPackage.collectAsStateWithLifecycle()
    val hubKind by hub.selectedKind.collectAsStateWithLifecycle()
    val hubReading by hub.reading.collectAsStateWithLifecycle()
    val hubMessage by hub.message.collectAsStateWithLifecycle()
    val selectedKeys by hub.selection.collectAsStateWithLifecycle()
    val undoCount by hub.undoCount.collectAsStateWithLifecycle()
    val composeDraft by hub.composeDraft.collectAsStateWithLifecycle()
    val composeSending by hub.composeSending.collectAsStateWithLifecycle()
    val mailAccountList by hub.mailAccounts.accounts.collectAsStateWithLifecycle()
    val loadingOlder by hub.loadingOlder.collectAsStateWithLifecycle()
    val hubQuery by hub.query.collectAsStateWithLifecycle()
    val hubSearchOpen by hub.searchOpen.collectAsStateWithLifecycle()
    val hubPriorityOnly by hub.priorityOnly.collectAsStateWithLifecycle()
    val hubUnreadOnly by hub.unreadOnly.collectAsStateWithLifecycle()
    val hubShowSnoozed by hub.showSnoozed.collectAsStateWithLifecycle()
    val hubSnoozedCount by hub.snoozedCount.collectAsStateWithLifecycle()
    val hubAwake by hub.awake.collectAsStateWithLifecycle()
    val hubSavedViews by hub.savedViews.collectAsStateWithLifecycle()
    val hubSwipeAction by hub.swipeAction.collectAsStateWithLifecycle()
    val priorityKeys by hub.priorityKeys.collectAsStateWithLifecycle()
    val threadCounts by hub.threadCounts.collectAsStateWithLifecycle()
    val conversation by hub.conversation.collectAsStateWithLifecycle()
    val savedDraft by hub.savedDraft.collectAsStateWithLifecycle()
    val outboxCount by hub.outboxCount.collectAsStateWithLifecycle()
    val outboxProblem by hub.outboxProblem.collectAsStateWithLifecycle()
    val agenda by hub.agenda.collectAsStateWithLifecycle()
    val agendaAccess by hub.agendaAccess.collectAsStateWithLifecycle()
    val showAgenda by hub.showAgenda.collectAsStateWithLifecycle()
    LaunchedEffect(outboxCount) { hub.refreshOutbox() }
    // Live mail (IMAP IDLE) only while the launcher is on screen; the 15-minute worker covers the rest.
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) {
        hub.startMailWatch()
        onStopOrDispose { hub.stopMailWatch() }
    }
    LaunchedEffect(hubMessage) { if (hubMessage != null) { kotlinx.coroutines.delay(6000); hub.message.value = null } }
    val contactResults by viewModel.contactResults.collectAsStateWithLifecycle()
    val contactsAccess by viewModel.contactsAccess.collectAsStateWithLifecycle()
    val qsState by viewModel.quickSettings.state.collectAsStateWithLifecycle()
    val monoIcons by viewModel.monoIcons.collectAsStateWithLifecycle()
    val wallpaper by viewModel.wallpaper.collectAsStateWithLifecycle()
    val launcherTransparency by viewModel.launcherTransparency.collectAsStateWithLifecycle()
    val framesTransparency by viewModel.framesTransparency.collectAsStateWithLifecycle()
    val hubTransparency by viewModel.hubTransparency.collectAsStateWithLifecycle()
    val settingsOpen by viewModel.settingsOpen.collectAsStateWithLifecycle()
    val customIconKeys by viewModel.customIconKeys.collectAsStateWithLifecycle()
    val iconRevision by viewModel.iconRevision.collectAsStateWithLifecycle()
    val cornerRadius by viewModel.cornerRadius.collectAsStateWithLifecycle()
    val shadows by viewModel.shadows.collectAsStateWithLifecycle()
    val swipeUpToApps by viewModel.swipeUpToApps.collectAsStateWithLifecycle()
    val shapes = remember(cornerRadius, shadows) { BBShapes(cornerRadius, shadows) }
    val transparency = remember(wallpaper, launcherTransparency, framesTransparency, hubTransparency) {
        BBTransparency(wallpaper, launcherTransparency, framesTransparency, hubTransparency)
    }
    val launchSource = remember { LaunchSource() }
    val view = LocalView.current
    val haptics = LocalHapticFeedback.current
    // Wallpaper shows through the (transparent) window on Active Frames, App Grid, and bottom chrome.
    LaunchedEffect(wallpaper, blurRadius) {
        val flag = android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER
        (context as? android.app.Activity)?.window?.let { win ->
            if (wallpaper) win.addFlags(flag) else win.clearFlags(flag)
            runCatching { win.setBackgroundBlurRadius(if (wallpaper) blurRadius else 0) }
        }
    }
    val gridIconDp = remember(gridSpec.appColumns, gridSpec.appRows) {
        TileSizing.forGrid(gridSpec.appColumns, gridSpec.appRows).iconDp
    }
    val prewarmIconPx = with(density) { gridIconDp.dp.roundToPx() }
    val prewarmCount = remember(gridSpec.appColumns, gridSpec.appRows) {
        (gridSpec.appColumns * gridSpec.appRows * 2).coerceAtLeast(40)
    }
    LaunchedEffect(gridApps, monoIcons, prewarmIconPx, prewarmCount, iconRevision) {
        if (gridApps.isNotEmpty()) {
            viewModel.repository.prewarmIcons(gridApps, prewarmIconPx, monoIcons, maxCount = prewarmCount)
        }
    }
    var iconImportTarget by remember { mutableStateOf<AppEntry?>(null) }
    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = iconImportTarget
        iconImportTarget = null
        if (target != null && uri != null) {
            viewModel.importAppIcon(target, uri) { ok ->
                android.widget.Toast.makeText(
                    context,
                    if (ok) "Icon updated" else "Couldn't import that image",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshContactsAccess()
    }
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hub.refreshAgenda()
    }
    val hubFilters = remember(
        hubPackage, hubKind, hubPriorityOnly, hubUnreadOnly, hubShowSnoozed, hubSnoozedCount, hubSavedViews, hubQuery, hubSearchOpen, priorityKeys,
    ) {
        HubFilterState(
            selectedPackage = hubPackage,
            selectedKind = hubKind,
            priorityOnly = hubPriorityOnly,
            unreadOnly = hubUnreadOnly,
            showSnoozed = hubShowSnoozed,
            snoozedCount = hubSnoozedCount,
            savedViews = hubSavedViews,
            query = hubQuery,
            searchOpen = hubSearchOpen,
            isPriority = { it.key in priorityKeys },
            onSelectPackage = { hub.selectedPackage.value = it },
            onSelectKind = { hub.selectedKind.value = it },
            onPriorityOnly = { hub.priorityOnly.value = it },
            onUnreadOnly = { hub.unreadOnly.value = it },
            onToggleShowSnoozed = { hub.showSnoozed.value = !hub.showSnoozed.value },
            onUnsnoozeAll = { hub.unsnoozeAll() },
            onSaveView = { hub.saveCurrentView() },
            onApplySavedView = hub::applySavedView,
            onDeleteSavedView = hub::deleteSavedView,
            onQuery = { hub.query.value = it },
            onSearchOpen = { if (it) hub.searchOpen.value = true else hub.closeSearch() },
            onTogglePriority = hub::togglePriority,
        )
    }
    val hubReader = remember(hubReading, conversation) {
        HubReaderState(
            reading = hubReading,
            conversation = conversation,
            appActions = hub.repository::appActions,
            onRunAction = hub::runAction,
            onOpenInApp = { hub.openItem(it, context) },
            onCloseReader = hub::closeReader,
            onSeen = hub::markSeen,
            canOpenApp = hub.repository::canOpenApp,
            isMail = hub.repository::isMail,
            loadHtml = hub::html,
            onOpenLink = hub::openLink,
            canReplyAll = hub::canReplyAll,
            onReplyAll = hub::replyAll,
            onOpenAttachment = hub::openAttachment,
            onForward = hub::forward,
        )
    }
    val hubMail = remember(mailAccountList, composeDraft, savedDraft, composeSending, loadingOlder, outboxCount, outboxProblem) {
        HubMailState(
            accounts = mailAccountList,
            compose = composeDraft,
            hasDraft = savedDraft != null,
            composeSending = composeSending,
            onCompose = { hub.compose(it.accountId) },
            onSendCompose = { d, done -> hub.sendCompose(d, done) },
            onComposeInApp = hub::composeInApp,
            onCloseCompose = hub::closeCompose,
            onDraftChange = hub::updateDraft,
            onDiscardCompose = hub::discardCompose,
            attached = savedDraft?.attached.orEmpty(),
            onAttach = { hub.attach(it) },
            onDetach = hub::detach,
            onLoadOlder = { hub.loadOlderMail() },
            loadingOlder = loadingOlder,
            outboxCount = outboxCount,
            outboxProblem = outboxProblem,
            onRetryOutbox = { hub.retryOutbox() },
            onDiscardOutbox = { hub.discardOutbox() },
        )
    }
    val hubAgenda = remember(agenda, agendaAccess, showAgenda) {
        HubAgendaState(
            events = agenda,
            access = agendaAccess,
            show = showAgenda,
            onRequestAccess = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) },
            onHide = { hub.setShowAgenda(false) },
            onOpenEvent = { context.startSafely(dev.example.bbdroid.data.people.Agenda.openIntent(it)) },
        )
    }
    val hubSelection = remember(selectedKeys, undoCount) {
        HubSelectionState(
            keys = selectedKeys,
            undoCount = undoCount,
            onToggle = hub::toggleSelected,
            onSelectAll = hub::selectAll,
            onClear = hub::clearSelection,
            onDelete = hub::deleteSelected,
            onSetRead = { hub.setSelectedRead(it) },
            onUndo = hub::undoDelete,
        )
    }
    val hubUi = remember(hubSelection, hubVisible, hubItems, hubAwake, threadCounts, hubAccess, hubMessage, hubSwipeAction, hubFilters, hubReader, hubMail, hubAgenda) {
        HubUi(
            items = hubVisible,
            allItems = hubItems,
            awakeItems = hubAwake,
            threadCounts = threadCounts,
            access = hubAccess,
            canReply = hub.repository::canReply,
            onOpen = { hub.tapItem(it, context) },
            onSetRead = hub::setRead,
            onDelete = hub::deleteItem,
            onSnooze = hub::snoozeItem,
            swipeAction = hubSwipeAction,
            onMarkAllRead = { hub.markAllRead() },
            onReply = hub::reply,
            onGrantAccess = { context.startSafely(hub.repository.accessSettingsIntent()) },
            message = hubMessage,
            onDismissMessage = { hub.message.value = null },
            filters = hubFilters,
            reader = hubReader,
            mail = hubMail,
            agenda = hubAgenda,
            selection = hubSelection,
        )
    }
    // Before apps finish loading, `frames` is empty; fall back to the saved state.
    // Kept in a State because goHome() below reads it: `::goHome` references compare equal across recompositions, so the
    // Home-press collector keeps the first one, and a plain value would stay as it was before the app list loaded.
    val hasFrames by rememberUpdatedState(
        if (apps == null) viewModel.startsWithFrames else frames.isNotEmpty() || widgetIds.isNotEmpty() || recentFrames.isNotEmpty(),
    )

    val appPages = remember(gridSlots, gridSpec.appColumns, gridSpec.appRows) {
        paginate(gridSlots, gridSpec.appColumns * gridSpec.appRows)
    }
    val pager = rememberPagerState(initialPage = HomePages.landing(if (hasFrames) 1 else 0)) {
        HomePages.count(appPages.size)
    }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var actionApp by remember { mutableStateOf<AppEntry?>(null) }
    var openFolderId by remember { mutableStateOf<String?>(null) }

    // Quick settings: 0 = hidden, 1 = fully pulled down. Driven by the top-edge pull.
    val qs = remember { Animatable(0f) }
    val showQs by remember { derivedStateOf { qs.value > 0f } }
    fun setQs(open: Boolean) = scope.launch {
        if (open) viewModel.quickSettings.refresh()
        qs.animateTo(if (open) 1f else 0f, tween(GestureConfig.PANEL_ANIM_MS))
    }
    fun releaseQs() = setQs(qs.value >= GestureConfig.QS_OPEN_FRACTION)

    fun goHome(fromSwipeUp: Boolean = false) {
        val hadOverlay = searchOpen || settingsOpen || editMode || pickerOpen || actionApp != null ||
            openFolderId != null || qs.value > 0f
        actionApp = null
        openFolderId = null
        searchOpen = false
        scope.launch { qs.snapTo(0f) }
        viewModel.setQuery("")
        viewModel.setEditMode(false) // also closes the widget picker
        viewModel.setSettingsOpen(false)
        hub.closeReader()
        hub.closeCompose()
        hub.clearSelection()
        val target = if (fromSwipeUp && !hadOverlay) {
            HomePages.swipeUpTarget(pager.currentPage, hasFrames, swipeUpToApps)
        } else {
            HomePages.landing(if (hasFrames) 1 else 0)
        }
        scope.launch { pager.animateScrollToPage(target) }
    }
    fun launch(app: AppEntry) {
        // Zoom the app open from the tile/frame that was tapped (BB10-style), when we know where it was.
        val bounds = launchSource.bounds?.let { android.graphics.Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
        launchSource.bounds = null
        val options = bounds?.let {
            android.app.ActivityOptions.makeScaleUpAnimation(view, it.left, it.top, it.width(), it.height()).toBundle()
        }
        if (viewModel.launch(app, bounds, options)) { searchOpen = false; viewModel.setQuery("") }
    }
    fun openRecent(frame: RecentFrame) {
        val bounds = launchSource.bounds?.let { android.graphics.Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
        launchSource.bounds = null
        val options = bounds?.let {
            android.app.ActivityOptions.makeScaleUpAnimation(view, it.left, it.top, it.width(), it.height()).toBundle()
        }
        if (viewModel.openRecent(frame, options)) { searchOpen = false; viewModel.setQuery("") }
    }

    val latestGoHome by rememberUpdatedState(::goHome)
    LaunchedEffect(homePressed) { homePressed.collect { latestGoHome(it) } }
    /** Closes whatever is on top, one layer at a time. False when there is nothing to close. */
    fun closeTopLayer(): Boolean {
        val onHub = pager.currentPage == HomePages.HUB
        when {
            actionApp != null -> actionApp = null
            settingsOpen -> viewModel.setSettingsOpen(false)
            qs.value > 0f -> setQs(false)
            pickerOpen -> viewModel.setPickerOpen(false)
            openFolderId != null -> openFolderId = null
            searchOpen -> { searchOpen = false; viewModel.setQuery("") }
            editMode -> viewModel.setEditMode(false)
            composeDraft != null && onHub -> hub.closeCompose()
            hubReading != null && onHub -> hub.closeReader()
            selectedKeys.isNotEmpty() && onHub -> hub.clearSelection()
            (hubSearchOpen || hubQuery.isNotEmpty()) && onHub -> hub.closeSearch()
            else -> return false
        }
        return true
    }
    val handleHardwareKey by rememberUpdatedState { action: HardwareKeyAction ->
        val covered = settingsOpen || pickerOpen || editMode || actionApp != null || openFolderId != null || qs.value > 0f
        val idle = !covered && !searchOpen
        val hubBusy = pager.currentPage == HomePages.HUB && (hubSearchOpen || hubReading != null || composeDraft != null)
        when (action) {
            HardwareKeyAction.Escape -> if (!closeTopLayer()) latestGoHome(false)
            is HardwareKeyAction.TypeChar -> when {
                idle && !hubBusy -> {
                    viewModel.setQuery(action.ch.toString())
                    searchOpen = true
                }
                // Fast typing: the next letters can arrive before the search field has the focus.
                searchOpen && !covered -> viewModel.setQuery(viewModel.query.value + action.ch)
            }
            is HardwareKeyAction.SpeedDial -> if (idle && !hubBusy) viewModel.appForSpeedDial(action.letter)?.let(::launch)
            HardwareKeyAction.OpenHub -> if (idle) scope.launch { pager.animateScrollToPage(HomePages.HUB) }
            HardwareKeyAction.PrevPage -> if (idle && !hubBusy) {
                scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) }
            }
            HardwareKeyAction.NextPage -> if (idle && !hubBusy) {
                scope.launch { pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(pager.pageCount - 1)) }
            }
        }
    }
    LaunchedEffect(hardwareKeys) { hardwareKeys.collect { handleHardwareKey(it) } }
    // A new-mail notification was tapped: show the Hub (the reader is already pointed at the mail).
    LaunchedEffect(Unit) {
        hub.showRequests.collect {
            searchOpen = false; actionApp = null; openFolderId = null
            viewModel.setSettingsOpen(false); hub.closeCompose()
            pager.animateScrollToPage(HomePages.HUB)
        }
    }
    BackHandler { if (!closeTopLayer()) goHome() }

    // Peek: 0 = hidden, 1 = Hub fully over Home. Driven by the left edge or bottom-bar-up-then-right.
    val peek = remember { Animatable(0f) }
    val showPeek by remember { derivedStateOf { peek.value > 0f } }
    fun releasePeek() = scope.launch {
        if (peek.value >= GestureConfig.PEEK_OPEN_FRACTION) {
            peek.animateTo(1f, tween(GestureConfig.PANEL_ANIM_MS))
            pager.scrollToPage(HomePages.HUB)
            peek.snapTo(0f)
        } else {
            peek.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
    }
    // No new-mail alerts while the Hub itself is showing (the mail appears right there).
    androidx.lifecycle.compose.LifecycleResumeEffect(pager.currentPage) {
        dev.example.bbdroid.data.mail.MailNotifier.hubOnScreen = pager.currentPage == HomePages.HUB
        onPauseOrDispose { dev.example.bbdroid.data.mail.MailNotifier.hubOnScreen = false }
    }
    // Fresh mail when the Hub comes into view (pager or Peek); throttled in the ViewModel.
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage == HomePages.HUB) { hub.syncMail(); hub.refreshAgenda() }
        // Edit mode belongs to Frames and locks paging; never leave it on elsewhere (it looked like a frozen Hub).
        if (pager.currentPage != HomePages.FRAMES && editMode) viewModel.setEditMode(false)
    }
    fun setPeek(fraction: Float) {
        if (fraction > 0f) hub.syncMail()
        val f = fraction.coerceIn(0f, 1f)
        val t = GestureConfig.PEEK_OPEN_FRACTION
        if ((peek.value < t) != (f < t)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        scope.launch { peek.snapTo(f) }
    }
    val swipeThresholdPx = with(density) { GestureConfig.SWIPE_UP_THRESHOLD_DP.dp.toPx() }
    val qsZonePx = with(density) { GestureConfig.TOP_EDGE_ZONE_DP.dp.toPx() }
    val qsTravelPx = with(density) { GestureConfig.QS_PULL_DISTANCE_DP.dp.toPx() }
    val qsUi = remember(qsState, qsTiles) {
        QsUi(
            state = qsState,
            tiles = qsTiles,
            onTorch = viewModel.quickSettings::setTorch,
            onAutoRotate = { viewModel.quickSettings.setAutoRotate(it) },
            onDnd = { viewModel.quickSettings.setDnd(it) },
            onBrightness = { viewModel.quickSettings.setBrightness(it) },
            onAutoBrightness = { viewModel.quickSettings.setAutoBrightness(it) },
            onOpen = { intent -> scope.launch { qs.snapTo(0f) }; context.startSafely(intent) },
            onGrantWriteSettings = { scope.launch { qs.snapTo(0f) }; context.startSafely(viewModel.quickSettings.writeSettingsIntent()) },
            onOpenLauncherSettings = { setQs(false); viewModel.setSettingsOpen(true) },
            onClose = { setQs(false) },
        )
    }

    val anyTranslucent = transparency.launcherTranslucent || transparency.framesTranslucent || transparency.hubTranslucent
    CompositionLocalProvider(
        LocalMonoIcons provides monoIcons,
        LocalIconRevision provides iconRevision,
        LocalLaunchSource provides launchSource,
        LocalBBShapes provides shapes,
        LocalBBTransparency provides transparency,
    ) {
    Box(Modifier.fillMaxSize().background(if (wallpaper && anyTranslucent) Color.Transparent else BB.Background)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .topEdgePull(
                    enabled = !editMode && !searchOpen && !pickerOpen,
                    zonePx = qsZonePx,
                    onStart = { LongPressWidgetHostView.abortAllGestures(); viewModel.quickSettings.refresh() },
                    onDrag = { dy -> scope.launch { qs.snapTo((dy / qsTravelPx).coerceIn(0f, 1f)) } },
                    onEnd = { releaseQs() },
                )
                // Peek parallax: Home drifts right a little while the Hub slides over it.
                .graphicsLayer { translationX = peek.value * 48.dp.toPx() },
        ) {
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                beyondViewportPageCount = 1,
                userScrollEnabled = !editMode,
            ) { page ->
                when (page) {
                    HomePages.HUB -> HubPage(hubUi)
                    HomePages.FRAMES -> FramesPage(
                        widgetIds = widgetIds,
                        frames = frames,
                        recentFrames = recentFrames,
                        editMode = editMode,
                        apps = viewModel.repository,
                        widgets = viewModel.widgets,
                        onOpen = ::launch,
                        onClose = viewModel::closeFrame,
                        onOpenRecent = ::openRecent,
                        onCloseRecent = viewModel::closeRecent,
                        onEdit = viewModel::setEditMode,
                        onRemoveWidget = viewModel::removeWidget,
                        onMoveWidget = viewModel::moveWidget,
                        onOpenPicker = { viewModel.setPickerOpen(true) },
                        onOpenSettings = { viewModel.setSettingsOpen(true) },
                        onCloseAll = viewModel::closeAllFrames,
                        pinnedPackages = pinnedFrames,
                        onTogglePinFrame = viewModel::togglePinFrame,
                        mediaFrame = mediaFrame,
                        onMediaPlayPause = viewModel.mediaFrames::togglePlayPause,
                        onMediaNext = viewModel.mediaFrames::skipNext,
                        onMediaPrev = viewModel.mediaFrames::skipPrevious,
                        onMediaOpen = { viewModel.mediaFrames.openPlayer() },
                        frameColumns = gridSpec.frameColumns,
                        frameAspectRatio = gridSpec.frameAspectRatio,
                        hubSummary = { frameHub[it] },
                    )
                    else -> AppGridPage(
                        slots = appPages.getOrElse(page - HomePages.FIRST_APPS) { emptyList() },
                        loading = apps == null,
                        columns = gridSpec.appColumns,
                        rows = gridSpec.appRows,
                        repository = viewModel.repository,
                        pinnedKeys = pinnedKeySet,
                        unreadByPackage = unreadByPackage,
                        onOpen = ::launch,
                        onOpenFolder = { openFolderId = it.folder.id },
                        onLongPressApp = { actionApp = it },
                    )
                }
            }
            // Bottom swipe-up on the indicator + bar returns to Frames (isolated scope so drag ticks don't recompose HomeScreen).
            HomeBottomChrome(
                wallpaper = wallpaper,
                bottomChromeBrush = transparency.bottomChromeBrush,
                editMode = editMode,
                pageCount = pager.pageCount,
                currentPage = pager.currentPage,
                hubUnread = hubUnread,
                swipeThresholdPx = swipeThresholdPx,
                onSelectPage = { scope.launch { pager.animateScrollToPage(it) } },
                onPhone = { context.startSafely(Intent(Intent.ACTION_DIAL)) },
                onSearch = { searchOpen = true },
                onCamera = { context.startSafely(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) },
                onGoHomeFromSwipe = { goHome(fromSwipeUp = true) },
                onPeekDrag = ::setPeek,
                onPeekRelease = { releasePeek() },
            )
        }

        // Left-edge Peek zone (Tier 1 fallback). Part of it is excluded from Android's back gesture.
        if (pager.currentPage != HomePages.HUB && !editMode && !searchOpen) {
            val exclusionPx = with(density) { GestureConfig.PEEK_EXCLUSION_HEIGHT_DP.dp.toPx() }
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val widthPx = constraints.maxWidth.toFloat()
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .width(GestureConfig.PEEK_EDGE_DP.dp)
                        .fillMaxHeight(0.7f)
                        .systemGestureExclusion { coords ->
                            val h = coords.size.height.toFloat()
                            Rect(0f, (h - exclusionPx) / 2, coords.size.width.toFloat(), (h + exclusionPx) / 2)
                        }
                        .pointerInput(Unit) {
                            var dx = 0f
                            detectHorizontalDragGestures(
                                onDragStart = { dx = 0f },
                                onDragEnd = { releasePeek() },
                                onDragCancel = { releasePeek() },
                                onHorizontalDrag = { _, d ->
                                    dx += d
                                    setPeek(dx / widthPx)
                                },
                            )
                        },
                )
            }
        }

        if (showPeek) {
            Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = 0.5f * peek.value)) })
            // Reveal the Hub from its left side (accounts + unread counts first), like BB10's Peek.
            Box(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .drawWithContent {
                        val edge = size.width * peek.value
                        clipRect(right = edge) { this@drawWithContent.drawContent() }
                        drawRect(BB.Accent, topLeft = Offset(edge - 2.dp.toPx(), 0f), size = Size(2.dp.toPx(), size.height))
                    },
            ) { HubPage(hubUi) }
        }

        if (showQs) {
            Box(
                Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = 0.55f * qs.value)) }
                    .clickable(interactionSource = null, indication = null) { setQs(false) },
            )
            QuickSettingsPanel(
                qsUi,
                Modifier
                    .graphicsLayer { translationY = -(1f - qs.value) * size.height }
                    .statusBarsPadding()
                    .pointerInput(Unit) {
                        var dy = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dy = 0f },
                            onDragEnd = { if (dy < -qsTravelPx / 4) setQs(false) else setQs(true) },
                            onDragCancel = { setQs(true) },
                            onVerticalDrag = { _, d ->
                                dy += d
                                scope.launch { qs.snapTo((1f + dy / qsTravelPx).coerceIn(0f, 1f)) }
                            },
                        )
                    },
            )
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
                contacts = contactResults,
                contactsAccess = contactsAccess,
                onQueryChange = viewModel::setQuery,
                onOpen = ::launch,
                onOpenContact = { context.startSafely(viewModel.contacts.viewIntent(it)) },
                onAllowContacts = { contactsPermission.launch(Manifest.permission.READ_CONTACTS) },
                onWebSearch = { q ->
                    context.startSafely(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q))
                },
                onInstantAction = { act ->
                    when (act) {
                        is InstantAction.Calculate -> {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Result", act.result))
                            android.widget.Toast.makeText(context, "Copied ${act.result}", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        is InstantAction.Call -> {
                            context.startSafely(Intent(Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", act.target, null)))
                            searchOpen = false; viewModel.setQuery("")
                        }
                        is InstantAction.Mail -> {
                            context.startSafely(Intent(Intent.ACTION_SENDTO, android.net.Uri.fromParts("mailto", act.target, null)))
                            searchOpen = false; viewModel.setQuery("")
                        }
                        is InstantAction.Toggle -> {
                            when (act.kind) {
                                QuickToggleKind.FLASHLIGHT -> viewModel.quickSettings.setTorch(!qsState.torchOn)
                                QuickToggleKind.DND -> viewModel.quickSettings.setDnd(!qsState.dndOn)
                                QuickToggleKind.ROTATION -> viewModel.quickSettings.setAutoRotate(!qsState.autoRotate)
                                QuickToggleKind.WIFI -> context.startSafely(Intent(android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
                                QuickToggleKind.BLUETOOTH -> context.startSafely(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
                                QuickToggleKind.SETTINGS -> viewModel.setSettingsOpen(true)
                            }
                            searchOpen = false; viewModel.setQuery("")
                        }
                    }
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

        openFolderId?.let { fId ->
            val slot = gridSlots.filterIsInstance<GridSlot.FolderSlot>().firstOrNull { it.folder.id == fId }
            if (slot != null) {
                FolderSheet(
                    folder = slot.folder,
                    apps = slot.apps,
                    repository = viewModel.repository,
                    unreadByPackage = unreadByPackage,
                    onOpenApp = ::launch,
                    onRemoveApp = { viewModel.removeAppFromFolder(slot.folder.id, it.key) },
                    onRename = { viewModel.renameFolder(slot.folder.id, it) },
                    onDelete = { viewModel.deleteFolder(slot.folder.id); openFolderId = null },
                    onDismiss = { openFolderId = null },
                )
            } else {
                openFolderId = null
            }
        }

        actionApp?.let { target ->
            val assigned = speedDial.entries.firstOrNull { it.value == target.key }?.key
            AppActionSheet(
                app = target,
                repository = viewModel.repository,
                isPinned = target.key in pinnedKeySet,
                canUninstall = remember(target.key) { viewModel.repository.canUninstall(target) },
                folders = folders,
                assignedShortcut = assigned,
                hasCustomIcon = target.key in customIconKeys,
                onTogglePin = { viewModel.togglePinApp(target); actionApp = null },
                onAddToFolder = { fId -> viewModel.addAppToFolder(fId, target.key); actionApp = null },
                onCreateFolder = { name -> viewModel.createFolder(name, target); actionApp = null },
                onAssignShortcut = { ch -> viewModel.setSpeedDial(ch, target.key); actionApp = null },
                onShortcut = { s -> if (viewModel.launchShortcut(target, s)) { searchOpen = false; viewModel.setQuery("") }; actionApp = null },
                onImportIcon = {
                    iconImportTarget = target
                    actionApp = null
                    runCatching { iconPicker.launch(arrayOf("image/*")) }
                        .onFailure {
                            iconImportTarget = null
                            android.widget.Toast.makeText(context, "Couldn't open image picker", android.widget.Toast.LENGTH_SHORT).show()
                        }
                },
                onResetIcon = { viewModel.resetAppIcon(target.key); actionApp = null },
                onAppInfo = { viewModel.repository.showAppInfo(target); actionApp = null },
                onHide = { viewModel.hideApp(target); actionApp = null },
                onUninstall = { context.startSafely(viewModel.repository.uninstallIntent(target)); actionApp = null },
                onDismiss = { actionApp = null },
            )
        }

        if (settingsOpen) {
            SettingsScreen(viewModel, onClose = { viewModel.setSettingsOpen(false) })
        }
    }
    }
}

@Composable
private fun HomeBottomChrome(
    wallpaper: Boolean,
    bottomChromeBrush: Brush,
    editMode: Boolean,
    pageCount: Int,
    currentPage: Int,
    hubUnread: Int,
    swipeThresholdPx: Float,
    onSelectPage: (Int) -> Unit,
    onPhone: () -> Unit,
    onSearch: () -> Unit,
    onCamera: () -> Unit,
    onGoHomeFromSwipe: () -> Unit,
    onPeekDrag: (Float) -> Unit,
    onPeekRelease: () -> Unit,
) {
    val density = LocalDensity.current
    val maxLiftPx = remember(density) { with(density) { 8.dp.toPx() } }
    var bottomDragUpPx by remember { mutableFloatStateOf(0f) }
    val latestCurrentPage by rememberUpdatedState(currentPage)
    val latestGoHome by rememberUpdatedState(onGoHomeFromSwipe)
    val latestPeekDrag by rememberUpdatedState(onPeekDrag)
    val latestPeekRelease by rememberUpdatedState(onPeekRelease)
    val bottomChromeBg = if (wallpaper) {
        Modifier.background(bottomChromeBrush)
    } else {
        Modifier.background(BB.BarBackground)
    }
    Column(
        bottomChromeBg.pointerInput(editMode, swipeThresholdPx) {
            if (editMode) return@pointerInput
            var dx = 0f
            var dy = 0f
            var peeking = false
            val width = size.width.toFloat()
            detectDragGestures(
                onDragStart = { dx = 0f; dy = 0f; peeking = false; bottomDragUpPx = 0f },
                onDragEnd = {
                    val triggered = !peeking && -dy > swipeThresholdPx
                    bottomDragUpPx = 0f
                    when {
                        peeking -> latestPeekRelease()
                        triggered -> latestGoHome()
                    }
                },
                onDragCancel = {
                    bottomDragUpPx = 0f
                    if (peeking) latestPeekRelease()
                },
                onDrag = { _, d ->
                    dx += d.x; dy += d.y
                    bottomDragUpPx = (-dy).coerceAtLeast(0f)
                    if (!peeking && -dy > swipeThresholdPx && dx > swipeThresholdPx * 0.45f && latestCurrentPage != HomePages.HUB) {
                        peeking = true
                    }
                    if (peeking) latestPeekDrag(dx / width)
                },
            )
        },
    ) {
        PageIndicator(
            pageCount = pageCount,
            current = currentPage,
            hubUnread = hubUnread,
            onSelect = onSelectPage,
        )
        BottomBar(
            onPhone = onPhone,
            onSearch = onSearch,
            onCamera = onCamera,
        )
        Box(
            Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            val active = bottomDragUpPx > swipeThresholdPx * 0.35f
            val liftPx = (bottomDragUpPx * 0.12f).coerceIn(0f, maxLiftPx)
            Box(
                Modifier
                    .graphicsLayer { translationY = -liftPx }
                    .width(108.dp)
                    .height(4.dp)
                    .background(
                        color = if (active) BB.Accent else Color.White.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(2.dp),
                    ),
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
    } catch (e: SecurityException) { // the target activity is not exported, or wants a permission BBDroid doesn't have
        Log.w("BBDroid", "Not allowed to open ${intent.action}", e)
        android.widget.Toast.makeText(this, "Android doesn't allow opening this", android.widget.Toast.LENGTH_SHORT).show()
    }
}
