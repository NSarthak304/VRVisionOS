<div align="center">

<img src="docs/brand/arise-vr-logo.png" width="120" alt="Arise VR logo">

<img src="https://capsule-render.vercel.app/api?type=waving&height=170&color=0:07111f,40:172554,75:4c1d95,100:0891b2&text=ARISE%20VR&fontColor=ffffff&fontSize=42&fontAlignY=42&desc=Spatial%20computing%20for%20Android&descAlignY=65&descSize=17&animation=fadeIn" width="100%" alt="Arise VR — spatial computing for Android">

<p>
  <a href="https://github.com/NSarthak304/VRVisionOS/releases"><img src="https://img.shields.io/github/v/release/NSarthak304/VRVisionOS?style=for-the-badge&color=7c3aed&label=LATEST%20RELEASE" alt="Latest release"></a>
  <a href="https://github.com/NSarthak304/VRVisionOS/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/NSarthak304/VRVisionOS/build.yml?branch=main&style=for-the-badge&label=BUILD" alt="Build status"></a>
  <img src="https://img.shields.io/badge/Android-10%2B-3ddc84?style=for-the-badge&logo=android&logoColor=white" alt="Android 10 and newer">
  <img src="https://img.shields.io/badge/Platform-ARM64-0ea5e9?style=for-the-badge" alt="ARM64">
</p>

**Your Android screen becomes a spatial workspace.**  
Float glass-like windows in your camera view or immersive virtual places. Reach them with hand gestures, voice, touch, or connected input devices.

<a href="https://github.com/NSarthak304/VRVisionOS/releases/latest"><img src="https://img.shields.io/badge/⬇%20Download-Latest%20APK-6d28d9?style=for-the-badge" alt="Download latest APK"></a>
<a href="#screenshots"><img src="https://img.shields.io/badge/Explore-Screenshots-0891b2?style=for-the-badge" alt="Explore screenshots"></a>
<a href="docs/VOICE.md"><img src="https://img.shields.io/badge/Explore-Voice%20Commands-334155?style=for-the-badge" alt="Voice commands"></a>

</div>

