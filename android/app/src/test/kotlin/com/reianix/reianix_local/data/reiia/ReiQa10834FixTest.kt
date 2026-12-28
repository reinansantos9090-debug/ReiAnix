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
 * QA build 10834, held-outs dos itens 2/3/4:
 * privacidade allowlist de verdade (ultima
 * fala/foco so com prova publica), negacao
 * pos-verbo na clausula inteira + alegacao
 * falsa com sinonimos, exclusao de fonte
 * composta ("sem X nem Y") propagando no
 * multi. Frases exatas do QA + variantes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiQa10834FixTest {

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

    private fun falaRei(
        texto: String,
        cards: List<AiAnimeCard> = emptyList(),
    ) = listOf(
        ReiIaMessage("1", false, texto, cards = cards),
    )

    // 2) Privacidade: frases exatas do QA.
    @Test
    fun ultimaFalaPrivadaHeldOutNaoSai() {
        for (texto in listOf(
            "Guardei aqui na conversa: " +
                "voce gosta de Segredo Um",
            "Sua biblioteca: Segredo Um e " +
                "Segredo Dois",
            "Você terminou Segredo Um ontem " +
                "e deu nota 9",
            // Variantes do mesmo mecanismo.
            "Anotei que você prefere romance " +
                "curto, tipo Segredo Um",
            "Você terminou o anime Segredo " +
                "Um ontem, parabéns",
            "Seu anime preferido é Segredo Um",
            "Você está no episódio 5 de " +
                "Segredo Um, continua daí",
            "Segredo Um está na sua lista " +
                "de favoritos",
            "Lembrei aqui: sua nota pra " +
                "Segredo Um foi 9",
            "Oi, tudo bem por aí hoje?",
        )) {
            assertNull(
                texto,
                ReiContextoConversa
                    .ultimaFalaPermitida(
                        falaRei(texto),
                    ),
            )
        }
        // Prova publica continua saindo:
        // recomendacao, fato de anime e
        // capacidade generica segura.
        for (texto in listOf(
            "Indico romance: Horimiya e " +
                "Toradora, os dois são curtos",
            "Horimiya tem 13 episódios e " +
                "nota alta no AniList",
            "Consigo te ajudar a recomendar " +
                "anime, pesquisar nota e " +
                "explicar sinopse",
            "Sou o Rei, criado pela equipe " +
                "do Reinan, e consigo " +
                "recomendar anime pra você",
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
    fun focoSemProvaPublicaNaoSai() {
        // Foco privado sem rastro historico.
        assertNull(
            ReiContextoConversa
                .tituloFocoPermitido(
                    emptyList(), "Segredo Um",
                ),
        )
        // So apareceu em fala privada.
        assertNull(
            ReiContextoConversa
                .tituloFocoPermitido(
                    falaRei(
                        "Sua biblioteca: " +
                            "Segredo Um e " +
                            "Segredo Dois",
                    ),
                    "Segredo Um",
                ),
        )
        assertNull(
            ReiContextoConversa
                .tituloFocoPermitido(
                    falaRei(
                        "Você terminou Segredo " +
                            "Um ontem e deu nota 9",
                    ),
                    "Segredo Um",
                ),
        )
        // Prova publica: fala de recomendacao
        // do Rei, card publico e pedido de
        // anime da pessoa (titulo provado,
        // parente citado nao vaza junto).
        assertEquals(
            "Horimiya",
            ReiContextoConversa
                .tituloFocoPermitido(
                    falaRei(
                        "Indico romance: " +
                            "Horimiya e Toradora",
                    ),
                    "Horimiya",
                ),
        )
        assertEquals(
            "Witch Hat Atelier",
            ReiContextoConversa
                .tituloFocoPermitido(
                    listOf(
                        ReiIaMessage(
                            "u1", true,
                            "Witch Hat Atelier " +
                                "minha irmã queria " +
                                "assistir vale " +
                                "apena?",
                        ),
                        ReiIaMessage(
                            "a1", false,
                            "vale a pena sim: é " +
                                "um mangá muito " +
                                "elogiado",
                        ),
                    ),
                    "Witch Hat Atelier",
                ),
        )
        // Pessoa citando em posse privada
        // nao prova o titulo.
        assertNull(
            ReiContextoConversa
                .tituloFocoPermitido(
                    listOf(
                        ReiIaMessage(
                            "u1", true,
                            "Segredo Um tá nos " +
                                "meus favoritos?",
                        ),
                    ),
                    "Segredo Um",
                ),
            )
    }

    @Test
    fun promptNaoLevaFalaPrivadaHeldOut() {
        for (fala in listOf(
            "Guardei aqui na conversa: " +
                "segredo guardado aqui",
            "Sua biblioteca: Segredo Um e " +
                "Segredo Dois",
            "Você terminou Segredo Um ontem " +
                "e deu nota 9",
        )) {
            val prompts = mutableListOf<String>()
            val session = ReiIaSession(
                focusTitle = "Segredo Um",
                history = falaRei(fala),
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
                fala,
                prompts.joinToString("\n")
                    .contains("Segredo"),
            )
        }
    }

    // 3) Negacao clausula inteira + sinonimos.
    @Test
    fun negacaoPosVerboClausulaInteira() {
        for (q in listOf(
            "favorita aquele anime de romance " +
                "que eu te falei ontem, " +
                "Horimiya, não",
            "favorita Horimiya de jeito nenhum",
            "favorita Horimiya de forma nenhuma",
            "adiciona Horimiya aos favoritos " +
                "nem pensar",
            "remove Toradora dos favoritos " +
                "de maneira nenhuma",
            "desfavorita Horimiya, não quero",
            "favorita Horimiya, esquece isso",
            "de jeito nenhum favorita Horimiya",
            "favorita Horimiya não mesmo",
        )) {
            val n = ReiRespostaCurta.norm(q)
            assertTrue(q, ReiAcao.acaoNegada(n))
            assertNull(q, ReiAcao.pedido(n))
            assertTrue(
                q,
                ReiAcao.acaoFavoritoNegada(n),
            )
        }
        // Positivo e negacao de outra
        // clausula/titulo continuam acao.
        for (q in listOf(
            "favorita Horimiya pra mim",
            "não esquece de favoritar Horimiya",
            "não quero romance, favorita " +
                "Horimiya",
            "favorita Horimiya, não Toradora",
        )) {
            val n = ReiRespostaCurta.norm(q)
            assertFalse(q, ReiAcao.acaoNegada(n))
            assertNotNull(q, ReiAcao.pedido(n))
        }
        // Multi-clausula: rabo negado nao
        // prepara; acao positiva ao lado de
        // outro pedido negado prepara.
        assertNull(
            ReiAcao.clausulaAcao(
                ReiRespostaCurta.norm(
                    "favorita aquele anime de " +
                        "romance que eu te falei " +
                        "ontem, Horimiya, não e " +
                        "recomenda um romance",
                ),
            ),
        )
        assertEquals(
            "favorita horimiya",
            ReiAcao.clausulaAcao(
                ReiRespostaCurta.norm(
                    "favorita Horimiya e não " +
                        "recomenda romance",
                ),
            ),
        )
    }

    @Test
    fun negadaHeldOutNaoChamaProvedor() {
        for (q in listOf(
            "favorita Obra Local 1 de jeito " +
                "nenhum",
            "favorita aquele anime de romance " +
                "que eu te falei ontem, " +
                "Obra Local 1, não",
        )) {
            val prompts = mutableListOf<String>()
            val r = ask(
                ReiIaBrainHarnessTest
                    .FakeGateway(),
                prompts,
                "Deixei preparado, confirma aí.",
                q,
            )
            assertNull(q, r.acaoPreparada)
            assertTrue(q, prompts.isEmpty())
            assertFalse(
                q,
                r.text.contains("preparado"),
            )
        }
    }

    @Test
    fun alegacaoFalsaSinonimosSaiLegitimoFica() {
        for (texto in listOf(
            "Deixei preparado, confirma aí.",
            "Tá nos favoritos já.",
            "Já tá nos favoritos, pode deixar.",
            "Marquei como favorito pra você.",
            "Entrou pros favoritos agora.",
            "Saiu dos favoritos, pronto.",
            "Ação pronta, clica no botão de " +
                "confirmar.",
        )) {
            val limpo = ReiAcao.semAlegacaoAcao(
                texto,
            )
            assertFalse(
                texto,
                limpo.contains(
                    "favorito", true,
                ) && limpo.contains("já", true),
            )
            assertFalse(
                texto,
                limpo.contains(
                    "preparado", true,
                ),
            )
            assertFalse(
                texto,
                limpo.contains(
                    "confirma aí", true,
                ),
            )
        }
        // Legitimo/markdown preservados.
        val md = "## Indico\n" +
            "- **Horimiya**: romance curto\n" +
            "- Toradora: comédia boa\n" +
            "Horimiya é um dos favoritos do " +
            "público. Ainda não favoritei " +
            "nada por você. Posso preparar " +
            "pra você confirmar, se quiser."
        assertEquals(
            md,
            ReiAcao.semAlegacaoAcao(md),
        )
        // Clausula legitima da mesma frase
        // fica, so a alegacao sai.
        val misto = ReiAcao.semAlegacaoAcao(
            "- **Horimiya**: tá nos " +
                "favoritos já, indico pelo " +
                "romance curto.",
        )
        assertTrue(misto.contains("Horimiya"))
        assertTrue(misto.contains("romance"))
        assertFalse(
            misto.contains("favoritos já"),
        )
    }

    // 4) Fonte: exclusao composta e multi.
    @Test
    fun exclusaoCompostaFechaTodas() {
        val wiki = ReiFontes.FonteUnica.WIKIPEDIA
        val data = ReiFontes.FonteUnica.WIKIDATA
        val ani = ReiFontes.FonteUnica.ANILIST
        val kit = ReiFontes.FonteUnica.KITSU
        for ((q, fontes) in listOf(
            "o que e isekai sem wikipedia " +
                "nem wikidata" to
                listOf(wiki, data),
            "recomenda romance sem anilist " +
                "nem kitsu" to listOf(ani, kit),
            "recomenda romance sem kitsu " +
                "nem anilist" to listOf(ani, kit),
            "nao quero wikipedia nem " +
                "wikidata nem anilist" to
                listOf(wiki, data, ani),
            "recomenda sem anilist, kitsu " +
                "nem wikipedia" to
                listOf(ani, kit, wiki),
            "nem anilist nem kitsu, recomenda" to
                listOf(ani, kit),
        )) {
            for (f in fontes) {
                assertTrue(
                    "$q / $f",
                    ReiFontes.excluida(q, f),
                )
            }
        }
        // Uma so continua excluindo so ela;
        // fonte citada com outro verbo nao
        // entra na exclusao.
        assertTrue(
            ReiFontes.excluida(
                "o que e isekai sem wikipedia",
                wiki,
            ),
        )
        assertFalse(
            ReiFontes.excluida(
                "o que e isekai sem wikipedia",
                data,
            ),
        )
        assertFalse(
            ReiFontes.excluida(
                "sem wikipedia, recomenda pelo " +
                    "wikidata",
                data,
            ),
        )
        assertFalse(
            ReiFontes.precisaWikipedia(
                "o que e isekai sem wikipedia " +
                    "nem wikidata",
            ),
        )
        assertTrue(
            ReiFontes.precisaWikipedia(
                "o que e isekai sem wikipedia",
            ),
        )
    }

    @Test
    fun exclusaoCompostaPropagaNoMulti() {
        val toda = "o que e isekai sem " +
            "wikipedia nem wikidata " +
            "recomenda romance"
        assertEquals(
            " sem Wikipedia sem Wikidata",
            ReiFontes.sufixoFonteItem(
                "recomenda romance", toda,
            ),
        )
        assertFalse(
            ReiFontes.wikipediaPermitidaItem(
                "recomenda romance", toda,
            ),
        )
        assertFalse(
            ReiFontes.wikidataPermitidaItem(
                "recomenda romance", toda,
            ),
        )
        val todaAni = "recomenda romance sem " +
            "anilist nem kitsu indica comedia"
        assertEquals(
            " sem AniList sem Kitsu",
            ReiFontes.sufixoFonteItem(
                "indica comedia", todaAni,
            ),
        )
        assertFalse(
            ReiFontes.fallbackAniListPermitidoItem(
                "indica comedia", todaAni,
            ),
        )
        assertFalse(
            ReiFontes.fallbackKitsuPermitidoItem(
                "indica comedia", todaAni,
            ),
        )
    }

    @Test
    fun brainSemWikipediaNemWikidataNaoConsulta() {
        val prompts = mutableListOf<String>()
        val wiki = mutableListOf<Pair<String, String>>()
        ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts, "Resposta sem wiki.",
            "o que e isekai sem Wikipedia " +
                "nem Wikidata",
            wiki = wiki,
        )
        assertTrue(
            "wiki=$wiki",
            wiki.isEmpty(),
        )
        // Controle: sem so uma, a outra entra.
        val prompts2 = mutableListOf<String>()
        val wiki2 =
            mutableListOf<Pair<String, String>>()
        ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts2, "Resposta com wiki.",
            "o que e isekai sem Wikipedia",
            wiki = wiki2,
        )
        assertTrue(
            "wiki=$wiki2",
            wiki2.all { it.second == "wikidata" },
        )
    }

    @Test
    fun brainMultiSemAniListNemKitsuSemCards() {
        val prompts = mutableListOf<String>()
        val r = ask(
            ReiIaBrainHarnessTest.FakeGateway(),
            prompts,
            "1. Indico romance. " +
                "2. Indico comédia.",
            "1. recomenda romance sem AniList " +
                "nem Kitsu 2. indica comédia",
        )
        assertTrue(
            "cards=${r.cards.map { it.title }}",
            r.cards.none {
                ReiFontes.cardEhAniList(it) ||
                    ReiFontes.cardEhKitsu(it)
            },
        )
    }
}
