#!/bin/bash
# Dumps what the built APK actually contains: the TTS service, the tts-engine resource,
# the SDK levels, the assets, the signature state and the alignment.
#
#   ./verify.sh [path/to/apk]
set -e

HERE=$(cd "$(dirname "$0")" && pwd)
APK=${1:-$HERE/build/FreeTTS-1.0-unsigned-aligned.apk}
ANDROID_SDK=${ANDROID_SDK:-/opt/android-sdk}
BT=${BT_DIR:-$ANDROID_SDK/build-tools/34.0.0}

if [ ! -f "$APK" ]; then
    echo "No APK at $APK" >&2
    exit 1
fi

echo "===== size"
stat -c '%n %s bytes' "$APK" 2>/dev/null || ls -l "$APK"

echo
echo "===== manifest: the text to speech service"
"$BT/aapt2" dump xmltree --file AndroidManifest.xml "$APK" \
    | sed -n '/E: service/,$p' \
    | grep -E 'E: |A: .*name|A: .*permission|A: .*exported'

echo
echo "===== the tts-engine meta-data resource"
"$BT/aapt2" dump xmltree --file res/xml/tts_engine.xml "$APK" \
    | grep -E 'tts-engine|settingsActivity'

echo
echo "===== sdk levels"
"$BT/aapt2" dump badging "$APK" | grep -E "sdkVersion|targetSdk|application-label"

echo
echo "===== signature state (0 META-INF entries means unsigned)"
unzip -l "$APK" | grep -c META-INF || true
"$BT/apksigner" verify "$APK" 2>&1 | head -2 || true

echo
echo "===== alignment"
"$BT/zipalign" -c 4 "$APK" && echo "zipalign OK"

echo
echo "===== dex"
unzip -l "$APK" | grep classes.dex

echo
echo "===== where the voice data lives"
unzip -l "$APK" | grep 'assets/freetts/' | awk '{printf "%10s  %s\n", $1, $4}'

echo
echo "===== permissions requested (none expected)"
"$BT/aapt2" dump badging "$APK" | grep -i "uses-permission" || echo "(none)"
