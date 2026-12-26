# Testing BBDroid

How to check a change, from quickest to most realistic. Written for AI agents and people without prior context. The rules and pitfalls are in [`AGENTS.md`](../AGENTS.md); read those first.

## Which check for which change

| Changed | Minimum check |
|---|---|
| `domain/`, parsing, other pure logic | Unit test |
| JSON (`org.json`), Room, Keystore, WebView | Instrumented test on the emulator: `org.json` is only a stub in unit tests |
| Compose UI, launcher behaviour | Release build on the emulator, by hand (`scripts/device/ui.sh`) |
| Mail | Emulator with GreenMail; check the result **on the server**, not only in the app |
| `quickstep/`, recents, `rom/privapp/`, manifest components | Module on the Note 10. The emulator can't bind Quickstep to a normal install |
| Anything that uses reflection or class names | Release build: R8 breaks things that debug builds hide |

Test the old build first when fixing a bug, so you know the test can fail.

## 1. Host

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk ANDROID_HOME="$HOME/Android/Sdk"
./gradlew --parallel testDebugUnitTest lintDebug assembleDebug assembleDebugAndroidTest
./gradlew assembleRelease && ./scripts/build-apk.sh --skip-build
```
Expect 0 failed tests and 0 lint errors. As of v0.12.1 there are 86 unit tests, 10 instrumented tests and 10 lint warnings.

## 2. Emulator

The AVD is `bbdroid_note10` (Android 16, 1080x2280). Run it headless in the background; the user doesn't want a window.
```sh
$ANDROID_HOME/emulator/emulator -avd bbdroid_note10 -no-window -no-audio -no-boot-anim -no-snapshot-save -gpu swiftshader_indirect
```
With the phone attached too, every `adb` command needs a target: `export ANDROID_SERIAL=emulator-5554`.

```sh
P=io.github.firmanserdana.bbdroid
adb install -r build/outputs/apk/BBDroid-release.apk
adb shell cmd role add-role-holder android.app.role.HOME $P
adb shell cmd notification allow_listener $P/dev.example.bbdroid.data.hub.HubListenerService
adb shell pm grant $P android.permission.POST_NOTIFICATIONS
adb shell svc power stayon true
```
- The emulator also holds a package called `dev.example.bbdroid`. It was there before; leave it alone.
- Clean up after yourself: uninstall what you installed, then `adb emu kill`.

### Instrumented tests
```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm list instrumentation        # shows the runner to use below
adb shell am instrument -w <runner>
```
Don't use `./gradlew connectedAndroidTest` while the Note 10 is attached: it installs on every device, and an APK install breaks the phone's priv-app setup.

### Shizuku (live previews without root)
Install the Shizuku app from its official releases, start its service with the adb command it shows, then allow BBDroid in Settings > Permissions. Last checked with Shizuku 13.6.0. It hasn't been checked on an unrooted phone.

### Work profile
```sh
adb shell pm create-user --profileOf 0 --managed Work    # prints the user id
adb shell am start-user -w <id>
adb install --user <id> some.apk
adb shell pm remove-user <id>                            # afterwards
```

## 3. Mail with a local server

[GreenMail](https://greenmail-mail-test.github.io/greenmail/) 2.1.15 standalone (Maven Central, `com.icegreen:greenmail-standalone`; compare the published SHA-1). Keep it out of the repo and bound to localhost:
```sh
java -Dgreenmail.setup.test.smtp -Dgreenmail.setup.test.imap -Dgreenmail.hostname=127.0.0.1 \
  -Dgreenmail.users=tester:pw123@example.test,ann:pw123@example.test -Dgreenmail.users.login=email \
  -jar greenmail-standalone-2.1.15.jar
```
In BBDroid: Settings > Add email account (IMAP), `tester@example.test` / `pw123`, then **Server settings**: IMAP `10.0.2.2` port `3143`, SMTP `10.0.2.2` port `3025`, security **None** for both. The release build works too.

- Send test mail with Python's `smtplib` to `127.0.0.1:3025`. Set `Message-ID`, and `In-Reply-To` plus `References` for a conversation.
- Check results with `imaplib` on `127.0.0.1:3143`: flags, the `Trash` and `Archive` folders, and `ann`'s inbox for sent mail.
- Go offline with `adb shell "svc wifi disable; svc data disable"`, back with `enable`.
- GreenMail accepts addresses without a domain and writes a non-standard date in `Received`. Real servers don't.
- Never use a real mailbox unless the user sets it up and asks for it.

## 4. Galaxy Note 10

BBDroid is a system app there, mounted by a KernelSU-Next module. Install only as a module, **never with `adb install`**.
```sh
./gradlew assembleRelease && ./scripts/privapp/build-module.sh --skip-build
./scripts/device/ui.sh module-install build/outputs/privapp/bbdroid-privapp-module.zip
./scripts/device/ui.sh reboot      # a normal reboot; the module is active afterwards
./scripts/device/ui.sh health      # version, Quickstep, permissions, memory, crashes
./scripts/device/ui.sh gestures    # HOME, swipe-up, Recents, Peek, one home screen, quick-switch
./scripts/device/ui.sh undo        # Hub Select more, delete and undo
```
- `bbdroid-privapp-module.zip` in the phone's Downloads is an older build kept for rollback. The script uses its own file name and removes it.
- The user's real notifications are in the Hub. Never delete, answer or snooze them: post your own with `ui.sh notify TITLE TEXT` and a text that nothing else uses, then remove it with `ui.sh unnotify TEXT`.
- Don't copy texts from the Hub into logs, commits or replies.
- If the phone is locked, stop and ask. It normally has no PIN. A test that needs one must remove it again (`locksettings clear --old <pin>`, then `locksettings set-disabled true`).
- Right after a boot the phone is busy and new mail floods in. Wait two minutes before measuring memory or running `undo`; a test item can get pushed below the visible part of the Hub.

## 5. `scripts/device/ui.sh`

`./scripts/device/ui.sh --help` lists everything. Checked on the Note 10. It should work on the emulator too, except `gestures` (needs the priv-app install), but that hasn't been tried. Single steps can be combined:
```sh
U=./scripts/device/ui.sh
$U hub && $U hold "Coffee.*" && $U tap "Select more" && $U shot /tmp/select.png
```

Traps that have already cost time:
- **A lookup takes about 2.5 s.** `Undo` disappears after 5 s, so tap it straight after `Delete` with no other lookup in between.
- **A sleeping screen looks like a missing button.** The script wakes the device before each command, but the screen can still time out during a long wait.
- **Only what is on screen can be found.** The Hub keeps its scroll position, so a new item can be above or below the visible part. `ui.sh hub` goes to the top, and `unnotify` also scrolls down.
- **The first match wins.** An open app shows up both as an Active Frame and as an icon. Swipe to the app grid before holding an icon.
- **Long-press toggles** a Hub row's actions, so holding twice closes them again.
- **The keyboard moves the form.** After typing, press Back and look positions up again before the next tap.
- **zsh doesn't split unquoted variables:** `input tap $c` works inside one quoted `adb shell "..."` string, not as separate arguments.
- **`grep -m1`, `grep -q` and `head` break long pipelines** under `set -o pipefail`, because the first command is cut off.

## Reporting
Add what you checked to `docs/LOG.md`, with the device, and list what you did **not** check. "Unit tests only" is a useful sentence.
