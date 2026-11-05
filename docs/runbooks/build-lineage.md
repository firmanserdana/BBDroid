# Runbook: baseline LineageOS build for d1 (Phase 4)

Source of truth: LineageOS wiki build guide for d1 (https://wiki.lineageos.org/devices/d1/build).
The wiki site returns HTTP 403 to automated fetches, so facts below were read from the wiki's source on GitHub
(`LineageOS/lineage_wiki`, `_data/devices/d1.yml` and `_includes/templates/device_build*.md`) on **2026-11-05**.
Re-check before a fresh build.

> **Status 2026-11-05: parked.** User chose to focus on the launcher (Tier 1) first. Only the container image is built;
> `repo init`/`repo sync` have not run. Resume from step 2 when Phase 4 starts.

## Verified facts (2026-11-05)
| Fact | Value | Source |
|---|---|---|
| Current branch | `lineage-23.2` (Android 16), promoted 2026-02-07 | `d1.yml` `current_branch: 23.2`; commit "Initial promotions to 23.2" |
| Supported branches | 18.1, 19.1, 20, 21, 22.1, 22.2, 23.0, 23.2 | `d1.yml` `versions` |
| Device tree | `LineageOS/android_device_samsung_d1` @ `lineage-23.2` (e9d091a2c040, 2026-09-15) | GitHub API |
| Dependency | `android_device_samsung_exynos9820-common` -> `device/samsung/exynos9820-common` (38af956a4eec) | `lineage.dependencies` in device tree |
| Kernel | `LineageOS/android_kernel_samsung_exynos9820` @ `lineage-23.2` (a412cfaf86b9), 4.14 | `d1.yml`, GitHub API |
| Manifest | `LineageOS/android` @ `lineage-23.2` (3f9562ae3693, 2026-11-03) | GitHub API |
| Blob extraction | device tree has `extract-files.py` | device tree listing |
| Host requirement (lineage-21+) | 64 GB RAM, 400 GB storage (+ccache) | wiki build guide |

**This host:** 38 GB RAM + ~110 GB swap (zram + partition), **391 GB free** on `/` (btrfs, `@home`).
RAM: below the recommendation; the build will be slower and may need fewer parallel jobs (e.g. `m -j8`) if it OOMs.
Disk: **below 400 GB.** Free up space or use another disk before `repo sync`. The second NVMe (`nvme0n1p3`, 475 GB) is NTFS (Windows?);
don't build on NTFS. Decide with Claude before syncing.

## Layout
- Container: Docker, image `bbdroid-lineage-build:24.04` from `rom/container/Containerfile` (Ubuntu 24.04 LTS, wiki package list).
- Host dirs (outside the project repo, in `@home` so snapper's root config does not snapshot them):
  - `~/android/lineage` -> `/src` (source tree)
  - `~/android/ccache` -> `/ccache` (50 GB cap, compressed)
  - `~/android/builder-home` -> container `$HOME` (git config, repo state)
  - project repo -> `/bbdroid` (read-only)
- Paths/branch are set in `scripts/rom/env.sh`.

## Steps
1. `scripts/rom/build-image.sh`: build the container image (~1-2 GB). **Done by Claude 2026-11-05.**
2. `scripts/rom/init.sh`: git identity, `git lfs install`, Change-Id trailer, `ccache -M 50G`, then
   `repo init -u https://github.com/LineageOS/android.git -b lineage-23.2 --git-lfs --no-clone-bundle`. Small download.
3. **Needs user approval (~400 GB):** `scripts/rom/sync.sh` runs `repo sync`. Expect hours.
4. Proprietary blobs. Choose one:
   - Wiki method A: phone running the latest LineageOS 23.2, adb + root enabled, then in
     `device/samsung/d1` run `./extract-files.py`. Inside the container, adb needs USB passthrough; easier to run it on the host
     against the bind-mounted tree (`~/android/lineage/device/samsung/d1`).
   - Wiki method B: "Extracting proprietary blobs from installable zip" (https://wiki.lineageos.org/extracting_blobs_from_zips) using the
     official d1 LineageOS zip. No phone needed.
   - Not official LineageOS: TheMuppets vendor repos `TheMuppets/proprietary_vendor_samsung_d1` and
     `..._exynos9820-common` both have a `lineage-23.2` branch (checked 2026-11-05). They can be added through a local manifest.
5. `scripts/rom/build.sh`: `source build/envsetup.sh; breakfast d1; croot; brunch d1`.
   Output: `$OUT/recovery.img` and `lineage-23.2-<date>-UNOFFICIAL-d1.zip` (in `~/android/lineage/out/target/product/d1/`).
6. Flashing is a separate runbook (`install-lineage.md`, to be written). **Claude never flashes.**

## Rollback / cleanup
Nothing here touches the phone. To reclaim disk: `rm -rf ~/android/lineage/out` (build output) or remove `~/android` entirely;
`docker image rm bbdroid-lineage-build:24.04`.
