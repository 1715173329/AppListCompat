#!/usr/bin/env bash
set -eu

cd "$(dirname "$0")/../tests/grant"

tools="${APPLISTCOMPAT_TOOLS:-$PWD/../../build/tools}"
out="$PWD/../../build/grant"
mkdir -p "$out/classes"

javac \
	--release 17 -cp "$tools/android.jar" \
	-d "$out/classes" Probe.java
"$tools/aapt2" link -I "$tools/android.jar" \
	--manifest AndroidManifest.xml -o "$out/base.apk"

cd "$out"
java -cp "$tools/d8.jar" com.android.tools.r8.D8 \
	--min-api 30 --lib "$tools/android.jar" \
	--output . classes/in/imouto/applistcompat/granttest/*.class
zip -q base.apk classes.dex

java --enable-native-access=ALL-UNNAMED -jar "$tools/apksigner.jar" sign \
	--ks "$out/../debug.p12" --ks-pass pass:android \
	--out test.apk base.apk
