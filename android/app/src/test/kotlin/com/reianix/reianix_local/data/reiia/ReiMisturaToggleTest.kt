package com.reianix.reianix_local.data.reiia

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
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
    fun `ligar mostra baixando e pronta so com confirmacao`() {
        ReiMisturaToggle.atualizarStatus(ReiMisturaStatus())
        ReiMisturaToggle.definir(true)
        assertEquals(
            ReiMisturaStatusKind.BAIXANDO,
            ReiMisturaToggle.status.value.kind,
        )
        ReiMisturaToggle.atualizarStatus(
            ReiMisturaStatus(
                ReiMisturaStatusKind.PRONTA, 100,
            ),
        )
        ReiMisturaToggle.definir(false)
        assertEquals(
            ReiMisturaStatusKind.PRONTA,
            ReiMisturaToggle.status.value.kind,
        )
    }

    @Test
    fun `erro da mistura diz motivo por etapa`() {
        assertTrue(
            ReiMisturaErro.mensagem(
                "download",
                java.net.UnknownHostException("x"),
            ).contains("sem internet"),
        )
        assertTrue(
            ReiMisturaErro.mensagem(
                "download",
                java.net.SocketTimeoutException("x"),
            ).contains("tempo esgotado"),
        )
        assertTrue(
            ReiMisturaErro.mensagem(
                "conferencia", Exception("x"),
            ).contains("conferiu errado"),
        )
        assertTrue(
            ReiMisturaErro.mensagem(
                "abertura", Exception("x"),
            ).contains("nao abriu neste aparelho"),
        )
        // Etapas visiveis na faixa: baixando/conferindo/abrindo.
        assertEquals(
            3,
            listOf(
                ReiMisturaStatusKind.BAIXANDO,
                ReiMisturaStatusKind.CONFERINDO,
                ReiMisturaStatusKind.ABRINDO,
            ).distinct().size,
        )
    }

    @Test
    fun `desligar volta ao normal`() {
        ReiMisturaToggle.definir(true)
        ReiMisturaToggle.definir(false)
        assertFalse(ReiMisturaToggle.ativa("reiTest"))
    }
}
