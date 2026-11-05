#!/usr/bin/env bash
# One-time setup inside the container + repo init (small, a few hundred MB).
# Does NOT run `repo sync` (that is ~400 GB; see sync.sh).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; source "$here/env.sh"
name="$(git config --global user.name)"; email="$(git config --global user.email)"
"$here/shell.sh" bash -lc "
  set -e
  git config --global user.name '$name'
  git config --global user.email '$email'
  git lfs install
  git config --global trailer.changeid.key 'Change-Id'
  ccache -M 50G && ccache -o compression=true
  cd /src && repo init -u https://github.com/LineageOS/android.git -b $LINEAGE_BRANCH --git-lfs --no-clone-bundle
"
