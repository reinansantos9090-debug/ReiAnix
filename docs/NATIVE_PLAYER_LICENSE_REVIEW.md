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
| libass 0.17.5 (shared MPV/Media3) | ISC | Single linked libass COPYING notice |
| libass Android adapter | MIT | Pinned peerless2012 wrapper source notice |
| FriBidi (shared libass build) | LGPL-2.1-or-later candidate | Static linkage: corresponding source and rebuild/relink instructions required |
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

## Distribution and privacy

The source-built native libraries are packaged as shared Android libraries.
Internal PR and push previews do not upload source archives or publish releases.
Do not distribute internal previews to external recipients unless the matching
sources and replacement material are provided under the applicable licenses.

Official APK/AAB distribution requires an anonymously downloadable matching
native source archive. If the application repository is private, the archive
must be hosted independently in a public download directory.
It includes the patched third-party sources, license texts, native build
scripts, configuration and exact AAR/source hashes. It does not contain
ReiAnix application source, app resource patches, signing keys or credentials.
The application retains its original license notices. The LGPL obligations
must be satisfied separately; keeping application source private is conditional
on a suitable shared-library mechanism or providing adequate relinkable
application code in object form, and the corresponding installation information
where required. See LGPL 3.0 section 4 and LGPL 2.1 section 6.

## Source-only maintenance operation

1. In the normal Build ReiAnix Android APK workflow on main, select
   native_source_only=true and play_bundle=false. This uses the native cache
   and exports only the libraries' matching sources, not an APK or AAB.
2. Download the resulting ReiAnix-native-source-<id>.zip artifact and host
   that exact file in a public download directory independent of the app repo.
   A public source-only GitHub release or other HTTPS file host can be used.
3. Set repository Actions variable REIANIX_NATIVE_SOURCE_BASE_URL to that
   directory URL (not the ZIP URL). Keep older matching archives accessible.
4. Normal official dispatch verifies the public ZIP anonymously against the
   actual native source snapshots and AAR hashes before packaging. Its link
   is included in the license screen and APK release notes. If native inputs
   change or cache is rebuilt with different hashes, prepare the new archive.
   No additional archive is uploaded on ordinary commits.

When the application repository is public and the Actions variable is empty,
an official manual build on main automatically creates or reuses a dedicated
non-latest source-only release tagged reianix-native-source-<id>. It uploads
only the matching native source ZIP if missing, downloads it anonymously
and verifies it before packaging the APK/AAB. Preserve these releases for
previously distributed versions. An explicitly configured external directory
still takes precedence; private repositories require an external public host.
PRs, push builds and preview dispatches do not publish source releases.
The manual source-only maintenance operation above remains available.

## Rebuilding and replacing native libraries

Use Linux, Java 17, Android SDK 36/build-tools 36.0.0, NDK 30.0.16248370,
CMake 3.22.1 and 4.1.2, Gradle 8.11.1, Meson 1.12.1 and the native compiler
tools listed in the included build scripts. The source archives contain
the actual patched upstream checkouts and downloaded dependency sources.

1. Extract both source archives into separate fresh directories. Modify the
   desired LGPL sources, retaining their license notices.
2. In MPV's buildscripts directory create sdk/bin and link
   sdk/android-sdk-linux to the Android SDK. Run the included patched
   build.sh --arch arm64 mpv and build.sh -n --arch arm64 using the SDK/NDK
   versions in include/depinfo.sh. Dependencies are already in the snapshot.
3. In the ASS checkout run ./gradlew --no-daemon :lib_ass:assembleRelease
   :lib_ass_kt:assembleRelease :lib_ass_media:assembleRelease. The native
   sources were prepared before archiving. The resulting AARs provide the
   rebuilt shared libraries in jni/arm64-v8a. Rebuilding the entire native
   wrapper permits relinking its statically linked LGPL dependencies.
4. To replace the libraries, keep a copy of the distributed APK (or all
   installed split APKs for Play, obtainable with adb shell pm path and adb
   pull). Extract the rebuilt AARs and replace their compatible shared
   libraries at the same lib/arm64-v8a paths in the APK/splits. Preserve
   the original application DEX and resources, use uncompressed native
   entries, remove old signature files, align with zipalign -P 16, and sign
   all APKs with the same local key using apksigner. Install the modified
   APK or matching splits using adb install or adb install-multiple.
   The official signing key is not distributed. A different signing key
   cannot update the official installation; use a separate device/profile
   or back up before uninstalling. No signature bypass is used.
5. Verify ABI, SONAME and dependent shared libraries remain compatible.
   These replacement instructions require actual end-to-end validation
   for the signed APK and Play splits before declaring full LGPL compliance.

Recipients may modify or replace LGPL libraries and reverse engineer for
debugging those modifications as allowed by LGPL. No ReiAnix term may
restrict these rights. Preserve all applicable upstream notices.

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

The two players now link one libass.so built in the MPV source tree, with the
same actual headers in the Android JNI adapter. The old adapter libass-cmake
submodule is not built or linked. MPV/FFmpeg network transport is disabled;
unused source-only dependency trees may still be included for provenance.
Rebuild MPV first and then the ASS adapter against its exact shared libass
output. The two wrapper AARs and single MPV AAR identify the source bundle;
the shared ELF SONAME, hashes and DT_NEEDED records are included.
