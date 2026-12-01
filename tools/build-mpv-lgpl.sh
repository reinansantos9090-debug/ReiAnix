#!/usr/bin/env bash
# Manual native build recipe. Not a CI workflow; no emulator or tests are run.
# Requires Linux/macOS, Java/Gradle, network, Android SDK/NDK and upstream tools.
# It builds in a fresh directory so a previous GPL build cannot be reused.
set -euo pipefail
if [[ $# != 1 ]]; then
  echo "Usage: bash tools/build-mpv-lgpl.sh /new/working/directory" >&2
  exit 2
fi
work="$(realpath -m "$1")"
[[ ! -e "$work" ]] || { echo "Use a new directory" >&2; exit 2; }
git clone https://github.com/jarnedemeulemeester/libmpv-android.git "$work"
cd "$work"
git checkout --detach 89ed62f414b390f6de1a962020746143a4f9b9db
git submodule update --init --recursive
# Explicitly disable GPL and nonfree options. LGPLv3 covers the Apache-2.0 TLS
# dependency. Do not treat the upstream GPL Maven package as interchangeable.
sed -i.bak 's/--enable-{gpl,version3}/--disable-gpl --disable-nonfree --enable-version3/' buildscripts/scripts/ffmpeg.sh
sed -i.bak '/libpostproc\.so/d' buildscripts/scripts/ffmpeg.sh
sed -i.bak 's/-Dlibmpv=true -Dcplayer=false/-Dlibmpv=true -Dcplayer=false -Dgpl=false/' buildscripts/scripts/mpv.sh
grep -q -- '--disable-gpl --disable-nonfree --enable-version3' buildscripts/scripts/ffmpeg.sh
grep -q -- '-Dgpl=false' buildscripts/scripts/mpv.sh
# Build only the ABI used by ReiAnix's current release. Retain the pinned sources.
# This modifies the separate upstream checkout, never the ReiAnix repository.
sed -i.bak '/minSdk = 26/a\        ndk { abiFilters += "arm64-v8a" }' libmpv/build.gradle.kts
rm -f buildscripts/scripts/{ffmpeg,mpv}.sh.bak libmpv/build.gradle.kts.bak
cd buildscripts
./download.sh
./patch.sh
./build.sh --arch arm64 mpv
ffconfig="deps/ffmpeg/_build-arm64/config.h"
[[ -f "$ffconfig" ]]
grep -q '^#define CONFIG_GPL 0$' "$ffconfig"
grep -q '^#define CONFIG_NONFREE 0$' "$ffconfig"
grep -q '^#define CONFIG_VERSION3 1$' "$ffconfig"
./build.sh -n --arch arm64
cd ..
git diff > reianix-lgpl-build.patch
# Keep source and notices, and record the exact artifact digest. Final distribution
# requires separate review of the actual dependencies and replacement procedure.
find libmpv/build/outputs/aar -name '*.aar' -exec sha256sum {} \;
echo "Experimental AAR only; do not distribute until compliance review is complete."
