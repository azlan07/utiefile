#!/usr/bin/env bash
# Writes app/src/main/baseline-prof.txt from what utiefile really runs while it is opened and used.
#   1. ./gradlew :app:assemblePreview -Pprofile        (the real names, not those of R8)
#   2. install it on an emulator without Google Play (adb root must work) and give it access to files
#   3. adb root; open utiefile, go through the screens
#   4. scripts/baseline-profile.sh
# What comes from libraries with a profile of their own (Compose and others) is left out: the build adds that by itself.
set -euo pipefail
package=id.rak.app.debug
adb=${ANDROID_HOME:?}/platform-tools/adb
to=$(dirname "$0")/../app/src/main/baseline-prof.txt

$adb shell "kill -s USR1 \$(pidof $package)" # ART writes down what it saw
sleep 10
apk=$($adb shell pm path "$package" | tr -d '\r' | sed 's/^package://' | head -1)
$adb shell "profman --dump-classes-and-methods --profile-file=/data/misc/profiles/cur/0/$package/primary.prof --apk=$apk --dex-location=$apk" | tr -d '\r' |
    grep -E '^[HSP]*L(id/rak/app|coil3|okio|kotlinx/coroutines|androidx/(datastore|room|sqlite|media3|navigation|lifecycle|collection))/' |
    grep -vE 'Preview|\$\$ExternalSynthetic' |
    # Android compiles only what is marked H. All of utiefile that ran is worth it; of libraries what ran at the start or often.
    sed -E 's/^PLid\/rak/HPLid\/rak/; s/^S/HS/; /^PL/d' | LC_ALL=C sort -u > "$to"
wc -l "$to"
