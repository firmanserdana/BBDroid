# PLAN: BBDroid (BB10-style Galaxy Note 10)

Status legend: [ ] todo, [~] in progress, [x] done. Owner: **U** = user (hands on the phone/PC), **C** = Claude Code.

## Phase 0: Prepare the phone (U, guided by C)
Goal: know exactly what device you have, and be able to restore it.
- [ ] Identify model: Settings > About phone > model number. Exynos only: SM-N970F (Note10, `d1`),
      SM-N975F (Note10+, `d2s`), SM-N976B (Note10+ 5G, `d2x`). Snapdragon (US/China/Korea 5G) variants are **not** covered by this plan.
      Record in `docs/DEVICE.md`.
- [ ] Update stock to the latest Android 12 firmware. The LineageOS install guide for these devices requires the Android 12 stock base.
- [ ] Back up user data (Samsung Smart Switch or manual).
- [ ] **Back up EFS/IMEI and modem partitions before unlocking** (needs root or recovery; C writes a runbook from verified community guidance).
- [x] Decided by user: this is a **test device**.
- Consequence to accept: unlocking the bootloader trips Knox permanently (Samsung Pay and Secure Folder stop working); some banking apps may refuse a modified phone.

## Phase 1: Dev environment on Arch (C writes, U runs)
See `docs/ARCH-SETUP.md`.
- [ ] adb/fastboot/udev working; `adb devices` lists the phone.
- [ ] Android SDK + Gradle build a hello-world app that installs on the phone.
- [x] Container for AOSP builds prepared, then parked (launcher first) (`rom/container/`, `scripts/rom/`; see `docs/runbooks/build-lineage.md`).
- [x] Emulator (AVD `bbdroid_note10`, Android 16 / API 36 + Play Store, Note10 screen) for development before the device is attached.

## Phase 2: Tier 1, launcher app (C)
Spec: `docs/LAUNCHER-SPEC.md`. Works on stock Android, no flashing needed.
Milestones (each ends with a debug APK the user installs):
- [~] M1: Project skeleton, HOME intent filter, app grid with search, dark BB10-style theme. Emulator-verified 2026-11-05; Note10 device test pending.
- [~] M2: Active Frames (widget-hosted tiles) and long-press edit mode. Emulator-verified 2026-11-05 (incl. reboot); Note10 test pending.
- [~] M3 (emulator-verified 2026-11-05; Note10 test pending): Hub: notification listener, Room storage, unified list, swipe-to-peek gesture inside launcher, reply/mark-read where the notification allows it.
- [~] M4 (emulator-verified 2026-11-05; Note10 test pending): Quick settings pull-down panel, search (apps/contacts/web), gesture map and Samsung conflicts (`docs/GESTURES.md`).
- [~] M5 (emulator-verified 2026-11-05; Note10 test pending): BB10 look-and-feel pass: icon set (Subway, CC BY 4.0, credited), uniform (monochrome) app icons, BB10-style components and motion, wallpaper behind frames. Plan and status: `docs/THEME-PLAN.md`.
- [~] M6 (emulator-verified 2026-11-05; Note10 24 h soak + battery pending): Settings, backup/restore of layout, accessibility pass, battery check.
Acceptance: a day of normal use with it as the default home app, no crashes, Hub shows notifications from at least messaging and email apps.

## Phase 3: Install a custom ROM (U, guided by C)
- [ ] C reads the official LineageOS install page for the user's codename and writes `docs/runbooks/install-lineage.md`
      with each command, expected output and rollback. Cites the wiki URL and retrieval date.
- [ ] U unlocks bootloader, flashes Lineage Recovery and LineageOS, then installs **GApps** in the same recovery session, before first boot (user requires full Google support).
- [ ] C reads the LineageOS wiki's Google apps page for the right package and architecture/Android version (the wiki points to MindTheGapps at the time of writing; verify) and writes the exact steps into the runbook. GApps must be flashed before the first boot of the new ROM, otherwise a clean reinstall is needed.
- [ ] Verify: boots, Wi-Fi, cellular, camera, fingerprint, S Pen basic, calls, Play Store sign-in, Google services/notifications (needed for the Hub). Record in `docs/LOG.md`.
- Note: with an unlocked bootloader and custom ROM, Play Integrity may fail, so some banking/wallet apps can refuse to run. Acceptable on a test device; record which apps break.
- Current official LineageOS for `d1` (Note10) is **23.2 (Android 16)**, per lineage_wiki `d1.yml` (read 2026-11-05; promoted 2026-02-07). Wiki install method is now samloader-rs, not Heimdall. Re-verify before flashing.

## Phase 4: Tier 2, ROM integration (C writes, U builds/flashes)
See `docs/ROM-PLAN.md`.
- [ ] Container build of unmodified LineageOS for the codename succeeds (baseline!).
- [ ] Add the launcher as a priv-app / default home, with privileged permissions.
- [ ] Recents provider and edge gestures; theme overlays (RRO), fonts, boot animation.
- [ ] Ship as a local manifest + patch set, not a fork of the whole tree.

## Phase 5: Tier 3, SystemUI fork (stretch)
Only after Phase 4 is stable. System-wide Peek, Hub and card switcher in SystemUI/Launcher3 Quickstep. Re-plan before starting.

## Out of scope
Porting QNX/BB10 itself. Using BlackBerry-owned assets. Snapdragon Note 10 variants. Camera/modem driver work.

## Decisions
- Test device: yes. Exynos: yes. GApps: full. App name: BBDroid.

## Still open
1. Exact `d1` variant number (SM-N970F expected) and stock firmware version, to record in `docs/DEVICE.md`.
2. Real package id (placeholder `dev.example.bbdroid`).
