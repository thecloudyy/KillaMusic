#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p releases/corresponding-source
curl -fL --retry 3 https://codeload.github.com/MetrolistGroup/innertubex/tar.gz/refs/tags/v0.13.1 -o releases/corresponding-source/innertubex-v0.13.1.tar.gz
# Resolve QuackJS's exact transitive version from the downloaded InnerTubeX source.
version=$(tar -xOf releases/corresponding-source/innertubex-v0.13.1.tar.gz innertubex-0.13.1/build.gradle.kts | sed -n 's/.*quackjs:quackjs:\([^"]*\).*/\1/p' | head -n 1)
test -n "$version"
curl -fL --retry 3 "https://codeload.github.com/MetrolistGroup/quackjs/tar.gz/refs/tags/$version" -o "releases/corresponding-source/quackjs-$version.tar.gz"
tar -tzf releases/corresponding-source/innertubex-v0.13.1.tar.gz > releases/corresponding-source/innertubex-contents.txt
tar -tzf "releases/corresponding-source/quackjs-$version.tar.gz" > releases/corresponding-source/quackjs-contents.txt
