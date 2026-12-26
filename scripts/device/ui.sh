#!/usr/bin/env bash
# Drives BBDroid on a phone or emulator over adb, for hands-on checks. Guide: docs/TESTING.md
#
# Usage: ./scripts/device/ui.sh <command> [args]     (several devices attached: export ANDROID_SERIAL=... first)
#
#   Look      shot FILE.png | texts | find TEXT | top | homes | health
#   Touch     tap TEXT | hold TEXT | type "words" | key KEYCODE | hub
#   Go        wake | home | settings | peek | prev | next
#   Suites    gestures                      home screen entry points + quick-switch (priv-app installs)
#             undo                          Hub Select more, delete and undo, with its own test notification
#   Setup     notify TITLE TEXT             post a test chat notification (one at a time)
#             unnotify TEXT                 delete it again through the Hub (adb has no cancel command)
#             module-install FILE.zip       KernelSU-Next UI install (then run: reboot)
#             reboot                        normal reboot, waits until Android is up
#
# TEXT is an extended regular expression that must match a whole label. The first match on screen is used.
# Every command that touches the screen stops when the device is locked. Never prints the device serial.
set -euo pipefail

PKG="io.github.firmanserdana.bbdroid"
HOME_ACTIVITY="dev.example.bbdroid.ui.HomeActivity"
REMOTE_ZIP="bbdroid-module-under-test.zip"

die() { echo "ERROR: $*" >&2; exit 1; }
sh_() { adb shell "$@" 2>/dev/null | tr -d '\r'; }
quote() { printf "'%s'" "${1//\'/\'\\\'\'}"; }

need_unlocked() {
  local trust; trust="$(sh_ dumpsys trust)"
  ! grep -q 'deviceLocked=1' <<<"$trust" || die "The device is locked. Ask the user to unlock it; never bypass a screen lock."
  grep -q 'deviceLocked=0' <<<"$trust" || die "Can't tell whether the device is locked."
  # A sleeping phone gives an empty screen dump, which looks like a missing button.
  sh_ 'dumpsys power | grep -q "mWakefulness=Awake" || { input keyevent KEYCODE_WAKEUP; sleep 1; wm dismiss-keyguard; sleep 1; }' || true
}

dump() { sh_ 'uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; cat /sdcard/ui.xml; rm -f /sdcard/ui.xml' | tr '>' '\n'; }
labels() { grep -oE '(text|content-desc)="[^"]+"' || true; }
# "x y" of the first node whose whole label matches $1; empty when there is none.
center() {
  { dump | grep -E "(text|content-desc)=\"($1)\"" || true; } | sed -n 1p \
    | sed -nE 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/p' \
    | awk '{ print int(($1 + $3) / 2), int(($2 + $4) / 2) }'
}
tap() { local c; c="$(center "$1")"; [[ -n "$c" ]] || die "Not on screen: $1"; sh_ "input tap $c"; sleep 0.8; }
hold() { local c; c="$(center "$1")"; [[ -n "$c" ]] || die "Not on screen: $1"; sh_ "input swipe $c $c 900"; sleep 0.8; }
count() { dump | grep -cE "(text|content-desc)=\"($1)\"" || true; }

size() { sh_ wm size | sed -nE 's/.*size: ([0-9]+)x([0-9]+).*/\1 \2/p' | tail -n 1; }
# Runs an input command with positions in thousandths of the screen: scaled swipe X1 Y1 X2 Y2 MS
scaled() {
  local w h; read -r w h <<<"$(size)"
  sh_ "input $1 $(($2 * w / 1000)) $(($3 * h / 1000)) $(($4 * w / 1000)) $(($5 * h / 1000)) $6"
}

