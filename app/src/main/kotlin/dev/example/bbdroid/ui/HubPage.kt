package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.theme.LocalBBShapes
import dev.example.bbdroid.ui.theme.LocalBBTransparency
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import dev.example.bbdroid.ui.components.BBTextField
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.CustomAccessibilityAction
import dev.example.bbdroid.ui.components.ActionItem
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.BBIcon
import android.content.Context
import android.graphics.drawable.Drawable
import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import dev.example.bbdroid.data.mail.MailAccount
import dev.example.bbdroid.data.mail.MailMeta
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.example.bbdroid.data.hub.SnoozeDuration
import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.domain.HubKind
import dev.example.bbdroid.ui.theme.BB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Filter, search, Priority, Unread, Snooze and Saved Views state for the Hub. */
@androidx.compose.runtime.Stable
class HubFilterState(
    val selectedPackage: String?,
    val selectedKind: HubKind?,
    val priorityOnly: Boolean = false,
    val unreadOnly: Boolean = false,
    val showSnoozed: Boolean = false,
    val snoozedCount: Int = 0,
    val savedViews: List<HubSavedView> = emptyList(),
    val query: String = "",
    val searchOpen: Boolean = false,
    val isPriority: (HubItem) -> Boolean = { false },
    val onSelectPackage: (String?) -> Unit,
    val onSelectKind: (HubKind?) -> Unit,
    val onPriorityOnly: (Boolean) -> Unit = {},
    val onUnreadOnly: (Boolean) -> Unit = {},
    val onToggleShowSnoozed: () -> Unit = {},
    val onUnsnoozeAll: () -> Unit = {},
    val onSaveView: () -> Unit = {},
    val onApplySavedView: (HubSavedView) -> Unit = {},
    val onDeleteSavedView: (String) -> Unit = {},
    val onQuery: (String) -> Unit = {},
    val onSearchOpen: (Boolean) -> Unit = {},
    val onTogglePriority: (HubItem) -> Unit = {},
)

/** In-Hub reader state and callbacks (BB10: open a message without leaving the Hub). */
@androidx.compose.runtime.Stable
class HubReaderState(
    val reading: HubItem? = null,
    val conversation: List<HubItem> = emptyList(),
    val appActions: (HubItem) -> List<dev.example.bbdroid.data.hub.HubAction> = { emptyList() },
    val onRunAction: (HubItem, dev.example.bbdroid.data.hub.HubAction) -> Unit = { _, _ -> },
    val onOpenInApp: (HubItem) -> Unit = {},
    val onCloseReader: () -> Unit = {},
    val onSeen: (HubItem) -> Unit = {},
    val canOpenApp: (HubItem) -> Boolean = { true },
    val isMail: (HubItem) -> Boolean = { false },
    val loadHtml: suspend (HubItem) -> String? = { null },
    val onOpenLink: (String) -> Unit = {},
    val canReplyAll: (HubItem) -> Boolean = { false },
    val onReplyAll: (HubItem) -> Unit = {},
    val onOpenAttachment: (HubItem, Int) -> Unit = { _, _ -> },
    val onForward: (HubItem) -> Unit = {},
)

/** Connected mail accounts, compose/drafts, load-older and outbox state. */
@androidx.compose.runtime.Stable
class HubMailState(
    val accounts: List<MailAccount> = emptyList(),
    val compose: ComposeDraft? = null,
    val hasDraft: Boolean = false,
    val composeSending: Boolean = false,
    val onCompose: (ComposeDraft) -> Unit = {},
    val onSendCompose: (ComposeDraft, (Boolean) -> Unit) -> Unit = { _, _ -> },
    val onComposeInApp: (ComposeDraft) -> Unit = {},
    val onCloseCompose: () -> Unit = {},
    val onDraftChange: (ComposeDraft) -> Unit = {},
    val onDiscardCompose: () -> Unit = {},
    val attached: List<dev.example.bbdroid.data.mail.DraftFile> = emptyList(),
    val onAttach: (List<android.net.Uri>) -> Unit = {},
    val onDetach: (dev.example.bbdroid.data.mail.DraftFile) -> Unit = {},
    val onLoadOlder: () -> Unit = {},
    val loadingOlder: Boolean = false,
    val outboxCount: Int = 0,
    val outboxProblem: String? = null,
    val onRetryOutbox: () -> Unit = {},
    val onDiscardOutbox: () -> Unit = {},
)

