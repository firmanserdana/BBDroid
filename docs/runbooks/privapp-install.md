# Runbook: Enabling Live Active Frame App Previews (`priv-app` / Shizuku)

> **Don't have root?** You do **not** need this module to get live previews or all-apps tracking! The exact same
> BBDroid APK (`./scripts/build-apk.sh`) works without root:
> - **Usage access (no root, no extra app):** open **Settings → Permissions → Allow Usage access** so Active Frames
>   tracks all recently opened apps across the phone.
> - **Shizuku (no root, locked bootloader OK):** install Shizuku, start it via Wireless Debugging (Android 11+), then
>   tap **Settings → Permissions → Enable live app previews via Shizuku (no root)** to unlock real `TaskSnapshot`
>   window previews, task resume, and task close without rooting.
>
> Use Option A or Option B below if you *also* want BBDroid's built-in `QuickstepService`, rising swipe-up overlay,
> `EFFECT_TICK` haptics, and silent `BIND_APPWIDGET` without running Shizuku.

Android restricts real recent-app screenshots (`TaskSnapshot` / `MANAGE_ACTIVITY_TASKS` / `READ_FRAME_BUFFER`) to
**privileged system launchers** (or shell UID via Shizuku). When installed as a regular app without Shizuku, BBDroid
safely falls back to icon/Hub cards (plus Usage access when granted) and live widget frames.

When installed as a `priv-app` with its allowlists, BBDroid automatically detects `MANAGE_ACTIVITY_TASKS` at runtime
and switches Active Frames to real recent-app window previews.

---

## Option A (Recommended): Systemless Magisk / KernelSU / APatch Module

Best choice on an already-installed LineageOS ROM: it works identically across Magisk, KernelSU, and APatch, never
modifies `/system`, survives normal app updates, and rolls back cleanly with one tap.

> **Prerequisite:** Your phone must have **Magisk**, **KernelSU**, or **APatch** installed (none is currently present
> on the Galaxy Note 10 checked on 2026-12-24). Per project safety rules, flashing/rooting commands are run by **you**,
> not by automation.

### 1. Build the module zip on your PC
```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME=~/Android/Sdk
./scripts/privapp/build-module.sh
```
Output: `build/outputs/privapp/bbdroid-privapp-module.zip`

Contents:
- `system/priv-app/BBDroid/BBDroid.apk` (R8-minified release build, signed without v4 `.idsig` so fs-verity is not required on systemless mounts)
- `system/etc/permissions/privapp-permissions-io.github.firmanserdana.bbdroid.xml`
- `system/etc/sysconfig/hiddenapi-package-whitelist-io.github.firmanserdana.bbdroid.xml`
- `system/product/overlay/BBDroidRecentsOverlay.apk` (static RRO overlay setting `config_recentsComponentName` to `io.github.firmanserdana.bbdroid/dev.example.bbdroid.quickstep.RecentsActivity`)

> **Why is `BBDroidRecentsOverlay.apk` included?** On Android 15, `MANAGE_ACTIVITY_TASKS` and `READ_FRAME_BUFFER`
> have protection level `signature|recents` (and `REMOVE_TASKS` has `signature|recents|role`), not `privileged`.
> Android grants them exclusively to the package named in `android:string/config_recentsComponentName`.
> **Gesture navigation:** BBDroid ships a built-in `QuickstepService` (`android.intent.action.QUICKSTEP_SERVICE`,
> `android:directBootAware="true"`) that connects automatically to SystemUI's `OverviewProxyService` on boot to
> restore bottom-edge swipe-up to Active Frames and horizontal swipe quick-switching between recent apps (replacing
> `NexusLauncher`'s Quickstep animations). Disabling or removing the module restores `NexusLauncher` in one reboot.

*(Optional)* For a personal release keystore instead of the debug keystore:
```sh
BBDROID_KEYSTORE=~/my.jks BBDROID_KEY_ALIAS=bbdroid BBDROID_KEYSTORE_PASS=... \
  ./scripts/privapp/build-module.sh
```

### 2. Push and install (you run this)
```sh
adb push build/outputs/privapp/bbdroid-privapp-module.zip /sdcard/Download/
```
1. If you previously installed BBDroid signed with a **different** keystore, uninstall it first.
2. Open **Magisk → Modules → Install from storage** (or **KernelSU / APatch → Modules → Install**).
3. Select `Download/bbdroid-privapp-module.zip` and wait for *"Done. Reboot to activate live Active Frame previews."*
4. **KernelSU / KernelSU-Next only:** Make sure **Umount modules** (Settings → global default, or BBDroid's App
   Profile) is **disabled**; otherwise KernelSU unmounts `/system/priv-app/BBDroid/BBDroid.apk` from BBDroid's own
   process and it crashes with `NullPointerException: Resources.getAssets()`.
5. **Reboot** the phone.

### 3. Verify
- Open BBDroid → long-press **Active Frames** → **Settings → Permissions**. It should read:
  **`Live app frame previews (priv-app): active`**.
- Or over `adb`:
  ```sh
  adb shell dumpsys package io.github.firmanserdana.bbdroid | grep -E 'MANAGE_ACTIVITY_TASKS|READ_FRAME_BUFFER|START_TASKS_FROM_RECENTS'
  ```
  Each should show `granted=true`.

### Rollback
Disable or remove **BBDroid Priv-App (Live Active Frames)** in Magisk / KernelSU / APatch and reboot. BBDroid
automatically reverts to Tier 1 frames if installed as a normal app.

---

## Option B: LineageOS Tier 2 ROM Build (no root needed)

If you build LineageOS yourself (`docs/runbooks/build-lineage.md`), copy `rom/privapp/` (plus your signed `BBDroid.apk`)
into your device/vendor tree (e.g., `vendor/bbdroid/`) and add to your product makefile:

```makefile
PRODUCT_PACKAGES += BBDroid
```

`rom/privapp/Android.bp` installs `BBDroid.apk` into `/system_ext/priv-app/BBDroid/` alongside both XML allowlists
and the `BBDroidRecentsOverlay` static RRO in `/product/overlay/` (matching where LineageOS places
`NexusLauncherRelease`, `com.android.launcher3.xml`, and `PixelConfigOverlayCommon.apk` on `d1`).

> **Why not direct recovery `/system` writes?** Modern Android 15 devices (including `d1`) use dynamic/logical
> partitions (`dm-*`), which are read-only and overwritten by every ROM update. Use Option A or Option B instead.
