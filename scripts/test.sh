#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/../tests"

work=$(mktemp -d "${TMPDIR:-/tmp}/appops-client.XXXXXXXX")
trap 'rm -rf "$work"' EXIT

compile=(javac --release 17 -Xlint:all -Werror)
"${compile[@]}" -d "$work/old" Packages.java ../src/PackageQuery.java ClientTest.java
java -ea -cp "$work/old" ClientTest old

# Keep the client bytecode and replace only the interface and its result class.
sed 's/ParceledListSlice getInstalledPackages/PackageInfoList getInstalledPackages/' Packages.java > "$work/Packages.java"
"${compile[@]}" -d "$work/new" "$work/Packages.java"
java -ea -cp "$work/new:$work/old" ClientTest new

"${compile[@]}" -d "$work/root" ../src/RootPackages.java RootPackagesTest.java
java -ea -cp "$work/root" in.imouto.applistcompat.RootPackagesTest

"${compile[@]}" -d "$work/sui" ../src/SuiWorker.java SuiWorkerTest.java
java -ea -cp "$work/sui" in.imouto.applistcompat.SuiWorkerTest
