# ReiAnix native playback: Media3 + libass + MPV/FFmpeg

Media3 remains the primary player, with libass for ASS/SSA subtitles.
MPV is available via automatic fallback or manual engine selection.
The normal Build ReiAnix Android APK workflow builds the pinned native
dependencies and packages them into the regular APK/AAB. No separate
experimental APK workflow remains.

Download the existing ReiAnix-apk-instalacao-direta or
ReiAnix-ZIP-extraia-primeiro artifact. PR signing and official signing
remain unchanged. Internal builds provide only the normal APK artifacts. A separate explicit
native_source_only dispatch exports third-party source and rebuild material
without including application source. Official builds require its public URL.

The native-enabled build requires Android API 26+ and arm64-v8a, as in
the prior native candidate. Source-only validation without native AARs
can still compile the Media3 fallback. For local native builds, follow
build_apk.yml: build both native dependencies, generate notices, and
supply the same Gradle properties before assembleRelease or bundleRelease.
See NATIVE_PLAYER_LICENSE_REVIEW.md for rebuilding/relinking obligations.

Prior native debug compilation passed. The new normal release variant,
R8, runtime behavior and full production license/relink validation are
not yet confirmed. Test MKV seeking, ASS/SSA, embedded fonts, automatic
fallback, track selection, progress, episode navigation and PiP.

## Final packaging and source retention

The application uses the same NDK revision as the native dependencies so AGP
can strip debug symbols. No decoder, demuxer or subtitle renderer has been
removed to reduce size. The normal workflow checks the native payload and
reports library sizes; APK reduction is measured only from its actual output.
Only a requested source-only dispatch exports the native sources. Official
builds use a version-specific public download URL in the license screen.
Ordinary commits do not upload the archive; source hosting is independent of
the private application repository.
The owner reported successful device testing of the prior normal PR APK;
the final commit still needs its normal build and production review.

## Native dependency build cache

The normal APK/AAB workflow restores the exact native dependency cache before
installing native build tools. The key covers the pinned native build scripts,
toolchain configuration, runner OS/architecture and Media3/SDK/NDK compatibility.
No partial-key fallback is used. Cache hits reuse only compiled AARs, the exact
matching source archives, original notices and license/build evidence. The
SHA-256 inventory, original AAR hashes and LGPL configuration are verified on
each reuse. Missing or invalid data causes a clean native rebuild.

The NDK is available on every build (including cache hits) for stripping and
its notices. Final APK/AAB and notices are generated normally. The native source ID is tied
to the cached native input hashes, not app commits. No app source export is made. Cache entries are
subject to GitHub Actions scope, eviction and quotas; a first run or eviction
may still require the full native compilation. PR-scoped caches cannot seed the
main branch cache. No codecs or player behavior are changed by this optimization.

## Runtime resource isolation

MPV/FFmpeg commands, SAF descriptor opens, native initialization, property
reads and teardown run on a serial native worker that expires when idle.
The Media3-compatible UI state is published on its application looper and
stale media-generation results are ignored. Position polling queries only
time-pos while playback is requested and active, with at most one in-flight
query. Track metadata and selection are refreshed on native changes rather
than on each tick. Hardware decoding and all existing codecs are preserved.
MPV log output is limited to warnings/errors instead of verbose messages.

The libass GL overlay is attached only for a selected ASS/SSA track with
video, and removed when the track is deselected or playback is hidden.
The pinned upstream lifecycle patch retires old track/render handles off
the UI thread, cancels queued GL draws during teardown, and releases the
surface after EGL teardown. The patch is included in the source export and
native cache key. Existing glyph cache limits and rendering pixel limits
are unchanged. The native ASS instance is still lazy; fonts remain available
within the playback session and are released with its library instance.

The Activity stops progress/polling when hidden except for active PiP or
background audio; a terminal exit captures progress before pausing and
releases resources at onStop (or onDestroy as a fallback). Native shared
libraries already loaded by Android may remain mapped in the process;
this is not equivalent to keeping decoder instances or GL work active.
These changes are based on source inspection, not measured device traces.
Verify normal playback, seek, subtitle switching, episode changes, automatic
fallback, PiP and background audio on a device before claiming a measured
improvement in library jank.

