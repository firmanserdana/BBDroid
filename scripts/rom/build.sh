#!/usr/bin/env bash
# Baseline build for $DEVICE (wiki: breakfast d1; croot; brunch d1).
# Needs proprietary blobs first: see docs/runbooks/build-lineage.md.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; source "$here/env.sh"
"$here/shell.sh" bash -lc "cd /src && source build/envsetup.sh && breakfast $DEVICE && croot && brunch $DEVICE"
