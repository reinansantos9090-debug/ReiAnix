#!/usr/bin/env bash
# Compile only the pinned Android JNI/Media3 adapter. Share libass from MPV.
set -euo pipefail
[[ $# == 2 ]] || { echo "Usage: $0 /new/ass/directory /built/mpv/directory" >&2; exit 2; }
patch_file="$(cd "$(dirname "$0")" && pwd)/ass-runtime-lifecycle.patch"
work="$(realpath -m "$1")"
mpv="$(realpath "$2")"
[[ ! -e "$work" ]]
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -d "$sdk"
mpv_aar="$mpv/libmpv/build/outputs/aar/libmpv-release.aar"
prefix="$mpv/buildscripts/prefix/arm64-v8a"
test -s "$mpv_aar"
test -s "$prefix/include/ass/ass.h"
git clone https://github.com/peerless2012/libass-android.git "$work"
cd "$work"
git checkout --detach 504f64a325059ab5188c4c9d0eddc99c9356a23a
# Do not initialize or build the redundant libass-cmake submodule.
git apply "$patch_file"
mkdir -p audit aars
git submodule status --recursive > audit/dependency-revisions.txt
module=lib_ass_kt
sed -i 's/28\.1\.13356709/30.0.16248370/; /minSdk = 21/a\        ndk { abiFilters += "arm64-v8a" }' "$module/build.gradle.kts"
sed -i '/compileOnly(project(":lib_ass"))/d; /prefab = true/d' "$module/build.gradle.kts"
cmake_file="$module/src/main/cpp/CMakeLists.txt"
sed -i 's/^find_package(lib_ass REQUIRED CONFIG)\r\?$//; s@lib_ass::ass@"${CMAKE_CURRENT_SOURCE_DIR}/reianix-shared/libass.so"@' "$cmake_file"
sed -i '/#include "fontconfig\/fontconfig.h"/d' "$module/src/main/cpp/AssKt.c"
cat >> "$cmake_file" <<'CMAKE'

target_include_directories(${CMAKE_PROJECT_NAME} BEFORE PRIVATE "${CMAKE_CURRENT_SOURCE_DIR}/reianix-shared/include")
target_compile_options(${CMAKE_PROJECT_NAME} PRIVATE -Oz -flto=thin -ffunction-sections -fdata-sections)
target_link_options(${CMAKE_PROJECT_NAME} PRIVATE -flto=thin -Wl,--gc-sections -Wl,-z,max-page-size=16384)
CMAKE
grep -Fq 'reianix-shared/libass.so' "$cmake_file"
! grep -Fq 'lib_ass::ass' "$cmake_file"
sed -i 's/media3 = "1.8.0"/media3 = "1.11.1"/' gradle/libs.versions.toml
grep -Fq 'media3 = "1.11.1"' gradle/libs.versions.toml
sdkmanager --sdk_root="$sdk" "platforms;android-36" "build-tools;36.0.0" "ndk;30.0.16248370" "cmake;3.22.1"
shared="$module/src/main/cpp/reianix-shared"
mkdir -p "$shared/include"
cp -R "$prefix/include/ass" "$shared/include/"
# Archive exact source and headers before adding the compiled shared ELF.
git diff > audit/reianix-ass-build.patch
tar -czf "$work/audit/ass-corresponding-source.tar.gz" --exclude=.git --exclude=./audit --exclude=./aars -C "$work" .
unzip -p "$mpv_aar" jni/arm64-v8a/libass.so > "$shared/libass.so"
(cd "$shared" && sha256sum -c "$mpv/audit/shared-ass-sha256.txt")
./gradlew --no-daemon --stacktrace :lib_ass_kt:assembleRelease :lib_ass_media:assembleRelease
for module in lib_ass_kt lib_ass_media; do
  cp "$module/build/outputs/aar/$module-release.aar" aars/
done
# AGP automatically packages the CMake-linked shared ELF in the adapter
# AAR, even though it already comes from the MPV AAR. The linker input
# above was extracted from that exact AAR and verified by SHA-256.
# Remove only that redundant arm64 entry from the final adapter package,
# not the linker input or the JNI bridge. AGP may have stripped its copy.
adapter_aar=aars/lib_ass_kt-release.aar
shared_entry=jni/arm64-v8a/libass.so
entries="$(unzip -Z1 "$adapter_aar")"
if grep -Fxq "$shared_entry" <<< "$entries"; then
  zip -q -d "$adapter_aar" "$shared_entry"
  echo "Removed AGP's redundant libass copy; MPV AAR supplies the shared ELF."
fi
unzip -tq "$adapter_aar"
# Record hashes only after final packaging, for cache/source verification.
sha256sum aars/*.aar > audit/aar-sha256.txt
# Reject any remaining duplicate native implementation in either adapter AAR.
for aar in aars/*.aar; do
  unzip -Z1 "$aar" > audit/$(basename "$aar").entries
  if grep -Eq '^jni/[^/]+/libass\.so$' audit/$(basename "$aar").entries; then
    echo "Duplicate libass in $aar" >&2; exit 1
  fi
done
tmp_elf="$(mktemp)"
trap 'rm -f "$tmp_elf"' EXIT
unzip -p aars/lib_ass_kt-release.aar jni/arm64-v8a/libasskt.so > "$tmp_elf"
readelf="$sdk/ndk/30.0.16248370/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
"$readelf" -d "$tmp_elf" | grep -F 'Shared library: [libass.so]' > audit/shared-ass-adapter-needed.txt
cp "$mpv/audit/shared-ass-sha256.txt" audit/shared-ass-sha256.txt
cp LICENSE audit/upstream-wrapper-LICENSE.txt
mkdir -p audit/licenses
cp LICENSE audit/licenses/wrapper-LICENSE.txt
