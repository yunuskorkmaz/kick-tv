# Kick TV

An unofficial Android TV client for [Kick](https://kick.com), written in Kotlin with Jetpack Compose for TV.

> **Unofficial.** This project is not affiliated with, endorsed by or sponsored by Kick. "Kick" is a trademark of its owner. It uses Kick's undocumented web endpoints, which can change or stop working at any time. Use it at your own risk.
>
> **Resmi değildir.** Kick ile hiçbir bağlantısı yoktur.

There is no account login; favorites are stored on the device. A small Cloudflare Worker (`worker/`) handles optional cross-device sync and update checks.

## Features

- **Home** — infinite grid of live channels
- **Categories** — browse by category, then the live channels within one
- **Favorites** — local list, live status refreshed on open, live channels grouped first
- **Search** — on-screen D-pad keyboard
- **Channel profile** — banner, follower count, favorite toggle, clips and past broadcasts
- **Live player** — Media3 HLS playback with a read-only chat overlay (Pusher), emotes rendered as images
- **VOD player** — accelerating D-pad seek: 10 → 30 → 60 → 120s while you keep pressing
- **Clip player** — short-form playback, looping

## Build

Requires JDK 17 and the Android SDK (compileSdk 35, minSdk 23).

```
cd app
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

On Windows use `gradlew.bat` from PowerShell — Git Bash trips over the wrapper's path handling.

## Layout

```
app/      Gradle project (the Android module is app/app/)
docs/     Design spec and implementation plan
```

## A note on the API

Everything runs on Kick's undocumented web endpoints, which can change without notice. Calls are written to fail soft: primary content shows a retry, optional features hide themselves, and no endpoint change should crash a screen. Several paths in the original design spec turned out to be wrong or auth-gated; the working ones were verified against the live API.
