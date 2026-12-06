#!/usr/bin/env bash
# Build the Image and Video Generator APK from an exported single-file HTML page.
# Usage: ./build.sh <path-to-exported-html> <output-apk-path>
# Example (final build, once the redesigned page is exported):
#   ./build.sh ~/workspace/your_files/image-and-video-generator/image-and-video-generator.html \
#              ~/workspace/your_files/image-and-video-generator/ImageVideoGenerator.apk
set -euo pipefail

HTML="${1:?Usage: build.sh <path-to-exported-html> <output-apk-path>}"
OUT="${2:?Usage: build.sh <path-to-exported-html> <output-apk-path>}"

ROOT="$HOME/workspace/image-video-generator-apk"
SDK="$ROOT/tools/sdk"
BT="$SDK/build-tools/34.0.0"
ANDROID_JAR="$SDK/platforms/android-34/android.jar"
PROJECT="$ROOT/project"
WORK="$ROOT/build/work"
KS="$ROOT/debug.keystore"

[ -f "$HTML" ] || { echo "HTML file not found: $HTML" >&2; exit 1; }
[ -f "$ANDROID_JAR" ] || { echo "android.jar not found: $ANDROID_JAR" >&2; exit 1; }

if [ ! -f "$KS" ]; then
  keytool -genkeypair -keystore "$KS" -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass android -keypass android \
    -dname "CN=Android Debug,O=Android,C=US"
fi

rm -rf "$WORK"
mkdir -p "$WORK/classes" "$WORK/gen" "$WORK/dex" "$PROJECT/assets" "$(dirname "$OUT")"

# The page is packaged unchanged as assets/index.html. The download bridge is
# injected at runtime by MainActivity, so the exported HTML is not modified.
cp "$HTML" "$PROJECT/assets/index.html"

"$BT/aapt2" compile --dir "$PROJECT/res" -o "$WORK/res.zip"
"$BT/aapt2" link -o "$WORK/base.apk" -I "$ANDROID_JAR" \
  --manifest "$PROJECT/AndroidManifest.xml" \
  -A "$PROJECT/assets" --java "$WORK/gen" "$WORK/res.zip"

find "$PROJECT/src" "$WORK/gen" -name '*.java' > "$WORK/sources.txt"
javac -source 8 -target 8 -bootclasspath "$ANDROID_JAR" \
  -d "$WORK/classes" @"$WORK/sources.txt"

find "$WORK/classes" -name '*.class' > "$WORK/classes.txt"
"$BT/d8" --lib "$ANDROID_JAR" --min-api 24 --output "$WORK/dex" $(cat "$WORK/classes.txt")

cp "$WORK/base.apk" "$WORK/unsigned.apk"
(cd "$WORK/dex" && zip -q ../unsigned.apk classes.dex)

"$BT/zipalign" -f 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android \
  --out "$OUT" "$WORK/aligned.apk"

echo "=== apksigner verify ==="
"$BT/apksigner" verify --verbose "$OUT"
echo "=== badging ==="
"$BT/aapt2" dump badging "$OUT" | head -20
echo "=== assets/index.html check ==="
echo "source html sha256: $(sha256sum "$HTML" | cut -d' ' -f1)"
echo "apk asset  sha256: $(unzip -p "$OUT" assets/index.html | sha256sum | cut -d' ' -f1)"
echo "=== output ==="
ls -lh "$OUT"
sha256sum "$OUT"
