package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regras puras de fonte (B3/B4/B5/B6 rodada 2):
 * fonte unica em todas as formas, wiki so quando
 * precisa, termo explicito vencendo foco,
 * exclusao por fonte, rota privada e pesquisa
 * externa. Perguntas ja normalizadas, como o
 * cerebro entrega.
 */
class ReiFontesTest {

    @Test
    fun fonteUnicaTodasFormas() {
        val anilist = ReiFontes.FonteUnica.ANILIST
        val kitsu = ReiFontes.FonteUnica.KITSU
        assertEquals(
            anilist,
            ReiFontes.fonteUnica(
                "recomenda romance so anilist",
            ),
        )
        assertEquals(
            anilist,
            ReiFontes.fonteUnica(
                "recomenda romance so pelo anilist",
            ),
        )
        assertEquals(
            anilist,
            ReiFontes.fonteUnica(
                "usa so o anilist pra recomendar",
            ),
        )
        assertEquals(
            kitsu,
            ReiFontes.fonteUnica(
                "somente pelo kitsu recomenda romance",
            ),
        )
        assertEquals(
            kitsu,
            ReiFontes.fonteUnica(
                "apenas no kitsu recomenda romance",
            ),
        )
        assertEquals(
            ReiFontes.FonteUnica.WIKIPEDIA,
            ReiFontes.fonteUnica(
                "o que e isekai so pela wikipedia",
            ),
        )
        assertEquals(
            ReiFontes.FonteUnica.WIKIDATA,
            ReiFontes.fonteUnica(
                "somente pelo wikidata o que e isekai",
            ),
        )
        assertNull(
            ReiFontes.fonteUnica(
                "recomenda um romance curto",
            ),
        )
        assertNull(
            ReiFontes.fonteUnica(
                "nao so anilist, kitsu tambem",
            ),
        )
    }

    @Test
    fun precisaWikipediaHeldOut() {
        assertTrue(
            ReiFontes.precisaWikipedia(
                "quem e o autor do manga de berserk",
            ),
        )
        assertTrue(
            ReiFontes.precisaWikipedia(
                "em que ano saiu frieren",
            ),
        )
        assertTrue(
            ReiFontes.precisaWikipedia(
                "me explica isekai",
            ),
        )
        assertTrue(
            ReiFontes.precisaWikipedia(
                "quem fez frieren",
            ),
        )
        assertTrue(
            ReiFontes.precisaWikipedia("o que e isekai"),
        )
        assertFalse(
            ReiFontes.precisaWikipedia(
                "o que e bom pra assistir hoje",
            ),
        )
        assertFalse(
            ReiFontes.precisaWikipedia(
                "me recomenda um romance curto",
            ),
        )
        assertFalse(
            ReiFontes.precisaWikipedia(
                "quem criou voce",
            ),
        )
        assertFalse(
            ReiFontes.precisaWikipedia(
                "o que e isekai so pelo anilist",
            ),
        )
    }

    @Test
    fun exclusaoPorFonte() {
        val q = "o que e isekai sem wikipedia"
        assertTrue(
            ReiFontes.excluida(
                q, ReiFontes.FonteUnica.WIKIPEDIA,
            ),
        )
        assertFalse(
            ReiFontes.excluida(
                q, ReiFontes.FonteUnica.WIKIDATA,
            ),
        )
        assertTrue(ReiFontes.precisaWikipedia(q))
        val q2 = "o que e isekai sem wikidata"
        assertFalse(
            ReiFontes.excluida(
                q2, ReiFontes.FonteUnica.WIKIPEDIA,
            ),
        )
        assertTrue(
            ReiFontes.excluida(
                q2, ReiFontes.FonteUnica.WIKIDATA,
            ),
        )
        assertFalse(
            ReiFontes.precisaWikipedia(
                "o que e isekai sem wikipedia " +
                    "e sem wikidata",
            ),
        )
    }

    @Test
    fun termoWikiExplicitoVenceFoco() {
        assertEquals(
            "isekai",
            ReiFontes.termoWiki(
                "o que e isekai", "Frieren",
            ),
        )
        assertEquals(
            "berserk",
            ReiFontes.termoWiki(
                "quem e o autor do manga de berserk",
                "Frieren",
            ),
        )
        assertEquals(
            "frieren",
            ReiFontes.termoWiki(
                "em que ano saiu frieren", null,
            ),
        )
        assertEquals(
            "frieren",
            ReiFontes.termoWiki(
                "quem fez frieren", null,
            ),
        )
        assertEquals(
            "Frieren",
            ReiFontes.termoWiki(
                "quem e o autor desse manga",
                "Frieren",
            ),
        )
        assertNull(
            ReiFontes.termoWiki(
                "me recomenda um romance", null,
            ),
        )
    }

