#!/usr/bin/env bash
# Builds a universal Magisk / KernelSU / APatch systemless priv-app module zip for BBDroid:
#   build/outputs/privapp/bbdroid-privapp-module.zip
#
# Grants MANAGE_ACTIVITY_TASKS, READ_FRAME_BUFFER, START_TASKS_FROM_RECENTS, REMOVE_TASKS, and BIND_APPWIDGET
# plus hidden-API allowlisting so Active Frames can display real TaskSnapshot app previews.
#
# Usage:
#   ./scripts/privapp/build-module.sh              # builds assembleRelease, signs, and packages
#   ./scripts/privapp/build-module.sh --skip-build # uses existing app-release-unsigned.apk
#
# Signing env vars (optional; falls back to ~/.android/debug.keystore with a warning):
#   BBDROID_KEYSTORE, BBDROID_KEY_ALIAS, BBDROID_KEYSTORE_PASS, BBDROID_KEY_PASS
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"

SKIP_BUILD=0
if [[ "${1:-}" == "--skip-build" ]]; then
  SKIP_BUILD=1
fi

if [[ "$SKIP_BUILD" -eq 0 ]]; then
  ./gradlew assembleRelease
fi

UNSIGNED_APK="$ROOT/app/build/outputs/apk/release/app-release-unsigned.apk"
if [[ ! -f "$UNSIGNED_APK" ]]; then
  echo "ERROR: $UNSIGNED_APK not found. Run ./gradlew assembleRelease first." >&2
  exit 1
fi

ANDROID_SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
APKSIGNER="$(ls "$ANDROID_SDK"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -n 1 || true)"
if [[ -z "$APKSIGNER" || ! -x "$APKSIGNER" ]]; then
  echo "ERROR: apksigner not found under $ANDROID_SDK/build-tools/." >&2
  exit 1
fi
TOOLS_DIR="$(dirname "$APKSIGNER")"
AAPT2="$TOOLS_DIR/aapt2"
ZIPALIGN="$TOOLS_DIR/zipalign"
if [[ ! -x "$AAPT2" || ! -x "$ZIPALIGN" ]]; then
  echo "ERROR: aapt2 or zipalign not found under $TOOLS_DIR." >&2
  exit 1
fi
ANDROID_JAR="$(ls "$ANDROID_SDK"/platforms/android-*/android.jar 2>/dev/null | sort -V | tail -n 1 || true)"
if [[ -z "$ANDROID_JAR" || ! -f "$ANDROID_JAR" ]]; then
  echo "ERROR: android.jar not found under $ANDROID_SDK/platforms/." >&2
  exit 1
fi

if ! command -v zip >/dev/null 2>&1; then
  echo "ERROR: 'zip' command not found. Install it (e.g. sudo pacman -S zip)." >&2
  exit 1
fi

if [[ -n "${BBDROID_KEYSTORE:-}" ]]; then
  KS="$BBDROID_KEYSTORE"
  KS_ALIAS="${BBDROID_KEY_ALIAS:?Set BBDROID_KEY_ALIAS when BBDROID_KEYSTORE is set}"
  KS_PASS="${BBDROID_KEYSTORE_PASS:?Set BBDROID_KEYSTORE_PASS when BBDROID_KEYSTORE is set}"
  KEY_PASS="${BBDROID_KEY_PASS:-$KS_PASS}"
else
  KS="$HOME/.android/debug.keystore"
  KS_ALIAS="androiddebugkey"
  KS_PASS="android"
  KEY_PASS="android"
  echo "NOTE: Using debug keystore ($KS). Set BBDROID_KEYSTORE* env vars for a release key."
fi

VERSION_NAME="$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' "$ROOT/app/build.gradle.kts" | head -n 1)"
VERSION_CODE="$(sed -n 's/.*versionCode = \([0-9]*\).*/\1/p' "$ROOT/app/build.gradle.kts" | head -n 1)"
VERSION_NAME="${VERSION_NAME:-0.10.1}"
VERSION_CODE="${VERSION_CODE:-1}"

OUT_DIR="$ROOT/build/outputs/privapp"
STAGE="$OUT_DIR/stage"
OVERLAY_TMP="$OUT_DIR/overlay-tmp"
OUT_ZIP="$OUT_DIR/bbdroid-privapp-module.zip"

rm -rf "$STAGE" "$OVERLAY_TMP" "$OUT_ZIP"
mkdir -p \
  "$STAGE/META-INF/com/google/android" \
  "$STAGE/system/priv-app/BBDroid" \
  "$STAGE/system/etc/permissions" \
  "$STAGE/system/etc/sysconfig" \
  "$STAGE/system/product/overlay" \
  "$OVERLAY_TMP"

