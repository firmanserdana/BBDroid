#!/usr/bin/env bash
# Build the LineageOS build container image (~1-2 GB). No source download.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; source "$here/env.sh"
docker build -t "$IMAGE" -f "$here/../../rom/container/Containerfile" "$here/../../rom/container"
