---
name: hotelwifi-run
description: >-
  Build, run, and validate HotelWifi in the Android TV emulator, and write/run functional (instrumented
  UI) tests. Use after making any app change to see it running and confirm it works — the project's rule
  is that every change is validated live in the emulator and covered by a functional test. Covers
  scripts/run-emulator.sh, connectedDebugAndroidTest, screenshots, and the emulator gotchas.
---

# HotelWifi — run & validate in the emulator

Read [`docs/SPEC.md`](../../../docs/SPEC.md) for behavior and [`hotelwifi-dev`](../hotelwifi-dev/SKILL.md)
for the toolchain. This skill is the **local validation loop**.

## The loop (do this for every app change)
1. **Run it in the emulator** and look at it:
   ```bash
   scripts/run-emulator.sh                    # build → boot AVD → install → launch → screenshot
   ```
2. **Add/adjust a functional test** that pins the new behavior (see below).
3. **Run the functional tests** on the emulator:
   ```bash
   ./gradlew connectedDebugAndroidTest
   ```
4. Only then commit. A change without a screenshot look *and* a passing functional test isn't done.

## scripts/run-emulator.sh
Idempotent. Installs the TV system image and creates the `hotelwifi_tv` AVD on first run; reuses an
already-booted emulator afterward.
```bash
scripts/run-emulator.sh                     # launcher entry, build + install + screenshot
scripts/run-emulator.sh --portal http://marriottwifi.com   # captive-portal intent path
scripts/run-emulator.sh --no-build          # skip Gradle, reuse existing APK (fast iterate)
scripts/run-emulator.sh --headless          # boot with -no-window (remote/CI-ish)
```
Screenshots land in `build/screenshots/` (gitignored). To show the user a screenshot, surface that PNG.

## Functional (instrumented) UI tests
- Live in `app/src/androidTest/java/com/hotelwifi/`. They run **on the emulator** via
  `connectedDebugAndroidTest` (a device/emulator must be booted — run `scripts/run-emulator.sh` first,
  or just boot the AVD).
- Use Compose UI test (`createComposeRule` from `androidx.compose.ui.test.junit4.v2` — the v2 rule; the
  v1 one is deprecated). Prefer `HotelWifiTheme { HomeScreen(...) }` in `setContent` so a test targets the
  composable contract directly rather than depending on how `MainActivity` was launched.
- Find nodes by visible text (`onNodeWithText`) for now; add `Modifier.testTag` when text is ambiguous.
- Pattern to copy: `HomeScreenTest.kt` covers both the launcher entry and the portal-intent path.

## Emulator gotchas
- **Device profile id is `tv_1080p`** (not `tv`). `avdmanager create avd … --device tv_1080p`.
- **API 36 is the TV ceiling** — no API-37 TV image exists. System image: `system-images;android-36;android-tv;arm64-v8a`.
- The `emulator` binary runs in the foreground; the script backgrounds it (`nohup … &`) and logs to
  `build/emulator.log`. To wait for boot: `adb wait-for-device` then poll `getprop sys.boot_completed`.
- `adb shell monkey -p … LEANBACK_LAUNCHER` is flaky; launch explicitly with
  `adb shell am start -n com.hotelwifi/.MainActivity`.
- Simulate the sign-in prompt path:
  `adb shell am start -a android.net.conn.CAPTIVE_PORTAL -n com.hotelwifi/.MainActivity --es android.net.extra.CAPTIVE_PORTAL_URL <url>`.
- Real captive-portal behavior (`bindProcessToNetwork`, probing, the WebView) **cannot** be exercised on
  a stock emulator — validate that on a real hotel network or a purpose-built test AP.

## CI
Emulator/instrumented tests are **local-only** for now (they need a booted emulator; hosted-runner
emulators are slow/flaky). CI runs lint + unit + `assembleDebug`. Adding emulator-in-CI is its own
roadmap item.
