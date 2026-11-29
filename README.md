## LUMOS

A simple, offline shake-to-toggle flashlight for Android.

Shake your phone twice. The flashlight toggles.

Lumos is a lightweight, open-source Android application that uses your phone's accelerometer to detect deliberate shaking gestures and control the flashlight.

It was built around a simple idea: a utility app should do its job without advertisements, tracking, subscriptions, unnecessary network access or artificial restrictions.

Free. Open source. Offline. Forever.

---

## Features

- Shake to toggle — Double-shake gesture detection using the device accelerometer.
- Adjustable sensitivity — Tune shake detection to your preference with a live force reading.
- Automatic shutoff — Configurable flashlight timeout. Defaults to 10 minutes and works with the screen off.
- Listening modes — Choose between Always, Screen On Only, or Active Hours.
- Pocket protection — Uses the proximity sensor to ignore accidental gestures while the phone is in your pocket. Disabled by default.
- Flashlight brightness — Adjustable brightness on supported Android 13+ devices.
- Quick Settings tiles — Dedicated tiles for flashlight control and shake detection on Android 7+.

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

Requirement| Support
Minimum Android version| Android 6.0 (API 23)
Quick Settings tiles| Android 7.0+
Flashlight brightness control| Android 13+ on supported devices
Accelerometer| Required
Proximity sensor| Optional, for Pocket Guard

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

## Lumos is an independent, community-oriented project. It is not affiliated with or endorsed by any other product or franchise.

LUMOS — Nothing more than light.
