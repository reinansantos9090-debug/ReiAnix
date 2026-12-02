#!/usr/bin/env bash
# Export only the corresponding third-party native sources, not ReiAnix source.
set -euo pipefail
[[ $# -ge 2 ]] || { echo "Usage: $0 id|pack|verify RUNNER_TEMP [ZIP]" >&2; exit 2; }
mode="$1"
root="$(realpath "$2")"
mpv="$root/reianix-mpv"
ass="$root/reianix-ass"
repo="$(cd "$(dirname "$0")/.." && pwd)"
manifest() {
  (cd "$mpv/audit" && sha256sum mpv-corresponding-source.tar.gz)
  (cd "$ass/audit" && sha256sum ass-corresponding-source.tar.gz)
  (cd "$mpv" && sha256sum libmpv/build/outputs/aar/libmpv-release.aar)
  (cd "$ass" && sha256sum aars/lib_ass_kt-release.aar aars/lib_ass_media-release.aar)
}
id="$(manifest | sha256sum | cut -d' ' -f1)"
if [[ "$mode" == id ]]; then
  printf '%s\n' "$id"
  exit 0
fi
[[ $# == 3 ]]
zipfile="$(realpath -m "$3")"
tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
manifest > "$tmp/EXPECTED.txt"
if [[ "$mode" == verify ]]; then
  # Compare the actual source archives, not just a supplied version label.
  unzip -p "$zipfile" NATIVE-INPUTS.sha256 > "$tmp/ACTUAL.txt"
  cmp "$tmp/EXPECTED.txt" "$tmp/ACTUAL.txt"
  for archive in mpv-corresponding-source.tar.gz ass-corresponding-source.tar.gz; do
    unzip -p "$zipfile" "$archive" > "$tmp/$archive"
    grep -F "  $archive" "$tmp/EXPECTED.txt" > "$tmp/check.txt"
    (cd "$tmp" && sha256sum -c check.txt)
  done
  unzip -tq "$zipfile"
  echo "Public native source archive matches the current native libraries."
  exit 0
fi
[[ "$mode" == pack ]]
mkdir -p "$tmp/package/build-evidence/mpv" "$tmp/package/build-evidence/ass" "$tmp/package/tools"
pkg="$tmp/package"
cp "$mpv/audit/mpv-corresponding-source.tar.gz" "$pkg/"
cp "$ass/audit/ass-corresponding-source.tar.gz" "$pkg/"
cp "$tmp/EXPECTED.txt" "$pkg/NATIVE-INPUTS.sha256"
for file in ffmpeg-config.h ffmpeg-config-components.h ffmpeg-playback-components.txt ffmpeg-lto-flags.txt mpv-build-options.json dependency-revisions.txt reianix-lgpl-build.patch aar-sha256.txt shared-ass-soname.txt shared-ass-mpv-needed.txt shared-ass-sha256.txt; do
  cp "$mpv/audit/$file" "$pkg/build-evidence/mpv/"
done
for file in dependency-revisions.txt reianix-ass-build.patch aar-sha256.txt shared-ass-adapter-needed.txt shared-ass-sha256.txt; do
  cp "$ass/audit/$file" "$pkg/build-evidence/ass/"
done
for kind in mpv ass; do
  if [[ "$kind" == mpv ]]; then base="$mpv"; else base="$ass"; fi
  cp -R "$base/audit/licenses" "$pkg/build-evidence/$kind/"
  cp "$base/audit/upstream-wrapper-LICENSE.txt" "$pkg/build-evidence/$kind/"
done
cp "$repo/tools/build-mpv-lgpl.sh" "$repo/tools/build-ass-native.sh" "$repo/tools/ass-runtime-lifecycle.patch" "$pkg/tools/"
cp "$repo/docs/NATIVE_PLAYER_LICENSE_REVIEW.md" "$pkg/REBUILD-AND-LICENSES.md"
tar -tzf "$pkg/mpv-corresponding-source.tar.gz" > "$tmp/mpv-list"
tar -tzf "$pkg/ass-corresponding-source.tar.gz" > "$tmp/ass-list"
for file in ./LICENSE ./buildscripts/build.sh ./libmpv/build.gradle.kts ./buildscripts/deps/ffmpeg/configure ./buildscripts/deps/mpv/meson.build ./buildscripts/deps/fribidi/COPYING ./buildscripts/deps/libplacebo/LICENSE ./buildscripts/deps/libass/COPYING; do
  grep -Fxq "$file" "$tmp/mpv-list"
done
for file in ./LICENSE ./gradlew ./lib_ass_kt/build.gradle.kts ./lib_ass_kt/src/main/cpp/AssKt.c ./lib_ass_kt/src/main/cpp/reianix-shared/include/ass/ass.h; do
  grep -Fxq "$file" "$tmp/ass-list"
done
(cd "$pkg" && zip -q -0 -r "$zipfile" .)
unzip -tq "$zipfile"
echo "Native-only source archive: $zipfile"