<!-- LATEST-RELEASE:START -->
**Latest version: [v0.1.41-dev](https://github.com/NSarthak304/VRVisionOS/releases/tag/v0.1.41-dev)** · released 2026-12-22

| File | Size |
| --- | --- |
| [AriseVR-0.1.41.aab](https://github.com/NSarthak304/VRVisionOS/releases/download/v0.1.41-dev/AriseVR-0.1.41.aab) | 21.3 MB |
| [AriseVR-0.1.41.apk](https://github.com/NSarthak304/VRVisionOS/releases/download/v0.1.41-dev/AriseVR-0.1.41.apk) | 46.8 MB |

The app checks this page for a newer release every time it opens.
<!-- LATEST-RELEASE:END -->

## First look

<table>
<tr><td align="center" width="33%"><a href="screenshots/start-screen.png"><img src="screenshots/start-screen.png" alt="Start screen" width="260"></a><br><strong>Start screen</strong></td><td align="center" width="33%"><a href="screenshots/spatial-home.png"><img src="screenshots/spatial-home.png" alt="Spatial home" width="260"></a><br><strong>Spatial home</strong></td><td align="center" width="33%"><a href="screenshots/headset.png"><img src="screenshots/headset.png" alt="Headset view" width="260"></a><br><strong>Headset view</strong></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/app-center.png"><img src="screenshots/app-center.png" alt="App center" width="260"></a><br><strong>App center</strong></td><td align="center" width="33%"><a href="screenshots/control-places.png"><img src="screenshots/control-places.png" alt="Control Center" width="260"></a><br><strong>Control Center</strong></td><td align="center" width="33%"><a href="screenshots/walk-mode.png"><img src="screenshots/walk-mode.png" alt="Walk mode" width="260"></a><br><strong>Walk mode</strong></td></tr>
</table>

<div align="center"><sub>Real project screenshots from the Android 14 emulator. Select any image to view it at full size.</sub></div>

## What is Arise VR?

Arise is an experimental Android spatial-computing environment. It places resizable, movable app windows over a live camera view or a virtual environment, then gives you several ways to interact with them.

<table>
<tr>
<td width="50%" valign="top">

### ✋ Natural interaction
Pinch, poke, point, drag, flick, or use configurable hand shortcuts. Touch and connected mouse, keyboard, and game controllers are also supported.

</td>
<td width="50%" valign="top">

### 🎙️ Voice-first control
Use 100+ offline English commands for windows, navigation, typing, media, and system actions. Optional AI control is permission-limited.

</td>
</tr>
<tr>
<td width="50%" valign="top">

### 🪟 Spatial windows
Move, resize, scale, curve, minimize, restore, and arrange liquid-glass windows. Your workspace can return when you reopen Arise.

</td>
<td width="50%" valign="top">

### 🌌 Immersive places
Switch between camera passthrough and virtual environments such as mountains, ocean, cinema, beach, dusk, and deep space.

</td>
</tr>
<tr>
<td width="50%" valign="top">

### 📱 Phone companion
Manage apps, settings, help, lens fit, and setup from the phone interface.

</td>
<td width="50%" valign="top">

### 🧩 Built-in tools
Browser, files, media player, notes, calendar, tasks, photos, games, weather, calculator, paint, and more.

</td>
</tr>
</table>

## Using it with a VR Box

This copy is tuned for a plain phone-in-a-box viewer (VR Box, Cardboard and similar) with no controllers, so it works like Apple Vision Pro's "look and tap":

| What you do | What happens |
|---|---|
| Turn your head | A small dot in the middle of the view is your pointer; the control under it lifts and glows |
| Press the viewer's trigger button (it taps the screen) | Clicks what the dot is on, like a Vision Pro pinch |
| Hold the trigger and turn your head | Drags: move a window by its bar, scroll, or resize from a corner |
| No button on your viewer? Rest your gaze on a control | A ring fills around the dot and it clicks after about a second |
| Tap where there is no window | Brings Home in front of you, like pressing the Digital Crown; look up first for Control Center |
| Pinch (if your viewer leaves the camera open) | Look and pinch, as on Vision Pro: your gaze aims, a pinch anywhere clicks; hold a pinch on nothing for Home |

**More visionOS touches:** a pin under each window locks it to its place in the room (recentring keeps it there), an ornament beside the window in use holds Home / bring here / keyboard / voice, windows not in use show only their bar and close button, Home floats without a frame, neutral grey glass, and **Environment −/+** in Control Center fades a virtual place in over the room like turning the Crown. A Bluetooth VR or selfie remote works too: volume up or play clicks, volume down opens Home, next/previous turn the environment. If the viewer's front panel covers the camera, or the room is too dark for hands, the app says so in both eyes and offers the Flashlight.

All of these are on by default and can be switched off in **Settings → Headset**. Hands, voice, and Bluetooth controllers keep working alongside them. Use **Screen fit** and the IPD / lens curve steppers in the same place to match your viewer's lenses.

> Based on [CarlosPeterDev/Vision-OS](https://github.com/CarlosPeterDev/Vision-OS). If the original app is installed, uninstall it before installing a build from this repository, since build numbers start again from 1.

## How the experience fits together

```mermaid
flowchart LR
    A["Android phone<br/>Camera + sensors"] --> B["Arise spatial engine"]
    B --> C["Floating windows"]
    C --> D["Built-in apps"]
    C --> E["Optional Android apps"]
    F["Hands / touch"] --> B
    G["Voice commands"] --> B
    H["Mouse / keyboard / controller"] --> B
    I["Camera view or virtual place"] --> C
    B --> J["Saved workspace"]
```

> **Designed as an experimental project:** compatibility and some advanced capabilities depend on the Android version, device hardware, and optional services. See the limitations section for compatibility notes.

## Get started

| Requirement | Details |
|---|---|
| Android | Android 10 or newer |
| CPU architecture | ARM64 |
| Install | Download the APK from the [latest GitHub release](https://github.com/NSarthak304/VRVisionOS/releases/latest) |
| Account | No Arise account required |
| AI | Not required for core features; optional AI control needs a model you configure |

---

## Detailed capabilities
- **Home and Control Center in the headset:** Home keeps its icon pages and adds a list of everything it can open
  (built-in apps, saved web pages, installed Android apps) with search, favourites and recent apps shared with the
  phone screens. Control Center adds a list of places, immersion, microphone status, tracking controls, Home, Settings
  and an Exit that must be pressed twice.
- **Phone apps by voice:** say “open YouTube” with voice control on. Arise shows the matching
  installed apps, and you pinch or tap one to open it in a window. Voice and the AI model cannot press that button,
  because opening another app uses the helper's extra access. It needs Android 12 or newer and the Android apps setup.
- **Your windows come back:** open windows are saved while you use them, including minimized ones and Android app
  windows, and return the next time unless you choose to start fresh. What is inside an Android app is saved by that app,
  not by Arise. The tutorial opens by itself only the first time.
- **Phone app:** Home, Apps, Learn and Settings. First-run setup keeps your
  place and can be repeated; only the safety and privacy page cannot be skipped. Apps has search,
  favourites and recently used apps, Learn has searchable help, and Settings has one search across
  all options, including the ones also found inside spatial mode (actions that need the headset view,
  such as camera calibration, stay there).
- **Lens position:** move the left lens picture, the right one or both, or bring them closer or
  apart, with a preview. In Home > Screen fit inside the headset, or Settings > Lens position on the phone.
- **Taskbar:** a bar under the windows with Home and every open or minimized window. Press one to
  bring it back or minimize it.
- **Windows:** liquid glass, smooth animations (reduced automatically below 15 FPS), move, scale,
  free width and height, distance, curved cinema screen, saved layouts, control center. Either
  lower corner resizes, with the opposite top corner staying put. Optional: windows keep the same
  apparent size as they move nearer or farther, and reduced motion (also follows Android's "remove
  animations"). The content redraws at its new size when the corner is let go.
- **Hands (MediaPipe):** pinch or direct poke to click, drag to scroll, flick, look-and-pinch,
  calibration, left/right hand choice, hand menu, tutorial. A press is a click; only a hold of
  2 seconds (adjustable) is a long press, and lag does not count towards it.
- **Hand shortcuts:** seven still hand shapes each have an action you can change, in Hand practice
  or in the phone's Settings. Held for one second. Unless you change it: two fingers open Home,
  three show all apps, thumbs up recentres.
- **Hand practice:** what the tracker sees, plain advice when it struggles, a pinch exercise and
  easier/harder pinch settings.
- **Keyboard suggestions:** finishes words, guesses the next word from your own typing and fixes
  one-letter slips. Learned words stay on the phone. There is no swipe typing.
- **Mouse, keyboard and game controller** (Bluetooth or USB, paired in the phone's settings). A
  mouse and the left stick move a cursor in the view; keys type into the focused window.
- **Speed check:** frames per second, tracking delay, memory and battery use per hour (shown only
  after five measured minutes). Optional crash reports stay on the phone until you share them and
  leave out error messages and your content. Crashes inside native libraries are not captured.
- **Voice:** over 100 offline English commands for windows, pointing, typing, browser,
  media, view and system. `type …`, `search for …`, `go to …`, `click …`, `set timer for … minutes`,
  `add task …`. Pointing works by voice too: “click”, “double click”, “long click”, “scroll up”,
  “scroll down”, “scroll left”, “scroll right”, “again”. These act on Arise's own windows and window
  buttons, not inside Android app windows. The Voice app lists them all.
- **AI control:** other sentences go, as text, to the AI model you configure. It can only reply
  with commands from the same list. Presses, Enter, closing everything, paste, cut, clear and
  risky button names (pay, send, delete and similar) need "confirm". Can be turned off.
- **AI services:** choose Gemini or Claude in Settings, AI model. Claude answers in text only, and only in the
  Work space; Gemini answers everywhere else and does all speech. Each has its own API key, encrypted on the phone with Android Keystore and sent only to that service. Pick a model
  in Settings, tap the AI tile in Control Center to step through the models you have keys for, or say
  “switch to Claude Sonnet”, “use Gemini Flash”, “change the model to Haiku”.
- **AI helpers:** say “what's this?” or “summarize this page”, or use Ask AI about window in Control Center, and a
  picture of the window you look at goes to the chosen model with your question. The keyboard's AI key fixes,
  shortens or translates the selected text in place, or summarises or explains it aloud. Window picture in Control
  Center saves the window you look at to Photos. Dictation can be tidied by the AI, AI answers can be spoken, and
  holding the remote's Home key talks to the assistant.
- **App Store:** a shelf of free, open-source apps from F-Droid (browsers, media, notes, maps, tools).
  Install downloads the app inside the headset; the phone screen then shows it and Android asks you to
  confirm. Google Play apps can't be installed from inside another app, so the store opens Google Play on
  the phone for those. Install buttons only answer a hand, never a spoken or AI-chosen click.
- **Modes:** Sit spreads windows all around you; Walk keeps them in the room with ARCore; Drive (passengers
  only) carries them along and follows the car's turns. Fingertip pointers replace the hand outline.
- **Room scan (Walk mode):** ARCore finds walls, floor, ceiling and tables as you look around. Open windows
  are pinned flat to the wall (or ceiling) they face as soon as a wall is found, and stay there until you
  unlock them. Scan room says what was found; Pin to walls pins again. Say “scan room” or “pin to walls”.
- **Arise look:** true black panels with a thin line round them, white text, one red accent and dot-matrix
  numbers (clock, calculator, timers, converter), in the spirit of Nothing's phones. Home icons are white line
  icons on black discs. The phone app uses the same look. Turn off **Arise look** in Home's options to get the
  visionOS glass back. Dot-matrix font: [Doto](https://fonts.google.com/specimen/Doto), SIL Open Font License
  ([licence](docs/licenses/Doto-OFL.txt)).
- **Arise HUD:** on top of the Arise look, windows get a cyan hologram edge with brighter corner brackets,
  faint scan lines, a slow light sweep and a flicker as they open. In the headset a dot-matrix readout along the
  top shows the time, battery, mode and the AI that answers. **Hologram effects** and **HUD readout** switch them
  off; Reduce motion stops the sweep and flicker.
- **Arise assistant and holo tools:** entering the headset plays a short start-up (rings and a dial sweep out,
  then the assistant says it is online and how many windows are open). Hold a 3D object with both hands to
  scale and turn it like a hologram; let go with one hand and the other keeps it. In Walk mode the walls, floor,
  ceiling and tables the room scan finds light up as a cyan grid for a few seconds, and again on “scan room”.
- **Anime touches:** tasks become ranked quests (E to S); clearing one earns experience, and a new level plays a
  golden burst. The **Status** window shows your level, an experience bar and the system's stats. A held pinch
  on empty space opens the **Skill wheel** (lock, bring here, clear view, status, Home, scene, record, add cube,
  gravity). Apps open with a quick rush of speed lines, and 3D objects are cel-shaded with an outline. **Anime
  effects** turns them off; Reduce motion stops the bursts. Say “status” or “skills”.
- **AI operator:** ask for a whole task (“set up my study space with notes and a timer”) and the AI works
  through it like a person at a computer: it sends a few steps, looks at what is open and what the window in use
  shows, and carries on, up to five rounds, until it says it is done. It can only use the commands a person
  could say, password fields are never read, and anything that deletes, sends, pays, installs or presses a
  button waits for your OK. Say “stop task” to end it. With Claude chosen, the operator works in every space;
  Claude answers in text only, Gemini handles speech. **Think longer** gives the model more time to plan.
- **3D Objects and gravity:** add solid cubes and balls to your room. Gravity pulls only on these 3D objects,
  never on windows or other flat panels. They fall, bounce and come to rest on the floor, or on a table the room
  scan found. Pinch one (or look at it and tap in the headset) to pick it up; let go while moving to throw it.
  Turn gravity off and they float where you leave them. Say “gravity on”, “gravity off”, “add cube”, “add ball”.
- **Drag and drop:** press a photo, video, file or folder and drag it out past the window's edge. Let go in empty
  space and it opens in a window of its own right there (photos in Photos, videos in a Player window that plays
  just that video, folders in a new Files window). Let go on another window to hand it over: onto a Files window
  to copy it into My files, move it between folders of the chosen phone folder, or copy a My files item into it.
  Files has a New window button for working with two folders side by side.
- **Feedback while you wait:** a breathing orb shows while the AI is thinking, AI answers appear word by word,
  photos and phone folders show shimmering placeholders while they load, copies show a filling ring with the
  percentage, and icon-only buttons show their name after you look at them for a moment.
- **Interaction polish:** in the headset, soft corner brackets close in around the control you look at and fill as
  look-to-select counts down. On/off settings are sliding switches. Steps that wait for “confirm”, and deleting a
  file, show a glass sheet with Confirm and Cancel over the window in use (saying “confirm” still works).
- **Android apps (optional, experimental):** on Android 12 or newer, several installed apps can
  be open at once in Arise windows (no set limit; the phone decides how many run well), each switchable between portrait and landscape. It uses the
  phone's own Wireless debugging, paired once inside Arise: no second app, computer or root. Not
  every app will work. APK files can be installed through Android's own confirmation. See
  [setup](docs/NATIVE_APPS_SETUP.md), [questions](docs/NATIVE_APPS_FAQ.md),
  [security](docs/SECURITY.md) and [third-party licences](docs/THIRD_PARTY.md).
- **Browser:** tabs that reopen, bookmarks, history, downloads, search engine choice, desktop sites.
  A page's full screen video fills the browser window, with an
  exit button; Back also leaves it. Website sign-ins stay on the phone until you sign out in Settings. Some companies, including
  Google, may refuse sign-in inside a built-in browser.
- **Files:** import copies into "My files"; open pictures, video, audio, PDF and text (editable);
  save a copy to Downloads. A chosen phone folder can be browsed read-only.
- **Apps:** photos, photo and video capture (no sound), notes, tasks, calendar, calculator,
  converter, paint, games, weather, clock, media player, keyboard (EN/AR), Arise assistant.
- **Spaces and voice shortcuts:** three saved sets of windows (work, study, cinema), and your own
  phrases that each run up to eight built-in commands. Risky steps still ask first.
- **Reminders and calendar:** add events with a reminder, or say "remind me in 10 minutes to ...".
  They are stored on the phone; with notification permission they also arrive when spatial mode is
  closed (Android may be a few minutes late). An event can be copied to the phone's calendar.
- **Player:** several files as a playlist, SRT/VTT subtitle files with timing adjustment, and a
  large or very large curved screen.
- **Walk mode (6DoF, optional):** with Google's ARCore, windows stay in place while you walk. Turn it
  on in Controls or say "walk mode on". It needs an ARCore phone and Google Play Services for AR (free).
  When tracking is lost the view keeps turning with the motion sensor. Uses more battery and heat.
- **Heat:** follows Android's thermal status and does less work as the phone warms (lighter glass,
  slower hand tracking, 30 FPS when very hot). It never stops the app and can be turned off.
- **Conversation:** the assistant keeps listening after each reply until you say "bye" or stay
  silent. Talking over a reply stops it and your words are answered. A configured AI model also gets
  the last few turns.
- **Places:** dusk, night, mountains, ocean, cinema hall, deep space, beach, or your own 360° photo.
- **3D interface sound** (left/right, needs headphones) and an opening animation.
- **Headset screen fit:** move each eye's picture on its own, change the gap, width and height with
  buttons, by dragging with a finger (two fingers resize, double tap finishes) or by voice ("wider
  gap", "screens closer", "bigger screens"). Messages and the listening and recording badges are
  drawn in both eyes.
- **Voice engine:** Gemini speech recognition and speech (your own key), with Android speech as fallback.
  See [docs/VOICE.md](docs/VOICE.md).

No account, API key or paid plan is needed. AI control of free-form requests needs an AI model.

The app no longer slows or stops itself when the phone is hot. Android's own heat protection still
applies. If the phone gets hot, take it out of the headset and let it cool.


## Limits
Without walk mode, head tracking is rotation only. Walk mode has no obstacle warnings. No eye
tracking, no true stereo passthrough and no real depth from one camera. Offline recognition depends on your phone: normally Android 12 or
newer with the language pack installed. With "Offline only" off, the phone's speech service may
use the internet; the listening badge shows which service is in use.

## Keep your data across updates
Without a signing key, every build is signed with a new one-time key, so you must uninstall before
updating, which deletes sign-ins, notes and imported files. To fix this once:
1. Make a key (`keytool -genkeypair -keystore nexus.jks -storetype PKCS12 -alias nexus -keyalg RSA
   -keysize 3072 -validity 10000`), using the same password for the store and the key.
2. In the repository: Settings > Secrets and variables > Actions, add `NEXUS_KEYSTORE_PASSWORD`
   and `NEXUS_KEYSTORE_BASE64` (the output of `base64 -w0 nexus.jks`).
3. Run the Build workflow. Uninstall the old app one last time and install the new APK.

The release then has a signed APK and AAB. Without a key, both are debug-signed. Keep a private backup of the key. Never commit it.

## Modules
- `xr-engine`: pure Kotlin math, windows, gestures, commands and small app logic.
- `audio-engine`: pure Kotlin voice engine. It does not depend on any AI model.
- `ai-assistant`: AI wire protocol.
- `app`: Android camera, sensors, renderer, apps and screens.

## Build
GitHub Actions (`.github/workflows/build.yml`) builds the Android app and publishes release artifacts.
Locally: JDK 17, Android SDK 36 and Gradle 8.11.1, then `gradle :app:assembleDebug`.
Pure logic tests: `./run-core-tests.sh`.

<!-- RELEASE-SCREENSHOTS:START -->
## Screenshots

Screenshots from the **v0.1.41-dev** release. Select any image to open it at full size.

### Apps · 19 screenshots

<table>
<tr><td align="center" width="33%"><a href="screenshots/app-browser.png"><img src="screenshots/app-browser.png" alt="App Browser" width="240"></a><br><sub>App Browser</sub></td><td align="center" width="33%"><a href="screenshots/app-calendar.png"><img src="screenshots/app-calendar.png" alt="App Calendar" width="240"></a><br><sub>App Calendar</sub></td><td align="center" width="33%"><a href="screenshots/app-camera.png"><img src="screenshots/app-camera.png" alt="App Camera" width="240"></a><br><sub>App Camera</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/app-center.png"><img src="screenshots/app-center.png" alt="App Center" width="240"></a><br><sub>App Center</sub></td><td align="center" width="33%"><a href="screenshots/app-checkup.png"><img src="screenshots/app-checkup.png" alt="App Checkup" width="240"></a><br><sub>App Checkup</sub></td><td align="center" width="33%"><a href="screenshots/app-converter.png"><img src="screenshots/app-converter.png" alt="App Converter" width="240"></a><br><sub>App Converter</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/app-files.png"><img src="screenshots/app-files.png" alt="App Files" width="240"></a><br><sub>App Files</sub></td><td align="center" width="33%"><a href="screenshots/app-fit.png"><img src="screenshots/app-fit.png" alt="App Fit" width="240"></a><br><sub>App Fit</sub></td><td align="center" width="33%"><a href="screenshots/app-games.png"><img src="screenshots/app-games.png" alt="App Games" width="240"></a><br><sub>App Games</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/app-keyboard.png"><img src="screenshots/app-keyboard.png" alt="App Keyboard" width="240"></a><br><sub>App Keyboard</sub></td><td align="center" width="33%"><a href="screenshots/app-media.png"><img src="screenshots/app-media.png" alt="App Media" width="240"></a><br><sub>App Media</sub></td><td align="center" width="33%"><a href="screenshots/app-paint.png"><img src="screenshots/app-paint.png" alt="App Paint" width="240"></a><br><sub>App Paint</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/app-photos.png"><img src="screenshots/app-photos.png" alt="App Photos" width="240"></a><br><sub>App Photos</sub></td><td align="center" width="33%"><a href="screenshots/app-practice.png"><img src="screenshots/app-practice.png" alt="App Practice" width="240"></a><br><sub>App Practice</sub></td><td align="center" width="33%"><a href="screenshots/app-settings.png"><img src="screenshots/app-settings.png" alt="App Settings" width="240"></a><br><sub>App Settings</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/app-spaces.png"><img src="screenshots/app-spaces.png" alt="App Spaces" width="240"></a><br><sub>App Spaces</sub></td><td align="center" width="33%"><a href="screenshots/app-tasks.png"><img src="screenshots/app-tasks.png" alt="App Tasks" width="240"></a><br><sub>App Tasks</sub></td><td align="center" width="33%"><a href="screenshots/app-voice.png"><img src="screenshots/app-voice.png" alt="App Voice" width="240"></a><br><sub>App Voice</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/app-weather.png"><img src="screenshots/app-weather.png" alt="App Weather" width="240"></a><br><sub>App Weather</sub></td><td></td><td></td></tr>
</table>

### Home and navigation · 5 screenshots

<table>
<tr><td align="center" width="33%"><a href="screenshots/home-library-all.png"><img src="screenshots/home-library-all.png" alt="Home Library All" width="240"></a><br><sub>Home Library All</sub></td><td align="center" width="33%"><a href="screenshots/home-library-scrolled.png"><img src="screenshots/home-library-scrolled.png" alt="Home Library Scrolled" width="240"></a><br><sub>Home Library Scrolled</sub></td><td align="center" width="33%"><a href="screenshots/home-library.png"><img src="screenshots/home-library.png" alt="Home Library" width="240"></a><br><sub>Home Library</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/start-screen.png"><img src="screenshots/start-screen.png" alt="Start Screen" width="240"></a><br><sub>Start Screen</sub></td><td align="center" width="33%"><a href="screenshots/taskbar.png"><img src="screenshots/taskbar.png" alt="Taskbar" width="240"></a><br><sub>Taskbar</sub></td><td></td></tr>
</table>

### Headset and fitting · 5 screenshots

<table>
<tr><td align="center" width="33%"><a href="screenshots/headset-captions.png"><img src="screenshots/headset-captions.png" alt="Headset Captions" width="240"></a><br><sub>Headset Captions</sub></td><td align="center" width="33%"><a href="screenshots/headset-finger-fit.png"><img src="screenshots/headset-finger-fit.png" alt="Headset Finger Fit" width="240"></a><br><sub>Headset Finger Fit</sub></td><td align="center" width="33%"><a href="screenshots/headset-fitted.png"><img src="screenshots/headset-fitted.png" alt="Headset Fitted" width="240"></a><br><sub>Headset Fitted</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/headset-recording.png"><img src="screenshots/headset-recording.png" alt="Headset Recording" width="240"></a><br><sub>Headset Recording</sub></td><td align="center" width="33%"><a href="screenshots/headset.png"><img src="screenshots/headset.png" alt="Headset" width="240"></a><br><sub>Headset</sub></td><td></td></tr>
</table>

### Spatial mode and places · 4 screenshots

<table>
<tr><td align="center" width="33%"><a href="screenshots/new-place.png"><img src="screenshots/new-place.png" alt="New Place" width="240"></a><br><sub>New Place</sub></td><td align="center" width="33%"><a href="screenshots/spatial-after-tap.png"><img src="screenshots/spatial-after-tap.png" alt="Spatial After Tap" width="240"></a><br><sub>Spatial After Tap</sub></td><td align="center" width="33%"><a href="screenshots/spatial-home.png"><img src="screenshots/spatial-home.png" alt="Spatial Home" width="240"></a><br><sub>Spatial Home</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/walk-mode.png"><img src="screenshots/walk-mode.png" alt="Walk Mode" width="240"></a><br><sub>Walk Mode</sub></td><td></td><td></td></tr>
</table>

### Controls and interactions · 10 screenshots

<table>
<tr><td align="center" width="33%"><a href="screenshots/browser-find.png"><img src="screenshots/browser-find.png" alt="Browser Find" width="240"></a><br><sub>Browser Find</sub></td><td align="center" width="33%"><a href="screenshots/calendar-day.png"><img src="screenshots/calendar-day.png" alt="Calendar Day" width="240"></a><br><sub>Calendar Day</sub></td><td align="center" width="33%"><a href="screenshots/control-exit-asked.png"><img src="screenshots/control-exit-asked.png" alt="Control Exit Asked" width="240"></a><br><sub>Control Exit Asked</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/control-places.png"><img src="screenshots/control-places.png" alt="Control Places" width="240"></a><br><sub>Control Places</sub></td><td align="center" width="33%"><a href="screenshots/hardware-keyboard.png"><img src="screenshots/hardware-keyboard.png" alt="Hardware Keyboard" width="240"></a><br><sub>Hardware Keyboard</sub></td><td align="center" width="33%"><a href="screenshots/reminder.png"><img src="screenshots/reminder.png" alt="Reminder" width="240"></a><br><sub>Reminder</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/restored.png"><img src="screenshots/restored.png" alt="Restored" width="240"></a><br><sub>Restored</sub></td><td align="center" width="33%"><a href="screenshots/voice-all-apps.png"><img src="screenshots/voice-all-apps.png" alt="Voice All Apps" width="240"></a><br><sub>Voice All Apps</sub></td><td align="center" width="33%"><a href="screenshots/voice-typing.png"><img src="screenshots/voice-typing.png" alt="Voice Typing" width="240"></a><br><sub>Voice Typing</sub></td></tr>
<tr><td align="center" width="33%"><a href="screenshots/window-locked.png"><img src="screenshots/window-locked.png" alt="Window Locked" width="240"></a><br><sub>Window Locked</sub></td><td></td><td></td></tr>
</table>
<!-- RELEASE-SCREENSHOTS:END -->

## License

The code in this repository is released under the [MIT License](LICENSE). Third-party components keep their own licences; see [docs/THIRD_PARTY.md](docs/THIRD_PARTY.md).
