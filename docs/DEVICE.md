# Device

- Test device (user confirmed)
- Galaxy Note10, Exynos, codename `d1` (user confirmed)
- Exact model number: `SM-N970F` (verified via `adb shell getprop ro.product.model`)
- Current installed ROM: `lineage_d1-user` Android 15 (API 35), build `BP1A.250505.005`, security patch `2025-06-05`, `ro.modversion=10.7`, GApps/GMS present (`com.google.android.gms`)
- Screen: `1080x2280`, physical density `420` dpi, override density `356` dpi
- Stock firmware version: not recorded (device is already running LineageOS 15-based build)
- Official LineageOS for d1: **23.2 (Android 16)**, maintainer Linux4 (source: lineage_wiki `_data/devices/d1.yml` on GitHub, read 2026-11-05; the wiki site itself returns 403 to automated fetches). Supported branches: 18.1 to 23.2.
- Models covered by d1: SM-N970F, SM-N970F/DS. Screen 2280x1080, 6.3". 8 GB RAM. Exynos 9825. Kernel 4.14.
- Wiki install method: `samloader_rs` (changed from Heimdall on 2026-07-03, commit 8e9d82c86a "Migrate heimdall devices to samloader-rs"). Requires Android 12 stock firmware first (`before_install: needs_specific_android_fw, version 12`).
- Build sources: see `docs/runbooks/build-lineage.md` (repos and commit hashes).
- Recovery entry: Volume Up + Power with USB connected. Download mode: power off, hold both Volume buttons, connect USB.
- GApps: full, flashed with the ROM
- Verified source URLs: https://github.com/LineageOS/lineage_wiki/blob/main/_data/devices/d1.yml , https://github.com/LineageOS/android_device_samsung_d1/tree/lineage-23.2
