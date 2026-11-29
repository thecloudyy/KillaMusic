#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ANDROID_HOME:?Set ANDROID_HOME to an Android SDK with platform 37 and build-tools 36.0.0}"
: "${JAVA_HOME:?Set JAVA_HOME to JDK 21 or newer}"
export PATH="$JAVA_HOME/bin:$PATH"
bash ./gradlew --no-daemon :app:assembleRelease :app:lintRelease
: "${KILLA_KEYSTORE:?Set the release keystore path}"
: "${KILLA_KEY_ALIAS:?Set the key alias}"
: "${KILLA_STORE_PASSWORD:?Set the keystore password}"
export KILLA_KEY_PASSWORD="${KILLA_KEY_PASSWORD:-$KILLA_STORE_PASSWORD}"
mkdir -p releases
output=releases/KillaMusic-1.1.0-android.apk
"$ANDROID_HOME/build-tools/36.0.0/zipalign" -f -p 4 app/build/outputs/apk/release/app-release-unsigned.apk "$output.aligned"
"$ANDROID_HOME/build-tools/36.0.0/apksigner" sign --ks "$KILLA_KEYSTORE" --ks-key-alias "$KILLA_KEY_ALIAS" --ks-pass env:KILLA_STORE_PASSWORD --key-pass env:KILLA_KEY_PASSWORD --out "$output" "$output.aligned"
rm "$output.aligned"
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose --print-certs "$output"
ls -lh "$output"
