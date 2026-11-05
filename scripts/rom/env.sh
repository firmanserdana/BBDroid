# Shared paths for ROM build scripts. Override via environment if needed.
BBDROID_ROM_ROOT="${BBDROID_ROM_ROOT:-$HOME/android}"
LINEAGE_SRC="${LINEAGE_SRC:-$BBDROID_ROM_ROOT/lineage}"      # repo checkout (~400 GB once synced)
CCACHE_HOST_DIR="${CCACHE_HOST_DIR:-$BBDROID_ROM_ROOT/ccache}"
BUILDER_HOME="${BUILDER_HOME:-$BBDROID_ROM_ROOT/builder-home}" # persistent container $HOME (git config)
IMAGE="${IMAGE:-bbdroid-lineage-build:24.04}"
LINEAGE_BRANCH="${LINEAGE_BRANCH:-lineage-23.2}"  # d1 current_branch per lineage_wiki _data/devices/d1.yml (2026-11-05)
DEVICE="${DEVICE:-d1}"