/** Upcoming calendar agenda strip state. */
@androidx.compose.runtime.Stable
class HubAgendaState(
    val events: List<dev.example.bbdroid.data.people.AgendaEvent> = emptyList(),
    val access: Boolean = false,
    val show: Boolean = true,
    val onRequestAccess: () -> Unit = {},
    val onHide: () -> Unit = {},
    val onOpenEvent: (dev.example.bbdroid.data.people.AgendaEvent) -> Unit = {},
)

/** "Select more" and undo after deleting. */
@androidx.compose.runtime.Stable
class HubSelectionState(
    val keys: Set<String> = emptySet(),
    val undoCount: Int = 0,
    val onToggle: (HubItem) -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onSetRead: (Boolean) -> Unit = {},
    val onUndo: () -> Unit = {},
) {
    val active get() = keys.isNotEmpty()
}

/** State + callbacks the Hub needs; grouped into sub-states so callers stay readable. */
@androidx.compose.runtime.Stable
class HubUi(
    val items: List<HubItem>,         // filtered list
    val allItems: List<HubItem>,      // for the account rail
    val awakeItems: List<HubItem> = allItems, // without snoozed ones, for the unread counts
    val threadCounts: Map<String, Int> = emptyMap(),
    val access: Boolean,
    val canReply: (HubItem) -> Boolean,
    val onOpen: (HubItem) -> Unit,
    val onSetRead: (HubItem, Boolean) -> Unit,
    val onDelete: (HubItem) -> Unit,
    val onSnooze: (HubItem, SnoozeDuration) -> Unit = { _, _ -> },
    val swipeAction: HubSwipeAction = HubSwipeAction.MARK_READ,
    val onMarkAllRead: () -> Unit,
    val onReply: (HubItem, String, (Boolean) -> Unit) -> Unit,
    val onGrantAccess: () -> Unit,
    val message: String? = null,
    val onDismissMessage: () -> Unit = {},
    val filters: HubFilterState,
    val reader: HubReaderState = HubReaderState(),
    val mail: HubMailState = HubMailState(),
    val agenda: HubAgendaState = HubAgendaState(),
    val selection: HubSelectionState = HubSelectionState(),
)

