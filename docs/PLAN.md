# PLAN: BBDroid (BB10-style Galaxy Note 10)

Status legend: [ ] todo, [~] in progress, [x] done. Owner: **U** = user (hands on the phone/PC), **C** = Claude Code.

## Phase 0: Prepare the phone (U, guided by C)
Goal: know exactly what device you have, and be able to restore it.
- [x] Identify model: `SM-N970F` (Note10, `d1`, Exynos), recorded in `docs/DEVICE.md`. (Custom ROM already installed by user: `lineage_d1-user`, Android 15 / API 35.)
- [ ] Update stock to the latest Android 12 firmware. The LineageOS install guide for these devices requires the Android 12 stock base.
- [ ] Back up user data (Samsung Smart Switch or manual).
- [ ] **Back up EFS/IMEI and modem partitions before unlocking** (needs root or recovery; C writes a runbook from verified community guidance).
- [x] Decided by user: this is a **test device**.
- Consequence to accept: unlocking the bootloader trips Knox permanently (Samsung Pay and Secure Folder stop working); some banking apps may refuse a modified phone.

## Phase 1: Dev environment on Arch (C writes, U runs)
See `docs/ARCH-SETUP.md`.
- [x] adb/fastboot/udev working; `adb devices` lists the phone.
- [x] Android SDK + Gradle build and install BBDroid on the Note 10.
- [x] Container for AOSP builds prepared, then parked (launcher first) (`rom/container/`, `scripts/rom/`; see `docs/runbooks/build-lineage.md`).
- [x] Emulator (AVD `bbdroid_note10`, Android 16 / API 36 + Play Store, Note10 screen) for development before the device is attached.

## Phase 2: Tier 1, launcher app (C)
Spec: `docs/LAUNCHER-SPEC.md`. Works on stock Android, no flashing needed.
Milestones (each ends with a debug APK the user installs):
- [x] M1: Project skeleton, HOME intent filter, app grid with search, dark BB10-style theme. Emulator + Note 10 verified.
- [x] M2: Active Frames (widget-hosted tiles + Tier 2 live `TaskSnapshot` previews) and long-press edit mode. Emulator + Note 10 verified.
- [x] M3: Hub: notification listener, Room storage, unified list, swipe-to-peek gesture inside launcher, reply/mark-read where the notification allows it. Emulator + Note 10 verified.
- [x] M4: Quick settings pull-down panel, search (apps/contacts/web), gesture map and Samsung conflicts (`docs/GESTURES.md`). Emulator + Note 10 verified.
- [x] M5: BB10 look-and-feel pass: icon set (Subway, CC BY 4.0, credited), uniform (monochrome) app icons, BB10-style components and motion, wallpaper behind frames. Plan and status: `docs/THEME-PLAN.md`. Emulator + Note 10 verified.
- [~] M6 (emulator + Note 10 E2E/benchmarks verified; 24 h battery soak pending): Settings, backup/restore of layout, accessibility pass, battery check.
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
See `docs/ROM-PLAN.md` and `docs/runbooks/privapp-install.md`.
- [ ] Container build of unmodified LineageOS for the codename succeeds (baseline; optional while using KernelSU-Next systemless module).
- [x] Add the launcher as a priv-app / default home, with privileged permissions (`bbdroid_privapp` systemless KernelSU-Next module; live `TaskSnapshot` Active Frames verified on Note 10).
- [x] Recents provider (`BBDroidRecentsOverlay` setting `config_recentsComponentName`) and built-in `QuickstepService` for bottom-edge swipe-up & quick-switch (plus white bottom gesture pill & `EFFECT_TICK` haptics).
- [ ] Theme overlays (RRO), fonts, boot animation; full ROM local manifest + patch set (optional).

## Next Up (Post-Tier 2)
- [x] **Per-app KernelSU App Profile** (U/C): global **Umount modules** is ON again in KernelSU-Next Settings, with a Custom App Profile on `io.github.firmanserdana.bbdroid` (Superuser OFF, **Umount modules = OFF**). Verified after reboot: BBDroid launches cleanly with all 9 priv-app permissions and zero Revolut crashes in `logcat`.
- [~] **Re-enable screen lock** (U): `svc power stayon false` restored and Android's screen lock chooser (`SET_NEW_PASSWORD`) opened on device; enter your own PIN/biometric to finish.
- [x] **Interactive BB10 minimize animation** (C): added `bb_home_enter.xml` / `bb_app_minimize_exit.xml`, `Modifier.animateItem()` on Active Frame cards, `dragUpProgress` in `BottomGestureDetector`, and non-touchable `SwipeUpOverlay` (`TYPE_NAVIGATION_BAR_PANEL`, `INTERNAL_SYSTEM_WINDOW`). Verified mid-drag rising white→cyan bar over Settings and clean minimize transitions.
- [x] **Optional swipe-up on Active Frames → App Grid** (C): added `HomePages.swipeUpTarget`, `swipeUpToApps` setting (backed up in `LayoutBackup`), `EXTRA_FROM_SWIPE_UP` wiring, and **Settings → Gestures → Swipe up on Active Frames** (`Stay on Frames` / `Open Apps`). Verified live toggle round-trip on Note 10 (default left on `Stay on Frames`).
- [~] **Connect real email accounts in Hub** (U/C): Notification Access (`HubListenerService`) enabled and verified (`Hub listener connected`); IMAP/Gmail/Microsoft options and `Add email account` form verified on Android 15 `priv-app`. Waiting for user to sign into a personal mailbox / configure OAuth (`docs/runbooks/gmail-api-setup.md`, `docs/runbooks/microsoft-mail-setup.md`).
- [~] **24 h battery soak & real-world polish** (U/C): added `scripts/device/battery-soak-check.sh` and reset `batterystats`/`gfxinfo` baseline on Note 10 (`0%` idle CPU, `0` app wakelocks, `0` WebViews). Re-run `./scripts/device/battery-soak-check.sh` after 24 h of normal use.

