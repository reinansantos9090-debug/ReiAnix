#!/usr/bin/env bash
# Compile native sources only; no tests, emulator, publication, or release signing.
# Linux runner, Java, native build tools and SDK required.
set -euo pipefail
if [[ $# != 1 ]]; then
  echo "Usage: bash tools/build-mpv-lgpl.sh /new/working/directory" >&2
  exit 2
fi
work="$(realpath -m "$1")"
[[ ! -e "$work" ]] || { echo "Use a new directory" >&2; exit 2; }
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -d "$sdk"
git clone https://github.com/jarnedemeulemeester/libmpv-android.git "$work"
cd "$work"
git checkout --detach 89ed62f414b390f6de1a962020746143a4f9b9db
git submodule update --init --recursive
# Never reuse the GPL upstream package. Keep FFmpeg filters for MPV.
sed -i 's/--enable-{gpl,version3}/--disable-gpl --disable-nonfree --enable-version3/; s/disable-{muxers,encoders,devices,filters}/disable-{muxers,encoders,devices}/; /libpostproc\.so/d' buildscripts/scripts/ffmpeg.sh
sed -i 's/-Dlibmpv=true -Dcplayer=false/-Dlibmpv=true -Dcplayer=false -Dgpl=false/' buildscripts/scripts/mpv.sh
grep -q -- '--disable-gpl --disable-nonfree --enable-version3' buildscripts/scripts/ffmpeg.sh
grep -q -- '-Dgpl=false' buildscripts/scripts/mpv.sh
# Recompile the actual Android wrapper against SDK 36; do not falsify AAR metadata.
sed -i 's/compileSdk = 37/compileSdk = 36/; s/buildToolsVersion = "37.0.0"/buildToolsVersion = "36.0.0"/; /minSdk = 26/a\        ndk { abiFilters += "arm64-v8a" }' libmpv/build.gradle.kts
grep -Fq 'compileSdk = 36' libmpv/build.gradle.kts
# Use the runner SDK rather than downloading a second SDK into a checkout.
cd buildscripts
. ./include/depinfo.sh
sdkmanager --sdk_root="$sdk" "platforms;$v_platform" "build-tools;$v_sdk_build_tools" "ndk;$v_ndk" "cmake;$v_cmake"
mkdir -p sdk/bin
ln -s "$sdk" sdk/android-sdk-linux
./include/download-deps.sh
./patch.sh
# Save evidence of exact source revisions before compiling.
mkdir -p "$work/audit"
for dep in deps/*; do
  if [[ -d "$dep/.git" ]]; then
    printf '%s %s\n' "$(basename "$dep")" "$(git -C "$dep" rev-parse HEAD)"
    git -C "$dep" submodule status --recursive
  fi
done > "$work/audit/dependency-revisions.txt"
# Capture the actual patched source tree before compilation, including release
# tarball dependencies and initialized submodules, not SDKs or compiled outputs.
git -C "$work" diff > "$work/audit/reianix-lgpl-build.patch"
tar -czf "$work/audit/mpv-corresponding-source.tar.gz" \
  --exclude=.git --exclude=./buildscripts/sdk --exclude=./audit -C "$work" .
./build.sh --arch arm64 mpv
ffconfig="deps/ffmpeg/_build-arm64/config.h"
test -s "$ffconfig"
grep -q '^#define CONFIG_GPL 0$' "$ffconfig"
grep -q '^#define CONFIG_NONFREE 0$' "$ffconfig"
grep -q '^#define CONFIG_VERSION3 1$' "$ffconfig"
jq -e 'any(.[]; .name == "gpl" and .value == false)' deps/mpv/_build-arm64/meson-info/intro-buildoptions.json
cp "$ffconfig" "$work/audit/ffmpeg-config.h"
cp deps/mpv/_build-arm64/meson-info/intro-buildoptions.json "$work/audit/mpv-build-options.json"
# Do not leave invalid symlinks to disabled FFmpeg components in the AAR.
find ../libmpv/src/main/jniLibs/arm64-v8a -xtype l -print -delete
./build.sh -n --arch arm64
cd ..
git diff > audit/reianix-lgpl-build.patch
find libmpv/build/outputs/aar -name '*.aar' -exec sha256sum {} \; > audit/aar-sha256.txt
test -s libmpv/build/outputs/aar/libmpv-release.aar
# Collect source license documents (not a complete legal audit).
while IFS= read -r -d '' license; do
  relative="${license#buildscripts/deps/}"
  mkdir -p "audit/licenses/$(dirname "$relative")"
  cp "$license" "audit/licenses/$relative"
done < <(find buildscripts/deps -type f \( -iname 'copying*' -o -iname 'license*' -o -iname 'licence*' -o -iname 'copyright*' -o -iname 'notice*' -o -iname 'FTL.TXT' -o -path '*/lua/doc/readme.html' \) -not -path '*/.git/*' -print0)
cp LICENSE audit/upstream-wrapper-LICENSE.txt
echo "Native build complete; distribution remains gated on compliance review."
