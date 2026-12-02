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

target_compile_options(player PRIVATE -Oz -flto=thin -ffunction-sections -fdata-sections)
target_link_options(player PRIVATE -flto=thin -Wl,--gc-sections)
CMAKE
# Native playback is local-only. Retain general-purpose media codecs,
# including hardware MediaCodec, dav1d, and all bitstream filters.
sed -i 's/--enable-{jni,mediacodec,mbedtls,libdav1d,libxml2}/--enable-{jni,mediacodec,libdav1d,libxml2} --disable-mbedtls --disable-network/; s/--disable-v4l2-m2m/--disable-v4l2-m2m --disable-protocols --enable-protocol=file,fd,pipe,crypto,data,subfile,concat,concatf,cache,async/' buildscripts/scripts/ffmpeg.sh
sed -i 's/-D{lua,libcurl}=enabled/-Dlua=enabled -Dlibcurl=disabled/' buildscripts/scripts/mpv.sh
sed -i 's/dep_ffmpeg=(mbedtls dav1d libxml2)/dep_ffmpeg=(dav1d libxml2)/; s/dep_mpv=(ffmpeg libass lua libplacebo curl)/dep_mpv=(ffmpeg libass lua libplacebo)/' buildscripts/include/depinfo.sh
grep -Fq -- '--disable-network' buildscripts/scripts/ffmpeg.sh
grep -Fq -- '-Dlibcurl=disabled' buildscripts/scripts/mpv.sh
# ReiAnix does not expose MPV's arbitrary FFmpeg editing/filter interface.
# Retain its automatic playback filters and common audio/video adjustments.
# Use FFmpeg's normal dependency resolution; never disable libavfilter itself.
playback_filters='aformat,aresample,anull,asplit,atempo,volume,pan,channelmap,channelsplit,amerge,amix,apad,asetpts,atrim,afade,acrossfade,adelay,aecho,equalizer,highpass,lowpass,loudnorm,dynaudnorm,acompressor,alimiter,aeval,silencedetect,anullsrc,ashowinfo,format,scale,crop,cropdetect,pad,hflip,vflip,rotate,transpose,setsar,setdar,setpts,fps,framerate,bwdif,yadif,estdif,kerndeint,field,fieldmatch,weave,tinterlace,decimate,pullup,repeatfields,setfield,colorspace,tonemap,zscale,deband,gradfun,hqdn3d,unsharp,eq,overlay,trim,null,split,showinfo,blackdetect,idet,stereo3d,subtitles,ass,color,concat'
# Only explicitly identified game/cutscene-specific codecs and containers.
# All general-purpose and legacy local video/audio/subtitle formats stay enabled.
game_decoders='bethsoftvid,bink,binkaudio_dct,binkaudio_rdft,c93,dfa,dsicinaudio,dsicinvideo,eacmv,eamad,fourxm,idcin,interplay_video,interplay_acm,interplay_dpcm,mdec,roq,roq_dpcm,sanm,smacker,smackaud,thp,vmdvideo,vmdaudio,xan_wc3,xan_wc4,xan_dpcm,adpcm_afc,adpcm_dtk,adpcm_ea,adpcm_ea_maxis_xa,adpcm_ea_r1,adpcm_ea_r2,adpcm_ea_r3,adpcm_ea_xas,adpcm_ima_ea_eacs,adpcm_ima_ea_sead,adpcm_ima_moflex,adpcm_thp,adpcm_thp_le'
game_demuxers='bethsoftvid,bink,binka,c93,dfa,dsicin,ea,ea_cdata,fourxm,idcin,ipmovie,roq,smacker,thp,vmd,wsaud,wsvqa,xmv'
sed -i "s@--disable-v4l2-m2m@--disable-filters --enable-filter=$playback_filters --disable-decoder=$game_decoders --disable-demuxer=$game_demuxers --disable-v4l2-m2m@" buildscripts/scripts/ffmpeg.sh
grep -Fq -- "--enable-filter=$playback_filters" buildscripts/scripts/ffmpeg.sh
# One shared libass including its font dependencies for both players.
sed -i 's/--enable-static --disable-shared/--disable-static --enable-shared/; /^..\/configure /i\export CFLAGS="-O2 -fPIC -flto=thin -ffunction-sections -fdata-sections"\nexport LDFLAGS="$LDFLAGS -flto=thin -Wl,--gc-sections"\nexport PKG_CONFIG="pkg-config --static"\nexport LIBS="-lc++"' buildscripts/scripts/libass.sh
cat >> buildscripts/scripts/libass.sh <<'SH'

