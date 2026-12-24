#!/usr/bin/env bash
# Builds and signs a standalone BBDroid release APK that works WITHOUT root
# (and automatically unlocks Shizuku no-root live previews, Usage access, or priv-app when available).
#
# Output: build/outputs/apk/BBDroid-release.apk
#
# Usage:
#   ./scripts/build-apk.sh              # runs ./gradlew assembleRelease, signs, and verifies
#   ./scripts/build-apk.sh --skip-build # signs existing app-release-unsigned.apk
#
# Signing env vars (optional; falls back to ~/.android/debug.keystore with a note):
#   BBDROID_KEYSTORE, BBDROID_KEY_ALIAS, BBDROID_KEYSTORE_PASS, BBDROID_KEY_PASS
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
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

OUT_DIR="$ROOT/build/outputs/apk"
OUT_APK="$OUT_DIR/BBDroid-release.apk"
mkdir -p "$OUT_DIR"
rm -f "$OUT_APK" "$OUT_APK.idsig"

"$APKSIGNER" sign \
  --v4-signing-enabled false \
  --ks "$KS" \
  --ks-pass "pass:$KS_PASS" \
  --ks-key-alias "$KS_ALIAS" \
  --key-pass "pass:$KEY_PASS" \
  --out "$OUT_APK" \
  "$UNSIGNED_APK"
rm -f "$OUT_APK.idsig"

"$APKSIGNER" verify --print-certs "$OUT_APK" | head -n 4
echo "Built: $OUT_APK ($(du -h "$OUT_APK" | cut -f1))"
