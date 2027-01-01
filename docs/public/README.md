# Phosphor for Android

A CRT oscilloscope in your pocket. It draws whatever your phone is playing as one moving line of light, with the same Rust beam engine as [Phosphor on the desktop](https://github.com/RamenFast/phosphor).

<p align="center">
  <img src="docs/screenshots/scope-sideways.webp" width="92%" alt="A swallow in flight, drawn by a song as one amber line of light, with the phone held sideways">
</p>
<p align="center">
  <img src="docs/screenshots/scope.webp" width="30%" alt="A heart drawn by the same song, alone on a black phone screen">
  <img src="docs/screenshots/settings-doors.webp" width="30%" alt="Settings: twelve doors on a pane of glass, with the scope still drawing behind them">
  <img src="docs/screenshots/source.webp" width="30%" alt="Source: a radio tower wired to the microphone, everything playing, or local files">
</p>
<p align="center">
  <sub>The app playing <i>Shchedryk</i>, a carol arranged to be looked at, on Android 16 in an emulator.</sub>
</p>

## Install

1. Download the APK from the [latest release](https://github.com/RamenFast/phosphor-mobil3/releases/latest).
2. Open it on your phone and allow the install when Android asks.

It needs Android 10 or newer on a 64-bit ARM phone. It is used every day on a Galaxy S25 with Android 16; other phones have had far less testing. It installs over 1.0.7.

To check the download first: `sha256sum -c SHA256SUMS`

## What it does

- **The scope is the whole screen.** Tap to call the bar, tap again to send it away, drag or pinch to zoom.
- **Five faces:** xy, xy45, wave, ring and spectrum, with a die that picks for you.
- **Listens three ways:** the microphone, everything playing on the phone, or your own files and folders.
- **Plays local files gapless**, from FLAC and MP3 to Opus, with Android's media controls.
- **Your colors:** nine beams, your own mix, or a cycle by timer or by track.
- **Borders that show reach:** how far any sound can go, and how far this song has.
- Works upright, sideways and in picture-in-picture.

Android asks before the app can hear other apps, and some refuse to be heard. Spotify does, today. On a rooted phone, root capture can hear any app.

HELP, inside the app, explains every face, key and gesture.

## Privacy

No account, no ads, no tracking, and no network permission. Audio is drawn in memory and never recorded or uploaded. The full text is [PRIVACY.md](PRIVACY.md).

## Build it yourself

The beam engine comes from a checkout of desktop phosphor beside this one, at the commit named here.

```bash
git clone https://github.com/RamenFast/phosphor.git
git -C phosphor checkout 7729990
git clone https://github.com/RamenFast/phosphor-mobil3.git
cd phosphor-mobil3
scripts/bootstrap-android.sh     # JDK, SDK, NDK and Rust target, all inside .toolchain/
source scripts/env.sh
./gradlew :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
```

Day-to-day work happens in [phosphor-mobil3-dev](https://github.com/RamenFast/phosphor-mobil3-dev). Found a bug? [Open an issue](https://github.com/RamenFast/phosphor-mobil3/issues).

GPL-3.0-or-later. Made by Ben with Claude.
