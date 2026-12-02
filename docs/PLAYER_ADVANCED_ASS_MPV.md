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
