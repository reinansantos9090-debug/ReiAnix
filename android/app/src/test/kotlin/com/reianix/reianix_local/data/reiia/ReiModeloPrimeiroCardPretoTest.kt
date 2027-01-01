package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Modelo primeiro + card preto (Reinan
 * 2026-12-28): opiniao de titulo citado e
 * recomendacao simples respondem direto no
 * provedor sem ferramenta antes, card preto
 * junto da resposta e identidade resolvida
 * depois na corrida AniList/Kitsu/Shikimori.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiModeloPrimeiroCardPretoTest {

    private fun brain(
        gw: ReiIaBrainHarnessTest.FakeGateway,
        orcamentoDiretoMs: Long = 7_000L,
        kiloAsk: suspend (String) -> String?,
    ) = ReiIaBrain(
        gw,
        ReiIaKnowledge(
            RuntimeEnvironment.getApplication(),
        ),
        kiloAsk = kiloAsk,
        kiloOnline = { true },
        orcamentoDiretoMs = orcamentoDiretoMs,
    )

    @Test
    fun tituloCitadoProvedorSemBuscaAntesCardPreto() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val prompts = mutableListOf<String>()
        var chamadasGatewayNaChamada = -1
        val r = runBlocking {
            brain(gw) { pergunta ->
                prompts += pergunta
                chamadasGatewayNaChamada =
                    gw.calls.size
                "Vale sim: e uma comedia " +
                    "romantica de guerra mental " +
                    "muito bem escrita, com " +
                    "personagens orgulhosos " +
                    "demais pra confessar. " +
                    "Ritmo leve e final de " +
                    "temporada satisfatorio."
            }.reply(
                "Kaguya-sama: Love is War é bom?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(1, prompts.size)
        assertEquals(
            "provedor antes de qualquer busca",
            0, chamadasGatewayNaChamada,
        )
        assertTrue(
            "sem gateway no turno direto: " +
                gw.calls,
            gw.calls.isEmpty(),
        )
        // Contrato Grupo 3: opiniao direta
        // em 2 a 3 frases medias, sem
        // inventar (prompt novo).
        assertTrue(
            prompts.single()
                .contains("2 a 3 frases médias"),
        )
        assertTrue(
            prompts.single()
                .contains("Nunca invente"),
        )
        assertEquals(
            2, r.text.count { it == '.' },
        )
        assertEquals(1, r.cards.size)
        val card = r.cards.single()
        // Titulo da pergunta original:
        // hifen, dois-pontos e caixa como
        // escritos (item 7).
        assertEquals(
            "Kaguya-sama: Love is War",
            card.title,
        )
        assertEquals(0L, card.animeId)
        assertNull(card.aniListId)
        assertNull(card.coverUrl)
        assertTrue(card.ehPlaceholderRei())
    }

    @Test
    fun recomendacaoDiretaQuantidadeENegritos() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val prompts = mutableListOf<String>()
        val r = runBlocking {
            brain(gw) { pergunta ->
                prompts += pergunta
                "Um **romance leve** que " +
                    "**vale muito a pena**, sem " +
                    "**spoiler**: vai de " +
                    "**Horimiya (2021)**, " +
                    "romance leve e direto ao " +
                    "ponto. E **Fruits Basket**, " +
                    "mais emocional e com " +
                    "familia no centro. " +
                    "**Toradora** fica pra " +
                    "depois."
            }.reply(
                "recomenda 2 animes",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertTrue(
            "sem gateway: " + gw.calls,
            gw.calls.isEmpty(),
        )
        assertTrue(
            prompts.single()
                .contains("exatamente 2"),
        )
        assertTrue(
            prompts.single().contains("negrito"),
        )
        assertTrue(
            "tamanho curto controlado: " +
                prompts.single(),
            prompts.single()
                .contains("2 a 3 frases médias"),
        )
        assertEquals(
            listOf("Horimiya", "Fruits Basket"),
            r.cards.map { it.title },
        )
        assertEquals(2021, r.cards[0].year)
        assertTrue(
            r.cards.all { it.ehPlaceholderRei() },
        )
    }

    @Test
    fun fonteExclusivaNaoEntraNoDireto() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val prompts = mutableListOf<String>()
        runBlocking {
            brain(gw) { pergunta ->
                prompts += pergunta
                "Resposta com dado da fonte."
            }.reply(
                "recomenda 2 animes de romance " +
                    "so do AniList",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertTrue(
            "ferramenta buscou: " + gw.calls,
            gw.calls.any {
                it.startsWith("recomendarAniList")
            },
        )
        assertTrue(
            prompts.single()
                .contains("Dados de ferramenta"),
        )
    }

    @Test
    fun privadaNaoEntraNoDiretoNemProvedor() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val prompts = mutableListOf<String>()
        runBlocking {
            brain(gw) { pergunta ->
                prompts += pergunta
                "nao devia chamar"
            }.reply(
                "recomenda um anime da minha " +
                    "biblioteca",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertTrue(
            "privada sem provedor: $prompts",
            prompts.isEmpty(),
        )
        assertTrue(gw.calls.isNotEmpty())
    }

    @Test
    fun acaoMultiNaoEntraNoDireto() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val r = runBlocking {
            brain(gw) {
                "Preparei e recomendo romance."
            }.reply(
                "favorita Horimiya e recomenda " +
                    "romance",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertTrue(
            "multi com acao busca ferramenta: " +
                gw.calls,
            gw.calls.isNotEmpty(),
        )
        assertFalse(
            r.cards.any { it.ehPlaceholderRei() },
        )
    }

    @Test
    fun provedorFalhaCaiNoCaminhoFerramenta() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        var chamadas = 0
        val r = runBlocking {
            brain(gw) {
                chamadas++
                if (chamadas == 1) {
                    null
                } else {
                    "Resposta depois da busca."
                }
            }.reply(
                "Horimiya é bom?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(2, chamadas)
        assertTrue(
            "buscou titulo citado: " + gw.calls,
            gw.calls.any {
                it.startsWith("buscarAniList")
            },
        )
        assertEquals(
            "Resposta depois da busca.",
            r.text,
        )
        assertTrue(r.cards.isNotEmpty())
        assertFalse(
            r.cards.any { it.ehPlaceholderRei() },
        )
    }

    @Test
    fun kaguyaCasaRomajiPeloTituloIngles() {
        val romaji = "Kaguya-sama wa " +
            "Kokurasetai: Tensai-tachi no " +
            "Renai Zunousen"
        // Casamento por token: primeiro igual
        // + metade dos significativos.
        assertTrue(
            AiLibraryGateway
                .casamentoPlaceholder(
                    "Kaguya Sama Love Is War",
                    romaji,
                ),
        )
        // Score de alias da perna AniList:
        // ingles casa exato mesmo com card
        // exibindo romaji.
        assertTrue(
            AiLibraryGateway.aliasScore(
                "Kaguya Sama Love Is War",
                listOf(
                    romaji,
                    "Kaguya-sama: Love Is War",
                ),
                emptyList(),
            ) >= 0.60,
        )
        val escolhido = AiLibraryGateway
            .escolherCandidatoPlaceholder(
                "Kaguya Sama Love Is War",
                listOf(
                    AiAnimeCard(
                        0, "Love Hina",
                        aniListId = 1,
                    ),
                    AiAnimeCard(
                        0, romaji,
                        year = 2019,
                        aniListId = 101921,
                        coverUrl =
                            "https://cdn.example/k.jpg",
                        coverUrls = listOf(
                            "https://cdn.example/k.jpg",
                        ),
                    ),
                ),
            )
        assertEquals(101921, escolhido?.aniListId)
        // Temporada divergente nao casa.
        assertFalse(
            AiLibraryGateway
                .casamentoPlaceholder(
                    "Horimiya Season 2",
                    "Horimiya",
                ),
        )
        // Ano conhecido divergente nao casa.
        assertFalse(
            AiLibraryGateway
                .casamentoPlaceholder(
                    "Horimiya", "Horimiya",
                    anoBuscado = 2021,
                    anoCandidato = 1999,
                ),
        )
    }

    @Test
    fun corridaGatesEPrimeiroCertoVence() {
        // Gates derivados da pergunta: sem
        // Kitsu fecha Kitsu e Shikimori.
        val q = "recomenda romance sem kitsu"
        assertFalse(
            ReiFontes.fallbackKitsuPermitido(q),
        )
        assertFalse(
            ReiFontes.shikimoriPermitido(q),
        )
        assertTrue(
            ReiFontes.fallbackAniListPermitido(q),
        )
        val placeholder = AiAnimeCard(
            0, "Horimiya", year = 2021,
        )
        var aniChamadas = 0
        var kitsuChamadas = 0
        var shikiChamadas = 0
        // So Kitsu ligado: outras pernas null
        // nem sao chamadas.
        val soKitsu = runBlocking {
            AiLibraryGateway
                .resolverPlaceholderCorrida(
                    placeholder,
                    aniList = null,
                    kitsu = {
                        kitsuChamadas++
                        AiAnimeCard(
                            0, "Horimiya",
                            year = 2021,
                            detail = "Fonte: Kitsu",
                            coverUrl =
                                "https://cdn.example/h.jpg",
                            coverUrls = listOf(
                                "https://cdn.example/h.jpg",
                            ),
                        )
                    },
                    shikimori = null,
                )
        }
        assertEquals(1, kitsuChamadas)
        assertEquals(0, aniChamadas)
        assertEquals(0, shikiChamadas)
        assertEquals(
            "https://cdn.example/h.jpg",
            soKitsu.coverUrl,
        )
        // Shikimori rapido + identidade dentro
        // da graca: identidade vence e herda
        // a capa se vier sem.
        val identidade = runBlocking {
            AiLibraryGateway
                .resolverPlaceholderCorrida(
                    placeholder,
                    aniList = {
                        delay(60)
                        AiAnimeCard(
                            0, "Horimiya",
                            year = 2021,
                            aniListId = 124080,
                        )
                    },
                    kitsu = null,
                    shikimori = {
                        ReiShikimoriCover.CapaShikimori(
                            "https://shikimori.example/h.jpg",
                            ratingNaoAdultoConfirmado =
                                false,
                        )
                    },
                    gracaShikimoriMs = 500,
                )
        }
        assertEquals(124080, identidade.aniListId)
        assertEquals(
            "https://shikimori.example/h.jpg",
            identidade.coverUrl,
        )
        // Identidade lenta alem da graca:
        // capa do Shikimori veste o
        // placeholder sem segurar a tela.
        val soCapa = runBlocking {
            AiLibraryGateway
                .resolverPlaceholderCorrida(
                    placeholder,
                    aniList = {
                        delay(5_000)
                        AiAnimeCard(
                            0, "Horimiya",
                            aniListId = 124080,
                        )
                    },
                    kitsu = null,
                    shikimori = {
                        ReiShikimoriCover.CapaShikimori(
                            "https://shikimori.example/h.jpg",
                            ratingNaoAdultoConfirmado =
                                true,
                        )
                    },
                    gracaShikimoriMs = 80,
                )
        }
        assertNull(soCapa.aniListId)
        assertEquals(
            "https://shikimori.example/h.jpg",
            soCapa.coverUrl,
        )
        // Adulto bloqueado: identidade volta
        // sem capa.
        val adulto = runBlocking {
            AiLibraryGateway
                .resolverPlaceholderCorrida(
                    placeholder,
                    aniList = {
                        AiAnimeCard(
                            0, "Horimiya",
                            genres = listOf("Hentai"),
                            aniListId = 1,
                            coverUrl =
                                "https://cdn.example/x.jpg",
                            coverUrls = listOf(
                                "https://cdn.example/x.jpg",
                            ),
                        )
                    },
                    kitsu = null,
                    shikimori = {
                        ReiShikimoriCover.CapaShikimori(
                            "https://shikimori.example/x.jpg",
                            ratingNaoAdultoConfirmado =
                                true,
                        )
                    },
                )
        }
        assertNull(adulto.coverUrl)
        assertTrue(adulto.coverUrls.isEmpty())
        // Card local nunca e placeholder.
        assertFalse(
            AiAnimeCard(7, "Horimiya")
                .ehPlaceholderRei(),
        )
    }

    @Test
    fun barreiraDiretoSoSimples() {
        val perguntas = listOf(
            "recomenda anime curto de romance",
            "recomenda um filme",
            "recomenda anime parecido com Demon Slayer",
            "recomenda anime sem final triste",
            "recomenda anime dublado pouco conhecido",
            "recomenda anime de 2020 bem avaliado",
            "recomenda anime fora da biblioteca",
            "recomenda anime da minha biblioteca",
            "não recomenda anime de romance",
            "consegue recomendar um anime?",
            "Horimiya tem dublagem, é bom?",
            "segundo o pessoal, Horimiya é bom?",
            "qual o anime de maior nota?",
            "recomenda um que eu ainda não vi",
            "recomenda parecido com os que eu já vi",
            "recomenda um anime e salva o primeiro",
            "recomenda um anime e abre o primeiro",
        )
        for (q in perguntas) {
            val gw = ReiIaBrainHarnessTest.FakeGateway()
            val r = runBlocking {
                brain(gw) {
                    "Vai de **Horimiya**, vale sim."
                }.reply(
                    q, ReiIaPersonality.AMIGAVEL,
                    ReiIaSession(), emptyList(), true,
                )
            }
            assertFalse(
                "nao direto: $q -> ${r.cards}",
                r.cards.any { it.ehPlaceholderRei() },
            )
        }
        // Opiniao pura continua direta.
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val r = runBlocking {
            brain(gw) { "Vale sim, e otimo." }.reply(
                "Horimiya é bom?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertTrue(gw.calls.isEmpty())
        assertTrue(r.cards.single().ehPlaceholderRei())
    }

    @Test
    fun quantidadeOitoInstrucaoEscala() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val prompts = mutableListOf<String>()
        val titulos = (1..8).joinToString(" ") {
            "**Obra Numero $it** motivo curto."
        }
        val r = runBlocking {
            brain(gw) { pergunta ->
                prompts += pergunta
                titulos
            }.reply(
                "recomenda 8 animes",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(
            "cards=" + r.cards.map { it.title } +
                " prompt=" + prompts,
            8, r.cards.size,
        )
        assertTrue(prompts.single().contains("exatamente 8"))
        assertTrue(prompts.single().contains("sem explicar titulo a titulo"))
        assertFalse(
            prompts.single().contains("3 a 6 frases no total"),
        )
    }

    @Test
    fun diretoFalhaPermiteUmaRecuperacaoLimitadaDepoisDaPesquisa() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        // Card confirmado com genero/nota: apos a
        // falha total, o fallback local responde a
        // opiniao com ele (build 10927), sem texto
        // tecnico de provedor na tela.
        gw.factualCards = listOf(
            AiAnimeCard(
                0, "Horimiya", 2021,
                listOf("Romance"), "8,2",
                aniListId = 124080, episodes = 13,
            ),
        )
        var chamadas = 0
        val r = runBlocking {
            brain(gw, orcamentoDiretoMs = 50L) {
                chamadas++
                delay(150)
                null
            }.reply(
                "Horimiya é bom?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        // A primeira chamada expira aos 50 ms. A pesquisa
        // local remota termina rapidamente e ainda há
        // orçamento suficiente para uma única recuperação.
        assertEquals(2, chamadas)
        assertTrue(
            "ferramenta buscou: " + gw.calls,
            gw.calls.any { it.startsWith("buscarAniList") },
        )
        assertTrue(
            r.text.contains(
                "Não consegui responder agora",
            ),
        )
        assertFalse(
            r.text.contains("Vale a pena") ||
                r.text.contains("8,2") ||
                r.text.contains("429") ||
                r.text.contains("402"),
        )
        assertEquals("Tenta de novo", r.chips.first())
        assertFalse(
            "chip nao repete a opiniao: " + r.chips,
            r.chips.any {
                it.contains("Vale a pena assistir")
            },
        )
        assertTrue(r.cards.isNotEmpty())
        assertFalse(r.cards.any { it.ehPlaceholderRei() })
    }

    @Test
    fun falhaTotalSemDadoNoCardMensagemHumana() {
        // Card sem genero/nota: nada pra opinar
        // local sem inventar. Mensagem curta e
        // humana, cards guardados e retry armado,
        // sem codigo nem provedor na tela.
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        var chamadas = 0
        val r = runBlocking {
            brain(gw) {
                chamadas++
                null
            }.reply(
                "Horimiya é bom?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(2, chamadas)
        assertTrue(
            "mensagem humana: " + r.text,
            r.text.contains(
                "Não consegui responder agora, " +
                    "mas guardei os cards aqui",
            ),
        )
        assertFalse(
            "sem tecnico: " + r.text +
                " / " + r.originLabel,
            r.text.contains("429") ||
                r.text.contains("402") ||
                r.text.contains("provedores") ||
                r.originLabel.contains("provedores"),
        )
        assertTrue(r.cards.isNotEmpty())
        assertEquals("Tenta de novo", r.chips.first())
        assertEquals(
            "Horimiya é bom?",
            r.context?.pendingRequest,
        )
    }

    @Test
    fun retryComCardsGuardadosModeloResponde() {
        // Grupo 2: "tenta de novo" com card ja
        // resolvido e modelo disponivel: quem
        // escreve e o modelo, com os cards
        // guardados como dado e sem repesquisar.
        // Atalho local so se o modelo falhar.
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val cards = listOf(
            AiAnimeCard(
                0, "Tongari Boushi no Atelier",
                2026, listOf("Fantasy"), "8,5",
                aniListId = 170577,
            ),
            AiAnimeCard(
                0, "Outro Anime", 2024,
                listOf("Action"), "7,0",
                aniListId = 999001,
            ),
        )
        val sessao = ReiIaSession(
            history = listOf(
                ReiIaMessage(
                    "u1", true,
                    "Witch Hat Atelier é bom?",
                ),
                ReiIaMessage(
                    "r1", false,
                    "Não consegui responder agora, " +
                        "mas guardei os cards aqui. " +
                        "Tenta de novo daqui a " +
                        "pouquinho que eu respondo " +
                        "com eles.",
                    cards = cards,
                ),
            ),
            context = ReiConversationContext(
                pendingRequest =
                    "Witch Hat Atelier é bom?",
                focusTitle =
                    "Tongari Boushi no Atelier",
            ),
        )
        var chamadas = 0
        val r = runBlocking {
            brain(gw) {
                chamadas++
                "voz do provedor"
            }.reply(
                "tenta de novo",
                ReiIaPersonality.AMIGAVEL,
                sessao, emptyList(), true,
            )
        }
        assertEquals(
            "modelo responde no retry: " + r.text,
            1, chamadas,
        )
        assertEquals("voz do provedor", r.text)
        assertEquals(
            cards.map { it.title },
            r.cards.map { it.title },
        )
        assertTrue(
            "sem repesquisa: " + gw.calls,
            gw.calls.isEmpty(),
        )
    }

    @Test
    fun casamentoApertadoEAliasSeguro() {
        fun casa(b: String, c: String) =
            AiLibraryGateway.casamentoPlaceholder(b, c)
        assertFalse(casa("Horimiya", "Horimiya Piece"))
        assertFalse(casa("Horimiya Piece", "Horimiya"))
        assertFalse(
            casa(
                "Fate Stay Night",
                "Fate Stay Night Unlimited Blade Works",
            ),
        )
        assertFalse(
            casa("Sword Art Online", "Sword Art Online Alicization"),
        )
        assertFalse(casa("SAO", "Sword Art Online Alicization"))
        assertTrue(casa("SAO", "Sword Art Online"))
        assertFalse(casa("Naruto", "Naruto Shippuuden"))
        assertFalse(casa("Naruto", "Naruto Shippuden"))
        assertTrue(
            casa(
                "Demon Slayer",
                "Demon Slayer: Kimetsu no Yaiba",
            ),
        )
        assertTrue(casa("Demon Slayer", "Kimetsu no Yaiba"))
        // Sinonimo sozinho nao identifica (Onigiri);
        // titulo principal composto identifica.
        assertTrue(
            AiLibraryGateway.aliasScorePlaceholder(
                "demon slayer",
                listOf("Onigiri"),
                listOf("Demon Cutter", "Demon Slayer"),
            ) < 0.60,
        )
        assertTrue(
            AiLibraryGateway.aliasScorePlaceholder(
                "demon slayer",
                listOf(
                    "Kimetsu no Yaiba",
                    "Demon Slayer: Kimetsu no Yaiba",
                ),
                listOf("Blade of Demon Destruction"),
            ) >= 0.60,
        )
        assertTrue(
            AiLibraryGateway.aliasScorePlaceholder(
                "Kaguya-sama: Love is War",
                listOf(
                    "Kaguya-sama wa Kokurasetai: " +
                        "Tensai-tachi no Renai Zunousen",
                ),
                emptyList(),
            ) >= 0.60,
        )
    }

    @Test
    fun shikimoriRatingEIdentidadeNaoSePerde() {
        fun json(rating: String?) =
            """[{"name":"Horimiya","english":"Horimiya",""" +
                """"aired_on":"2021-01-10",""" +
                (if (rating == null) "" else
                    """"rating":"$rating",""") +
                """"image":{"preview":"/h.jpg"}}]"""
        assertNull(
            ReiShikimoriCover.capaComRatingDoJson(
                json("rx"), "Horimiya", 2021,
            ),
        )
        assertNull(
            ReiShikimoriCover.capaComRatingDoJson(
                json("r_plus"), "Horimiya", 2021,
            ),
        )
        assertTrue(
            ReiShikimoriCover.capaComRatingDoJson(
                json("pg_13"), "Horimiya", 2021,
            )!!.ratingNaoAdultoConfirmado,
        )
        assertFalse(
            ReiShikimoriCover.capaComRatingDoJson(
                json(null), "Horimiya", 2021,
            )!!.ratingNaoAdultoConfirmado,
        )
        val comCapa = AiAnimeCard(
            0, "Horimiya", year = 2021,
            coverUrl = "https://shikimori.example/h.jpg",
            coverUrls = listOf(
                "https://shikimori.example/h.jpg",
            ),
        )
        assertFalse(comCapa.ehPlaceholderRei())
        assertTrue(comCapa.ehPlaceholderReiResolvivel())
        assertFalse(
            comCapa.copy(detail = "Fonte: Kitsu")
                .ehPlaceholderReiResolvivel(),
        )
        // Sem prova de rating e sem identidade:
        // preto, sem capa (nem a anterior).
        val semProva = runBlocking {
            AiLibraryGateway.resolverPlaceholderCorrida(
                comCapa,
                aniList = { null },
                kitsu = { null },
                shikimori = {
                    ReiShikimoriCover.CapaShikimori(
                        "https://shikimori.example/h.jpg",
                        ratingNaoAdultoConfirmado = false,
                    )
                },
            )
        }
        assertNull(semProva.coverUrl)
        assertTrue(semProva.coverUrls.isEmpty())
        // Sem prova, mas identidade nao-adulta
        // confirma: capa veste o card com id.
        val confirmado = runBlocking {
            AiLibraryGateway.resolverPlaceholderCorrida(
                AiAnimeCard(0, "Horimiya", year = 2021),
                aniList = {
                    delay(120)
                    AiAnimeCard(
                        0, "Horimiya", year = 2021,
                        genres = listOf("Romance"),
                        aniListId = 124080,
                    )
                },
                kitsu = null,
                shikimori = {
                    ReiShikimoriCover.CapaShikimori(
                        "https://shikimori.example/h.jpg",
                        ratingNaoAdultoConfirmado = false,
                    )
                },
                gracaShikimoriMs = 30,
            )
        }
        assertEquals(124080, confirmado.aniListId)
        assertEquals(
            "https://shikimori.example/h.jpg",
            confirmado.coverUrl,
        )
    }

    @Test
    fun recomendacaoSemNegritoGeraCardFallback() {
        // QA B6: lista sem **titulo** nao deixa
        // a recomendacao sem card.
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val r = runBlocking {
            brain(gw) {
                "Eu indico esses:\n" +
                    "- Horimiya - romance leve " +
                    "e direto.\n" +
                    "- Kaguya-sama: Love is War " +
                    "- guerra mental engracada.\n" +
                    "- Your Lie in April - " +
                    "emociona com musica."
            }.reply(
                "recomenda um anime",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(
            "cards=" + r.cards.map { it.title },
            listOf(
                "Horimiya",
                "Kaguya-sama: Love is War",
                "Your Lie in April",
            ),
            r.cards.map { it.title },
        )
    }

    @Test
    fun opiniaoTituloCitadoCurtaCardCertoSemInventar() {
        // Prints DARLING + Your Lie: opiniao
        // de titulo citado direto no
        // provedor, prompt 2-3 frases
        // medias / Nunca invente, card
        // certo junto e nenhuma nota/
        // personagem inventado no prompt.
        for ((titulo, pergunta, abertura) in listOf(
            Triple("DARLING in the FRANXX", "é bom?", "É bom, sim"),
            Triple("Your Lie in April", "vale a pena?", "Vale a pena, sim"),
        )) {
            val gw =
                ReiIaBrainHarnessTest.FakeGateway()
            val prompts = mutableListOf<String>()
            val r = runBlocking {
                brain(gw) { prompt ->
                    prompts += prompt
                    abertura + ", pelo tema " +
                        "e pelo ritmo da obra. " +
                        "Se esse estilo te pega, " +
                        "vai sem medo."
                }.reply(
                    "$titulo $pergunta",
                    ReiIaPersonality.AMIGAVEL,
                    ReiIaSession(), emptyList(),
                    true,
                )
            }
            assertTrue(
                "prompt 2-3 medias: $titulo",
                prompts.single().contains(
                    "2 a 3 frases médias",
                ),
            )
            assertTrue(
                prompts.single()
                    .contains("Nunca invente"),
            )
            assertEquals(
                listOf(titulo),
                r.cards.map { it.title },
            )
            assertTrue(
                r.cards.single()
                    .ehPlaceholderRei(),
            )
            assertTrue(
                "sem gateway: " + gw.calls,
                gw.calls.isEmpty(),
            )
            assertTrue(r.text.startsWith(abertura))
            assertEquals(
                2, r.text.count { it == '.' },
            )
            assertFalse(r.text.contains("8.6"))
            assertFalse(r.text.contains("Hiro"))
            assertFalse(
                r.text.contains("Kousei"),
            )
        }
    }

    @Test
    fun shikimoriOriginalAntesPreviewAmbiguidadeAno() {
        val json = """[
          {"name":"Horimiya","english":"Horimiya",
           "aired_on":"2021-01-10","rating":"pg_13",
           "image":{"preview":"/p21.jpg",
                    "original":"/o21.jpg"}},
          {"name":"Horimiya","english":"Horimiya",
           "aired_on":"2023-07-01","rating":"pg_13",
           "image":{"preview":"/p23.jpg",
                    "original":"/o23.jpg"}}
        ]"""
        // Sem ano + mesmo titulo em anos
        // diferentes: ambiguo, null.
        assertNull(
            ReiShikimoriCover.capaComRatingDoJson(
                json, "Horimiya", null,
            ),
        )
        // Ano certo: original antes do
        // preview, cadeia completa.
        val capa = ReiShikimoriCover
            .capaComRatingDoJson(
                json, "Horimiya", 2021,
            )!!
        assertEquals(
            listOf(
                "https://shikimori.one/o21.jpg",
                "https://shikimori.one/p21.jpg",
            ),
            capa.urls,
        )
        assertEquals(capa.urls.first(), capa.url)
        // Escolher candidato placeholder com
        // ambiguidade de ano: nenhum.
        fun cand(ano: Int) = AiAnimeCard(
            0, "Horimiya", year = ano,
            detail = "Fonte: Kitsu",
        )
        assertNull(
            AiLibraryGateway
                .escolherCandidatoPlaceholder(
                    "Horimiya",
                    listOf(cand(2021), cand(2023)),
                    anoBuscado = null,
                ),
        )
        assertEquals(
            2021,
            AiLibraryGateway
                .escolherCandidatoPlaceholder(
                    "Horimiya",
                    listOf(cand(2021), cand(2023)),
                    anoBuscado = 2021,
                )?.year,
        )
    }

    // Grupo 2: frase exata do print, sem
    // pontuacao e com "quanto" singular.
    // Modelo disponivel responde (card como
    // dado no prompt); atalho combinado nao
    // rouba a voz dele.
    @Test
    fun printHorimiyaModeloRespondeSemAtalho() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        gw.factualCards = listOf(
            AiAnimeCard(
                0, "Horimiya", 2021,
                listOf("Romance", "Drama"), "8,2",
                aniListId = 124080, episodes = 13,
            ),
        )
        val prompts = mutableListOf<String>()
        val vozModelo = "Horimiya é bom, sim: " +
            "é um romance leve e bem direto, " +
            "com um casal que conversa de " +
            "verdade. Ele tem 13 episódios " +
            "no total, então dá pra maratonar " +
            "sem compromisso."
        val r = runBlocking {
            brain(gw) { pergunta ->
                prompts += pergunta
                vozModelo
            }.reply(
                "Horimiya é bom tem quanto episodios?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(vozModelo, r.text)
        assertEquals(1, prompts.size)
        assertTrue(
            "card/dado no prompt: " + prompts,
            prompts.single().contains("Horimiya") &&
                prompts.single().contains("13 episodios"),
        )
        assertEquals(
            listOf("Horimiya"),
            r.cards.map { it.title },
        )
        assertFalse(
            "sem erro pelado: " + r.text,
            r.text.contains("Não consegui"),
        )
    }

    // Variacoes naturais da mesma pergunta:
    // sem pontuacao, quanto/quantos/eps.
    // Todas chegam ao modelo com o card.
    @Test
    fun variacoesNaturaisChegamAoModelo() {
        for (q in listOf(
            "Horimiya é bom tem quanto episodios",
            "Horimiya é bom quantos episodios tem",
            "Horimiya é bom tem qnt eps",
            "horimiya e bom tem quanto eps?",
            "quantos eps tem Horimiya",
            "Horimiya tem quanto episodios",
        )) {
            val gw =
                ReiIaBrainHarnessTest.FakeGateway()
            gw.factualCards = listOf(
                AiAnimeCard(
                    0, "Horimiya", 2021,
                    listOf("Romance"), "8,2",
                    aniListId = 124080,
                    episodes = 13,
                ),
            )
            var chamadas = 0
            val r = runBlocking {
                brain(gw) {
                    chamadas++
                    "Resposta do modelo sobre " +
                        "Horimiya, completa e " +
                        "natural. Ele tem 13 " +
                        "episódios no total."
                }.reply(
                    q, ReiIaPersonality.AMIGAVEL,
                    ReiIaSession(), emptyList(),
                    true,
                )
            }
            assertEquals("$q chamadas", 1, chamadas)
            assertTrue(
                "$q voz do modelo: " + r.text,
                r.text.contains("Resposta do modelo"),
            )
            assertEquals(
                "$q card",
                listOf("Horimiya"),
                r.cards.map { it.title },
            )
        }
    }

    // Todos pausados/falha total: fallback
    // combinado com card confirmado, medio
    // e completo, sem erro tecnico.
    @Test
    fun falhaTotalPrintFallbackComCard() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        gw.factualCards = listOf(
            AiAnimeCard(
                0, "Horimiya", 2021,
                listOf("Romance", "Drama"), "8,2",
                aniListId = 124080, episodes = 13,
            ),
        )
        var chamadas = 0
        val r = runBlocking {
            brain(gw) {
                chamadas++
                null
            }.reply(
                "Horimiya é bom tem quanto episodios?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertTrue("modelo tentado", chamadas >= 1)
        assertTrue(
            r.text.contains(
                "Não consegui responder agora",
            ) && r.text.contains("guardei os cards"),
        )
        assertFalse(
            r.text.contains("Vale a pena") ||
                r.text.contains("13 episódios"),
        )
        assertEquals("Tenta de novo", r.chips.first())
        assertEquals(
            listOf("Horimiya"),
            r.cards.map { it.title },
        )
    }

    // Falha total sem card confirmado:
    // placeholder do titulo citado, nunca
    // erro pelado sem card.
    @Test
    fun falhaTotalSemCardPlaceholderTitulo() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        gw.failAni = true
        val r = runBlocking {
            brain(gw) { null }.reply(
                "Horimiya é bom tem quanto episodios?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(
            listOf("Horimiya"),
            r.cards.map { it.title },
        )
        assertTrue(r.cards.single().ehPlaceholderRei())
        assertTrue(
            "mensagem media com retry: " + r.text,
            r.text.contains("guardei os cards") &&
                r.text.contains("Tenta de novo"),
        )
        assertEquals("Tenta de novo", r.chips.first())
    }

    // Identidade/criador: modelo disponivel
    // responde; sem modelo, fallback medio
    // completo com apresentacao e criador.
    @Test
    fun identidadeCriadorModeloEFallback() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        var chamadas = 0
        val comModelo = runBlocking {
            brain(gw) {
                chamadas++
                "Eu sou o Rei, o mascote e " +
                    "assistente virtual do " +
                    "ReiAnix, fui criado pela " +
                    "equipe do ReiAnix para " +
                    "ajudar você com tudo o que " +
                    "precisar por aqui."
            }.reply(
                "quem é você quem criou voce?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(1, chamadas)
        assertTrue(
            comModelo.text.contains(
                "tudo o que precisar por aqui",
            ),
        )
        assertFalse(comModelo.text.contains("plataforma", true))
        assertEquals(
            "Eu sou o Rei, o mascote e assistente virtual do ReiAnix, fui criado pela equipe do ReiAnix para ajudar você com tudo o que precisar por aqui.",
            comModelo.text,
        )
        val gw2 = ReiIaBrainHarnessTest.FakeGateway()
        val semModelo = runBlocking {
            brain(gw2) { null }.reply(
                "quem é você quem criou voce?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(), true,
            )
        }
        assertEquals(
            "fallback identidade: " + semModelo.text,
            "Eu sou o Rei, o mascote e assistente virtual do ReiAnix, fui criado pela equipe do ReiAnix para ajudar você com tudo o que precisar por aqui.",
            semModelo.text,
        )
        assertFalse(
            semModelo.text.contains("Não consegui"),
        )
        assertTrue(
            semModelo.text.contains(
                "tudo o que precisar por aqui",
            ),
        )
        assertFalse(
            semModelo.text.contains("plataforma", true),
        )
        // Redacao exata aprovada: 1 frase.
        assertEquals(
            1,
            semModelo.text.count {
                it == '.' || it == '!'
            },
        )
        assertTrue(semModelo.text.length < 400)
    }

    // Build 10964: "e Horimiya?" apos
    // Witch respondia bem, mas sem card
    // Horimiya e sugestao do Witch. Depois
    // idiomas/papeis de parede, sugestao
    // antiga continuava. Foco, card e
    // sugestoes sao da ultima mensagem.
    @Test
    fun continuacaoCurtaTrocaCardESugestoes() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val prompts = mutableListOf<String>()
        val sessaoWitch = ReiIaSession(
            history = listOf(
                ReiIaMessage(
                    "u1", true,
                    "Witch Hat Atelier é bom ou ruim?",
                ),
                ReiIaMessage(
                    "r1", false,
                    "É bom, sim. Witch Hat Atelier " +
                        "é fantasia com magia de " +
                        "desenho e mundo rico.",
                    cards = listOf(
                        AiAnimeCard(
                            0, "Witch Hat Atelier",
                            2026, listOf("Fantasy"),
                            "8,5", aniListId = 170577,
                        ),
                    ),
                ),
            ),
            focusTitle = "Witch Hat Atelier",
            context = ReiConversationContext(
                focusTitle = "Witch Hat Atelier",
                seedTitle = "Witch Hat Atelier",
            ),
        )
        val r = runBlocking {
            brain(gw) { pergunta ->
                prompts += pergunta
                "É bom, sim. Horimiya é uma " +
                    "comédia romântica leve sobre " +
                    "Hori e Miyamura, com " +
                    "personagens cativantes. Se " +
                    "você gosta de romance " +
                    "escolar, vale muito a pena " +
                    "dar uma chance."
            }.reply(
                "e Horimiya?",
                ReiIaPersonality.AMIGAVEL,
                sessaoWitch, emptyList(), true,
            )
        }
        assertEquals(
            listOf("Horimiya"),
            r.cards.map { it.title },
        )
        assertEquals("Horimiya", r.focusTitle)
        assertTrue(
            "chips do Horimiya: " + r.chips,
            r.chips.any {
                it.contains("Horimiya")
            },
        )
        assertTrue(
            "sem sugestao Witch: " + r.chips,
            r.chips.none {
                it.contains("Witch")
            },
        )
        assertTrue(
            "foco do prompt e Horimiya",
            prompts.any {
                it.contains("em foco é Horimiya")
            },
        )

        // Outro par: e o Frieren? apos Horimiya.
        val sessaoHorimiya = ReiIaSession(
            history = sessaoWitch.history +
                ReiIaMessage("u2", true, "e Horimiya?") +
                ReiIaMessage(
                    "r2", false, r.text,
                    cards = r.cards,
                ),
            focusTitle = "Horimiya",
            context = ReiConversationContext(
                focusTitle = "Horimiya",
                seedTitle = "Horimiya",
            ),
        )
        val r2 = runBlocking {
            brain(gw) {
                "É bom, sim. Frieren é uma " +
                    "fantasia calma e emocionante " +
                    "sobre tempo e memória. Se " +
                    "você gosta de ritmo lento, " +
                    "vale muito a pena."
            }.reply(
                "e o Frieren?",
                ReiIaPersonality.AMIGAVEL,
                sessaoHorimiya, emptyList(), true,
            )
        }
        assertEquals(
            listOf("Frieren"),
            r2.cards.map { it.title },
        )
        assertTrue(
            "sem sugestao antiga: " + r2.chips,
            r2.chips.none {
                it.contains("Horimiya") ||
                    it.contains("Witch")
            },
        )

        // Pergunta do app sem anime: nenhuma
        // sugestao de anime antigo.
        for ((pergunta, resposta) in listOf(
            "o ReiAnix tem tradução pra " +
                "quanto idioma no aplicativo?" to
                "Tem tradução para 30 idiomas " +
                    "no aplicativo. Você pode " +
                    "trocar o idioma nas " +
                    "configurações do app.",
            "o ReiAnix tem papéis de parede?" to
                "Não tenho essa informação " +
                    "confirmada sobre papéis de " +
                    "parede no ReiAnix. Prefiro " +
                    "não inventar uma função que " +
                    "não confirmei.",
        )) {
            val ra = runBlocking {
                brain(gw) { resposta }.reply(
                    pergunta,
                    ReiIaPersonality.AMIGAVEL,
                    sessaoHorimiya, emptyList(),
                    true,
                )
            }
            assertTrue(
                "sem sugestao antiga em " +
                    pergunta + ": " + ra.chips,
                ra.chips.none {
                    it.contains("Witch") ||
                        it.contains("Horimiya") ||
                        it.contains("Frieren") ||
                        it.contains("Me conta mais")
                },
            )
        }
    }

    // Print 10964: comparacao Naruto x
    // Dragon Ball Z apos sequencia longa
    // respondia sem nenhum card, abertura
    // vale a pena e sugestao do Witch.
    // Os dois cards nascem junto do
    // texto e sugestoes sao do assunto
    // atual.
    @Test
    fun comparacaoDoisCardsESugestoes() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val prompts = mutableListOf<String>()
        val sessao = ReiIaSession(
            history = listOf(
                ReiIaMessage(
                    "u1", true,
                    "Witch Hat Atelier é bom ou ruim?",
                ),
                ReiIaMessage(
                    "r1", false,
                    "É bom, sim. Witch Hat Atelier " +
                        "é fantasia com magia de " +
                        "desenho e mundo rico.",
                    cards = listOf(
                        AiAnimeCard(
                            0, "Witch Hat Atelier",
                            2026, listOf("Fantasy"),
                            "8,5", aniListId = 170577,
                        ),
                    ),
                ),
                ReiIaMessage(
                    "u2", true,
                    "o ReiAnix tem tradução pra " +
                        "quantos idiomas no total?",
                ),
                ReiIaMessage(
                    "r2", false,
                    "É 30 idiomas no aplicativo.",
                ),
            ),
            focusTitle = "Witch Hat Atelier",
            context = ReiConversationContext(
                focusTitle = "Witch Hat Atelier",
                seedTitle = "Witch Hat Atelier",
            ),
        )
        val r = runBlocking {
            brain(gw) { pergunta ->
                prompts += pergunta
                "Os dois são clássicos " +
                    "enormes, cada um com sua " +
                    "força. **Dragon Ball Z** " +
                    "abriu caminho pro anime no " +
                    "mundo, enquanto **Naruto** " +
                    "marcou uma geração com " +
                    "personagens e superação."
            }.reply(
                "entre Naruto e dragon ball z " +
                    "qual tem a melhor reputação?",
                ReiIaPersonality.AMIGAVEL,
                sessao, emptyList(), true,
            )
        }
        assertEquals(
            listOf("Naruto", "dragon ball z"),
            r.cards.map { it.title },
        )
        assertTrue(
            "sem gateway antes do modelo: " +
                gw.calls,
            gw.calls.isEmpty(),
        )
        assertTrue(
            "chips dos dois: " + r.chips,
            r.chips.any {
                it.contains("Naruto")
            } && r.chips.any {
                it.contains("dragon ball z")
            },
        )
        assertTrue(
            "sem sugestao Witch: " + r.chips,
            r.chips.none {
                it.contains("Witch")
            },
        )
        assertFalse(
            r.text.startsWith("Vale a pena"),
        )
        assertTrue(
            "foco do prompt e a comparacao",
            prompts.any {
                it.contains(
                    "em foco é Naruto e " +
                        "dragon ball z",
                )
            },
        )

        // Outro par, anti-hardcode.
        val r2 = runBlocking {
            brain(gw) {
                "**Hunter x Hunter** é melhor " +
                    "pra começar, com arco " +
                    "fechado e ritmo direto. " +
                    "**Bleach** demora mais pra " +
                    "engrenar no começo."
            }.reply(
                "Qual é melhor pra começar: " +
                    "Bleach ou Hunter x Hunter?",
                ReiIaPersonality.AMIGAVEL,
                sessao, emptyList(), true,
            )
        }
        assertEquals(
            listOf("Bleach", "Hunter x Hunter"),
            r2.cards.map { it.title },
        )
        assertTrue(
            "sem sugestao antiga: " + r2.chips,
            r2.chips.none {
                it.contains("Witch") ||
                    it.contains("Naruto")
            },
        )
    }

    // Falha total na comparacao guarda
    // os dois cards e o retry manual
    // responde com eles, sem sugestao
    // do anime anterior.
    @Test
    fun comparacaoFalhaERetryComDoisCards() {
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        val pergunta =
            "entre Naruto e dragon ball z " +
                "qual tem a melhor reputação?"
        val sessao = ReiIaSession(
            focusTitle = "Witch Hat Atelier",
            context = ReiConversationContext(
                focusTitle = "Witch Hat Atelier",
                seedTitle = "Witch Hat Atelier",
            ),
        )
        val falha = runBlocking {
            brain(gw) { null }.reply(
                pergunta,
                ReiIaPersonality.AMIGAVEL,
                sessao, emptyList(), true,
            )
        }
        assertTrue(
            "mensagem humana: " + falha.text,
            falha.text.contains(
                "Não consegui responder agora",
            ),
        )
        assertEquals(
            listOf("Naruto", "dragon ball z"),
            falha.cards.map { it.title },
        )
        assertEquals(
            "Tenta de novo", falha.chips.first(),
        )
        assertTrue(
            "sem sugestao Witch: " + falha.chips,
            falha.chips.none {
                it.contains("Witch")
            },
        )
        val sessaoRetry = ReiIaSession(
            history = listOf(
                ReiIaMessage("u1", true, pergunta),
                ReiIaMessage(
                    "r1", false, falha.text,
                    cards = falha.cards,
                ),
            ),
            focusTitle = falha.focusTitle,
            context = ReiConversationContext(
                focusTitle = falha.focusTitle,
                seedTitle = falha.focusTitle,
                pendingRequest = pergunta,
            ),
        )
        val r = runBlocking {
            brain(gw) {
                "Os dois são clássicos " +
                    "enormes, cada um com sua " +
                    "força. **Dragon Ball Z** " +
                    "abriu caminho pro anime no " +
                    "mundo, enquanto **Naruto** " +
                    "marcou uma geração com " +
                    "personagens e superação."
            }.reply(
                "Tenta de novo",
                ReiIaPersonality.AMIGAVEL,
                sessaoRetry, emptyList(), true,
            )
        }
        assertTrue(
            "respondeu no retry: " + r.text,
            r.text.contains("Naruto"),
        )
        assertEquals(
            listOf("Naruto", "dragon ball z"),
            r.cards.map { it.title },
        )
        assertTrue(
            "sem sugestao antiga: " + r.chips,
            r.chips.none {
                it.contains("Witch") ||
                    it.contains("Tenta de novo")
            },
        )
    }

    // Rei 2026-12-29: parcial exibido
    // sumia pra mensagem humana. Brain
    // lembra o parcial, proximo modelo
    // assume e, na falha total, o parcial
    // limpo fica com os cards.
    @Test
    fun parcialExibidoNaoSomePraMensagemHumana() {
        // Este teste simula uma segunda tentativa disponível. Limpa
        // cooldowns globais deixados por outros testes da suíte.
        ReiKiloClient.limparCooldowns()
        val gw = ReiIaBrainHarnessTest.FakeGateway()
        gw.factualCards = listOf(
            AiAnimeCard(
                0, "Horimiya", 2021,
                listOf("Romance"), "8,2",
                aniListId = 124080, episodes = 13,
            ),
        )
        val parcialLimpo =
            "É bom, sim. Romance leve e direto."
        var chamadas = 0
        val exibidos = mutableListOf<String>()
        fun brainParcial(
            falhaTotal: Boolean,
        ) = ReiIaBrain(
            gw,
            ReiIaKnowledge(
                RuntimeEnvironment
                    .getApplication(),
            ),
            kiloAsk = { null },
            kiloOnline = { true },
            orcamentoDiretoMs = 7_000L,
            kiloStreamAskComOrcamento =
                { _, parcial, _ ->
                    chamadas++
                    parcial(parcialLimpo)
                    if (falhaTotal ||
                        chamadas == 1
                    ) {
                        null
                    } else {
                        "É bom, sim. Romance " +
                            "leve, direto e com " +
                            "personagens " +
                            "carismáticos."
                    }
                },
        )
        val r = runBlocking {
            brainParcial(false).reply(
                "Horimiya é bom?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(),
                true,
                onKiloPartial = {
                    exibidos += it
                },
            )
        }
        assertTrue(exibidos.contains(parcialLimpo))
        assertTrue(
            "proximo modelo: " + r.text,
            r.text.contains("carismáticos"),
        )
        assertFalse(
            r.text.contains("Não consegui"),
        )
        chamadas = 0
        val total = runBlocking {
            brainParcial(true).reply(
                "Horimiya é bom?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(), emptyList(),
                true,
                onKiloPartial = {
                    exibidos += it
                },
            )
        }
        assertEquals(parcialLimpo, total.text)
        assertFalse(
            total.text.contains("Não consegui"),
        )
        assertTrue(total.cards.isNotEmpty())
    }
}
