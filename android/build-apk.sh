#!/usr/bin/env bash
# FUR-B Browser (Android) - build the APK.
# No Gradle: aapt2 + javac + d8 + zipalign + apksigner directly,
# using the shared toolchain in ../../.android-toolchain
set -euo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
TOOLCHAIN="$PROJECT_DIR/../../.android-toolchain"
export JAVA_HOME="$TOOLCHAIN/jdk"
export ANDROID_HOME="$TOOLCHAIN/sdk"
PATH="$JAVA_HOME/bin:$PATH"

ANDROID_JAR="$ANDROID_HOME/platforms/android-34/android.jar"
BUILD_TOOLS="$ANDROID_HOME/build-tools/34.0.0"
BUILD_DIR="$PROJECT_DIR/build"
KEYSTORE="$PROJECT_DIR/debug.keystore"
APK_OUT="$PROJECT_DIR/../FUR-B.apk"

for tool in "$ANDROID_JAR" "$BUILD_TOOLS/aapt2" "$BUILD_TOOLS/d8" \
            "$BUILD_TOOLS/zipalign" "$BUILD_TOOLS/apksigner" "$JAVA_HOME/bin/javac"; do
  [ -e "$tool" ] || { echo "Missing toolchain file: $tool" >&2; exit 1; }
done

echo "==> Compiling resources"
rm -rf "$BUILD_DIR"
mkdir -p "$BUILD_DIR/classes" "$BUILD_DIR/dex"
"$BUILD_TOOLS/aapt2" compile --dir "$PROJECT_DIR/res" -o "$BUILD_DIR/res.zip"

echo "==> Linking APK (manifest + resources)"
"$BUILD_TOOLS/aapt2" link \
  -I "$ANDROID_JAR" \
  --manifest "$PROJECT_DIR/AndroidManifest.xml" \
  --min-sdk-version 24 \
  --target-sdk-version 34 \
  --version-code 9 \
  --version-name 1.7.0 \
  -o "$BUILD_DIR/unsigned.apk" \
  "$BUILD_DIR/res.zip"

echo "==> Compiling Java"
javac --release 8 -encoding UTF-8 -cp "$ANDROID_JAR" -d "$BUILD_DIR/classes" \
  "$PROJECT_DIR/src/com/furb/browser/MainActivity.java"

echo "==> Dexing"
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --min-api 24 \
  --output "$BUILD_DIR/dex" \
  "$BUILD_DIR/classes/com/furb/browser/"*.class

echo "==> Adding classes.dex"
(cd "$BUILD_DIR/dex" && zip -q "$BUILD_DIR/unsigned.apk" classes.dex)

echo "==> Aligning"
"$BUILD_TOOLS/zipalign" -f -p 4 "$BUILD_DIR/unsigned.apk" "$BUILD_DIR/aligned.apk"

if [ ! -f "$KEYSTORE" ]; then
  echo "==> Generating debug keystore"
  keytool -genkeypair -keystore "$KEYSTORE" -storepass android \
    -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=FUR-B Debug,O=FUR-B,C=BD" >/dev/null 2>&1
fi

echo "==> Signing (debug key)"
"$BUILD_TOOLS/apksigner" sign \
  --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
  --out "$APK_OUT" "$BUILD_DIR/aligned.apk"

echo "==> Verifying"
"$BUILD_TOOLS/apksigner" verify --verbose "$APK_OUT" > "$BUILD_DIR/verify.txt"
sed -n '1,5p' "$BUILD_DIR/verify.txt"
"$BUILD_TOOLS/aapt2" dump badging "$APK_OUT" > "$BUILD_DIR/badging.txt"
sed -n '1,8p' "$BUILD_DIR/badging.txt"
ls -lh "$APK_OUT"
echo "Done: $APK_OUT"
