#!/usr/bin/env bash
# Compile the pinned libass adapter against the exact ReiAnix Media3 API.
set -euo pipefail
[[ $# == 1 ]] || { echo "Usage: bash tools/build-ass-native.sh /new/working/directory" >&2; exit 2; }
work="$(realpath -m "$1")"
[[ ! -e "$work" ]]
sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
test -d "$sdk"
git clone https://github.com/peerless2012/libass-android.git "$work"
cd "$work"
git checkout --detach 504f64a325059ab5188c4c9d0eddc99c9356a23a
git submodule update --init --recursive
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
for module in unibreak fribidi fontconfig ass; do
  (cd "$cmake_src/$module" && NOCONFIGURE=1 ./autogen.sh)
done
(cd "$cmake_src/expat/expat" && ./buildconf.sh)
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
done < <(find lib_ass/src/main/cpp/libass-cmake/src -type f \( -iname 'copying*' -o -iname 'license*' -o -iname 'copyright*' -o -iname 'notice*' \) -not -path '*/.git/*' -print0)
