#!/usr/bin/env bash
# Cache only native AARs and the exact corresponding sources/license evidence.
# No SDKs, Git checkouts, signing material or generated per-build notices.
set -euo pipefail
[[ $# == 2 && ( "$1" == seal || "$1" == verify ) ]] || {
  echo "Usage: $0 seal|verify RUNNER_TEMP" >&2; exit 2;
}
mode="$1"
cd "$2"
manifest=reianix-native-cache.sha256
entries=(
  "reianix-mpv/libmpv/build/outputs/aar/libmpv-release.aar"
  "reianix-mpv/audit"
  "reianix-ass/aars"
  "reianix-ass/audit"
  "reianix-mpv/buildscripts/deps/freetype/docs/FTL.TXT"
  "reianix-mpv/buildscripts/deps/libunibreak/LICENCE"
  "reianix-mpv/buildscripts/deps/lua/doc/readme.html"
)
for entry in "${entries[@]}"; do
  if [[ ! -e "$entry" ]]; then
    echo "Missing native cache entry: $entry" >&2
    exit 1
  fi
done
# Require all AARs, exact source archives, license inventories and build flags.
mpv=reianix-mpv
ass=reianix-ass
for required in \
  "$mpv/libmpv/build/outputs/aar/libmpv-release.aar" \
  "$ass/aars/lib_ass_kt-release.aar" \
  "$ass/aars/lib_ass_media-release.aar" \
  "$mpv/audit/mpv-corresponding-source.tar.gz" \
  "$ass/audit/ass-corresponding-source.tar.gz" \
  "$mpv/audit/ffmpeg-config.h" \
  "$mpv/audit/ffmpeg-config-components.h" \
  "$mpv/audit/ffmpeg-playback-components.txt" \
  "$mpv/audit/mpv-build-options.json" \
  "$mpv/audit/upstream-wrapper-LICENSE.txt" \
  "$ass/audit/upstream-wrapper-LICENSE.txt" \
  "$mpv/audit/aar-sha256.txt" "$ass/audit/aar-sha256.txt"; do
  test -s "$required"
done
grep -qx '#define CONFIG_GPL 0' "$mpv/audit/ffmpeg-config.h"
grep -qx '#define CONFIG_NONFREE 0' "$mpv/audit/ffmpeg-config.h"
grep -qx '#define CONFIG_VERSION3 1' "$mpv/audit/ffmpeg-config.h"
jq -e 'any(.[]; .name == "gpl" and .value == false) and any(.[]; .name == "b_lto" and .value == true) and any(.[]; .name == "b_lto_mode" and .value == "thin")' \
  "$mpv/audit/mpv-build-options.json" >/dev/null
grep -Fq -- '-flto=thin' "$mpv/audit/ffmpeg-lto-flags.txt"
grep -qx '#define CONFIG_NETWORK 0' "$mpv/audit/ffmpeg-config.h"
grep -qx '#define CONFIG_MBEDTLS 0' "$mpv/audit/ffmpeg-config.h"
# Cached native build must also contain the expected playback components.
components="$mpv/audit/ffmpeg-config-components.h"
for filter in AFORMAT ARESAMPLE ATEMPO FORMAT SCALE BWDIF YADIF ROTATE VFLIP; do
  grep -qx "#define CONFIG_${filter}_FILTER 1" "$components"
done
grep -qx '#define CONFIG_H264_DECODER 1' "$components"
grep -qx '#define CONFIG_HEVC_DECODER 1' "$components"
grep -qx '#define CONFIG_LIBDAV1D_DECODER 1' "$components"
grep -qx '#define CONFIG_MATROSKA_DEMUXER 1' "$components"
grep -qx '#define CONFIG_MOV_DEMUXER 1' "$components"
grep -qx '#define CONFIG_BINK_DECODER 0' "$components"
grep -qx '#define CONFIG_BINK_DEMUXER 0' "$components"
grep -Fq '[libass.so]' "$mpv/audit/shared-ass-soname.txt"
grep -Fq 'Shared library: [libass.so]' "$mpv/audit/shared-ass-mpv-needed.txt"
grep -Fq 'Shared library: [libass.so]' "$ass/audit/shared-ass-adapter-needed.txt"
cmp "$mpv/audit/shared-ass-sha256.txt" "$ass/audit/shared-ass-sha256.txt"
actual="$(unzip -p "$mpv/libmpv/build/outputs/aar/libmpv-release.aar" jni/arm64-v8a/libass.so | sha256sum | cut -d' ' -f1)"
test "$actual" = "$(cut -d' ' -f1 "$mpv/audit/shared-ass-sha256.txt")"
# Original AAR hashes are relative to each checkout and must still match.
(cd "$mpv" && sha256sum --check audit/aar-sha256.txt)
(cd "$ass" && sha256sum --check audit/aar-sha256.txt)
# Recompute the complete manifest, including the source tarballs and notices.
# Matching the whole inventory also rejects missing/extra cached regular files.
tmp="$(mktemp)"
trap 'rm -f "$tmp"' EXIT
find "${entries[@]}" -type f -print0 | LC_ALL=C sort -z | xargs -0 sha256sum > "$tmp"
test -s "$tmp"
if [[ "$mode" == seal ]]; then
  mv "$tmp" "$manifest"
else
  test -s "$manifest"
  cmp "$manifest" "$tmp"
fi
echo "Native cache $mode: AARs, source archives, licenses and LGPL build evidence verified."
