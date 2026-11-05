package dev.example.bbdroid.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.example.bbdroid.data.hub.HubAction
import dev.example.bbdroid.data.hub.HubItem
import dev.example.bbdroid.data.hub.HubMessage
import dev.example.bbdroid.data.hub.HubThread
import dev.example.bbdroid.domain.HubKind
import dev.example.bbdroid.ui.components.ActionItem
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.theme.BB
import dev.example.bbdroid.ui.theme.LocalBBShapes

/**
 * BB10-style message view inside the Hub: read the full text or the conversation, reply, and use the
 * app's own actions (Archive, Delete...) without opening the app. Content is what the app shared in its
 * notification; "Open app" goes to the full message.
 */
@Composable
fun HubReader(item: HubItem, ui: HubUi) {
    val context = LocalContext.current
    val messages = remember(item.thread) { HubThread.decode(item.thread) }
    val canReply = ui.canReply(item)
    val actions = remember(item) { ui.appActions(item) }
    val mail = ui.isMail(item)
    val chat = !mail && (messages.isNotEmpty() || item.kind == HubKind.MESSAGES.name)
    // Chats keep the reply box open, like BB10 Text Messages; mail shows it after tapping Reply.
    // Messages arriving while the conversation is open are read already.
    LaunchedEffect(item.unread) { if (item.unread) ui.onSeen(item) }
    var composing by rememberSaveable(item.key) { mutableStateOf(chat) }

    Column(Modifier.fillMaxSize().background(BB.AppBackground).keyboardOverlapPadding()) {
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(BBIcons.left, "Back to Hub", tint = BB.Accent, onClick = ui.onCloseReader)
            PackageIcon(item.packageName, 28)
            Column(Modifier.weight(1f).padding(start = 12.dp, top = 10.dp, bottom = 10.dp)) {
                Text(
                    item.title, color = BB.Text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() },
                )
                Text(
                    listOf(appLabel(context, item.packageName), item.account).filter(String::isNotBlank).joinToString(" · "),
                    color = BB.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                DateUtils.formatDateTime(context, item.postedAt, DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH),
                color = BB.Muted, fontSize = 11.sp,
            )
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        HubMessage(ui)

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isNotEmpty() && !mail) Conversation(messages) else Body(item, mail) { ui.onOpenAttachment(item, it) }
        }

        if (!item.active && !mail) {
            Text(
                "This notification was dismissed, so replying and the app's actions are no longer available here. Use Open app.",
                color = BB.Muted, fontSize = 12.sp, lineHeight = 16.sp,
                modifier = Modifier.fillMaxWidth().background(BB.Header).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        if (composing && canReply) {
            ReplyField(
                onSend = { text -> ui.onReply(item, text) { ok -> if (ok && !chat) composing = false } },
                onCancel = if (chat) null else ({ composing = false }),
                startPadding = 8.dp,
                multiline = mail,
            )
        }
        HorizontalDivider(color = BB.Divider)
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            val mod = Modifier.weight(1f)
            if (canReply && !composing) ActionItem(BBIcons.reply, "Reply", mod, tint = BB.Accent) { composing = true }
            actions.take(2).forEach { a -> ActionItem(actionIcon(a), a.label, mod) { ui.onRunAction(item, a) } }
            if (mail) ActionItem(BBIcons.right, "Forward", mod) { ui.onForward(item) }
            ActionItem(BBIcons.mail, "Unread", mod) { ui.onSetRead(item, false); ui.onCloseReader() }
            ActionItem(BBIcons.delete, "Delete", mod) { ui.onCloseReader(); ui.onDelete(item) }
            if (ui.canOpenApp(item)) ActionItem(BBIcons.right, "Open app", mod) { ui.onOpenInApp(item) }
        }
    }
}

@Composable
private fun Body(item: HubItem, mail: Boolean, onAttachment: (Int) -> Unit) {
    val meta = remember(item.meta) { dev.example.bbdroid.data.mail.MailMeta.decode(item.meta) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (meta != null) {
            if (meta.subject.isNotBlank()) Text(meta.subject, color = BB.Text, fontSize = 18.sp, fontWeight = FontWeight.Light, lineHeight = 24.sp)
            Text(meta.fromAddress, color = BB.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp))
        }
        SelectionContainer {
            Text(item.body.ifBlank { item.text }, color = BB.Text, fontSize = 15.sp, lineHeight = 22.sp)
        }
        if (!meta?.attachments.isNullOrEmpty()) {
            Spacer(Modifier.padding(top = 14.dp))
            Text("ATTACHMENTS", color = BB.Accent, fontSize = 11.sp, letterSpacing = 1.sp)
            meta!!.attachments.forEachIndexed { i, name ->
                if (mail) {
                    // Tap downloads it and opens it with an app that handles the type.
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp)
                            .background(BB.Header, LocalBBShapes.current.control)
                            .clickable { onAttachment(i) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        dev.example.bbdroid.ui.components.BBIcon(BBIcons.mail, null, tint = BB.Accent, size = 16.dp)
                        Text(name, color = BB.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(start = 10.dp))
                        Text("Open", color = BB.Accent, fontSize = 13.sp)
                    }
                } else Text("• $name", color = BB.TextIcon, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (item.kind == HubKind.MAIL.name && !mail) {
            Spacer(Modifier.padding(top = 18.dp))
            Text(
                "Showing what the app included in its notification. Long messages, pictures and attachments open in the app.",
                color = BB.Muted, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }
}

@Composable
private fun Conversation(messages: List<HubMessage>) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = messages.lastIndex.coerceAtLeast(0))
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) state.animateScrollToItem(messages.lastIndex) }
    val group = messages.filterNot { it.self }.map { it.sender }.distinct().size > 1
    val shape = LocalBBShapes.current.tile
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize(), state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        itemsIndexed(messages, key = { i, m -> "${m.time}-$i" }) { i, m ->
            val newDay = i == 0 || !sameDay(messages[i - 1].time, m.time)
            if (newDay) {
                Text(
                    DateUtils.formatDateTime(context, m.time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_ALL),
                    color = BB.Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (m.self) Arrangement.End else Arrangement.Start) {
                if (m.self) Spacer(Modifier.width(48.dp))
                Column(
                    Modifier.widthIn(max = 300.dp)
                        .background(if (m.self) BB.Accent.copy(alpha = 0.22f) else BB.Header, shape)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    if (group && !m.self) Text(m.sender, color = BB.Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    SelectionContainer { Text(m.text, color = BB.Text, fontSize = 15.sp, lineHeight = 20.sp) }
                    Text(
                        DateUtils.formatDateTime(context, m.time, DateUtils.FORMAT_SHOW_TIME),
                        color = BB.Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                    )
                }
                if (!m.self) Spacer(Modifier.width(48.dp))
            }
        }
    }
}

private fun actionIcon(a: HubAction): Int = when {
    a.label.contains("delete", true) || a.label.contains("trash", true) -> BBIcons.delete
    a.removes -> BBIcons.done // archive
    a.label.contains("call", true) -> BBIcons.phone
    a.label.contains("read", true) -> BBIcons.markRead
    else -> BBIcons.other
}

private fun sameDay(a: Long, b: Long): Boolean {
    val ca = java.util.Calendar.getInstance().apply { timeInMillis = a }
    val cb = java.util.Calendar.getInstance().apply { timeInMillis = b }
    return ca.get(java.util.Calendar.YEAR) == cb.get(java.util.Calendar.YEAR) &&
        ca.get(java.util.Calendar.DAY_OF_YEAR) == cb.get(java.util.Calendar.DAY_OF_YEAR)
}
