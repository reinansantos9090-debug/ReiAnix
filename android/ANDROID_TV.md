# Android TV / Google TV / Fire TV

The same Android APK selects a TV presentation only when Android reports television
UI mode or the Leanback feature through the existing DeviceInteractionProfile.
The phone presentation and the separate Roku channel remain unchanged. No extra
player library, duplicate database or remote content provider is added.

TV destinations: Home rails, library and favorites grid, local search, details
with seasons and episodes, folder onboarding, folder management and basic
settings. Existing advanced settings remain accessible as a fallback. Playback
uses the normal native player route and canonical history/progress. Media keys
play/pause and seek are TV-only. Existing library sharing can send to Roku from
TV settings; this change does not implement a receiver of the Android-to-Roku
library protocol in Android TV. Local folders or MediaStore access are required;
the system file picker must be present for SAF selection.

## Physical acceptance checklist

- Install the same APK on a phone and a TV; phone navigation and appearance must
  remain unchanged. TV launcher should show ReiAnix and its banner.
- On a fresh TV install, navigate setup with D-pad, grant video access or select
  a folder, wait for a scan, and confirm the same local catalog populates.
- Use only D-pad/OK/Back to open Home, library, search, favorites, details and
  settings. Verify focus visibility and scroll on 720p/1080p/4K.
- Open an episode, pause, resume, seek, choose audio/subtitles and exit; confirm
  progress and watched status persist. Test Media3 and MPV on supported hardware.
- Verify folder removal removes the catalog association, not the actual media.
- Verify the original Android phone build and Roku module remain unaffected.
- Confirm each target device supplies a suitable document picker and decoder.
  Fire TV, USB storage, and codec support vary by model.

Initial TV-specific labels are Portuguese. Advanced screens are reused from
mobile and have not yet received a separate TV layout. The device tests above
are required before declaring complete compatibility.

## Android TV receiver and advanced preferences
The TV can discover the existing private-LAN sender, pair by six-digit PIN,
read the shared catalog, display covers, browse seasons, play direct local
files with the already packaged Media3 engine, and send favorite/watched/progress
changes back to the phone. No file copy or additional database. The connection
is kept in memory while the receiver route is open. For offline playback both
screens must remain on the same local network and sharing must stay enabled.
The remote receiver uses Media3, not libmpv; codec support depends on the TV.
Advanced settings use all existing preference/action screens with TV-only focus
outlines and wide margins, not individually redesigned account/backup dialogs.
