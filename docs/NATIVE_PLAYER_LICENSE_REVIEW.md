# Native player license review — distribution and source retention

Reviewed the actual license evidence artifact from run 46837875300
(artifact 15583309910, commit 7dad818e4ea26cae2ffcc55707dc699e00487dd8).
The FFmpeg config.h records CONFIG_GPL=0, CONFIG_NONFREE=0, CONFIG_VERSION3=1.
MPV Meson records gpl=false, cplayer=false, libmpv=true, default_library=shared.
Main remains unchanged until the owner approves merging.

## Inventory

| Component | License / choice | Evidence or obligation |
| --- | --- | --- |
| ReiAnix, Media3 | Apache-2.0 | Existing notices; separate shared library linking |
| MPV 0.42.0 | LGPL-2.1-or-later candidate | Copyright, LICENSE.LGPL; only non-GPL program sources; combined use LGPLv3-compatible |
| FFmpeg 9.1 | LGPL-3.0-or-later candidate | CONFIG_VERSION3=1 with GPL/nonfree disabled; include LGPLv3 and GPLv3 texts |
| MPV Android JNI wrapper | MIT source notice | Pinned upstream LICENSE; published upstream GPL AAR is not used |
| libass 0.17.5 (MPV), 0.17.4 (Media3) | ISC | Both COPYING notices |
| libass Android adapter | MIT | Pinned peerless2012 wrapper source notice |
| FriBidi (both builds) | LGPL-2.1-or-later candidate | Static linkage: corresponding source and rebuild/relink instructions required |
| libplacebo | LGPL-2.1-or-later candidate | Include source and linked dependency notices, rebuild instructions |
| FreeType (both builds) | FreeType License (FTL chosen) | Include actual docs/FTL.TXT and attribution |
| Fontconfig, HarfBuzz | Permissive / MIT-style | Both versions and per-file notices |
| Mbed TLS | Apache-2.0 chosen (dual Apache/GPL) | Preserve license and notices |
| dav1d | BSD | COPYING |
| libxml2, Expat | MIT-style | Copyright / COPYING |
| curl | curl license | COPYING |
| libunibreak (both builds) | zlib/libpng, Unicode data terms | LICENCE, source data notices |
| Lua 5.2.4 | MIT | License in upstream doc/readme.html |
| Android NDK C++ runtime | LLVM Apache-2.0 with LLVM exceptions / applicable notices | Include NDK notice and verify packaged runtime |

The source and build-option review is not an exhaustive file-by-file audit or
legal certification. In particular, MPV Copyright explicitly warns that
-Dgpl=false alone is not a license grant; the actual linked objects and
transitive licenses matter. The build excludes the GPL-only program components,
does not intentionally package GPL MPV or FFmpeg binaries, and does not use the
published GPL AAR. The source archives may contain unbuilt GPL-only files under
their original licenses; their presence does not mean they are linked into APK.
Codec patent obligations are separate.

## APK and AAB distribution requirements

The normal APK/AAB workflow builds against SDK 36 and packages the source-built native libraries. It collects original license texts, actual build configuration,
source snapshots including native dependencies, the exact ReiAnix source
revision, and checksums. Do not share an APK alone. Keep its matching source
and notice archives available with it. Play AAB generation retains the existing explicit main-branch dispatch restriction.

Recipients may modify or replace the LGPL libraries and reverse engineer the
combined work for debugging those modifications as allowed by LGPL. No ReiAnix
term restricts those rights. The application source remains under its existing
Apache-2.0 license. Preserve all upstream source notices and licenses.

### Rebuilding and replacing native libraries

Use Linux, Java 17, Android SDK 36/build-tools 36.0.0, NDK 30.0.16248370,
CMake 3.22.1 and 4.1.2, Gradle 8.11.1, Meson 1.12.1 and native tools from
the workflow. The source archives contain the patched upstream checkouts
and downloaded sources before compilation, including dependencies and submodules.

1. Extract mpv-corresponding-source.tar.gz and ass-corresponding-source.tar.gz
   into separate fresh directories. Retain all notices. Modify the desired
   LGPL source in the extracted checkout.
2. In MPV's buildscripts directory, create sdk/bin and symlink
   sdk/android-sdk-linux to the installed Android SDK. Use the included
   patched build.sh --arch arm64 mpv and build.sh -n --arch arm64. Use the
   included depinfo.sh SDK/NDK/CMake versions; the JNI wrapper itself is built
   with compileSdk 36. The dependencies are already present in the snapshot;
   no new upstream checkout is required.
3. In the ASS checkout, run ./gradlew --no-daemon :lib_ass:assembleRelease
   :lib_ass_kt:assembleRelease :lib_ass_media:assembleRelease (native sources
   were prepared before archiving). Copy the three release AARs to one directory.
4. Extract the matching ReiAnix source archive, apply the included public
   resource patch if nonempty, use the recorded build identity, and run the combined Gradle command
   shown in docs/PLAYER_ADVANCED_ASS_MPV.md with the rebuilt AARs and actual MPV
   SHA-256. The notice asset may be regenerated using the provided script.
   Rebuilding the entire native wrapper from sources also permits relinking its
   statically linked LGPL dependencies. Debug signing uses a local Android debug
   key; the official ReiAnix signing key is neither needed nor distributed.
5. Alternatively replace the compatible shared .so files in a copy of the
   experimental APK, remove the old signatures, use zipalign -P 16 and apksigner
   with a local key, then install the locally signed APK. Android will not allow
   updating an installation signed by a different key: back up data before
   uninstalling or use a separate device/profile. No signature bypass is used.

## Normal APK and source artifact

The normal Build ReiAnix Android APK workflow now produces ReiAnix.apk with
both engines enabled. The matching ReiAnix-native-source.zip is distributed
separately in the same Actions run and alongside the APK in the existing
explicitly dispatched rolling release. It includes the actual patched
sources, notices, rebuild instructions and build evidence. The same run
provides source for the AAB. No source tarballs are packaged in the APK/AAB.
For successful main builds, a separate source-only GitHub prerelease is
created per run ID and attempt. Its version-specific download URL is bundled
in the APK/AAB and linked in Settings > About > Licenses > Native playback
libraries. Source-only releases are not rolling assets and must be retained
for recipients of their corresponding binaries. They survive Actions cleanup.
PR preview builds link to their own Actions run, and must not be distributed
after the matching source expires unless the distributor retains/provides it.
The source archive includes the actual public resource patch, build identity,
native build configuration and source URL. No signing secrets are included.
Retain the matching sources when redistributing either binary.

The review checked the actual prior build config and upstream license texts.
It is not an exhaustive legal certification. These instructions have not yet
been verified through an end-to-end rebuild or device installation.
Production enablement still requires full linked-code/source review,
relink validation and device tests. The normal PR preview APK cannot
update the official signed installation; back up data and use a separate
device/profile if possible. Do not uninstall the official app without backup.

References: https://ffmpeg.org/legal.html
https://www.gnu.org/licenses/lgpl-3.0.html
https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html
https://github.com/mpv-player/mpv/blob/v0.42.0/Copyright
