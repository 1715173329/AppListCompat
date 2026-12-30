#!/usr/bin/env bash
set -euo pipefail
umask 077

if [[ ${1:-} == --help || ${1:-} == -h ]]; then
	cat <<'EOF'
Usage: signing.sh COMMAND

  init                 Create encrypted PEM keys and public PEM certificates.
  init --no-password   Create unencrypted PEM keys and PEM certificates.
  init --ci            Create temporary unencrypted keys and 90-day CI certificates.
  sign INPUT OUTPUT    Sign an unsigned APK and verify the new output APK.
  verify APK           Verify v3 and v3.2 using both trusted PEM certificates.

Use JDK 25 on PATH. Set APKSIGNER_JAR to Build Tools 37 lib/apksigner.jar.
APPLISTCOMPAT_KEYS defaults to ~/.local/share/applistcompat/keys.

Initialize release keys once and back up both private keys securely.
Use a fresh temporary APPLISTCOMPAT_KEYS directory for each CI run.
Run ./scripts/build.sh --release to produce build/AppListCompat-v<version>.apk.
Move any previous output aside first.
EOF
	exit 0
fi

root=$(cd "$(dirname "$0")/.." && pwd)
keys=${APPLISTCOMPAT_KEYS:-$HOME/.local/share/applistcompat/keys}

jar=${APKSIGNER_JAR:?Set APKSIGNER_JAR to Build Tools 37 lib/apksigner.jar}
release=(java --enable-preview --source 25 --enable-native-access=ALL-UNNAMED
	-cp "$jar" "$root/scripts/Release.java" "$keys")

generate_key() {
	local name=$1
	shift
	keytool -genkeypair -keystore "$store/$name.p12" \
		-storetype PKCS12 -alias "$name" -dname "$subject" \
		-validity "$validity" -storepass:file "$store/password" "$@"
	# keytool can exit successfully after too many password retries.
	if [[ ! -s "$store/$name.p12" ]]; then
		echo "Failed to create $name.p12" >&2
		exit 1
	fi
}

case "${1:-}" in
	init)
		shift
		validity=18263
		subject="CN=imouto.in"
		message="Back up all four PEM files in $keys. Keep both .key.pem files secret."
		if [[ $# == 1 && $1 == --ci ]]; then
			validity=90
			subject="CN=AppListCompat CI"
			message="Remove temporary CI keys after signing."
			set -- --no-password
		elif (( $# > 1 )) || [[ $# == 1 && $1 != --no-password ]]; then
			exit 2
		fi

		store=$(mktemp -d "${TMPDIR:-/tmp}/applistcompat-keys.XXXXXXXX")
		trap 'rm -rf "$store"' EXIT
		head -c 32 /dev/urandom | base64 > "$store/password"

		mkdir -p "$(dirname "$keys")"
		# Never reuse or overwrite a directory containing release keys.
		if [[ -e "$keys" ]]; then
			echo "Key directory already exists" >&2
			exit 1
		fi
		generate_key ecdsa-p384 -keyalg EC -groupname secp384r1 -sigalg SHA384withECDSA
		generate_key ml-dsa-65 -keyalg ML-DSA-65 -sigalg ML-DSA-65
		"${release[@]}" unpack "$store" "$@"
		echo "$message"
		;;
	sign|verify)
		exec "${release[@]}" "$@"
		;;
	*)
		echo "Usage: $0 init [--no-password|--ci] | sign INPUT OUTPUT | verify APK" >&2
		exit 2
		;;
esac
