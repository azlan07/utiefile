#!/usr/bin/env bash
# Checks an APK before it is handed over: size, signature, version and permissions.
#   scripts/check-apk.sh app/build/outputs/apk/release/app-release.apk
set -euo pipefail
apk=${1:?which APK?}
limit=$((12 * 1024 * 1024)) # PRD §2
tools=$(ls -d "${ANDROID_HOME:?}"/build-tools/* | sort -V | tail -1)

size=$(stat -c %s "$apk" 2>/dev/null || stat -f %z "$apk")
echo "size:        $size of $limit bytes"
[ "$size" -le "$limit" ] || { echo "too big"; exit 1; }

"$tools/apksigner" verify --min-sdk-version 26 "$apk"
echo "signature:   $("$tools/apksigner" verify --print-certs "$apk" | sed -n 's/.*SHA-1 digest: //p' | head -1 | sed 's/../&:/g; s/:$//' | tr a-f A-F)"

"$tools/aapt2" dump badging "$apk" | sed -n "s/^package: name='\([^']*\)' versionCode='\([^']*\)' versionName='\([^']*\)'.*/package:     \1 \3 (\2)/p"
"$tools/aapt2" dump permissions "$apk" | sed -n "s/^uses-permission: name='\([^']*\)'.*/permission:  \1/p" | sort
files=$(unzip -l "$apk")
[[ $files == *assets/dexopt/baseline.prof* ]] || { echo "no baseline profile inside"; exit 1; }
echo "profile:     inside"
