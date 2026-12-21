#!/usr/bin/env bash
# The phone screens on an emulator: first-run setup, its saved progress, the four tabs, opening
# spatial mode. It does not show behaviour on a physical phone.
set -uo pipefail
PKG=com.nexus.visionos
mkdir -p e2e
fail=0
pass() { echo "PASS: $1" | tee -a e2e/result.txt; }
bad() { echo "FAIL: $1" | tee -a e2e/result.txt; fail=1; }
check() { local name="$1"; shift; if "$@"; then pass "$name"; else bad "$name"; fi; }
ui() { python3 ci/native-e2e/ui.py "$@"; }
shot() { sleep 1; adb exec-out screencap -p > "e2e/$1.png"; }
start() { adb shell am start -W -n $PKG/.MainActivity > /dev/null; sleep 4; }
wait_log() { for _ in $(seq 1 "$2"); do adb logcat -d -s NexusXR | grep -q "$1" && return 0; sleep 1; done; return 1; }
# True when no control or text on screen says this, after the screen has settled.
absent() { ! ui read ".*$1.*" 3 > /dev/null 2>&1; }

adb wait-for-device
adb install -r app/build/outputs/apk/debug/app-debug.apk || exit 1
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell settings put global hide_error_dialogs 1
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 0
adb emu sensor set acceleration 0:9.81:0
adb shell setprop debug.nexus.fixed_head 1
sleep 20
# A slow emulator's launcher can stop responding at boot; its dialog would cover the app.
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS > /dev/null
adb shell am force-stop com.google.android.apps.nexuslauncher
sleep 5
adb logcat -c

start
check "first launch opens setup" ui read "Welcome to Arise VR" 20
shot setup-welcome
check "continue to the second step" ui button "Continue"
check "continue to the phone check" ui button "Continue"
check "the phone check is showing" ui read "Step 3 of 11" 15
shot setup-device

adb shell am force-stop $PKG
start
check "after being closed, setup resumes at the same step" ui read "Step 3 of 11" 20
check "continue to safety and privacy" ui button "Continue"
check "safety and privacy is showing" ui read "Step 4 of 11" 15
check "it has no skip button" absent "Skip"
shot setup-privacy
check "accept" ui button "I understand"
check "permissions are explained" ui read "Step 5 of 11" 15
check "no permission was asked for or granted by itself" bash -c "! adb shell dumpsys package $PKG | grep -qE 'android.permission.(CAMERA|RECORD_AUDIO): granted=true'"
shot setup-permissions
check "skip permissions" ui button "Skip"
check "interaction choice" ui read "Step 6 of 11" 15
shot setup-interaction
check "continue" ui button "Continue"
check "hand practice is optional" ui button "Skip"
check "screen information" ui read "Step 8 of 11" 15
check "continue" ui button "Continue"
check "tutorial step" ui read "Step 9 of 11" 15
check "an unpractised tutorial cannot be marked done" absent "Continue"
shot setup-basics
check "skip the tutorial" ui button "Skip"
check "skip Android apps" ui button "Skip"
check "finish" ui button "Go to Home"
check "Home is showing" ui read "Enter Spatial Mode" 15
shot home
adb shell input swipe 540 1700 540 500 300; sleep 1
shot home-lower
adb shell am force-stop $PKG
start
check "setup does not come back once finished" ui read "Enter Spatial Mode" 15

check "open Apps" ui button "Apps"
check "built-in apps are listed" ui read "Arise apps" 15
sleep 4
shot apps
check "favourite an app" ui button "Add Browser to favourites"
check "it appears under Favourites" ui read "Favourites" 10
shot apps-favourite

check "open Learn" ui button "Learn"
check "help is listed" ui read "Getting started" 15
check "help is grouped by subject" ui read "Basics and controls" 10
shot learn
check "open a help topic" ui press "Getting started"
shot learn-open

check "open Settings" ui button "Settings"
check "settings are grouped" ui read "Appearance" 15
shot settings
check "tap the settings search box" ui tap "Search settings"
adb shell input text "vibration"; sleep 2
check "search finds the vibration setting" ui read "Vibration" 10
check "and hides the others" absent "Appearance"
shot settings-search
adb shell input keyevent KEYCODE_ESCAPE; sleep 1

# Settings that used to be only inside the headset view, the lens screen and the setup screen.
search_settings() {
  adb shell am force-stop $PKG; start
  ui button "Settings" && ui tap "Search settings" && adb shell input text "$1" && sleep 2 && adb shell input keyevent KEYCODE_ESCAPE && sleep 1
}
check "search for the hand shortcuts" search_settings "shortcuts"
check "each hand shape can be set from the phone" ui read "Hand shortcuts" 10
shot settings-hand-shortcuts
check "search for the lens settings" search_settings "lens"
check "open the lens screen" ui press "Lens position"
check "the lens screen has a preview" ui read "Which lens to move" 20
shot lens
check "choose the right lens" ui button "Right lens"
check "move it to the right" ui button "Move right"
check "only the right lens moved" ui read "Gap \+0% · left \+0% \+0% · right \+1% \+0%" 10
check "choose both" ui button "Both"
check "move them apart" ui button "← Apart →"
check "the gap grew" ui read "Gap \+1% · left \+0% \+0% · right \+1% \+0%" 10
shot lens-moved
adb shell input swipe 540 1700 540 500 300; sleep 1
shot lens-lower
# The shortcut editor: make one from the list of commands, without typing the saved format.
check "search for the voice shortcuts" search_settings "spoken"
check "open the shortcut editor" ui press "My voice shortcuts"
check "the editor opens" ui button "New shortcut"
check "name box" ui tap "What you will say"
adb shell input text "myday"; sleep 2
adb shell input keyevent KEYCODE_ESCAPE; sleep 2
check "add a step" ui button "Add a step"
check "the commands are offered" ui press "open browser" 30
sleep 2
shot shortcut-editor
check "save the shortcut" ui button "Save"
check "the new shortcut is listed" ui read "myday" 15
shot shortcuts-list

check "search for Android apps" search_settings "android"
check "open the Android apps setup screen" ui press "Android apps setup (optional)"
check "the setup screen opens" ui read "Setup" 20
shot native-setup
adb shell input swipe 540 1700 540 500 300; sleep 1
shot native-setup-lower

adb shell pm grant $PKG android.permission.CAMERA
adb shell am force-stop $PKG
start
adb logcat -c
check "open Apps again" ui button "Apps"
check "open the browser from the list" ui press "Browser"
check "spatial mode starts" wait_log "Windows placed" 90
sleep 5
shot spatial-from-apps
adb shell input keyevent KEYCODE_BACK; sleep 3
adb shell input keyevent KEYCODE_BACK; sleep 3
start
check "go to the Home tab" ui button "Home"
check "the previous session is offered" ui read "Continue previous session" 20
shot home-continue
check "recently used apps are kept" ui button "Apps"
check "recent section" ui read "Recently used" 10

adb logcat -d > e2e/logcat.txt
check "no crash" bash -c "! grep -E 'FATAL EXCEPTION' -A3 e2e/logcat.txt | grep -q $PKG"
grep -E "FATAL EXCEPTION" -A25 e2e/logcat.txt | head -60
python3 ci/native-e2e/show.py e2e/*.png
echo "=== results"; cat e2e/result.txt
exit $fail
