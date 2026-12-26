# GitHub Copilot / IDE Agent Instructions for BBDroid

Read [`AGENTS.md`](../AGENTS.md) first for the full architecture, build/release commands, Galaxy Note 10 verification workflow, and critical pitfalls.

Also check:
- [`docs/PLAN.md`](../docs/PLAN.md) — current status and roadmap
- [`docs/LOG.md`](../docs/LOG.md) — chronological verified history and real device benchmarks
- [`docs/TESTING.md`](../docs/TESTING.md) — how to test on the emulator, with a local mail server and on the Note 10

## Key Rules
- Never run flashing, unlocking, or bootloader commands (`fastboot flash`, `heimdall flash`, `odin`, `samloader-rs`, `dd` to device, `adb reboot download`/`bootloader`).
- Never bypass a user screen lock (`adb shell dumpsys trust | grep -i deviceLocked` must be `0` before UI automation).
- Never use `adb install` for BBDroid on the Note 10; it is installed as a KernelSU-Next module there.
- Push, tag or release only when the user asks. No AI attribution in commits, pull requests or release notes.
- Never commit device serials, IMEIs, keystores, passwords, OAuth secrets, firmware images, or `local.properties`.
- No BlackBerry-owned logos, wordmarks, fonts, or sounds. Licensed third-party assets live under `third_party/<name>/` with attribution.
- Keep `--v4-signing-enabled false` (0 `.idsig` files) in packaging scripts and `android:directBootAware="true"` on `QuickstepService`.
