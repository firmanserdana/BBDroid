# Tier 2 and 3: LineageOS integration

Everything here must be verified against official sources for the user's codename before use. Do not guess repo or branch names.

## 0. Facts to verify first (cite each in `docs/DEVICE.md`)
- Codename: **`d1` (Note10)**, confirmed by the user. Exynos only.
- Official LineageOS wiki device page: current version and Android base. For `d1` it is 23.2 (Android 16) per lineage_wiki `d1.yml` (read 2026-11-05). Build the branch the wiki lists, not the one for other Note 10 models.
- The `d1` install page: required stock Android version (Android 12 stock was required for `d2s`; confirm for `d1`), recovery flashing method (wiki now says samloader-rs, since 2026-07-03; read the install page before writing the runbook), and sideload steps.
- The build guide for the matching Lineage branch: supported host distro, disk, RAM.
- Device/kernel/vendor repo names and maintainers from the Lineage manifests (`lineage_wiki` device YAML, `android_device_samsung_*`). Record URLs and commit hashes.

## 1. Baseline build (required before any change)
1. User prepares the container (`docs/ARCH-SETUP.md` section 4) and storage.
2. Claude Code writes `scripts/rom/sync.sh` and `scripts/rom/build.sh` (done 2026-11-05; see `docs/runbooks/build-lineage.md`):
   `repo init` for the verified branch, sync, `breakfast <codename>` (or `lunch`), `brunch`, with `ccache` enabled.
3. Unmodified build must boot on the phone before applying our patches. If baseline fails, fix that first.

## 2. Our changes as a local manifest + patches
Keep them out of the Lineage tree so updates are rebases, not merges.
```
rom/
  local_manifests/bbdroid.xml   # adds our app repo and any extra projects
  patches/<project>/*.patch     # git format-patch output per AOSP project
  overlays/                     # RRO packages (colors, fonts, config)
  prebuilt/                     # our signed APK if not built in-tree
```
Script `scripts/rom/apply-patches.sh` applies patches in order and fails loudly.

## 3. Tier 2 work items
- **Default home:** include launcher as a privileged app in the product makefile (`PRODUCT_PACKAGES`), `priv-app` with a `privapp-permissions` XML. Set it as default home through the role/config overlay (`config_defaultHome`-style overlay; verify the exact resource name in the branch).
- **Recents provider:** implement the `RecentsActivity` contract that Launcher3/Quickstep exposes so Android's recents button/gesture routes to our card switcher. Use the AOSP recents-provider documentation; verify per branch.
- **Gestures:** replace the stock three-button/gesture-nav behaviour with our edge swipes through `NavigationBarController` config overlays where possible; document anything needing SystemUI patches.
- **Theming:** RRO overlays for accent colour, system font, status-bar icons, boot animation (`bootanimation.zip`, original art only), sounds.
- **Hub permissions:** with priv-app status the Hub can receive notifications without a runtime grant; still keep user control and a visible indicator.
- **Signing:** use your own release keys for the ROM (`vendor/lineage-priv`), never the public test keys for a daily device; keep keys offline.

## 4. Tier 3: SystemUI fork (stretch)
Re-plan with the user first. Likely work:
- SystemUI: system-wide Peek gesture window (a touchable overlay on the left edge) that opens a Hub panel hosted by our app.
- Replace the notification shade with a BB10-style quick settings + Hub combo.
- Keep every change behind a feature flag so the phone is still usable if a change breaks.
Expect large rebases on each Lineage version bump. Budget for it.

## 5. Update strategy
- Track one Lineage branch. On each monthly update: sync, reapply patches, rebuild, test, then OTA via sideload.
- Keep a `docs/LOG.md` entry per build: branch commit hash, patch set hash, test results, known issues.

## 6. Test checklist on device after every flash
Play Store sign-in and Google services (GApps flashed with the ROM),  boot, lock screen, fingerprint, Wi-Fi, mobile data, calls, SMS, camera, audio, Bluetooth, USB/MTP, S Pen basics, charging, deep sleep battery drain overnight, launcher gestures, Hub notifications.

## 7. Rollback
Keep the last known good ROM zip and stock firmware. `docs/runbooks/rollback.md` lists the exact verified steps back to stock using Odin/Heimdall. The user runs these.
