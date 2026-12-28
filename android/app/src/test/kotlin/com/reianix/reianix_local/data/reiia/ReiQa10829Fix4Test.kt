package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * QA build 10829, 4 bloqueantes: teto de
 * mensagem, privacidade da ultima fala/foco,
 * acao sem botao real (multi/2a/negacao
 * pos-verbo) e fonte exclusiva incompleta
 * (card AniList sem "Fonte: AniList",
 * Wikipedia/Wikidata propagando no multi).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiQa10829Fix4Test {

    private fun brain(
        gw: ReiIaBrainHarnessTest.FakeGateway,
        prompts: MutableList<String>,
        resposta: String,
    ) = ReiIaBrain(
        gw,
        ReiIaKnowledge(
            RuntimeEnvironment.getApplication(),
        ),
        kiloAsk = { pergunta ->
            prompts += pergunta
            resposta
        },
        kiloOnline = { true },
    )

    private fun ask(
        gw: ReiIaBrainHarnessTest.FakeGateway,
        prompts: MutableList<String>,
        resposta: String,
        q: String,
        session: ReiIaSession = ReiIaSession(),
    ) = runBlocking {
        brain(gw, prompts, resposta).reply(
            q, ReiIaPersonality.AMIGAVEL,
            session, emptyList(), true,
        )
    }

    // 1) Teto: mensagem multi/detalhe nao
    // perde itens finais em 4000.
    @Test
    fun tetoMensagemIgualTetoMultiMaximo() {
        assertEquals(
            ReiRespostaCurta.TETO_CHARS_MULTI_MAX,
            ReiIaHistoryWindow.MAX_TEXT,
        )
        assertTrue(
            ReiIaHistoryWindow.MAX_TEXT >=
                ReiRespostaCurta.TETO_CHARS_DETALHE,
        )
        val itens = (1..8).joinToString("\n") {
            "$it. " + "resposta longa ".repeat(90) +
                "fim-do-item-$it"
        }
        assertTrue(itens.length > 4000)
        val capped = ReiIaHistoryWindow.capMessage(
            ReiIaMessage("m", false, itens),
        )
        assertEquals(itens, capped.text)
        assertTrue(
            capped.text.contains("fim-do-item-8"),
        )
        val detalhe = "detalhe ".repeat(1900) +
            "fim-do-detalhe"
        assertTrue(
            detalhe.length in 15001..16000,
        )
        assertEquals(
            detalhe,
            ReiIaHistoryWindow.capMessage(
                ReiIaMessage("d", false, detalhe),
            ).text,
        )
    }

    // 2) Privacidade: ultima fala/foco so com
    // allowlist.
    @Test
    fun ultimaFalaEFocoPrivadosNaoSaem() {
        val historico = listOf(
            ReiIaMessage(
                "1", false,
                "Seus favoritos sao: Segredo Um " +
                    "e Segredo Dois",
                cards = listOf(
                    AiAnimeCard(10, "Segredo Um"),
                    AiAnimeCard(11, "Segredo Dois"),
                ),
            ),
        )
        assertNull(
            ReiContextoConversa
                .ultimaFalaPermitida(historico),
        )
        assertNull(
            ReiContextoConversa
                .tituloFocoPermitido(
                    historico, "Segredo Um",
                ),
        )
        val publico = listOf(
            ReiIaMessage(
                "2", false,
                "Indico romance: Horimiya e " +
                    "Toradora",
                cards = listOf(
                    AiAnimeCard(
                        0, "Horimiya",
                        aniListId = 1,
                    ),
                ),
            ),
        )
        assertNotNull(
            ReiContextoConversa
                .ultimaFalaPermitida(publico),
        )
        assertEquals(
            "Horimiya",
            ReiContextoConversa
                .tituloFocoPermitido(
                    publico, "Horimiya",
                ),
        )
        // Foco de card publico do turno sai;
        // de card local da biblioteca, nao.
        assertEquals(
            "Toradora",
            ReiContextoConversa
                .tituloFocoPermitido(
                    emptyList(), "Toradora",
                    listOf(
                        AiAnimeCard(
                            0, "Toradora",
                            aniListId = 2,
                        ),
                    ),
                ),
        )
        assertNull(
            ReiContextoConversa
                .tituloFocoPermitido(
                    emptyList(), "Segredo Um",
                    listOf(
                        AiAnimeCard(10, "Segredo Um"),
                    ),
                ),
        )
        // Memoria guardada tambem nao sai.
        val memoria = listOf(
            ReiIaMessage(
                "3", false,
                "Guardei na memoria que voce " +
                    "gosta de Segredo Tres",
            ),
        )
        assertNull(
            ReiContextoConversa
                .ultimaFalaPermitida(memoria),
        )
    }

    @Test
    fun promptNaoLevaFavoritosDaUltimaFala() {
        val prompts = mutableListOf<String>()
        val session = ReiIaSession(
            focusTitle = "Segredo Um",
            history = listOf(
                ReiIaMessage(
                    "1", false,
                    "Seus favoritos sao: " +
                        "Segredo Um e Segredo Dois",
                    cards = listOf(
                        AiAnimeCard(10, "Segredo Um"),
                    ),
                ),
            ),
        )
        ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts, "Porque sim, com motivo.",
            "por que?", session,
        )
        assertTrue(prompts.isNotEmpty())
        assertFalse(
            prompts.joinToString("\n")
                .contains("Segredo"),
        )
    }

    // 3) Acao: negacao pos-verbo, clausula
    // multi, alegacao sem botao.
    @Test
    fun negacaoPosVerboNaoPreparaAcao() {
        assertNull(
            ReiAcao.pedido("favorita horimiya nao"),
        )
        assertNull(
            ReiAcao.pedido(
                "adiciona horimiya aos " +
                    "favoritos nao",
            ),
        )
        assertNull(
            ReiAcao.pedido(
                "remove toradora dos favoritos nao",
            ),
        )
        assertNull(
            ReiAcao.pedido("favorita nao"),
        )
        assertNull(
            ReiAcao.pedido(
                "desfavorita horimiya nunca",
            ),
        )
        assertTrue(
            ReiAcao.acaoNegada(
                "favorita horimiya nao",
            ),
        )
        // Positivo continua preparando.
        assertEquals(
            "horimiya",
            ReiAcao.pedido(
                "favorita horimiya pra mim",
            )!!.termo,
        )
        assertEquals(
            "horimiya",
            ReiAcao.pedido(
                "nao esquece de favoritar horimiya",
            )!!.termo,
        )
        assertEquals(
            "favorita horimiya",
            ReiAcao.clausulaAcao(
                "favorita horimiya e recomenda " +
                    "um romance",
            ),
        )
        assertEquals(
            "remove toradora dos favoritos",
            ReiAcao.clausulaAcao(
                "recomenda romance, depois remove " +
                    "toradora dos favoritos",
            ),
        )
        assertNull(
            ReiAcao.clausulaAcao(
                "favorita horimiya nao e recomenda " +
                    "romance",
            ),
        )
        val limpo = ReiAcao.semAlegacaoAcao(
            "Preparei, confirma no botão. " +
                "Indico Horimiya pelo romance. " +
                "Já favoritei pra você.",
        )
        assertFalse(limpo.contains("Preparei"))
        assertFalse(limpo.contains("favoritei"))
        assertTrue(limpo.contains("Horimiya"))
    }

    @Test
    fun multiClausulaPreparaComBotaoReal() {
        val prompts = mutableListOf<String>()
        val r = ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts,
            "Preparei, confirma no botão. " +
                "Indico um romance curto e fofo.",
            "favorita Obra Local 1 e recomenda " +
                "um romance",
        )
        assertNotNull(r.acaoPreparada)
        assertEquals(
            "Obra Local 1", r.acaoPreparada!!.titulo,
        )
        assertTrue(
            r.text.contains(
                "Preparei pra favoritar " +
                    "Obra Local 1",
            ),
        )
        assertFalse(
            r.text.contains("Preparei, confirma"),
        )
        assertTrue(
            r.cards.any { it.title == "Obra Local 1" },
        )
    }

    @Test
    fun segundaAcaoNumeradaSemAlegacaoSemBotao() {
        val prompts = mutableListOf<String>()
        val r = ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts,
            "3. Indico um romance curto.",
            "1. favorita Obra Local 1\n" +
                "2. favorita Obra Local 2\n" +
                "3. recomenda um romance",
        )
        assertNotNull(r.acaoPreparada)
        assertEquals(
            "Obra Local 1", r.acaoPreparada!!.titulo,
        )
        assertTrue(
            r.text.contains(
                "Preparei pra favoritar " +
                    "Obra Local 1",
            ),
        )
        assertFalse(
            r.text.contains(
                "Preparei pra favoritar " +
                    "Obra Local 2",
            ),
        )
        assertTrue(
            r.text.contains("seguro por enquanto"),
        )
    }

    @Test
    fun negadaSimplesNaoChamaProvedor() {
        val prompts = mutableListOf<String>()
        val r = ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts, "Preparei, confirma no botão.",
            "favorita Obra Local 1 não",
        )
        assertNull(r.acaoPreparada)
        assertTrue(prompts.isEmpty())
        assertFalse(r.text.contains("Preparei pra"))
    }

    // 4) Fonte: card AniList real e wiki
    // propagando entre itens.
    @Test
    fun cardAniListSemTextoFonteEhAniList() {
        val ani = AiAnimeCard(
            0, "Horimiya",
            detail = "13 episódios · TV · " +
                "Fora da sua biblioteca\n" +
                "Sinopse do AniList (em inglês): x",
            aniListId = 21698,
        )
        assertTrue(ReiFontes.cardEhAniList(ani))
        assertFalse(ReiFontes.cardEhKitsu(ani))
        val semId = ani.copy(aniListId = null)
        assertTrue(ReiFontes.cardEhAniList(semId))
        val kitsu = AiAnimeCard(
            0, "Toradora",
            detail = "Fonte: Kitsu · 25 episódios",
        )
        assertTrue(ReiFontes.cardEhKitsu(kitsu))
        assertFalse(ReiFontes.cardEhAniList(kitsu))
        val local = AiAnimeCard(7, "Obra Local 7")
        assertFalse(ReiFontes.cardPublico(local))
        // Filtro "sem AniList" tira o card real.
        val filtrados = listOf(ani, kitsu, local)
            .filter { !ReiFontes.cardEhAniList(it) }
        assertEquals(
            listOf("Toradora", "Obra Local 7"),
            filtrados.map { it.title },
        )
    }

    @Test
    fun wikipediaPropagaEntreItensMulti() {
        val soWiki = "o que e isekai so wikipedia " +
            "recomenda romance"
        assertEquals(
            " so da Wikipedia",
            ReiFontes.sufixoFonteItem(
                "recomenda romance", soWiki,
            ),
        )
        assertEquals(
            ReiFontes.FonteUnica.WIKIPEDIA,
            ReiFontes.fonteUnica(
                ReiRespostaCurta.norm(
                    "recomenda romance" +
                        ReiFontes.sufixoFonteItem(
                            "recomenda romance",
                            soWiki,
                        ),
                ),
            ),
        )
        assertFalse(
            ReiFontes.wikidataPermitidaItem(
                "recomenda romance", soWiki,
            ),
        )
        val semWiki = "recomenda romance sem " +
            "wikipedia indica comedia"
        assertEquals(
            " sem Wikipedia",
            ReiFontes.sufixoFonteItem(
                "indica comedia", semWiki,
            ),
        )
        assertFalse(
            ReiFontes.wikipediaPermitidaItem(
                "indica comedia", semWiki,
            ),
        )
        assertTrue(
            ReiFontes.excluida(
                ReiRespostaCurta.norm(
                    "indica comedia" +
                        ReiFontes.sufixoFonteItem(
                            "indica comedia",
                            semWiki,
                        ),
                ),
                ReiFontes.FonteUnica.WIKIPEDIA,
            ),
        )
        val soWikidata = "pesquisa frieren so do " +
            "wikidata recomenda romance"
        assertEquals(
            " so do Wikidata",
            ReiFontes.sufixoFonteItem(
                "recomenda romance", soWikidata,
            ),
        )
        val semWikidata = "recomenda romance sem " +
            "wikidata"
        assertFalse(
            ReiFontes.wikidataPermitidaItem(
                "indica comedia", semWikidata,
            ),
        )
        // Item com fonte propria manda nele.
        assertEquals(
            "",
            ReiFontes.sufixoFonteItem(
                "recomenda romance so do kitsu",
                soWiki,
            ),
        )
        // Sem ordem, sem sufixo: complementar
        // continua livre.
        assertEquals(
            "",
            ReiFontes.sufixoFonteItem(
                "recomenda romance",
                "recomenda romance indica comedia",
            ),
        )
    }

    @Test
    fun multiSemAniListNaoTrazCardAniList() {
        val prompts = mutableListOf<String>()
        val r = ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts,
            "1. Indico romance. 2. Indico comédia.",
            "1. recomenda romance sem AniList " +
                "2. indica comédia",
        )
        assertTrue(
            "cards=${r.cards.map { it.title }}",
            r.cards.none {
                ReiFontes.cardEhAniList(it)
            },
        )
    }
}
