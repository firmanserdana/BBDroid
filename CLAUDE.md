# CLAUDE.md: BBDroid (BB10-style experience for Galaxy Note 10)

Read [`AGENTS.md`](AGENTS.md) first (complete cross-agent architecture, build/device workflow, and pitfalls), then [`docs/PLAN.md`](docs/PLAN.md). Before testing on a device: [`docs/TESTING.md`](docs/TESTING.md).

## Goal
App/project name: **BBDroid**. Make a Samsung Galaxy Note 10 (`SM-N970F`, Exynos, codename `d1`) feel like BlackBerry 10:
gesture-first navigation, active frames home screen, a unified Hub that you "Peek" into, card-style multitasking.
Real BB10 (QNX) cannot be ported. This is Android with a BB10-style layer on top.

Tiers (build in order, each must be useful alone):
1. **Launcher app** in Kotlin: works on stock or custom Android. (`docs/LAUNCHER-SPEC.md`)
2. **LineageOS integration**: default launcher, recents provider, overlays, gestures. (`docs/ROM-PLAN.md`)
3. **SystemUI fork** (stretch): system-wide Peek, Hub, cards. (`docs/ROM-PLAN.md`)

## Host
Arch Linux PC. Setup steps are in `docs/ARCH-SETUP.md`. AOSP/LineageOS builds run in a container, not on the bare host.

## Hard rules
- **Never run flashing or unlocking commands yourself.** That means anything with `fastboot flash`, `fastboot erase`,
  `heimdall flash`, `samloader-rs`/Odin-style flashing, `odin`, `dd` to a device, or `adb reboot download`/`bootloader`. Write the exact commands in
  `docs/runbooks/` and let the user run them. The user may confirm a command is safe to run.
- **Never invent device facts.** Repository names, branch names, partition names and flash steps must be
  verified against the official LineageOS wiki page for the user's exact codename (`d1`, `d2s`, `d2x`) or the
  upstream repo, and cited in the runbook. If you cannot verify, say so.
- **Back up before anything destructive**, including the EFS/IMEI partitions (see `docs/PLAN.md` Phase 0).
- Never commit firmware images, keys, IMEI/serial numbers, or `local.properties`.
- Do not use BlackBerry logos, wordmarks, fonts or sound assets. "BB10-style" visual language
  (flat dark tiles, cyan accent, edge gestures) is fine. Ship original assets, or third-party assets whose licence allows it
  (user-approved 2026-11-05), vendored under `third_party/<name>/` with author, source URL, licence and changes, and credited in the README.
- Stop and ask the user before: choosing the device model, anything irreversible, anything that needs > 50 GB of disk.

## Conventions
- Kotlin, Jetpack Compose, Gradle Kotlin DSL, version catalog (`gradle/libs.versions.toml`).
- minSdk 31 (Note 10 stock is Android 12), target/compile = current stable SDK at start of work (verify).
- Package (applicationId): `io.github.firmanserdana.bbdroid` (Kotlin namespace: `dev.example.bbdroid`). App label: "BBDroid". Log tag: `BBDroid`.
- Small PRs/commits; each phase ends with a short entry in `docs/LOG.md` (date, what changed, what was verified on device).
- Tests: unit tests for data/logic; instrumented tests where the device is attached via `adb`.

## Commands
```
./gradlew assembleDebug
./gradlew test
adb install -r app/build/outputs/apk/debug/app-debug.apk   # emulator only; the Note 10 uses the module, see docs/TESTING.md
adb logcat -s BBDroid
```

## Decisions already made by the user
- The phone is a **test device** (not a daily driver), so flashing risk is accepted, but still follow the safety rules.
- Model confirmed by user: **Galaxy Note10, codename `d1`** (SM-N970F, Exynos). Official LineageOS for `d1` is **23.2 (Android 16)**, promoted 2026-02-07 (source: lineage_wiki `_data/devices/d1.yml` on GitHub, read 2026-11-05; the wiki site itself returns 403 to automated fetches). An earlier note said 22.2; that was outdated. Re-verify before building or flashing.
- Google apps (GApps) must be fully supported: install a GApps package on the custom ROM and make the launcher work with Google services.

## Reference
`docs/reference/retro-shell.html` is a working web prototype of the visual design (BB10 skin and a Windows Phone skin).
Use its colours, layout and Hub concept as the design reference for the Android app.
