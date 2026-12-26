package dev.example.bbdroid.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.example.bbdroid.data.mail.DraftFile
import dev.example.bbdroid.ui.components.ActionItem
import dev.example.bbdroid.ui.components.BBIcon
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.BBTextField
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.theme.BB

/**
 * A mail being written in the Hub: new, reply-all or forward. [accountId] is the connected account it is sent from.
 * Kept as a draft (saved on the device) until sent or discarded.
 */
data class ComposeDraft(
    val accountId: String,
    val to: String = "",
    val subject: String = "",
    val body: String = "",
    /** Forwarding: the original's Hub key; its attachments ([forwardedFiles]) are downloaded and sent along. */
    val forwardKey: String? = null,
    val forwardedFiles: List<String> = emptyList(),
    val cc: String = "",
    val bcc: String = "",
    /** Replying: threading headers of the original. */
    val inReplyTo: String? = null,
    val references: String? = null,
    val threadId: String? = null,
    /** Files picked on the phone. */
    val attached: List<DraftFile> = emptyList(),
) {
    val title get() = when {
        forwardKey != null -> "Forward"
        inReplyTo != null -> "Reply all"
        else -> "New email"
    }
    val isEmpty get() = to.isBlank() && cc.isBlank() && bcc.isBlank() && body.isBlank() && subject.isBlank() && attached.isEmpty()

    fun encode(): String = org.json.JSONObject().put("acct", accountId).put("to", to).put("subject", subject).put("body", body)
        .put("fwd", forwardKey ?: "").put("files", org.json.JSONArray(forwardedFiles)).put("cc", cc).put("bcc", bcc)
        .put("irt", inReplyTo ?: "").put("refs", references ?: "").put("thread", threadId ?: "")
        .put("attached", org.json.JSONArray(attached.map { org.json.JSONObject().put("path", it.path).put("name", it.name).put("mime", it.mimeType).put("size", it.size) }))
        .toString()

    companion object {
        fun decode(json: String?): ComposeDraft? = if (json.isNullOrBlank()) null else runCatching {
            val o = org.json.JSONObject(json)
            val files = o.optJSONArray("files")
            val attached = o.optJSONArray("attached")
            ComposeDraft(
                o.getString("acct"), o.optString("to"), o.optString("subject"), o.optString("body"),
                o.optString("fwd").ifBlank { null }, if (files == null) emptyList() else (0 until files.length()).map { files.getString(it) },
                o.optString("cc"), o.optString("bcc"),
                o.optString("irt").ifBlank { null }, o.optString("refs").ifBlank { null }, o.optString("thread").ifBlank { null },
                if (attached == null) emptyList() else (0 until attached.length()).map { attached.getJSONObject(it) }
                    .map { DraftFile(it.getString("path"), it.getString("name"), it.getString("mime"), it.optLong("size")) },
            )
        }.getOrNull()
    }
}

/**
 * BB10-style compose inside the Hub: From (connected account), To, Cc/Bcc, Subject, message. Send, or hand off to a
 * mail app. Everything typed is kept as a draft: Back or Home keeps it, Discard throws it away.
 */
