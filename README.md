# BBDroid

A BlackBerry 10-style home screen for Android: Active Frames, the Hub and gesture-first navigation,
built for a Samsung Galaxy Note10 (Exynos, codename `d1`) running stock Android or LineageOS.

> BBDroid is an independent project. It is not affiliated with or endorsed by BlackBerry. It uses no BlackBerry
> logos, fonts, sounds or other assets; the "BB10-style" look (dark flat panels, cyan accent, edge gestures) is
> recreated with original artwork.

| Active Frames | Edit mode | App grid | Search |
|---|---|---|---|
| ![Active Frames](docs/screenshots/frames.png) | ![Edit mode](docs/screenshots/edit-mode.png) | ![App grid](docs/screenshots/app-grid.png) | ![Search](docs/screenshots/search.png) |

| Hub (placeholder) | Widget picker |
|---|---|
| ![Hub](docs/screenshots/hub.png) | ![Widget picker](docs/screenshots/widget-picker.png) |

*Screenshots: Android 16 emulator at the Note10's 1080×2280 resolution.*

## How it works
Home is a horizontal strip, like BB10: **Hub ← Active Frames ← app pages**.

- **Active Frames:** live widgets you pin, plus cards for the apps you opened from BBDroid (up to 8, most recent first).
  Long-press to edit: add widgets, reorder (◀ ▶), remove (✕).
- **App grid:** 4 columns, paged, BB10-style tiles.
- **Bottom bar:** Phone, Search, Camera. Search finds apps and falls back to a web search.
- **Gestures:** swipe up on the bottom bar returns to Frames; Home returns to Frames (or apps if none).
- **Hub:** placeholder. Notifications in one list arrive in milestone M3.

### Honest limits of a normal Android app (Tier 1)
- Frames can't show live thumbnails of other apps' windows, or the system's recent apps. That needs the ROM tier.
- With Android gesture navigation the system owns the bottom edge, so the full BB10 swipe-up needs 3-button navigation or the ROM tier.
- System-wide Peek (over other apps) needs a SystemUI change (Tier 3).

## Status
| Milestone | State |
|---|---|
| M1: skeleton, home app, app grid, search, theme | Done on emulator; Note10 test pending |
| M2: widget frames, long-press edit mode | Done on emulator (survive reboot); Note10 test pending |
| M3: Hub (notification listener, unified list, Peek) | Next |
| M4: quick settings, contacts search, gestures | Planned |
| M5: settings, backup, accessibility, battery | Planned |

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
  data/     LauncherApps app list, widget host storage
  domain/   pure logic: search ranking, paging, frames, gesture thresholds
  ui/       Compose screens: home strip, frames, widget picker, search
docs/       plan, launcher spec, device facts, host setup, runbooks, log
rom/, scripts/rom/   LineageOS build container (parked until Phase 4)
```

Stack: Kotlin, Jetpack Compose, Gradle Kotlin DSL with a version catalog. minSdk 31, target/compile SDK 37.
