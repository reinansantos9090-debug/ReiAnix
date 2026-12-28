package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pacote C / Frente B: harness do fuzzy externo
 * (FuzzyKot atras do toggle Experimentos, reiTest).
 * A lib entra no classpath de teste; a chamada segue
 * por reflexao, igual ao aparelho. Se a lib sumir do
 * classpath ou a API mudar, score() = null e este
 * harness reprova em vez de fingir que testou.
 */
class ReiFuzzyExternoTest {

    private fun final(needle: String, title: String): Int =
        ReiFuzzyExterno.combinar(
            AiLibraryGateway.titleScore(needle, title),
            ReiFuzzyExterno.score(needle, title),
        )

    @Test
    fun `typo naruto shipuden acha naruto shippuden`() {
        val externo = ReiFuzzyExterno.score(
            "naruto shipuden", "naruto shippuden",
        )
        assertNotNull("FuzzyKot fora do classpath", externo)
        assertTrue("externo=$externo", externo!! >= 80)
        assertTrue(
            "final=${final("naruto shipuden", "naruto shippuden")}",
            final("naruto shipuden", "naruto shippuden") >= 45,
        )
    }

    @Test
    fun `typo solo leving acha solo leveling`() {
        val externo = ReiFuzzyExterno.score(
            "solo leving", "solo leveling",
        )
        assertNotNull("FuzzyKot fora do classpath", externo)
        assertTrue("externo=$externo", externo!! >= 80)
        assertTrue(
            "final=${final("solo leving", "solo leveling")}",
            final("solo leving", "solo leveling") >= 45,
        )
    }

    @Test
    fun `externo generoso nao sequestra boruto`() {
        // Ratio puro pontua alto aqui; o portao nao pode
        // criar candidato de onde o motor atual deu 0.
        assertTrue(final("naruto", "boruto") < 45)
        assertEquals(0, ReiFuzzyExterno.combinar(0, 100))
        assertEquals(30, ReiFuzzyExterno.combinar(30, 100))
    }

    @Test
    fun `resgate so na faixa quase candidata com teto`() {
        assertEquals(60, ReiFuzzyExterno.combinar(40, 95))
        assertEquals(40, ReiFuzzyExterno.combinar(40, 80))
        // Candidato ja dentro: impulso limitado a +15.
        assertEquals(65, ReiFuzzyExterno.combinar(50, 100))
        assertEquals(100, ReiFuzzyExterno.combinar(90, 100))
    }

    @Test
    fun `sem lib ou desligado e o caminho normal`() {
        assertEquals(37, ReiFuzzyExterno.combinar(37, null))
        assertEquals(0, ReiFuzzyExterno.combinar(0, null))
    }
}
