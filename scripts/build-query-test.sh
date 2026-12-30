#!/usr/bin/env bash
set -eu

cd "$(dirname "$0")/../tests/app"

tools="${APPLISTCOMPAT_TOOLS:-$PWD/../../build/tools}"
out="$PWD/../../build/querytest"
mkdir -p "$out/classes"

{
	echo 'package in.imouto.applistcompat.querytest;'
	cat ../../src/PackageQuery.java
} > "$out/PackageQuery.java"

javac \
	--release 17 -cp "$tools/android.jar" \
	-d "$out/classes" "$out/PackageQuery.java" Probe.java
"$tools/aapt2" link -I "$tools/android.jar" \
	--manifest AndroidManifest.xml -o "$out/base.apk"

cd "$out"
java -cp "$tools/d8.jar" com.android.tools.r8.D8 \
	--min-api 30 --lib "$tools/android.jar" \
	--output . classes/in/imouto/applistcompat/querytest/*.class
zip -q base.apk classes.dex

if [ ! -f test.p12 ]; then
	keytool -genkeypair -keystore test.p12 \
		-storepass android -alias test -keyalg RSA -dname CN=Test
fi

java --enable-native-access=ALL-UNNAMED -jar "$tools/apksigner.jar" sign \
	--ks test.p12 --ks-pass pass:android \
	--out test.apk base.apk
