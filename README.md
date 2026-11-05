# BBDroid

A BlackBerry 10-style home screen for Android: Active Frames, the Hub and gesture-first navigation,
built for a Samsung Galaxy Note10 (Exynos, codename `d1`) running stock Android or LineageOS.

> BBDroid is an independent project. It is not affiliated with or endorsed by BlackBerry. It uses no BlackBerry
> logos, fonts, sounds or other assets; the "BB10-style" look (dark flat panels, cyan accent, edge gestures) is
> recreated with original artwork.

| Active Frames | Edit mode | App grid | Search |
|---|---|---|---|
| ![Active Frames](docs/screenshots/frames.png) | ![Edit mode](docs/screenshots/edit-mode.png) | ![App grid](docs/screenshots/app-grid.png) | ![Search](docs/screenshots/search.png) |

| Hub | Peek (swipe up, then right) | Inline reply | Access prompt | Widget picker |
|---|---|---|---|---|
| ![Hub](docs/screenshots/hub.png) | ![Peek](docs/screenshots/peek.png) | ![Reply](docs/screenshots/hub-reply.png) | ![Access](docs/screenshots/hub-access.png) | ![Widget picker](docs/screenshots/widget-picker.png) |

| Quick settings (pull down) | Search with contacts |
|---|---|
| ![Quick settings](docs/screenshots/quick-settings.png) | ![Search with contacts](docs/screenshots/search-contacts.png) |

*Screenshots: Android 16 emulator at the Note10's 1080×2280 resolution.*

## How it works
Home is a horizontal strip, like BB10: **Hub ← Active Frames ← app pages**.

- **Active Frames:** live widgets you pin, plus cards for the apps you opened from BBDroid (up to 8, most recent first).
  Long-press to edit: add widgets, reorder (◀ ▶), remove (✕).
- **App grid:** 4 columns, paged, BB10-style tiles.
- **Bottom bar:** Phone, Search, Camera. Search finds apps, then contacts (asks for permission), then offers a web search.
- **Quick settings:** pull down from just below the status bar. Flashlight, Do not disturb, auto-rotate and brightness switch directly;
  Wi-Fi, Bluetooth and airplane mode open the system panel (Android doesn't let normal apps toggle them).
- **Hub:** one list of your notifications, newest first, grouped by day. Account rail on the left (per app, unread counts),
  filters (All / Messages / Mail / Other). Tap opens the source; inline **Reply** where the app supports it;
  long-press for Mark read/unread and Delete. Needs Notification Access (the Hub shows a prompt). Stored only on the device (30 days).
- **Peek:** swipe up on the bottom bar, then slide right: the Hub is revealed from the left (accounts and unread counts first).
  Release past 40% to open it, or let go to spring back. A left-edge drag does the same.
- **Gestures:** swipe up on the bottom bar returns to Frames; Home returns to Frames (or apps if none). Full map and the
  Samsung settings that conflict: [`docs/GESTURES.md`](docs/GESTURES.md).

### Honest limits of a normal Android app (Tier 1)
- Frames can't show live thumbnails of other apps' windows, or the system's recent apps. That needs the ROM tier.
- With Android gesture navigation the system owns the bottom edge, so the full BB10 swipe-up needs 3-button navigation or the ROM tier.
- System-wide Peek (over other apps) needs a SystemUI change (Tier 3).

## Status
| Milestone | State |
|---|---|
| M1: skeleton, home app, app grid, search, theme | Done on emulator; Note10 test pending |
| M2: widget frames, long-press edit mode | Done on emulator (survive reboot); Note10 test pending |
| M3: Hub (notification listener, unified list, reply, Peek) | Done on emulator; Note10 test pending |
| M4: quick settings, contacts search, gestures | Done on emulator; Note10 test pending |
| M5: BB10 look and feel: original icons, uniform app icons, type, components, motion ([plan](docs/THEME-PLAN.md)) | Next |
| M6: settings, backup, accessibility, battery | Planned |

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
adb shell cmd role add-role-holder android.app.role.HOME dev.example.bbdroid   # or pick BBDroid when pressing Home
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
