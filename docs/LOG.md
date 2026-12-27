# Log

(Claude Code: add an entry per phase: date, change, what was verified on device.)

## 2026-11-05: Phase 1 host prep (partial)
- Installed user-local Android SDK at `~/Android/Sdk` (cmdline-tools 23.0, platform-tools 37.0.1, platforms;android-37.0, build-tools;37.0.0; ~500 MB).
- Installed `jdk21-openjdk` (system default Java left at 27).
- Added `scripts/setup-host.sh`, `.gitignore`; created private GitHub repo.
- Not yet verified on device: `adb devices`, hello-world install.

## 2026-11-05: Emulator + ROM build prep
- Corrected device facts: d1 official LineageOS is 23.2 (Android 16), install method samloader-rs (lineage_wiki `d1.yml`, read via GitHub; wiki site 403s to bots).
- Installed emulator + Android 16 (API 36) Google Play x86_64 image; AVD `bbdroid_note10` (Note10 screen).
- ROM build: Docker image `bbdroid-lineage-build:24.04` built; scripts in `scripts/rom/`, runbook `docs/runbooks/build-lineage.md`. Parked: no source synced (needs ~400 GB; host has 391 GB free).
- Decision: focus on the launcher (Tier 1) first, emulator first, Note10 later.

## 2026-11-05: M1 launcher skeleton (emulator)
- Gradle 9.8.2 wrapper, AGP 9.5.0, Kotlin 2.4.21, Compose BOM 2026.09.00, compile/target SDK 37, minSdk 31.
- BB10-style home strip: Hub placeholder | Active Frames (launcher-tracked, max 8, persisted) | paged 4x5 app grid; Phone/Search/Camera bar; app search with web fallback; swipe up on bar returns to Frames; Home press returns to landing page.
- Verified on emulator `bbdroid_note10` (Android 16): set as HOME role, apps listed (20) and launch, frame appears after launch, search finds apps, swipe-up works, rotation without crash. Unit tests pass (`./gradlew testDebugUnitTest`).
- Not yet: Note10 device test, cold-start timing, rotation layout polish, original bar icons.

## 2026-11-05: M2 widget frames + edit mode (emulator)
- AppWidgetHost (`BBWidgetHost`, host id 0xBB10) with long-press-aware host views; ordered widget ids in SharedPreferences; orphan cleanup on start.
- Own widget picker; bind-permission dialog and widget configure activities handled; edit mode (long-press): add, reorder, remove; pager locked while editing.
- Fixed M1 bug: Home opened on apps instead of Frames before the app list loaded.
- Verified on emulator: added Digital clock (with its config screen) and Calendar widgets, live updates, both survive an emulator reboot.
- Emulator quirk: after a reboot the status bar is reported as 63 px with clipped text; app follows the reported insets. Re-check on the Note10.
- Added README with screenshots (`docs/screenshots/`).

## 2026-11-05: M3 Hub + Peek (emulator)
- `HubListenerService` (NotificationListenerService) -> Room (`hub.db`, 30-day retention). Live PendingIntents/actions kept in memory only (`HubLive`).
- Hub UI: account rail with unread badges, kind filters, day headers, unread accent bar; tap opens source (PendingIntent, falls back to app); inline reply (RemoteInput); long-press actions (mark read/unread, delete + dismiss from shade); mark-as-read semantic action forwarded to source app.
- Peek: bottom bar swipe-up-then-right and left-edge drag (200 dp back-gesture exclusion) reveal the Hub from the left with a spring; >= 40% opens it.
- Room 2.8.5 + KSP 2.3.13 (works with AGP 9 built-in Kotlin).
- Verified on emulator: notification reaches Hub in ~210 ms (target < 1 s); SMS via `adb emu sms send` shows in Hub, inline reply sent (in SMS provider as sent); tap opened Messages; revoke access -> prompt; "Open settings" opens BBDroid's Notification Access page; delete works.
- Bug found and fixed: swipe-to-delete rows also scrolled the home pager; replaced with long-press actions.

## 2026-11-05: M4 quick settings, contacts search, gestures (emulator)
- Quick settings panel pulled down from a 40 dp zone below the status bar (`topEdgePull`, Initial-pass so taps/paging/widgets still work).
  Tiles: Wi-Fi/Bluetooth/Airplane/Volume/Settings open system panels; Flashlight (CameraManager), Do not disturb (policy access via the Hub listener),
  Auto-rotate and brightness (WRITE_SETTINGS, user-granted). Header with clock, date, battery.
- Search: contacts section (READ_CONTACTS asked from Search), tap opens the contact card.
- Bug found and fixed: a pull starting on a widget also fired the widget long-press (edit mode) because Compose's view interop stops
  sending events without a CANCEL; widget host views now track touches in dispatchTouchEvent and parent gestures abort them.
- Verified on emulator: pull opens panel; torch on (camera service log); DND -> zen_mode 1 and back; brightness slider 102 -> 17;
  contacts permission prompt and result; contact opens Google Contacts; horizontal swipe in the top zone still pages; widget long-press still edits.
- Docs: `docs/GESTURES.md` (gesture map, Samsung conflicts to verify on device), `docs/THEME-PLAN.md` (new M5: BB10 look and feel; old M5 is now M6).

## 2026-11-05: M5 BB10 look and feel (emulator)
- Icons: searched for existing BB10 icon sets (user request). BlackBerry's own action icons are not licensed for reuse; chose **Subway** by
  Mariusz Ostrowski (github.com/pixle/subway, CC BY 4.0, made for BB10 among others). 29 SVGs vendored in `third_party/subway-icons/`
  with credit, licence and mapping; converted to VectorDrawables by `scripts/icons/gen_icons.py`; README Credits section. CLAUDE.md rule updated
  to allow licensed third-party assets with credit.
- All text placeholders replaced by icons; Edit Frames bar uses BB10-style action items (icon + label); new Look sheet (monochrome app icons,
  wallpaper behind Active Frames); flat slider; cyan press highlight; no overscroll stretch; apps zoom open from the tapped tile/frame;
  Peek parallax + haptic tick.
- Verified on emulator: wallpaper shows dimmed behind frames; Look options persist; monochrome icons with colour fallback; QS/Hub/Edit icons;
  tile launch opens the app (Clock).

## 2026-11-05: M6 settings, backup, accessibility, battery (emulator)
- Settings screen (Edit Frames > Settings), replacing the Look sheet: home role status/request (RoleManager), Look options, Hub Notification
  Access status, history retention 7/30/90 days (`HubSettings`, used by the listener), Clear Hub (tap twice), permission status, gestures, about/credits.
- Layout backup: JSON via Storage Access Framework (frames, widget providers, look). Restore re-adds widgets that can be bound silently and need no
  setup; others are counted as "add again". Widgets already on Home are not duplicated.
- Accessibility: TalkBack custom actions on Hub rows (Reply, Mark read/unread, Delete), click labels on frames, headings in Settings,
  quick settings tiles grow with font size; shorter QS date and "Rotation" label for 130% font.
- Bugs found and fixed: Settings let taps through to Edit Frames underneath; Home didn't close Settings.
- Verified on emulator: save to Downloads (file contents checked), restore after removing a frame/widget and changing look (all back, no
  duplicates on second restore), retention/Clear options shown, 130% font layout. Battery pre-check (60 s idle on Home): 0% CPU, no alarms,
  jobs or app wakelocks (only system launch/touch-sound locks). Real battery numbers need the Note10.

## 2026-11-05: BB10 theming of frames, widgets and fields (emulator)
- User asked for frames and edges to look BB10, not stock AOSP.
- Widgets: night-mode configuration context + BB tonal palette (`setColorResources`) for hosted widgets; Google Clock/Calendar widgets now dark with cyan.
- Frames: unified `FrameShell` (bevel edges, clipped content, title strip with app name and unread badge); app frames show the latest Hub item;
  widget edit controls moved onto the frame; widget frames titled with the app name.
- Search and reply use `BBTextField` instead of Material's outlined field.
- Verified on emulator (screenshots in docs/screenshots). The keyboard and system dialogs (permissions, file picker) stay system-styled; an app can't theme them.

## 2026-11-05: Softer, rounded shapes (emulator)
- User asked for softer/rounded frame edges like a modern OS. Frames: 20 dp corners, diffuse shadow, fading hairline edge (replaces the hard bevel lines);
  live widgets are clipped to the rounded frame. Quick settings: rounded-bottom sheet with shadow; rounded tiles, choices, edit controls and text fields;
  pill badges and page marks. Verified on emulator (screenshots refreshed).

## 2026-11-05: Adjustable corners (emulator)
- Settings > Look > Corners: presets (Square/Soft/Round), slider 2-32 dp with live preview, soft shadows on/off. One radius drives frames,
  icon tiles, QS tiles/sheet, controls and fields (`BBShapes` via `LocalBBShapes`). Saved in prefs and in layout backups.
- Verified on emulator: Square, Round and a slider value (14 dp) apply immediately across Home and Settings; shadows off removes depth.

