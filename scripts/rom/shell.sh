#!/usr/bin/env bash
# Open a shell (or run a command) in the build container.
#   scripts/rom/shell.sh              -> interactive bash in /src
#   scripts/rom/shell.sh repo status  -> run a command
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; source "$here/env.sh"
repo_root="$(cd "$here/../.." && pwd)"
mkdir -p "$LINEAGE_SRC" "$CCACHE_HOST_DIR" "$BUILDER_HOME"
tty_flags=(-i); [ -t 0 ] && tty_flags=(-it)
exec docker run --rm "${tty_flags[@]}" \
  --hostname lineage-build \
  -e HOME=/home/builder \
  -v "$BUILDER_HOME:/home/builder" \
  -v "$LINEAGE_SRC:/src" \
  -v "$CCACHE_HOST_DIR:/ccache" \
  -v "$repo_root:/bbdroid:ro" \
  "$IMAGE" "${@:-bash}"
