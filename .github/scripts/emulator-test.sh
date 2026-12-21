#!/usr/bin/env bash
set -uo pipefail

APK="${1:?Usage: emulator-test.sh path/to/app.apk}"
PKG="com.epm.inviterextractor.v2"
ACT="com.epm.inviterextractor.MainActivity"
SVC="com.epm.inviterextractor.InviterAccessibilityService"
SUMMARY="${GITHUB_STEP_SUMMARY:-/dev/null}"

fail() {
  echo "FAIL: $1"
  echo "- FAIL: $1" >> "$SUMMARY"
  adb logcat -d | tail -n 200
  exit 1
}

adb logcat -c
OUT=$(adb install -r "$APK" 2>&1)
echo "$OUT"
echo "$OUT" | grep -q "Success" || fail "APK install failed: $OUT"
echo "- Emulator install (API 33): OK" >> "$SUMMARY"

adb shell dumpsys package "$PKG" > package-dump.txt
grep -Fq "$SVC" package-dump.txt || fail "Accessibility service missing from installed package"
adb shell cmd package query-services -a android.accessibilityservice.AccessibilityService > queried-services.txt 2>&1
grep -Fq "$SVC" queried-services.txt || fail "Accessibility service is not resolvable"
echo "- Accessibility service registered: OK" >> "$SUMMARY"

adb shell am start -W -n "$PKG/$ACT" | tee start.txt
grep -q "Status: ok" start.txt || fail "Activity launch failed"
sleep 5
adb shell pidof "$PKG" > /dev/null || fail "App process stopped after launch"
if adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime.*Process: $PKG"; then
  fail "App crash detected in logcat"
fi

adb exec-out screencap -p > launch.png
adb logcat -d > logcat.txt
echo "- App launch and 5-second stability: OK" >> "$SUMMARY"
