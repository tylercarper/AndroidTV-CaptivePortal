#!/usr/bin/env bash
# run-emulator.sh — build HotelWifi, boot the Android TV emulator, install, launch, screenshot.
#
# The local validation loop (see the hotelwifi-run skill): every change should be seen running in
# the emulator. Idempotent — reuses an already-booted emulator and an existing AVD.
#
# Usage:
#   scripts/run-emulator.sh                 # build debug, install, launch launcher entry, screenshot
#   scripts/run-emulator.sh --portal URL    # also launch the captive-portal intent path with URL
#   scripts/run-emulator.sh --no-build      # skip the Gradle build (use the existing APK)
#   scripts/run-emulator.sh --headless      # boot the emulator with -no-window (CI/remote)
#
# Env:
#   ANDROID_HOME / ANDROID_SDK_ROOT   Android SDK (auto-detected if unset)
#   JAVA_HOME                          JDK >= 17 (see scripts/check-build-deps.sh)

set -uo pipefail

# --- config (keep in sync with docs/SPEC.md §8 and the hotelwifi-dev skill) ---
AVD_NAME="hotelwifi_tv"
SYS_IMAGE="system-images;android-36;android-tv;arm64-v8a"
DEVICE_PROFILE="tv_1080p"
APP_ID="com.hotelwifi"
ACTIVITY="${APP_ID}/.MainActivity"
APK="app/build/outputs/apk/debug/app-debug.apk"
SHOT_DIR="build/screenshots"

BUILD=1
HEADLESS=0
PORTAL_URL=""
while [ $# -gt 0 ]; do
  case "$1" in
    --no-build) BUILD=0 ;;
    --headless) HEADLESS=1 ;;
    --portal) PORTAL_URL="${2:-}"; shift ;;
    *) echo "unknown arg: $1"; exit 2 ;;
  esac
  shift
done

red()   { printf '\033[31m%s\033[0m\n' "$*"; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
info()  { printf '\033[36m» %s\033[0m\n' "$*"; }
die()   { red "✗ $*"; exit 1; }

# --- locate SDK + tools ---
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ]; then
  for d in "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" "$HOME/src/sdk/android" /opt/android-sdk; do
    [ -d "$d" ] && SDK="$d" && break
  done
fi
[ -n "$SDK" ] && [ -d "$SDK" ] || die "Android SDK not found; set ANDROID_HOME (see scripts/check-build-deps.sh)"
export ANDROID_HOME="$SDK"

ADB="$SDK/platform-tools/adb"; command -v adb >/dev/null 2>&1 && ADB="adb"
EMULATOR="$SDK/emulator/emulator"
SDKMGR="$SDK/cmdline-tools/latest/bin/sdkmanager"
AVDMGR="$SDK/cmdline-tools/latest/bin/avdmanager"

# --- build ---
if [ "$BUILD" -eq 1 ]; then
  info "Building debug APK…"
  ./gradlew assembleDebug || die "build failed"
fi
[ -f "$APK" ] || die "APK not found at $APK (run without --no-build)"

# --- ensure TV system image ---
if [ ! -d "$SDK/system-images/android-36/android-tv/arm64-v8a" ]; then
  info "Installing TV system image ($SYS_IMAGE)…"
  yes | "$SDKMGR" --licenses >/dev/null 2>&1
  "$SDKMGR" "$SYS_IMAGE" || die "failed to install system image"
fi

# --- ensure AVD ---
if ! "$EMULATOR" -list-avds 2>/dev/null | grep -qx "$AVD_NAME"; then
  info "Creating AVD ${AVD_NAME}…"
  echo "no" | "$AVDMGR" create avd -n "$AVD_NAME" -k "$SYS_IMAGE" --device "$DEVICE_PROFILE" \
    || die "failed to create AVD"
fi

# --- boot emulator if not already running ---
if ! "$ADB" devices | grep -q "emulator-.*device"; then
  info "Booting emulator ${AVD_NAME}…"
  WIN=""; [ "$HEADLESS" -eq 1 ] && WIN="-no-window"
  nohup "$EMULATOR" -avd "$AVD_NAME" -no-snapshot-load -gpu swiftshader_indirect -no-boot-anim $WIN \
    >build/emulator.log 2>&1 &
  info "waiting for device…"
  "$ADB" wait-for-device
  info "waiting for boot to complete…"
  until [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do sleep 3; done
  green "✓ emulator booted"
else
  info "Reusing already-booted emulator"
fi

# --- install + launch ---
info "Installing APK…"
"$ADB" install -r "$APK" >/dev/null || die "install failed"

mkdir -p "$SHOT_DIR"
if [ -n "$PORTAL_URL" ]; then
  info "Launching captive-portal intent path (URL: $PORTAL_URL)…"
  "$ADB" shell am start -a android.net.conn.CAPTIVE_PORTAL -n "$ACTIVITY" \
    --es android.net.extra.CAPTIVE_PORTAL_URL "$PORTAL_URL" >/dev/null
  SHOT="$SHOT_DIR/hotelwifi-portal-intent.png"
else
  info "Launching launcher entry…"
  "$ADB" shell am start -n "$ACTIVITY" >/dev/null
  SHOT="$SHOT_DIR/hotelwifi-home.png"
fi

sleep 4
RESUMED=$("$ADB" shell dumpsys activity activities 2>/dev/null | grep -m1 topResumedActivity || true)
echo "$RESUMED" | grep -q "$APP_ID" \
  && green "✓ $APP_ID is the resumed activity" \
  || red "⚠ $APP_ID is not resumed — check build/emulator.log ($RESUMED)"

"$ADB" exec-out screencap -p > "$SHOT" 2>/dev/null && green "✓ screenshot → $SHOT"
echo
green "Done. The emulator window is live; iterate with: scripts/run-emulator.sh --no-build"
