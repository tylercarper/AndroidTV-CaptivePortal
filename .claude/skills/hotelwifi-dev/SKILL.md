---
name: hotelwifi-dev
description: >-
  Build, run, and test the HotelWifi Android TV app. Use when working on this repo's app code:
  toolchain versions, the dependency preflight, Gradle tasks, launching the API-36 TV emulator or
  adb-installing to a real Android TV, and the platform gotchas (bind-before-WebView, cleartext,
  AGP-9 built-in Kotlin). Read before scaffolding, building, or debugging the app module.
---

# HotelWifi — development

Read [`docs/SPEC.md`](../../../docs/SPEC.md) first; it is the source of truth for behavior and the
load-bearing platform constraints. This skill is the *how to build/run* companion.

## 0. Preflight — always run first
```bash
bash scripts/check-build-deps.sh
```
It verifies JDK ≥ 17, the Android SDK, `compileSdk`/build-tools, and the Gradle wrapper, and prints
exact `sdkmanager`/install commands for anything missing. It catches real gaps wherever it runs (an old
JDK, a missing SDK, absent build-tools). Fix what it reports before touching Gradle.

## 1. Target toolchain (pin to these; do not match a stale local install)
- AGP **9.3.0** → Gradle **9.5.0**, JDK **17+**, build-tools **36.0.0+**, `compileSdk 36` (37 available).
- Kotlin **2.3.x**, Kotlin DSL + version catalog (`gradle/libs.versions.toml`).
- `androidx.tv:tv-material:1.1.0` + Compose BOM **2026.06.01**. Standard Compose foundation (skip
  `tv-foundation`). **minSdk 30.**

## 2. Gradle tasks
```bash
./gradlew check                    # lint + unit tests
./gradlew assembleDebug            # debug APK → app/build/outputs/apk/debug/
./gradlew connectedDebugAndroidTest # instrumented UI tests (needs a booted emulator)
./gradlew assembleRelease          # needs signing config (roadmap item)
```
Validate every change live in the emulator and cover it with a functional test — see the
[`hotelwifi-run`](../hotelwifi-run/SKILL.md) skill.

## 3. Run it
**Emulator (API 36 is the TV ceiling — there is no API-37 TV image yet):**
The easy path is `scripts/run-emulator.sh` (build → boot → install → launch → screenshot); see the
[`hotelwifi-run`](../hotelwifi-run/SKILL.md) skill. Manual equivalent:
```bash
sdkmanager "system-images;android-36;android-tv;arm64-v8a"
avdmanager create avd -n hotelwifi_tv -k "system-images;android-36;android-tv;arm64-v8a" --device tv_1080p
emulator -avd hotelwifi_tv
./gradlew installDebug
```
> Device profile id is **`tv_1080p`** (not `tv`).
**Real Android TV (primary on-device path — TV has no browser to sideload with):**
```bash
adb connect <tv-ip>:5555
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell monkey -p com.hotelwifi -c android.intent.category.LEANBACK_LAUNCHER 1
```

## 4. Platform gotchas that bite (full detail in SPEC §3)
- **Bind before the WebView exists.** `bindProcessToNetwork(network)` → `webView.loadData("", "text/html", null)`
  → then load the portal URL. WebView reads network state once at init. **Always `bindProcessToNetwork(null)`
  on exit** or the process is stranded off-network.
- **The `NetworkRequest` must drop `NET_CAPABILITY_INTERNET` and `NET_CAPABILITY_VALIDATED`** and add
  `TRANSPORT_WIFI` — the portal network has neither capability, so a default request never matches it.
- **Cleartext only.** All probes and the initial load are `http://`; manifest needs
  `usesCleartextTraffic="true"`. HTTPS gives a cert error, not a login page.
- **Intent action string is the literal `"android.net.conn.CAPTIVE_PORTAL"`** — not the constant's name.
- **Injected JS may only manage focus/styling.** Synthetic key events from JS are untrusted and won't
  activate controls; real input is native (spatial nav or the virtual cursor's touch events).

## 5. AGP 9 / Kotlin
**Do NOT apply `org.jetbrains.kotlin.android` to the app module** — AGP 9 has built-in Kotlin, and the
`builtInKotlin=false` escape hatch is removed in AGP 10. Applying the plugin will fight the build.

## 6. CI parity
`.github/workflows/ci.yml` runs `check` + `assembleDebug` on `ubuntu-latest` (SDK preinstalled, no
`setup-android` step). If a build passes locally but fails CI, diff your SDK/build-tools versions
against what the preflight expects.
