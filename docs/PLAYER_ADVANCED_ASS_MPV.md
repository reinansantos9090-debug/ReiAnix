# Player: advanced ASS and alternative MPV engine

## Implemented in this experimental change

Media3 1.11.1 is retained. The local debug opt-in `-PreianixExperimentalAss=true` wires
the MIT-licensed peerless2012 ASS Media adapter 0.5.1 (the upstream basis of Nuvio's
libass integration) into the existing ExoPlayer using an OpenGL subtitle overlay,
the MKV attachment extractor and the external ASS parser. The native handler and
overlay are owned by the existing activity. The stable source set still builds the
original ExoPlayer, and the opt-in disables non-debug variants. No second playback
engine runs concurrently. No change to library, artwork, scanner, progress, or
release signing.

Local development only (not a release or distributable artifact):
```sh
cd android
./gradlew :app:assembleDebug -PreianixExperimentalAss=true
```

Not a production-ready implementation. Neither build nor device validation has been
performed. The upstream adapter was built against Media3 1.8.0 and accesses private
MatroskaExtractor fields. Their presence in 1.11.1 is not sufficient to establish
binary/behavioral compatibility. Initialization fallback does not guarantee recovery
from extraction, rendering or JNI errors after playback has begun. ASS-specific
styling overrides, PiP, fonts, seek, episode transitions and subtitle toggling need
validation. The experimental native dependency must not be distributed until
its actual binaries, transitive licenses, source obligations and 16 KB compatibility
are audited. The included upstream MIT notice is not the full native license inventory.

## Original first-stage checklist (partially superseded by the second-stage section below)

- Supply an independently reproducible arm64 Android LGPL libmpv + FFmpeg build,
  explicitly disable GPL and nonfree components; audit all dependencies and supply
  corresponding source, build flags, notices and a practical replacement/relink
  procedure. Do not use a random GPL AAR or copy Nuvio GPL application code.
- Introduce a playback-engine contract covering the existing Activity's controls,
  MediaSession/PiP, track selection, gestures, seek, progress, clip playback, autoplay,
  error handling, surface ownership and episode transitions; migrate Media3 without
  regressions, then connect the libmpv engine. Use SAF file descriptors with clear
  ownership and close rules. Never keep both active.
- Expose Auto (Media3 first, MPV on qualifying failures), Media3 and MPV preferences,
  preserve position, selected tracks and play/pause on a switch, prevent retry loops.
- Validate original MKV seek failure, MKV embedded and external ASS/SSA, embedded fonts,
  karaoke, scene signs, multiple audio/subtitle tracks, SRT, MP4, broken media,
  PiP, rotation, resume, seek, episode transitions and native memory/lifecycle.
- Add complete verified native license texts and corresponding-source information
  to the existing license screen before enabling for production. No GPL code
  is intentionally imported here.

References:
- https://github.com/peerless2012/libass-android/tree/v0.5.1
- https://github.com/NuvioMedia/nuvio-libass
- https://github.com/androidx/media/tree/1.11.1
- https://ffmpeg.org/legal.html
- https://github.com/mpv-player/mpv

## Second implementation stage

A local, opt-in MPV adapter now implements the Media3 Player interface, with a
TextureView surface, one local item per native instance, SAF descriptor ownership,
play/pause/seek/speed, track mapping, external subtitles and MediaSession reuse.
The existing settings and handoff carry Auto/Media3/MPV. Auto attempts one fallback
for parser, codec, decoder or renderer failure (and a detected unseekable MKV).
The adapter is experimental, not validated; track preferences, clip playback,
audio focus/noisy events, frame callbacks, session continuity and all UI features
need actual device testing. MPV fallback is intentionally not attempted while
audio-only or favorite clip modes are active.

A local AAR with the dev.jdtech.mpv API at commit
89ed62f414b390f6de1a962020746143a4f9b9db is required, built with LGPL flags
from the source recipe in tools/build-mpv-lgpl.sh. The official Maven AAR is GPL
and deliberately NOT used. The SHA-256 pin checks identity, not legal compliance.
The native binary has not been built, audited or supplied by this PR.

