package com.reianix.reianix_local.data.reiia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Neural pequeno: pesos int8 do asset, sem classificador. */
class ReiNeuralTest {
    @Test
    fun pesosCarregamEClassificam() {
        val candidates = listOf(
            File("src/main/assets/reiia/rei_neural_int8.bin"),
            File("app/src/main/assets/reiia/rei_neural_int8.bin"),
            File(
                "android/app/src/main/assets/reiia/" +
                    "rei_neural_int8.bin",
            ),
        )
        val file = candidates.firstOrNull { it.exists() }
        assertTrue("asset neural nao encontrado", file != null)
        assertEquals(279758L, file!!.length())
        ReiNeural.loadBytes(file.readBytes())
        try {
            assertTrue(ReiNeural.loaded)
            val rec = ReiNeural.classify(
                "me recomenda um anime de romance",
            )
            assertEquals(ReiIntent.RECOMENDACAO, rec.intent)
            val nota = ReiNeural.classify(
                "qual a nota de Frieren na comunidade",
            )
            assertEquals(ReiIntent.COMUNIDADE, nota.intent)
            // Genero solto nunca confiante.
            assertFalse(ReiNeural.classify("romance").isConfident)
        } finally {
            ReiNeural.resetForTest()
        }
    }
}
