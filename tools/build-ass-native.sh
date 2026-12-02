#!/usr/bin/env bash
# Compile the pinned libass adapter against the exact ReiAnix Media3 API.
set -euo pipefail
[[ $# == 1 ]] || { echo "Usage: bash tools/build-ass-native.sh /new/working/directory" >&2; exit 2; }
patch_file="$(cd "$(dirname "$0")" && pwd)/ass-runtime-lifecycle.patch"
work="$(realpath -m "$1")"
[[ ! -e "$work" ]]
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -d "$sdk"
git clone https://github.com/peerless2012/libass-android.git "$work"
cd "$work"
git checkout --detach 504f64a325059ab5188c4c9d0eddc99c9356a23a
git submodule update --init --recursive
# Apply exact, auditable lifecycle improvements before archiving/building.
git apply "$patch_file"
# Compile the ASS library and its JNI bridge using ThinLTO. Preserve the
# existing whole-archive linkage and the ABI expected by the ASS renderer.
# The external Autotools build needs explicit flags because CMake target flags
# do not propagate to ExternalProject. Use NDK clang/llvm-ar/llvm-ranlib from
# the existing PLATFORM_CONFIGURE_ENV; do not change codecs or text features.
ass_cmake="lib_ass/src/main/cpp/libass-cmake/cmake/ass.cmake"
sed -i '/\${CMAKE_COMMAND} -E env \${PLATFORM_CONFIGURE_ENV}/a\        "CFLAGS=${CMAKE_C_FLAGS} -O2 -fPIC -flto=thin -ffunction-sections -fdata-sections --target=${CMAKE_C_COMPILER_TARGET}"\n        "LDFLAGS=${CMAKE_SHARED_LINKER_FLAGS} -flto=thin -Wl,--gc-sections --target=${CMAKE_C_COMPILER_TARGET}"' "$ass_cmake"
grep -Fq -- '-flto=thin -ffunction-sections' "$ass_cmake"
for module in lib_ass lib_ass_kt; do
  cmake_file="$module/src/main/cpp/CMakeLists.txt"
  cat >> "$cmake_file" <<'CMAKE'

target_compile_options(${CMAKE_PROJECT_NAME} PRIVATE -flto=thin -ffunction-sections -fdata-sections)
target_link_options(${CMAKE_PROJECT_NAME} PRIVATE -flto=thin -Wl,--gc-sections)
CMAKE
done
mkdir -p audit aars
git submodule status --recursive > audit/dependency-revisions.txt
# Use the same NDK C++ runtime as the MPV build.
for module in lib_ass lib_ass_kt; do
  sed -i 's/28\.1\.13356709/30.0.16248370/; /minSdk = 21/a\        ndk { abiFilters += "arm64-v8a" }' "$module/build.gradle.kts"
done
sed -i 's/media3 = "1.8.0"/media3 = "1.11.1"/' gradle/libs.versions.toml
grep -Fq 'media3 = "1.11.1"' gradle/libs.versions.toml
sdkmanager --sdk_root="$sdk" "platforms;android-36" "build-tools;36.0.0" "ndk;30.0.16248370" "cmake;3.22.1"
cmake_src="$work/lib_ass/src/main/cpp/libass-cmake/src"
for module in unibreak fribidi; do
  (cd "$cmake_src/$module" && NOCONFIGURE=1 ./autogen.sh)
done
# Fontconfig's old autogen.sh misreads modern libtoolize version banners
# (e.g. GNU libtool 2.5.4 Debian-2.5.4-9). Verify the real toolchain and
# perform the Autotools generation directly, without running host configure.
(
  cd "$cmake_src/fontconfig"
  for tool in libtoolize autoreconf autoconf automake aclocal gperf gettextize autopoint; do
    command -v "$tool"
    "$tool" --version >/dev/null
  done
  libtool_version="$(LC_ALL=C libtoolize --version | sed -n '1s/^[^)]*)[[:space:]]*\([0-9][0-9.]*\).*$/\1/p')"
  [[ "$libtool_version" =~ ^[0-9]+(\.[0-9]+)+$ ]]
  [[ "$(printf '%s\n' 1.4 "$libtool_version" | sort -V | head -n 1)" == 1.4 ]]
  echo "Preparing Fontconfig with verified Libtool $libtool_version"
  autoreconf --force --install
  test -x configure
)
(cd "$cmake_src/ass" && NOCONFIGURE=1 ./autogen.sh)
(cd "$cmake_src/expat/expat" && ./buildconf.sh)
git diff > audit/reianix-ass-build.patch
git -C lib_ass/src/main/cpp/libass-cmake diff > audit/libass-cmake-optimization.patch
tar -czf "$work/audit/ass-corresponding-source.tar.gz" --exclude=.git --exclude=./audit --exclude=./aars -C "$work" .
./gradlew --no-daemon --stacktrace :lib_ass:assembleRelease :lib_ass_kt:assembleRelease :lib_ass_media:assembleRelease
for module in lib_ass lib_ass_kt lib_ass_media; do
  cp "$module/build/outputs/aar/$module-release.aar" aars/
done
sha256sum aars/*.aar > audit/aar-sha256.txt
git diff > audit/reianix-ass-build.patch
cp LICENSE audit/upstream-wrapper-LICENSE.txt
while IFS= read -r -d '' license; do
  relative="${license#lib_ass/src/main/cpp/libass-cmake/src/}"
  mkdir -p "audit/licenses/$(dirname "$relative")"
  cp "$license" "audit/licenses/$relative"
done < <(find lib_ass/src/main/cpp/libass-cmake/src -type f \( -iname 'copying*' -o -iname 'license*' -o -iname 'licence*' -o -iname 'copyright*' -o -iname 'notice*' -o -iname 'FTL.TXT' \) -not -path '*/.git/*' -print0)
