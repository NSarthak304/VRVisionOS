# Android apps in windows: questions

**Do I need Shizuku or another app?** No. The connection is built into Arise.

**Do Arise's own apps need this setup?** No.

**How many apps at once?** Arise sets no limit. Your phone does: more apps mean more lag and heat.

**Will every app work?** No promise. Apps may refuse a second screen, stay black, or open on the
phone instead. Banking apps, protected video and games with anti-cheat checks may refuse. Arise does
not try to get around those protections. No third-party app has been tested.

**Do I need root?** No. Arise refuses a helper that does not run as Android's ordinary `shell` user.

**My Android is older than 12.** This feature stays off. The rest of Arise works from Android 10.

**The window is black.** The app may not support a second screen. Open it normally.

**A tap does nothing on a security or settings screen.** On purpose: Arise sends no input to
Settings, permission, install or its own screens. Use the phone.

**It stopped after a restart.** Turn Wireless debugging on again, then press **Connect**.

**Is it safe?** Wireless debugging gives powerful access to your phone. Arise's pairing key stays on
the phone, encrypted with Android's Keystore. Arise connects only to its own phone, starts its small
helper, and closes the connection. The helper can only create Arise's displays, open an app's normal
start screen on them, send touches and keys there, and remove them. The pairing libraries have not
had a security audit. See [SECURITY.md](SECURITY.md).
