# Arch Linux host setup

Package names change. Run `pacman -Ss <name>` or check the Arch wiki before assuming any name below. Claude Code should verify each one and update this file with what actually worked.

## Status on this host (verified 2026-11-05)
Kept minimal on purpose: only what Phases 1 to 3 need. Phase 4 tools (container, `repo`, `ccache`, Heimdall) are deferred.

| Item | How | State |
|---|---|---|
| udev rules | `android-udev` (pacman), uaccess tag, no group needed | already installed |
| adb / fastboot | SDK `platform-tools` in `~/Android/Sdk` (no `android-tools` pacman pkg) | installed by Claude |
| Android SDK | Google cmdline-tools 23.0 (`commandlinetools-linux-16111833_latest.zip`, sha1 `e025545c...`) unzipped to `~/Android/Sdk/cmdline-tools/latest`; then only `platform-tools`, `platforms;android-37.0`, `build-tools;37.0.0` | installed by Claude |
| JDK 21 | `jdk21-openjdk` (pacman). System default stays `java-27-openjdk`; Gradle uses `JAVA_HOME` | installed (Claude, via sudo) |
| Env vars | `ANDROID_HOME`, `JAVA_HOME`, PATH added to fish/zsh/bash rc by `scripts/setup-host.sh` | **user runs script** |
| Docker / Podman | already installed (`docker` service active, user in `docker` group) | ready for Phase 4 |
| Disk / RAM | 393 GB free on `/`, 38 GB RAM, 109 GB swap, 12 threads | enough for Phase 4 (re-check before then) |

Note: no Android Studio, no emulator, no system images. Add a platform only if the build asks for it.

## 1. Phone connection
- Packages to look for: `android-tools` (adb, fastboot), `android-udev` (udev rules).
- Enable USB debugging on the phone (Developer options). Plug in, accept the RSA prompt, run `adb devices`.
- If the device shows `no permissions`, follow the Arch wiki "Android Debug Bridge" page for the current udev/group method.

## 2. App development
- JDK: install a current LTS (`jdk17-openjdk` or `jdk21-openjdk`; use what the Android Gradle Plugin version requires).
- Android SDK: either Android Studio (AUR `android-studio`) or the command-line tools (AUR `android-sdk-cmdline-tools-latest`).
  Set `ANDROID_HOME`, then use `sdkmanager` to install `platform-tools`, the target `platforms;android-NN`, and matching `build-tools`.
- Gradle: use the project wrapper (`./gradlew`), do not rely on a system Gradle.
- Emulator is optional; real-device testing on the Note 10 is the primary loop.

Smoke test (Claude Code does this in Phase 1): create a minimal Compose app, `./gradlew assembleDebug`, `adb install -r`, launch it, read `adb logcat`.

## 3. Flashing tools (user runs these, never Claude Code)
- LineageOS' install guide for Samsung devices uses **Heimdall** to flash the recovery. The guide says the official Heimdall binaries are outdated and links LineageOS-built ones; use those. Arch's packaged `heimdall` may be older, so check.
- Alternative is Odin on a Windows machine or VM; only if Heimdall fails.
- Stock firmware download: use a trustworthy tool, verify checksums; record the exact version in `docs/DEVICE.md`.

## 3b. GApps package
Download the GApps zip the LineageOS wiki recommends for the branch/Android version, verify its checksum, and keep it next to the ROM zip. It is flashed in recovery before the first boot.

## 4. LineageOS build environment (Phase 4)
Building AOSP-based ROMs directly on Arch is fragile. Use a container.
- Preferred: `distrobox` or `docker` with an Ubuntu LTS image that LineageOS' build guide supports for the target branch. Verify the supported distro in the Lineage wiki build guide for the branch.
- Resources: plan for roughly 300 GB+ free disk (SSD), 16 GB RAM minimum (32 GB comfortable) plus swap, and several hours for a first build. Verify current numbers in the Lineage build guide.
- Tools: `repo` (AUR or Google's script), `git`, `ccache` (set a 50 GB+ cache), `git-lfs` if the manifest needs it.
- Keep the source tree on its own partition or directory, outside the project repo; the project repo only holds the local manifest and patches.

## 5. Safety on the host
- Keep firmware and keys out of git (`.gitignore`).
- Use a udev rule or group method that does not give every user root access to USB devices.
