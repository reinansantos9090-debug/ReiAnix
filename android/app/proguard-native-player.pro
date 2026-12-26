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

# VerifyError Galaxy A15 Android 16 (bugreport 2026-12-24, build 10575):
# R8 inlineou a tela do Rei num metodo so com >255 registradores
# (v306) e o ART rejeitou a classe ao abrir o Rei pelo flutuante.
# A tela foi quebrada em composables menores; esta regra impede o
# R8 de fundir os metodos da tela de volta num metodo gigante.
# Obfuscacao e shrink continuam permitidos.
-keep,allowobfuscation,allowshrinking class com.reianix.reianix_local.ui.reiia.** {
    <methods>;
}
-keep,allowobfuscation,allowshrinking class com.reianix.reianix_local.data.reiia.** {
    <methods>;
}
# Keep sozinho nao impediu o R8 de re-inlinear os composables
# extraidos de volta (build 10578: mesmos 846 registradores).
# Desliga so a otimizacao de inlining; resto otimiza normal.
# Diagnostico VerifyError: keep nao bastou (10580: 896 regs).
# dontoptimize global testa se inlining R8 e a causa; gate dex
# decide. Obfuscacao/shrink continuam.
-dontoptimize

# Pacote C/B: FuzzyKot e chamado por reflexao (so existe
# no reiTest); sem keep o R8 renomeia/remove e o toggle
# Experimentos vira enfeite. Lib inteira tem 36 KB.
-keep class com.github.terrakok.fuzzykot.** { *; }