    @Test
    fun rotaPrivadaEPesquisaExterna() {
        assertTrue(
            ReiFontes.rotaPrivada(
                "quantos animes eu tenho na " +
                    "minha biblioteca",
            ),
        )
        assertTrue(
            ReiFontes.rotaPrivada(
                "quais sao meus favoritos",
            ),
        )
        assertTrue(
            ReiFontes.rotaPrivada(
                "o que voce lembra de mim",
            ),
        )
        assertFalse(
            ReiFontes.rotaPrivada(
                "recomenda romance de fora da " +
                    "biblioteca",
            ),
        )
        assertFalse(
            ReiFontes.pesquisaExternaAnime(
                "quantos animes eu tenho",
            ),
        )
        assertFalse(
            ReiFontes.pesquisaExternaAnime(
                "como adiciono um anime na lista",
            ),
        )
        assertFalse(
            ReiFontes.pesquisaExternaAnime(
                "o que e isekai",
            ),
        )
        assertTrue(
            ReiFontes.pesquisaExternaAnime(
                "me recomenda um romance curto",
            ),
        )
        assertTrue(
            ReiFontes.pesquisaExternaAnime(
                "witch hat atelier vale a pena",
            ),
        )
    }

    // Rodada 3 (Juiz/Rei/QA): fonte posposta,
    // negacao com janela maior, fato de titulo
    // fora da wiki, termo significado/historia/
    // ano, historico/favoritos soltos externos,
    // titulo de fato e detail sem biblioteca.
    @Test
    fun rodada3Fontes() {
        val anilist = ReiFontes.FonteUnica.ANILIST
        val kitsu = ReiFontes.FonteUnica.KITSU
        // Juiz 1: posposta, grupo da fonte.
        assertEquals(
            kitsu,
            ReiFontes.fonteUnica(
                "recomenda romance kitsu somente",
            ),
        )
        assertEquals(
            anilist,
            ReiFontes.fonteUnica(
                "recomenda romance anilist apenas",
            ),
        )
        assertEquals(
            ReiFontes.FonteUnica.WIKIPEDIA,
            ReiFontes.fonteUnica(
                "o que e isekai wikipedia somente",
            ),
        )
        // Negacao janela maior nao restringe.
        assertNull(
            ReiFontes.fonteUnica(
                "nao quero so anilist, kitsu tambem",
            ),
        )
        assertNull(
            ReiFontes.fonteUnica(
                "recomenda romance sem ser so kitsu",
            ),
        )
        assertNull(
            ReiFontes.fonteUnica(
                "nao e apenas kitsu, anilist tambem",
            ),
        )
        // Negacao em outra clausula nao apaga.
        assertEquals(
            anilist,
            ReiFontes.fonteUnica(
                "nao quero romance, so anilist",
            ),
        )
        // Juiz 3: fato de titulo nao e wiki.
        for (q in listOf(
            "quem e o protagonista de frieren",
            "quem e o personagem principal de frieren",
            "qual o estudio de frieren",
            "qual a nota de frieren",
            "sinopse de frieren",
        )) {
            assertFalse(
                "fato sem wiki: $q",
                ReiFontes.precisaWikipedia(q),
            )
        }
        assertTrue(
            ReiFontes.precisaWikipedia(
                "quem e o autor de frieren",
            ),
        )
        // Termo wiki significado/historia/ano.
        assertEquals(
            "isekai",
            ReiFontes.termoWiki(
                "qual o significado de isekai", null,
            ),
        )
        assertEquals(
            "frieren",
            ReiFontes.termoWiki(
                "qual a historia de frieren", null,
            ),
        )
        assertEquals(
            "frieren",
            ReiFontes.termoWiki(
                "qual o ano de lancamento de frieren",
                null,
            ),
        )
        assertEquals(
            "frieren",
            ReiFontes.termoWiki(
                "ano que saiu frieren", null,
            ),
        )
        assertTrue(
            ReiFontes.precisaWikipedia(
                "qual o significado de isekai",
            ),
        )
        // QA: genero historico/favoritos solto
        // nao e rota privada; da pessoa e.
        assertFalse(
            ReiFontes.rotaPrivada(
                "recomenda anime historico romance",
            ),
        )
        assertTrue(
            ReiFontes.pesquisaExternaAnime(
                "recomenda anime historico romance",
            ),
        )
        assertTrue(
            ReiFontes.rotaPrivada("meu historico"),
        )
        assertTrue(
            ReiFontes.rotaPrivada(
                "quais sao meus favoritos",
            ),
        )
        assertTrue(
            ReiFontes.rotaPrivada(
                "guarda que eu gosto de romance",
            ),
        )
        // Titulo de fato extraido ou null.
        assertEquals(
            "frieren",
            ReiFontes.tituloFato("nota de frieren"),
        )
        assertEquals(
            "frieren",
            ReiFontes.tituloFato(
                "comunidade de frieren sem kitsu",
            ),
        )
        assertEquals(
            "frieren",
            ReiFontes.tituloFato(
                "quem e o protagonista de frieren",
            ),
        )
        assertNull(
            ReiFontes.tituloFato(
                "me recomenda um anime bom",
            ),
        )
        assertNull(
            ReiFontes.tituloFato(
                "pesquisa no kitsu e me recomenda " +
                    "um romance de la",
            ),
        )
        // Detail sem status de biblioteca.
        assertEquals(
            "12 episódios · Série",
            ReiFontes.detalheSemBiblioteca(
                "12 episódios · Série · " +
                    "Já está na sua biblioteca",
            ),
        )
        assertEquals(
            "12 episódios · Série · Fonte: Kitsu",
            ReiFontes.detalheSemBiblioteca(
                "12 episódios · Série · " +
                    "Fora da sua biblioteca · " +
                    "Fonte: Kitsu",
            ),
        )
        assertNull(
            ReiFontes.detalheSemBiblioteca(
                "Já está na sua biblioteca",
            ),
        )
    }

