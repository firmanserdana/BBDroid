# AGENTS.md — Guide for AI Agents Working on BBDroid

Read this file first. Then, as needed:
- [`docs/PLAN.md`](docs/PLAN.md): status and roadmap. [`docs/LOG.md`](docs/LOG.md): what was changed and verified, newest last.
- [`docs/TESTING.md`](docs/TESTING.md): emulator, mail test server, Note 10, UI helper script and known traps. Read it before touching a device.
- [`docs/runbooks/`](docs/runbooks): module install, signing, Gmail and Microsoft setup, ROM build.

`CLAUDE.md` and `.github/copilot-instructions.md` point here. Keep facts in this file so they don't drift apart.

## 1. Project Overview & Current State
- **App:** **BBDroid** — a BlackBerry OS 10-style Android launcher (Hub | Active Frames | adaptive Paged App Grid, Quick Settings, Peek, IMAP/Gmail/Microsoft mail).
- **Identifiers:** `applicationId = io.github.firmanserdana.bbdroid`, Kotlin `namespace = dev.example.bbdroid`, log tag `BBDroid`.
- **SDK:** `minSdk = 31` (Android 12), `compileSdk = targetSdk = 37`, Kotlin + Jetpack Compose + Gradle Kotlin DSL + version catalog (`gradle/libs.versions.toml`).
- **Single-APK 4-Tier Architecture (`RecentsRepository.kt`):** One APK automatically selects the best available backend at runtime:
  1. `PRIV_APP` — root systemless module (`bbdroid_privapp`) or custom ROM: direct `ActivityTaskManager`, live `TaskSnapshot` previews, `QuickstepService`, rising swipe-up overlay, `EFFECT_TICK` haptics, silent `BIND_APPWIDGET`.
  2. `SHIZUKU` — no root (Wireless Debugging / ADB): `ShizukuBinderWrapper` + `HiddenApiBypass` around `activity_task` for live `TaskSnapshot` previews, resume, and close.
  3. `USAGE_STATS` — no root, no Shizuku: `UsageStatsManager` for all-apps recent tracking.
  4. `LAUNCHER_ONLY` — plain user install: BBDroid-tracked frames + live dark-themed widgets.
- **Test device:** Samsung Galaxy Note 10 (`SM-N970F`, Exynos, codename `d1`, `lineage_d1-user`, Android 15 / API 35, `1080×2280` at `356` dpi override).
- **Version:** `0.12.1` (`versionCode = 8`).
- **Reference design:** `docs/reference/retro-shell.html` (visual prototype).

## 2. Hard Safety & Privacy Rules
- **Never run flashing, unlocking, or bootloader commands:** no `fastboot flash`, `fastboot erase`, `heimdall flash`, `samloader-rs`, `odin`, `dd` to a device, or `adb reboot download` / `adb reboot bootloader`. Only normal `adb install`, KernelSU-Next module install via UI (when authorized), and normal `adb reboot`.
- **Never bypass a user screen lock.** Always check `adb shell dumpsys trust | grep -i deviceLocked` before UI automation; stop immediately if `deviceLocked=1`.
- **Never commit or paste private/sensitive data:** device serial numbers, IMEIs, keystores, passwords, OAuth secrets, firmware images, or `local.properties`.
- **No BlackBerry-owned assets:** no BlackBerry logos, wordmarks, fonts, or sounds. Third-party assets must be permissively licensed, vendored under `third_party/<name>/` with attribution, and credited in `README.md` (currently **Subway** icon set, CC BY 4.0).
- **Never invent device facts:** verify codenames, branches, partitions, and APIs against official upstream docs or directly on the connected device, and cite sources.
- **Stop and ask the user** before anything irreversible or requiring > 50 GB of disk.
- **Push, tag and release only when the user asks for it.** The repository is public. One request covers one release.
- **No AI attribution** in commits, pull requests, tags or release notes: no agent names, `Co-Authored-By` or "Generated with" lines. The user has asked for this explicitly, and it overrides an agent's default.
- **The Note 10 holds the user's real notifications.** Test with items you post yourself, and don't quote Hub content anywhere.