## 2026-11-05: Read and reply inside the Hub (emulator)
- User asked for BB10-style opening of messages/mail without leaving the Hub. Tapping a Hub item now opens an in-Hub reader:
  header (sender, app, account, time), full body (big text / inbox lines), or a chat thread for messaging apps, a reply box
  (RemoteInput), up to two of the app's own notification actions (Archive, Delete, ...), Unread, Delete, Open app.
  Settings > Hub > "Tapping a Hub item": Read in Hub (default) / Open the app.
- The Hub keeps conversation history: each MessagingStyle update (incl. historic messages) is merged into a stored thread (max 100,
  dedupes the app's copy of our own reply). Room v2 with a real migration (existing items kept).
- Limits (Android): content is what the app puts in its notification. Long mails, images and attachments need Open app; reply and app
  actions only work while the notification is still in the shade. Opening in the Hub marks read in the Hub only (the app's own
  mark-read often dismisses the notification and would take the reply action with it).
- Fixed: Bundle.getParcelable(key, Class) needs API 33 (minSdk 31) -> BundleCompat; keyboard covered reply fields (edge-to-edge) -> pad by
  the keyboard overlap.
- Verified on emulator with Google Messages (emulated SMS): thread shown, reply sent (in SMS sent box), shown once as own bubble,
  a new SMS arriving while reading joins the thread and is not counted unread, Back returns to the list, migration kept old items.
  Not verified: mail apps with Archive/Delete actions (no signed-in mail app on the emulator; shell can't post test notifications on Android 16).

## 2026-11-05: Mail accounts in the Hub (IMAP + Gmail API)
- User chose "IMAP and Gmail API if possible". Settings > Mail accounts: add an IMAP/SMTP account (servers guessed for Gmail/Yahoo/
  iCloud/Fastmail, editable, SSL/STARTTLS/None) or Sign in with Google (Gmail API, scope gmail.modify, AuthorizationClient).
- Sync: newest 40 inbox messages into hub_items (Room v3 + migration; `meta` holds account, server ref, reply headers, attachment names),
  bodies fetched once, read state from the server, items gone from the inbox are removed. WorkManager every 15 min (network) + on Hub open (max once a minute).
- Hub: mail account in the rail (envelope icon, account name); reader shows subject, sender address, whole body, attachment names; Reply
  (multi-line, quoted, In-Reply-To/References; SMTP or Gmail send), Archive (special-use \Archive/\All or Archive folder; Gmail: remove INBOX),
  Delete (to Trash, else expunge), Unread, mark read when opened. Mark all read also marks mail read on the server. Errors show as a banner.
- Security: passwords encrypted with an AES-GCM Android Keystore key, excluded from cloud backup and device transfer; never logged.
- Also: edit mode is turned off when the pager leaves Frames (could lock paging); Gmail retries once after clearing a rejected token.
- Verified on emulator: DB migration v2->v3 kept items; Settings section; setup form (guessing, server settings, error for an unreachable server,
  which also shows Angus Mail runs on Android); Google sign-in hands off to Google's UI (no Google account on the emulator, not completed).
- NOT verified yet: a real IMAP session (sync/read/reply/archive/delete). Running a local test mail server (GreenMail) was blocked by the
  sandbox and needs the user's OK, or a real mailbox. Gmail API needs the OAuth client from docs/runbooks/gmail-api-setup.md.

## 2026-11-06: IMAP verified end to end (emulator + local GreenMail test server)
- With the user's OK, ran GreenMail 2.1.15 on 127.0.0.1 (emulator reaches it as 10.0.2.2; IMAP 3143 / SMTP 3025, no TLS, test user).
- Verified on emulator, checked on the server with Python imaplib: account added through the setup form; 3 seeded mails synced into
  the Hub (plain, attachment, HTML+plain); reader shows subject, sender address, body and attachment name; opening sets \Seen on
  the server; Reply from the reader and quick Reply from the Hub list are delivered with "Re:" subject, quote, In-Reply-To/References,
  and a copy in Sent; Archive moves to Archive; Delete moves to Trash; Unread clears \Seen; a mail marked unread on the server shows
  unread in the Hub after the next sync.
- Fixed while testing: the reply box didn't take focus, so the keyboard didn't open (typing went to the home screen); Archive/Trash/Sent
  are now created when the server has none (as desktop clients do) instead of failing / deleting for good / skipping the Sent copy;
  Message-IDs ended in "@localhost" (spam filters penalise that), now use the sender's domain.
- Still not verified: TLS servers and real providers (Gmail/Yahoo app passwords), Gmail API (needs the OAuth client).

## 2026-11-06: Attachments, compose/forward, older mail, live push (emulator + GreenMail)
- User asked why not use the stock mail app: Android gives other apps no access to a mail app's mailbox or a way to open a
  specific message, so attachments/older mail/push have to come from the Hub's own server connection. New mail can be handed off
  (mailto:), so Compose offers "Use mail app" as well as sending from the connected account.
- Attachments: tap downloads into the cache (reused, pruned after a day) and opens with a viewer via FileProvider. IMAP and Gmail
  number attachments with one shared walk, so the list and the download always match.
- Compose (new mail, several recipients) and Forward (original attachments downloaded and re-attached; the mail-app hand-off is
  hidden for forwards with attachments since mailto: can't carry them). Sent copies go to Sent.
- Load older mail: per-account window 40 -> +40 (max 400); the button hides once the server has no older mail.
- Live mail while the launcher is started: IMAP IDLE (NOOP every 9 min, reconnect with backoff), else poll every 2 min (Gmail).
  Background stays on the 15-minute worker; real background push would need a foreground service with a permanent notification.
- Fixed: the Hub's 30-day age trim also deleted mail items, which the next sync re-added; mail now follows the account window.
- Verified on emulator against GreenMail (checked on the server): new mail appeared 1.9 s after sending without touching the phone;
  PNG attachment opened in Google Photos; forward delivered both attachments byte-identical; new mail to two recipients delivered to
  both; "Load older mail" synced all 47 and then hid; hand-off opened Gmail (no account on the emulator, not completed).
- Not verified: Gmail API paths (no OAuth client yet), TLS servers, IDLE on a real provider over mobile data.

## 2026-11-06: "Do all 4" - reliability, everyday mail, BB10 Hub extras, app id recommendation
- User: do all four groups of improvements; recommend an app id; Gmail sign-in, phone test and unit tests later; run the
  emulator in the background. Emulator now runs headless (`-no-window`), driven by adb.
- Reliability: new-mail notifications per account (grouped; off when a linked mail app notifies; tap opens the mail in the Hub
  reader); outbox for mail sent offline (retries with backoff when a network is back, permanent errors shown with Retry/Discard);
  compose drafts autosave and survive Home and app restarts; the Hub keeps exactly each inbox's newest window (mail deleted
  elsewhere leaves); IMAP UIDVALIDITY change reloads the account; Gmail sends over ~4 MB use the upload endpoint (multipart/related).
- Everyday mail: Reply all (Reply-To, To/Cc minus own address) with Cc/Bcc in compose; HTML mail in a locked-down WebView
  (no JS/file access; remote content blocked until "Show images"; links to the browser; mobile viewport added); conversations
  grouped in the list ("(2)") and shown as a thread in the reader; Hub search; paperclip icon (original artwork);
  Microsoft (Outlook/Hotmail/365) via OAuth PKCE + IMAP/SMTP XOAUTH2 (scopes/hosts from Microsoft docs, cited in the runbook).
- BB10: Priority Hub (long-press > Priority, star marker, Priority tab), contact photos with app badge, upcoming-events strip
  (CalendarContract, 36 h) with Allow/Hide and a Settings switch.
- App id: recommended `io.github.firmanserdana.bbdroid` (docs/DECISIONS.md); not applied until the user confirms.
- Fixed while testing: summary notification count; agenda strip loaded above the visible list (list now scrolls to it);
  row actions wrapped one letter per line ("Delete") -> FlowRow; title row pushed the time off-screen; search field didn't take focus;
  reply-all focused To instead of the message; Priority-empty text.
- Verified on emulator with GreenMail (checked on the server/in logs): DB v3->v4 migration; renumbered mailbox reload; 3 notifications
  grouped, tap opened the thread in the reader; reply all queued while the server was down ("waits in the outbox"), delivered to
  To+2 Cc with In-Reply-To after it came back (30 s retry); HTML newsletter rendered; tracking image: 0 requests until "Show images",
  then 1 (debug build allows cleartext to 10.0.2.2 only, for this test); agenda showed 2 events from a local calendar; search
  "kickoff" found both thread mails; Priority tab showed only the starred sender; draft survived force-stop.
- Not verified: Microsoft sign-in (no app registration), Gmail paths, contact photos (no contacts with photos on the emulator),
  TLS servers, phone. First swipe after an app restart is sometimes ignored on the emulator (seen twice; to investigate).

## 2026-11-06: Bug fixes and hardening
- Release builds were broken for mail: R8 removed the IMAP/SMTP providers that Angus Mail loads by name, so every sync failed
  with "imap" (debug builds hid it). Added app/proguard-rules.pro; verified a minified, signed release build syncs and sends
  on the emulator. Release now also shrinks resources.
- New-mail alerts never fired on Android 12 (the Note10's stock version): the code required POST_NOTIFICATIONS, which only
  exists from Android 13. Now checked only on 13+; the permission prompt too.
- Outbox: scheduling used REPLACE, which could cancel a running send and send the same mail twice; now APPEND_OR_REPLACE.
- Hub list grouping/filtering (JSON parsing of every item) moved off the main thread.
- No new-mail alert while the Hub is on screen (verified: 0 alerts on the Hub, 1 on Frames). Back closes Hub search before
  leaving the Hub; the keyboard's search key hides the keyboard; search state moved into the ViewModel.
- A draft from a removed account moves to the current account; WebView image blocking no longer reads a view property from
  the network thread; locale-aware date in quick settings (lint error NonObservableLocale).
- Lint: 0 errors (was 4).
- "First swipe ignored": not reproducible in 13 attempts at 1-6 s after cold start or reinstall. Both earlier cases came right
  after a reinstall, when Android restarts the home app; likely the swipe arrived before the window had focus. Recheck on the phone.

## 2026-12-24: Review fixes (security, reliability, performance, tests)
- Security/privacy: set `android:allowBackup="false"` and excluded all backup/transfer domains in `backup_rules.xml` and `data_extraction_rules.xml` so Hub items, mail bodies, drafts, outbox files and secrets stay on-device; added `isSafeMailUrl` (allows `http`, `https`, `mailto` only) and `request.hasGesture()` guard in `MailHtmlView`; added `onRelease` `WebView.destroy()`; serialized Microsoft OAuth token refresh per account.
- Reliability: preserved `messageId`/`references`/`threadId` across Gmail metadata-only syncs via `MailSync.mergeMeta`; replaced global sync mutex with per-account mutexes and re-checked account existence before DB writes (prevents zombie rows); avoided double-sync on push failure backoff; serialized `HubListenerService` on `Dispatchers.IO.limitedParallelism(1)`; switched `showHubRequests` to a conflated `Channel` so cold-start notification taps navigate to the Hub; hardened `Outbox.flush` with a mutex, generic exception isolation, and `purgeAccount`; skipped manual Sent append on Outlook/M365 and matched nested folder names (`f.name`); validated IMAP/SMTP ports `1..65535`; replaced `HubRepository.lastSend` with `ReplyResult` and made mail Delete/Archive/Mark-read operate on the full conversation.
- Performance/UX/build: gated Peek and Quick Settings overlays with `derivedStateOf` and `drawBehind` scrims; refreshed QS on pull start; moved `LauncherApps.Callback` reloads and `hubConversation` off the main thread; added `LruCache` for `PackageIcon`; bounded parallel Gmail fetches (`Semaphore(8)`); moved compose `sending` state into `HomeViewModel` and guarded draft discard; fixed Settings MS notification prompt timing and linked-app alert display; merged duplicate `android {}` blocks in `app/build.gradle.kts`; replaced hardcoded `dev.example.bbdroid.*` action/extra strings with `BuildConfig.APPLICATION_ID`; removed unused imports/tokens.
- Verified: `./gradlew testDebugUnitTest lintDebug assembleDebug` passed (29/29 unit tests including new `ListMovesAndHubKindTest`, `HubThreadTest`, and `MailLogicTest`; 0 lint errors).
- Installed and launched on the connected Galaxy Note 10 (`SM-N970F`, `d1`, `lineage_d1-user`, Android 15 / API 35, `BP1A.250505.005`, 1080×2280 at 356 dpi override): `adb install -r` succeeded, first `HomeActivity` launch `WaitTime: 3036 ms`, `Loaded 103 launchable activities` (6 app pages).
- Full unlocked smoke test & screenshots (`screencap`) at 356 dpi override: verified **App Grid** (103 apps / 6 pages), **Search** (query `"set"` → Settings + contacts prompt + web fallback), **Hub** (rail, tabs, access & agenda prompts), **Active Frames** (Play Store frame over dimmed wallpaper), **Edit Frames** bar, **Widget Picker**, **Settings** (corners preview, slider, toggles), and **Quick Settings** pull-down. Every screen rendered cleanly with zero clipping, overlap, or crashes. While Play Store updated apps live, `AppRepository` reloaded on a background thread without blocking the UI. No white line appears in the software framebuffer, confirming the Note 10's white OLED line is a hardware panel defect.
- Note 10 optimizations verified active: Always-On Display off (`doze_always_on=0`), `stay_on_while_plugged_in=3`, animation scales `0.5x`, background restriction (`RUN_ANY_IN_BACKGROUND: ignore`) for Instagram/LinkedIn/Reddit/Perplexity/OneDrive, and ART `speed-profile` compile on BBDroid (cold launch dropped from `3036 ms` to `649 ms`). Identified GMS sensor drainer from `dumpsys sensorservice`: `com.google.android.gms.personalsafety.ars.datacollection.SensorStreamer` holding `LSM6DSO Acceleration Sensor`. Updated `docs/DEVICE.md` (no serial/IMEI).
- Second-pass polish: precomputed Hub priority item keys off the main thread (`hubPriorityKeys`), fixed `sendCompose` draft-discard keystroke race, evicted `packageIconCache` on package updates, cleared `HubReader.kt` `!!` compiler warnings, and fixed `LocalContextResourcesRead`, `AutoboxingStateCreation`, and `UnusedResources` lint warnings (`mipmap-anydpi-v26` kept — AAPT2 requires `v26` for `<adaptive-icon>`). Verified `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` (29/29 tests, 0 lint errors, R8 minified release build + `lintVitalRelease` passed). Re-installed debug APK on Note 10 and ran `bg-dexopt-job` (154 s); reset `stay_on_while_plugged_in=0` and opened Screen lock setup.

## 2026-12-24: Architecture, Room schema, applicationId, KTX, E2E & Note 10 benchmarks
- `applicationId` switched from `dev.example.bbdroid` to `io.github.firmanserdana.bbdroid` (Kotlin namespace kept `dev.example.bbdroid`); updated `README.md`, `CLAUDE.md`, `docs/DECISIONS.md`, and both OAuth runbooks.
- Dependencies updated in `gradle/libs.versions.toml` (`agp 9.5.3`, `activityCompose 1.13.1`, `coreKtx 1.20.0`, `lifecycle 2.11.1`; `composeBom` kept at `2026.09.00` because `2026.12.00` requires `compileSdk 37.1`).
- Room: enabled `exportSchema = true` (exported `app/schemas/dev.example.bbdroid.data.hub.HubDatabase/4.json`), removed `fallbackToDestructiveMigration`, exposed migrations `internal` for testing.
- Architecture: extracted `HubController` from `HomeViewModel`; grouped `HubUi` into `HubFilterState`, `HubReaderState`, `HubMailState`, and `HubAgendaState` (all marked `@Stable`, plus `QsUi`).
- KTX cleanup: replaced manual `edit().apply()`, `Uri.parse()`, and `Bitmap.createBitmap()` across the codebase; lint warnings dropped from `41` to `9` (`0` errors, `0` `UseKtx`).
- UI-thread jank fixes: added synchronous `AppRepository.cachedIcon()` fast path so `AppIconImage` renders cached tiles without flashes or coroutine churn; moved `QuickSettings.refresh()` Binder IPCs onto a serial IO dispatcher.
- Tests on host + Note 10 (`SM-N970F`, LineageOS Android 15):
  - Unit tests: **29/29 passed**.
  - Instrumented tests (`connectedDebugAndroidTest` on `SM-N970F`): **5/5 passed** (`HubDatabaseMigrationAndDaoTest` v1→v4 migration + DAO CRUD/retention; `MailAndSecurityInstrumentedTest` Keystore AES-GCM, JSON round-trips, `htmlToText`, `Outbox.purgeAccount`).
  - E2E UI flow on Note 10: Search `"Settings"` → launched Settings → confirmed **Settings** Active Frame → Edit Frames → BBDroid Settings toggles (Round/Square/Soft, Monochrome/Colour) → Hub → Quick Settings → Back; 0 crashes/errors in `logcat`.
- Performance benchmarks on `SM-N970F` (`1080×2280`, `356` dpi override, `speed-profile` compiled):
  - APK size: `35 MB` (debug) → **`3.7 MB`** (R8 minified release).
  - Cold start (5×): debug `746–853 ms` (median `773 ms`); **R8 release `289–416 ms` (median `315 ms`)**.
  - Frame jank (8 rapid swipes + 2 QS pulls + Search): debug before `35/273 (12.82%, p90=32ms, p95=77ms, p99=150ms)` → debug after `25/294 (8.50%, p90=26ms, missed vsync 11→3)` → **R8 release `10/325 (3.08%, p50=6ms, p90=16ms, p95=17ms, p99=81ms, GPU p99=12ms)`**.
  - Memory (`TOTAL PSS`): debug `234.7 MB` → **R8 release `139.9 MB`** (Native `33.3 MB`, Dalvik `20.8 MB`, Graphics `63.4 MB`, `10` Views, `0` WebViews).
  - Steady-state idle: **`0.0%` CPU**, `0` wakelocks, `0` jobs.

## 2026-12-24: Tier 2 priv-app live Active Frame previews & module packaging
- Added optional Tier 2 privileged permissions in `AndroidManifest.xml` (`MANAGE_ACTIVITY_TASKS`, `READ_FRAME_BUFFER`, `START_TASKS_FROM_RECENTS`, `REMOVE_TASKS`, `BIND_APPWIDGET` with `tools:ignore="ProtectedPermissions"`).
- Added `RecentsRepository` (reflection on `ActivityTaskManager.getService()` / `getRecentTasks` / `getTaskSnapshot` with Android 14–16 2-arg/3-arg fallback, safe `HardwareBuffer.close()`, `LruCache`, `startActivityFromRecents`, `removeTask`) and `RecentFrameCard` in `FramesPage.kt`; automatically falls back to Tier 1 icon/Hub cards when unprivileged. Shows live status in Settings > Permissions.
- Added shared `rom/privapp/` configs (`privapp-permissions-*.xml`, `hiddenapi-package-whitelist-*.xml`, LineageOS Soong `Android.bp`), `scripts/privapp/build-module.sh` (universal Magisk/KernelSU/APatch systemless module packager), and `docs/runbooks/privapp-install.md`.
- Verified: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease connectedDebugAndroidTest` passed (**31/31 unit tests** including `RecentsSelectionTest`, **5/5 instrumented tests** on `SM-N970F`, 0 lint errors, R8 release build passed); built `build/outputs/privapp/bbdroid-privapp-module.zip` (`1.9 MB`); installed signed R8 release APK on `SM-N970F` and verified clean startup in unprivileged fallback mode (0 errors in `logcat`). Note 10 currently has no root manager (`su`/Magisk/KernelSU/APatch), so actual module flashing is left to the user per runbook.

## 2026-12-24: Live TaskSnapshot Active Frames verified on Note 10 via KernelSU-Next
- Note 10 kernel (`4.14.356-FrEeRuNnErKeRnEl-v2.5-r2+`) already includes `CONFIG_KSU=y`, `CONFIG_KSU_SUSFS=y`, and `CONFIG_KSU_SUSFS_HAS_MAGIC_MOUNT=y`. Installed matching **KernelSU-Next v1.0.6 (`12490`)** (`Working <LTS>`, `SELinux: Enforcing`, `Mount system: Magic_Mount`, `SuSFS: v1.5.7 (NON-GKI)`).
- Fixed three real-device Android 15 systemless `priv-app` issues:
  1. Disabled APK Signature Scheme v4 (`--v4-signing-enabled false` + remove `.idsig`) in `scripts/privapp/build-module.sh` so `PackageManager` stops rejecting the mounted APK with `VerityUtils: Failed to measure fs-verity, errno 13`.
  2. Added static RRO overlay `rom/privapp/recents-overlay/` (`BBDroidRecentsOverlay.apk`, compiled/aligned/signed in `build-module.sh` and added to `rom/privapp/Android.bp`) setting `android:string/config_recentsComponentName` to `io.github.firmanserdana.bbdroid/dev.example.bbdroid.ui.HomeActivity`. Required because Android 15 marks `MANAGE_ACTIVITY_TASKS` and `READ_FRAME_BUFFER` as `signature|recents` and `REMOVE_TASKS` as `signature|recents|role` (previously held by `PixelConfigOverlayCommon.apk` → `NexusLauncher`).
  3. Disabled KernelSU-Next's global **Umount modules** default (otherwise KernelSU unmounts `/system/priv-app/BBDroid/BBDroid.apk` from BBDroid's own process, causing `NullPointerException: Resources.getAssets()`).
- Polished `RecentsRepository.kt`: removed unnecessary safe call on `info.baseIntent.component`, added full-res fallback when low-res `getTaskSnapshot` returns `null`, and logged snapshot failures at `Log.w`. Updated `docs/runbooks/privapp-install.md` with the RRO overlay, Quickstep trade-off, and KernelSU-Next `Umount modules` note.
- Verified on `SM-N970F` (`lineage_d1-user`, Android 15 / API 35):
  - `pm path io.github.firmanserdana.bbdroid` → `package:/system/priv-app/BBDroid/BBDroid.apk`
  - `cmd overlay lookup android android:string/config_recentsComponentName` → `io.github.firmanserdana.bbdroid/dev.example.bbdroid.ui.HomeActivity` (`STATE_ENABLED`)
  - All 5 permissions `granted=true`: `MANAGE_ACTIVITY_TASKS`, `READ_FRAME_BUFFER`, `START_TASKS_FROM_RECENTS`, `REMOVE_TASKS`, `BIND_APPWIDGET`
  - Live `TaskSnapshot` previews visually confirmed via `screencap` in Active Frames (Google Play Store, Clock, Settings, Photos, etc.); tapping the Settings frame resumed `com.android.settings/.homepage.SettingsHomepageActivity` via `startActivityFromRecents`; `KEYCODE_HOME` returned to BBDroid; **Settings → Permissions** reads `Live app frame previews (priv-app): active`. Zero crashes or errors in `logcat -d -s BBDroid AndroidRuntime`.

## 2026-12-24: Built-in QuickstepService restores swipe-up & quick-switch on Note 10
- **Root cause:** With `navigation_mode=2` (gesture navigation) and `config_recentsComponentName` pointing to BBDroid, SystemUI's `OverviewProxyService` stayed `isConnected=false, mBound=false, mIsEnabled=false` because BBDroid did not expose `android.intent.action.QUICKSTEP_SERVICE`, disabling bottom-edge swipe-up.
- **Fix:**
  - Added compile-only `:hidden-stubs` module (`InputChannel`, `InputMonitor`, `BatchedInputEventReceiver`, `InputManagerGlobal`) wired via `compileOnly(project(":hidden-stubs"))` and R8 `-keep`/`-dontwarn` rules.
  - Added `BottomGestureDetector` (pure, unit-tested; ignores `ACTION_DOWN`, respects `QuickStepContract` sysui blocking flags, keeps `homeResumed` bottom bar & Peek diagonal free) and `QuickstepService` (`IOverviewProxy` binder handling verified Android 15 transaction codes `7`/`8`/`13`/`17`, `monitorGestureInput`, `pilferPointers` only after threshold, `goHome`, and horizontal recent-task quick-switch).
  - Declared `MONITOR_INPUT`, `STATUS_BAR_SERVICE`, and `START_ACTIVITIES_FROM_BACKGROUND` in `AndroidManifest.xml` and `rom/privapp/privapp-permissions-io.github.firmanserdana.bbdroid.xml`.
  - Marked `QuickstepService` `android:directBootAware="true"` after discovering `OverviewProxyService.updateEnabledAndBinding()` queries `resolveServiceAsUser(..., MATCH_SYSTEM_ONLY, userId)` during early boot before unlock (without `directBootAware`, `mIsEnabled` stayed `false` until manually started).
  - Added `BottomGestureDetectorTest` covering edge zones, thresholds, blocked sysui flags, horizontal quick-switch, and `homeResumed` BottomBar/Peek guards.
- **Verified:**
  - Host: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` passed; rebuilt & flashed module via KernelSU-Next (`Flash success`, no `.idsig` files).
  - Note 10 (`SM-N970F`, Android 15): all 8 priv-app permissions `granted=true`; after reboot, `OverviewProxyService` reports **`isConnected=true, mIsEnabled=true, mBound=true, mCurrentBoundedUserId=0`** automatically.
  - End-to-end gesture checks: bottom-edge swipe up from Settings → BBDroid `HomeActivity`; bottom-edge swipe right from Clock → resumed Settings; inside BBDroid, swipe left to App Grid → bottom-edge swipe up → returned to Active Frames with live `TaskSnapshot` previews (`screencap` verified). Zero BBDroid/OverviewProxyService errors in `logcat`.

## 2026-12-24: Gesture pill feedback, haptics, and BottomBar swipe-up fix
- Fixed `HomeScreen.kt`: straight swipe-up on the bottom bar from the App Grid was previously intercepted by `peeking = true` (making `goHome()` unreachable); now Peek requires `dx > swipeThresholdPx * 0.45f`. Also wrapped `goHome` with `rememberUpdatedState` for `homePressed` collection.
- Added visible/tactile feedback: subtle white bottom gesture handle pill (`108×4 dp`, lifts and highlights cyan while dragging) below `BottomBar`, plus `VibrationEffect.EFFECT_TICK` (`VIBRATE` permission) in `QuickstepService` when `GO_HOME`/`SWITCH_*` fires.
- Widened `BottomGestureDetector` edge zones (`EDGE_HEIGHT_DP = 48f`, `HOME_EDGE_HEIGHT_DP = 32f`) and lowered `SWIPE_UP_THRESHOLD_DP = 36f` for easier thumb swipes at 356 dpi override; added `Quickstep gesture: ...` logging.
- Verified: `./gradlew testDebugUnitTest lintDebug` and `assembleRelease` passed; module rebuilt and flashed via KernelSU-Next (`Flash success`, no `.idsig`); on `SM-N970F` after reboot: `OverviewProxyService` `isConnected=true, mIsEnabled=true, mBound=true`, Settings thumb swipe (`y=2190→1700`) logged `Quickstep gesture: GO_HOME (homeResumed=false)` and returned to `HomeActivity`, App Grid `BottomBar` straight swipe (`y=2160→1700`) returned to Active Frames, pill rendered cleanly (`screencap` verified), zero BBDroid/SystemUI crashes.

## 2026-12-24: Post-Tier 2 items implemented & verified on Note 10
- **Per-app KernelSU-Next App Profile:** Rebuilt and flashed `bbdroid-privapp-module.zip` (`Flash success`, no `.idsig`). Set BBDroid (`io.github.firmanserdana.bbdroid`) App Profile to **Custom** (Superuser OFF, **Umount modules = OFF**) and turned global **Umount modules = ON**. Verified after reboot: BBDroid launches cleanly with zero `NullPointerException`, all **9** priv-app permissions `granted=true` (including `INTERNAL_SYSTEM_WINDOW`), `OverviewProxyService` `isConnected=true, mIsEnabled=true, mBound=true`, and zero Revolut crashes in `logcat`.
- **Interactive BB10 minimize animation & live overlay:** Added `bb_home_enter.xml` / `bb_app_minimize_exit.xml`, `Modifier.animateItem()` on Active Frame cards, `BottomGestureDetector.dragUpProgress`, and `SwipeUpOverlay` (`TYPE_NAVIGATION_BAR_PANEL`, non-touchable, detached when idle). Declared `INTERNAL_SYSTEM_WINDOW` in `AndroidManifest.xml` and `privapp-permissions-*.xml`. Verified on Note 10: mid-drag `screencap` shows the rising white bar with soft cyan glow above Settings; swipe-up returns to `HomeActivity` with zero `WindowManager`/`BadToken`/`SecurityException` errors.
- **Optional swipe-up on Active Frames → App Grid:** Added `HomePages.swipeUpTarget`, `swipeUpToApps` (`HomeViewModel` + `LayoutBackup`), `EXTRA_FROM_SWIPE_UP` wiring (`HomeActivity` / `QuickstepService` / `HomeScreen`), and **Settings → Gestures → Swipe up on Active Frames** (`Stay on Frames` / `Open Apps`). Verified live round-trip on Note 10 (toggled `Open Apps` → Active Frames swipe-up opened App Grid → swipe-up returned to Active Frames; restored default `Stay on Frames`).
- **Hub Notification Access & Mail readiness:** Enabled `HubListenerService` via `cmd notification allow_listener` (`Hub listener connected`); confirmed `Notification Access is on`, all 3 mail account choices, and `Add email account` form render cleanly on Android 15 `priv-app`.
- **Battery soak baseline & screen lock:** Added `scripts/device/battery-soak-check.sh` and reset `batterystats`/`gfxinfo` baseline on Note 10 (`0%` CPU, `0` app wakelocks, `0` WebViews, `TOTAL PSS: 333 MB` while holding live `TaskSnapshot` bitmaps). Note: test `TOTAL PSS` was taken immediately after switching across Settings/Apps/Mail; re-run `./scripts/device/battery-soak-check.sh` after 24 h of normal use. Reset `svc power stayon false` and launched `SET_NEW_PASSWORD` for the user to set their own PIN/biometric lock.
- **Tests & builds:** `./gradlew testDebugUnitTest lintDebug` (new `dragUpProgress` and `swipeUpTarget` tests in `BottomGestureDetectorTest`) and `assembleRelease` passed (`BUILD SUCCESSFUL`).

## 2026-12-24: Universal single-APK support (No Root, Usage Access, Shizuku, Root priv-app)
- Verified on Android 15 (`SM-N970F`) that `com.android.shell` (`uid=2000`, used by Shizuku via Wireless Debugging without root) holds `MANAGE_ACTIVITY_TASKS`, `READ_FRAME_BUFFER`, `START_TASKS_FROM_RECENTS`, `REMOVE_TASKS`, and `INTERNAL_SYSTEM_WINDOW` (`granted=true`).
- Added `dev.rikka.shizuku:api:13.1.5`, `dev.rikka.shizuku:provider:13.1.5`, and `org.lsposed.hiddenapibypass:hiddenapibypass:6.1` with R8 keep/dontwarn rules in `app/proguard-rules.pro`.
- Declared optional `PACKAGE_USAGE_STATS` in `AndroidManifest.xml` for non-root, non-Shizuku all-apps recent tracking.
- Upgraded `RecentsRepository.kt` to auto-select between 4 modes (`PRIV_APP`, `SHIZUKU`, `USAGE_STATS`, `LAUNCHER_ONLY`):
  - `PRIV_APP`: direct `ActivityTaskManager.getService()` (unchanged).
  - `SHIZUKU`: `ShizukuBinderWrapper` + `HiddenApiBypass` around `activity_task` service for live `TaskSnapshot` previews, `startActivityFromRecents`, and `removeTask` completely without root.
  - `USAGE_STATS`: `UsageStatsManager.queryUsageStats` (last 24 h) filtered by launchable packages and dismiss timestamps.
  - `LAUNCHER_ONLY`: clean fallback to BBDroid-tracked frames + widgets.
- Wired reactive `recentsMode`, `shizukuRunning`, and Shizuku binder/permission listeners into `HomeViewModel.kt`, and updated `SettingsScreen.kt` **Permissions** to show live status and one-tap **Shizuku** / **Usage access** setup.
- Added `scripts/build-apk.sh` (builds, signs without `.idsig`, and verifies `build/outputs/apk/BBDroid-release.apk`). Updated `README.md` (No Root vs Shizuku vs Root comparison table) and `docs/runbooks/privapp-install.md`.
- Added `resolveRecentsMode` and `selectUsagePackages` unit tests in `RecentsSelectionTest.kt`.
- Verified:
  - Host: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` passed; `scripts/build-apk.sh --skip-build` produced `BBDroid-release.apk` (`3.8 MB`, `apksigner verify` passed); `scripts/privapp/build-module.sh --skip-build` produced `bbdroid-privapp-module.zip` (`1.9 MB`, no `.idsig`).
  - Note 10 (`SM-N970F`, `lineage_d1`, Android 15): flashed updated universal module via KernelSU-Next (`Flash success`), rebooted cleanly (`deviceLocked=0` throughout); all 9 priv-app permissions `granted=true`, `OverviewProxyService` `isConnected=true, mIsEnabled=true, mBound=true`, Settings reads `Live app frame previews (priv-app / root): active` and `Quickstep swipe-up overlay (priv-app): active`, Hub ingested Gmail notification in `228 ms`, zero crashes in `logcat`.
  - Not yet verified on a separate unrooted device: live Shizuku Wireless Debugging runtime path and Usage access UI flow (unit-tested and build-verified; needs an unrooted install to test live).

## 2026-12-24: App action sheet, hardware keyboard, adaptive grid, Hub badge & Close all
- Added pure domain helpers + unit tests (`LauncherPolishTest`):
  - `GridSpec.forScreen(widthDp, heightDp)`: adapts App Grid & Active Frames for tall phones (`4×5`, `0.62f`), compact/square displays like Unihertz Titan 2 Elite (`4×3`/`4×4`, `0.85f`), and wide landscape (`6×3`, `4` frame columns, `0.90f`).
  - `AppGridOrder.apply`: pinned apps first (in pin order) and hidden apps excluded; persisted in prefs and `LayoutBackup`.
  - `HardwareKeyRouter.route`: BB10-style hardware type-to-search (letters/digits), `Ctrl+H` (open Hub), `Escape` (dismiss overlays/return home), and `DPAD_LEFT`/`RIGHT` page navigation.
- Added **App Grid long-press `AppActionSheet`** (`HomeComponents.kt` + `AppRepository` helpers): **Pin to top / Unpin from top** (with cyan border/dot indicator), **App info**, **Hide from App Grid** (with unhide manager in Settings > Look), and **Uninstall** for non-system apps.
- Added **Hub unread dot** on the Hub mark in `PageIndicator` when unread items exist off-Hub, and **Close all** action in Active Frames `EditBar` (`HomeViewModel.closeAllFrames()`).
- Added `@Suppress("DEPRECATION")` on `RecentsRepository.hasUsageAccess()` to silence the SDK 37 `unsafeCheckOpNoThrow` warning.
- Verified:
  - Host: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease`, `scripts/build-apk.sh --skip-build` (`3.8 MB`), and `scripts/privapp/build-module.sh --skip-build` (`1.9 MB`, no `.idsig`) all passed (`BUILD SUCCESSFUL`).
  - Note 10 (`SM-N970F`, `lineage_d1`, Android 15): flashed updated module via KernelSU-Next (`Flash success`), rebooted cleanly; verified `KEYCODE_S` opened Search pre-filled with `"s"` showing Settings, `KEYCODE_ESCAPE` closed Search, **Edit Frames** showed red **Close all** button (`screencap` verified), App Grid long-press opened `AppActionSheet` (`screencap` verified), and **Pin to top / Unpin from top** moved `AetherSX2` to slot #1 and cleanly restored it.

## 2026-12-25: GitHub Release v0.10.1 & release workflow
- Added `.github/workflows/release.yml` to run `./gradlew testDebugUnitTest lintDebug assembleRelease`, package both `BBDroid-release.apk` and `bbdroid-privapp-module.zip` plus `SHA256SUMS.txt`, and publish a GitHub Release automatically on any `v*` tag (supports optional `BBDROID_KEYSTORE_BASE64` secrets, falling back to a generated debug keystore when unset).
- Added a **Downloads (GitHub Releases)** section in `README.md`.
- Published GitHub Release **`v0.10.1`** with `BBDroid-release.apk`, `bbdroid-privapp-module.zip`, and `SHA256SUMS.txt` (built from `5eab0e8`).

## 2026-12-25: Transparent App Grid, PageIndicator & BottomBar (wallpaper behind Home)
- Enabled `android:windowShowWallpaper="true"` in `themes.xml` so the system wallpaper attaches immediately from cold start (dynamically cleared when **Wallpaper behind Home** is turned off).
- Added translucent glass tokens (`IconTopGlass`, `IconBottomGlass`, `IconBorderGlass`, `iconGlassBrush`, `bottomBarScrim`) in `Theme.kt`.
- Updated `AppGridPage`, `AppTile`, `PageIndicator`, and `BottomBar` in `HomeComponents.kt` to accept `transparent: Boolean`: transparent backgrounds, dark-glass icon tiles with faint hairline borders, crisp shadowed white app labels over bright wallpapers, and translucent white bar icons/inactive dots. Turning **Wallpaper behind Home** off restores the classic opaque dark BB10 colors (`BB.Background`, `BB.GridBackground`, `BB.BarBackground`).
- Lightened the root wallpaper scrim in `HomeScreen.kt` from `0.45f` to `0.25f`, applied `BB.bottomBarScrim` behind the bottom chrome when wallpaper is enabled, and kept `HubPage`, `SearchPanel`, `SettingsScreen`, and `AppActionSheet` opaque for readability.
- Updated Settings label/description in `SettingsScreen.kt` to **Wallpaper behind Home** (same `KEY_WALLPAPER` pref/backup key).
- Verified:
  - Host: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease`, `./scripts/build-apk.sh --skip-build` (`3.8M`, `apksigner verify` passed), and `./scripts/privapp/build-module.sh --skip-build` (`1.9M`, `0` `.idsig` files) all passed (`BUILD SUCCESSFUL`).
  - Note 10 (`SM-N970F`, `lineage_d1`, Android 15): flashed updated `bbdroid-privapp-module.zip` via KernelSU-Next UI (`Flash success`), rebooted normally (`OverviewProxyService`: `isConnected=true, mIsEnabled=true, mBound=true`, zero crashes in `logcat`), and visually inspected `screencap` screenshots of Active Frames, App Grid, and Hub — wallpaper shows clearly through Active Frames, App Grid, PageIndicator, and BottomBar with readable glass tiles and shadowed labels, while Hub remains opaque and high-contrast.
- Bumped version to `0.10.2` (`versionCode = 2`) and published GitHub Release **`v0.10.2`** with `BBDroid-release.apk`, `bbdroid-privapp-module.zip`, and `SHA256SUMS.txt`.

## 2026-12-25: Configurable per-surface transparency (App Grid, Active Frames, Hub) & README update
- Added `BBTransparency` + `LocalBBTransparency` (`ui/theme/Transparency.kt`) with independent 0–100% transparency controls for **App Grid & Bar**, **Active Frames**, and **Hub**, plus **Solid** (`0/0/0`), **Glass** (`75/25/25`, default), and **Clear** (`92/55/65`) quick presets. All values clamp safely with readable floors for icon tiles, frame strips, frame contents, Hub header, and Hub account rail; turning **Wallpaper behind Home** off forces classic opaque dark BB10 colors everywhere.
- Persisted `launcher_transparency`, `frames_transparency`, and `hub_transparency` in `HomeViewModel` and `LayoutBackup`.
- Wired `LocalBBTransparency` into:
  - `HomeScreen.kt`: transparent root `Box` when wallpaper is enabled (so each page owns its own transparency) + gradient bottom chrome scrim scaled by `launcherBgAlpha`/`bottomScrimBottomAlpha`.
  - `HomeComponents.kt`: dynamic `GridBackground` alpha, translucent glass icon tile alpha, and shadowed white labels when `launcherTranslucent`.
  - `FramesPage.kt`: skips elevation shadow while translucent (prevents dark box artifacts), applies `frameBgAlpha` / `frameStripAlpha` / `frameContentAlpha` (including hosted `AppWidgetHostView.alpha`), and styles empty-state text for wallpaper.
  - `HubPage.kt` & `HubReader.kt`: dynamic `hubBgAlpha`, `hubHeaderAlpha`, `hubRailAlpha`, transparent default row/rail backgrounds, subtle translucent dividers, brighter secondary text and shadowed titles when `hubBgAlpha < 0.70f`.
  - `SettingsScreen.kt`: **Solid / Glass / Clear** preset chips + 3 `BBSlider` rows with percentage readouts under **Settings → Look → Transparency**.
- Added `TransparencyTest` (`ui/theme/TransparencyTest.kt`) covering wallpaper-off override, `0f`/`1f` readable floors, clamping, and preset matching.
- Updated `README.md` (**How it works** and **Status**) to reflect adaptive grid, hardware keyboard shortcuts, pin/hide/uninstall, Close all, live `TaskSnapshot` previews, Quickstep swipe-up, and per-surface transparency controls.
- Verified:
  - Host: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` (**48/48 unit tests passed**, 0 lint errors), `./scripts/build-apk.sh --skip-build` (`3.8M`), and `./scripts/privapp/build-module.sh --skip-build` (`1.9M`, `0` `.idsig` files) all passed.
  - Note 10 (`SM-N970F`, `lineage_d1`, Android 15): flashed updated `bbdroid-privapp-module.zip` via KernelSU-Next UI (`Flash success`), rebooted normally (`OverviewProxyService`: `isConnected=true, mIsEnabled=true, mBound=true`, zero crashes in `logcat`), and visually inspected `screencap` screenshots across **Glass** (`Active Frames`, `App Grid`, `Hub`), **Settings → Look → Transparency**, **Clear** (`Active Frames`, `App Grid`, `Hub`), and **Solid** (`App Grid`), then restored **Glass**. Every surface visibly updates transparency with crisp, readable text and zero artifacts.
- Bumped version to `0.10.3` (`versionCode = 3`) and published GitHub Release **`v0.10.3`** with `BBDroid-release.apk`, `bbdroid-privapp-module.zip`, and `SHA256SUMS.txt`.

## 2026-12-25: Memory, TaskSnapshot, Binder IPC & Compose performance optimizations
- **`RecentsRepository.kt`:** Downscaled `TaskSnapshot` bitmaps to max `900 px` long edge (`computeScaledSize` + immediate `recycle()` of full-res intermediate copy), shrunk `thumbnailCache` (`16` → `8` `CachedSnapshot`), reused unchanged snapshots when `index > 0` and `lastActiveTime` matches, evicted dropped tasks, parallelized dirty snapshot fetches via `async`/`awaitAll`, cached reflected `Method` handles, and marked `RecentFrame` `@Immutable`.
- **`AppRepository.kt` & `HubPage.kt`:** Changed `onPackageChanged` to targeted per-package cache eviction (`evictPackage`, `clearPackageIconCache(pkg)`) instead of `evictAll()`. Added background `prewarmIcons` (`Dispatchers.IO.limitedParallelism(2)`, triggered from `HomeScreen` after initial composition) for the first 40 grid icons.
- **Binder IPC & ViewModel:** Removed redundant `quickSettings.refresh()` from `HomeActivity.onResume()`, added `recentsJob?.cancel()` coalescing in `HomeViewModel.refreshRecents()`, and moved `frameHub` grouping off the main thread into `HubController` (`Dispatchers.Default`, `@Immutable FrameHub`).
- **Compose allocations & recomposition scopes:** Switched `LaunchTracker.modifier` from `onGloballyPositioned` to `onPlaced`; cached `iconTileBrush`, `frameBrush`, `bottomChromeBrush`, `labelShadowStyle`, and `hubTitleStyle` directly on `BBTransparency`; `remember`ed `HubFilterState`/`HubReaderState`/`HubMailState`/`HubAgendaState`/`HubUi`/`QsUi`; collected `hub.unread` & `hub.frameHub`; extracted `HomeBottomChrome` so bottom-bar drag ticks never recompose `HomeScreen`/`HorizontalPager`; cached `groupedItems` day headers & `formattedTime` in `HubPage`; added `contentType` to `FramesPage` and `HubPage` lazy lists.
- **Tests:** Added `computeScaledSizeDownscalesOnlyWhenNeeded` in `RecentsSelectionTest.kt`.
- **Verified:**
  - Host: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` (all tests passed, 0 lint errors), `./scripts/build-apk.sh --skip-build` (`3.8M`), and `./scripts/privapp/build-module.sh --skip-build` (`1.9M`, `0` `.idsig` files) all passed.
  - Note 10 (`SM-N970F`, `lineage_d1`, Android 15): flashed via KernelSU-Next UI (`Flash success`), rebooted cleanly (`OverviewProxyService`: `isConnected=true, mIsEnabled=true, mBound=true`, zero BBDroid crashes in `logcat`), visually inspected `screencap` screenshots (`Frames`, `App Grid`, `Hub` — zero regressions/blurriness).
  - Benchmark (10 horizontal swipes + 2 QS pulls + 2 Active Frame launches/returns):
    - `TOTAL PSS`: `325.6 MB` → **`181.7 MB`** (`−44.2%`)
    - `Native Heap`: `109.2 MB` → **`66.1 MB`** (`−39.5%`)
    - `Janky frames`: `12.23% (92/752)` → **`4.74% (22/464)`** (`−61.2%`)
    - `Janky frames (legacy)`: `31.12%` → **`23.49%`**
    - Frame percentiles: `p50` `17→10 ms`, `p90` `34→32 ms`, `p95` `57→34 ms`, `p99` `150→42 ms`
    - `Slow UI thread`: `89` → **`16`** (`−82.0%`), `Missed Vsync`: `11` → **`4`** (`−63.6%`)
- Bumped version to `0.10.4` (`versionCode = 4`), added the **v0.11+ Roadmap** to `docs/PLAN.md`, created **`AGENTS.md`** (and linked from `CLAUDE.md`), and published GitHub Release **`v0.10.4`** with `BBDroid-release.apk`, `bbdroid-privapp-module.zip`, and `SHA256SUMS.txt`.

## 2026-12-26: Implemented all 7 v0.11+ roadmap items
- **1. App Grid Folders, Badges, Density & Sort:** Added `AppFolder`, `AppSortMode` (`A–Z` / `Most used`), `GridSlot`, `AppGridOrder.buildSlots`, `GridDensity` (`Auto`, `4×5`, `4×6`, `5×5`), Hub unread cyan badges on `AppTile` & `FolderTile`, `FolderSheet` (grid, rename, delete, remove member), and `AppActionSheet` folder creator; launch counts persisted in prefs and folders/density/sort backed up in `LayoutBackup`.
- **2. Backdrop Blur, Accent & Solid Status-Bar Inset:** Added `BBAccent` presets (`BB Cyan`, `Emerald`, `Amber`, `Crimson`, `Violet`, `System` Dynamic Color) with reactive `BB.Accent`, optional Android 12+ `window.setBackgroundBlurRadius` (`Off` / `Soft` / `Strong`), and solid root `Box` when all surfaces are at `0%` transparency.
- **3. Active Frames Upgrades:** Added `MediaFrameRepository` (`MediaSessionManager` live Now Playing frame with album art & play/pause/skip controls), pinned favorite frames (anchored first, protected from `Close all`, star toggle in edit mode), and edit-mode vertical swipe-to-close with haptic feedback.
- **4. Hub Power Features:** Added `HubSnooze` + `HubSnoozeWorker` (`WorkManager`, `1 hour` / `Tonight (20:00)` / `Tomorrow (09:00)`), snoozed count/show/wake-all banner, `Unread` filter tab, saved Hub filter views (`+ Save`, long-press to remove), and configurable left-to-right row swipe action (`Off` / `Mark read` / `Snooze 1h` / `Delete`).
- **5. Hardware Keyboard Speed-Dial & Search Instant Actions:** Added `HardwareKeyAction.SpeedDial` (long-press or `Alt + A–Z`, assignable from `AppActionSheet`) and `InstantAction` (safe recursive-descent arithmetic evaluator, `call`, `mail`, and quick toggles) rendered in `SearchPanel`.
- **6. System-Wide Edge Peek & QS Customization:** Added `GestureAction.PEEK_HUB` + `EdgePeekOverlay` (`TYPE_NAVIGATION_BAR_PANEL = 2024`, gated by `INTERNAL_SYSTEM_WINDOW` and `Settings → Gestures → System-wide Peek`), plus `QsTileId` (11 tiles, toggle visibility & reorder in Settings → Quick settings).
- **7. Engineering & Release Polish:** Added curated `app/src/main/baseline-prof.txt`, on-demand GitHub Releases `UpdateChecker` (`Settings → About → Check for updates`), and `docs/runbooks/release-signing.md`.
- **Tests:** Added `InstantActionTest`, `QsTileIdTest`, `UpdateCheckerTest`, `HubSnoozeTest`, plus new cases in `LauncherPolishTest` and `BottomGestureDetectorTest`.
- **Verified:**
  - Host: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` (all tests passed, 0 lint errors, `baseline-prof.txt` compiled via `compileReleaseArtProfile`), `./scripts/build-apk.sh --skip-build` (`3.9M`), and `./scripts/privapp/build-module.sh --skip-build` (`1.9M`, `0` `.idsig` files) all passed.
  - Note 10 (`SM-N970F`, `lineage_d1`, Android 15): flashed via KernelSU-Next UI (`FLASH_SUCCESS_VERIFIED`), rebooted cleanly (`versionCode=4`, `versionName=0.10.4`, `OverviewProxyService`: `isConnected=true, mIsEnabled=true, mBound=true`, zero BBDroid crashes in `logcat`).
  - Visually verified `screencap` screenshots: Active Frames, App Grid page 1 & page 2 (**Gmail `23`** and **Google `2`** unread cyan badges), Hub (**`Unread`** tab + translucent list), Search Instant Action (**`25*4` → `= 100`**), and Settings (**Grid size**, **App sort order**, **Swipe right on Hub row**).
  - Quick Note 10 sanity benchmark: `TOTAL PSS: 146.9 MB`, `Native Heap: 28.3 MB`, `Graphics: 76.6 MB`, `Janky frames: 5.21% (15/288)`, `p50: 16ms`, `p90: 32ms`, `p95: 34ms`, `Missed Vsync: 2`, `Slow UI thread: 9`.
- Bumped version to `0.11.0` (`versionCode = 5`), updated `AGENTS.md` + added `.github/copilot-instructions.md`, and published GitHub Release **`v0.11.0`** with `BBDroid-release.apk`, `bbdroid-privapp-module.zip`, and `SHA256SUMS.txt`.

## 2026-12-26: Review of launcher and system side, bug fixes
- **System / Quickstep:** quick-switch now steps back and forth (`QuickSwitch` keeps the order from the first swipe; before, going back stayed on the same app) and no longer loads previews to do so. Settings are read once per touch and tolerate locked storage before the first unlock. The swipe bar no longer comes back after Home was triggered. The Peek preview uses small queries instead of loading the whole Hub, and opens the same home screen as swipe-up.
- **Shizuku (no root):** never worked before: the provider was missing from the manifest and `ParceledListSlice` from the hidden-API exemptions. Missing system methods are now logged.
- **Launcher:** Home returns to Active Frames when the previews load after start. Uninstall works (`REQUEST_DELETE_PACKAGES`). Back, Home and Escape close an open folder. Type-to-search keeps the letters in order. Long-press speed-dial works. `100-25` is calculated instead of offered as a call. Accented app names sort where they belong. Now Playing doesn't open the player in edit mode.
- **Hub:** swiping left on a row pages to Active Frames again (the row swipe blocked it). Snoozing covers the whole mail conversation, a new message brings a snoozed chat back, deleting an item cancels its reminder, and badges, frames and account counts leave out snoozed items.
- **Mail:** unusable addresses, a twice-rejected Gmail token and other unexpected errors show a message instead of crashing the launcher. Mail written while Google is unreachable, or refused with HTTP 429/503, waits in the outbox. Unchanged mail is no longer rewritten on every sync.
- **Tests:** `QuickSwitchTest`, `SpeedDialKeysTest`, and new cases for instant actions, grid order, gestures, snooze and mail (76 unit tests).
- **Verified:**
  - Host: unit tests, lint (0 errors), debug and release builds, APK and module packaging (0 `.idsig` files).
  - Emulator (Android 16, plain install): 5 instrumented tests; Hub paging, typing order, folder Back/Home, uninstall dialog, speed-dial short and long press, snooze and new message, Shizuku 13.6.0 permission and live previews, Home landing. The first four and the missing Shizuku connection were reproduced on the old build first.
  - Note 10 (Android 15, priv-app module installed through KernelSU-Next, normal reboot): Quickstep bound, no BBDroid crashes, quick-switch across three apps, Hub paging, Home landing, swipe-up and Peek. `TOTAL PSS` 191 MB two minutes after boot (370 MB right after it).
- **Not verified:** anything that needs a mail account (mail error handling, outbox, conversation snooze; unit tests only), touches before the first unlock with a PIN set, Shizuku on a real unrooted phone, work profile uninstall.
- **Known issue (fixed in v0.11.1 below):** two `HomeActivity` copies on priv-app installs.
- Version not bumped and nothing released: the Note 10 runs this build as `0.11.0`.

## 2026-12-26: v0.11.1
- **One home screen (priv-app):** the recents overlay now names a small `quickstep.RecentsActivity` instead of `HomeActivity`, so Android no longer runs a second copy of the home screen. The recents permissions are still granted to the package.
- **Mail sync:** one mail with broken address headers stopped the sync of its whole account. Such mail is now read from its plain headers.
- **Mail compose:** an address without `@` is refused instead of sent.
- **Snooze:** a newer mail in a snoozed conversation now ends the snooze. Before, the Hub kept saying "1 snoozed" and the reminder still fired.
- **Work profile:** Uninstall is offered for work apps, and App info opens the work copy.
- **Closed from the previous entry's "not verified" list:**
  - Touches before the first unlock (Note 10, temporary PIN, reboot, taps and swipes on the lock screen): no crash, gestures work after unlocking. PIN removed again.
  - Mail with a local GreenMail 2.1.15 server (emulator): conversation snooze and wake-up by a reply, wrong addresses, reply to a mail with a broken sender ("Not sent: check the addresses"), mail queued offline and delivered after reconnecting.
  - Work profile (emulator): App info and Uninstall of a work app.
- **Note 10 (Android 15), release candidate:** one `HomeActivity` after HOME key, swipe-up, Recents key, Back and Peek; Quickstep bound; permissions granted; no BBDroid crashes.
- **Still not verified:** Shizuku on a real unrooted phone (the Note 10 is rooted), real mail providers, Google and Microsoft sign-in, mail refused with HTTP 429/503 (unit test only).

## 2026-12-26: v0.12.0
- **App shortcuts:** long-pressing an app lists up to four of its own shortcuts. The sheet scrolls on short screens and stays below the status bar in landscape.
- **Mail:** files can be attached when composing (private copies, about 18 MB in total, kept with the draft and the outbox). Each account can have a signature, placed above the quoted original.
- **Hub:** Select more marks or deletes several items. Deletes can be undone for 5 seconds; the mail server and the notification shade are only touched after that, or when the launcher leaves the screen. A newer message in the same chat cancels the delete.
- **Verified:**
  - Host: 81 unit tests, lint 0 errors, debug and release builds, module without `.idsig`.
  - Emulator (Android 16, GreenMail 2.1.15): 7 instrumented tests; signature on a new mail and on a quick reply; attachment kept through a force-stop, delivered online and after being offline; 20 MB file refused; no draft files left behind; undo, undo expiry, bulk read and a new message during the undo, each checked on the server or in the shade; Chrome's "New tab" shortcut.
  - Note 10 (priv-app module, normal reboot): one home screen, Peek, Select more, delete and undo with a test notification, Clock's four shortcuts, Quickstep bound, no BBDroid crashes, `TOTAL PSS` 180 MB.
- **Not verified:** attachments and signatures through Gmail API or Microsoft accounts; shortcuts of work profile apps.

## 2026-12-26: Guides for other agents
- `AGENTS.md`: how the parts connect, where to make common changes, the release steps actually used for v0.11.1 and v0.12.0, known gaps. New `docs/TESTING.md`: emulator, local mail server, Note 10, known traps.
- New `scripts/device/ui.sh` drives the app over adb and stops when the phone is locked. No app code changed.
- **Verified on the Note 10 with v0.12.0:** module install, reboot, `health`, `gestures`, `undo`, `notify` and `unnotify`. Not run on the emulator.

## 2026-12-26: v0.12.1
- **Review fixes & cleanup:**
  - `HubSnooze`: collision-free SHA-256 WorkManager unique work names, `activeSnoozedCount` ignoring expired snoozes, and `purgeExpired` called in `HubController.startMailWatch()`.
  - `MailCompose`: guarded **Use mail app** and **Discard** while sending and muted disabled bottom actions.
  - `Outbox`: serialized `discard`, `purgeAccount`, and `retryAll` DB updates behind `flushLock`.
  - Null safety: removed `!!` force-unwraps in `LayoutBackup` (descriptive `IOException` + extracted `parseBackupJson`), `WidgetRepository`, `HomeViewModel`, and `ImapProvider`.
  - Attachment downloads & HTML mail: added 25 MB `copyBounded` and streaming `decodeBase64UrlToStream` (`ImapProvider` / `GmailProvider`), deleting partial files on error; hardened `MailHtmlView.shouldInterceptRequest` to lowercase schemes and allow only `http`, `https`, `data`, and `about`.
  - Lint & docs: cleaned 12 non-pinned warnings (`LocalWindowInfo` in `HomeScreen`, `EdgePeekOverlay` strings moved to `strings.xml`, KTX `.scale(...)`, `@SuppressLint("StaticFieldLeak")` on `applicationContext` singletons, `tools:ignore="VectorPath"` on `ic_bb_web.xml`) and fixed the `README.md` Peek note.
- **Denser App Grid:** added `5×6`, `5×7`, `6×6`, and `6×7` options in `GridDensity` with adaptive `TileSizing` tiers (`STANDARD`, `MEDIUM`, `COMPACT`), centered rows when `rows >= 6`, and matching icon prewarming size/count.
- **Stale-icon fix:** visual testing on the Note 10 caught `AppIconImage` keeping the previous app's icon when switching grid density live (`produceState` does not reset `value` when keys change in reused slots). Switched `AppIconImage` and `PackageIcon` to `remember(key) { mutableStateOf(...) }` + `LaunchedEffect(key)` and keyed `AppTile`/`FolderTile` slots in `AppGridPage`.
- **Verified:**
  - Host: 86 unit tests passing, lint 0 errors / 10 warnings (pinned/update notices + `PluralsCandidate` on `peek_hub_unread`), debug and R8 release builds (including `compileReleaseArtProfile`), module zip with 0 `.idsig` files.
  - Note 10 (`SM-N970F`, Android 15, priv-app module via KernelSU-Next, normal reboot): visual checks of `Settings > Grid size`, `5×6`, and live-switched `6×7` confirmed every icon matched its label with clean spacing (`TOTAL PSS`: 140 MB post-boot idle, 274 MB after switching through three icon densities; restored `Auto`). RC module downloaded from draft release `v0.12.1`: `health` (`versionName=0.12.1`, `Quickstep: isConnected=true`, `MANAGE_ACTIVITY_TASKS` and `READ_FRAME_BUFFER` granted, `TOTAL PSS` 126 MB / 129141 KB, 0 crashes), 7/7 `gestures`, and 5/5 `undo`.
  - Emulator (Android 16, `bbdroid_note10`, release APK): 10/10 instrumented tests (`LayoutBackupTest` 3/3, `HubDatabaseMigrationAndDaoTest` 2/2, `MailAndSecurityInstrumentedTest` 5/5); GreenMail 2.1.15 (`127.0.0.1`) IMAP sync, HTML reader + `hello.txt` attachment download, online reply verified on server, snooze (`1 hour`) + wake-on-reply clearing `"1 snoozed"`.
  - Note 10 (`v0.12.1` priv-app) direct GreenMail 2.1.15 over USB `adb reverse`: IMAP sync, HTML reader + `note10.txt` attachment download, online reply delivered to `ann@example.test`, snooze (`1 hour`) + wake-on-reply over IMAP IDLE, delete with Undo moving `Note10 delete target` from `INBOX` to `Trash`, 0 crashes; dummy account and `adb reverse` removed afterward.
- **Not verified:** offline outbox banner/delivery on `v0.12.1` (banner did not appear during the emulator run; skipped toggling Wi-Fi/data on the Note 10); real Gmail and Outlook/Microsoft OAuth sign-in and mail; Shizuku on an unrooted physical phone; work-profile app shortcuts; physical hardware keyboard on a real phone; Android 16 on the Note 10.

## 2026-12-27: v0.12.2
- **Custom icon import:** added `CustomIconStore` (private SHA-256-keyed `256×256` PNG storage under `filesDir/custom_icons`, power-of-two subsampling, center-crop, bounded reads) wired ahead of `LauncherApps` icons in `AppRepository` with live `LocalIconRevision` redraws.
  - Per-app image import (`PNG`/`WebP`/`JPG`) from the app long-press sheet (or tapping its icon), with **Change custom icon…** and **Reset to default icon**.
  - Bulk `.zip` icon pack import under **Settings > Look > Custom icons** matching package name, exact label, or alphanumeric slug, plus per-app and reset-all controls.
- **Quick Settings shortcut:** added a cyan settings gear icon in the Quick Settings header to open BBDroid settings directly (alongside long-press Frames > Settings and Search `settings`).
- **Verified (host):** 90 unit tests passing (including 4 new `CustomIconStoreTest` tests), lint 0 errors / 10 warnings, debug and R8 release builds (including `compileReleaseArtProfile`).
- **Verified (Note 10, `SM-N970F`, Android 15, draft module via KernelSU-Next, normal reboot):** `health` (`versionName=0.12.2`, `codePath=/system/priv-app/BBDroid`, `Quickstep: isConnected=true`, `MANAGE_ACTIVITY_TASKS` and `READ_FRAME_BUFFER` granted, `TOTAL PSS` 86 MB / 88103 KB, 0 crashes); 7/7 `gestures`; 5/5 `undo`; Quick Settings gear icon opening BBDroid settings directly; bulk `.zip` icon pack import (`Imported 1 custom icon`, live update on Calculator, `Custom icons (1)` / `Reset Calculator icon` / `Reset all custom icons`); per-app PNG import (`Icon updated` toast, live update on Accord); both reset flows (Accord sheet **Change custom icon…** / **Reset to default icon** and Settings **Reset all custom icons**). Temporary test files removed from `/sdcard/Download/` and `svc power stayon false` restored.
- **Not verified:** offline outbox banner/delivery on `v0.12.2`; real Gmail and Outlook/Microsoft OAuth sign-in and mail; Shizuku on an unrooted physical phone; work-profile app shortcuts; physical hardware keyboard on a real phone; Android 16 on the Note 10.
