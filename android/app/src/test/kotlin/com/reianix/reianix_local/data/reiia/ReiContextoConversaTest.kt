package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiContextoConversaTest {

    @Test
    fun respostaCurtaContinuaPerguntaPublicaAnterior() {
        val historico = listOf(
            ReiIaMessage(
                id = "rei-1",
                fromUser = false,
                text = "Quer que eu indique outro anime?",
            ),
            ReiIaMessage(
                id = "user-1",
                fromUser = true,
                text = "Sim",
            ),
        )

        val resumo = ReiContextoConversa.resumoMinimo(
            historico,
            perguntaAtual = "pode ser",
            focoTitulo = null,
        )

        assertTrue(resumo, resumo.contains("Rei: Quer que eu indique outro anime?"))
        assertTrue(resumo, resumo.contains("Pessoa: Sim"))
    }

    @Test
    fun respostaCurtaNaoLiberaPerguntaPrivada() {
        val historico = listOf(
            ReiIaMessage(
                id = "rei-1",
                fromUser = false,
                text = "Quer guardar essa preferência sobre anime na memória?",
            ),
            ReiIaMessage(
                id = "user-1",
                fromUser = true,
                text = "Sim",
            ),
        )

        val resumo = ReiContextoConversa.resumoMinimo(
            historico,
            perguntaAtual = "o que voce lembra?",
            focoTitulo = null,
        )

        assertFalse(resumo, resumo.contains("Pessoa: Sim"))
        assertFalse(resumo, resumo.contains("guardar essa preferência"))
    }

    @Test
    fun respostaSoltaSemPerguntaAnteriorNaoEntraNoResumo() {
        val historico = listOf(
            ReiIaMessage(
                id = "user-1",
                fromUser = true,
                text = "Gostei",
            ),
        )

        val resumo = ReiContextoConversa.resumoMinimo(
            historico,
            perguntaAtual = "e agora?",
            focoTitulo = null,
        )

        assertTrue(resumo.isEmpty())
    }
}
