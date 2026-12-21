# Android apps in Arise windows: setup

**Optional and experimental.** It has been tested only on emulators with a small test app of our
own, never on a physical phone or with other companies' apps. Arise's own apps work without it.

You need Android 12 or newer and Wi-Fi. **No second app, computer or root is needed.** Arise uses
your phone's own Wireless debugging, which you pair once.

1. Open Arise on the phone (headset off) and tap **Android apps setup (optional)**. The screen shows
   what is done and the next step.
2. If there are no Developer options: Settings > About phone, tap **Build number** seven times.
3. Connect to Wi-Fi and tap **Start pairing**. Allow the notification if Android asks.
4. In the screen that opens, turn on **Wireless debugging**, open it, and tap **Pair device with
   pairing code**. Keep that code on screen.
5. Pull down the notifications, press **Enter code** on the Arise notification and type the six
   digits. Without notifications, put Settings beside Arise in split screen and type the code in Arise.
6. When the three lines are ticked, choose **Open … in Arise**. In the headset view you can also use
   the **Android apps** window on page 2 of Home.

Menu names differ between phones
([Android's help](https://developer.android.com/tools/adb#connect-to-a-device-over-wi-fi)).
Pair only your own phone, and never send the pairing code to anyone.

**After a restart** turn Wireless debugging on again; Arise connects when you open the setup screen
or the Android apps window (or press **Connect**). Pairing is normally needed only once.

## Using app windows
- **Several apps:** Arise sets no limit. Choose another one from the Android apps window; windows go
  side by side, then in rows above and below. Choosing an app that is already open brings its window
  in front of you. Each open app is a whole extra screen for the phone to draw, so your phone decides
  how many are comfortable: expect lag, heat and battery use as you add more, and Android may close
  apps when memory runs out. From four on, Arise shows a reminder. It never closes one for this.
- **Portrait or landscape:** press the **round arrow** under a window. Some apps restart when their
  shape changes and lose unsaved work. An app made for one shape only may show black bars.
- Pinch, poke or tap inside a window as you would on the phone screen. Holding for 2 seconds
  (adjustable) lets the app see a long press.
- The **arrow** under a window is Android Back.
- The Arise keyboard types into the window used last. English letters, numbers and symbols go in as key presses; other text is pasted through the clipboard (checked on Android 13 and 14 emulators, not on a phone). A text box that blocks pasting will not take it.
- Voice and AI commands cannot tap, type or go Back inside another app. This is on purpose.
- A Bluetooth keyboard or game controller may talk to the other app directly after you use it,
  because Android sends keys to the display that has focus. **Not tested with real hardware.**
- Closing a window removes its private display. Arise does not force-stop the app or delete its data.

## Installing an APK
**Install an APK file** shows the package, version, size, signer fingerprint and where the file came
from. Android then asks you to confirm; Arise never installs silently. Split APKs and AAB files are
not supported. **This installer has not been run in a test.**

## Turning it off
Press **Turn off and delete the pairing** in the setup screen. Then, in Wireless debugging, remove
**Arise VR** from the paired devices, and turn Wireless debugging off if you do not need it.
