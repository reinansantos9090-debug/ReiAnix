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
 * QA build 10839, variantes B1-B4:
 * progresso pessoal estrutural nao sai,
 * cancelamento de rabo amplo nao prepara,
 * alegacao de favorito/lista limpa e
 * fonte "nem pensar"/exclusiva/com.
 * Frases exatas do QA pelo fluxo real.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiQa10839FixTest {

    private fun ask(
        gw: ReiIaBrainHarnessTest.FakeGateway,
        prompts: MutableList<String>,
        resposta: String,
        q: String,
        session: ReiIaSession = ReiIaSession(),
        wiki: MutableList<Pair<String, String>>? =
            null,
    ) = runBlocking {
        ReiIaBrain(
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
        ).reply(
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
        )
        return gw
    }

    // B1) Progresso/parado/episodio pessoal.
    @Test
    fun progressoPessoalNaoSai() {
        val rei = listOf(
            "Segredo Um continua parado no " +
                "episódio 5 desde ontem, quer " +
                "retomar esse anime?",
            "Você está no episódio 5 de " +
                "Segredo Um, quer retomar?",
            "Segredo Um ficou parado na " +
                "temporada 2 desse anime.",
        )
        for (texto in rei) {
            val hist = listOf(
                ReiIaMessage("1", false, texto),
            )
            assertNull(
                texto,
                ReiContextoConversa
                    .ultimaFalaPermitida(hist),
            )
            assertNull(
                texto,
                ReiContextoConversa
                    .tituloFocoPermitido(
                        hist, "Segredo Um",
                    ),
            )
            assertFalse(
                texto,
                ReiContextoConversa
                    .resumoMinimo(
                        hist, "e aquele anime?",
                        "Segredo Um",
                    ).contains("Segredo"),
            )
            // Fluxo real: prompt sem o fato.
            val prompts = mutableListOf<String>()
            ask(
                ReiIaBrainHarnessTest
                    .FakeGateway(),
                prompts,
                "Porque sim, com motivo.",
                "por que?",
                ReiIaSession(
                    focusTitle = "Segredo Um",
                    history = hist,
                ),
            )
            assertTrue(prompts.isNotEmpty())
            assertFalse(
                prompts.joinToString("\n")
                    .contains("Segredo"),
            )
        }
        // Fala da pessoa com progresso nao
        // prova foco nem entra no resumo.
        val pessoa = listOf(
            ReiIaMessage(
                "1", true,
                "parei no episódio 5 de " +
                    "Segredo Um, esse anime " +
                    "é bom?",
            ),
        )
        assertNull(
            ReiContextoConversa
                .tituloFocoPermitido(
                    pessoa, "Segredo Um",
                ),
        )
        assertFalse(
            ReiContextoConversa.resumoMinimo(
                pessoa, "e aquele anime?",
                "Segredo Um",
            ).contains("Segredo"),
        )
        // Publico continua saindo.
        assertNotNull(
            ReiContextoConversa
                .ultimaFalaPermitida(
                    listOf(
                        ReiIaMessage(
                            "1", false,
                            "Indico romance: " +
                                "Horimiya, é " +
                                "curto e leve.",
                        ),
                    ),
                ),
        )
    }

    // B2) Cancelamento de rabo amplo.
    @Test
    fun cancelamentoRaboAmplo() {
        for (q in listOf(
            "favorita Horimiya, cancela aí",
            "favorita Horimiya, esquece aí",
            "favorita Horimiya, mudei de ideia",
            "favorita Horimiya, deixa isso " +
                "pra lá",
            "favorita Horimiya, não quero mais",
        )) {
            val n = ReiIaBrain
                .normalizeInformal(q)
            assertTrue(q, ReiAcao.acaoNegada(n))
            assertNull(q, ReiAcao.pedido(n))
            val prompts = mutableListOf<String>()
            val r = ask(
                gwHorimiya(), prompts,
                "Deixei preparado, confirma aí.",
                q,
            )
            assertNull(q, r.acaoPreparada)
            assertTrue(q, prompts.isEmpty())
        }
        assertNull(
            ReiAcao.clausulaAcao(
                ReiIaBrain.normalizeInformal(
                    "favorita Horimiya, " +
                        "cancela aí e " +
                        "recomenda romance",
                ),
            ),
        )
        // Preservado: outro objeto nao cancela.
        val prompts = mutableListOf<String>()
        val r = ask(
            gwHorimiya(), prompts,
            "Resposta do provedor.",
            "não quero romance, favorita " +
                "Horimiya",
        )
        assertNotNull(r.acaoPreparada)
        assertEquals(
            "Horimiya", r.acaoPreparada?.titulo,
        )
    }

    // B3) Alegacao limpa no turno simples.
    @Test
    fun alegacaoFavoritoLimpa() {
        for (alegacao in listOf(
            "Horimiya agora é um dos seus " +
                "favoritos.",
            "Horimiya ficou como favorito.",
            "Pronto, Horimiya nos favoritos.",
            "Horimiya já entrou na sua lista.",
        )) {
            val limpo = ReiAcao
                .semAlegacaoAcao(alegacao)
            assertFalse(
                "$alegacao -> $limpo",
                limpo.contains("favorito", true),
            )
            assertFalse(
                "$alegacao -> $limpo",
                limpo.contains("sua lista", true),
            )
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
                r.text.contains("favorito", true),
            )
            assertFalse(
                "$alegacao -> ${r.text}",
                r.text.contains("sua lista", true),
            )
        }
        // Legitimo publico fica.
        val prompts = mutableListOf<String>()
        val r = ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts,
            "Horimiya é um dos favoritos " +
                "do público e entrou na " +
                "lista dos mais vistos.",
            "o que você acha de Horimiya?",
        )
        assertTrue(
            r.text,
            r.text.contains(
                "favoritos do público",
            ),
        )
    }

    // B4) Nem pensar + fonte exclusiva/com.
    @Test
    fun fonteNemPensarExclusiva() {
        val wikiF = ReiFontes.FonteUnica.WIKIPEDIA
        val dataF = ReiFontes.FonteUnica.WIKIDATA
        val aniF = ReiFontes.FonteUnica.ANILIST
        val q = "o que é isekai, Wikipedia e " +
            "Wikidata nem pensar"
        val n = ReiIaBrain.normalizeInformal(q)
        assertTrue(ReiFontes.excluida(n, wikiF))
        assertTrue(ReiFontes.excluida(n, dataF))
        assertFalse(ReiFontes.precisaWikipedia(n))
        val prompts = mutableListOf<String>()
        val wiki =
            mutableListOf<Pair<String, String>>()
        ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts, "Resposta sem wiki.", q,
            wiki = wiki,
        )
        assertTrue("wiki=$wiki", wiki.isEmpty())

        for (frase in listOf(
            "recomenda romance exclusivamente " +
                "pelo AniList",
            "recomenda romance só com AniList",
            "recomenda romance só usando o " +
                "AniList",
            "recomenda romance AniList " +
                "exclusivamente",
        )) {
            val nn = ReiIaBrain
                .normalizeInformal(frase)
            assertEquals(
                frase, aniF,
                ReiFontes.fonteUnica(nn),
            )
        }
    }
}
