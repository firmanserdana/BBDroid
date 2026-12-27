package dev.example.bbdroid.ui

import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import dev.example.bbdroid.ui.components.BBSlider
import dev.example.bbdroid.ui.theme.BBShapes
import android.app.role.RoleManager
import android.content.Intent
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.example.bbdroid.BuildConfig
import dev.example.bbdroid.data.hub.HubSettings
import dev.example.bbdroid.ui.components.BBIcon
import dev.example.bbdroid.ui.components.BBIcons
import dev.example.bbdroid.ui.components.IconAction
import dev.example.bbdroid.ui.theme.BB
import dev.example.bbdroid.data.mail.GmailAuth
import dev.example.bbdroid.data.mail.MailAccount
import dev.example.bbdroid.data.mail.MailException
import dev.example.bbdroid.data.mail.MailType
import dev.example.bbdroid.data.mail.gmailError
import androidx.activity.result.IntentSenderRequest
import kotlinx.coroutines.launch

/** BBDroid settings: home role, look, Hub, permissions, layout backup, about/credits. Opened from Edit Frames. */
@Composable
fun SettingsScreen(viewModel: HomeViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val monoIcons by viewModel.monoIcons.collectAsStateWithLifecycle()
    val customIconKeys by viewModel.customIconKeys.collectAsStateWithLifecycle()
    val wallpaper by viewModel.wallpaper.collectAsStateWithLifecycle()
    val launcherTransparency by viewModel.launcherTransparency.collectAsStateWithLifecycle()
    val framesTransparency by viewModel.framesTransparency.collectAsStateWithLifecycle()
    val hubTransparency by viewModel.hubTransparency.collectAsStateWithLifecycle()
    val currentTransparency = remember(wallpaper, launcherTransparency, framesTransparency, hubTransparency) {
        dev.example.bbdroid.ui.theme.BBTransparency(wallpaper, launcherTransparency, framesTransparency, hubTransparency)
    }
    val cornerRadius by viewModel.cornerRadius.collectAsStateWithLifecycle()
    val shadows by viewModel.shadows.collectAsStateWithLifecycle()
    val swipeUpToApps by viewModel.swipeUpToApps.collectAsStateWithLifecycle()
    val systemPeek by viewModel.systemPeek.collectAsStateWithLifecycle()
    val accentId by viewModel.accentId.collectAsStateWithLifecycle()
    val blurRadius by viewModel.blurRadius.collectAsStateWithLifecycle()
    val gridDensity by viewModel.gridDensity.collectAsStateWithLifecycle()
    val appSortMode by viewModel.appSortMode.collectAsStateWithLifecycle()
    val qsTiles by viewModel.qsTiles.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val checkingUpdate by viewModel.checkingUpdate.collectAsStateWithLifecycle()
    val hiddenApps by viewModel.hiddenApps.collectAsStateWithLifecycle()
    val allApps by viewModel.apps.collectAsStateWithLifecycle()
    val hub = viewModel.hub
    val readInHub by hub.readInHub.collectAsStateWithLifecycle()
    val retention by hub.retentionDays.collectAsStateWithLifecycle()
    val hubAccess by hub.access.collectAsStateWithLifecycle()
    val contactsAccess by viewModel.contactsAccess.collectAsStateWithLifecycle()
    val qs by viewModel.quickSettings.state.collectAsStateWithLifecycle()
    val recentsMode by viewModel.recentsMode.collectAsStateWithLifecycle()
    val shizukuRunning by viewModel.shizukuRunning.collectAsStateWithLifecycle()
    val message by viewModel.backupMessage.collectAsStateWithLifecycle()

    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var isHome by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_HOME)) }
    LifecycleResumeEffect(Unit) {
        isHome = roleManager.isRoleHeld(RoleManager.ROLE_HOME)
        onPauseOrDispose { }
    }
    val requestHome = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isHome = roleManager.isRoleHeld(RoleManager.ROLE_HOME)
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportLayout)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importLayout)
    }
    val iconPackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importIconPackZip)
    }
    var confirmClear by remember { mutableStateOf(false) }
    val accounts by hub.mailAccounts.accounts.collectAsStateWithLifecycle()
    val hubItems by hub.items.collectAsStateWithLifecycle()
    var mailSetup by remember { mutableStateOf(false) }
    // New-mail alerts need the notification permission (Android 13+); asked when a mail account is added.
    val notifyLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { }
    fun notifyPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && dev.example.bbdroid.data.mail.MailNotifier.needsRuntimePermission(context)) {
            notifyLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun finishGmail(result: com.google.android.gms.auth.api.identity.AuthorizationResult) {
        val token = result.accessToken ?: run { viewModel.backupMessage.value = "Google sign-in returned no access."; return }
        scope.launch {
            try {
                val address = GmailAuth.profileEmail(token)
                viewModel.hub.addGmailAccount(address) { err -> viewModel.backupMessage.value = err ?: "Gmail connected: $address" }
            } catch (e: MailException) { viewModel.backupMessage.value = e.message }
        }
    }
    val gmailConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        runCatching { GmailAuth.resultFromIntent(context, res.data) }
            .onSuccess(::finishGmail)
            .onFailure { viewModel.backupMessage.value = "Google sign-in was cancelled or failed." }
    }
    fun startGmail() {
        GmailAuth.authorize(context)
            .addOnSuccessListener { r ->
                val pending = r.pendingIntent
                if (r.hasResolution() && pending != null) gmailConsent.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                else finishGmail(r)
            }
            .addOnFailureListener { viewModel.backupMessage.value = gmailError(it) }
    }
    if (mailSetup) {
        androidx.activity.compose.BackHandler { mailSetup = false }
        MailSetupScreen(viewModel) { added -> mailSetup = false; if (added) notifyPermission() }
        return
    }
    LaunchedEffect(message) { if (message != null) { kotlinx.coroutines.delay(6000); viewModel.backupMessage.value = null } }

    Column(
        Modifier.fillMaxSize().background(BB.AppBackground)
            .pointerInput(Unit) { detectTapGestures { } } // full-screen: don't let taps reach Home underneath
            .statusBarsPadding().navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().background(BB.Header).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            BBIcon(BBIcons.settings, null, tint = BB.Accent, size = 20.dp)
            Text(
                "BBDroid settings", color = BB.Text, fontSize = 20.sp, fontWeight = FontWeight.Light,
                modifier = Modifier.weight(1f).padding(start = 12.dp).semantics { heading() },
            )
            IconAction(BBIcons.close, "Close settings", tint = BB.Muted, size = 16.dp, onClick = onClose)
        }
        HorizontalDivider(color = BB.Accent, thickness = 2.dp)

        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            message?.let {
                Text(it, color = BB.Text, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().background(BB.Accent.copy(alpha = 0.2f)).padding(14.dp))
            }

            Section("Home")
            if (isHome) {
                Status("BBDroid is your home app")
            } else {
                Link("Make BBDroid your home app") { requestHome.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
            }

            Section("Look")
            Option("App icons", "Monochrome uses each app's single-colour icon (Android 13+) where it has one.") {
                Choice("Colour", !monoIcons) { viewModel.setMonoIcons(false) }
                Choice("Monochrome", monoIcons) { viewModel.setMonoIcons(true) }
            }
            Option(
                if (customIconKeys.isNotEmpty()) "Custom icons (${customIconKeys.size})" else "Custom icons",
                "Long-press any app to import an image, or import a .zip with icons named after package or app names.",
            ) {}
            Link("Import icon pack (.zip)…") {
                runCatching {
                    iconPackPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                }.onFailure { viewModel.backupMessage.value = "Couldn't open file picker" }
            }
            if (customIconKeys.isNotEmpty()) {
                val customEntries = remember(allApps, customIconKeys) {
                    allApps.orEmpty().filter { it.key in customIconKeys }
                }
                customEntries.forEach { entry ->
                    Link("Reset ${entry.label} icon") { viewModel.resetAppIcon(entry.key) }
                }
                Link("Reset all custom icons") { viewModel.resetAllCustomIcons() }
            }
            Option("Wallpaper behind Home", "Shows your system wallpaper behind Home, Active Frames, and the Hub.") {
                Choice("On", wallpaper) { viewModel.setWallpaper(true) }
                Choice("Off", !wallpaper) { viewModel.setWallpaper(false) }
            }
            if (wallpaper) {
                Option("Transparency", "Choose a preset or tune App Grid, Active Frames, and Hub individually.") {
                    dev.example.bbdroid.ui.theme.BBTransparency.PRESETS.forEach { preset ->
                        Choice(preset.name, currentTransparency.matches(preset)) { viewModel.applyTransparencyPreset(preset) }
                    }
                }
                TransparencySliderRow("App Grid", launcherTransparency, viewModel::setLauncherTransparency)
                TransparencySliderRow("Frames", framesTransparency, viewModel::setFramesTransparency)
                TransparencySliderRow("Hub", hubTransparency, viewModel::setHubTransparency)
                Option("Backdrop blur", "Android 12+ cross-window blur behind Home (where supported by your ROM).") {
                    listOf("Off" to 0, "Soft" to 24, "Strong" to 56).forEach { (label, r) ->
                        Choice(label, blurRadius == r) { viewModel.setBlurRadius(r) }
                    }
                }
            }
            Option("Accent colour", "Highlight colour for badges, active tabs, and controls.") {
                dev.example.bbdroid.ui.theme.BBAccent.entries.forEach { a ->
                    Choice(a.label, accentId == a.id) { viewModel.setAccent(a) }
                }
            }
            Option("Grid size", "Auto adapts to your screen; denser options shrink icons to fit more apps per page.") {
                dev.example.bbdroid.domain.GridDensity.entries.forEach { d ->
                    Choice(d.label, gridDensity == d) { viewModel.setGridDensity(d) }
                }
            }
            Option("App sort order", "Pinned apps and folders always stay at the top.") {
                dev.example.bbdroid.domain.AppSortMode.entries.forEach { m ->
                    Choice(m.label, appSortMode == m) { viewModel.setAppSortMode(m) }
                }
            }

            Option("Corners", "Square is classic BB10; Soft and Round are more modern. Frames, tiles, buttons and icons follow.") {
                BBShapes.PRESETS.forEach { (name, radius) ->
                    Choice(name, kotlin.math.abs(cornerRadius - radius) < 0.5f) { viewModel.setCornerRadius(radius) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CornerPreview()
                BBSlider(
                    value = (cornerRadius - BBShapes.MIN_RADIUS) / (BBShapes.MAX_RADIUS - BBShapes.MIN_RADIUS),
                    onValueChange = { viewModel.setCornerRadius(BBShapes.MIN_RADIUS + it * (BBShapes.MAX_RADIUS - BBShapes.MIN_RADIUS)) },
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    description = "Corner radius",
                )
                Text("${cornerRadius.toInt()} dp", color = BB.Muted, fontSize = 12.sp, modifier = Modifier.width(44.dp))
            }
            Option("Soft shadows", "Depth under frames and the quick settings sheet.") {
                Choice("On", shadows) { viewModel.setShadows(true) }
                Choice("Off", !shadows) { viewModel.setShadows(false) }
            }
            if (hiddenApps.isNotEmpty()) {
                val hiddenEntries = remember(allApps, hiddenApps) {
                    allApps.orEmpty().filter { it.key in hiddenApps }
                }
                Option("Hidden apps (${hiddenApps.size})", "Tap an app below to show it in the App Grid again.") {}
                hiddenEntries.forEach { entry ->
                    Link("Show ${entry.label}") { viewModel.unhideApp(entry.key) }
                }
                Link("Show all hidden apps") { viewModel.unhideAllApps() }
            }

            Section("Hub")
            if (hubAccess) Status("Notification Access is on") else Link("Turn on Notification Access") { context.startSafely(hub.repository.accessSettingsIntent()) }
            Option("Tapping a Hub item", "Read in the Hub keeps you in the Hub, like BB10: full text, conversation, reply and the app's own actions.") {
                Choice("Read in Hub", readInHub) { hub.setReadInHub(true) }
                Choice("Open the app", !readInHub) { hub.setReadInHub(false) }
            }
            Option("Keep history for", "Older Hub items are removed. Everything stays on this phone.") {
                HubSettings.RETENTION_CHOICES.forEach { days -> Choice("$days days", retention == days) { hub.setRetentionDays(days) } }
            }
            val hubSwipeAction by hub.swipeAction.collectAsStateWithLifecycle()
            Option("Swipe right on Hub row", "Left-to-right action (right-to-left stays reserved for paging).") {
                HubSwipeAction.entries.forEach { a ->
                    Choice(a.label, hubSwipeAction == a) { hub.setSwipeAction(a) }
                }
            }
            val showAgenda by hub.showAgenda.collectAsStateWithLifecycle()
            Option("Upcoming events", "Your next meetings above the messages, from the calendars on this phone (needs calendar access).") {
                Choice("Show", showAgenda) { hub.setShowAgenda(true) }
                Choice("Hide", !showAgenda) { hub.setShowAgenda(false) }
            }
            Link(if (confirmClear) "Tap again to delete all Hub items" else "Clear Hub", danger = true) {
                if (confirmClear) { hub.clear(); confirmClear = false } else confirmClear = true
            }

            Section("Mail accounts")
            Text(
                "Connect a mailbox to read whole emails, open attachments, write and forward mail, and reply, archive and delete " +
                    "on the server. New mail arrives instantly while BBDroid is on screen and every 15 minutes otherwise. " +
                    "Stored only on this phone.",
                color = BB.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            val mailApps = remember(hubItems, accounts) {
                (hubItems.filter { it.kind == "MAIL" && !MailAccount.isMailPackage(it.packageName) }.map { it.packageName } +
                    accounts.mapNotNull { it.hidePackage }).distinct()
            }
            accounts.forEach { AccountRow(it, mailApps, viewModel) }
            Link("Add email account (IMAP)…") { mailSetup = true }
            Link("Sign in with Google (Gmail)…") { notifyPermission(); startGmail() }
            Link("Sign in with Microsoft (Outlook, Hotmail, Microsoft 365)…") {
                val uri = hub.microsoftSignInUri("")
                if (uri == null) hub.mailSettingsMessage.value =
                    "Microsoft sign-in isn't set up in this build yet (no app registration). See docs/runbooks/microsoft-mail-setup.md."
                else {
                    notifyPermission()
                    context.startSafely(android.content.Intent(android.content.Intent.ACTION_VIEW, uri))
                }
            }
            val mailMessage by hub.mailSettingsMessage.collectAsStateWithLifecycle()
            mailMessage?.let {
                LaunchedEffect(it) { kotlinx.coroutines.delay(8000); hub.mailSettingsMessage.value = null }
                Text(it, color = BB.Text, fontSize = 13.sp, lineHeight = 18.sp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).background(BB.Header).padding(10.dp))
            }

            Section("Permissions")
            when (recentsMode) {
                dev.example.bbdroid.data.RecentsMode.PRIV_APP -> {
                    Status("Live app frame previews (priv-app / root): active")
                    Status("Quickstep swipe-up overlay (priv-app): active")
                }
                dev.example.bbdroid.data.RecentsMode.SHIZUKU -> {
                    Status("Live app frame previews (Shizuku — no root): active")
                }
                dev.example.bbdroid.data.RecentsMode.USAGE_STATS,
                dev.example.bbdroid.data.RecentsMode.LAUNCHER_ONLY,
                -> {
                    if (shizukuRunning) {
                        Link("Enable live app previews via Shizuku (no root)") { viewModel.requestShizuku() }
                    } else {
                        Status("Live app frame previews: off (install Shizuku for no-root previews, or the priv-app root module)")
                    }
                    if (recentsMode == dev.example.bbdroid.data.RecentsMode.USAGE_STATS) {
                        Status("All recent apps in Active Frames (Usage access): allowed")
                    } else {
                        Link("Allow Usage access (show all recent apps without root)") {
                            context.startSafely(viewModel.recents.usageAccessSettingsIntent())
                        }
                    }
                }
            }
            Status(if (contactsAccess) "Contacts in Search: allowed" else "Contacts in Search: not allowed (Search asks when needed)")
            if (qs.canWriteSettings) Status("Brightness and auto-rotate: allowed")
            else Link("Allow brightness and auto-rotate control") { context.startSafely(viewModel.quickSettings.writeSettingsIntent()) }

            Section("Layout backup")
            Text(
                "Saves your frames, widget list and look options to a file. Widgets that need a setup screen must be added again after restoring.",
                color = BB.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Link("Save layout…") { save.launch("bbdroid-layout.json") }
            Link("Restore layout…") { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }

            Section("Quick settings")
            Option("Visible tiles", "Tap a tile to show or hide it in the pull-down panel.") {
                dev.example.bbdroid.domain.QsTileId.entries.forEach { tile ->
                    Choice(tile.label, tile in qsTiles) { viewModel.toggleQsTile(tile) }
                }
            }
            if (qsTiles.size > 1) {
                Option("Tile order", "Reorder active Quick Settings tiles.") {}
                qsTiles.forEachIndexed { idx, tile ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${idx + 1}. ${tile.label}", color = BB.TextIcon, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        IconAction(BBIcons.left, "Move ${tile.label} earlier", tint = if (idx > 0) BB.Accent else BB.Muted, size = 16.dp) {
                            viewModel.moveQsTile(tile, -1)
                        }
                        IconAction(BBIcons.right, "Move ${tile.label} later", tint = if (idx < qsTiles.lastIndex) BB.Accent else BB.Muted, size = 16.dp) {
                            viewModel.moveQsTile(tile, 1)
                        }
                    }
                }
            }

            Section("Gestures")
            Option("Swipe up on Active Frames", "Jump to Apps when swiping up while already on Active Frames.") {
                Choice("Stay on Frames", !swipeUpToApps) { viewModel.setSwipeUpToApps(false) }
                Choice("Open Apps", swipeUpToApps) { viewModel.setSwipeUpToApps(true) }
            }
            Option("System-wide Peek (priv-app)", "Swipe up from bottom then right inside any app to peek at the Hub.") {
                Choice("On", systemPeek) { viewModel.setSystemPeek(true) }
                Choice("Off", !systemPeek) { viewModel.setSystemPeek(false) }
            }
            Text(
                "Pull down below the status bar: quick settings. Swipe up on the bottom bar: back to Frames. " +
                    "Swipe up then right, or drag from the left edge: Peek at the Hub. Long-press a frame: edit.",
                color = BB.Muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Section("About")
            Status("BBDroid ${BuildConfig.VERSION_NAME}")
            Link(if (checkingUpdate) "Checking GitHub Releases…" else "Check for updates") {
                viewModel.checkForUpdates(BuildConfig.VERSION_NAME)
            }
            updateState?.let { res ->
                when (res) {
                    is dev.example.bbdroid.data.UpdateCheckResult.UpToDate ->
                        Status("You're up to date (v${res.current}).")
                    is dev.example.bbdroid.data.UpdateCheckResult.Available ->
                        Link("Update available: ${res.tag} — open release") {
                            context.startSafely(Intent(Intent.ACTION_VIEW, res.url.toUri()))
                        }
                    is dev.example.bbdroid.data.UpdateCheckResult.Error ->
                        Status("Update check failed: ${res.message}")
                }
            }
            Text(
                "Icons: Subway icon set by Mariusz Ostrowski, licensed CC BY 4.0 (converted and tinted). " +
                    "BBDroid is not affiliated with BlackBerry Limited.",
                color = BB.Muted, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Link("Icon set source and licence") {
                context.startSafely(Intent(Intent.ACTION_VIEW, "https://github.com/pixle/subway".toUri()))
            }
            Link("CC BY 4.0 licence") {
                context.startSafely(Intent(Intent.ACTION_VIEW, "https://creativecommons.org/licenses/by/4.0/".toUri()))
            }
            Text("", modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title.uppercase(), color = BB.Accent, fontSize = 11.sp, letterSpacing = 1.sp,
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp).background(BB.Header)
            .padding(horizontal = 16.dp, vertical = 6.dp).semantics { heading() },
    )
}

@Composable
private fun Status(text: String) {
    Text(text, color = BB.TextIcon, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp))
}

@Composable
private fun Link(text: String, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        text, color = if (danger) BB.Danger else BB.Accent, fontSize = 14.sp,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
    )
    HorizontalDivider(color = BB.Divider)
}

