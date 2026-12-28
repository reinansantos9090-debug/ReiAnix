package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Memoria pesquisavel do Rei: ranking BM25 em Kotlin puro
 * (sem FTS5/biblioteca nova; teto de 50 fatos nao pede
 * indice em banco). Acento nao pode esconder fato, frase
 * citada inteira vence, e empate nao apaga nada.
 */
class ReiMemorySearchTest {

    private val fatos = listOf(
        "gosta de animes de ação",
        "gosta de romance escolar",
        "já terminou Frieren",
        "prefere anime dublado",
        "gosta de comédia romântica",
    )

    @Test
    fun acentoNaoEscondeFato() {
        val hits = ReiMemorySearch.rank("acao", fatos)
        assertEquals(
            "gosta de animes de ação",
            hits.first().text,
        )
    }

    @Test
    fun fraseCitadaVenceTermoSolto() {
        val winner = ReiMemorySearch.clearWinner(
            "romance escolar", fatos,
        )
        assertEquals(
            "gosta de romance escolar",
            winner?.text,
        )
    }

    @Test
    fun termoGenericoEmpatadoNaoApaga() {
        // "gosta" e stopword; sem termo de conteudo nao
        // ha vencedor e nada e apagado no chute.
        assertNull(
            ReiMemorySearch.clearWinner("gosta", fatos),
        )
        assertTrue(
            ReiMemorySearch.rank("gosta", fatos)
                .isEmpty(),
        )
    }

    @Test
    fun prefixoAchaVarianteDaPalavra() {
        val hits = ReiMemorySearch.rank(
            "romantico", fatos,
        )
        assertTrue(hits.isNotEmpty())
        assertEquals(
            "gosta de comédia romântica",
            hits.first().text,
        )
    }

    @Test
    fun semCorrespondenciaDevolveVazio() {
        assertTrue(
            ReiMemorySearch.rank("terror espacial", fatos)
                .isEmpty(),
        )
        assertNull(
            ReiMemorySearch.clearWinner(
                "terror espacial", fatos,
            ),
        )
    }

    @Test
    fun fatoUnicoRelevanteEOVencedor() {
        val winner = ReiMemorySearch.clearWinner(
            "Frieren", fatos,
        )
        assertEquals("já terminou Frieren", winner?.text)
    }
}