## Optimized release packaging and ART profiles

All normal PR and official release APK/AAB builds use R8 full optimization
and Android resource shrinking. The explicit reianixEnableR8=false local
property remains available for the existing manual profile collection flow;
no release signing or ABI changes. JNI/reflection keep rules remain intact.
The source-defined baseline and startup profiles in app/src/main/baselineProfiles
are small initial rules based on the existing startup, Home and Library code.
They are not device-collected traces. Startup rules intentionally omit player
and non-startup screens. The release includes ProfileInstaller for sideloads.
AGP merges the app and dependency profiles; its R8 DEX layout optimization
consumes the startup profile. The existing benchmark module is unchanged and
can later supply measured refinements when explicitly authorized.

Native builds use Clang ThinLTO and section GC on MPV, FFmpeg, the Media3
libass source build and the native JNI bridges. MPV Meson release build
keeps its existing optimized settings and safe ICF; the NDK LLVM strip
removes unneeded symbols in the MPV/FFmpeg shared libraries, and AGP strips
the final packaged libraries with NDK 30. Keep dynamic exports, unwind
information, hardware decoding, subtitle features, all existing codecs,
licenses and 16 KB page alignment. No ABI or image/video quality reduction.
Native options are reflected in the existing source snapshots/cache key;
new native binaries require their matching source export before official
external distribution. The first build after native flags change is a cache
miss. Size and runtime performance gains are not measured yet. Existing
APK verification reports native sizes, checks profile assets and R8 mapping,
and retains the original identity/16 KB/signature checks.

## Single shared ASS stack and local-only native footprint

MPV and Media3's ASS adapter now link a single unversioned libass.so built
from MPV's pinned sources (including its font/text dependencies). The JNI
adapter uses the matching installed headers, not its previous static font
stack. Only the JNI and Media3 adapter AARs remain. ELF DT_NEEDED and SHA-256
checks guard the shared dependency and reject duplicate packaged libraries.
FFmpeg networking and unused MPV curl support are disabled; decoder,
demuxer, bitstream-filter and audio/video filter selections are preserved.
Local file, fd, pipe, crypto, data, concat, concatf, subfile, cache and async
protocols are kept. Native XML metadata, Fontconfig, Lua and the small JNI
bridges use size-oriented -Oz; decoder/DSP/rendering hot loops keep their
performance-oriented flags. The Java/Kotlin artwork and AniList networking
are unaffected. Native network-only streams are intentionally unsupported,
consistent with ReiAnix's local playback design. No APK or runtime measurements
have been made. The changed native cache identity requires a fresh source bundle.

## Compact standalone APK packaging

Standalone APKs use Gradle jniLibs.useLegacyPackaging=true to compress the
same native ELF files inside the signed APK. Android extracts them during
installation; installed storage can increase. No codecs, native symbols,
ABI or source-cache configuration changes. The official Play AAB command
sets reianixCompactNativeApk=false to retain aligned uncompressed native
libraries and Play's own delivery compression. The existing APK/AAB 16 KB
ELF checks and signing checks remain intact. The normal APK verification
reports compressed and uncompressed native sizes and rejects an unexpected
uncompressed shared library. Actual APK size remains to be measured.

## Smaller local-playback FFmpeg profile

The compact APK retains the shared ASS stack and all prior optimizations.
The native FFmpeg build now enables a playback-oriented filter set instead
of every available editing/analysis/generator filter. MPV's automatic
rotation, flip, deinterlacing, tempo, scaling and format conversion are kept.
General-purpose codecs, hardware MediaCodec, dav1d, bitstream filters and
normal container/subtitle support remain enabled. Only identified game
cutscene-specific decoders/demuxers are explicitly disabled. No arbitrary
FFmpeg editing/filter controls are exposed by the app. A local video using
one of those unusual game codecs is no longer supported by MPV. FFmpeg
metadata/control translation units use -Oz while codec/DSP/renderer hot paths
retain their existing optimization levels. Build evidence records actual
configure flags and component configuration; native source cache and source
bundle reflect the new configuration. Existing image/font assets and app
features are retained because no byte-identical large assets were found.
The new APK size and real-device compatibility have not been measured.
