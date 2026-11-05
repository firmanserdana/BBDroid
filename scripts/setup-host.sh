#!/usr/bin/env bash
# BBDroid host setup (Arch Linux): minimal, Phases 1-3 only.
# Run as yourself (it calls sudo for pacman). Safe to re-run.
set -euo pipefail

# Only system package needed (root):
#   jdk21-openjdk : LTS JDK for Gradle/AGP (system default jdk-openjdk 27 is newer than AGP supports)
# adb/fastboot come from the user-local SDK platform-tools (~/Android/Sdk), not pacman.
# android-udev (uaccess udev rules, no group needed) is already installed.
sudo pacman -S --needed jdk21-openjdk

# Point Gradle at JDK 21 without changing the system default Java.
grep -q 'BBDroid env' ~/.config/fish/config.fish 2>/dev/null || cat >> ~/.config/fish/config.fish <<'FISH'

# BBDroid env
set -gx ANDROID_HOME $HOME/Android/Sdk
set -gx JAVA_HOME /usr/lib/jvm/java-21-openjdk
fish_add_path -g $ANDROID_HOME/platform-tools $ANDROID_HOME/cmdline-tools/latest/bin
FISH

for rc in ~/.zshrc ~/.bashrc; do
  [ -f "$rc" ] || continue
  grep -q 'BBDroid env' "$rc" || cat >> "$rc" <<'SH'

# BBDroid env
export ANDROID_HOME="$HOME/Android/Sdk"
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
export PATH="$PATH:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin"
SH
done

# Reload udev rules so the phone is accessible without root.
sudo udevadm control --reload-rules && sudo udevadm trigger
echo "Done. Open a new shell, plug in the phone (USB debugging on), run: adb devices"