# Disable v4 (.idsig) signing: systemless priv-app mounts don't support fs-verity, so Android rejects APKs with a .idsig next to them.
"$APKSIGNER" sign \
  --v4-signing-enabled false \
  --ks "$KS" \
  --ks-pass "pass:$KS_PASS" \
  --ks-key-alias "$KS_ALIAS" \
  --key-pass "pass:$KEY_PASS" \
  --out "$STAGE/system/priv-app/BBDroid/BBDroid.apk" \
  "$UNSIGNED_APK"
rm -f "$STAGE/system/priv-app/BBDroid/BBDroid.apk.idsig"

# Compile static RRO overlay so Android 15 grants signature|recents permissions to BBDroid via config_recentsComponentName.
"$AAPT2" compile --dir "$ROOT/rom/privapp/recents-overlay/res" -o "$OVERLAY_TMP/res.zip"
"$AAPT2" link \
  -I "$ANDROID_JAR" \
  --manifest "$ROOT/rom/privapp/recents-overlay/AndroidManifest.xml" \
  --min-sdk-version 31 \
  --target-sdk-version 35 \
  --version-code "$VERSION_CODE" \
  --version-name "$VERSION_NAME" \
  -o "$OVERLAY_TMP/overlay-unaligned.apk" \
  "$OVERLAY_TMP/res.zip"
"$ZIPALIGN" -p -f 4 "$OVERLAY_TMP/overlay-unaligned.apk" "$OVERLAY_TMP/overlay-aligned.apk"
"$APKSIGNER" sign \
  --v4-signing-enabled false \
  --ks "$KS" \
  --ks-pass "pass:$KS_PASS" \
  --ks-key-alias "$KS_ALIAS" \
  --key-pass "pass:$KEY_PASS" \
  --out "$STAGE/system/product/overlay/BBDroidRecentsOverlay.apk" \
  "$OVERLAY_TMP/overlay-aligned.apk"
rm -f "$STAGE/system/product/overlay/BBDroidRecentsOverlay.apk.idsig"

cp "$ROOT/rom/privapp/privapp-permissions-io.github.firmanserdana.bbdroid.xml" \
  "$STAGE/system/etc/permissions/privapp-permissions-io.github.firmanserdana.bbdroid.xml"
cp "$ROOT/rom/privapp/hiddenapi-package-whitelist-io.github.firmanserdana.bbdroid.xml" \
  "$STAGE/system/etc/sysconfig/hiddenapi-package-whitelist-io.github.firmanserdana.bbdroid.xml"

cat > "$STAGE/module.prop" <<EOF
id=bbdroid_privapp
name=BBDroid Priv-App (Live Active Frames)
version=v${VERSION_NAME}
versionCode=${VERSION_CODE}
author=BBDroid
description=Installs BBDroid as a privileged launcher with TaskSnapshot permissions for live Active Frame app previews (systemless).
EOF

cat > "$STAGE/customize.sh" <<'EOF'
if [ "$API" -lt 31 ]; then
  abort "! BBDroid requires Android 12 (API 31) or newer (detected API $API)."
fi
ui_print "- Installing BBDroid privileged app and allowlists..."
set_perm_recursive "$MODPATH/system/priv-app/BBDroid" 0 0 0755 0644
set_perm "$MODPATH/system/etc/permissions/privapp-permissions-io.github.firmanserdana.bbdroid.xml" 0 0 0644
set_perm "$MODPATH/system/etc/sysconfig/hiddenapi-package-whitelist-io.github.firmanserdana.bbdroid.xml" 0 0 0644
set_perm_recursive "$MODPATH/system/product/overlay" 0 0 0755 0644
ui_print "- Done. Reboot to activate live Active Frame previews."
EOF

cat > "$STAGE/META-INF/com/google/android/update-binary" <<'EOF'
#!/sbin/sh
#################
# Initialization
#################
umask 022

ui_print() { echo "$1"; }

require_new_magisk() {
  ui_print "*******************************"
  ui_print " Please install Magisk v20.4+! "
  ui_print "*******************************"
  exit 1
}

OUTFD=$2
ZIPFILE=$3

mount /data 2>/dev/null
[ -f /data/adb/magisk/util_functions.sh ] || require_new_magisk
. /data/adb/magisk/util_functions.sh
[ $MAGISK_VER_CODE -lt 20400 ] && require_new_magisk

install_module
exit 0
EOF
chmod 755 "$STAGE/META-INF/com/google/android/update-binary"
echo "#MAGISK" > "$STAGE/META-INF/com/google/android/updater-script"

(cd "$STAGE" && zip -r9 "$OUT_ZIP" . >/dev/null)
rm -rf "$STAGE" "$OVERLAY_TMP"

echo "Built: $OUT_ZIP ($(du -h "$OUT_ZIP" | cut -f1))"
unzip -l "$OUT_ZIP"
