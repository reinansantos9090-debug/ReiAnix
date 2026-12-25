package com.reianix.reianix_local.data.reiia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Destilacao professor-aluno (ordem do Reinan
 * 2026-12-25), so no reiTest: gate do suplemento,
 * toggle fora do reiTest nunca ativo, desligado =
 * atual identico, ligado = aluno com suplemento.
 * Pares minimos das familias seq1-52. Ganho quem
 * decide e o Galaxy A15; aqui e trava anti-quebra.
 */
class ReiDestilacaoTest {

    private fun assetDestilacao(): File {
        val rel = "app/src/reiTest/assets/reiia/" +
            "clf-destilacao.txt"
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            for (candidate in listOf(
                File(dir, rel), File(dir, "android/$rel"),
            )) {
                if (candidate.isFile) return candidate
            }
            dir = dir.parentFile
        }
        fail(
            "clf-destilacao nao encontrado de " +
                System.getProperty("user.dir"),
        )
        return File(rel)
    }

    @Test
    fun `gate suplemento tamanho e formato`() {
        val asset = assetDestilacao()
        assertEquals(126_637L, asset.length())
        assertTrue(asset.length() <= 1_000_000L)
        var docs = 0
        val pesos = mutableSetOf<Double>()
        val porIntencao = mutableMapOf<ReiIntent, Int>()
        asset.bufferedReader(Charsets.UTF_8).use { reader ->
            for (doc in ReiIntentClassifier
                .parseCorpus(reader.lineSequence())) {
                docs++
                pesos += doc.weight
                porIntencao[doc.intent] =
                    (porIntencao[doc.intent] ?: 0) + 1
            }
        }
        assertEquals(2_325, docs)
        assertEquals(setOf(2.0), pesos)
        assertEquals(
            ReiIntent.entries.toSet(),
            porIntencao.keys,
        )
    }

    @Test
    fun `toggle fora do reiTest nunca ativo`() {
        ReiIntentClassifier.resetForTest()
        try {
            ReiDestilacaoToggle.definir(true)
            assertFalse(
                ReiDestilacaoToggle.ativo("release"),
            )
            assertFalse(ReiDestilacaoToggle.ativo("debug"))
            assertTrue(
                ReiDestilacaoToggle.ativo("reiTest"),
            )
        } finally {
            ReiIntentClassifier.resetForTest()
        }
    }

    @Test
    fun `desligado atual ligado aluno pares minimos`() {
        ReiIntentClassifier.resetForTest()
        try {
            val docsAtual =
                ReiIntentClassifier.exampleCount
            val linhas = assetDestilacao()
                .readLines(Charsets.UTF_8)
            val ok = ReiIntentClassifier.loadCorpus(
                destilacao = true,
            ) { linhas.asSequence() }
            assertTrue("loadCorpus destilacao", ok)
            assertTrue(
                ReiIntentClassifier.destilacaoLoaded,
            )
            // Desligado: identico ao atual.
            assertEquals(
                docsAtual,
                ReiIntentClassifier.exampleCount,
            )
            ReiDestilacaoToggle.definir(true)
            if (ReiDestilacaoToggle.ativo()) {
                assertTrue(
                    ReiIntentClassifier.modelMarker,
                    ReiIntentClassifier.modelMarker
                        .startsWith("destilacao-pronto"),
                )
                // Pares minimos seq1-52: opiniao x
                // factual, comunidade x recomendacao,
                // ajuda x social, superlativo.
                val casos = listOf(
                    "vale a pena assistir bleach hoje " +
                        "em dia" to ReiIntent.OPINIAO,
                    "quantos episodios tem bleach" to
                        ReiIntent.FACTUAL,
                    "o que o pessoal fala de jujutsu " +
                        "kaisen" to ReiIntent.COMUNIDADE,
                    "me recomenda comedia romantica " +
                        "fora da biblioteca" to
                        ReiIntent.RECOMENDACAO,
                    "como adiciono um anime na minha " +
                        "biblioteca" to ReiIntent.AJUDA_APP,
                    "qual o anime mais bem avaliado " +
                        "do anilist" to
                        ReiIntent.RECOMENDACAO,
                )
                for ((frase, esperado) in casos) {
                    assertEquals(
                        frase,
                        esperado,
                        ReiIntentClassifier
                            .classify(frase).intent,
                    )
                }
            }
            ReiDestilacaoToggle.definir(false)
            assertEquals(
                docsAtual,
                ReiIntentClassifier.exampleCount,
            )
        } finally {
            ReiIntentClassifier.resetForTest()
        }
        assertFalse(
            ReiIntentClassifier.destilacaoLoaded,
        )
    }
}
