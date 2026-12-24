package dev.example.bbdroid.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.example.bbdroid.data.mail.MailAccount
import dev.example.bbdroid.data.mail.Security
import dev.example.bbdroid.ui.components.BBIcon
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.BBTextField
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.theme.BB
import dev.example.bbdroid.ui.theme.LocalBBShapes

/** Add an IMAP/SMTP mailbox. Server settings are guessed from the address and can be edited. */
@Composable
fun MailSetupScreen(viewModel: HomeViewModel, onClose: (added: Boolean) -> Unit) {
    val busy by viewModel.hub.mailBusy.collectAsStateWithLifecycle()
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var advanced by rememberSaveable { mutableStateOf(false) }
    var edited by rememberSaveable { mutableStateOf(false) } // user changed server fields: stop guessing
    var imapHost by rememberSaveable { mutableStateOf("") }
    var imapPort by rememberSaveable { mutableStateOf("993") }
    var imapSec by rememberSaveable { mutableStateOf(Security.SSL) }
    var smtpHost by rememberSaveable { mutableStateOf("") }
    var smtpPort by rememberSaveable { mutableStateOf("465") }
    var smtpSec by rememberSaveable { mutableStateOf(Security.SSL) }
    var username by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    fun applyGuess(address: String) {
        if (edited) return
        val g = MailAccount.guess(address)
        imapHost = g.imapHost; imapPort = g.imapPort.toString(); imapSec = g.imapSecurity
        smtpHost = g.smtpHost; smtpPort = g.smtpPort.toString(); smtpSec = g.smtpSecurity
        username = address
    }

    Column(
        Modifier.fillMaxSize().background(BB.AppBackground).pointerInput(Unit) { detectTapGestures { } }
            .statusBarsPadding().navigationBarsPadding().keyboardOverlapPadding(),
    ) {
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            BBIcon(BBIcons.mail, null, tint = BB.Accent, size = 20.dp)
            Text("Add email account", color = BB.Text, fontSize = 20.sp, fontWeight = FontWeight.Light, modifier = Modifier.weight(1f).padding(start = 12.dp))
            IconAction(BBIcons.close, "Cancel", tint = BB.Muted, size = 16.dp, onClick = { onClose(false) })
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Field("Email address") {
                BBTextField(email, { email = it.trim(); applyGuess(email) }, "you@example.com", Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            }
            Field("Password") {
                BBTextField(password, { password = it }, "Password or app password", Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation())
            }
            Hint(
                if (MailAccount.needsOAuth(email)) "Outlook.com and Hotmail don't allow password sign-in for other apps. Use \"Sign in with Microsoft\" in Settings instead."
                else "Gmail, Yahoo and iCloud need an app password (made in your account's security settings), not your normal password. " +
                    "Stored encrypted on this phone only.",
            )
            Field("Your name (optional, shown to people you reply to)") { BBTextField(name, { name = it }, "Name", Modifier.fillMaxWidth()) }

            Text(
                if (advanced) "Hide server settings" else "Server settings…", color = BB.Accent, fontSize = 14.sp,
                modifier = Modifier.clickable { advanced = !advanced }.padding(vertical = 12.dp),
            )
            if (advanced) {
                Field("Incoming (IMAP) server") { BBTextField(imapHost, { imapHost = it.trim(); edited = true }, "imap.example.com", Modifier.fillMaxWidth()) }
                PortAndSecurity(imapPort, { imapPort = it; edited = true }, imapSec) { imapSec = it; edited = true }
                Field("Outgoing (SMTP) server") { BBTextField(smtpHost, { smtpHost = it.trim(); edited = true }, "smtp.example.com", Modifier.fillMaxWidth()) }
                PortAndSecurity(smtpPort, { smtpPort = it; edited = true }, smtpSec) { smtpSec = it; edited = true }
                Field("User name") { BBTextField(username, { username = it.trim(); edited = true }, "Usually your email address", Modifier.fillMaxWidth()) }
                if (imapSec == Security.NONE || smtpSec == Security.NONE) Hint("Without encryption your password is sent in plain text. Use only on a network you trust (e.g. a test server).")
            }

            error?.let { Text(it, color = BB.Danger, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(vertical = 10.dp)) }
            Spacer(Modifier.height(8.dp))
            val validPorts = imapPort.toIntOrNull() in 1..65535 && smtpPort.toIntOrNull() in 1..65535
            val ready = !busy && "@" in email && password.isNotEmpty() && imapHost.isNotBlank() && validPorts && !MailAccount.needsOAuth(email)
            Text(
                if (busy) "Signing in…" else "Sign in",
                color = if (ready) BB.Background else BB.Muted, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth()
                    .background(if (ready) BB.Accent else BB.Header, LocalBBShapes.current.control)
                    .clickable(enabled = ready) {
                        error = null
                        val account = MailAccount.guess(email).copy(
                            name = name.trim(),
                            imapHost = imapHost, imapPort = (imapPort.toIntOrNull() ?: 993).coerceIn(1, 65535), imapSecurity = imapSec,
                            smtpHost = smtpHost, smtpPort = (smtpPort.toIntOrNull() ?: 465).coerceIn(1, 65535), smtpSecurity = smtpSec,
                            username = username.ifBlank { email },
                        )
                        viewModel.hub.addImapAccount(account, password) { err -> if (err == null) onClose(true) else { error = err; advanced = true } }
                    }
                    .padding(vertical = 14.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Text(label, color = BB.Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
    content()
}

@Composable
private fun Hint(text: String) = Text(text, color = BB.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun PortAndSecurity(port: String, onPort: (String) -> Unit, security: Security, onSecurity: (Security) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        BBTextField(port, { v -> onPort(v.filter(Char::isDigit).take(5)) }, "Port", Modifier.width(90.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        Spacer(Modifier.width(8.dp))
        Security.entries.forEach { s ->
            Choice(when (s) { Security.SSL -> "SSL/TLS"; Security.STARTTLS -> "STARTTLS"; Security.NONE -> "None" }, s == security) { onSecurity(s) }
        }
    }
}
