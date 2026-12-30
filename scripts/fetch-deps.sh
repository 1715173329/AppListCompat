#!/usr/bin/env bash
set -eu

cd "$(dirname "$0")/.."

tools="${APPLISTCOMPAT_TOOLS:-$PWD/build/tools}"
mkdir -p "$tools/sui"
cd "$tools"
work=$(mktemp -d .fetch.XXXXXXXX)
mkdir "$work/sui"
trap 'rm -rf "$work"' EXIT

fetch() {
	local file=$1 sha=$2 url=$3
	if [[ ! -f $file ]]; then
		curl -fsSL "$url" -o "$work/$file"
		echo "$sha  $work/$file" | sha256sum -c -
		mv "$work/$file" "$file"
	else
		echo "$sha  $file" | sha256sum -c -
	fi
}

shizuku() {
	local file="$1-13.1.5.aar"
	fetch "sui/$file" "$2" "https://repo.maven.apache.org/maven2/dev/rikka/shizuku/$1/13.1.5/$file"
	unzip -p "sui/$file" classes.jar > "$work/$1.jar"
	mv "$work/$1.jar" "sui/$1.jar"
}

shizuku api 4def9bde498ef8626614c2fc5db9af4749c86f16f6c33e3f5658d35e70bab59b
shizuku aidl 33fe7191cdd69fcb66d649264f3b0c47acb2f3d6343afc05b98dbbff6f221963
shizuku shared 4659642c9339be0a26e9c65bb8648f7ad6d8f4a465f557993ccbc78802381635
fetch sui/annotation.jar 97dc45afefe3a1e421da42b8b6e9f90491477c45fc6178203e3a5e8a05ee8553 \
	https://dl.google.com/dl/android/maven2/androidx/annotation/annotation/1.3.0/annotation-1.3.0.jar

fetch api-102.0.0.aar 423484a6e1807e7a423c4b88fcd8176d104318259d91791877fed88fe91479d0 \
	https://repo.maven.apache.org/maven2/io/github/libxposed/api/102.0.0/api-102.0.0.aar
unzip -p api-102.0.0.aar classes.jar > "$work/libxposed.jar"
mv "$work/libxposed.jar" libxposed.jar
