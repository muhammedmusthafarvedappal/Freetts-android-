#!/bin/bash
# Builds the FreeTTS APK without Gradle.
#
# Needs: JDK 17, Android build-tools 34 (aapt2, d8, zipalign) and android.jar from platform 35.
# Point it at them with environment variables if they are not in the default places:
#
#   ANDROID_SDK=/path/to/sdk  ./build.sh
#   BT_DIR=/path/to/build-tools/34.0.0  PLATFORM_JAR=/path/to/android.jar  ./build.sh
#
# The output is unsigned and zip-aligned. Sign it yourself:
#   apksigner sign --ks mykey.jks --out FreeTTS.apk build/FreeTTS-1.0-unsigned-aligned.apk
set -e

HERE=$(cd "$(dirname "$0")" && pwd)
ANDROID_SDK=${ANDROID_SDK:-/opt/android-sdk}
BT=${BT_DIR:-$ANDROID_SDK/build-tools/34.0.0}
ANDROID_JAR=${PLATFORM_JAR:-$ANDROID_SDK/platforms/android-35/android.jar}
OUT=${OUT_DIR:-$HERE/build}

if [ -z "$JAVA_HOME" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
    for candidate in /usr/lib/jvm/java-17-openjdk-amd64 \
                     /Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home; do
        if [ -x "$candidate/bin/javac" ]; then
            JAVA_HOME=$candidate
            break
        fi
    done
fi
if [ -z "$JAVA_HOME" ] || [ ! -x "$JAVA_HOME/bin/javac" ]; then
    echo "Set JAVA_HOME to a JDK 17." >&2
    exit 1
fi
export JAVA_HOME
PATH=$JAVA_HOME/bin:$PATH
export PATH

for tool in aapt2 d8 zipalign; do
    if [ ! -x "$BT/$tool" ]; then
        echo "Missing $BT/$tool. Set BT_DIR to a build-tools 34 directory." >&2
        exit 1
    fi
done
if [ ! -f "$ANDROID_JAR" ]; then
    echo "Missing $ANDROID_JAR. Set PLATFORM_JAR to android.jar from platform 35." >&2
    exit 1
fi

rm -rf "$OUT"
mkdir -p "$OUT/apk" "$OUT/gen" "$OUT/classes" "$OUT/dex"

cd "$HERE"

echo "== aapt2 compile"
"$BT/aapt2" compile --dir res -o "$OUT/apk/res.zip"

echo "== aapt2 link"
# The compiled resources are a positional argument. With -R aapt2 treats them as an overlay and
# rejects every one of them with "does not override an existing resource".
"$BT/aapt2" link -o "$OUT/apk/base.apk" \
    -I "$ANDROID_JAR" \
    --manifest AndroidManifest.xml \
    "$OUT/apk/res.zip" \
    -A assets \
    --java "$OUT/gen" \
    --min-sdk-version 27 \
    --target-sdk-version 35 \
    --version-code 7 --version-name 1.0

echo "== javac"
find src "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
set +e
"$JAVA_HOME/bin/javac" -source 8 -target 8 -nowarn \
    -bootclasspath "$ANDROID_JAR" \
    -d "$OUT/classes" \
    @"$OUT/sources.txt" > "$OUT/javac.log" 2>&1
JAVAC_STATUS=$?
set -e
grep -v -e 'bootstrap class path' -e 'source value 8' -e 'target value 8' \
    -e 'To suppress warnings' -e '^Note:' "$OUT/javac.log" || true
if [ $JAVAC_STATUS -ne 0 ]; then
    echo "javac failed" >&2
    exit 1
fi

echo "== d8"
find "$OUT/classes" -name '*.class' > "$OUT/classes.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 27 --output "$OUT/dex" @"$OUT/classes.txt"

echo "== package"
cp "$OUT/apk/base.apk" "$OUT/apk/unsigned.apk"
(cd "$OUT/dex" && zip -q -X "$OUT/apk/unsigned.apk" classes.dex)

echo "== zipalign"
"$BT/zipalign" -f -p 4 "$OUT/apk/unsigned.apk" "$OUT/FreeTTS-1.0-unsigned-aligned.apk"

ls -l "$OUT/FreeTTS-1.0-unsigned-aligned.apk"
echo
echo "Unsigned. Sign with your own key:"
echo "  apksigner sign --ks mykey.jks --out FreeTTS.apk $OUT/FreeTTS-1.0-unsigned-aligned.apk"
