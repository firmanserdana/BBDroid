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
import dev.example.bbdroid.ui.theme.LocalBBTransparency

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
    val actions = remember(item) { ui.reader.appActions(item) }
    val mail = ui.reader.isMail(item)
    val chat = !mail && (messages.isNotEmpty() || item.kind == HubKind.MESSAGES.name)
    // Chats keep the reply box open, like BB10 Text Messages; mail shows it after tapping Reply.
    // Messages arriving while the conversation is open are read already.
    LaunchedEffect(item.unread) { if (item.unread) ui.reader.onSeen(item) }
    var composing by rememberSaveable(item.key) { mutableStateOf(chat) }
    val t = LocalBBTransparency.current

    Column(Modifier.fillMaxSize().background(BB.AppBackground.copy(alpha = t.hubBgAlpha)).keyboardOverlapPadding()) {
        Row(Modifier.fillMaxWidth().background(BB.Header.copy(alpha = t.hubHeaderAlpha)).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(BBIcons.left, "Back to Hub", tint = BB.Accent, onClick = ui.reader.onCloseReader)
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
            when {
                messages.isNotEmpty() && !mail -> Conversation(messages)
                mail -> MailThread(item, ui)
                else -> Body(item, mail) { ui.reader.onOpenAttachment(item, it) }
            }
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
        // BB10 action bar: the main actions, the rest behind More.
        data class Act(val icon: Int, val label: String, val accent: Boolean = false, val run: () -> Unit)
        val all = buildList {
            if (canReply && !composing) add(Act(BBIcons.reply, "Reply", accent = true) { composing = true })
            if (mail && ui.reader.canReplyAll(item)) add(Act(BBIcons.reply, "Reply all") { ui.reader.onReplyAll(item) })
            if (mail) add(Act(BBIcons.right, "Forward") { ui.reader.onForward(item) })
            actions.take(2).forEach { a -> add(Act(actionIcon(a), a.label) { ui.reader.onRunAction(item, a) }) }
            add(Act(BBIcons.mail, "Unread") { ui.onSetRead(item, false); ui.reader.onCloseReader() })
            add(Act(BBIcons.star, if (ui.filters.isPriority(item)) "Not priority" else "Priority") { ui.filters.onTogglePriority(item) })
            add(Act(BBIcons.delete, "Delete") { ui.reader.onCloseReader(); ui.onDelete(item) })
            if (ui.reader.canOpenApp(item)) add(Act(BBIcons.right, "Open app") { ui.reader.onOpenInApp(item) })
        }
        val main = if (all.size <= 5) all else all.take(4)
        val more = all.drop(main.size)
        var showMore by remember(item.key) { mutableStateOf(false) }
        if (showMore && more.isNotEmpty()) {
            HorizontalDivider(color = BB.Divider)
            Column(Modifier.fillMaxWidth().background(BB.Header)) {
                more.forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().clickable { showMore = false; a.run() }.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        dev.example.bbdroid.ui.components.BBIcon(a.icon, null, tint = BB.Text, size = 18.dp)
                        Text(a.label, color = BB.Text, fontSize = 15.sp, modifier = Modifier.padding(start = 16.dp))
                    }
                }
            }
        }
        HorizontalDivider(color = BB.Divider)
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            val mod = Modifier.weight(1f)
            main.forEach { a -> ActionItem(a.icon, a.label, mod, tint = if (a.accent) BB.Accent else BB.Text) { a.run() } }
            if (more.isNotEmpty()) ActionItem(BBIcons.overflow, "More", mod, tint = if (showMore) BB.Accent else BB.Text) { showMore = !showMore }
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
        val attachments = meta?.attachments.orEmpty()
        if (attachments.isNotEmpty()) {
            Spacer(Modifier.padding(top = 14.dp))
            Text("ATTACHMENTS", color = BB.Accent, fontSize = 11.sp, letterSpacing = 1.sp)
            attachments.forEachIndexed { i, name ->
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

/**
 * A mail and the rest of its conversation (oldest first). Earlier mails are collapsed to sender and first line;
 * tap to expand. The opened mail is expanded and shows its formatted (HTML) version when it has one.
 */
@Composable
private fun MailThread(item: HubItem, ui: HubUi) {
    val thread = ui.reader.conversation.ifEmpty { listOf(item) }
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        val meta = remember(item.meta) { dev.example.bbdroid.data.mail.MailMeta.decode(item.meta) }
        if (meta != null && meta.subject.isNotBlank()) {
            Text(
                meta.subject, color = BB.Text, fontSize = 18.sp, fontWeight = FontWeight.Light, lineHeight = 24.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
            )
        }
        if (thread.size > 1) Text("${thread.size} mails", color = BB.Muted, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, top = 2.dp))
        thread.forEach { m ->
            var open by rememberSaveable(m.key) { mutableStateOf(m.key == item.key) }
            val mMeta = remember(m.meta) { dev.example.bbdroid.data.mail.MailMeta.decode(m.meta) }
            HorizontalDivider(color = BB.Divider, modifier = Modifier.padding(top = 10.dp))
            Row(
                Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SenderAvatar(m, 28)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(m.title, color = BB.Text, fontSize = 14.sp, fontWeight = if (m.unread) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                    Text(
                        if (open) listOfNotNull(mMeta?.fromAddress, mMeta?.to?.takeIf { it.isNotEmpty() }?.let { "to " + it.joinToString() },
                            mMeta?.cc?.takeIf { it.isNotEmpty() }?.let { "cc " + it.joinToString() }).joinToString(" · ")
                        else m.body.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() && !it.startsWith(">") }.orEmpty(),
                        color = BB.Muted, fontSize = 12.sp, maxLines = if (open) 3 else 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    DateUtils.formatDateTime(context, m.postedAt, DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH),
                    color = BB.Muted, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp),
                )
            }
            if (open) MailBody(m, mMeta, ui)
        }
        Spacer(Modifier.padding(bottom = 16.dp))
    }
}