@Composable
private fun AccountRow(account: MailAccount, mailApps: List<String>, viewModel: HomeViewModel) {
    val context = LocalContext.current
    var confirmRemove by remember(account.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        PackageIcon(account.hubPackage, 30)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(account.label, color = BB.Text, fontSize = 15.sp)
            val kind = when (account.type) { MailType.GMAIL -> "Gmail"; MailType.OUTLOOK -> "Microsoft"; MailType.IMAP -> "IMAP" }
            Text(
                account.error?.let { "$kind · $it" }
                    ?: "$kind · " + if (account.lastSync == 0L) "not synced yet" else "synced " +
                        android.text.format.DateUtils.getRelativeTimeSpanString(account.lastSync, System.currentTimeMillis(), android.text.format.DateUtils.MINUTE_IN_MILLIS),
                color = if (account.error != null) BB.Danger else BB.Muted, fontSize = 12.sp, lineHeight = 16.sp,
            )
        }
    }
    Row(Modifier.padding(start = 58.dp)) {
        Text("Sync now", color = BB.Accent, fontSize = 13.sp, modifier = Modifier.clickable { viewModel.hub.syncAccountNow(account) }.padding(vertical = 10.dp, horizontal = 0.dp))
        Text(
            if (confirmRemove) "Tap again to remove" else "Remove", color = BB.Danger, fontSize = 13.sp,
            modifier = Modifier.clickable { if (confirmRemove) viewModel.hub.removeMailAccount(account) else confirmRemove = true }.padding(10.dp).padding(start = 14.dp),
        )
    }
    if (account.hidePackage != null) {
        Status("New mail alerts: off while a mail app is linked below (that app already alerts you).")
    } else {
        Option(
            "New mail alerts",
            "A notification for each new email (needs notification permission).",
        ) {
            Choice("On", account.notify) { viewModel.hub.setMailNotify(account, true) }
            Choice("Off", !account.notify) { viewModel.hub.setMailNotify(account, false) }
        }
    }
    var signature by remember(account.id) { mutableStateOf(account.signature) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text("Signature", color = BB.Text, fontSize = 14.sp)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            dev.example.bbdroid.ui.components.BBTextField(
                signature, { signature = it }, "Added under mail you send", Modifier.weight(1f), singleLine = false, minLines = 2,
            )
            if (signature != account.signature) {
                Text("Save", color = BB.Accent, fontSize = 14.sp, modifier = Modifier.clickable { viewModel.hub.setMailSignature(account, signature) }.padding(12.dp))
            }
        }
    }
    if (mailApps.isNotEmpty()) {
        Option("Hide notifications from", "So the same email doesn't show twice in the Hub.") {
            Choice("None", account.hidePackage == null) { viewModel.hub.setMailHidePackage(account, null) }
            mailApps.forEach { pkg -> Choice(appLabel(context, pkg), account.hidePackage == pkg) { viewModel.hub.setMailHidePackage(account, pkg) } }
        }
    }
    HorizontalDivider(color = BB.Divider)
}

/** Small live sample of an Active Frame with the current corner style. */
@Composable
private fun CornerPreview() {
    val shapes = dev.example.bbdroid.ui.theme.LocalBBShapes.current
    androidx.compose.foundation.layout.Box(
        Modifier.size(width = 44.dp, height = 60.dp)
            .shadow(shapes.frameShadow / 2, shapes.frame)
            .clip(shapes.frame)
            .background(BB.frameBrush)
            .border(1.dp, BB.frameEdge, shapes.frame),
        contentAlignment = Alignment.BottomCenter,
    ) {
        androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().height(12.dp).background(BB.FrameStrip))
    }
}

@Composable
private fun TransparencySliderRow(label: String, value: Float, onValueChange: (Float) -> Unit) {
    val pct = Math.round(value.coerceIn(0f, 1f) * 100f)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = BB.TextIcon, fontSize = 13.sp, modifier = Modifier.width(68.dp))
        BBSlider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            description = "$label transparency",
        )
        Text("$pct%", color = BB.Muted, fontSize = 12.sp, modifier = Modifier.width(40.dp))
    }
}