```sh
cd android
./gradlew :app:assembleDebug -PreianixExperimentalAss=true \
  -PreianixExperimentalMpvAar=/absolute/path/libmpv-release.aar \
  -PreianixExperimentalMpvSha256=YOUR_AUDITED_SHA256
```

Neither the standard release nor regular preview APK contains the experimental
engines. The normal build remains Media3-only. No production release can be
enabled with either flag. An Android NDK build and license review, complete
corresponding-source distribution including patched build scripts, verification
of actual ELF dependencies and 16 KB pages, and device testing remain required.

### Current blocking conditions

- This development environment has no Android SDK/NDK or external network access from its shell. The native AAR build recipe has not been run. No corresponding binary is present in this branch. A regular PR preview build will not activate these features.
- The local LGPL configuration, native transitive dependency licenses, corresponding sources, and replacement/relink procedure need verification before distribution, including the libass native AAR. A hash check cannot establish license compliance.
- The prototype has not been compiled or tested. In particular, the combined native AARs may require a compatible C++ runtime and packaging changes; do not blindly select one of two conflicting shared libraries.
- Auto currently switches at most once per Activity lifetime; it keeps MPV for the rest of a reused episode session. Restoring Media3 per episode and preserving semantic track choices on a switch require further work. The MPV adapter's playback-restart event is not proof of actual first-frame delivery. Advanced Media3-specific preferences (including volume boost and wake mode), exact subtitle appearance, audio-only playback and favorite-scene clipping parity are not verified.
- Do not merge as a completed production feature.

## Third stage: GitHub Actions compilation

The dedicated **Compile experimental native player (LGPL candidate)** workflow
runs only on the feature branch, without release signing or publication.
It builds libmpv and FFmpeg from the pinned upstream source with explicit
GPL/nonfree disable flags, verifies the actual FFmpeg configure macros and
MPV Meson GPL option, and compiles the libass adapter against Media3 1.11.1
from pinned source. Both native builds use NDK 30.0.16248370. The combined
debug build resolves only these local AARs; duplicate ARM64 native entries
are accepted only if their contents match byte-for-byte. The existing
16 KB APK/ELF verifier and native payload inventory are reused.

The workflow uploads diagnostic and licensing evidence, not an executable
APK or AAR. This is a public repository; a successful compilation does
not by itself establish LGPL compliance. Before distributing any binary,
review all native dependencies, license texts and notices, exact corresponding
source and replacement/relink provisions, then validate playback on a device.
Normal APK/AAB and the existing workflows stay unchanged.

Manual build syntax (from repository root, after native source builds):

```sh
gradle -p android :app:assembleDebug \
  -PreianixExperimentalAss=true \
  -PreianixExperimentalAssAarDir=/absolute/path/to/ass/aars \
  -PreianixExperimentalMpvAar=/absolute/path/to/libmpv-release.aar \
  -PreianixExperimentalMpvSha256=ACTUAL_SHA256
```

This supersedes the earlier Maven-based libass command and the earlier
environment-only compilation blocker. Actual GitHub Actions completion,
runtime parity, complete license review and release enablement remain pending.

## SDK 36 and experimental distribution preparation

The native MPV/FFmpeg and ASS builds succeeded in run 46837875300, but the
combined APK failed AAR metadata checking because the MPV wrapper used SDK 37.
The wrapper is now compiled against SDK 36, without overriding AAR validation.
See docs/NATIVE_PLAYER_LICENSE_REVIEW.md for the reviewed license evidence,
corresponding source snapshots, packaged notices and rebuild instructions.
The combined APK is prepared in the isolated runner only if compilation and
static checks pass. The binary is not yet uploaded for distribution: actual
source completeness, relinking and license review must be confirmed first.

## Authorized experimental testing package

A successful experimental workflow now uploads the debug APK together with
matching source, notices, rebuild instructions and checksums. It is not
an official release. Runtime and complete production license validation remain
pending. Earlier instructions about withholding every binary are superseded
for this authorized test-only package.
