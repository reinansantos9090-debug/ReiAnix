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

    @Test
    fun resumoPreservaUltimaNegacaoERestricao() {
        val historico = (1..8).map { i ->
            ReiIaMessage(
                id = "rei-$i",
                fromUser = false,
                text = "Anime numero $i de romance " +
                    "leve, otima opcao de anime. " +
                    "x".repeat(300),
            )
        } + ReiIaMessage(
            id = "user-ultima",
            fromUser = true,
            text = "Não quero nada triste",
        )
        val resumo = ReiContextoConversa.resumoMinimo(
            historico,
            perguntaAtual = "e agora?",
            focoTitulo = null,
        )
        assertTrue(resumo, resumo.length <= 2200)
        assertTrue(
            resumo,
            resumo.startsWith("Contexto da conversa:"),
        )
        assertTrue(
            resumo,
            resumo.contains("Não quero nada triste"),
        )
        // Restricao antiga, fora das ultimas 6
        // falas, tambem nao some do resumo.
        val antiga = listOf(
            ReiIaMessage(
                id = "user-0",
                fromUser = true,
                text = "sem spoiler, por favor",
            ),
        ) + historico.dropLast(1)
        val resumoAntigo = ReiContextoConversa
            .resumoMinimo(
                antiga,
                perguntaAtual = "e agora?",
                focoTitulo = null,
            )
        assertTrue(resumoAntigo, resumoAntigo.length <= 2200)
        assertTrue(
            resumoAntigo,
            resumoAntigo.contains("sem spoiler"),
        )
    }

    @Test
    fun restricaoSemVocabularioEntra() {
        val historico = listOf(
            ReiIaMessage(
                id = "user-1",
                fromUser = true,
                text = "Não quero nada triste",
            ),
        )
        val resumo = ReiContextoConversa.resumoMinimo(
            historico,
            perguntaAtual = "me indica algo?",
            focoTitulo = null,
        )
        assertTrue(resumo, resumo.contains("nada triste"))
    }

    @Test
    fun marcadorPrivadoNaoEntra() {
        val historico = listOf(
            ReiIaMessage(
                id = "user-1",
                fromUser = true,
                text = "Não quero que mexa na minha " +
                    "biblioteca",
            ),
            ReiIaMessage(
                id = "user-2",
                fromUser = true,
                text = "sem spoiler, guarda na minha " +
                    "memoria",
            ),
        )
        val resumo = ReiContextoConversa.resumoMinimo(
            historico,
            perguntaAtual = "me indica algo?",
            focoTitulo = null,
        )
        assertFalse(resumo, resumo.contains("biblioteca"))
        assertFalse(resumo, resumo.contains("memoria"))
    }
}
