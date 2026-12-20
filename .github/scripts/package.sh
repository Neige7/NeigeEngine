#!/usr/bin/env bash
set -euo pipefail

version=$(sed -n 's/^version=//p' gradle.properties | tr -d '\r')
[[ "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Invalid version in gradle.properties" >&2; exit 1; }
mc=$(sed -n 's/^minecraft_version=//p' gradle.properties | tr -d '\r')
[[ "$mc" =~ ^[0-9]+\.[0-9]+(\.[0-9]+)?$ ]] || { echo "Invalid minecraft_version in gradle.properties" >&2; exit 1; }

# 保留 Gradle 模块产物名，只重命名上传到 GitHub 的副本。
package_jar() {
  local jar="$1-$version.jar"
  unzip -tq "$jar"
  cp "$jar" "build/release/NeigeEngine-$2-v$version.jar"
}

mkdir -p build/release
package_jar server-plugin/build/libs/server-plugin "MC$mc-ServerPlugin-Paper-Folia"
package_jar client-mod/build/libs/neigeengine "MC$mc-ClientMod-NeoForge"
package_jar server-1201/build/libs/NeigeEngine-paper-1.20.1 MC1.20.1-ServerPlugin-Paper
package_jar client-1201/build/libs/neigeengine-forge-1.20.1 MC1.20.1-ClientMod-Forge
package_jar proxy-plugin/build/libs/proxy-plugin Velocity-ProxyPlugin

echo "version=$version" >> "$GITHUB_OUTPUT"
