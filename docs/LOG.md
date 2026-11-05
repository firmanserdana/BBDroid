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
