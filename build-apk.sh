#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
: "${ANDROID_SDK_ROOT:?Set ANDROID_SDK_ROOT to the Android SDK}"
sdk="$ANDROID_SDK_ROOT"
tools="$sdk/build-tools/${ANDROID_BUILD_TOOLS:-35.0.0}"
api="$sdk/platforms/android-35/android.jar"
edition=lite
manifest="$root/AndroidManifest.xml"
name=SkyIndex-Lite.apk
if [[ "${1:-}" == --plus ]]; then
    shift
    edition=plus
    manifest="$root/plus/AndroidManifest.xml"
    name=SkyIndex-Plus.apk
fi
out="${1:-$name}"
out="$(cd "$(dirname "$out")" && pwd)/$(basename "$out")"
temp="$(mktemp -d)"
trap 'rm -rf "$temp"' EXIT
mkdir "$temp/classes" "$temp/dex" "$temp/generated"

"$tools/aapt2" compile --dir "$root/res" -o "$temp/resources.zip"
resources=("$temp/resources.zip")
rules=(--pg-conf "$root/r8-rules.pro")
if [[ "$edition" == plus ]]; then
    "$tools/aapt2" compile --dir "$root/plus/res" -o "$temp/plus.zip"
    resources+=("$temp/plus.zip")
    rules+=(--pg-conf "$root/plus/r8-rules.pro")
fi
"$tools/aapt2" link -I "$api" --manifest "$manifest" --java "$temp/generated" \
    --custom-package com.skyindex.weather "${resources[@]}" -o "$temp/unsigned.apk"

if command -v javac >/dev/null 2>&1; then
    compiler=(javac)
else
    compiler=(java -m jdk.compiler/com.sun.tools.javac.Main)
fi
"${compiler[@]}" -encoding UTF-8 -source 8 -target 8 -Xlint:-options \
    -classpath "$api" -d "$temp/classes" "$root"/src/com/skyindex/weather/*.java \
    "$root/editions/$edition"/com/skyindex/weather/*.java \
    "$temp/generated/com/skyindex/weather/R.java"
(cd "$temp/classes" && zip -q -X -r "$temp/classes.jar" .)
java -cp "$tools/lib/d8.jar" com.android.tools.r8.R8 --release --min-api 24 --lib "$api" \
    "${rules[@]}" --output "$temp/dex" "$temp/classes.jar"
(cd "$temp/dex" && zip -q -X -9 "$temp/unsigned.apk" classes.dex)
"$tools/zipalign" -f 4 "$temp/unsigned.apk" "$temp/aligned.apk"

key="${ANDROID_DEBUG_KEYSTORE:-$HOME/.android/debug.keystore}"
if [[ ! -f "$key" ]]; then
    mkdir -p "$(dirname "$key")"
    keytool -genkeypair -keystore "$key" -alias androiddebugkey -storepass android \
        -keypass android -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US" >/dev/null
fi
"$tools/apksigner" sign --v1-signing-enabled false --v4-signing-enabled false \
    --ks "$key" --ks-key-alias androiddebugkey --ks-pass pass:android --key-pass pass:android \
    --out "$out" "$temp/aligned.apk"
"$tools/apksigner" verify "$out"
wc -c "$out"
