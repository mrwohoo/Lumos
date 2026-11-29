## LUMOS

A simple, offline shake-to-toggle flashlight for Android.

Shake your phone twice. The flashlight toggles.

Lumos is a lightweight, open-source Android application that uses your phone's accelerometer to detect deliberate shaking gestures and control the flashlight.

It was built around a simple idea: a utility app should do its job without advertisements, tracking, subscriptions, unnecessary network access or artificial restrictions.

Free. Open source. Offline. Forever.

---

## Features

• Adjustable shake strength, with a live force reading to tune it.

• Lumos Maxima: shake twice to switch on, a third shake right after = full brightness (Android 13+ phones with torch levels).

• Learn my shake: do your normal double shake for ten seconds and Lumos sets the strength for you.

• Sleep when still: with the screen off, stop listening after the phone has lain still for 2-30 min; wakes on motion or screen on.

• Torch auto-off timer (default 10 min; works even with the screen off).

• When to listen: Always / Screen on only / Active hours (screen-off listening only in a window).

• Pocket guard: ignore shakes while the proximity sensor is covered (off by default).

• Torch brightness (Android 13+ phones that support it).

• Morse code: type a message, see the dots and dashes, blink it out (5-20 WPM, optional repeat). Runs while the app is open; it keeps the screen awake and stops if you leave.

• Quick Settings tiles (Android 7+): "Lumos torch" and "Lumos shake". Pull down the panel, tap the pencil/edit icon, drag the tiles in.


## Privacy by design

Lumos is designed to work entirely on your device.

- No internet permission.
- No analytics or tracking.
- No advertisements.
- No third-party libraries.
- No accounts or cloud services.
- No subscriptions or paid features.

Your device's sensors are used locally to detect gestures. No personal data is transmitted to external services.

## Compatibility

Requirement:

Support Minimum Android version: Android 6.0 (API 23)

Quick Settings tiles: Android 7.0+

Flashlight brightness control: Android 13+ on supported devices

Accelerometer: Required

Proximity sensor: Optional, for Pocket Guard

Actual flashlight and sensor capabilities depend on the device hardware and Android implementation.

## First-time setup

1. Install and open Lumos.
2. Allow notifications when requested. Android uses the persistent listening notification to support the background service.
3. Enable shake detection.
4. Configure battery usage as Unrestricted if your device's power management interferes with background operation.
5. Adjust shake sensitivity to your liking.

## Quick Settings

Lumos provides two Quick Settings tiles:

- Lumos Torch — Toggle the flashlight directly.
- Lumos Shake — Control shake detection.

To add them, expand Android's Quick Settings panel, select Edit, and drag the Lumos tiles into your active panel.

## Building from source

Lumos is built with Kotlin and Gradle.

## Requirements

- JDK 17
- Android SDK
- Android SDK Platform 34
- Android Build Tools 34

## Build

Clone the repository:

git clone https://github.com/mrwohoo/Lumos.git
cd Lumos

Build the debug APK:

./gradlew assembleDebug

The generated APK can be found in:

app/build/outputs/apk/debug/

## Configuration and development

Shake detection timing constants, including minimum and maximum gesture intervals and cooldown, are defined in "ShakeService.kt".

Contributions, bug reports and suggestions are welcome.

## License

Lumos is released under the GNU General Public License v3.0.

See the "LICENSE" file for the full licence text.

---

Lumos is an independent, community-oriented project. It is not affiliated with or endorsed by any other product or franchise.

LUMOS — Nothing more than light.
