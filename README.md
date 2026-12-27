# BBDroid

**Do you miss BlackBerry OS 10?** Wish your modern Android phone still had the **Hub**, **Active Frames**, **Peek**, and effortless gesture navigation?

BBDroid brings the BB10 workflow back to modern Android: Active Frames, a unified Hub you can Peek into, and gesture-first navigation — built for a Samsung Galaxy Note10 (Exynos, codename `d1`) running stock Android or LineageOS, and works as a normal launcher on any Android 12+ device.

> BBDroid is an independent project. It is not affiliated with or endorsed by BlackBerry. It uses no BlackBerry
> logos, fonts, sounds or other assets; the "BB10-style" look (dark flat panels, cyan accent, edge gestures) is
> recreated with original artwork.

| Active Frames | Edit mode | App grid | Search |
|---|---|---|---|
| ![Active Frames](docs/screenshots/frames.png) | ![Edit mode](docs/screenshots/edit-mode.png) | ![App grid](docs/screenshots/app-grid.png) | ![Search](docs/screenshots/search.png) |

| Hub | Peek (swipe up, then right) | Read in Hub | Mail in Hub | Mail thread | Priority + agenda | Access prompt | Widget picker |
|---|---|---|---|---|---|---|---|
| ![Hub](docs/screenshots/hub.png) | ![Peek](docs/screenshots/peek.png) | ![Read in Hub](docs/screenshots/hub-reader.png) | ![Mail in Hub](docs/screenshots/hub-mail.png) | ![Mail thread](docs/screenshots/hub-mail-thread.png) | ![Priority and agenda](docs/screenshots/hub-priority-agenda.png) | ![Access](docs/screenshots/hub-access.png) | ![Widget picker](docs/screenshots/widget-picker.png) |

| Quick settings (pull down) | Search with contacts | Settings | Monochrome icons |
|---|---|---|---|
| ![Quick settings](docs/screenshots/quick-settings.png) | ![Search with contacts](docs/screenshots/search-contacts.png) | ![Settings](docs/screenshots/settings.png) | ![Monochrome icons](docs/screenshots/app-grid-mono.png) |

