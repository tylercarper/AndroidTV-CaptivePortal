#!/usr/bin/env bash
# check-build-deps.sh — HotelWifi build dependency preflight.
# Verifies the toolchain needed to build the Android TV app and prints exact fix commands for gaps.
# Safe to run anywhere; read-only. Exit 0 = ready, exit 1 = something missing.

set -uo pipefail

# --- required versions (keep in sync with docs/SPEC.md §8 and the hotelwifi-dev skill) ---
MIN_JDK_MAJOR=17
WANT_COMPILE_SDK=36
WANT_BUILDTOOLS_MAJOR=36
WANT_TV_SYSIMG="system-images;android-36;android-tv;arm64-v8a"

red()   { printf '\033[31m%s\033[0m\n' "$*"; }
green() { printf '\033[32m%s\033[0m\n' "$*"; }
yellow(){ printf '\033[33m%s\033[0m\n' "$*"; }
ok=1
fail() { ok=0; red "  ✗ $1"; [ -n "${2:-}" ] && printf '    fix: %s\n' "$2"; }
pass() { green "  ✓ $1"; }

echo "HotelWifi build preflight"
echo "========================="

# --- JDK ---
echo "JDK (need >= ${MIN_JDK_MAJOR}):"
if command -v java >/dev/null 2>&1; then
  # java -version prints to stderr; the JVM may also emit a "Picked up JAVA_TOOL_OPTIONS" banner there,
  # so match the line that actually carries the version token e.g. "21.0.10" or "1.8.0_xxx".
  ver=$(java -version 2>&1 | grep -E 'version "[0-9]' | head -1 | sed -E 's/.*version "([0-9._]+)".*/\1/')
  major=${ver%%.*}
  [ "$major" = "1" ] && major=$(echo "$ver" | cut -d. -f2)  # handle 1.8-style
  if [ "${major:-0}" -ge "$MIN_JDK_MAJOR" ] 2>/dev/null; then
    pass "java $ver (major $major)"
  else
    fail "java $ver is too old (major $major < $MIN_JDK_MAJOR)" \
      "install a JDK >= $MIN_JDK_MAJOR and point JAVA_HOME at it (e.g. \`jenv global 17\` if you use jenv, or apt/brew install openjdk-17)"
  fi
else
  fail "java not found" "install a JDK >= $MIN_JDK_MAJOR (e.g. apt-get install openjdk-17-jdk)"
fi

# --- Android SDK root ---
echo "Android SDK:"
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [ -z "$SDK" ]; then
  # common fallbacks
  for d in "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" /opt/android-sdk /usr/lib/android-sdk; do
    [ -d "$d" ] && SDK="$d" && break
  done
fi
if [ -n "$SDK" ] && [ -d "$SDK" ]; then
  pass "SDK at $SDK"
else
  fail "Android SDK not found (ANDROID_HOME / ANDROID_SDK_ROOT unset, no default dir)" \
    "install the commandline tools and set ANDROID_HOME; see https://developer.android.com/tools/sdkmanager"
fi

# helper to locate sdkmanager
SDKMGR=""
if command -v sdkmanager >/dev/null 2>&1; then
  SDKMGR="sdkmanager"
elif [ -n "$SDK" ] && [ -x "$SDK/cmdline-tools/latest/bin/sdkmanager" ]; then
  SDKMGR="$SDK/cmdline-tools/latest/bin/sdkmanager"
fi

# --- platform + build-tools + TV image (only checkable if we have sdkmanager) ---
echo "SDK components:"
if [ -n "$SDKMGR" ]; then
  installed=$("$SDKMGR" --list_installed 2>/dev/null || "$SDKMGR" --list 2>/dev/null | sed -n '/Installed packages/,/Available/p')
  echo "$installed" | grep -q "platforms;android-${WANT_COMPILE_SDK}" \
    && pass "platform android-${WANT_COMPILE_SDK}" \
    || fail "platform android-${WANT_COMPILE_SDK} missing" "$SDKMGR \"platforms;android-${WANT_COMPILE_SDK}\""
  echo "$installed" | grep -qE "build-tools;${WANT_BUILDTOOLS_MAJOR}\." \
    && pass "build-tools ${WANT_BUILDTOOLS_MAJOR}.x" \
    || fail "build-tools ${WANT_BUILDTOOLS_MAJOR}.x missing" "$SDKMGR \"build-tools;${WANT_BUILDTOOLS_MAJOR}.0.0\""
  echo "$installed" | grep -q "$WANT_TV_SYSIMG" \
    && pass "TV emulator image (android-36)" \
    || yellow "  • TV system image not installed (only needed to run the emulator): $SDKMGR \"$WANT_TV_SYSIMG\""
else
  yellow "  • sdkmanager not found — cannot verify platform/build-tools. Install cmdline-tools first."
  ok=0
fi

# --- Gradle wrapper ---
echo "Gradle wrapper:"
if [ -f "./gradlew" ] && [ -f "./gradle/wrapper/gradle-wrapper.properties" ]; then
  gv=$(sed -nE 's/.*gradle-([0-9.]+)-.*\.zip/\1/p' ./gradle/wrapper/gradle-wrapper.properties)
  pass "gradlew present (wrapper Gradle ${gv:-unknown})"
else
  yellow "  • no Gradle wrapper yet — expected until the app skeleton lands (roadmap issue #1)."
fi

echo "========================="
if [ "$ok" -eq 1 ]; then
  green "All required build dependencies satisfied."
  exit 0
else
  red "Some dependencies are missing — see fixes above."
  exit 1
fi
