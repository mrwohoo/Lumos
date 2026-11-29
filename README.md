## Lumos

Shake your phone twice, the torch toggles. Works on Android 6.0+ (API 23). It uses the
accelerometer, not the gyroscope, so any phone with a flash and a motion sensor will do.
Fully offline: no INTERNET permission, no analytics, no third-party libraries.

## Features
- Adjustable shake strength, with a live force reading to tune it.
- Lumos Maxima: shake twice to switch on, a third shake right after = full brightness (Android 13+ phones with torch levels).
- Learn my shake: do your normal double shake for ten seconds and Lumos sets the strength for you.
- Sleep when still: with the screen off, stop listening after the phone has lain still for 2-30 min; wakes on motion or screen on.
- Torch auto-off timer (default 10 min; works even with the screen off).
- When to listen: Always / Screen on only / Active hours (screen-off listening only in a window).
- Pocket guard: ignore shakes while the proximity sensor is covered (off by default).
- Torch brightness (Android 13+ phones that support it).
- Morse code: type a message, see the dots and dashes, blink it out (5-20 WPM, optional repeat).
  Runs while the app is open; it keeps the screen awake and stops if you leave.
- Quick Settings tiles (Android 7+): "Lumos torch" and "Lumos shake".
  Pull down the panel, tap the pencil/edit icon, drag the tiles in.

## Build
Needs JDK 17 and the Android SDK (platform 34, build-tools 34), or Code On The Go on the phone.

    gradle wrapper          # once, if you don't have gradlew yet
    ./gradlew assembleDebug

APK: app/build/outputs/apk/debug/app-debug.apk

## First run
1. Allow notifications (Android needs the "Lumos is listening" notification to keep
   the service alive).
2. Flip the switch.
3. Set Battery to Unrestricted in the app settings so the system doesn't kill it.

## Tuning
Timing constants (min gap, max gap, cooldown) are at the bottom of ShakeService.kt.

## License
GPL-3.0-or-later. See LICENSE. (Each source file carries an SPDX tag, so swapping
licenses later is a find-and-replace.)