Icon set ([Subway](https://github.com/pixle/subway) by Mariusz Ostrowski, CC BY 4.0; see Credits):

![Icon set](docs/screenshots/icon-set.png)

*Screenshots: Android 16 emulator at the Note10's 1080×2280 resolution.*

## How it works
Home is a horizontal strip, like BB10: **Hub ← Active Frames ← app pages**.

- **Active Frames:** live widgets you pin, a live **Now Playing / Media** frame (via `MediaSessionManager` when Notification Access is on, with album art and playback controls), plus cards for recently opened apps (real `TaskSnapshot` window previews via Shizuku or the `priv-app` module, or icon/Hub cards on plain no-root installs).
  Every frame is a BB10-style card with a title strip; app frames show the app's latest Hub message and unread count.
  Widgets are drawn in a dark theme with BBDroid's accent palette instead of stock Material You colours.
  The grid adapts automatically for tall phones, compact/square screens (like the Unihertz Titan 2 Elite), and landscape.
  Long-press to edit: add widgets, **pin favorite frames**, reorder (◀ ▶), swipe up to close or tap ✕, or **Close all** unpinned app frames.
- **App grid:** adaptive paged grid (with optional `4×5` up to `6×7` density override and **A–Z / Most used** sorting) featuring frosted glass tiles, **BB10 folders** (2×2 preview, inline sheet, rename/delete), and live **unread accent badges** fed by the Hub.
  Long-press any app for its own **shortcuts** (like "New tab"), or to **Pin to top**, **Add to folder…**, **Assign shortcut key…**, **Import custom icon…**, **App info**, **Hide from App Grid** (manage in Settings > Look), or **Uninstall**.
  Supports hardware keyboard shortcuts: type-to-search, **Speed-Dial (`Alt` or long-press `A–Z`)**, `Ctrl+H` for Hub, `Escape` to dismiss/go home, and `DPAD` left/right to switch pages.
- **Bottom bar & Search:** Phone, Search, Camera. Search finds apps, contacts, web search, and **Instant Actions** (inline calculator like `25*4`, `call`, `mail`, and quick toggles like `torch`, `dnd`, `wifi`, `bt`, `settings`).
- **Quick settings:** pull down from just below the status bar (customizable tile visibility & order in Settings > Quick settings). Flashlight, Do not disturb, auto-rotate and brightness switch directly;
  Wi-Fi, Bluetooth, hotspot, display, battery and airplane mode open the matching system panel.
- **Hub:** one list of your notifications, newest first, grouped by day. Account rail on the left (per app, unread counts),
  filters (All / Messages / Mail / Other). Inline **Reply** where the app supports it;
  long-press for Mark read/unread, Delete and **Select more** (several items at once). A delete can be **undone** for 5 seconds. **Tap an item to read it inside the Hub** (BB10-style): the full text, or the
  conversation as chat bubbles (history builds up as messages arrive), a reply box, the app's own buttons (Archive, Delete...),
  Unread, Delete and Open app. Settings can switch tapping back to opening the app.
- **Mail accounts in the Hub** (Settings > Mail accounts): connect a mailbox directly to get whole emails, with read/unread,
  Archive, Delete, Reply, **Reply all** (honours Reply-To and Cc) and Forward done on the server. Emails of one
  **conversation** are grouped (count in the list, whole thread in the reader). **Formatted (HTML) mail** shows as designed,
  with remote images and tracking pixels blocked until you tap "Show images"; links open in the browser. Attachments open in
  a viewer app (paperclip shown in the list). **Compose** with Cc/Bcc, **attached files** (up to about 18 MB) and a **signature** per account; the **draft is kept** if you leave. Mail sent with
  no connection waits in an **outbox** and goes out when you're back online. **New-mail notifications** per account (off
  when a linked mail app already notifies). "Load older mail" fetches more than the newest 40. **IMAP/SMTP** works with
  most providers (Gmail, Yahoo, iCloud, Fastmail filled in; they need an app password); **Gmail API** and
  **Microsoft (Outlook/Hotmail/365)** sign-in are built in but need an app registration you own:
  [gmail-api-setup](docs/runbooks/gmail-api-setup.md), [microsoft-mail-setup](docs/runbooks/microsoft-mail-setup.md).
  Passwords and tokens are encrypted with an Android Keystore key and excluded from backups. New mail arrives instantly
  while the launcher is on screen (IMAP IDLE), and every 15 minutes in the background.
- **BB10 Hub extras:** **Priority Hub** (long-press a sender > Priority; a Priority tab lists only them), **Unread** tab, **Saved filter views** (`+ Save`), **Snooze** (`1 hour` / `Tonight` / `Tomorrow` via `WorkManager`), configurable left-to-right **row swipe action** (Mark read / Snooze 1h / Delete), **search** across the Hub, **contact photos** for senders in your Contacts, and an **upcoming events** strip from your calendars.
- **Peek:** swipe up on the bottom bar, then slide right: the Hub is revealed from the left (accounts and unread counts first).
  Release past 40% to open it, or let go to spring back. A left-edge drag does the same, and with the `priv-app` module a **system-wide bottom-up-then-right Peek** overlay works from inside any app.
- **Settings** (pull down Quick Settings > gear icon, long-press Frames > Settings, or type `settings` in Search): make BBDroid the home app; Look; Hub history (7/30/90 days), swipe action and Clear Hub; Quick Settings tiles; permission status; **layout backup** (save/restore frames, widgets and look to a JSON file you pick); gestures; **Check for updates** (GitHub Releases); credits.
- **Corners** (Settings > Look): Square (classic BB10), Soft or Round presets, or any radius from 2 to 32 dp with the slider;
  frames, tiles, buttons, fields and icon tiles follow in proportion. Soft shadows can be turned off.
- **Look, Blur, Accent & Transparency** (in Settings): app icons in colour, **monochrome** (each app's single-colour icon, for a uniform grid), or **custom imported icons** (per-app image picker on long-press, or bulk `.zip` icon pack import in Settings > Look),
  custom **accent colour** (BB Cyan, Emerald, Amber, Crimson, Violet, or Android 12+ System Dynamic Colour), optional **backdrop blur**,
  and **Wallpaper behind Home** with independent **transparency controls** (0–100% sliders) for **App Grid & Bar**, **Active Frames**, and **Hub**,
  plus one-tap **Solid / Glass / Clear** presets (saved in layout backups). Apps keep readable frosted glass tiles and shadowed labels over bright wallpapers,
  and turning transparency to 0% or wallpaper off restores the classic opaque dark BB10 theme. Apps zoom open from the tile or frame you tap; Peek gives a light haptic tick at the open point.
- **Gestures:** swipe up on the bottom bar returns to Frames; Home returns to Frames (or apps if none). Full map and the
  Samsung settings that conflict: [`docs/GESTURES.md`](docs/GESTURES.md).

### Downloads (GitHub Releases)
Prebuilt binaries are published on [**GitHub Releases**](https://github.com/firmanserdana/BBDroid/releases):
- **`BBDroid-release.apk`** — standalone APK for **no-root** installs (with optional Usage access and Shizuku live previews).
- **`bbdroid-privapp-module.zip`** — Magisk / KernelSU / APatch systemless module for **root** installs (adds `QuickstepService`, rising swipe-up overlay, and haptics).
- **`SHA256SUMS.txt`** — SHA-256 checksums for verifying downloads.

### Install modes (one APK — no root or root)
The **exact same BBDroid APK** automatically enables the best backend available on your phone:

| Feature | No Root (plain APK) | No Root + Shizuku | Root (`priv-app` module) / Custom ROM |
|---|---|---|---|
| Hub, Mail, Widgets, App Grid, Search, Quick Settings, Peek, Themes, Backup | Yes | Yes | Yes |
| Active Frames for apps launched from BBDroid | Yes | Yes | Yes |
| Active Frames for **all** recently opened apps | Optional (grant **Usage access**) | Yes | Yes |
| Real **live `TaskSnapshot` window previews**, resume & close tasks | Icon/Hub cards | **Yes** (Wireless Debugging / ADB) | **Yes** |
| Built-in `QuickstepService`, rising swipe-up overlay & `EFFECT_TICK` haptics | Stock system gestures | Stock system gestures | **Yes** |
| Silent `BIND_APPWIDGET` | Prompted once per widget | Prompted once per widget | **Yes** |

```sh
./scripts/build-apk.sh              # standalone APK for no-root / Shizuku: build/outputs/apk/BBDroid-release.apk
./scripts/privapp/build-module.sh   # optional Magisk/KernelSU/APatch module: build/outputs/privapp/bbdroid-privapp-module.zip
```

### Honest limits of Android
- **Plain no-root install** shows icon/Hub frames (optionally tracking every app with **Usage access**).
- **No-root + Shizuku** unlocks real live `TaskSnapshot` previews on locked-bootloader stock Android 12–16 (Shizuku runs via Wireless Debugging; no root or unlock needed).
- **Root (`priv-app` module) / custom ROM** adds `QuickstepService` (custom bottom-edge swipe-up overlay, quick-switch, haptics, and system-wide bottom-up-then-right Peek via `EdgePeekOverlay`) — see [`docs/runbooks/privapp-install.md`](docs/runbooks/privapp-install.md).
- Replacing stock Overview/Recents animations inside SystemUI itself requires a SystemUI change (Tier 3).

## Status
| Milestone | State |
|---|---|
| M1: skeleton, home app, adaptive app grid, search, hardware keyboard, theme | Done on emulator and Note10 (`SM-N970F`, `d1`, LineageOS Android 15) |
| M2: widget frames, long-press edit mode, live `TaskSnapshot` previews (`priv-app` / Shizuku) | Done on emulator and Note10 (via KernelSU-Next `priv-app` module; Shizuku verified on the Android 16 emulator, not yet on an unrooted phone) |
| M3: Hub (notification listener, IMAP/Gmail/Microsoft mail, reply, Peek, unread dot) | Done on emulator and Note10 (Notification Access active; Gmail ingest ~228 ms) |
| M4: quick settings, contacts search, Quickstep swipe-up overlay & haptics | Done on emulator and Note10 (`OverviewProxyService` connected on boot) |
| M5: BB10 look and feel: icon set, uniform icons, corners, **per-surface transparency** (App Grid / Frames / Hub) | Done on emulator and Note10 ([plan](docs/THEME-PLAN.md)) |
| M6: settings, backup, app pin/hide/uninstall, accessibility, battery | Done on emulator and Note10 (24 h soak check ready via `scripts/device/battery-soak-check.sh`) |

Later tiers: LineageOS 23.2 integration (priv-app, recents, overlays), then an optional SystemUI fork. See `docs/PLAN.md`.

## Build and run
Requirements: JDK 21, Android SDK (platform 37), an emulator or a device with USB debugging. Arch Linux host setup: `docs/ARCH-SETUP.md`.

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME=~/Android/Sdk
./gradlew assembleDebug            # APK: app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest        # unit tests

# Emulator (Android 16, Note10 screen)
$ANDROID_HOME/emulator/emulator -avd bbdroid_note10 &
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell cmd role add-role-holder android.app.role.HOME io.github.firmanserdana.bbdroid   # or pick BBDroid when pressing Home
adb logcat -s BBDroid
```

## Project layout
```
app/src/main/kotlin/dev/example/bbdroid/
  data/     LauncherApps app list, widget host storage, hub/ (listener service, Room)
  domain/   pure logic: search ranking, paging, frames, gesture thresholds
  ui/       Compose screens: home strip, frames, widget picker, hub + peek, search
docs/       plan, launcher spec, device facts, host setup, runbooks, log
rom/, scripts/rom/   LineageOS build container (parked until Phase 4)
```

Stack: Kotlin, Jetpack Compose, Gradle Kotlin DSL with a version catalog. minSdk 31, target/compile SDK 37.

## Credits

- **Libraries:** [Angus Mail](https://github.com/eclipse-ee4j/angus-mail) (Eclipse Foundation; EPL-2.0 / GPL-2.0 with Classpath
  Exception / BSD-3-Clause) for IMAP/SMTP; Google Play services auth, AndroidX (Compose, Room, WorkManager) under their licences.
- **Icons:** most UI icons are from the **Subway** icon set by **Mariusz Ostrowski** ([github.com/pixle/subway](https://github.com/pixle/subway)),
  licensed [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Converted to Android vector drawables and tinted; shapes unchanged.
  Details, file mapping and licence: [`third_party/subway-icons/`](third_party/subway-icons/). The overflow (⋯) icon and the app icon are original BBDroid artwork.
- BBDroid is not affiliated with or endorsed by BlackBerry Limited. No BlackBerry logos, fonts, icons or sounds are used.
