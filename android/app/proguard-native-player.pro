# Keep JNI callbacks and Media3 fields accessed by the pinned ASS extractor.
-keep class dev.jdtech.mpv.MPVLib { *; }
-keep class dev.jdtech.mpv.MPVLib$* { *; }
-keep class io.github.peerless2012.ass.Ass { *; }
-keep class io.github.peerless2012.ass.AssEvent { *; }
-keep class io.github.peerless2012.ass.AssFrame { *; }
-keep class io.github.peerless2012.ass.AssRender { *; }
-keep class io.github.peerless2012.ass.AssTex { *; }
-keep class io.github.peerless2012.ass.AssTrack { *; }
-keepclassmembers class androidx.media3.extractor.mkv.MatroskaExtractor {
    androidx.media3.extractor.ExtractorOutput extractorOutput;
    androidx.media3.common.util.ParsableByteArray subtitleSample;
}
