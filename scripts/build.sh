#!/usr/bin/env bash
set -eu

cd "$(dirname "$0")/.."
root="$PWD"

case "$*" in
	""|--release|--unsigned) ;;
	*) echo "Usage: $0 [--release|--unsigned]" >&2; exit 2 ;;
esac

version=$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
if [[ ! $version =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
	echo "Expected a three-part android:versionName" >&2
	exit 1
fi

name="AppListCompat-v$version"
if [[ ${GITHUB_REF_TYPE:-} == tag ]]; then
	if [[ $GITHUB_REF_NAME != "v$version" ]]; then
		echo "Release tag $GITHUB_REF_NAME does not match versionName $version" >&2
		exit 1
	fi
elif [[ ${1:-} != --release ]]; then
	revision=$(git rev-parse --short=7 HEAD 2>/dev/null || echo local)
	name+="-$revision"
fi

tools="${APPLISTCOMPAT_TOOLS:-$PWD/build/tools}"
out="$PWD/build"
mkdir -p "$out"
work=$(mktemp -d "${TMPDIR:-/tmp}/applistcompat.XXXXXXXX")
trap 'rm -rf "$work"' EXIT

{
	echo 'package in.imouto.applistcompat;'
	cat src/PackageQuery.java
} > "$work/PackageQuery.java"

classpath="$tools/android.jar:$tools/libxposed.jar"
classpath+=":$tools/sui/aidl.jar:$tools/sui/api.jar:$tools/sui/shared.jar"
classpath+=":$tools/sui/annotation.jar"
javac \
	--release 17 -cp "$classpath" \
	-d "$work/classes" "$work/PackageQuery.java" \
	src/AppOps.java src/Module.java src/Names.java src/RootPackages.java \
	src/Storage.java src/SuiPackages.java src/SuiWorker.java

mapfile -t entries < META-INF/xposed/java_init.list
if (( ${#entries[@]} == 0 )); then
	echo "No Xposed entry points declared" >&2
	exit 1
fi
for entry in "${entries[@]}"; do
	if [[ ! -f "$work/classes/${entry//.//}.class" ]]; then
		echo "Missing Xposed entry class: $entry" >&2
		exit 1
	fi
done

"$tools/aapt2" compile --dir res -o "$work/res.zip"
"$tools/aapt2" link -I "$tools/android.jar" \
	--manifest AndroidManifest.xml -o "$work/base.apk" "$work/res.zip"

cd "$work"
java -cp "$tools/d8.jar" com.android.tools.r8.D8 \
	--min-api 30 --lib "$tools/android.jar" \
	--classpath "$tools/libxposed.jar" --output . classes/in/imouto/applistcompat/*.class \
	"$tools"/sui/{aidl,api,shared}.jar
zip -q base.apk classes.dex
(cd "$root" && zip -q "$work/base.apk" META-INF/xposed/{java_init.list,module.prop,scope.list})

if [[ ${1:-} == --unsigned ]]; then
	mv base.apk "$out/unsigned.apk"
	if [[ -n ${GITHUB_ENV:-} ]]; then
		echo "APK_NAME=$name" >> "$GITHUB_ENV"
	fi
	exit 0
fi

if [[ ${1:-} == --release ]]; then
	cd "$root"
	./scripts/signing.sh sign "$work/base.apk" "$out/$name.apk"
	exit 0
fi

if [ ! -f "$out/debug.p12" ]; then
	keytool -genkeypair -keystore "$out/debug.p12" \
		-storepass android -alias debug -keyalg RSA -dname CN=Debug
fi

java --enable-native-access=ALL-UNNAMED -jar "$tools/apksigner.jar" sign \
	--ks "$out/debug.p12" --ks-pass pass:android \
	--out "$out/$name.apk" base.apk
java --enable-native-access=ALL-UNNAMED -jar "$tools/apksigner.jar" verify "$out/$name.apk"
