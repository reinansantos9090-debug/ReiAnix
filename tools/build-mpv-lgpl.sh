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
# ThinLTO across each shared library, dead-section elimination, and safe ICF.
# Keep codec/feature selection and the existing ARMv8-a target unchanged.
sed -i 's/--enable-cross-compile /--enable-cross-compile --enable-lto=thin --ar=llvm-ar --ranlib=llvm-ranlib /; s/\$cpuflags"/$cpuflags -ffunction-sections -fdata-sections"/; s@--extra-ldflags="-L\$prefix_dir/lib"@--extra-ldflags="-L$prefix_dir/lib -Wl,--gc-sections"@' buildscripts/scripts/ffmpeg.sh
sed -i 's/-Dgpl=false/-Dgpl=false -Db_lto=true -Db_lto_mode=thin -Db_lto_threads=2 -Dstrip=true/; /^meson setup /i\export CFLAGS="${CFLAGS:-} -ffunction-sections -fdata-sections"\nexport CXXFLAGS="${CXXFLAGS:-} -ffunction-sections -fdata-sections"\nexport LDFLAGS="${LDFLAGS:-} -Wl,--gc-sections"' buildscripts/scripts/mpv.sh
grep -Fq -- '--enable-lto=thin' buildscripts/scripts/ffmpeg.sh
grep -Fq -- '-Wl,--gc-sections' buildscripts/scripts/ffmpeg.sh
grep -Fq -- '-Db_lto_mode=thin' buildscripts/scripts/mpv.sh
# JNI exports stay visible; only unreferenced sections may be discarded.
cat >> libmpv/src/main/cpp/CMakeLists.txt <<'CMAKE'

target_compile_options(player PRIVATE -flto=thin -ffunction-sections -fdata-sections)
target_link_options(player PRIVATE -flto=thin -Wl,--gc-sections)
CMAKE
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
jq -e 'any(.[]; .name == "b_lto" and .value == true) and any(.[]; .name == "b_lto_mode" and .value == "thin")' "$work/audit/mpv-build-options.json"
grep -F -- '-flto=thin' deps/ffmpeg/_build-arm64/ffbuild/config.mak > "$work/audit/ffmpeg-lto-flags.txt"
# Do not leave invalid symlinks to disabled FFmpeg components in the AAR.
find ../libmpv/src/main/jniLibs/arm64-v8a -xtype l -print -delete
# Strip only nonessential ELF symbols. Keep exported dynamic symbols,
# relocations, build IDs and unwind data; never strip static link inputs.
llvm_strip="$sdk/ndk/$v_ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-strip"
test -x "$llvm_strip"
while IFS= read -r -d '' so; do
  "$llvm_strip" --strip-unneeded "$(realpath "$so")"
done < <(find -L ../libmpv/src/main/jniLibs/arm64-v8a -maxdepth 1 -type f -name '*.so' -print0)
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
