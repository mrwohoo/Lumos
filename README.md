# Lumos

Lumos is a light weight, open source shake flashlight application for Android. Shake your phone twice, the torch toggles.

I created this (with great help from Claude) because i wanted an app with no ads, tracking, online features or 'pro' paid versions. This works on Android 6.0+ and upwards.

Fully offline: no INTERNET permission, no analytics, no third-party libraries, no paid mode.

Free. Forever.

## Features
- Adjustable shake strength, with a live force reading to tune it.
- Torch auto-off timer (default 10 min; works even with the screen off).
- When to listen: Always / Screen on only / Active hours (screen-off listening only in a window).
- Pocket guard: ignore shakes while the proximity sensor is covered (off by default).
- Torch brightness (Android 13+ phones that support it).
- Quick Settings tiles (Android 7+): "Lumos torch" and "Lumos shake".
  Pull down the panel, tap the pencil/edit icon, drag the tiles in.

## Build
Needs JDK 17 and the Android SDK (platform 34, build-tools 34)

## First run
1. Allow notifications (Android needs the "Lumos is listening" notification to keep
   the service alive).
2. Flip the switch.
3. Set Battery to Unrestricted in the app settings so the system doesn't kill it.

## Tuning
Timing constants (min gap, max gap, cooldown) are at the bottom of ShakeService.kt.

## License
GPL-3.0.0