# First line matching $1. Reads all input: with pipefail, stopping early would make the whole pipeline fail.
first() { { grep -oE "$1" || true; } | sed -n 1p; }
top_app() { local a; a="$(sh_ dumpsys activity activities | grep topResumedActivity | first 'u[0-9]+ [^ }]+')"; echo "${a:-nothing resumed (screen off?)}"; }
home_count() { sh_ dumpsys activity activities | grep -E "Hist +#[0-9]+: .*/$HOME_ACTIVITY" | sort -u | wc -l; }
home() { sh_ input keyevent KEYCODE_HOME; sleep 1.2; }
settings() { sh_ am start -W -a android.settings.SETTINGS >/dev/null; sleep 0.8; }
prev() { scaled swipe 280 993 740 992 180; sleep 1.8; }
next() { scaled swipe 740 993 280 992 180; sleep 1.8; }
swipe_up() { scaled swipe 500 996 500 658 250; sleep 1.2; }
peek() { # up from the bottom edge, then right, in one touch
  local w h; read -r w h <<<"$(size)"
  local moves="" y x
  for y in 982 974 967 963; do moves+="input motionevent MOVE $((370 * w / 1000)) $((y * h / 1000)); "; done
  for x in 390 417 445 482 519; do moves+="input motionevent MOVE $((x * w / 1000)) $((963 * h / 1000)); "; done
  sh_ "input motionevent DOWN $((370 * w / 1000)) $((992 * h / 1000)); $moves input motionevent UP $((519 * w / 1000)) $((963 * h / 1000))"
  sleep 2
}
to_hub() {
  home
  local i
  for i in 1 2 3 4; do
    if [[ "$(count 'All read')" -gt 0 ]]; then
      # The Hub keeps its scroll position, so new items can be above the visible part.
      scaled swipe 550 400 550 750 120; scaled swipe 550 400 550 750 120; sleep 0.8
      return
    fi
    scaled swipe 280 480 830 480 250; sleep 0.9
  done
  die "Couldn't reach the Hub"
}
notify() { sh_ "cmd notification post -S messaging --conversation $(quote "$1") --message $(quote "$1:$2") bbtest x" >/dev/null; sleep 1.5; }

posted() { sh_ dumpsys notification --noredact | grep -c 'NotificationRecord.*bbtest' || true; }
unnotify() { # only ever deletes while our own test notification exists
  [[ "$(posted)" -gt 0 ]] || { echo "No test notification"; return; }
  to_hub
  local i
  for i in 1 2 3 4 5; do # newer items may have pushed it down
    [[ -n "$(center "$1")" ]] && break
    scaled swipe 600 750 600 400 300; sleep 0.8
  done
  hold "$1"; tap Delete; sleep 6.5
  [[ "$(posted)" -eq 0 ]] || die "The test notification is still there"
  home
}

FAILED=0
check() { if [[ "$2" == "$3" ]]; then echo "ok    $1"; else echo "FAIL  $1: got '$2', expected '$3'"; FAILED=1; fi; }
is_home() { [[ "$(top_app)" == *"/$HOME_ACTIVITY" ]] && echo yes || echo no; }

gestures() {
  settings; home;                                             check "HOME key" "$(is_home)" yes
  settings; swipe_up;                                         check "swipe up" "$(is_home)" yes
  settings; sh_ input keyevent KEYCODE_APP_SWITCH; sleep 1.5; check "Recents key" "$(is_home)" yes
  settings; peek;                                             check "Peek opens the Hub" "$(count 'All read')" 1
  home;                                                       check "copies of the home screen" "$(home_count | tr -d ' ')" 1
  settings; local first; first="$(top_app)"
  sh_ am start -W -a android.intent.action.DIAL >/dev/null; sleep 1.2; local second; second="$(top_app)"
  prev; check "quick-switch back" "$(top_app | cut -d/ -f1)" "$(cut -d/ -f1 <<<"$first")"
  next; check "quick-switch forward" "$(top_app | cut -d/ -f1)" "$(cut -d/ -f1 <<<"$second")"
  home
}

undo() {
  local text="undo check"
  notify "BBTest" "$text"; to_hub
  check "test chat in the Hub" "$(count "$text")" 1
  hold "$text"; tap "Select more"; check "Select more" "$(count '1 selected')" 1
  sh_ input keyevent KEYCODE_BACK; sleep 0.6
  # Undo lasts 5 seconds and a screen dump takes one or two, so nothing else may happen in between.
  hold "$text"; local d u; d="$(center Delete)"; sh_ "input tap $d"; u="$(center Undo)"
  [[ -n "$u" ]] && sh_ "input tap $u"; sleep 0.8
  check "Undo brings it back" "$(count "$text")" 1
  hold "$text"; tap Delete; sleep 6.5
  check "gone from the Hub" "$(count "$text")" 0
  check "gone from the shade" "$(posted)" 0
  home
}

