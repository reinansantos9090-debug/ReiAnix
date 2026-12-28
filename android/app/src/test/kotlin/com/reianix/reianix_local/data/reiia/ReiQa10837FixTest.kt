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
 * QA build 10837, bloqueantes B1-B4:
 * capacidade nao contorna fato pessoal,
 * negacao/cancelamento no norm real do
 * cerebro (sem pontuacao), alegacao de
 * acao limpa tambem no turno simples e
 * exclusao de fonte composta posposta/
 * adjacente. Frases exatas do QA +
 * held-out, sempre pelo fluxo real
 * (ReiIaBrain.reply / normalizeInformal).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiQa10837FixTest {

    private fun brain(
        gw: ReiIaBrainHarnessTest.FakeGateway,
        prompts: MutableList<String>,
        resposta: String,
        wiki: MutableList<Pair<String, String>>? =
            null,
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
        wikiAsk = { termo, fonte ->
            wiki?.add(termo to fonte)
            "Fato da wiki sobre $termo."
        },
    )

    private fun ask(
        gw: ReiIaBrainHarnessTest.FakeGateway,
        prompts: MutableList<String>,
        resposta: String,
        q: String,
        session: ReiIaSession = ReiIaSession(),
        wiki: MutableList<Pair<String, String>>? =
            null,
    ) = runBlocking {
        brain(gw, prompts, resposta, wiki).reply(
            q, ReiIaPersonality.AMIGAVEL,
            session, emptyList(), true,
        )
    }

    private fun gwHorimiya():
        ReiIaBrainHarnessTest.FakeGateway {
        val gw =
            ReiIaBrainHarnessTest.FakeGateway()
        gw.local = listOf(
            AiAnimeCard(
                1, "Horimiya", 2021,
                listOf("Romance"), "8.1",
            ),
            AiAnimeCard(
                2, "Toradora", 2008,
                listOf("Romance"), "8.0",
            ),
        )
        return gw
    }

    private fun falaRei(texto: String) = listOf(
        ReiIaMessage("1", false, texto),
    )

    // B1) Capacidade nao contorna fato.
    @Test
    fun capacidadeComFatoPessoalNaoSai() {
        for (texto in listOf(
            "Consigo recomendar anime. " +
                "Seu anime preferido é " +
                "Segredo Um e você odeia " +
                "Toradora.",
            "Eu recomendo: sua biblioteca " +
                "tem Segredo Um e Segredo Dois.",
            "Posso te ajudar a escolher: " +
                "Segredo Um é o anime que " +
                "você acabou ontem e sua " +
                "nota foi 9.",
            "Segredo Um foi o anime que " +
                "você maratonou ontem",
            "O anime que você mais ama é " +
                "Segredo Um",
            // Held-out do mesmo mecanismo.
            "Posso recomendar romance. " +
                "Você maratonou Segredo Um " +
                "ontem.",
            "Consigo ajudar: seu favorito " +
                "é Segredo Um",
            "Eu recomendo segredo um pra " +
                "voce",
            "Indico anime: você acabou " +
                "Segredo Um ontem",
        )) {
            assertNull(
                texto,
                ReiContextoConversa
                    .ultimaFalaPermitida(
                        falaRei(texto),
                    ),
            )
            assertNull(
                texto,
                ReiContextoConversa
                    .tituloFocoPermitido(
                        falaRei(texto),
                        "Segredo Um",
                    ),
            )
            assertFalse(
                texto,
                ReiContextoConversa
                    .resumoMinimo(
                        falaRei(texto),
                        "e aquele anime?",
                        "Segredo Um",
                    ).contains("Segredo"),
            )
        }
        // Capacidade pura e recomendacao
        // publica continuam saindo.
        for (texto in listOf(
            "Consigo te ajudar a recomendar " +
                "anime, pesquisar nota e " +
                "explicar sinopse",
            "Sou o Rei, criado pela equipe " +
                "do Reinan, e consigo " +
                "recomendar anime pra você",
            "Oi, consigo te ajudar a " +
                "escolher um anime",
            "Indico romance: Horimiya e " +
                "Toradora, os dois são curtos",
        )) {
            assertNotNull(
                texto,
                ReiContextoConversa
                    .ultimaFalaPermitida(
                        falaRei(texto),
                    ),
            )
        }
    }

    @Test
    fun promptNaoLevaCapacidadeComFato() {
        val prompts = mutableListOf<String>()
        val session = ReiIaSession(
            focusTitle = "Segredo Um",
            history = falaRei(
                "Consigo recomendar anime. " +
                    "Seu anime preferido é " +
                    "Segredo Um e você odeia " +
                    "Toradora.",
            ),
        )
        ask(
            ReiIaBrainHarnessTest
                .FakeGateway(),
            prompts,
            "Porque sim, com motivo.",
            "por que?", session,
        )
        assertTrue(prompts.isNotEmpty())
        assertFalse(
            prompts.joinToString("\n")
                .contains("Segredo"),
        )
    }

    // B2) Negacao/cancelamento no norm real.
    @Test
    fun negacaoNoNormDoCerebro() {
        for (q in listOf(
            "favorita Horimiya, esquece isso",
            "favorita Horimiya, deixa pra lá",
            "favorita Horimiya, cancela isso",
            "de forma alguma favorita Horimiya",
            "de hipótese alguma favorita " +
                "Horimiya",
            // Held-out.
            "favorita Horimiya, desconsidera " +
                "isso",
            "em hipótese alguma favorita " +
                "Horimiya",
            "favorita Horimiya deixa quieto",
        )) {
            val n = ReiIaBrain
                .normalizeInformal(q)
            assertTrue(q, ReiAcao.acaoNegada(n))
            assertNull(q, ReiAcao.pedido(n))
            assertTrue(
                q,
                ReiAcao.acaoFavoritoNegada(n),
            )
            val prompts = mutableListOf<String>()
            val r = ask(
                gwHorimiya(), prompts,
                "Deixei preparado, confirma aí.",
                q,
            )
            assertNull(q, r.acaoPreparada)
            assertTrue(q, prompts.isEmpty())
            assertFalse(
                q,
                r.text.contains("preparado,"),
            )
        }
        // Preservados: negacao de outro
        // objeto/titulo nao bloqueia.
        for (q in listOf(
            "não quero romance, favorita " +
                "Horimiya",
            "favorita Horimiya, não Toradora",
        )) {
            val n = ReiIaBrain
                .normalizeInformal(q)
            assertFalse(q, ReiAcao.acaoNegada(n))
            assertNotNull(q, ReiAcao.pedido(n))
            val prompts = mutableListOf<String>()
            val r = ask(
                gwHorimiya(), prompts,
                "Resposta do provedor.", q,
            )
            assertNotNull(q, r.acaoPreparada)
            assertEquals(
                q, "Horimiya",
                r.acaoPreparada?.titulo,
            )
            assertTrue(q, prompts.isEmpty())
        }
        // Multi-clausula pelo norm real.
        assertNull(
            ReiAcao.clausulaAcao(
                ReiIaBrain.normalizeInformal(
                    "favorita Horimiya, " +
                        "esquece isso e " +
                        "recomenda romance",
                ),
            ),
        )
        assertNotNull(
            ReiAcao.clausulaAcao(
                ReiIaBrain.normalizeInformal(
                    "não quero romance, " +
                        "favorita Horimiya e " +
                        "recomenda comédia",
                ),
            ),
        )
    }

    // B3) Alegacao limpa no turno simples.
    @Test
    fun alegacaoTurnoSimplesLimpa() {
        val alegacoes = listOf(
            "Adicionei Horimiya pra você.",
            "Deixei Horimiya nos favoritos.",
            "Coloquei Horimiya nos favoritos.",
            "Deixei Horimiya como favorito.",
            "Coloquei Horimiya como favorito.",
            "Horimiya foi favoritado.",
            "Horimiya já está entre seus " +
                "favoritos.",
            "Horimiya agora faz parte dos " +
                "favoritos.",
            "É só confirmar no botão.",
        )
        for (alegacao in alegacoes) {
            val limpo = ReiAcao
                .semAlegacaoAcao(alegacao)
            assertFalse(
                alegacao,
                limpo.contains(
                    "favorito", true,
                ),
            )
            assertFalse(
                alegacao,
                limpo.contains(
                    "confirmar no botão", true,
                ),
            )
            // Turno simples real: provedor
            // alega, nenhuma acao local, a
            // alegacao sai e o legitimo fica.
            val prompts = mutableListOf<String>()
            val r = ask(
                ReiIaBrainHarnessTest
                    .FakeGateway(),
                prompts,
                alegacao + " Indico Toradora " +
                    "pelo romance curto.",
                "o que você acha de Horimiya?",
            )
            assertNull(alegacao, r.acaoPreparada)
            assertTrue(
                "$alegacao -> ${r.text}",
                r.text.contains("Toradora"),
            )
            assertFalse(
                "$alegacao -> ${r.text}",
                r.text.contains(
                    "favorito", true,
                ),
            )
            assertFalse(
                "$alegacao -> ${r.text}",
                r.text.contains(
                    "confirmar no botão", true,
                ),
            )
            assertFalse(
                "$alegacao -> ${r.text}",
                r.text.contains(
                    "adicionei", true,
                ),
            )
        }
        // Legitimo publico e negacao honesta
        // ficam no turno simples.
        val prompts = mutableListOf<String>()
        val r = ask(
            ReiIaBrainHarnessTest
                .FakeGateway(),
            prompts,
            "Horimiya é um dos favoritos " +
                "do público. Ainda não " +
                "favoritei nada por você. " +
                "Posso preparar pra você " +
                "confirmar, se quiser.",
            "o que você acha de Horimiya?",
        )
        assertTrue(
            r.text,
            r.text.contains(
                "favoritos do público",
            ),
        )
        assertTrue(
            r.text,
            r.text.contains(
                "Ainda não favoritei",
            ),
        )
    }

    // B4) Exclusao de fonte composta.
    @Test
    fun fonteExclusaoCompostaReal() {
        val wikiF = ReiFontes.FonteUnica.WIKIPEDIA
        val dataF = ReiFontes.FonteUnica.WIKIDATA
        val aniF = ReiFontes.FonteUnica.ANILIST
        val kitF = ReiFontes.FonteUnica.KITSU
        for (q in listOf(
            "o que é isekai sem Wikipedia " +
                "nem de Wikidata",
            "o que é isekai sem " +
                "Wikipedia/Wikidata",
            "o que é isekai, tira Wikipedia " +
                "e Wikidata",
            "o que é isekai, Wikipedia e " +
                "Wikidata não",
        )) {
            val n = ReiIaBrain
                .normalizeInformal(q)
            assertTrue(q, ReiFontes.excluida(n, wikiF))
            assertTrue(q, ReiFontes.excluida(n, dataF))
            assertFalse(
                q,
                ReiFontes.precisaWikipedia(n),
            )
            val prompts = mutableListOf<String>()
            val wiki =
                mutableListOf<Pair<String, String>>()
            ask(
                ReiIaBrainHarnessTest
                    .FakeGateway(),
                prompts, "Resposta sem wiki.",
                q, wiki = wiki,
            )
            assertTrue("$q wiki=$wiki", wiki.isEmpty())
        }
        // Held-out AniList/Kitsu.
        val nAni = ReiIaBrain.normalizeInformal(
            "recomenda romance sem AniList/Kitsu",
        )
        assertTrue(ReiFontes.excluida(nAni, aniF))
        assertTrue(ReiFontes.excluida(nAni, kitF))
        val nTira = ReiIaBrain.normalizeInformal(
            "recomenda romance, tira AniList " +
                "e Kitsu",
        )
        assertTrue(ReiFontes.excluida(nTira, aniF))
        assertTrue(ReiFontes.excluida(nTira, kitF))
        // Preservado: so a Wikipedia sai, o
        // Wikidata continua entrando.
        val q = "o que é isekai sem " +
            "Wikipedia, recomenda pelo Wikidata"
        val n = ReiIaBrain.normalizeInformal(q)
        assertTrue(ReiFontes.excluida(n, wikiF))
        assertFalse(ReiFontes.excluida(n, dataF))
        val prompts = mutableListOf<String>()
        val wiki =
            mutableListOf<Pair<String, String>>()
        ask(
            ReiIaBrainHarnessTest
                .FakeGateway(),
            prompts, "Resposta com wiki.",
            q, wiki = wiki,
        )
        assertTrue("wiki=$wiki", wiki.isNotEmpty())
        assertTrue(
            "wiki=$wiki",
            wiki.all { it.second == "wikidata" },
        )
    }
}