    @Test
    fun fonteExclusivaNaoVazaEntreItensMulti() {
        val wiki = ReiFontes.FonteUnica.WIKIPEDIA
        val data = ReiFontes.FonteUnica.WIKIDATA
        val msg = "autor de berserk so da wikipedia; " +
            "autor de frieren so do wikidata; " +
            "autor de vinland"
        assertEquals(
            setOf(wiki, data),
            ReiFontes.fontesUnicas(msg),
        )
        assertEquals(
            wiki,
            ReiFontes.fonteUnicaItem(
                "autor de berserk so da wikipedia", msg,
            ),
        )
        assertEquals(
            data,
            ReiFontes.fonteUnicaItem(
                "autor de frieren so do wikidata", msg,
            ),
        )
        // Item neutro nao herda a primeira exclusiva.
        assertNull(
            ReiFontes.fonteUnicaItem(
                "autor de vinland", msg,
            ),
        )
        assertEquals(
            "",
            ReiFontes.sufixoFonteItem(
                "autor de vinland", msg,
            ),
        )
        assertTrue(
            ReiFontes.wikipediaPermitidaItem(
                "autor de vinland", msg,
            ),
        )
        assertTrue(
            ReiFontes.wikidataPermitidaItem(
                "autor de vinland", msg,
            ),
        )
        // Ordem global unica continua propagando.
        val global = "so da wikipedia autor de " +
            "berserk; autor de frieren"
        assertEquals(
            wiki,
            ReiFontes.fonteUnicaItem(
                "autor de frieren", global,
            ),
        )
        assertEquals(
            " so da Wikipedia",
            ReiFontes.sufixoFonteItem(
                "autor de frieren", global,
            ),
        )
        // Exclusao de outro item nao vaza pra item
        // com ordem propria.
        val exclusoes = "autor de berserk sem " +
            "wikipedia; autor de frieren sem wikidata"
        assertTrue(
            ReiFontes.wikipediaPermitidaItem(
                "autor de frieren sem wikidata",
                exclusoes,
            ),
        )
        assertFalse(
            ReiFontes.wikidataPermitidaItem(
                "autor de frieren sem wikidata",
                exclusoes,
            ),
        )
        // Fallback do item neutro nao e barrado
        // pela exclusiva de outro item.
        val mista = "recomenda romance so da " +
            "wikipedia; recomenda terror so do kitsu; " +
            "recomenda drama"
        assertTrue(
            ReiFontes.fallbackKitsuPermitidoItem(
                "recomenda drama", mista,
            ),
        )
        assertFalse(
            ReiFontes.fallbackKitsuPermitidoItem(
                "recomenda romance so da wikipedia",
                mista,
            ),
        )
        // Gate wiki da multi nao morre pela
        // exclusiva AniList de outro item.
        assertTrue(
            ReiFontes.precisaWikipedia(
                "recomenda romance so anilist; " +
                    "autor de berserk so da wikipedia",
            ),
        )
    }
}