## 3. Codebase & Module Map
```text
app/src/main/kotlin/dev/example/bbdroid/
  data/
    AppRepository.kt          LauncherApps list (all profiles), icons, app shortcuts, uninstall, App info
    ContactsRepository.kt     Contact search
    RecentsRepository.kt      4-tier recents, TaskSnapshot downscale (900px) & diff-cache, Shizuku
    MediaFrameRepository.kt   Now Playing MediaSessionManager Active Frame
    WidgetRepository.kt       AppWidgetHost (0xBB10), ordered widget ids
    QuickSettings.kt          Torch, DND, auto-rotate, brightness, system panel intents
    LayoutBackup.kt           SAF JSON backup/restore (frames, folders, look, transparency, QS, speed-dial)
    UpdateChecker.kt          On-demand GitHub Releases version check
    hub/                      HubListenerService, HubLive (live notification handles), HubRepository, HubSnooze (WorkManager),
                              Room DB (hub.db v4, exportSchema=true)
    mail/                     MailProvider (ImapProvider with Angus Mail, GmailProvider), MailSync, Outbox, DraftFiles,
                              MicrosoftAuth (OAuth PKCE), MailNotifier, SecretStore (Keystore)
    people/                   ContactPhotos, Calendar Agenda
  domain/                     Pure, Android-free logic (unit-tested):
    AppEntry.kt, AppSearch.kt, AppGridOrder.kt (folders/sort/slots), FrameStack.kt, GestureConfig.kt,
    GridSpec.kt (GridDensity), HardwareKeyRouter.kt (SpeedDial), HomePages.kt, HubKind.kt,
    InstantAction.kt (math/call/mail/toggles), QsTileId.kt, QuickSwitch.kt (order while switching apps)
  quickstep/
    BottomGestureDetector.kt  Pure edge-zone & swipe-up/quick-switch/PEEK_HUB detector (unit-tested)
    EdgePeekOverlay.kt        Non-focusable left-edge Hub Peek overlay (TYPE_NAVIGATION_BAR_PANEL)
    QuickstepService.kt       IOverviewProxy binder (directBootAware=true), haptics
    RecentsActivity.kt        Named by the recents overlay; only goes Home
    SwipeUpOverlay.kt         Rising bar during a swipe-up
  ui/
    HomeActivity.kt           Single activity, edge-to-edge, hardware key dispatch
    HomeViewModel.kt          Launcher/frames/grid/look/transparency/backup state
    HubController.kt          Hub/mail/compose/outbox/agenda/frameHub state (Dispatchers.Default)
    HomeScreen.kt             HorizontalPager (Hub | Frames | App Grid), Peek, QS, HomeBottomChrome
    HomeComponents.kt         AppTile, AppGridPage, PageIndicator, BottomBar, AppActionSheet, SearchPanel
    FramesPage.kt             Widget/Recent/App cards, FrameShell, EditBar (Close all)
    HubPage.kt                Hub list, filters, selection and undo bars; HubUi state classes
    HubReader.kt, MailCompose.kt (+ ComposeDraft), MailSetupScreen.kt, OAuthRedirectActivity.kt
    SettingsScreen.kt         Home role, Look (icons, wallpaper, transparency, corners), Hub, Mail, Permissions
    Look.kt                   LaunchTracker (onPlaced), Option/Choice, keyboardOverlapPadding
    theme/                    Theme.kt (BB tokens, BBAccent), Shapes.kt (BBShapes), Transparency.kt (BBTransparency)
app/src/main/baseline-prof.txt  Curated ART baseline profile for startup/hot paths
hidden-stubs/                 compileOnly stubs for InputChannel, InputMonitor, BatchedInputEventReceiver, InputManagerGlobal
rom/privapp/                  privapp-permissions XML, hiddenapi-whitelist XML, recents-overlay RRO, Android.bp
docs/runbooks/release-signing.md  CI release keystore secret setup runbook
scripts/
  build-apk.sh                Signs standalone build/outputs/apk/BBDroid-release.apk (no .idsig)
  privapp/build-module.sh     Packages build/outputs/privapp/bbdroid-privapp-module.zip (+ BBDroidRecentsOverlay.apk)
  device/ui.sh                Drives the app over adb: tap/hold by label, gesture and undo checks, module install
  device/battery-soak-check.sh  Memory/CPU/wakelock/gfxinfo soak report helper
.github/workflows/release.yml Tests and builds on v* tags; publishes only if the release doesn't exist yet (see §4)
```

