#!/usr/bin/env bash
set -euo pipefail

APK="${1:?Usage: verify-apk.sh path/to/app.apk}"
BT="$ANDROID_HOME/build-tools/35.0.0"
SUMMARY="${GITHUB_STEP_SUMMARY:-/dev/null}"

echo "## APK integrity" >> "$SUMMARY"
test -s "$APK"
unzip -tq "$APK"

"$BT/aapt" dump badging "$APK" > badging.txt
grep -F "package: name='com.epm.inviterextractor.v2'" badging.txt
grep -F "sdkVersion:'26'" badging.txt
grep -F "targetSdkVersion:'35'" badging.txt
grep -F "launchable-activity: name='com.epm.inviterextractor.MainActivity'" badging.txt

"$BT/aapt" dump xmltree "$APK" AndroidManifest.xml > manifest-tree.txt
grep -F "InviterAccessibilityService" manifest-tree.txt

"$BT/zipalign" -c -v 4 "$APK" > zipalign.txt
"$BT/apksigner" verify --verbose --print-certs "$APK" | tee sign.txt
grep -Fq "Verified using v2 scheme (APK Signature Scheme v2): true" sign.txt

unzip -l "$APK" > apk-contents.txt
awk '{print $4}' apk-contents.txt | grep -E '^lib/(arm64-v8a|x86_64)/' | cut -d/ -f2 | sort -u > abis.txt
grep -Fxq "arm64-v8a" abis.txt || { echo "Missing arm64-v8a native libraries"; exit 1; }
grep -Fxq "x86_64" abis.txt || { echo "Missing x86_64 native libraries required by emulator test"; exit 1; }

SIZE=$(stat -c %s "$APK")
[ "$SIZE" -gt 1000000 ] && [ "$SIZE" -lt 150000000 ]
SHA=$(sha256sum "$APK" | cut -d' ' -f1)

{
  echo "- Package and SDK metadata: OK"
  echo "- ZIP alignment and archive integrity: OK"
  echo "- Signature v2: OK"
  echo "- ABIs: $(tr '\n' ' ' < abis.txt)"
  echo "- Size: $SIZE bytes"
  echo "- SHA-256: $SHA"
} >> "$SUMMARY"
