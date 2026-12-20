#!/usr/bin/env bash
set -euo pipefail

version=$(sed -n 's/^version=//p' gradle.properties | tr -d '\r')
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Invalid version in gradle.properties" >&2; exit 1; }
jars=(
  "server-plugin/build/libs/server-plugin-$version.jar"
  "client-mod/build/libs/neigeengine-$version.jar"
  "server-1201/build/libs/NeigeEngine-paper-1.20.1-$version.jar"
  "client-1201/build/libs/neigeengine-forge-1.20.1-$version.jar"
  "proxy-plugin/build/libs/proxy-plugin-$version.jar"
)
mkdir -p build/release
for jar in "${jars[@]}"; do
  unzip -tq "$jar"
  cp "$jar" build/release/
done
echo "version=$version" >> "$GITHUB_OUTPUT"
