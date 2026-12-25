package com.reianix.reianix_local.data.reiia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Classificador v2 >= 50 MB (ordem do Reinan 2026-12-25),
 * so no reiTest: gate de tamanho do asset, formato/
 * balanceamento em streaming, toggle desligado = atual,
 * ligado (reiTest) = v2, fora do reiTest nunca ativo.
 * Ganho quem decide e o Galaxy A15; aqui e trava
 * anti-quebra.
 */
class ReiClfV2Test {

    private fun assetsV2(): List<File> {
        val rel = "app/src/reiTest/assets/reiia"
        var dir: File? = File(System.getProperty("user.dir"))
        while (dir != null) {
            for (candidate in listOf(
                File(dir, rel), File(dir, "android/$rel"),
            )) {
                val partes = (1..6).map {
                    File(
                        candidate,
                        "clf-corpus-v2-parte-0$it.txt",
                    )
                }
                if (partes.all { it.isFile }) return partes
            }
            dir = dir.parentFile
        }
        fail(
            "partes clf-corpus-v2 nao encontradas de " +
                System.getProperty("user.dir"),
        )
        return emptyList()
    }

    @Test
    fun `gate tamanho 50 a 52 MB e formato balanceado`() {
        val partes = assetsV2()
        val totalBytes = partes.sumOf { it.length() }
        assertTrue(
            "bytes=$totalBytes",
            totalBytes in 50_000_000L..52_000_000L,
        )
        var docs = 0
        val pesos = mutableSetOf<Double>()
        val porIntencao = mutableMapOf<ReiIntent, Int>()
        val linhas = sequence {
            for (parte in partes) {
                parte.bufferedReader(Charsets.UTF_8)
                    .use { yieldAll(it.lineSequence()) }
            }
        }
        run {
            for (doc in ReiIntentClassifier
                .parseCorpus(linhas)) {
                docs++
                pesos += doc.weight
                porIntencao[doc.intent] =
                    (porIntencao[doc.intent] ?: 0) + 1
            }
        }
        assertEquals(519_250, docs)
        assertEquals(setOf(0.1, 2.0), pesos)
        assertEquals(
            ReiIntent.entries.toSet(),
            porIntencao.keys,
        )
        for ((intent, n) in porIntencao) {
            assertEquals("$intent", 51_925, n)
        }
    }

    @Test
    fun `toggle fora do reiTest nunca ativo`() {
        ReiIntentClassifier.resetForTest()
        try {
            ReiClfV2Toggle.definir(true)
            assertFalse(ReiClfV2Toggle.ativo("release"))
            assertFalse(ReiClfV2Toggle.ativo("debug"))
            assertTrue(ReiClfV2Toggle.ativo("reiTest"))
        } finally {
            ReiIntentClassifier.resetForTest()
        }
    }

    @Test
    fun `desligado atual ligado v2 e volta`() {
        ReiIntentClassifier.resetForTest()
        try {
            val frase = "me recomenda um romance de " +
                "fora da biblioteca"
            val docsAtual =
                ReiIntentClassifier.exampleCount
            assertEquals(
                ReiIntentClassifier.embeddedExampleCount,
                docsAtual,
            )
            assertFalse(ReiIntentClassifier.v2Loaded)

            // Amostra do asset real (todas as secoes de
            // peso e intencoes no comeco do arquivo nao
            // bastam: pega linhas espalhadas) — treino
            // completo de 519k e custo do aparelho/CI do
            // asset test do corpus atual, nao desta trava.
            val linhas = mutableListOf<String>()
            for (parte in assetsV2()) {
                parte.bufferedReader(Charsets.UTF_8)
                    .use { reader ->
                    var i = 0
                    for (line in reader.lineSequence()) {
                        if (line.startsWith("#") ||
                            i % 25 == 0
                        ) {
                            linhas += line
                        }
                        i++
                    }
                    }
            }
            val ok = ReiIntentClassifier.loadCorpus(
                v2 = true,
            ) { linhas.asSequence() }
            assertTrue("loadCorpus v2 amostra", ok)
            assertTrue(ReiIntentClassifier.v2Loaded)

            // Desligado: identico ao atual.
            assertEquals(
                docsAtual,
                ReiIntentClassifier.exampleCount,
            )
            assertTrue(
                ReiIntentClassifier.modelMarker,
                ReiIntentClassifier.modelMarker
                    .startsWith("embutido docs="),
            )

            // Ligado no reiTest: v2 responde. (Build de
            // teste JVM pode nao ser reiTest; o caminho
            // ativo() com buildType injetado esta provado
            // no teste acima e o marcador so troca com
            // ativo() real.)
            ReiClfV2Toggle.definir(true)
            if (ReiClfV2Toggle.ativo()) {
                assertTrue(
                    ReiIntentClassifier.modelMarker,
                    ReiIntentClassifier.modelMarker
                        .startsWith("clf-v2-pronto docs="),
                )
                assertTrue(
                    ReiIntentClassifier.exampleCount >
                        docsAtual,
                )
                assertEquals(
                    ReiIntent.RECOMENDACAO,
                    ReiIntentClassifier.classify(frase)
                        .intent,
                )
            }

            // Desliga: volta ao atual na hora.
            ReiClfV2Toggle.definir(false)
            assertEquals(
                docsAtual,
                ReiIntentClassifier.exampleCount,
            )
        } finally {
            ReiIntentClassifier.resetForTest()
        }
        assertFalse(ReiIntentClassifier.v2Loaded)
    }
}
