# Log

(Claude Code: add an entry per phase: date, change, what was verified on device.)

## 2026-11-05: Phase 1 host prep (partial)
- Installed user-local Android SDK at `~/Android/Sdk` (cmdline-tools 23.0, platform-tools 37.0.1, platforms;android-37.0, build-tools;37.0.0; ~500 MB).
- Installed `jdk21-openjdk` (system default Java left at 27).
- Added `scripts/setup-host.sh`, `.gitignore`; created private GitHub repo.
- Not yet verified on device: `adb devices`, hello-world install.
