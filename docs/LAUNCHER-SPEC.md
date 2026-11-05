# Tier 1 spec: BBDroid launcher (Kotlin)

## What BB10 felt like (design intent)
- **Active Frames:** the home screen shows live tiles for running or recent apps, not static icons.
- **Hub:** one inbox for messages, email, notifications, reachable from anywhere by a **Peek** (drag in from the bottom-left/edge without leaving what you're doing).
- **Gestures over buttons:** swipe up from the bottom edge to go home; no on-screen nav buttons.
- Look: near-black background, flat panels, one cyan accent, thin separators, heavy use of whitespace.

## What a normal app can and cannot do on Android
Be honest in the UI and in code comments.
| Feature | Tier 1 (normal app) | Needs Tier 2/3 |
|---|---|---|
| Be the home app | Yes (HOME intent filter) | |
| List/launch apps | Yes (`LauncherApps`) | |
| Live widgets as frames | Yes (`AppWidgetHost`) | |
| Live thumbnails of other apps' windows | **No** | System permissions / Quickstep |
| Read notifications for the Hub | Yes, user grants Notification Access | |
| Peek over other apps | Only inside the launcher | System-wide needs SystemUI |
| Card multitasking from real recents | **No** (recents are restricted) | Recents provider (priv-app) |
| Toggle Wi-Fi/Bluetooth directly | **No**, open system panels or intents | Priv-app |

## Architecture
- Single Activity, Jetpack Compose UI, `HomeActivity` with `CATEGORY_HOME` + `CATEGORY_DEFAULT`.
- Layers: `data/` (PackageManager, `LauncherApps`, Room), `domain/` (use cases), `ui/` (Compose screens).
- `HubListenerService : NotificationListenerService` writes normalized items to Room: app, sender/title, text, time, `PendingIntent`, key. Respect user dismissal; never upload anything off device.
- Frames: `AppWidgetHost` hosts chosen widgets; fall back to a tile with last notification text and unread count.
- Gesture handling: Compose `pointerInput` with edge zones; thresholds in a single `GestureConfig`.
- Settings via DataStore.

## BB10 flow fidelity (review 2026-11-05)
The first draft followed the web prototype (frames above the app grid on one screen). Real BB10 (10.2/10.3, from memory; user to confirm)
used a horizontal strip. We now follow BB10:
- **Home = horizontal pager:** `[Hub] <- [Active Frames] <- [App grid page 1..n]`. Opens on Active Frames (or the app grid when no frames).
- **Bottom bar** on Frames/App pages: Phone, Search, Camera (opens default dialer, our search, default camera).
- **Swipe up from bottom edge** = back to Frames (inside launcher). **Peek** = swipe up then slide right to reveal Hub; holding mid-swipe shows unread
  icons per account on the side. Android gesture navigation owns the bottom edge, so this only works fully with 3-button nav or on the ROM tiers;
  left-edge drag (system gesture exclusion, max 200 dp tall) is the Tier 1 fallback.
- **Active Frames:** max 8, 2 columns, dark gradient cards, app name + close (x) at the bottom.
- **Top-edge pull-down on home** = quick settings.
- **Hub:** account/app list on the left (pull right to reveal), unread counts, action bar at the bottom.
- Typeface: Open Sans/Roboto only (BB10's Slate Pro is BlackBerry's, not allowed). Original icons only.

## Screens
1. **Home:** horizontal pager (see above). Frames page: 2-column grid of up to 8 frames. App pages: 4 columns. Bottom bar on both. Bottom edge reserved for gestures.
2. **Hub:** chronological list with day headers, account rail with unread counts, filters (All/Messages/Mail/Other); tap opens the item in the in-Hub reader (full text or conversation thread, reply, the app's notification actions, Open app via `PendingIntent`; Settings can make tap open the app directly); long-press for mark read/unread and delete (swipes are reserved for page navigation; a swipe-to-delete row conflicted with the pager); inline reply via RemoteInput. Mail accounts (IMAP/SMTP via Angus Mail, Gmail API via AuthorizationClient) sync the newest inbox messages (40, "Load older mail" adds 40 up to 400) into the Hub as items of their own account; read state, archive, delete, reply and forward (with attachments) go to the server; attachments download to the cache (kept a day) and open via FileProvider; Compose sends new mail from an account or hands off via `mailto:`. Live updates while the launcher is started: IMAP IDLE per account (NOOP every 9 min, reconnect with backoff), else a 2-minute poll; WorkManager every 15 min otherwise. Mail items are exempt from the Hub's age limit. The Hub keeps exactly the newest window of each inbox (anything else
leaves), and reloads an account when the server renumbers its mailbox (IMAP UIDVALIDITY). Mail conversations (Gmail thread, else the root
Message-ID from References/In-Reply-To) collapse to their newest mail; the reader shows the thread. HTML bodies live in `mail_html` (loaded
when opened) and render in a WebView with no JavaScript, no file access and no network until "Show images". Sending goes through an outbox
(Room `outbox`, WorkManager with a network constraint) when the network fails. Drafts autosave to prefs. New-mail notifications per account
(channel "mail"); Microsoft accounts use OAuth PKCE + IMAP/SMTP XOAUTH2. Priority senders (prefs), Hub search, contact photos
(ContactsContract lookup by email/phone/name) and an agenda strip (CalendarContract.Instances, next 36 h, READ_CALENDAR).
3. **Peek:** drag from left edge reveals the Hub over Home with a spring animation; release past threshold to open fully.
4. **Search:** installed apps first, then contacts (permission), then web search intent.
5. **Quick settings:** pull down from just below the status bar. Clock/date/battery header; tiles: Wi-Fi, Bluetooth, Airplane (open system panels/screens),
   Flashlight (`CameraManager.setTorchMode`), Auto-rotate and brightness (need "Modify system settings"), Do not disturb (notification policy access,
   which the enabled Hub listener has), Volume panel, Settings.
6. **Edit mode:** long-press to reorder/resize frames, hide apps.

## Visual tokens (from `docs/reference/retro-shell.html`)
- Background `#0c0d0f`, panel `#15171b`..`#23262c`, text `#eaeaea`, muted `#9aa`, accent `#00a8df`, divider `#23262b`.
- Corner radius 2dp for panels, 12dp for icon tiles. Typeface: Open Sans or Roboto (do not use BlackBerry's fonts).
- Motion: 250 ms ease-out for panel slides; spring for Peek.

## Milestone acceptance (device tests on the Note 10)
- M1: set as default home; app grid launches apps; cold start under 1 s on the device; rotation safe.
- M2: add/remove widget frames survive reboot.
- M3: Hub shows incoming notification within 1 s; tapping opens the right app; permission-revoked state handled with a clear prompt.
- M4: all gestures work without conflicting with Samsung's own gestures (document what the user must disable: `docs/GESTURES.md`).
- M5: BB10 look-and-feel audit done (`docs/THEME-PLAN.md`); no text placeholders for icons; asset licence check.
- M6 (emulator pre-check done 2026-11-05: 0% idle CPU, no app alarms/jobs/wakelocks): 24 h soak test, battery usage < 3% in `adb shell dumpsys batterystats` for the launcher.

## Privacy
Hub data stays in the app's private storage. No analytics. Provide "clear Hub data". Note that notification text can include sensitive content; add an option to hide content on the lock screen.
