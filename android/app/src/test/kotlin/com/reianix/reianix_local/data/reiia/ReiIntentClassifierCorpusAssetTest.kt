package com.reianix.reianix_local.data.reiia

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * B4 juiz25: o asset REAL podado para no maximo
 * 5 MB (`reiia/clf-corpus.txt`, ordem Reinan
 * 2026-12-27) carregando via [loadCorpus] —
 * antes só linhas sintéticas provavam o caminho, e formato
 * quebrado no aparelho degradaria pro embutido em silêncio.
 * Abre o asset do mesmo jeito que o `init` (assets.open a
 * cada passada), prova a troca de modelo pelo marcador
 * interno e classificação sã depois da troca. Imprime a
 * medição JVM (tempo/heap) — número de CI/VM, NÃO do
 * Galaxy A15; custo no aparelho é o roteiro do juiz.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiIntentClassifierCorpusAssetTest {

    private fun heapUsadoBytes(): Long {
        System.gc()
        val rt = Runtime.getRuntime()
        return rt.totalMemory() - rt.freeMemory()
    }

    @Test
    fun `asset real carrega troca o modelo e classifica sao`() {
        val context = RuntimeEnvironment.getApplication()
        ReiIntentClassifier.resetForTest()
        try {
            // Antes: embutido, marcador diz isso.
            assertFalse(ReiIntentClassifier.corpusLoaded)
            assertTrue(
                ReiIntentClassifier.modelMarker,
                ReiIntentClassifier.modelMarker
                    .startsWith("embutido docs="),
            )
            val docsAntes = ReiIntentClassifier.exampleCount
            val vocabAntes =
                ReiIntentClassifier.vocabularySize
            assertEquals(
                ReiIntentClassifier.embeddedExampleCount,
                docsAntes,
            )

            // Formato do asset real: seções/pesos/intenções.
            // Conta em streaming, sem reter todos os docs.
            val assetBytes = context.assets
                .open(ReiIntentClassifier.CORPUS_ASSET)
                .use { it.readBytes().size }
            assertTrue(
                "assetBytes=$assetBytes",
                assetBytes <= 5_000_000,
            )
            var docsAsset = 0
            val pesos = mutableSetOf<Double>()
            val porIntencao = mutableMapOf<ReiIntent, Int>()
            val reader = context.assets
                .open(ReiIntentClassifier.CORPUS_ASSET)
                .bufferedReader(Charsets.UTF_8)
            try {
                for (doc in ReiIntentClassifier
                    .parseCorpus(reader.lineSequence())) {
                    docsAsset++
                    pesos += doc.weight
                    porIntencao[doc.intent] =
                        (porIntencao[doc.intent] ?: 0) + 1
                }
            } finally {
                reader.close()
            }
            assertTrue("docs asset=$docsAsset", docsAsset > 60_000)
            assertEquals(setOf(1.0, 0.1, 0.05), pesos)
            assertEquals(
                ReiIntent.entries.toSet(),
                porIntencao.keys,
            )
            for ((intent, n) in porIntencao) {
                assertTrue("$intent=$n", n > 6_000)
            }

            // Carga real, provider reabrindo o asset a cada
            // passada, igual ao init em background.
            val heapAntes = heapUsadoBytes()
            val inicioNs = System.nanoTime()
            val ok = ReiIntentClassifier.loadCorpus {
                sequence {
                    val reader = context.assets
                        .open(ReiIntentClassifier.CORPUS_ASSET)
                        .bufferedReader(Charsets.UTF_8)
                    try {
                        yieldAll(reader.lineSequence())
                    } finally {
                        reader.close()
                    }
                }
            }
            val treinoMs =
                (System.nanoTime() - inicioNs) / 1_000_000
            val heapDepois = heapUsadoBytes()
            println(
                "B4-MEDICAO treinoMs=$treinoMs " +
                    "heapDeltaMB=" +
                    (heapDepois - heapAntes) / 1_048_576 +
                    " docsAsset=${docsAsset} " +
                    "marcador=" +
                    ReiIntentClassifier.modelMarker,
            )

            // Troca provada: marcador, contagens, vocabulário.
            assertTrue("loadCorpus asset real", ok)
            assertTrue(ReiIntentClassifier.corpusLoaded)
            assertTrue(
                ReiIntentClassifier.modelMarker,
                ReiIntentClassifier.modelMarker
                    .startsWith("corpus-pronto docs="),
            )
            assertTrue(
                "treinoMs marcador",
                ReiIntentClassifier.corpusTrainMs != null,
            )
            assertEquals(
                docsAntes + docsAsset,
                ReiIntentClassifier.exampleCount,
            )
            assertTrue(
                "vocab $vocabAntes -> " +
                    ReiIntentClassifier.vocabularySize,
                ReiIntentClassifier.vocabularySize >
                    vocabAntes * 3,
            )

            // Classificação sã com o modelo do corpus:
            // frases claras por intenção (sanidade, não
            // held-out — corpus sintético pode conter
            // molduras parecidas).
            val casos = mapOf(
                ReiIntent.RECOMENDACAO to
                    "me recomenda um romance de fora " +
                    "da biblioteca",
                ReiIntent.COMUNIDADE to
                    "qual a nota dele no anilist e o " +
                    "que falam nas reviews",
                ReiIntent.CONTEXTO_CONTINUACAO to
                    "manda mais uns ai",
                ReiIntent.CAPACIDADE to
                    "voce consegue recomendar anime " +
                    "sem internet",
                ReiIntent.FACTUAL to
                    "quantos episodios tem esse anime",
                ReiIntent.OPINIAO to
                    "vale a pena assistir esse anime",
                ReiIntent.SOCIAL to "oi rei tudo bem",
                ReiIntent.AJUDA_APP to
                    "como adiciono uma pasta no app",
                ReiIntent.MEMORIA to
                    "lembra que eu prefiro anime dublado",
                ReiIntent.OUTRO to
                    "qual a capital da italia",
            )
            for ((esperada, frase) in casos) {
                val r = ReiIntentClassifier.classify(frase)
                assertEquals(
                    "$frase conf=${r.confidence} " +
                        "margem=${r.margin} " +
                        "cobertura=${r.coverage}",
                    esperada, r.intent,
                )
            }
            assertEquals(
                ReiIntent.RECOMENDACAO,
                ReiIntentClassifier.classifyOrNull(
                    "me recomenda um romance de fora " +
                        "da biblioteca",
                ),
            )
            // Gibberish continua sem chute com corpus.
            assertNull(
                ReiIntentClassifier.classifyOrNull(
                    "xyzqw blorpt zzzqq",
                ),
            )
        } finally {
            ReiIntentClassifier.resetForTest()
        }
        assertFalse(ReiIntentClassifier.corpusLoaded)
        assertTrue(
            ReiIntentClassifier.modelMarker,
            ReiIntentClassifier.modelMarker
                .startsWith("embutido docs="),
        )
    }
}