- [x] **One home screen instance on priv-app installs** (C/U): the recents overlay names the small `quickstep.RecentsActivity` instead of `HomeActivity`. Checked on the Note 10 2026-12-26: one instance after HOME key, swipe-up, Recents key, Back and Peek; permissions and Quickstep still granted.
- [x] **Check gestures with a screen lock set** (U/C): checked on the Note 10 2026-12-26 with a temporary PIN: touches before the first unlock after a reboot do not crash `QuickstepService`.

## Phase 5: Tier 3, SystemUI fork (stretch)
Only after Phase 4 is stable. System-wide Peek, Hub and card switcher in SystemUI/Launcher3 Quickstep. Re-plan before starting.

## Out of scope
Porting QNX/BB10 itself. Using BlackBerry-owned assets. Snapdragon Note 10 variants. Camera/modem driver work.

## Decisions
- Test device: yes. Exynos: yes (`SM-N970F`, `d1`). GApps: full. App name: BBDroid. Package id: `io.github.firmanserdana.bbdroid`.

## Still open
1. Gmail API OAuth client (`docs/runbooks/gmail-api-setup.md`) and Microsoft app registration (`docs/runbooks/microsoft-mail-setup.md`).
2. 24 h battery soak with `priv-app` + `QuickstepService` active.
3. Optional full LineageOS container ROM-tree build (currently running systemlessly via KernelSU-Next module).

## Roadmap (v0.11+ — Planned Features & Improvements)
Prioritized next features and polish items, keeping the single-APK No-Root / Shizuku / Root design:

1. **App Grid Folders, Badges & Custom Layout**
   - [x] **BB10 folders:** create, rename, open inline sheet, and add/remove apps via long-press (`AppActionSheet`), persisted in prefs + `LayoutBackup`.
   - [x] **Unread cyan badge counts** on App Grid icons fed directly from the Hub (respecting hidden/linked mail packages).
   - [x] **Custom grid density & sort modes:** override adaptive grid (`4×5`, `4×6`, `5×5`) and sort (`A–Z`, `Most used`, custom order).
2. **True Backdrop Blur & Theme Polish**
   - [x] **Optional backdrop blur** on Android 12+ (`setBackgroundBlurRadius`) paired with the per-surface transparency sliders (App Grid, Active Frames, Hub).
   - [x] **Custom accent color picker:** BB10 Cyan default + curated presets + optional Material You Dynamic Color.
   - [x] **Solid status-bar inset** when all surfaces are at `0%` transparency (even if **Wallpaper behind Home** stays on).
3. **Active Frames Upgrades**
   - [x] **Now Playing / Media Active Frame:** live `MediaSessionManager` frame (via existing Notification Access) with album art and play/pause/skip controls.
   - [x] **Pin favorite frames** so key apps stay anchored ahead of churned recents.
   - [x] **Swipe-to-close gesture** on frame cards in edit mode (vertical swipe up with haptic tick) alongside the close button.
4. **Hub Power Features**
   - [x] **Configurable Hub row swipe actions** (Mark read / Snooze 1h / Delete) with strict left-to-right drag so Home pager swipes stay responsive.
   - [x] **Snooze notifications & mail** via `WorkManager` reminders (`1 hour` / `Tonight (20:00)` / `Tomorrow (09:00)`).
   - [x] **Saved Hub filter views** (plus `Unread` tab) pinned next to Priority/All.
5. **Hardware Keyboard & BB10 Instant Actions (Titan 2 Elite / BT Keyboard)**
   - [x] **Speed-dial / Shortcut keys:** long-press or `Alt + A–Z` on Home to launch assigned apps.
   - [x] **Instant Actions in Search:** quick `call`, `mail`, inline arithmetic calculator, and toggle shortcuts (flashlight, DND, rotation, Wi-Fi/BT/Settings).
6. **System-Wide Edge Peek & Quick Settings Customization**
   - [x] **In-app edge Peek overlay** in `QuickstepService` showing unread Hub count and quick preview on bottom-up-then-right gesture (`priv-app`).
   - [x] **Customizable Quick Settings** tile order and visibility in Settings.
7. **Engineering, Startup & Release Polish**
   - [x] **Baseline / Startup Profile** (`baseline-prof.txt`) compiled into release ART profile for faster cold starts on fresh installs.
   - [x] **On-demand update check** in Settings → About comparing installed version against GitHub Releases.
   - [x] **Release keystore runbook** (`docs/runbooks/release-signing.md`) for configuring CI signing secrets.
8. **v0.12: everyday gaps**
   - [x] **App shortcuts** in the long-press sheet (`LauncherApps`, home app only).
   - [x] **Attach files** when composing mail (private copies, 18 MB in total, kept with the draft and the outbox).
   - [x] **Signature** per mail account, placed above the quoted original.
   - [x] **Select more** in the Hub: mark read/unread or delete several items.
   - [x] **Undo** for Hub deletes (5 s, before the mail server or the notification shade is touched).
