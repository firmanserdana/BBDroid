package dev.example.bbdroid.ui

import dev.example.bbdroid.ui.theme.LocalBBShapes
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.domain.HubKind
import dev.example.bbdroid.ui.theme.BB
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** State + callbacks the Hub needs; keeps the composable signature small. */
class HubUi(
    val items: List<HubItem>,         // filtered list
    val allItems: List<HubItem>,      // for the account rail
    val access: Boolean,
    val selectedPackage: String?,
    val selectedKind: HubKind?,
    val canReply: (HubItem) -> Boolean,
    val onSelectPackage: (String?) -> Unit,
    val onSelectKind: (HubKind?) -> Unit,
    val onOpen: (HubItem) -> Unit,
    val onSetRead: (HubItem, Boolean) -> Unit,
    val onDelete: (HubItem) -> Unit,
    val onMarkAllRead: () -> Unit,
    val onReply: (HubItem, String, (Boolean) -> Unit) -> Unit,
    val onGrantAccess: () -> Unit,
    // In-Hub reader (BB10: open a message without leaving the Hub)
    val reading: HubItem? = null,
    val appActions: (HubItem) -> List<dev.example.bbdroid.data.hub.HubAction> = { emptyList() },
    val onRunAction: (HubItem, dev.example.bbdroid.data.hub.HubAction) -> Unit = { _, _ -> },
    val onOpenInApp: (HubItem) -> Unit = {},
    val onCloseReader: () -> Unit = {},
    val onSeen: (HubItem) -> Unit = {},
    val canOpenApp: (HubItem) -> Boolean = { true },
    val isMail: (HubItem) -> Boolean = { false },
    val message: String? = null,
    val onDismissMessage: () -> Unit = {},
    // Mail accounts connected to the Hub
    val mailAccounts: List<dev.example.bbdroid.data.mail.MailAccount> = emptyList(),
    val onOpenAttachment: (HubItem, Int) -> Unit = { _, _ -> },
    val compose: ComposeDraft? = null,
    val onCompose: (ComposeDraft) -> Unit = {},
    val onForward: (HubItem) -> Unit = {},
    val onSendCompose: (ComposeDraft, (Boolean) -> Unit) -> Unit = { _, _ -> },
    val onComposeInApp: (ComposeDraft) -> Unit = {},
    val onCloseCompose: () -> Unit = {},
    val onLoadOlder: () -> Unit = {},
    val loadingOlder: Boolean = false,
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
    ui.compose?.let { MailCompose(it, ui); return }
    ui.reading?.let { HubReader(it, ui); return }
    Row(Modifier.fillMaxSize().background(BB.AppBackground).keyboardOverlapPadding()) {
        AccountRail(ui)
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(Modifier.fillMaxWidth().background(BB.Header).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    ui.selectedPackage?.let { appLabel(LocalContext.current, it) } ?: "Hub",
                    color = BB.Text, fontSize = 22.sp, fontWeight = FontWeight.Light,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (ui.mailAccounts.isNotEmpty()) {
                    // Write from the selected account, else the first one.
                    val from = ui.mailAccounts.firstOrNull { it.hubPackage == ui.selectedPackage } ?: ui.mailAccounts.first()
                    ActionItem(BBIcons.add, "Compose", onClick = { ui.onCompose(ComposeDraft(from.id)) })
                }
                ActionItem(BBIcons.done, "All read", tint = BB.Accent, onClick = ui.onMarkAllRead)
                Spacer(Modifier.width(4.dp))
            }
            HorizontalDivider(color = BB.Accent, thickness = 2.dp)
            HubMessage(ui)
            KindFilter(ui.selectedKind, ui.onSelectKind)
            if (!ui.access) AccessPrompt(ui.onGrantAccess)
            if (ui.items.isEmpty()) {
                Text(
                    if (ui.access) "Nothing here yet. New messages and notifications will collect here." else "",
                    color = BB.Muted, fontSize = 13.sp, modifier = Modifier.padding(16.dp),
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                var lastHeader: String? = null
                ui.items.forEach { item ->
                    val header = dayHeader(item.postedAt)
                    if (header != lastHeader) {
                        lastHeader = header
                        item(key = "h$header") {
                            Text(header, color = BB.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp))
                        }
                    }
                    item(key = item.key) { HubRow(item, ui) }
                }
                // Mailboxes hold the newest N mails; offer more where mail is being shown.
                val showsMail = ui.selectedKind == null || ui.selectedKind == HubKind.MAIL
                val accountSelected = ui.selectedPackage == null || ui.mailAccounts.any { it.hubPackage == ui.selectedPackage }
                if (ui.mailAccounts.any { it.hasOlder && it.window < dev.example.bbdroid.data.mail.MailAccount.MAX_WINDOW } && showsMail && accountSelected) {
                    item(key = "load-older") {
                        Text(
                            if (ui.loadingOlder) "Loading older mail…" else "Load older mail",
                            color = if (ui.loadingOlder) BB.Muted else BB.Accent, fontSize = 14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = !ui.loadingOlder, onClick = ui.onLoadOlder).padding(18.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountRail(ui: HubUi) {
    val packages = remember(ui.allItems) {
        ui.allItems.groupBy { it.packageName }
            .map { (pkg, list) -> Triple(pkg, list.count { it.unread }, list.maxOf { it.postedAt }) }
            .sortedByDescending { it.third }
    }
    LazyColumn(Modifier.width(60.dp).fillMaxHeight().background(BB.Background), horizontalAlignment = Alignment.CenterHorizontally) {
        item {
            RailEntry(selected = ui.selectedPackage == null, unread = ui.allItems.count { it.unread }, onClick = { ui.onSelectPackage(null) }, label = "All") {
                BBIcon(BBIcons.hub, null, tint = if (ui.selectedPackage == null) BB.Accent else BB.TextIcon, size = 24.dp)
            }
        }
        items(packages, key = { it.first }) { (pkg, unread, _) ->
            RailEntry(selected = ui.selectedPackage == pkg, unread = unread, onClick = { ui.onSelectPackage(pkg) }, label = appLabel(LocalContext.current, pkg)) {
                PackageIcon(pkg, 30)
            }
        }
    }
}

@Composable
private fun RailEntry(selected: Boolean, unread: Int, onClick: () -> Unit, label: String, content: @Composable () -> Unit) {
    Box(
        Modifier.size(60.dp).background(if (selected) BB.Header else BB.Background).clickable(onClick = onClick)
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

@Composable
private fun KindFilter(selected: HubKind?, onSelect: (HubKind?) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(null to "All", HubKind.MESSAGES to "Messages", HubKind.MAIL to "Mail", HubKind.OTHER to "Other").forEach { (kind, label) ->
            Text(
                label, fontSize = 13.sp,
                color = if (kind == selected) BB.Accent else BB.Muted,
                fontWeight = if (kind == selected) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier.clickable { onSelect(kind) }.padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
    }
    HorizontalDivider(color = BB.Divider)
}

@Composable
private fun AccessPrompt(onGrant: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(12.dp).background(BB.panelBrush, LocalBBShapes.current.tile).padding(14.dp)) {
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
    var replying by rememberSaveable(item.key) { mutableStateOf(false) }
    var actions by rememberSaveable(item.key) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().background(if (actions) BB.Header else BB.AppBackground)) {
        Row(
            Modifier.fillMaxWidth()
                .combinedClickable(
                    onClick = { if (actions) actions = false else ui.onOpen(item) },
                    onLongClick = { actions = !actions },
                    onClickLabel = "Open",
                    onLongClickLabel = "Show actions",
                )
                // TalkBack users get the long-press actions directly in the actions menu.
                .semantics {
                    stateDescription = if (item.unread) "Unread" else "Read"
                    customActions = buildList {
                        if (ui.canReply(item)) add(CustomAccessibilityAction("Reply") { replying = true; true })
                        add(CustomAccessibilityAction(if (item.unread) "Mark read" else "Mark unread") { ui.onSetRead(item, item.unread); true })
                        add(CustomAccessibilityAction("Delete") { ui.onDelete(item); true })
                    }
                }
                .padding(end = 12.dp),
        ) {
            Box(Modifier.width(4.dp).height(64.dp).background(if (item.unread) BB.Accent else BB.AppBackground))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.padding(top = 12.dp)) { PackageIcon(item.packageName, 30) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        item.title, color = BB.Text, fontSize = 14.sp,
                        fontWeight = if (item.unread) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                    )
                    Text(
                        DateUtils.formatDateTime(LocalContext.current, item.postedAt, DateUtils.FORMAT_SHOW_TIME),
                        color = BB.Muted, fontSize = 11.sp,
                    )
                }
                Text(item.text, color = if (item.unread) BB.TextIcon else BB.Muted, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row {
                    if (ui.canReply(item) && !replying) RowAction(BBIcons.reply, "Reply") { replying = true; actions = false }
                    if (actions) {
                        if (item.unread) RowAction(BBIcons.markRead, "Mark read") { ui.onSetRead(item, true); actions = false }
                        else RowAction(BBIcons.mail, "Mark unread") { ui.onSetRead(item, false); actions = false }
                        RowAction(BBIcons.delete, "Delete") { ui.onDelete(item) }
                    }
                }
            }
        }
        if (replying) ReplyField(onSend = { text -> ui.onReply(item, text) { ok -> if (ok) replying = false } }, onCancel = { replying = false })
        HorizontalDivider(color = BB.Divider)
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
        Text(label, color = BB.Accent, fontSize = 13.sp)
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
    val px = (sizeDp * context.resources.displayMetrics.density).toInt()
    val bitmap by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmapSafe(px) }.getOrNull()
        }
    }
    Box(Modifier.size(sizeDp.dp)) { bitmap?.let { Image(it, contentDescription = null, modifier = Modifier.fillMaxSize()) } }
}

private fun Drawable.toBitmapSafe(px: Int): ImageBitmap = toBitmap(px, px).asImageBitmap()

internal fun appLabel(context: Context, pkg: String): String =
    dev.example.bbdroid.data.mail.MailAccounts.get(context).forHubPackage(pkg)?.label ?: runCatching {
    context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

private fun dayHeader(time: Long): String = when {
    DateUtils.isToday(time) -> "Today"
    DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
    else -> java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(time))
}