@Composable
fun MailCompose(draft: ComposeDraft, ui: HubUi) {
    val accounts = ui.mail.accounts
    var from by rememberSaveable { mutableStateOf(draft.accountId) }
    var to by rememberSaveable { mutableStateOf(draft.to) }
    var cc by rememberSaveable { mutableStateOf(draft.cc) }
    var bcc by rememberSaveable { mutableStateOf(draft.bcc) }
    var showCc by rememberSaveable { mutableStateOf(draft.cc.isNotBlank() || draft.bcc.isNotBlank()) }
    var subject by rememberSaveable { mutableStateOf(draft.subject) }
    var body by rememberSaveable { mutableStateOf(draft.body) }
    val sending = ui.mail.composeSending
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) ui.mail.onAttach(it) }
    val current = { draft.copy(accountId = from, to = to, cc = cc, bcc = bcc, subject = subject, body = body) }
    // Autosave (the ViewModel debounces the writes).
    LaunchedEffect(from, to, cc, bcc, subject, body) { ui.mail.onDraftChange(current()) }
    // Start where typing is needed: To for a new mail, else the message (reply all, forward with To filled).
    val focus = remember { FocusRequester() }
    val bodyFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { if (draft.to.isBlank()) focus.requestFocus() else bodyFocus.requestFocus() } }

    Column(Modifier.fillMaxSize().background(BB.AppBackground).keyboardOverlapPadding()) {
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(BBIcons.left, "Close, keep draft", tint = BB.Accent, onClick = ui.mail.onCloseCompose)
            Text(
                draft.title, color = BB.Text, fontSize = 20.sp, fontWeight = FontWeight.Light,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        HubMessage(ui)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (accounts.size > 1) {
                ComposeLabel("From")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 8.dp).horizontalScroll(rememberScrollState()),
                ) {
                    accounts.forEach { a -> ComposeChoice(a.email, selected = a.id == from) { from = a.id } }
                }
            } else accounts.firstOrNull()?.let { ComposeLabel("From  ${it.email}") }
            Row(verticalAlignment = Alignment.Bottom) {
                ComposeLabel("To", Modifier.weight(1f))
                if (!showCc) Text(
                    "Cc/Bcc", color = BB.Accent, fontSize = 12.sp,
                    modifier = Modifier.clickable { showCc = true }.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
            val email = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next)
            BBTextField(to, { to = it }, "name@example.com, …", Modifier.fillMaxWidth().focusRequester(focus), keyboardOptions = email)
            if (showCc) {
                ComposeLabel("Cc")
                BBTextField(cc, { cc = it }, "Copy to", Modifier.fillMaxWidth(), keyboardOptions = email)
                ComposeLabel("Bcc")
                BBTextField(bcc, { bcc = it }, "Hidden copy to", Modifier.fillMaxWidth(), keyboardOptions = email)
            }
            ComposeLabel("Subject")
            BBTextField(
                subject, { subject = it }, "Subject", Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            ComposeLabel("Message")
            BBTextField(
                body, { body = it }, "Write your message", Modifier.fillMaxWidth().focusRequester(bodyFocus),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = false, minLines = 8,
            )
            if (accounts.firstOrNull { it.id == from }?.signature?.isNotBlank() == true) {
                Text("Your signature is added when you send.", color = BB.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
            }
            ui.mail.attached.forEach { file ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    BBIcon(BBIcons.attach, null, tint = BB.Accent, size = 16.dp)
                    Text(
                        "${file.name}  (${android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, file.size)})",
                        color = BB.Text, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.MiddleEllipsis,
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                    )
                    IconAction(BBIcons.close, "Remove ${file.name}", tint = BB.Muted, size = 14.dp) { if (!sending) ui.mail.onDetach(file) }
                }
            }
            if (draft.forwardedFiles.isNotEmpty()) {
                Text(
                    "Attached: ${draft.forwardedFiles.joinToString()}",
                    color = BB.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        HorizontalDivider(color = BB.Divider)
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            val mod = Modifier.weight(1f)
            ActionItem(BBIcons.send, if (sending) "Sending…" else "Send", mod, tint = if (sending) BB.Muted else BB.Accent) {
                if (sending) return@ActionItem
                ui.mail.onSendCompose(current()) { }
            }
            ActionItem(BBIcons.attach, "Attach", mod, tint = if (sending) BB.Muted else BB.Text) { if (!sending) runCatching { picker.launch(arrayOf("*/*")) } }
            // A mailto: hand-off can't carry attachments, so it is only offered without them.
            if (draft.forwardedFiles.isEmpty() && ui.mail.attached.isEmpty()) {
                ActionItem(BBIcons.right, "Use mail app", mod, tint = if (sending) BB.Muted else BB.Text) {
                    if (!sending) ui.mail.onComposeInApp(current())
                }
            }
            ActionItem(BBIcons.delete, "Discard", mod, tint = if (sending) BB.Muted else BB.Text) {
                if (!sending) ui.mail.onDiscardCompose()
            }
        }
    }
}

@Composable
private fun ComposeLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, color = BB.Muted, fontSize = 12.sp, modifier = modifier.padding(top = 10.dp, bottom = 4.dp))

@Composable
private fun ComposeChoice(text: String, selected: Boolean, onClick: () -> Unit) = Text(
    text, color = if (selected) BB.Accent else BB.Text, fontSize = 13.sp,
    modifier = Modifier
        .background(if (selected) BB.Accent.copy(alpha = 0.18f) else BB.Header, dev.example.bbdroid.ui.theme.LocalBBShapes.current.control)
        .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
)