health() {
  sh_ "dumpsys package $PKG" | grep -E 'versionName|codePath' | sort -u
  local q; q="$(sh_ dumpsys activity service com.android.systemui/.SystemUIService | first 'isConnected=[a-z]+')"
  echo "Quickstep: ${q:-not bound}"
  sh_ "dumpsys package $PKG" | grep -E '(MANAGE_ACTIVITY_TASKS|READ_FRAME_BUFFER): granted' | sort -u || true
  sh_ dumpsys meminfo "$PKG" | grep 'TOTAL PSS' || echo "not running"
  echo "BBDroid lines in the crash log: $(sh_ logcat -d -b crash | grep -c "$PKG" || true)"
}

module_install() {
  [[ -f "$1" ]] || die "No such file: $1"
  [[ -n "$(sh_ pm path com.rifsxd.ksunext)" ]] || die "KernelSU-Next is not installed on this device"
  adb push "$1" "/sdcard/Download/$REMOTE_ZIP" >/dev/null
  trap 'sh_ rm -f "/sdcard/Download/$REMOTE_ZIP"' EXIT
  sh_ 'am force-stop com.rifsxd.ksunext; monkey -p com.rifsxd.ksunext -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1'; sleep 3
  tap Module; sleep 0.7; tap Install; sleep 2.2; tap "${REMOTE_ZIP//./\\.}"; sleep 2.2
  # Only confirm when the dialog names our file and nothing else.
  [[ "$(dump)" == *"installed:&#10;&#10;$REMOTE_ZIP\""* ]] || die "Unexpected confirmation dialog; nothing was confirmed. Look at the screen."
  tap OK; sleep 4.5
  [[ "$(dump)" == *"Flash success"* ]] || die "KernelSU-Next did not report 'Flash success'. Look at the screen."
  echo "Flash success. Now run: $0 reboot"
}

cmd="${1:-}"; [[ $# -gt 0 ]] && shift
case "$cmd" in ""|-h|--help|help) sed -n '2,/^set -/p' "$0" | sed '$d; s/^# \{0,1\}//'; exit 0 ;; esac
[[ "$(adb get-state 2>/dev/null || true)" == device ]] || die "No single authorized device. Attach one, or set ANDROID_SERIAL."
arg() { [[ -n "${1:-}" ]] || die "'$cmd' needs an argument, see --help"; }

case "$cmd" in
  health) health ;;
  top) top_app ;;
  homes) home_count ;;
  shot) arg "${1:-}"; adb exec-out screencap -p >"$1"; echo "$1" ;;
  notify) arg "${2:-}"; notify "$1" "$2" ;;
  reboot)
    adb reboot; sleep 5
    timeout 110 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done' || die "Not up after 2 minutes"
    echo "Booted. If a screen lock is set, the user has to unlock the phone now." ;;
  *)
    need_unlocked
    case "$cmd" in
      wake) ;;
      texts) dump | labels | sort -u ;;
      find) arg "${1:-}"; c="$(center "$1")"; [[ -n "$c" ]] || die "Not on screen: $1"; echo "$c" ;;
      tap) arg "${1:-}"; tap "$1" ;;
      hold) arg "${1:-}"; hold "$1" ;;
      type) arg "${1:-}"; sh_ "input text $(quote "${1// /%s}")" ;;
      key) arg "${1:-}"; sh_ "input keyevent $1" ;;
      home) home ;;
      hub) to_hub ;;
      unnotify) arg "${1:-}"; unnotify "$1" ;;
      settings) settings ;;
      peek) peek ;;
      prev) prev ;;
      next) next ;;
      gestures) gestures; exit "$FAILED" ;;
      undo) undo; exit "$FAILED" ;;
      module-install) arg "${1:-}"; module_install "$1" ;;
      *) die "Unknown command: $cmd (see --help)" ;;
    esac ;;
esac
