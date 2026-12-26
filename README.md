# phosphor-mobil3-dev

Phosphor for Android is a CRT oscilloscope in your pocket. It draws whatever the phone is playing as one moving line of light, with the same Rust beam engine as the desktop [phosphor](https://github.com/RamenFast/phosphor).

This is where the 2.0 redesign is being built. **To install the app today, get [phosphor-mobil3](https://github.com/RamenFast/phosphor-mobil3/releases/latest).** To read or build the redesign, use the [`play-store`](https://github.com/RamenFast/phosphor-mobil3-dev/tree/play-store) branch.

<p align="center">
  <img src="docs/screenshots/scope-sideways.webp" width="92%" alt="A swallow in flight, drawn by a song as one amber line of light, with the phone held sideways">
</p>
<p align="center">
  <img src="docs/screenshots/scope.webp" width="30%" alt="A heart drawn by the same song, alone on a black phone screen">
  <img src="docs/screenshots/settings-doors.webp" width="30%" alt="Settings: twelve doors on a pane of glass, with the scope still drawing behind them">
  <img src="docs/screenshots/source.webp" width="30%" alt="Source: a radio tower wired to the microphone, everything playing, or local files">
</p>
<p align="center">
  <img src="docs/screenshots/face-and-light-sideways.webp" width="92%" alt="Face and light with the phone held sideways: six face keys, nine beam colours, a colour field and the cycle timer">
</p>
<p align="center">
  <sub>The swallow and the heart are the play-store app playing <i>Shchedryk</i>, a carol arranged to be looked at, on Android 16 in an emulator. The settings doors are from a phone. The other two are drawn by the branch's own test suite. The glass takes the colour of the beam.</sub>
</p>

## What it does

- **The scope is the whole screen.** Five faces: xy, xy45, wave, ring and spec. A tap calls the bar, another sends it away, a drag or a pinch sets the size.
- **SOURCE** is a radio tower with three wires: the microphone, everything playing on the phone, or your own files and folders.
- **Everything playing** hears other apps after you approve Android's own capture prompt. Some apps refuse to be heard and arrive silent. Spotify does, today.
- **Root capture**, on a rooted phone, takes 48 kHz stereo from any app. Its switch says what it needs before it checks anything.
- **FACE & LIGHT** holds the face, the beam colour and a colour cycle, by timer or by track. The die picks for you, and skips the faces you ban.
- **Settings are twelve doors**, from trace and zoom to camera and backup. Every room has an upright and a sideways layout.
- **Local files play gapless**, with Android's media controls: WAV, FLAC, MP3, MP2, Ogg Vorbis, AAC, ALAC, AIFF and CAF. Opus, AMR and AC-3 inside MP4 or Matroska play through the phone's own decoder. "Open with" works too.
- Portrait, landscape, multi-window and picture-in-picture.

## The manual is inside

<img src="docs/screenshots/help.webp" width="30%" align="right" alt="The HELP page: the bestiary, with the turtle and the skeleton drawn in small characters">

HELP is a field guide drawn in the app's own marks: what each face does with left and right, what every key and gesture means, and the bestiary, four small beasts from a dead OS.

It also says the privacy part plainly. No account, no ads, no tracking. The app has no network permission and makes no network requests. Local audio is processed in memory and is not recorded or uploaded. The full text is [PRIVACY.md](PRIVACY.md).

<br clear="right">

## Android support

- Minimum: Android 10, API 29
- Target and compile SDK: Android 16, API 36
- ABI: arm64-v8a
- Primary field device: Samsung Galaxy S25 on Android 16

The API 29 floor is compile-tested and lint-clean. Final compatibility receipts still require tests on an Android 10 or API 29 emulator and additional large-screen devices.

## Install

There is no 2.0 APK yet. The one you can install is [phosphor-mobil3 1.0.7](https://github.com/RamenFast/phosphor-mobil3/releases/latest).

When 2.0 comes, its APK is valid only when it is attached to a release with checksums and signer evidence. Historical local APKs are not release candidates.

```bash
sha256sum -c SHA256SUMS
dev/pm3 --profile release --serial <serial> install phosphor-mobil3-<version>.apk
```

Google Play publication is planned. Store enrollment, signing, declarations, listing assets, and review remain human gates.

## Build

The mobile JNI crate uses path dependencies from a sibling checkout of desktop phosphor, at the commit named here.

```bash
git clone https://github.com/RamenFast/phosphor.git
git -C phosphor checkout 7729990
git clone -b play-store https://github.com/RamenFast/phosphor-mobil3-dev.git phosphor-mobil3
cd phosphor-mobil3
scripts/bootstrap-android.sh
source scripts/env.sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The Gradle wrapper is the sole Android build authority. The bootstrap installs JDK 21, Android SDK 36, build tools 36.0.0, NDK 28.2.13676358, and Rust Android support under the ignored `.toolchain/` directory. Native builds use the pinned Rust toolchain and `--locked` Cargo resolution.

The debug package is `dev.phosphor.mobil3.debug`. The production package is `dev.phosphor.mobil3`.

`scripts/check-play-boundary.sh schema --json` describes local source/artifact checks and their strict result schema. The manifest checks use the same build JDK and enforce exact permissions, component exposure, and foreground-service declarations. Passing this development boundary does not establish Google Play approval or replace signing/provenance gates.

### Developer CLI

`dev/pm3` is local developer tooling. It builds, installs, launches, captures receipts, and reads diagnostics. Every device operation requires an explicit serial.

```bash
dev/pm3 schema
dev/pm3 doctor --json
dev/pm3 pair <ip:port> <code>
dev/pm3 connect <ip:port>
dev/pm3 build
dev/pm3 --serial <serial> install
dev/pm3 --serial <serial> run
```

### Release signing

Release builds fail closed. Individual Gradle builds select one profile and provide that profile's five inputs outside the repository. The canonical release gate requires both independent identities at once so the direct APK and Play-upload AAB cannot share a signer:

```bash
# Ben-controlled direct release
export PHOSPHOR_SIGNING_PROFILE=production
export RELEASE_STORE_FILE=...
export RELEASE_STORE_PASSWORD=...
export RELEASE_KEY_ALIAS=...
export RELEASE_KEY_PASSWORD=...
export RELEASE_CERT_SHA256=...

# Google Play upload signing
export PHOSPHOR_SIGNING_PROFILE=play-upload
export PLAY_UPLOAD_STORE_FILE=...
export PLAY_UPLOAD_STORE_PASSWORD=...
export PLAY_UPLOAD_KEY_ALIAS=...
export PLAY_UPLOAD_KEY_PASSWORD=...
export PLAY_UPLOAD_CERT_SHA256=...
```

After explicit approval creates the exact `v2.0.0` tag on a clean tree, run:

```bash
scripts/ship-check.sh --json --only=release.bundle
```

The release gate verifies the clean mobile and sibling-engine commits, the Ben-controlled APK signer, the Play upload AAB signer, bundletool, production boundary, 16 KiB ZIP and ELF alignment, combined exact-source archive, `BUILD-MANIFEST.json`, and `SHA256SUMS`. Generated release assets land under `app/build/outputs/release-package/v2.0.0/`.

## Current release ledger

- The repository now has one debug/release Android product.
- Android 10 compatibility is implemented and lint-clean.
- Playback capture requests microphone permission before projection consent when required and asks Android for the full display on Android 14 and newer.
- PC remote streaming was removed from this line. Its code is kept at the tag `archive/remote-streaming-2026-11-13`.
- The app has no trial or purchase surface. The source stays here, and a built APK will be on GitHub.
- A current signed APK/AAB, device compatibility matrix, Play Console evidence, and final on-phone release installation are still pending.