/** One mail's content: formatted HTML (remote images off until asked) or plain text, then attachments. */
@Composable
private fun MailBody(item: HubItem, meta: dev.example.bbdroid.data.mail.MailMeta?, ui: HubUi) {
    var html by remember(item.key) { mutableStateOf<String?>(null) }
    var plain by rememberSaveable(item.key) { mutableStateOf(false) }
    var images by rememberSaveable(item.key) { mutableStateOf(false) }
    if (meta?.hasHtml == true) LaunchedEffect(item.key) { html = ui.reader.loadHtml(item) }
    val h = html
    if (h != null && !plain) {
        val remote = remember(h) { Regex("(?i)<img[^>]+src\\s*=\\s*[\"']?https?:").containsMatchIn(h) || Regex("(?i)url\\(\\s*['\"]?https?:").containsMatchIn(h) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
            if (remote && !images) Text("Show images", color = BB.Accent, fontSize = 12.sp, modifier = Modifier.clickable { images = true }.padding(6.dp))
            Text("Plain text", color = BB.Accent, fontSize = 12.sp, modifier = Modifier.clickable { plain = true }.padding(6.dp))
        }
        MailHtmlView(h, images, ui.reader.onOpenLink, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
    } else {
        if (h != null) Text("Formatted", color = BB.Accent, fontSize = 12.sp,
            modifier = Modifier.padding(start = 16.dp).clickable { plain = false }.padding(6.dp))
        SelectionContainer {
            Text(item.body.ifBlank { item.text }, color = BB.Text, fontSize = 15.sp, lineHeight = 22.sp, modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
    val attachments = meta?.attachments.orEmpty()
    if (attachments.isNotEmpty()) {
        Text("ATTACHMENTS", color = BB.Accent, fontSize = 11.sp, letterSpacing = 1.sp, modifier = Modifier.padding(start = 16.dp, top = 14.dp))
        attachments.forEachIndexed { i, name ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 6.dp)
                    .background(BB.Header, LocalBBShapes.current.control)
                    .clickable { ui.reader.onOpenAttachment(item, i) }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dev.example.bbdroid.ui.components.BBIcon(BBIcons.attach, null, tint = BB.Accent, size = 16.dp)
                Text(name, color = BB.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 10.dp))
                Text("Open", color = BB.Accent, fontSize = 13.sp)
            }
        }
    }
}

/**
 * Mail HTML in a locked-down WebView: no JavaScript, no file or content access, and no network unless [images]
 * (blocks tracking pixels and remote CSS). Links open in the browser. Shown on white, as most mail is designed.
 */
@Composable
private fun MailHtmlView(html: String, images: Boolean, onLink: (String) -> Unit, modifier: Modifier) {
    val link by androidx.compose.runtime.rememberUpdatedState(onLink)
    // Read on WebView's network thread, so not a view property.
    val allowRemote = remember { java.util.concurrent.atomic.AtomicBoolean(false) }
    androidx.compose.ui.viewinterop.AndroidView(
        modifier = modifier.background(androidx.compose.ui.graphics.Color.White, LocalBBShapes.current.control),
        factory = { ctx ->
            android.webkit.WebView(ctx).apply {
                settings.javaScriptEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                setBackgroundColor(android.graphics.Color.WHITE)
                isVerticalScrollBarEnabled = false
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: android.webkit.WebView, request: android.webkit.WebResourceRequest): Boolean {
                        if (!request.hasGesture()) return true // block meta-refresh / automatic redirects on open
                        link(request.url.toString()); return true
                    }
                    override fun shouldInterceptRequest(view: android.webkit.WebView, request: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
                        // Nothing leaves the phone until the user asks for images, and only web/data/about schemes are allowed.
                        val scheme = request.url.scheme.orEmpty().lowercase()
                        val blockedScheme = scheme !in setOf("http", "https", "data", "about")
                        return if (blockedScheme || (!allowRemote.get() && (scheme == "http" || scheme == "https")))
                            android.webkit.WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                        else null
                    }
                }
            }
        },
        update = { web ->
            val key = "${html.hashCode()}-$images"
            if (web.getTag(R_TAG_KEY) != key) {
                allowRemote.set(images)
                web.settings.blockNetworkImage = !images
                web.settings.blockNetworkLoads = !images
                web.setTag(R_TAG_KEY, key)
                web.loadDataWithBaseURL(null, mobileHtml(html), "text/html", "utf-8", null)
            }
        },
        onRelease = { web -> web.stopLoading(); web.destroy() },
    )
}

private val R_TAG_KEY = dev.example.bbdroid.R.id.mail_html_state

/**
 * Most mail HTML has no viewport tag and would be laid out 980 px wide and shrunk. Adds a phone viewport (unless the
 * mail has its own) and keeps images and long words inside the screen; fixed-width newsletters still fit via overview mode.
 */
internal fun mobileHtml(html: String): String {
    val head = "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">" +
        "<style>body{margin:8px;word-wrap:break-word;overflow-wrap:anywhere}img{max-width:100%;height:auto}" +
        "pre{white-space:pre-wrap}</style>"
    if (Regex("(?i)<meta[^>]+name\\s*=\\s*[\"']?viewport").containsMatchIn(html)) return html
    val at = Regex("(?i)<head[^>]*>").find(html)
    return when {
        at != null -> html.substring(0, at.range.last + 1) + head + html.substring(at.range.last + 1)
        else -> head + html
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