test -f "$prefix_dir/lib/libass.so"
ln -sf "$prefix_dir/lib/libass.so" "$native_dir/libass.so"
SH
# Size-oriented optimization only for metadata/control code, not codec/DSP loops.
sed -i 's/-Dminimum=true/-Dminimum=true -Doptimization=s -Dc_args=-Oz/' buildscripts/scripts/libxml2.sh
sed -i 's/-Dxml-backend=libxml2/-Dxml-backend=libxml2 -Doptimization=s -Dc_args=-Oz/' buildscripts/scripts/fontconfig.sh
sed -i 's/MYCFLAGS="-fPIC/MYCFLAGS="-Oz -fPIC/' buildscripts/scripts/lua.sh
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
# Android needs an unversioned shared-library SONAME.
ass_make=deps/libass/libass/Makefile_library.am
test -f "$ass_make"
grep -q -- '-version-info ' "$ass_make"
sed -i 's/-version-info [^[:space:]]*/-avoid-version/' "$ass_make"
grep -q -- '-avoid-version' "$ass_make"
# Optimize only metadata/control translation units, not packet decoding, DSP,
# demuxing hot paths, subtitle shaping, or rendering. Append target-specific
# flags after the existing FFmpeg build rules.
cat >> deps/ffmpeg/Makefile <<'MAKE'

libavformat/metadata.o libavformat/id3v1.o libavformat/id3v2.o libavformat/apetag.o libavformat/vorbiscomment.o libavutil/dict.o libavutil/opt.o libavutil/parseutils.o libavutil/log.o: CFLAGS += -Oz
MAKE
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
grep -qx '#define CONFIG_NETWORK 0' "$ffconfig"
grep -qx '#define CONFIG_MBEDTLS 0' "$ffconfig"
components="deps/ffmpeg/_build-arm64/config_components.h"
for protocol in FILE FD PIPE; do
  grep -qx "#define CONFIG_${protocol}_PROTOCOL 1" "$components"
done
# Ensure automatic filters and critical format/codec support survive configure.
for filter in AFORMAT ARESAMPLE ATEMPO FORMAT SCALE BWDIF YADIF ROTATE VFLIP; do
  grep -qx "#define CONFIG_${filter}_FILTER 1" "$components"
done
for decoder in H264 HEVC VP8 VP9 LIBDAV1D H264_MEDIACODEC HEVC_MEDIACODEC AAC AAC_LATM AC3 EAC3 DCA TRUEHD OPUS FLAC ASS SUBRIP; do
  grep -qx "#define CONFIG_${decoder}_DECODER 1" "$components"
done
for demuxer in MATROSKA MOV AVI MPEGTS MPEGPS FLV ASF OGG RM ASS SRT WEBVTT; do
  grep -qx "#define CONFIG_${demuxer}_DEMUXER 1" "$components"
done
for decoder in ${game_decoders//,/ }; do
  grep -qx "#define CONFIG_${decoder^^}_DECODER 0" "$components"
done
for demuxer in ${game_demuxers//,/ }; do
  grep -qx "#define CONFIG_${demuxer^^}_DEMUXER 0" "$components"
done
cp "$components" "$work/audit/ffmpeg-config-components.h"
printf 'filters=%s\ngame_decoders_removed=%s\ngame_demuxers_removed=%s\n' \
  "$playback_filters" "$game_decoders" "$game_demuxers" > "$work/audit/ffmpeg-playback-components.txt"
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
# Record the exact shared ELF packaged in the MPV AAR.
readelf="$sdk/ndk/$v_ndk/toolchains/llvm/prebuilt/linux-x86_64/bin/llvm-readelf"
tmp_elf="$(mktemp -d)"
unzip -p libmpv/build/outputs/aar/libmpv-release.aar jni/arm64-v8a/libass.so > "$tmp_elf/libass.so"
unzip -p libmpv/build/outputs/aar/libmpv-release.aar jni/arm64-v8a/libmpv.so > "$tmp_elf/libmpv.so"
"$readelf" -d "$tmp_elf/libass.so" | grep -F 'Library soname: [libass.so]' > audit/shared-ass-soname.txt
"$readelf" -d "$tmp_elf/libmpv.so" | grep -F 'Shared library: [libass.so]' > audit/shared-ass-mpv-needed.txt
"$readelf" --dyn-syms --wide "$tmp_elf/libass.so" > "$tmp_elf/symbols"
for symbol in ass_library_init ass_renderer_init ass_render_frame ass_new_track ass_add_font ass_free_event; do
  grep -Eq "[[:space:]]$symbol(@[^[:space:]]+)?$" "$tmp_elf/symbols"
done
(cd "$tmp_elf" && sha256sum libass.so) > audit/shared-ass-sha256.txt
rm -rf "$tmp_elf"
# Collect source license documents (not a complete legal audit).
while IFS= read -r -d '' license; do
  relative="${license#buildscripts/deps/}"
  mkdir -p "audit/licenses/$(dirname "$relative")"
  cp "$license" "audit/licenses/$relative"
done < <(find buildscripts/deps -type f \( -iname 'copying*' -o -iname 'license*' -o -iname 'licence*' -o -iname 'copyright*' -o -iname 'notice*' -o -iname 'FTL.TXT' -o -path '*/lua/doc/readme.html' \) -not -path '*/.git/*' -print0)
cp LICENSE audit/upstream-wrapper-LICENSE.txt
echo "Native build complete; distribution remains gated on compliance review."
