# Contributing to HotelWifi

HotelWifi is a personal Android TV app for defeating hotel captive portals. Start with
[`docs/SPEC.md`](docs/SPEC.md) (what & why) and [`docs/ROADMAP.md`](docs/ROADMAP.md) (the backlog).

## Before you build

Run the dependency preflight:

```bash
bash scripts/check-build-deps.sh
```

It checks JDK ≥ 17, the Android SDK, `compileSdk 36` / build-tools 36.x, and the Gradle wrapper, and
prints the exact `sdkmanager`/install command for anything missing. Fix what it reports first.

Target toolchain (see [SPEC §8](docs/SPEC.md#8-toolchain-the-apps-target--not-necessarily-what-a-given-machine-has)):
AGP 9.3.0 · Gradle 9.5.0 · JDK 17+ · Kotlin 2.3.x · `compileSdk 36` · `minSdk 30` ·
`androidx.tv:tv-material:1.1.0` · Compose BOM 2026.06.01.

## Workflow

- **Never commit or push to `main`.** Branch → commit → PR for everything, including docs.
- Branches: `feat/…`, `fix/…`, `chore/…`, `docs/…`.
- End commit bodies with `Co-Authored-By: Claude <noreply@anthropic.com>`.
- File **high-level, what-not-how** issues for feature-sized work; link each to its `docs/SPEC.md`
  section. Issues are the durable backlog, not session logs.

The full discipline (including how to open PRs/issues via the GitHub API when `gh` isn't installed)
lives in the `hotelwifi-workflow` skill under `.claude/skills/`. Build/run/debug details live in the
`hotelwifi-dev` skill.

## Building & running (quick reference)

```bash
./gradlew check           # lint + unit tests
./gradlew assembleDebug   # debug APK
adb install -r app/build/outputs/apk/debug/app-debug.apk   # sideload to a real Android TV
```

The Gradle/Compose app module does not exist yet — it lands via roadmap issue #1. Until then the build
tasks are expected to no-op.
