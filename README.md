# phosphor-mobil3-dev

The workbench for Phosphor on Android: a CRT oscilloscope in your pocket that draws whatever the phone is playing as one moving line of light.

**Want the app?** Get the APK from [phosphor-mobil3](https://github.com/RamenFast/phosphor-mobil3/releases/latest). This repo is where it is built, with the plans and the full history.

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

## Branches

- `master` is the current build, and `play-store` is the same line under its working name.
- `archive/gpt-line-2026-09` is an earlier 2.0 attempt, kept and not continued. The tag `v2.0.0` belongs to it and was never released, which is why this line starts at 2.1.0.

## Build

The beam engine comes from a checkout of desktop [phosphor](https://github.com/RamenFast/phosphor) beside this one, at the commit named here.

```bash
git clone https://github.com/RamenFast/phosphor.git
git -C phosphor checkout 7729990
git clone https://github.com/RamenFast/phosphor-mobil3-dev.git phosphor-mobil3
cd phosphor-mobil3
scripts/bootstrap-android.sh     # JDK, SDK, NDK and Rust target, all inside .toolchain/
source scripts/env.sh
./gradlew :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
```

The debug app is `dev.phosphor.mobil3.debug` and installs beside the released one. `dev/pm3` installs, runs and reads diagnostics from a phone; `dev/pm3 schema` lists it all.

## Check

```bash
scripts/ship-check.sh
```

It runs the tests, the lint and the privacy checks. Its signing, provenance and bundle gates stay red without the release keys and tag.

## Release

1. Set `appVersion` in `app/build.gradle.kts`, commit, and tag that commit `v<version>`.
2. Put the `RELEASE_*` signing inputs in `local.properties` or the environment. They never go in the repo.
3. `./gradlew :app:assembleRelease`. It refuses to build from a dirty tree, a missing tag or the wrong key.
4. `scripts/publish-public.sh stage` copies the app's source to a checkout of the public repo; `push` publishes it.

## Where things are

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): how the app is put together
- [docs/plans/TODO.md](docs/plans/TODO.md): what is left
- [PRIVACY.md](PRIVACY.md): no account, no ads, no tracking, no network permission

GPL-3.0-or-later.
