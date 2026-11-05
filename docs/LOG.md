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