### How things connect
- **Notification to Hub:** `HubListenerService` writes a `HubItem` to Room and keeps its `PendingIntent`s in `HubLive` (memory only, so reply and open work only while the notification is in the shade). `HubRepository` reads and acts, `HubController` filters and groups, `HubPage` draws `HubUi`.
- **Mail to Hub:** `MailSync` stores mails as `HubItem`s too, with the package `mail:<accountId>` and server details as JSON in `meta` (`MailMeta`). `MailMeta.conversation` groups a thread. Actions go to the server through `MailProvider`; failed sends that may work later go to `Outbox`.
- **Errors:** providers throw `MailException` (`retryable = true` means wait and try again). `HubController.tryRun` shows the message in the Hub. Nothing in mail may crash the launcher, because it is the user's home screen.
- **Home screen state:** `HomeViewModel` for the launcher, `HubController` for Hub and mail. `HomeScreen` collects both and passes plain state and callbacks down.

### Where to make common changes
| To add | Touch |
|---|---|
| A setting | `HomeViewModel` (flow, setter, pref key, **and** its backup export and restore), `SettingsScreen` |
| A Hub row action | `HubUi` or a sub-state in `HubPage.kt`, the wiring in `HomeScreen`, logic in `HubController`, plus a TalkBack `customActions` entry |
| A mail account field | `MailAccount` with `toJson` **and** `fromJson` (with a default for old data); reset it in `startMailWatch` if it doesn't affect the connection |
| A column or table | `HubItem`/`HubDatabase`: bump the version, write a migration, commit the schema, extend the migration test |
| An overlay or closable screen | `closeTopLayer()` and `goHome()` in `HomeScreen`, so Back, Escape and Home close it |
| A system permission | The manifest **and** `rom/privapp/privapp-permissions-*.xml`; without the second a privileged app can stop the phone from booting |

## 4. Build, Test, Package & Release Commands
Always set JDK 21 and Android SDK paths:
```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
export ANDROID_HOME="$HOME/Android/Sdk"
export PATH="$JAVA_HOME/bin:$ANDROID_HOME/build-tools/36.0.0:$PATH"

# Unit tests, lint, debug + R8 release builds
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease

# Package signed standalone APK (no-root / Shizuku)
./scripts/build-apk.sh --skip-build

# Package universal Magisk / KernelSU / APatch module (must contain 0 .idsig files!)
./scripts/privapp/build-module.sh --skip-build
unzip -l build/outputs/privapp/bbdroid-privapp-module.zip | grep -c idsig   # expect 0
```
### Release (only when the user asks)
**Don't push a `v*` tag yourself.** The repository has no signing secrets, so a release built by GitHub Actions gets a random debug key and can't be installed over earlier versions. Build and sign on the user's PC, whose `~/.android/debug.keystore` signed all releases so far. The workflow then sees that the release exists and leaves it alone.

1. Bump `versionCode` and `versionName` in `app/build.gradle.kts` and the version in §1. Update `docs/LOG.md`. Commit, and check `git log origin/main..HEAD` for attribution lines and private data.
2. `assembleRelease`, `build-apk.sh --skip-build`, `build-module.sh --skip-build`, all from the final commit.
3. Compare the certificate with the previous release: `apksigner verify --print-certs`. It must be the same.
4. Write `SHA256SUMS.txt` with **basenames only** (`BBDroid-release.apk`, `bbdroid-privapp-module.zip`).
5. `git push origin main`, then `gh release create vX.Y.Z --draft --target "$(git rev-parse HEAD)" --title "BBDroid vX.Y.Z" --notes-file ...` with the three files. `--target` needs the full 40-character SHA.
6. Download the draft's files, check the sums, install that module on the Note 10 and run the checks from `docs/TESTING.md` §4.
7. `gh release edit vX.Y.Z --draft=false --latest`. This creates the tag and starts the workflow; when it's done, confirm that the files' digests haven't changed.

