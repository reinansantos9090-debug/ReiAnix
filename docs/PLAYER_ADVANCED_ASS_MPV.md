# ReiAnix native playback: Media3 + libass + MPV/FFmpeg

Media3 remains the primary player, with libass for ASS/SSA subtitles.
MPV is available via automatic fallback or manual engine selection.
The normal Build ReiAnix Android APK workflow builds the pinned native
dependencies and packages them into the regular APK/AAB. No separate
experimental APK workflow remains.

Download the existing ReiAnix-apk-instalacao-direta or
ReiAnix-ZIP-extraia-primeiro artifact. PR signing and official signing
remain unchanged. The matching ReiAnix-native-source.zip contains the
actual sources, notices and rebuild instructions, separately from the APK.
Keep it available to recipients when redistributing binaries.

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
Every main build has a separate source-only archive with a per-run download
URL accessible in the in-app license screen. This is not a Play upload.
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
its notices. Per-build source URLs, app source and final APK/AAB are regenerated
normally, so source retention and signatures remain unchanged. Cache entries are
subject to GitHub Actions scope, eviction and quotas; a first run or eviction
may still require the full native compilation. PR-scoped caches cannot seed the
main branch cache. No codecs or player behavior are changed by this optimization.