/** Status line at the top of the Hub (mail errors, "Reply sent"). Tap to dismiss. */
@Composable
internal fun HubMessage(ui: HubUi) {
    val text = ui.message ?: return
    Text(
        text, color = BB.Text, fontSize = 13.sp, lineHeight = 18.sp,
        modifier = Modifier.fillMaxWidth().background(BB.Accent.copy(alpha = 0.25f)).clickable(onClick = ui.onDismissMessage)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

/**
 * BB10-style Hub: accounts (apps) rail on the left with unread counts, one chronological list,
 * unread items marked with the accent bar. Long-press an item for Mark read/unread and Delete
 * (horizontal swipes stay reserved for moving between Home pages).
 */
@Composable
fun HubPage(ui: HubUi) {
    val t = LocalBBTransparency.current
    val translucent = t.hubTranslucent
    val highContrastText = t.hubHighContrastText
    val secondaryColor = if (highContrastText) Color(0xFFD2D8DC) else BB.Muted
    val titleStyle = t.hubTitleStyle
    ui.mail.compose?.let { androidx.compose.runtime.key(it) { MailCompose(it, ui) }; return }
    ui.reader.reading?.let { HubReader(it, ui); return }
    Row(Modifier.fillMaxSize().background(BB.AppBackground.copy(alpha = t.hubBgAlpha)).keyboardOverlapPadding()) {
        AccountRail(ui)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            if (ui.selection.active) SelectionBar(ui)
            else Row(
                Modifier.fillMaxWidth().background(BB.Header.copy(alpha = t.hubHeaderAlpha)).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    ui.filters.selectedPackage?.let { appLabel(LocalContext.current, it) } ?: "Hub",
                    color = BB.Text, fontSize = 22.sp, fontWeight = FontWeight.Light,
                    style = titleStyle,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                ActionItem(BBIcons.search, "Search", tint = if (ui.filters.searchOpen || ui.filters.query.isNotEmpty()) BB.Accent else BB.Text) {
                    ui.filters.onSearchOpen(!ui.filters.searchOpen)
                }
                if (ui.mail.accounts.isNotEmpty()) {
                    // Write from the selected account, else the first one. An unsent draft reopens first.
                    val from = ui.mail.accounts.firstOrNull { it.hubPackage == ui.filters.selectedPackage } ?: ui.mail.accounts.first()
                    ActionItem(BBIcons.add, if (ui.mail.hasDraft) "Draft" else "Compose", tint = if (ui.mail.hasDraft) BB.Accent else BB.Text,
                        onClick = { ui.mail.onCompose(ComposeDraft(from.id)) })
                }
                ActionItem(BBIcons.done, "All read", tint = BB.Accent, onClick = ui.onMarkAllRead)
                Spacer(Modifier.width(4.dp))
            }
            HorizontalDivider(color = BB.Accent, thickness = 2.dp)
            HubMessage(ui)
            UndoBar(ui.selection)
            if (ui.filters.query.isNotEmpty() || ui.filters.searchOpen) {
                val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
                val searchFocus = remember { androidx.compose.ui.focus.FocusRequester() }
                BBTextField(
                    ui.filters.query, ui.filters.onQuery, "Search the Hub",
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).focusRequester(searchFocus),
                    leadingIcon = BBIcons.search,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                )
                androidx.compose.runtime.LaunchedEffect(Unit) { if (ui.filters.query.isEmpty()) runCatching { searchFocus.requestFocus() } }
            }
            OutboxBanner(ui)
            KindFilter(
                filters = ui.filters,
                dividerColor = if (translucent) Color.White.copy(alpha = 0.14f) else BB.Divider,
                inactiveColor = secondaryColor,
            )
            if (ui.filters.snoozedCount > 0) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(BB.Header.copy(alpha = t.hubHeaderAlpha))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${ui.filters.snoozedCount} snoozed",
                        color = secondaryColor,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        if (ui.filters.showSnoozed) "Hide" else "Show",
                        color = BB.Accent,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable(onClick = ui.filters.onToggleShowSnoozed).padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    Text(
                        "Wake all",
                        color = BB.Accent,
                        fontSize = 12.sp,
                        modifier = Modifier.clickable(onClick = ui.filters.onUnsnoozeAll).padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (!ui.access) AccessPrompt(ui.onGrantAccess)
            if (ui.items.isEmpty()) {
                Text(
                    when {
                        !ui.access -> ""
                        ui.filters.query.isNotEmpty() -> "Nothing matches \"${ui.filters.query}\"."
                        ui.filters.priorityOnly -> "No Priority items yet. Long-press a message and choose Priority to see that sender here."
                        else -> "Nothing here yet. New messages and notifications will collect here."
                    },
                    color = secondaryColor, fontSize = 13.sp, modifier = Modifier.padding(16.dp),
                )
            }
            val listState = androidx.compose.foundation.lazy.rememberLazyListState()
            // Events load after the list: if the user is at the top, show them instead of staying anchored below.
            val hasAgenda = ui.agenda.events.isNotEmpty()
            androidx.compose.runtime.LaunchedEffect(hasAgenda) {
                if (hasAgenda && listState.firstVisibleItemIndex <= 2) listState.scrollToItem(0)
            }
            val groupedItems = remember(ui.items) {
                val dateFmt = java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM)
                val out = ArrayList<Pair<String?, HubItem>>(ui.items.size)
                var lastHeader: String? = null
                for (item in ui.items) {
                    val header = dayHeader(item.postedAt, dateFmt)
                    if (header != lastHeader) {
                        lastHeader = header
                        out.add(header to item)
                    } else {
                        out.add(null to item)
                    }
                }
                out
            }
            LazyColumn(Modifier.fillMaxSize(), state = listState) {
                // Always the first slot (empty until events load), so the list stays anchored at the top when it fills.
                item(key = "agenda", contentType = "agenda") {
                    if (ui.agenda.show && ui.filters.query.isEmpty() && ui.filters.selectedPackage == null) AgendaStrip(ui)
                }
                groupedItems.forEach { (header, item) ->
                    if (header != null) {
                        item(key = "h$header", contentType = "header") {
                            Text(
                                header,
                                color = secondaryColor,
                                fontSize = 12.sp,
                                style = titleStyle,
                                modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp),
                            )
                        }
                    }
                    item(key = item.key, contentType = "item") { HubRow(item, ui) }
                }
                // Mailboxes hold the newest N mails; offer more where mail is being shown.
                val showsMail = ui.filters.selectedKind == null || ui.filters.selectedKind == HubKind.MAIL
                val accountSelected = ui.filters.selectedPackage == null || ui.mail.accounts.any { it.hubPackage == ui.filters.selectedPackage }
                if (ui.mail.accounts.any { it.hasOlder && it.window < dev.example.bbdroid.data.mail.MailAccount.MAX_WINDOW } && showsMail && accountSelected) {
                    item(key = "load-older", contentType = "load-older") {
                        Text(
                            if (ui.mail.loadingOlder) "Loading older mail…" else "Load older mail",
                            color = if (ui.mail.loadingOlder) BB.Muted else BB.Accent, fontSize = 14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = !ui.mail.loadingOlder, onClick = ui.mail.onLoadOlder).padding(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Replaces the Hub's header while items are selected. */
@Composable
private fun SelectionBar(ui: HubUi) {
    val s = ui.selection
    val anyUnread = remember(ui.items, s.keys) { ui.items.any { it.unread && it.key in s.keys } }
    Row(Modifier.fillMaxWidth().background(BB.Header), verticalAlignment = Alignment.CenterVertically) {
        IconAction(BBIcons.close, "Stop selecting", tint = BB.Muted, size = 16.dp, onClick = s.onClear)
        Text(
            "${s.keys.size} selected", color = BB.Text, fontSize = 18.sp, fontWeight = FontWeight.Light, maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        ActionItem(BBIcons.done, "All", onClick = s.onSelectAll)
        if (anyUnread) ActionItem(BBIcons.markRead, "Read") { s.onSetRead(true) }
        else ActionItem(BBIcons.mail, "Unread") { s.onSetRead(false) }
        ActionItem(BBIcons.delete, "Delete", tint = BB.Danger, onClick = s.onDelete)
        Spacer(Modifier.width(4.dp))
    }
}

@Composable
private fun UndoBar(s: HubSelectionState) {
    if (s.undoCount == 0) return
    Row(
        Modifier.fillMaxWidth().background(BB.Accent.copy(alpha = 0.25f)).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(if (s.undoCount == 1) "Deleted" else "${s.undoCount} deleted", color = BB.Text, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(
            "Undo", color = BB.Accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable(onClick = s.onUndo).padding(horizontal = 14.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun AccountRail(ui: HubUi) {
    val t = LocalBBTransparency.current
    val unread = remember(ui.awakeItems) { ui.awakeItems.filter { it.unread }.groupingBy { it.packageName }.eachCount() }
    val packages = remember(ui.allItems, unread) {
        ui.allItems.groupBy { it.packageName }
            .map { (pkg, list) -> Triple(pkg, unread[pkg] ?: 0, list.maxOf { it.postedAt }) }
            .sortedByDescending { it.third }
    }
    LazyColumn(
        Modifier.width(60.dp).fillMaxHeight().background(BB.Background.copy(alpha = t.hubRailAlpha)),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            RailEntry(selected = ui.filters.selectedPackage == null, unread = unread.values.sum(), onClick = { ui.filters.onSelectPackage(null) }, label = "All") {
                BBIcon(BBIcons.hub, null, tint = if (ui.filters.selectedPackage == null) BB.Accent else BB.TextIcon, size = 24.dp)
            }
        }
        items(packages, key = { it.first }) { (pkg, pkgUnread, _) ->
            RailEntry(selected = ui.filters.selectedPackage == pkg, unread = pkgUnread, onClick = { ui.filters.onSelectPackage(pkg) }, label = appLabel(LocalContext.current, pkg)) {
                PackageIcon(pkg, 30)
            }
        }
    }
}

@Composable
private fun RailEntry(selected: Boolean, unread: Int, onClick: () -> Unit, label: String, content: @Composable () -> Unit) {
    val t = LocalBBTransparency.current
    Box(
        Modifier.size(60.dp).background(if (selected) BB.Header.copy(alpha = t.hubHeaderAlpha) else Color.Transparent).clickable(onClick = onClick)
            .semantics { contentDescription = "$label, $unread unread" },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.align(Alignment.CenterStart).width(3.dp).fillMaxHeight().background(BB.Accent))
        content()
        if (unread > 0) {
            Text(
                if (unread > 99) "99+" else unread.toString(),
                color = BB.Background, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).offset((-4).dp, 6.dp)
                    .background(BB.Accent, CircleShape).padding(horizontal = 5.dp, vertical = 1.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KindFilter(
    filters: HubFilterState,
    dividerColor: Color = BB.Divider,
    inactiveColor: Color = BB.Muted,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        @Composable fun tab(label: String, on: Boolean, click: () -> Unit) = Text(
            label, fontSize = 13.sp,
            color = if (on) BB.Accent else inactiveColor,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.clickable(onClick = click).padding(horizontal = 8.dp, vertical = 10.dp),
        )
        // BB10 Priority Hub: only people you marked.
        tab("Priority", filters.priorityOnly) {
            filters.onPriorityOnly(!filters.priorityOnly)
            if (!filters.priorityOnly) filters.onSelectKind(null)
        }
        tab("Unread", filters.unreadOnly) { filters.onUnreadOnly(!filters.unreadOnly) }
        listOf(null to "All", HubKind.MESSAGES to "Messages", HubKind.MAIL to "Mail", HubKind.OTHER to "Other").forEach { (kind, label) ->
            tab(label, !filters.priorityOnly && !filters.unreadOnly && kind == filters.selectedKind) {
                filters.onPriorityOnly(false)
                filters.onUnreadOnly(false)
                filters.onSelectKind(kind)
            }
        }
        filters.savedViews.forEach { view ->
            Text(
                view.name,
                fontSize = 13.sp,
                color = BB.Text,
                modifier = Modifier
                    .combinedClickable(
                        onClick = { filters.onApplySavedView(view) },
                        onLongClick = { filters.onDeleteSavedView(view.id) },
                    )
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
        val hasCustomFilter = filters.selectedKind != null || filters.unreadOnly || filters.query.isNotBlank() || filters.selectedPackage != null
        if (hasCustomFilter) {
            Text(
                "+ Save",
                fontSize = 12.sp,
                color = BB.Accent,
                modifier = Modifier.clickable(onClick = filters.onSaveView).padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
    }
    HorizontalDivider(color = dividerColor)
}


/** Mail waiting to go out (offline), or a waiting mail that failed for good. */
@Composable
private fun OutboxBanner(ui: HubUi) {
    if (ui.mail.outboxCount == 0) return
    val t = LocalBBTransparency.current
    Row(
        Modifier.fillMaxWidth().background(BB.Header.copy(alpha = t.hubHeaderAlpha)).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            ui.mail.outboxProblem?.let { "Not sent: $it" }
                ?: "${ui.mail.outboxCount} ${if (ui.mail.outboxCount == 1) "mail waits" else "mails wait"} in the outbox; sending when online",
            color = if (ui.mail.outboxProblem != null) BB.Text else BB.Muted, fontSize = 12.sp, lineHeight = 16.sp,
            modifier = Modifier.weight(1f),
        )
        Text("Retry", color = BB.Accent, fontSize = 13.sp, modifier = Modifier.clickable(onClick = ui.mail.onRetryOutbox).padding(10.dp))
        if (ui.mail.outboxProblem != null) {
            Text("Discard", color = BB.Muted, fontSize = 13.sp, modifier = Modifier.clickable(onClick = ui.mail.onDiscardOutbox).padding(10.dp))
        }
    }
}

/** BB10-style agenda above the messages: what's on now and next (36 h). */
@Composable
private fun AgendaStrip(ui: HubUi) {
    val context = LocalContext.current
    if (!ui.agenda.access) {
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            BBIcon(BBIcons.other, null, tint = BB.Muted, size = 14.dp)
            Text("Show your next meetings here", color = BB.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Text("Allow", color = BB.Accent, fontSize = 13.sp, modifier = Modifier.clickable(onClick = ui.agenda.onRequestAccess).padding(10.dp))
            Text("Hide", color = BB.Muted, fontSize = 13.sp, modifier = Modifier.clickable(onClick = ui.agenda.onHide).padding(10.dp))
        }
        return
    }
    if (ui.agenda.events.isEmpty()) return
    val t = LocalBBTransparency.current
    val secondaryColor = if (t.hubBgAlpha < 0.70f) Color(0xFFD2D8DC) else BB.Muted
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp).background(BB.Header.copy(alpha = t.hubHeaderAlpha), LocalBBShapes.current.tile).padding(vertical = 4.dp)) {
        Text("UPCOMING", color = BB.Accent, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(start = 12.dp, top = 4.dp, bottom = 2.dp))
        ui.agenda.events.forEach { e ->
            val now = System.currentTimeMillis()
            val time = when {
                e.allDay -> "All day"
                e.begin <= now -> "Now"
                else -> DateUtils.formatDateTime(context, e.begin, DateUtils.FORMAT_SHOW_TIME or
                    (if (DateUtils.isToday(e.begin)) 0 else DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY))
            }
            Row(
                Modifier.fillMaxWidth().clickable { ui.agenda.onOpenEvent(e) }.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(time, color = if (e.begin <= now && !e.allDay) BB.Accent else secondaryColor, fontSize = 12.sp, modifier = Modifier.width(78.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.title, color = BB.Text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (e.location.isNotBlank()) Text(e.location, color = secondaryColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * Who a Hub row is from: the contact's photo when the sender is in Contacts (BB10 showed people), else the app
 * icon. With a photo, a small app badge keeps the source visible.
 */
@Composable
internal fun SenderAvatar(item: HubItem, sizeDp: Int) {
    val context = LocalContext.current
    val photo by produceState<ImageBitmap?>(null, item.packageName, item.title, item.meta) {
        value = dev.example.bbdroid.data.people.ContactPhotos.photo(context, item)
    }
    Box(Modifier.size(sizeDp.dp)) {
        val p = photo
        if (p == null) PackageIcon(item.packageName, sizeDp)
        else {
            Image(p, null, Modifier.fillMaxSize().clip(CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Box(Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp)) { PackageIcon(item.packageName, (sizeDp * 0.45f).toInt()) }
        }
    }
}

@Composable
private fun AccessPrompt(onGrant: () -> Unit) {
    val t = LocalBBTransparency.current
    Column(
        Modifier.fillMaxWidth().padding(12.dp)
            .background(BB.Header.copy(alpha = maxOf(t.hubHeaderAlpha, 0.55f)), LocalBBShapes.current.tile)
            .padding(14.dp),
    ) {
        Text("Turn on Notification Access", color = BB.Text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            "The Hub collects your messages and notifications in one place. Android needs you to allow this. " +
                "Everything stays on this phone.",
            color = BB.Muted, fontSize = 13.sp, lineHeight = 18.sp,
        )
        Text(
            "Open settings", color = BB.Accent, fontSize = 14.sp,
            modifier = Modifier.clickable(onClick = onGrant).padding(top = 10.dp, bottom = 2.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HubRow(item: HubItem, ui: HubUi) {
    val t = LocalBBTransparency.current
    val highContrastText = t.hubHighContrastText
    val secondaryColor = if (highContrastText) Color(0xFFD2D8DC) else BB.Muted
    val titleStyle = t.hubTitleStyle
    val context = LocalContext.current
    val formattedTime = remember(item.postedAt) {
        DateUtils.formatDateTime(context, item.postedAt, DateUtils.FORMAT_SHOW_TIME)
    }
    var replying by rememberSaveable(item.key) { mutableStateOf(false) }
    var actions by rememberSaveable(item.key) { mutableStateOf(false) }
    var snoozeMenu by rememberSaveable(item.key) { mutableStateOf(false) }
    var swipeOffsetX by remember { mutableFloatStateOf(0f) }
    var swipeCrossed by remember { mutableFloatStateOf(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val swipeThresholdPx = remember(density) { with(density) { 84.dp.toPx() } }
    // The gesture below outlives recompositions: always act on the item as it is now (read or unread).
    val runSwipe by rememberUpdatedState {
        when (ui.swipeAction) {
            HubSwipeAction.OFF -> Unit
            HubSwipeAction.MARK_READ -> ui.onSetRead(item, item.unread)
            HubSwipeAction.SNOOZE -> ui.onSnooze(item, SnoozeDuration.ONE_HOUR)
            HubSwipeAction.DELETE -> ui.onDelete(item)
        }
    }
    val selecting = ui.selection.active
    val selected = item.key in ui.selection.keys
    androidx.compose.runtime.LaunchedEffect(selecting) { if (selecting) { actions = false; snoozeMenu = false; replying = false } }
    Column(Modifier.fillMaxWidth().background(if (selected) BB.Accent.copy(alpha = 0.18f) else if (actions) BB.Header.copy(alpha = t.hubHeaderAlpha) else Color.Transparent)) {
        Box(Modifier.fillMaxWidth()) {
            if (ui.swipeAction != HubSwipeAction.OFF && swipeOffsetX > 8f) {
                Box(
                    Modifier
                        .matchParentSize()
                        .background(
                            if (ui.swipeAction == HubSwipeAction.DELETE) BB.Danger.copy(alpha = 0.25f)
                            else BB.Accent.copy(alpha = 0.22f),
                        )
                        .padding(start = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        ui.swipeAction.label,
                        color = if (ui.swipeAction == HubSwipeAction.DELETE) BB.Danger else BB.Accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth()
                    .graphicsLayer { translationX = swipeOffsetX }
                    .then(
                        if (ui.swipeAction != HubSwipeAction.OFF && !selecting) {
                            Modifier.pointerInput(item.key, ui.swipeAction) {
                                detectRightDrag(
                                    onEnd = {
                                        if (swipeOffsetX >= swipeThresholdPx) runSwipe()
                                        swipeOffsetX = 0f
                                        swipeCrossed = 0f
                                    },
                                    onCancel = {
                                        swipeOffsetX = 0f
                                        swipeCrossed = 0f
                                    },
                                    onDrag = { dx ->
                                        val next = (swipeOffsetX + dx).coerceIn(0f, swipeThresholdPx * 1.4f)
                                        swipeOffsetX = next
                                        val crossed = if (next >= swipeThresholdPx) 1f else 0f
                                        if (crossed != swipeCrossed) {
                                            swipeCrossed = crossed
                                            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                        }
                                    },
                                )
                            }
                        } else {
                            Modifier
                        },
                    )
                    .combinedClickable(
                        onClick = { if (selecting) ui.selection.onToggle(item) else if (actions) { actions = false; snoozeMenu = false } else ui.onOpen(item) },
                        onLongClick = { if (selecting) ui.selection.onToggle(item) else { actions = !actions; if (!actions) snoozeMenu = false } },
                        onClickLabel = if (selecting) "Select" else "Open",
                        onLongClickLabel = "Show actions",
                    )
                // TalkBack users get the long-press actions directly in the actions menu.
                .semantics {
                    stateDescription = if (selected) "Selected" else if (item.unread) "Unread" else "Read"
                    customActions = buildList {
                        if (ui.canReply(item)) add(CustomAccessibilityAction("Reply") { replying = true; true })
                        add(CustomAccessibilityAction(if (item.unread) "Mark read" else "Mark unread") { ui.onSetRead(item, item.unread); true })
                        add(CustomAccessibilityAction(if (ui.filters.isPriority(item)) "Remove from Priority" else "Add to Priority") { ui.filters.onTogglePriority(item); true })
                        add(CustomAccessibilityAction(if (selected) "Unselect" else "Select") { ui.selection.onToggle(item); true })
                        add(CustomAccessibilityAction("Delete") { ui.onDelete(item); true })
                    }
                }
                .padding(end = 12.dp),
        ) {
            Box(Modifier.width(4.dp).height(64.dp).background(if (item.unread) BB.Accent else Color.Transparent))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.padding(top = 12.dp)) {
                if (selected) Box(Modifier.size(30.dp).background(BB.Accent, CircleShape), contentAlignment = Alignment.Center) {
                    BBIcon(BBIcons.done, null, tint = BB.Background, size = 16.dp)
                } else SenderAvatar(item, 30)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Title takes what's left after the markers; the time stays right-aligned.
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        if (ui.filters.isPriority(item)) {
                            BBIcon(BBIcons.star, "Priority", tint = BB.Accent, size = 13.dp)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            item.title, color = BB.Text, fontSize = 14.sp,
                            fontWeight = if (item.unread) FontWeight.Bold else FontWeight.Normal,
                            style = titleStyle,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                        ui.threadCounts[item.key]?.let { n -> Text("  ($n)", color = secondaryColor, fontSize = 13.sp) }
                        val hasFiles = remember(item.meta) {
                            MailAccount.isMailPackage(item.packageName) && MailMeta.decode(item.meta)?.attachments?.isNotEmpty() == true
                        }
                        if (hasFiles) { Spacer(Modifier.width(4.dp)); BBIcon(BBIcons.attach, "Has attachments", tint = secondaryColor, size = 13.dp) }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        formattedTime,
                        color = secondaryColor, fontSize = 11.sp, style = titleStyle,
                    )
                }
                Text(
                    item.text,
                    color = if (item.unread) BB.TextIcon else secondaryColor,
                    fontSize = 13.sp,
                    style = titleStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow {
                    if (ui.canReply(item) && !replying && !selecting) RowAction(BBIcons.reply, "Reply") { replying = true; actions = false }
                    if (actions) {
                        if (item.unread) RowAction(BBIcons.markRead, "Mark read") { ui.onSetRead(item, true); actions = false }
                        else RowAction(BBIcons.mail, "Mark unread") { ui.onSetRead(item, false); actions = false }
                        RowAction(BBIcons.star, if (ui.filters.isPriority(item)) "Not priority" else "Priority") { ui.filters.onTogglePriority(item); actions = false }
                        RowAction(BBIcons.other, "Snooze") { snoozeMenu = !snoozeMenu }
                        RowAction(BBIcons.done, "Select more") { actions = false; snoozeMenu = false; ui.selection.onToggle(item) }
                        RowAction(BBIcons.delete, "Delete") { actions = false; ui.onDelete(item) }
                    }
                }
                if (actions && snoozeMenu) {
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        SnoozeDuration.entries.forEach { d ->
                            Text(
                                d.label,
                                color = BB.Accent,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clickable {
                                        ui.onSnooze(item, d)
                                        snoozeMenu = false
                                        actions = false
                                    }
                                    .background(BB.Accent.copy(alpha = 0.16f), LocalBBShapes.current.control)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
        }
        if (replying) ReplyField(onSend = { text -> ui.onReply(item, text) { ok -> if (ok) replying = false } }, onCancel = { replying = false })
        HorizontalDivider(color = if (t.hubTranslucent) Color.White.copy(alpha = 0.14f) else BB.Divider)
    }
}

@Composable
private fun RowAction(icon: Int, label: String, onClick: () -> Unit) {
    Row(
        Modifier.clickable(onClick = onClick).padding(top = 8.dp, end = 18.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BBIcon(icon, null, tint = BB.Accent, size = 15.dp)
        Spacer(Modifier.width(6.dp))
        Text(label, color = BB.Accent, fontSize = 13.sp, maxLines = 1, softWrap = false)
    }
}

@Composable
internal fun ReplyField(onSend: (String) -> Unit, onCancel: (() -> Unit)?, startPadding: androidx.compose.ui.unit.Dp = 56.dp, multiline: Boolean = false) {
    var text by rememberSaveable { mutableStateOf("") }
    val send = { if (text.isNotBlank()) { onSend(text.trim()); text = "" } }
    // Opened by an explicit Reply tap (cancellable): focus it so the keyboard comes up straight away.
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    if (onCancel != null) androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(start = startPadding, end = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BBTextField(
            value = text, onValueChange = { text = it },
            placeholder = "Reply",
            keyboardOptions = if (multiline) KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Sentences)
                else KeyboardOptions(imeAction = ImeAction.Send),
            singleLine = !multiline,
            minLines = if (multiline) 4 else 1,
            keyboardActions = KeyboardActions(onSend = { send() }),
            modifier = Modifier.weight(1f).focusRequester(focus),
        )
        IconAction(BBIcons.send, "Send", tint = BB.Accent) { send() }
        if (onCancel != null) IconAction(BBIcons.close, "Cancel reply", tint = BB.Muted, size = 14.dp, onClick = onCancel)
    }
}

private val packageIconCache = android.util.LruCache<String, ImageBitmap>(128)
internal fun clearPackageIconCache(packageName: String? = null) {
    if (packageName == null) {
        packageIconCache.evictAll()
    } else {
        val prefix = "$packageName@"
        packageIconCache.snapshot().keys.forEach { key ->
            if (key.startsWith(prefix)) packageIconCache.remove(key)
        }
    }
}

@Composable
fun PackageIcon(pkg: String, sizeDp: Int) {
    if (dev.example.bbdroid.data.mail.MailAccount.isMailPackage(pkg)) {
        // Mail accounts connected directly: BB-style envelope tile instead of an app icon.
        Box(Modifier.size(sizeDp.dp).background(BB.Accent, CircleShape), contentAlignment = Alignment.Center) {
            BBIcon(BBIcons.mail, null, tint = BB.Background, size = (sizeDp * 0.55f).dp)
        }
        return
    }
    val context = LocalContext.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { sizeDp.dp.roundToPx() }
    val cacheKey = "$pkg@$px"
    var bitmap by remember(cacheKey) { mutableStateOf(packageIconCache.get(cacheKey)) }
    androidx.compose.runtime.LaunchedEffect(cacheKey) {
        if (bitmap == null) {
            bitmap = withContext(Dispatchers.IO) {
                runCatching { context.packageManager.getApplicationIcon(pkg).toBitmapSafe(px) }
                    .getOrNull()?.also { packageIconCache.put(cacheKey, it) }
            }
        }
    }
    Box(Modifier.size(sizeDp.dp)) { bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
}

private fun Drawable.toBitmapSafe(px: Int): ImageBitmap = toBitmap(px, px).asImageBitmap()

internal fun appLabel(context: Context, pkg: String): String =
    dev.example.bbdroid.data.mail.MailAccounts.get(context).forHubPackage(pkg)?.label ?: runCatching {
    context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

private fun dayHeader(time: Long, dateFmt: java.text.DateFormat): String = when {
    DateUtils.isToday(time) -> "Today"
    DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
    else -> dateFmt.format(java.util.Date(time))
}
