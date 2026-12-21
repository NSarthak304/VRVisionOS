#!/usr/bin/env bash
# Real Wireless debugging pairing, real helper process, real virtual display and real Nexus window,
# on an emulator, with no other app installed to help. It uses a test app of our own. It does not show behaviour on a physical phone or with other companies' apps.
set -uo pipefail
PKG=com.nexus.visionos
TARGET=com.nexus.probetarget
here=ci/native-e2e
mkdir -p e2e
fail=0
pass() { echo "PASS: $1" | tee -a e2e/result.txt; }
bad() { echo "FAIL: $1" | tee -a e2e/result.txt; fail=1; }
check() { local name="$1"; shift; if "$@"; then pass "$name"; else bad "$name"; fi; }
log() { adb logcat -d -s NexusNative NexusXR NexusProbe; }
wait_log() { for _ in $(seq 1 "$2"); do log | grep -q "$1" && return 0; sleep 1; done; return 1; }
finish() {
  adb logcat -d > e2e/logcat.txt
  log > e2e/summary.txt
  cat e2e/summary.txt | tail -80
  python3 $here/show.py e2e/*.png
  echo "=== display and buffer messages"
  cat e2e/display.txt 2>/dev/null
  grep -iE "bufferqueue|surfacetexture|updateTexImage|nexus-native|nexus-[0-9]|VirtualDisplay" e2e/logcat-first.txt | tail -60
  echo "=== first run: what Nexus and the test app did"
  grep -E " (adbd|AdbDebuggingManager|AdbService|NexusXR|NexusNative|NexusProbe|ActivityTaskManager|InputDispatcher|InputManager|AndroidRuntime) *:" e2e/logcat-first.txt | grep -vE "\bat |Head yaw|UnsatisfiedLink" | sed -n '/open the setup/,$p;p' | tail -120
  echo "=== results"; cat e2e/result.txt
  exit $fail
}

adb wait-for-device
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb install -r ci/native-probe/out/target.apk || exit 1
for name in two three four type; do adb install -r ci/native-probe/out/$name.apk || exit 1; done
adb shell pm grant $PKG android.permission.CAMERA
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global hide_error_dialogs 1
adb emu sensor set acceleration 9.81:0:0
# Held upright for the setup and Settings screens, which are very short when the phone is sideways.
# Nexus's headset view turns itself sideways regardless.
hold_upright() {
  adb emu sensor set acceleration 0:9.81:0
  adb shell settings put system accelerometer_rotation 0
  adb shell settings put system user_rotation 0
}
hold_sideways() { adb emu sensor set acceleration 9.81:0:0; }
hold_upright
# This emulator's rotation sensor jumps while nothing moves, which swings every window out of view.
adb shell setprop debug.nexus.fixed_head 1
sleep 20

ui() { python3 $here/ui.py "$@"; }
shot() { adb exec-out screencap -p > "e2e/$1.png"; }
helper_runs() { adb shell ps -A -o USER,ARGS | grep -qE '^shell .*nexus_apps'; }
helper_gone() { for _ in $(seq 1 20); do helper_runs || return 0; sleep 1; done; return 1; }

# Wireless debugging, switched on the way a person does it, including Android's own question.
wireless_on() {
  adb shell settings put global adb_wifi_enabled 1
  sleep 4
  # Exactly "Allow": the dialog also has an "Always allow" tick box.
  ui button "Allow" 8 || true
  sleep 3
  [ "$(adb shell settings get global adb_wifi_enabled | tr -d '\r')" = 1 ]
}
wireless_off() { adb shell settings put global adb_wifi_enabled 0; sleep 4; }

adb shell settings put global development_settings_enabled 1
# Settings only enables its Developer options screen after one of its inner pages has run with that
# switch on. For a person that is About phone, where the switch is turned on.
developer_screen_enabled() {
  for _ in 1 2 3; do
    adb shell am start -W -a android.settings.DEVICE_INFO_SETTINGS > /dev/null
    sleep 10
    resolved=$(adb shell cmd package resolve-activity --brief -a android.settings.APPLICATION_DEVELOPMENT_SETTINGS)
    echo "$resolved"
    adb shell input keyevent KEYCODE_HOME
    echo "$resolved" | grep -q DevelopmentSettingsDashboardActivity && return 0
    adb shell am force-stop com.android.settings
  done
  return 1
}
check "the emulator's Developer options screen is available" developer_screen_enabled
adb shell svc wifi enable
sleep 8
check "Wireless debugging turns on" wireless_on
shot wireless
adb shell input keyevent KEYCODE_HOME

adb logcat -c
adb shell am start -W -n $PKG/.MainActivity > /dev/null
sleep 5
# First launch shows setup. Skipping it must still stop at the safety and privacy page.
check "first launch offers setup, which can be skipped" ui button "Skip for now"
sleep 2
check "safety and privacy is not skipped" ui button "I understand"
sleep 3
check "open the setup screen from the main screen" ui tap "Android apps setup"
check "setup asks to pair" wait_log "setup state PAIR" 30
shot setup-pair
check "press Start pairing" ui tap "Start pairing"
sleep 15
echo "=== after Start pairing"
adb shell "dumpsys activity activities | grep -E 'ResumedActivity'"
adb logcat -d | grep -aE "ActivityTaskManager: START|could not open|PairingService|NexusNative" | tail -20
shot developer-options
# Android 14 may open Developer options far down the list, so a person (and this test) goes to the top.
ui top
sleep 3
# A slow emulator can take one of those swipes for a tap on the "Memory" row at the top.
if python3 $here/ui.py read "Average memory use" 6 > /dev/null 2>&1; then adb shell input keyevent KEYCODE_BACK; sleep 3; fi
shot developer-options-top
check "open Wireless debugging in Android's settings" ui press "Wireless debugging" 150
sleep 3
check "open Android's pairing code screen" ui press "Pair device with pairing code" 90
code=$(ui read '[0-9]{6}' 20)
check "Android shows a pairing code" test -n "$code"
check "Nexus finds the pairing screen by itself" wait_log "pairing screen found" 40
shot pairing-code

# The code goes into Nexus's notification, without leaving Android's pairing screen.
type_code() {
  adb shell cmd statusbar expand-notifications
  sleep 3
  ui tap "Enter code" 20 || return 1
  sleep 2
  adb shell input text "$1"
  sleep 1
  adb shell input keyevent KEYCODE_ENTER
}
wrong=$(printf '%06d' $(((10#${code:-0} + 1) % 1000000)))
check "type a wrong code in the notification" type_code "$wrong"
check "a wrong code is refused" wait_log "paired: false" 30
adb shell cmd statusbar collapse
sleep 3
# Android may issue a new code after a failed attempt.
code=$(ui read '[0-9]{6}' 8) || { ui press "Pair device with pairing code" 30; code=$(ui read '[0-9]{6}' 20); }
sleep 3
shot pairing-retry
check "type the shown code in the notification" type_code "$code"
shot notification
check "pairing succeeds" wait_log "paired: true" 40
check "Nexus starts its own helper" wait_log "service connected" 60
if [ $fail != 0 ] && ! log | grep -q "service connected"; then adb logcat -d > e2e/logcat-first.txt; shot stopped-here; finish; fi
check "the helper runs as shell, not root" helper_runs
adb shell cmd statusbar collapse
adb shell input keyevent KEYCODE_HOME
sleep 2
check "turn Wireless debugging off again" bash -c "adb shell settings put global adb_wifi_enabled 0"
sleep 6
check "the helper keeps running with Wireless debugging off" helper_runs
adb logcat -c
adb shell am start -W --activity-clear-top -n $PKG/.MainActivity > /dev/null
sleep 4
check "return to setup" ui tap "Android apps setup"
check "setup reaches Ready" wait_log "setup state READY" 30
sleep 4
shot setup-ready

# Everything runs as the ordinary shell user, through the same buttons a person would press.
read -r A B < <(adb shell wm size | grep -m1 'Physical size' | grep -o '[0-9]*x[0-9]*' | sed 's/x/ /')
W=$((A > B ? A : B)); H=$((A > B ? B : A))
# On a slow emulator the camera can stall, and Nexus then stops the view for safety. It first tries
# the camera again by itself, and a tap after that has worked would reach the window behind. So the
# test waits, and taps to continue only if the safety screen is still there, as a person would.
safety_screen_up() { [ "$(log | grep -oE "Immersive view halted|Camera is back" | tail -1)" = "Immersive view halted" ]; }
continue_if_halted() {
  for _ in $(seq 1 12); do
    safety_screen_up || return 0
    sleep 2
  done
  echo "the safety screen stayed; tapping to continue"
  adb shell input tap $((W / 2)) $((H / 2)); sleep 8
}
open_in_nexus() { ui tap "Open Probe target in Arise" 60; }
hold_sideways

adb logcat -c
check "open the test app from the setup screen's list" open_in_nexus
check "private display created" wait_log "display [0-9]* created" 30
check "test app opened on it" wait_log "native app open on display" 40
check "test app reports that display" wait_log "target created on display [1-9]" 30
sleep 25
continue_if_halted
adb exec-out screencap -p > e2e/native-window-red.png
adb shell "dumpsys display | grep -i -A3 nexus-native; dumpsys SurfaceFlinger --display-id; dumpsys activity activities | grep -iE 'Display #|probetarget'" > e2e/display.txt 2>&1
check "the app's red screen is visible inside the Nexus window" python3 $here/colour.py e2e/native-window-red.png red
# A screen touch takes the same ray, window and injection path as a pinch.
adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) 600
sleep 2
adb exec-out screencap -p > e2e/native-window-tapped.png
check "a tap on the window reaches the app" wait_log "target tapped" 30
sleep 12
adb exec-out screencap -p > e2e/native-window-green.png
check "the window now shows the app's green screen" python3 $here/colour.py e2e/native-window-green.png green
adb logcat -d > e2e/logcat-first.txt

# Closing Nexus must remove its display.
adb shell am force-stop $PKG
sleep 8
check "no Nexus display is left after Nexus stops" bash -c "! adb shell dumpsys display | grep -q '\"nexus-native\"'"
check "the helper exits when Nexus stops" helper_gone

# With the saved pairing and Wireless debugging off, setup says what is missing.
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity > /dev/null
sleep 4
ui tap "Android apps setup"
check "without Wireless debugging, setup says so" wait_log "connect failed: NO_WIRELESS_DEBUGGING" 40
shot setup-no-wireless
adb logcat -c
check "Wireless debugging turns on again" wireless_on
# Coming back to the screen may connect by itself; the button is there if it does not.
ui tap "Connect" 15 || true
check "it reconnects without pairing again" wait_log "service connected" 60

# The window's own Back button, pressed on the screen. It takes the same path as a pinch on it.
# (A keyboard or controller is not tested: Android sends its keys to whichever display has focus.)
reopen() {
  adb shell am force-stop $PKG
  adb shell am force-stop $TARGET
  adb logcat -c
  adb shell am start -W -n $PKG/.MainActivity > /dev/null
  sleep 4
  ui tap "Android apps setup" && sleep 3 && open_in_nexus
}
check "open the app again" reopen
check "it starts on a new private display" wait_log "target created on display [1-9]" 90
sleep 20
continue_if_halted
adb exec-out screencap -p > e2e/native-before-back.png
if [ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" != 33 ]; then
  # The round-arrow button, first in portrait and then where it moves to in landscape.
  check "the app starts in portrait" wait_log "target is portrait" 20
  adb shell input swipe $((W * 263 / 720)) $((H * 286 / 324)) $((W * 263 / 720)) $((H * 286 / 324)) 150
  check "the rotate button turns the app to landscape" wait_log "target is landscape" 40
  sleep 15
  continue_if_halted
  shot native-landscape
  adb logcat -c
  adb shell input swipe $((W * 255 / 720)) $((H * 244 / 324)) $((W * 255 / 720)) $((H * 244 / 324)) 150
  check "and back to portrait" wait_log "target is portrait" 40
  sleep 15
  continue_if_halted
fi
if [ "$(adb shell getprop ro.build.version.sdk | tr -d '\r')" = 33 ]; then
  # This image's camera has such a narrow view that the window's buttons are below the screen.
  echo "SKIP: the window's Back button (off this emulator's screen)" | tee -a e2e/result.txt
else
  # Where the button is drawn on this 2400x1080 test screen, straight ahead.
  adb shell input swipe $((W * 284 / 720)) $((H * 286 / 324)) $((W * 284 / 720)) $((H * 286 / 324)) 150
  check "the window's Back button reaches the app" wait_log "target got back" 40
fi

# Two apps at once: each on its own display, and a tap reaches only the one it lands on.
count() { log | grep -c "$1"; }
displays() { adb shell dumpsys display | grep -o 'DisplayDeviceInfo{"nexus-native"' | wc -l; }
ask_open() { adb shell setprop debug.nexus.open_native "$1:$2"; }
tap_centre() { adb shell input swipe $((W / 2)) $((H / 2)) $((W / 2)) $((H / 2)) 600; sleep 5; }
adb shell setprop debug.nexus.open_native 0
check "open one app for the two-app test" reopen
check "the first app is up" wait_log "target created on display [1-9][0-9]* in $TARGET" 90
sleep 15
continue_if_halted
ask_open 1 com.nexus.probetwo
check "a second app opens beside it" wait_log "target created on display [1-9][0-9]* in com.nexus.probetwo" 60
sleep 20
continue_if_halted
shot two-apps
check "Nexus has two private displays" test "$(displays)" = 2
check "the first app was not closed" test "$(count "target destroyed in $TARGET")" = 0
first_display=$(log | grep -o "target created on display [0-9]* in $TARGET" | tail -1 | awk '{print $5}')
second_display=$(log | grep -o "target created on display [0-9]* in com.nexus.probetwo" | tail -1 | awk '{print $5}')
check "the two apps are on different displays" test "$first_display" != "$second_display"
# Asking again for an open app brings its window straight ahead, on top.
ask_open 2 com.nexus.probetwo
sleep 8
tap_centre
shot two-apps-tap-second
check "a tap reaches the second app" wait_log "target tapped in com.nexus.probetwo" 30
check "and not the first" test "$(count "target tapped in $TARGET")" = 0
ask_open 3 $TARGET
sleep 8
tap_centre
shot two-apps-tap-first
check "a tap reaches the first app once it is in front" wait_log "target tapped in $TARGET" 30
check "the second was not tapped again" test "$(count "target tapped in com.nexus.probetwo")" = 1
check "asking again made no third display" test "$(displays)" = 2
echo "=== two apps: what happened"
log | grep -aE "native window|screen touch|NexusProbe"

# No limit: a third and a fourth join them, and none of the earlier ones is closed.
ask_open 4 com.nexus.probethree
check "a third app opens" wait_log "target created on display [1-9][0-9]* in com.nexus.probethree" 90
sleep 10
continue_if_halted
ask_open 5 com.nexus.probefour
check "a fourth app opens" wait_log "target created on display [1-9][0-9]* in com.nexus.probefour" 90
sleep 20
continue_if_halted
shot four-apps
check "Nexus has four private displays" test "$(displays)" = 4
check "no earlier app was closed" test "$(count "target destroyed in com.nexus.probe")" = 0
ask_open 6 com.nexus.probefour
sleep 8
tap_centre
check "a tap reaches the fourth app" wait_log "target tapped in com.nexus.probefour" 30
echo "=== four apps: what happened"
log | grep -aE "native window|screen touch|NexusProbe"
adb shell setprop debug.nexus.open_native 0
adb shell am force-stop $PKG
sleep 8
check "all four displays are gone after Nexus stops" test "$(displays)" = 0
for name in two three four; do adb shell am force-stop com.nexus.probe$name; done

# Those four were never closed in Nexus, so the next visit brings them back, connecting by itself.
adb shell am force-stop $TARGET
restored_displays() { for _ in $(seq 1 "$2"); do test "$(displays)" = "$1" && return 0; sleep 1; done; return 1; }
adb logcat -c
adb shell am start -W --activity-clear-top -n $PKG/.MainActivity > /dev/null
sleep 4
check "the previous session is offered after a force stop" ui tap "Continue previous session" 30
check "the four app windows left open come back" restored_displays 4 150
sleep 20
continue_if_halted
shot restored-apps
echo "=== restore: what happened"
log | grep -aE "Session restored|native window|service connected|NexusProbe"
adb shell am force-stop $PKG
sleep 8
for name in two three four; do adb shell am force-stop com.nexus.probe$name; done

# By voice: "open <app>" only offers the app. A spoken click cannot confirm it; a touch can.
say() { adb shell "setprop debug.nexus.say '$1:$2'"; }
adb shell setprop debug.nexus.open_native 0
adb shell setprop debug.nexus.say 0
for name in two three four; do adb shell am force-stop com.nexus.probe$name; done
adb shell am force-stop $TARGET
adb logcat -c
adb shell am start -W --activity-clear-top -n $PKG/.MainActivity > /dev/null
sleep 4
check "start fresh for the voice test" ui tap "Start fresh with Home only" 30
check "the fresh session is up" wait_log "Windows placed" 90
sleep 10
continue_if_halted
say 1 "open probe two"
check "voice finds the app that was asked for" wait_log "Voice asked for a phone app: 1 matches" 40
sleep 10
shot voice-asked
check "hearing it opened nothing" test "$(displays)" = 0
say 2 "click open probe two"
check "a spoken click is heard" wait_log "Command ClickLabel" 40
sleep 10
check "a spoken click cannot confirm it" test "$(displays)" = 0
tap_centre
check "a touch confirms it and the app opens" wait_log "target created on display [1-9][0-9]* in com.nexus.probetwo" 90
sleep 15
continue_if_halted
shot voice-opened
check "one app window is open" test "$(displays)" = 1
adb shell setprop debug.nexus.say 0
adb shell am force-stop $PKG
sleep 8

# The phone's keyboard must not come up over the headset view when a text box in an app is used.
keyboard_up() { adb shell dumpsys input_method | grep -qE 'mInputShown=true'; }
keyboard_down() { ! keyboard_up; }
adb shell settings put secure show_ime_with_hard_keyboard 1
# First, that this emulator does show a keyboard for this text box on the phone's own screen.
adb shell am start -W -n com.nexus.probetype/com.nexus.probetarget.TargetActivity > /dev/null
sleep 6
adb shell input tap $((W / 2)) $((H / 2))
sleep 6
shot keyboard-on-phone
if keyboard_up; then keyboard_shows=1; pass "baseline: on the phone screen this text box brings the keyboard up"
else keyboard_shows=0; echo "NOTE: no keyboard even on the phone screen, so the hidden-keyboard check proves little here" | tee -a e2e/result.txt; fi
adb shell am force-stop com.nexus.probetype
adb shell input keyevent KEYCODE_HOME
sleep 3
adb shell setprop debug.nexus.open_native 0
check "open an app before the keyboard test" reopen
check "that app is up" wait_log "target created on display [1-9][0-9]* in $TARGET" 90
sleep 12
continue_if_halted
ask_open 7 com.nexus.probetype
check "the text app opens in a window" wait_log "target created on display [1-9][0-9]* in com.nexus.probetype" 90
check "Android accepts hiding the keyboard on that window's display" wait_log "keyboard hidden on display [0-9]*: true" 20
sleep 15
continue_if_halted
ask_open 8 com.nexus.probetype
sleep 8
tap_centre
check "a tap reaches the text box" wait_log "text box tapped in com.nexus.probetype" 30
sleep 8
shot keyboard-in-nexus
if [ $keyboard_shows = 1 ]; then
  check "the phone keyboard stays hidden for the app in Nexus" keyboard_down
fi
# Arabic, which no key map can spell, still reaches the text box (the app asks for it as text).
adb shell setprop debug.nexus.type_native "1:u0645u0631u062du0628u0627"
check "Arabic text is entered in the app (paste route)" wait_log "text now 06450631062d06280627$" 30
adb shell dumpsys input_method | grep -E "mInputShown|mCurTokenDisplayId|mDisplayIdToShowIme|mImeHiddenByDisplayPolicy" | head
echo "=== keyboard: what happened"
log | grep -aE "keyboard|NexusProbe|native window|test typing|typed [0-9]|input failed|Exception"
adb shell am force-stop $PKG
adb shell am force-stop com.nexus.probetype
adb shell setprop debug.nexus.open_native 0
sleep 8

# Losing the helper must close the window with a message and leave Nexus running.
check "open the app a third time" reopen
if wait_log "native app open on display" 90; then
  sleep 8
  adb shell "pkill -f nexus_apps"
  check "losing the helper is noticed" wait_log "service disconnected" 30
  sleep 6
  shot native-lost
  check "Nexus keeps running without the helper" bash -c "adb shell pidof $PKG > /dev/null"
else bad "reopen before stopping the helper"; fi

# Turning the feature off deletes the pairing and stops the helper.
adb shell am force-stop $PKG
adb logcat -c
adb shell am start -W -n $PKG/.MainActivity > /dev/null
sleep 4
ui tap "Android apps setup"
check "connected again" wait_log "setup state READY" 60
check "press Turn off" ui tap "Turn off and delete the pairing" 30
check "setup asks to pair again" wait_log "setup state PAIR" 30
check "the helper is stopped" helper_gone
# A camera that stops is tried again and the view returns. The drop hook only exists in debuggable
# builds, so this runs here and not against the signed release build the smoke test installs.
adb root > /dev/null; sleep 3; adb wait-for-device
adb shell am force-stop $PKG
adb shell setprop debug.nexus.drop_camera 0
adb logcat -c
adb shell am start -W -n $PKG/.xr.XrActivity --ez fixedHead true --ez fresh true > /dev/null
check "camera: first frame" wait_log "First camera frame" 60
sleep 12
adb shell setprop debug.nexus.drop_camera 1
check "camera: lost, trying again" wait_log "Camera lost, trying again" 40
check "camera: back" wait_log "Camera is back" 60
adb shell setprop debug.nexus.drop_camera 0
adb unroot > /dev/null; sleep 2; adb wait-for-device
check "no crash" bash -c "! adb logcat -d | grep -A3 'FATAL EXCEPTION' | grep -q 'com.nexus'"
finish
