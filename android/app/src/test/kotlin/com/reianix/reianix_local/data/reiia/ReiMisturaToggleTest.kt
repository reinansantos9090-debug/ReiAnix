package com.reianix.reianix_local.data.reiia

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frente 4 UI: toggle da mistura so no reiTest. Padrao desligado
 * (= normal) e fora do reiTest nunca ativa, mesmo ligado.
 * Teste JVM manual (regra do AGENTS.md): nao dispara sozinho.
 */
class ReiMisturaToggleTest {

    @After
    fun reset() {
        ReiMisturaToggle.definir(false)
    }

    @Test
    fun `padrao desligado e o normal mesmo no reiTest`() {
        ReiMisturaToggle.definir(false)
        assertFalse(ReiMisturaToggle.ativa("reiTest"))
    }

    @Test
    fun `ligado so ativa no reiTest`() {
        ReiMisturaToggle.definir(true)
        assertTrue(ReiMisturaToggle.ativa("reiTest"))
        assertFalse(ReiMisturaToggle.ativa("release"))
        assertFalse(ReiMisturaToggle.ativa("debug"))
        assertFalse(ReiMisturaToggle.ativa("benchmark"))
    }

    @Test
    fun `desligar volta ao normal`() {
        ReiMisturaToggle.definir(true)
        ReiMisturaToggle.definir(false)
        assertFalse(ReiMisturaToggle.ativa("reiTest"))
    }
}