Release notes say what was tested and what wasn't.

## 5. On-Device Verification Workflow (Galaxy Note 10 `SM-N970F`)
`scripts/device/ui.sh` does the steps below (`module-install`, `reboot`, `health`, `gestures`, `undo`). Details and traps: [`docs/TESTING.md`](docs/TESTING.md).
- **Pre-check:** `adb get-state` and `adb shell dumpsys trust | grep -i deviceLocked` (must be `deviceLocked=0` before UI actions).
- **KernelSU-Next App Profile (already configured):** Global **Umount modules = ON**; BBDroid Custom Profile **Superuser = OFF, Umount modules = OFF**. Do not toggle global Umount off unless needed for debugging.
- **Installing updated module:** `su` is not granted to `adb shell` on this Note 10. Run `ui.sh module-install <zip>`, or by hand: push the zip to `/sdcard/Download/` under a new name (`bbdroid-privapp-module.zip` there is the user's rollback copy), open KernelSU-Next (`com.rifsxd.ksunext`), go to **Module → Install**, select your file, confirm **`Flash success`**, then run a normal `adb reboot`. **Do not** use `adb install -r` to test priv-app updates (it creates a `/data/app` shadow overlay over `/system/priv-app/BBDroid`).
- **Post-boot health checks:**
  ```sh
  adb shell dumpsys activity service com.android.systemui/.SystemUIService | grep -E "isConnected|mIsEnabled|mBound"
  adb logcat -d | grep -iE "AndroidRuntime|FATAL EXCEPTION"
  adb shell dumpsys meminfo io.github.firmanserdana.bbdroid | grep -E "TOTAL PSS|Native Heap|Dalvik Heap|Graphics"
  adb shell dumpsys gfxinfo io.github.firmanserdana.bbdroid | grep -E "Total frames|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile|Slow UI thread|Missed Vsync"
  ```
- **Visual checks:** Capture screenshots with `adb exec-out screencap -p > <path>.png` and inspect them directly. Clean up any temporary `/sdcard/ui.xml` dumps.
- **Logging:** Record every verified phase/change and real benchmark numbers in `docs/LOG.md`.

## 6. Critical Pitfalls (Do Not Regress)
- **No APK Signature Scheme v4 (`.idsig`):** Keep `--v4-signing-enabled false` and `rm -f *.idsig` in both `scripts/build-apk.sh` and `scripts/privapp/build-module.sh`; Android rejects mounted priv-app APKs with `.idsig` (`fs-verity errno 13`).
- **`QuickstepService` must keep `android:directBootAware="true"`:** SystemUI's `OverviewProxyService` resolves it before user unlock during boot.
- **Compose BOM pinned to `2026.09.00`:** Newer `2026.12.00` requires `compileSdk 37.1`.
- **Adaptive icon folder:** Keep `mipmap-anydpi-v26` (AAPT2 requires `v26` for `<adaptive-icon>`).
- **Room migrations:** `exportSchema = true` with exported JSON schemas in `app/schemas/`; never re-add `fallbackToDestructiveMigration`.
- **R8 / ProGuard rules (`app/proguard-rules.pro`):** Keep Angus Mail service providers, Shizuku, `HiddenApiBypass`, and `:hidden-stubs` rules (debug builds hide missing-provider crashes).
- **Transparency invariants:**
  - Keep root `Box` in `HomeScreen.kt` `Color.Transparent` when `wallpaper == true` so **App Grid**, **Active Frames**, and **Hub** control alpha independently.
  - Skip `Modifier.shadow()` on `FrameShell` while `t.framesTranslucent == true` (avoids dark shadow boxes behind glass cards).
  - Keep default `HubRow` and `RailEntry` backgrounds `Color.Transparent` (not `BB.AppBackground`/`BB.Background`) so Hub alpha isn't double-painted.
- **Performance invariants:**
  - In `RecentsRepository.loadSnapshot()`, call `copied.recycle()` **only** when `scaled !== copied`.
  - Keep `LaunchTracker.modifier` on `Modifier.onPlaced` (not `onGloballyPositioned`) to avoid 40× root-coordinate walks during pager drags.
  - Keep `HomeBottomChrome` isolated so bottom-bar drag ticks never recompose `HomeScreen` or `HorizontalPager`.
  - Reuse cached brushes/`TextStyle`s on `BBTransparency` and `remember` `HubUi` sub-states.
- **Keystore & backup safety:** Secrets are AES-GCM Keystore encrypted and `android:allowBackup="false"` excludes all backup/transfer domains. Do not weaken `isSafeMailUrl` or WebView restrictions in `MailHtmlView`.
- **v0.11 invariants:**
  - Keep `BB.Accent` initialized to a pure default `Color(0xFF00A8DF)` (safe for unit tests with no Android `Context`).
  - Keep `HubRow` swipe strictly left-to-right on page 0 with `detectRightDrag` (`ui/Gestures.kt`). `detectHorizontalDragGestures` claims both directions and blocks paging back to Active Frames.
  - Wrap `MediaSessionManager.getActiveSessions` in `runCatching` (throws `SecurityException` when Notification Access is off).
  - Keep `EdgePeekOverlay` using `TYPE_NAVIGATION_BAR_PANEL = 2024` (not unresolved public SDK symbol) and guarded by `INTERNAL_SYSTEM_WINDOW`.
  - Keep `app/src/main/baseline-prof.txt` valid for AGP 9.5 `profgen` (verify `compileReleaseArtProfile` passes on release builds).
- **Shizuku tier:** `rikka.shizuku.ShizukuProvider` must stay declared in the manifest (the library doesn't add it), and `Landroid/content/pm/` must stay in the `HiddenApiBypass` exemptions (`ParceledListSlice.getList`). Without either, previews are silently empty. The priv-app tier doesn't show the problem.
- **Direct boot:** `QuickstepService` runs before the first unlock. Anything it reads from `SharedPreferences` or Room must tolerate locked storage.
- **Starting Home:** Use `HomeActivity.hubIntent()` / `microsoftIntent()`, never an explicit `Intent(context, HomeActivity::class.java)`.
- **State read by `goHome()` in `HomeScreen`:** must be a Compose `State`, not a plain `val`: `::goHome` references compare equal, so the Home-press collector keeps the first one.
- **Recents component (priv-app):** `config_recentsComponentName` must name `quickstep.RecentsActivity`, not `HomeActivity`. Android gives the named activity the type `recents`, and naming the home screen made it run twice. The recents permissions go to the whole package, so any activity in it works.
- **Hub deletes are delayed:** go through `HubController.deleteItem`/`deleteSelected`, never `HubRepository.delete` directly from UI. For 5 s the item is only hidden (Undo), then `deleteIfUnchanged` runs; a newer message in the same chat cancels the delete. Leaving the launcher finishes it at once.
- **Draft files** belong to `savedDraft`, not to the compose screen's text state. They are private copies in `files/drafts/<uuid>/`; the outbox makes its own copy before the draft is deleted.
- **Reading mail (`ImapProvider`):** one mail the library can't parse must not stop the account's sync. Handle it per message (`readFromHeaders`), but still throw when the connection is lost: a half-read inbox would delete Hub items.
- **Work profile:** `PackageManager` only knows the personal profile. Use `LauncherApps` with the app's `UserHandle` (`userFor(app)`).
- **Row gestures and `pointerInput`:** the block keeps the values it started with. Read current ones through `rememberUpdatedState`.
- **Git hygiene:** Keep commits small and focused; never commit scratch screenshots or `build/` outputs.

## 7. Known Gaps
Don't describe these as working or tested. Remove an entry once it has been checked and logged.
- Real Gmail, Outlook and other mail providers, including both sign-ins. The OAuth clients still have to be created by the user (`docs/DECISIONS.md`).
- Shizuku on a real phone without root. The Note 10 is rooted and always uses the priv-app tier.
- App shortcuts of work profile apps, and a hardware keyboard on a real device.
- Mail servers answering HTTP 429 or 503: unit test only.
- Android 16 on the Note 10. The phone runs Android 15; only the emulator has 16.
- The LineageOS build with BBDroid built in (`docs/ROM-PLAN.md`). The module covers the same features today.
