package dev.example.bbdroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import dev.example.bbdroid.ui.components.ActionItem
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.BBTextField
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.theme.BB

/** A new mail (or forward) being written in the Hub. [accountId] is the connected account it is sent from. */
data class ComposeDraft(
    val accountId: String,
    val to: String = "",
    val subject: String = "",
    val body: String = "",
    /** Forwarding: the original's Hub key; its attachments ([forwardedFiles]) are downloaded and sent along. */
    val forwardKey: String? = null,
    val forwardedFiles: List<String> = emptyList(),
)

/** BB10-style compose inside the Hub: From (connected account), To, Subject, message; Send or hand off to a mail app. */
@Composable
fun MailCompose(draft: ComposeDraft, ui: HubUi) {
    val accounts = ui.mailAccounts
    var from by rememberSaveable { mutableStateOf(draft.accountId) }
    var to by rememberSaveable { mutableStateOf(draft.to) }
    var subject by rememberSaveable { mutableStateOf(draft.subject) }
    var body by rememberSaveable { mutableStateOf(draft.body) }
    var sending by remember { mutableStateOf(false) }
    val current = { ComposeDraft(from, to, subject, body, draft.forwardKey, draft.forwardedFiles) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().background(BB.AppBackground).keyboardOverlapPadding()) {
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(BBIcons.close, "Discard", tint = BB.Muted, size = 16.dp, onClick = ui.onCloseCompose)
            Text(
                if (draft.forwardKey != null) "Forward" else "New email",
                color = BB.Text, fontSize = 20.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        HubMessage(ui)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp)) {
            if (accounts.size > 1) {
                ComposeLabel("From")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                    accounts.forEach { a -> ComposeChoice(a.email, selected = a.id == from) { from = a.id } }
                }
            } else accounts.firstOrNull()?.let { ComposeLabel("From  ${it.email}") }
            ComposeLabel("To")
            BBTextField(
                to, { to = it }, "name@example.com, …",
                Modifier.fillMaxWidth().focusRequester(focus),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
            )
            ComposeLabel("Subject")
            BBTextField(
                subject, { subject = it }, "Subject", Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            ComposeLabel("Message")
            BBTextField(
                body, { body = it }, "Write your message", Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                singleLine = false, minLines = 8,
            )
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
                sending = true
                ui.onSendCompose(current()) { ok -> sending = false; if (ok) ui.onCloseCompose() }
            }
            // A mailto: hand-off can't carry the forwarded attachments, so it is only offered without them.
            if (draft.forwardedFiles.isEmpty()) ActionItem(BBIcons.right, "Use mail app", mod) { ui.onComposeInApp(current()) }
        }
    }
}

@Composable
private fun ComposeLabel(text: String) = Text(text, color = BB.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))

@Composable
private fun ComposeChoice(text: String, selected: Boolean, onClick: () -> Unit) = Text(
    text, color = if (selected) BB.Accent else BB.Text, fontSize = 13.sp,
    modifier = Modifier
        .background(if (selected) BB.Accent.copy(alpha = 0.18f) else BB.Header, dev.example.bbdroid.ui.theme.LocalBBShapes.current.control)
        .clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp),
)
