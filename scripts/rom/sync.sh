#!/usr/bin/env bash
# Download LineageOS source. LARGE: wiki says plan 400 GB disk for lineage-21+.
# Ask before running (CLAUDE.md: >50 GB needs user approval).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; source "$here/env.sh"
"$here/shell.sh" bash -lc "cd /src && repo sync"
