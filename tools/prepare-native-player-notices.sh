#!/usr/bin/env bash
set -euo pipefail
[[ $# == 3 ]] || { echo "Usage: $0 MPV_CHECKOUT ASS_CHECKOUT ASSET_DIR" >&2; exit 2; }
mpv="$1"; ass="$2"; assets="$3"
mkdir -p "$assets/licenses"
out="$assets/licenses/native_player_notices.txt"
source_url="${REIANIX_NATIVE_SOURCE_URL:-}"
[[ -z "$source_url" || "$source_url" =~ ^https://[^[:space:]]+$ ]] || { echo "Invalid native source URL" >&2; exit 1; }
printf '%s\n' "$source_url" > "$assets/licenses/native_player_source_url.txt"
# Required notice files: fail closed if expected source license files are absent.
for file in "$mpv/audit/licenses/ffmpeg/COPYING.LGPLv3" "$mpv/audit/licenses/ffmpeg/COPYING.GPLv3" \
    "$mpv/audit/licenses/mpv/LICENSE.LGPL" "$mpv/audit/licenses/libass/COPYING" \
    "$mpv/audit/licenses/fribidi/COPYING" "$mpv/audit/licenses/libplacebo/LICENSE" \
    "$mpv/buildscripts/deps/freetype/docs/FTL.TXT" "$mpv/buildscripts/deps/libunibreak/LICENCE" \
    "$mpv/buildscripts/deps/lua/doc/readme.html" "$ass/audit/licenses/ass/COPYING" \
    "$ass/audit/licenses/fribidi/COPYING" "$ass/lib_ass/src/main/cpp/libass-cmake/src/freetype/docs/FTL.TXT" \
    "$ass/lib_ass/src/main/cpp/libass-cmake/src/unibreak/LICENCE"; do
  test -s "$file" || { echo "Missing required license: $file" >&2; exit 1; }
done
{
  cat <<'NOTICE'
ReiAnix native playback / Reprodução nativa
Media3 (Apache-2.0); MPV (LGPL-2.1-or-later build candidate);
FFmpeg (LGPL-3.0-or-later build candidate); libass (ISC);
MPV JNI and ASS Android wrappers (MIT); FriBidi and libplacebo (LGPL);
Mbed TLS (Apache-2.0 option); FreeType (FTL option).
Portions copyright The FreeType Project (https://freetype.org), all rights reserved.
Original license texts and notices follow. The matching source and rebuild
instructions accompany the distributed build; retain them together.
Recipients may modify or replace LGPL libraries and reverse engineer for
debugging those modifications under the applicable license.
NOTICE
  if [[ -n "$source_url" ]]; then
    printf '\nCorresponding source / Código-fonte correspondente: %s\n' "$source_url"
  else
    printf '\nInternal preview only. Do not redistribute without providing matching sources.\n'
  fi
  # Keep all distinct original license texts; list identical copies by reference.
  declare -A seen_license
  for kind in mpv ass; do
    if [[ "$kind" == mpv ]]; then root="$mpv"; else root="$ass"; fi
    printf '\n=== %s wrapper ===\n' "$kind"
    cat "$root/audit/upstream-wrapper-LICENSE.txt"
    while IFS= read -r -d '' file; do
      printf '\n=== %s / %s ===\n' "$kind" "${file#"$root/audit/licenses/"}"
      digest="$(sha256sum "$file" | cut -d' ' -f1)"
      if [[ -v 'seen_license[$digest]' ]]; then
        printf 'Identical license text: %s\n' "${seen_license[$digest]}"
      else
        seen_license[$digest]="$kind/${file#"$root/audit/licenses/"}"
        cat "$file"
        printf '\n'
      fi
    done < <(find "$root/audit/licenses" -type f -print0 | sort -z)
  done
  sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
  ndk="$sdk/ndk/30.0.16248370"
  test -s "$ndk/NOTICE"
  printf '\n=== Android NDK notices ===\n'
  cat "$ndk/NOTICE"
} > "$out"
test -s "$out"
