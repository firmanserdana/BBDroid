#!/usr/bin/env bash
# Baseline & 24h battery/resource soak check for BBDroid (priv-app + QuickstepService).
# Never prints device serial numbers.
#
# Usage:
#   ./scripts/device/battery-soak-check.sh --reset   # reset batterystats & gfxinfo counters
#   ./scripts/device/battery-soak-check.sh           # print current soak report
set -euo pipefail

PKG="io.github.firmanserdana.bbdroid"

if ! adb get-state >/dev/null 2>&1; then
  echo "ERROR: No adb device connected/authorized." >&2
  exit 1
fi

if [[ "${1:-}" == "--reset" ]]; then
  adb shell "dumpsys batterystats --reset >/dev/null && dumpsys gfxinfo $PKG reset >/dev/null"
  echo "Reset batterystats and gfxinfo for $PKG at $(date -Iseconds)."
  exit 0
fi

echo "=== BBDroid Battery Soak Report ($(date -Iseconds)) ==="
adb shell "
PKG=$PKG
UID=\$(dumpsys package \$PKG | sed -n 's/.*appId=\([0-9]*\).*/\1/p' | head -n 1)
echo \"Package: \$PKG (appId=\$UID)\"

echo '--- Battery stats (summary) ---'
dumpsys batterystats \$PKG 2>/dev/null | grep -E 'Discharge:|Estimated power|Wake lock|Job |Sensor|Foreground|Total cpu|Mobile network|Wifi' | head -n 25 || true

echo '--- Memory ---'
dumpsys meminfo \$PKG 2>/dev/null | grep -E 'TOTAL PSS:|Views:|ViewRootImpl:|AppContexts:|Activities:|WebViews:' | head -n 8 || true

echo '--- GFX / Jank ---'
dumpsys gfxinfo \$PKG 2>/dev/null | grep -E 'Total frames rendered:|Janky frames:|50th percentile:|90th percentile:|95th percentile:|99th percentile:' | head -n 10 || true

echo '--- Power / Wakelocks ---'
dumpsys power 2>/dev/null | grep -i \"\$PKG\" | head -n 10 || echo 'none'

echo '--- JobScheduler ---'
dumpsys jobscheduler 2>/dev/null | grep -A 2 \"\$PKG\" | head -n 10 || echo 'none'

echo '--- CPU snapshot ---'
dumpsys cpuinfo 2>/dev/null | grep -i \"\$PKG\" | head -n 5 || echo '0% (not in top CPU list)'
"
