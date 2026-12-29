package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prints do Reinan (2026-12-27): Rei longo
 * citando fonte, alternativa violenta com
 * sem-violencia pedido e multi-numerada
 * respondendo so um item. Regra que ajuda sem
 * engessar: curto natural, responde tudo,
 * explica sem pedirem, tamanho conforme a
 * explicacao.
 */
class ReiRespostaCurtaTest {

    private val exatas28 = """
        2. Minha irmã gosta de magia e desenho bonito, mas não gosta de violência. Vale a pena indicar Made in Abyss pra ela?
        3. Se eu só tenho uma hora por dia, compensa começar One Piece ou melhor pegar um anime fechado? Me responde pensando no meu tempo.
        4. Qual a diferença entre shounen, seinen e shoujo? Me dá um exemplo de cada sem enrolar.
        5. Um anime com nota 8,5 é sempre melhor que um com nota 7,8? Por quê?
        6. Me recomenda 5 animes de comédia romântica dublados, curtinhos, fora da minha biblioteca.
        7. Depois me fala só o segundo da lista e por que você colocou ele em segundo.
        8. Se eu apagar um anime da biblioteca, o arquivo some do celular também?
    """.trimIndent()

    @Test
    fun segmentaExatas28NaOrdem() {
        val itens = ReiRespostaCurta
            .segmentarNumeradas(exatas28)
        assertEquals(
            listOf(2, 3, 4, 5, 6, 7, 8),
            itens.map { it.numero },
        )
        assertTrue(itens[0].texto.contains("Made in Abyss"))
        assertTrue(itens[4].texto.contains("comédia romântica"))
        assertTrue(itens[6].texto.contains("some do celular"))
        // Item unico nao e multi.
        assertTrue(
            ReiRespostaCurta.segmentarNumeradas(
                "1. Quero um anime de romance",
            ).isEmpty(),
        )
        // Held-out colado numa linha.
        val colado = ReiRespostaCurta
            .segmentarNumeradas(
                "1. Vale a pena Frieren? " +
                    "2. E quantos episodios tem?",
            )
        assertEquals(
            listOf(1, 2), colado.map { it.numero },
        )
    }

    @Test
    fun segmentarTodasPerguntasEPedidos() {
        // Perguntas "?" em sequencia.
        val perguntas = ReiRespostaCurta
            .segmentarTodas(
                "Horimiya é bom? Quantos " +
                    "episódios tem One Piece? " +
                    "Me recomenda 3 romances?",
            )
        assertEquals(
            listOf(1, 2, 3),
            perguntas.map { it.numero },
        )
        assertTrue(
            perguntas[1].texto
                .contains("One Piece"),
        )
        // Frases de pedido sem "?".
        val pedidos = ReiRespostaCurta
            .segmentarTodas(
                "Me recomenda 3 romances " +
                    "curtinhos. Me fala do " +
                    "segundo da lista.",
            )
        assertEquals(2, pedidos.size)
        // Numerada manda e preserva numeros.
        assertEquals(
            listOf(2, 3),
            ReiRespostaCurta.segmentarTodas(
                "2. Horimiya é bom?\n" +
                    "3. E Kaguya?",
            ).map { it.numero },
        )
        // Um pedido so com preferencia nao
        // vira multi; conversa tambem nao.
        assertTrue(
            ReiRespostaCurta.segmentarTodas(
                "Quero um anime de romance. " +
                    "Gosto de comédia leve.",
            ).isEmpty(),
        )
        assertTrue(
            ReiRespostaCurta.segmentarTodas(
                "Oi Rei, tudo bem?",
            ).isEmpty(),
        )
        // Item unico numerado nao vira multi
        // falso (hijack do turno simples).
        assertTrue(
            ReiRespostaCurta.segmentarTodas(
                "1. Quero um anime de romance " +
                    "curtinho. O que você " +
                    "indica e por quê?",
            ).isEmpty(),
        )
        // Reformulacao da mesma pergunta
        // tambem nao vira multi.
        assertTrue(
            ReiRespostaCurta.segmentarTodas(
                "Você consegue me ajudar a " +
                    "assistir então? Significa " +
                    "que pelo ReiAnix dá pra " +
                    "assistir animes online?",
            ).isEmpty(),
        )
        // Saida reusa completarNumeradas.
        val saida = ReiRespostaCurta
            .completarNumeradas(
                "1. É bom e leve.\n" +
                    "2. Tem muitos episódios.\n" +
                    "3. Indico três curtinhos.",
                perguntas,
            )
        assertEquals(3, saida.lines().size)
        assertTrue(saida.startsWith("1. "))
    }

    @Test
    fun opiniaoYourLieNota86SemInventar() {
        val card = AiAnimeCard(
            animeId = 0L,
            title = "Your Lie in April",
            year = 2014,
            genres = listOf("Romance", "Drama"),
            scoreLabel = "★ 8.6",
            aniListId = 20665,
            episodes = 22,
        )
        val resposta = ReiRespostaCurta
            .respostaOpiniaoConfirmada(
                "Your Lie in April é bom?",
                listOf(card),
            )
        assertTrue(
            "nota 8.6 confirmada: $resposta",
            resposta.orEmpty().contains("8.6"),
        )
        // Opiniao em 2 frases; o terceiro
        // ponto e o decimal da nota 8.6.
        assertEquals(
            3,
            resposta.orEmpty()
                .count { it == '.' },
        )
        assertFalse(
            resposta.orEmpty()
                .contains("Kousei"),
        )
    }

    @Test
    fun semViolenciaSoQuandoPedido() {
        assertTrue(
            ReiRespostaCurta.pedeSemViolencia(
                "minha irma nao gosta de violencia",
            ),
        )
        assertTrue(
            ReiRespostaCurta.pedeSemViolencia(
                "recomenda romance sem gore",
            ),
        )
        assertTrue(
            ReiRespostaCurta.pedeSemViolencia(
                "quero algo leve, nada de sangue",
            ),
        )
        // Pesada pedida recomenda normal: sem
        // proibicao geral de violencia.
        assertFalse(
            ReiRespostaCurta.pedeSemViolencia(
                "me recomenda um anime pesado com gore",
            ),
        )
        assertFalse(
            ReiRespostaCurta.pedeSemViolencia(
                "quero violencia e porradaria",
            ),
        )
        assertTrue(
            ReiRespostaCurta.cardViolento(
                listOf("Action", "Romance"), null,
            ),
        )
        assertFalse(
            ReiRespostaCurta.cardViolento(
                listOf("Romance", "Comedy"),
                "12 episodios",
            ),
        )
    }

    @Test
    fun instrucaoCurtaNaturalSemEngessar() {
        // Delta: exatas28 pede sem violencia,
        // entao so o filtro entra; sem pedido,
        // instrucao vazia (a voz esta no
        // SYSTEM_PROMPT unico).
        val instrucao = ReiRespostaCurta
            .instrucaoCurta(exatas28)
        assertTrue(instrucao.contains("sem violencia"))
        assertTrue(instrucao.contains("sem sermao"))
        assertEquals(
            "",
            ReiRespostaCurta.instrucaoCurta("oi, tudo bem?"),
        )
        val sistema = ReiKiloClient.SYSTEM_PROMPT
        assertTrue(sistema.contains("amigável"))
        assertTrue(sistema.contains("primeira frase"))
        assertTrue(
            sistema.contains("2 a 3 frases médias"),
        )
        assertTrue(
            sistema.contains("Nunca invente episódios"),
        )
        assertTrue(sistema.contains("personagens"))
        assertFalse(sistema.contains("responda completo"))
        assertFalse(sistema.contains("sem resumir"))
        assertFalse(
            sistema.contains(
                "Quando a fonte importar, cite",
            ),
        )
        // Prompt unico: curto e o mesmo texto.
        val sistemaCurto = ReiKiloClient.SYSTEM_PROMPT_CURTO
        assertEquals(sistema, sistemaCurto)
        assertTrue(sistemaCurto.contains("primeira frase"))
        assertTrue(
            sistemaCurto.contains("2 a 3 frases médias"),
        )
        assertTrue(
            sistemaCurto.contains("Nunca invente episódios"),
        )
        assertTrue(
            sistemaCurto.contains(
                "personagens não confirmados ao opinar",
            ),
        )
        assertTrue(
            sistemaCurto.contains("mudanças mais recentes"),
        )
    }

    @Test
    fun totalDeEpisodiosUsaDadoConfirmadoDoAniListOuKitsu() {
        val pergunta =
            "Quantos episodios tem DARLING in the FRANXX?"
        val aniList = AiAnimeCard(
            animeId = 0L,
            title = "DARLING in the FRANXX",
            aniListId = 12345,
            episodes = 24,
        )
        assertEquals(
            "Tem 24 episódios no total!",
            ReiRespostaCurta.respostaEpisodiosConfirmados(
                pergunta, listOf(aniList),
            ),
        )

        // Kitsu é fonte publica valida mesmo sem aniListId.
        val kitsu = AiAnimeCard(
            animeId = 0L,
            title = "DARLING in the FRANXX",
            detail = "Fonte: Kitsu · 24 episódios · Série",
            episodes = 24,
        )
        assertEquals(
            "Tem 24 episódios no total!",
            ReiRespostaCurta.respostaEpisodiosConfirmados(
                pergunta, listOf(kitsu),
            ),
        )

        // Compatibilidade com card legado: o total está no detail.
        assertEquals(
            "Tem 24 episódios no total!",
            ReiRespostaCurta.respostaEpisodiosConfirmados(
                pergunta,
                listOf(kitsu.copy(episodes = null)),
            ),
        )

        // Texto com número, sem marcador de fonte confiável, não basta.
        assertEquals(
            null,
            ReiRespostaCurta.respostaEpisodiosConfirmados(
                pergunta,
                listOf(
                    AiAnimeCard(
                        animeId = 0L,
                        title = "DARLING in the FRANXX",
                        detail = "24 episódios · Série",
                        episodes = 24,
                    ),
                ),
            ),
        )
        // Contagem local de arquivos não é total oficial.
        assertEquals(
            null,
            ReiRespostaCurta.respostaEpisodiosConfirmados(
                pergunta,
                listOf(kitsu.copy(animeId = 88L)),
            ),
        )
        assertEquals(
            null,
            ReiRespostaCurta.respostaEpisodiosConfirmados(
                "Esse anime é bom?", listOf(aniList),
            ),
        )
    }

    @Test
    fun totalDeEpisodiosSelecionaTituloCitadoMesmoComOutrosCards() {
        val pergunta =
            "Quantos episodios tem DARLING in the FRANXX?"
        val outro = AiAnimeCard(
            animeId = 0L,
            title = "Horimiya",
            aniListId = 22,
            episodes = 13,
        )
        val kitsu = AiAnimeCard(
            animeId = 0L,
            title = "DARLING in the FRANXX",
            detail = "Fonte: Kitsu · 24 episódios · Série",
            episodes = 24,
        )
        assertEquals(
            "Tem 24 episódios no total!",
            ReiRespostaCurta.respostaEpisodiosConfirmados(
                pergunta, listOf(outro, kitsu),
            ),
        )
        assertEquals(
            null,
            ReiRespostaCurta.respostaEpisodiosConfirmados(
                pergunta,
                listOf(
                    kitsu,
                    kitsu.copy(
                        detail = "Fonte: AniList · 70 episódios",
                        aniListId = 44,
                        episodes = 70,
                    ),
                ),
            ),
        )
    }

    @Test
    fun opiniaoSimplesUsaSomenteMetadadosDoCard() {
        val card = AiAnimeCard(
            animeId = 0L,
            title = "DARLING in the FRANXX",
            genres = listOf("Drama", "Mecha", "Romance"),
            detail = "Fonte: Kitsu · 24 episódios · Série",
            episodes = 24,
        )
        val resposta = ReiRespostaCurta.respostaOpiniaoConfirmada(
            "DARLING in the FRANXX é bom?",
            listOf(card),
        )
        assertEquals(
            "É bom, sim, se você curte " +
                "Drama e Mecha. É uma boa pedida " +
                "pra quem gosta desse tema.",
            resposta,
        )
        assertFalse(resposta.orEmpty().contains("Hiro"))
        assertFalse(resposta.orEmpty().contains("Zero Two"))
        // Sentido exato: "o que acha" sem
        // template forcado, modelo responde.
        assertEquals(
            null,
            ReiRespostaCurta.respostaOpiniaoConfirmada(
                "O que você acha de DARLING in the FRANXX sem spoilers?",
                listOf(card),
            ),
        )
        assertTrue(
            ReiRespostaCurta
                .respostaOpiniaoConfirmada(
                    "DARLING in the FRANXX vale a pena?",
                    listOf(card),
                ).orEmpty()
                .startsWith("Vale a pena, sim"),
        )
        // Pergunta com preferencia/restricao nao e reduzida
        // a uma frase generica: continua no fluxo contextual.
        assertEquals(
            null,
            ReiRespostaCurta.respostaOpiniaoConfirmada(
                "Vale a pena se eu não gosto de romance?",
                listOf(card),
            ),
        )
        assertEquals(
            null,
            ReiRespostaCurta.respostaOpiniaoConfirmada(
                "Quais são os personagens principais?",
                listOf(card),
            ),
        )
        assertEquals(
            null,
            ReiRespostaCurta.respostaOpiniaoConfirmada(
                "DARLING in the FRANXX é bom?",
                listOf(card.copy(genres = emptyList(), scoreLabel = null)),
            ),
        )
    }

    @Test
    fun opiniaoEEpisodiosHorimiyaSemApagarOpiniao() {
        // Build 10930 exato: Witch no turno
        // anterior, depois opiniao + episodios do
        // Horimiya; a tela trocava tudo por
        // "Tem 13 episódios no total!".
        val horimiya = AiAnimeCard(
            animeId = 0L,
            title = "Horimiya",
            year = 2021,
            genres = listOf("Romance", "Drama"),
            scoreLabel = "★ 8,2",
            aniListId = 124080,
            episodes = 13,
        )
        val witch = AiAnimeCard(
            animeId = 0L,
            title = "Witch Hat Atelier",
            genres = listOf("Fantasy"),
            scoreLabel = "★ 8,5",
            aniListId = 999001,
            episodes = 12,
        )
        val pergunta =
            "e o Horimiya é bom? ele tem quantos episodios?"
        val itens = ReiRespostaCurta
            .segmentarTodas(pergunta)
        assertEquals(2, itens.size)
        assertTrue(itens[0].texto.contains("Horimiya"))
        assertTrue(
            itens[1].texto.contains("quantos episodios"),
        )
        val combinado = ReiRespostaCurta
            .respostaOpiniaoEEpisodiosConfirmados(
                pergunta, listOf(witch, horimiya),
            )
        assertEquals(
            "É bom, sim, se você curte " +
                "Romance e Drama. A nota no " +
                "catálogo é 8,2, então é bem " +
                "avaliado pra quem gosta do tema. " +
                "Tem 13 episódios no total!",
            combinado,
        )
        // Atalhos de um fato/opiniao so nao
        // sobrescrevem a pergunta dupla.
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaEpisodiosConfirmados(
                    pergunta, listOf(horimiya),
                ),
        )
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaOpiniaoConfirmada(
                    pergunta, listOf(horimiya),
                ),
        )
        // Fato puro e opiniao pura inalterados.
        assertEquals(
            "Tem 13 episódios no total!",
            ReiRespostaCurta
                .respostaEpisodiosConfirmados(
                    "quantos episodios tem Horimiya?",
                    listOf(horimiya),
                ),
        )
        assertEquals(
            "Tem 13 episódios no total!",
            ReiRespostaCurta
                .respostaEpisodiosConfirmados(
                    "ele tem quantos episodios?",
                    listOf(horimiya),
                ),
        )
        assertEquals(
            "É bom, sim, se você curte " +
                "Romance e Drama. A nota no " +
                "catálogo é 8,2, então é bem " +
                "avaliado pra quem gosta do tema.",
            ReiRespostaCurta
                .respostaOpiniaoConfirmada(
                    "Horimiya é bom?",
                    listOf(horimiya),
                ),
        )
        // Titulos diferentes: combinado e fato
        // unico null, multi preservada (nunca
        // escolhe o titulo mais longo).
        val doisTitulos =
            "Horimiya é bom? Witch Hat Atelier " +
                "tem quantos episodios?"
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaOpiniaoEEpisodiosConfirmados(
                    doisTitulos,
                    listOf(horimiya, witch),
                ),
        )
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaEpisodiosConfirmados(
                    doisTitulos,
                    listOf(horimiya, witch),
                ),
        )
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaEpisodiosConfirmados(
                    "Horimiya e Witch Hat Atelier, " +
                        "quantos episodios tem?",
                    listOf(horimiya, witch),
                ),
        )
        // Sem genero/nota: combinado null, tela
        // mantem a resposta completa (nunca so
        // o fato).
        val semMetadado = horimiya.copy(
            genres = emptyList(), scoreLabel = null,
        )
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaOpiniaoEEpisodiosConfirmados(
                    pergunta, listOf(semMetadado),
                ),
        )
        // Combinado exige titulo explicito: card
        // velho de outra obra nao responde pelo
        // pronome/titulo novo.
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaOpiniaoEEpisodiosConfirmados(
                    pergunta, listOf(witch),
                ),
        )
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaOpiniaoEEpisodiosConfirmados(
                    "ele é bom? ele tem quantos " +
                        "episodios?",
                    listOf(horimiya),
                ),
        )
        // Terceiro item/outro pedido: null.
        assertEquals(
            null,
            ReiRespostaCurta
                .respostaOpiniaoEEpisodiosConfirmados(
                    "$pergunta onde assistir?",
                    listOf(horimiya),
                ),
        )
    }

    @Test
    fun sugestoesNaoRepetemAssuntosJaPerguntados() {
        val historico = listOf(
            ReiIaMessage("u1", true, "Quantos episodios tem DARLING in the FRANXX?"),
            ReiIaMessage("a1", false, "Sao 24 episodios."),
            ReiIaMessage("u2", true, "Me conta mais de DARLING in the FRANXX"),
            ReiIaMessage("a2", false, "É uma historia de ficcao cientifica."),
            ReiIaMessage(
                "u3",
                true,
                "Minha irma nao gostou muito, voce acha que devo assistir?",
            ),
            ReiIaMessage("a3", false, "Acho que depende do seu gosto."),
        )
        val cards = listOf(
            AiAnimeCard(
                animeId = 0L,
                title = "DARLING in the FRANXX",
                aniListId = 12345,
            ),
        )
        val sugestoes = ReiRespostaCurta.sugestoesContextuais(
            pergunta = historico.last().text,
            historico = historico,
            cards = cards,
            fallback = listOf(
                "Me conta mais de DARLING in the FRANXX",
                "Vale a pena assistir DARLING in the FRANXX?",
            ),
        )
        assertEquals(
            listOf(
                "Onde assistir DARLING in the FRANXX?",
                "Animes parecidos com DARLING in the FRANXX",
                "Quem são os personagens principais de DARLING in the FRANXX?",
            ),
            sugestoes,
        )
        assertTrue(sugestoes.none { it.contains("Me conta mais") })
        assertTrue(sugestoes.none { it.contains("Vale a pena") })
    }

    @Test
    fun sugestoesReconhecemParafrasasDeAssuntosRespondidos() {
        val historico = listOf(
            ReiIaMessage(
                "u1", true,
                "Me fala sobre DARLING in the FRANXX",
            ),
            ReiIaMessage(
                "a1", false,
                "É uma ficção científica com romance.",
            ),
            ReiIaMessage(
                "u2", true,
                "O que você acha de DARLING in the FRANXX?",
            ),
            ReiIaMessage(
                "a2", false,
                "Vale a pena se você curte drama e mecha.",
            ),
        )
        val card = AiAnimeCard(
            animeId = 0L,
            title = "DARLING in the FRANXX",
            aniListId = 24,
        )
        val chips = ReiRespostaCurta.sugestoesContextuais(
            pergunta = "O que você acha de DARLING in the FRANXX?",
            historico = historico,
            cards = listOf(card),
            fallback = listOf(
                "Me conta mais de DARLING in the FRANXX",
                "Vale a pena assistir DARLING in the FRANXX?",
                "Onde assistir DARLING in the FRANXX?",
            ),
        )
        assertTrue(chips.none { it.contains("me conta mais", true) })
        assertTrue(chips.none { it.contains("vale a pena", true) })
        assertTrue(chips.any { it.contains("onde assistir", true) })
    }

    @Test
    fun fonteEmSilencioSemPedido() {
        val texto = "Não indico pra ela porque " +
            "tem violência pesada. Pesquisa " +
            "paralela no Kitsu achou outro título."
        val limpo = ReiRespostaCurta
            .limparFonteNaoPedida(
                texto,
                "vale a pena indicar pra ela?",
            )
        assertFalse(limpo.contains("Kitsu"))
        assertFalse(
            limpo.contains("Pesquisa paralela"),
        )
        // Fonte pedida fica.
        assertEquals(
            texto,
            ReiRespostaCurta.limparFonteNaoPedida(
                texto, "pesquisa so no kitsu",
            ),
        )
    }

    @Test
    fun tetoGenerosoSemLimiteRigido() {
        assertEquals(
            650,
            ReiRespostaCurta.tetoTokens(
                "Pergunta atual: oi, tudo bem?",
            ),
        )
        assertEquals(
            1800,
            ReiRespostaCurta.tetoCaracteres(
                "Pergunta atual: oi, tudo bem?",
            ),
        )
        assertEquals(
            800,
            ReiRespostaCurta.tetoTokens(
                "qual a diferenca entre shounen " +
                    "e seinen?",
            ),
        )
        assertEquals(
            2500,
            ReiRespostaCurta.tetoCaracteres(
                "qual a diferenca entre shounen " +
                    "e seinen?",
            ),
        )
        // Multi teto menor por velocidade
        // (print 10840 >1min): 7 itens cabem
        // em 3000 tokens sem textao.
        assertEquals(
            3000,
            ReiRespostaCurta.tetoTokens(exatas28),
        )
        assertEquals(
            7900,
            ReiRespostaCurta
                .tetoCaracteres(exatas28),
        )
    }

    @Test
    fun completarNumeradasSeteBlocosSemVazamento() {
        val itens = ReiRespostaCurta
            .segmentarNumeradas(exatas28)
        // Provedor respondeu so alguns e fora
        // de ordem: completa faltante no numero
        // dele, sem vazar item no vizinho.
        val parcial = """
            4. Shounen e pra garotos, seinen pra adultos e shoujo pra garotas.
            2. Não indico pra ela, porque apesar do desenho bonito tem violência pesada.
        """.trimIndent()
        val completo = ReiRespostaCurta
            .completarNumeradas(
                parcial, itens,
                mapOf(
                    8 to "Não some não: o arquivo " +
                        "continua no celular.",
                ),
            )
        val linhas = completo.lines()
        assertEquals(7, linhas.size)
        assertEquals(
            listOf(2, 3, 4, 5, 6, 7, 8),
            linhas.map {
                it.substringBefore('.').toInt()
            },
        )
        assertTrue(linhas[0].contains("Não indico"))
        assertTrue(
            linhas[1].contains("Não consegui"),
        )
        assertTrue(linhas[2].contains("Shounen"))
        assertFalse(linhas[2].contains("Made in Abyss"))
        assertTrue(
            linhas[6].contains("continua no celular"),
        )
    }

    // QA/Juiz 2026-12-27 bloqueante 1: limpar
    // fonte antes de completar apagava as
    // quebras e os marcadores 3-8 viravam
    // "Nao consegui". Conteudo de TODAS as
    // linhas 2-8 tem que sobreviver.
    @Test
    fun limparFontePreservaTodasLinhas2a8() {
        val itens = ReiRespostaCurta
            .segmentarNumeradas(exatas28)
        val resposta = """
            2. Não indico pra ela, porque tem violência pesada.
            3. Com uma hora por dia, pega um anime fechado primeiro. Pesquisa paralela no Kitsu achou isso.
            4. Shounen é pra garotos, seinen pra adultos e shoujo pra garotas.
            5. Não sempre: nota é média de quem assistiu.
            6. Indico cinco curtinhos de comédia romântica dublados.
            7. O segundo equilibra comédia e romance curtinho.
            8. Não some não: o arquivo continua no celular.
        """.trimIndent()
        val limpa = ReiRespostaCurta
            .limparFonteNaoPedida(
                resposta, exatas28,
            )
        assertFalse(limpa.contains("Kitsu"))
        assertFalse(
            limpa.contains("Pesquisa paralela"),
        )
        assertEquals(7, limpa.lines().size)
        val completo = ReiRespostaCurta
            .completarNumeradas(limpa, itens)
        val linhas = completo.lines()
        assertEquals(7, linhas.size)
        assertEquals(
            listOf(2, 3, 4, 5, 6, 7, 8),
            linhas.map {
                it.substringBefore('.').toInt()
            },
        )
        assertTrue(linhas[0].contains("Não indico"))
        assertTrue(
            linhas[1].contains("anime fechado"),
        )
        assertTrue(linhas[2].contains("Shounen"))
        assertTrue(linhas[3].contains("Não sempre"))
        assertTrue(linhas[4].contains("cinco"))
        assertTrue(linhas[5].contains("segundo"))
        assertTrue(
            linhas[6].contains("continua no celular"),
        )
        assertFalse(completo.contains("Não consegui"))
    }

    // QA/Juiz bloqueante 2: item de lista com
    // 5 titulos nao pode ser cortado em 3
    // frases nem a sublista 1-5 colidir com
    // os itens 2-8.
    @Test
    fun completarListaCincoTitulosSemColisao() {
        val itens = ReiRespostaCurta
            .segmentarNumeradas(exatas28)
        val titulos = listOf(
            "Titulo Alfa", "Titulo Beta",
            "Titulo Gama", "Titulo Delta",
            "Titulo Epsilon",
        )
        val sublista = titulos.mapIndexed { i, t ->
            "${i + 1}. $t porque é curtinho " +
                "e dublado."
        }.joinToString("\n")
        // Sem trimIndent: a sublista interpolada
        // sem indentacao zeraria o trim e os
        // itens ficariam indentados (sublista).
        val resposta = listOf(
            "2. Não indico pra ela, porque tem " +
                "violência pesada.",
            "3. Com uma hora por dia, pega um " +
                "anime fechado primeiro.",
            "4. Shounen é pra garotos, seinen " +
                "pra adultos e shoujo pra garotas.",
            "5. Não sempre: nota é média de " +
                "quem assistiu.",
            "6. Indico esses cinco:",
            sublista,
            "7. O segundo é Titulo Beta porque " +
                "equilibra comédia e romance.",
            "8. Não some não: o arquivo " +
                "continua no celular.",
        ).joinToString("\n")
        val completo = ReiRespostaCurta
            .completarNumeradas(resposta, itens)
        for (titulo in titulos) {
            assertTrue(
                "titulo $titulo no item 6: $completo",
                completo.contains(titulo),
            )
        }
        // Top-level na sequencia esperada 2-8:
        // linhas 2-5 da sublista nao contam.
        val top = mutableListOf<String>()
        var esperado = 2
        for (linha in completo.lines()) {
            val numero = linha.substringBefore('.')
                .toIntOrNull()
            if (numero == esperado) {
                top += linha
                esperado++
            }
        }
        assertEquals(
            listOf(2, 3, 4, 5, 6, 7, 8),
            top.map {
                it.substringBefore('.').toInt()
            },
        )
        // Sublista nao sobrescreve item vizinho.
        assertTrue(top[1].contains("anime fechado"))
        assertTrue(top[2].contains("Shounen"))
        assertTrue(top[3].contains("Não sempre"))
        assertTrue(top[5].contains("Titulo Beta"))
        assertTrue(
            top[6].contains("continua no celular"),
        )
        assertFalse(completo.contains("Não consegui"))
        // Variante bullet e variante colada numa
        // linha so tambem guardam os 5 titulos.
        val bullet = resposta.replace(
            sublista,
            titulos.joinToString("\n") {
                "- $it porque é curtinho e dublado."
            },
        )
        val completoBullet = ReiRespostaCurta
            .completarNumeradas(bullet, itens)
        for (titulo in titulos) {
            assertTrue(
                "bullet $titulo: $completoBullet",
                completoBullet.contains(titulo),
            )
        }
        val colada = resposta.replace(
            "6. Indico esses cinco:\n$sublista",
            "6. Indico: " + titulos.mapIndexed {
                i, t ->
                "${i + 1}. $t porque é curtinho."
            }.joinToString(" "),
        )
        val completoColada = ReiRespostaCurta
            .completarNumeradas(colada, itens)
        for (titulo in titulos) {
            assertTrue(
                "colada $titulo: $completoColada",
                completoColada.contains(titulo),
            )
        }
        assertTrue(
            completoColada.contains(
                "7. O segundo é Titulo Beta",
            ),
        )
    }

    // QA/Juiz bloqueante 3: teto pelo prompt
    // montado (com instrucaoCurta) sempre
    // caia em explicacao e a multi nao
    // segmentava. Teto e pela pergunta crua
    // e pelos itens segmentados.
    @Test
    fun tetoPeloPromptMontadoUsaPerguntaCrua() {
        val instrucao = ReiRespostaCurta
            .instrucaoCurta(exatas28)
        val promptMulti = "Pergunta atual: são 7 " +
            "perguntas numeradas numa mensagem " +
            "so. Responda TODAS, na mesma ordem " +
            "e com os mesmos numeros:\n" +
            exatas28 + "\n\nDados por item " +
            "(uso interno):\n[6] Cards deste " +
            "item:\n- 1. Titulo Alfa\n\n" +
            instrucao
        assertEquals(
            3000,
            ReiRespostaCurta.tetoTokens(promptMulti),
        )
        assertEquals(
            3000 + 7 * 700,
            ReiRespostaCurta
                .tetoCaracteres(promptMulti),
        )
        // Retry curto da multi: mesmo teto real.
        val curto = ReiKiloClient
            .promptCurto(promptMulti)
        assertEquals(
            3000,
            ReiRespostaCurta.tetoTokens(curto),
        )
        // Simples com instrucao de explicar no
        // prompt montado nao vira teto detalhe.
        val promptSimples = "Pergunta atual: oi, " +
            "tudo bem?\n\nDados de ferramenta " +
            "do app: " +
            ReiRespostaCurta.instrucaoCurta(
                "oi, tudo bem?",
            )
        assertEquals(
            650,
            ReiRespostaCurta
                .tetoTokens(promptSimples),
        )
        assertEquals(
            1800,
            ReiRespostaCurta
                .tetoCaracteres(promptSimples),
        )
        // Explicacao pedida na pergunta crua
        // continua sendo a excecao.
        val promptExplicacao = "Pergunta atual: " +
            "qual a diferenca entre shounen e " +
            "seinen?\n\nDados de ferramenta " +
            "do app: " + instrucao
        assertEquals(
            800,
            ReiRespostaCurta
                .tetoTokens(promptExplicacao),
        )
        assertEquals(
            2500,
            ReiRespostaCurta
                .tetoCaracteres(promptExplicacao),
        )
    }

    // QA/Juiz bloqueante A: frase unica do
    // item citando fonte nao pedida apagava o
    // item inteiro ("2. Segundo o AniList,
    // Made in Abyss tem violencia pesada,
    // entao nao indico pra ela.") e o
    // completar punha "Nao consegui". Sai so
    // a clausula da fonte; pipeline
    // limpar -> completar guarda o item.
    @Test
    fun limparFonteFraseUnicaNaoApagaItem() {
        val itens = ReiRespostaCurta
            .segmentarNumeradas(exatas28)
        val resposta = listOf(
            "2. Segundo o AniList, Made in Abyss " +
                "tem violência pesada, então não " +
                "indico pra ela.",
            "3. Com uma hora por dia, pega um " +
                "anime fechado primeiro.",
            "4. Shounen é pra garotos, seinen " +
                "pra adultos e shoujo pra garotas.",
            "5. Não sempre: nota é média de " +
                "quem assistiu.",
            "6. Indico cinco curtinhos de " +
                "comédia romântica dublados.",
            "7. O segundo equilibra comédia e " +
                "romance curtinho.",
            "8. Não some não: o arquivo " +
                "continua no celular.",
        ).joinToString("\n")
        val limpa = ReiRespostaCurta
            .limparFonteNaoPedida(
                resposta, exatas28,
            )
        assertFalse(limpa.contains("AniList"))
        assertFalse(limpa.contains("Segundo"))
        assertEquals(7, limpa.lines().size)
        assertTrue(
            limpa.lines()[0].contains(
                "Made in Abyss tem violência " +
                    "pesada",
            ),
        )
        assertTrue(
            limpa.lines()[0].contains(
                "não indico pra ela",
            ),
        )
        val completo = ReiRespostaCurta
            .completarNumeradas(limpa, itens)
        assertFalse(completo.contains("Não consegui"))
        assertTrue(
            completo.lines()[0].startsWith("2. "),
        )
        assertTrue(
            completo.lines()[0].contains(
                "não indico pra ela",
            ),
        )
        // Held-outs da mesma forma: de acordo
        // com, pesquisei e adjunto no meio, em
        // frase unica, nunca esvaziam o item.
        for (frase in listOf(
            "2. De acordo com o Kitsu, Frieren " +
                "é leve e bonito, então indico " +
                "pra ela.",
            "2. Pesquisei no AniList e Made in " +
                "Abyss tem violência pesada.",
            "2. Made in Abyss tem violência " +
                "pesada, segundo o AniList, " +
                "então não indico pra ela.",
        )) {
            val limpaVariante = ReiRespostaCurta
                .limparFonteNaoPedida(
                    frase, exatas28,
                )
            assertFalse(
                "$frase -> $limpaVariante",
                limpaVariante.contains("AniList") ||
                    limpaVariante.contains("Kitsu"),
            )
            assertTrue(
                "$frase -> $limpaVariante",
                limpaVariante.startsWith("2. ") &&
                    limpaVariante.length > 12,
            )
        }
    }

    // QA/Juiz bloqueante B: teto de 3 frases
    // cortava a explicacao do item 4 (6
    // frases com exemplo de cada). Explicacao
    // fica inteira, curta ou grande conforme
    // o necessario, mesmo sem pedirem
    // explicacao; o teto da multi ja limita
    // o total.
    @Test
    fun explicacaoItem4SeisFrasesSemCorte() {
        val itens = ReiRespostaCurta
            .segmentarNumeradas(exatas28)
        val explicacao = listOf(
            "Shounen é voltado pra garotos, com " +
                "ação e superação.",
            "Um exemplo é Naruto, que cresce " +
                "treinando e lutando.",
            "Seinen é pra adultos, com temas " +
                "mais pesados.",
            "Um exemplo é Berserk, bem mais " +
                "sombrio.",
            "Shoujo é voltado pra garotas, com " +
                "foco em sentimentos.",
            "Um exemplo é Fruits Basket, " +
                "delicado e emocional.",
        )
        val resposta = listOf(
            "2. Não indico pra ela, porque tem " +
                "violência pesada.",
            "3. Com uma hora por dia, pega um " +
                "anime fechado primeiro.",
            "4. " + explicacao.joinToString(" "),
            "5. Não sempre: nota é média de " +
                "quem assistiu.",
            "6. Indico cinco curtinhos de " +
                "comédia romântica dublados.",
            "7. O segundo equilibra comédia e " +
                "romance curtinho.",
            "8. Não some não: o arquivo " +
                "continua no celular.",
        ).joinToString("\n")
        val completo = ReiRespostaCurta
            .completarNumeradas(resposta, itens)
        for (frase in explicacao) {
            assertTrue(
                "frase da explicacao: $frase",
                completo.contains(frase),
            )
        }
        assertFalse(completo.contains("Não consegui"))
    }

    // QA/Juiz bloqueante B held-out: "Me
    // passa 5..." (e quais/me da) com lista
    // inline depois de dois-pontos. Os 5
    // titulos ficam, sem corte de frases, e
    // o item seguinte (6 = 5 + 1) nao e
    // engolido como titulo da sublista.
    @Test
    fun listaMePassaInlineSemCorteNemColisao() {
        val titulos = listOf(
            "Titulo Alfa", "Titulo Beta",
            "Titulo Gama", "Titulo Delta",
            "Titulo Epsilon",
        )
        val inline = titulos.mapIndexed { i, t ->
            "${i + 1}. $t porque é curtinho " +
                "e dublado."
        }.joinToString(" ")
        for (pedido in listOf(
            "Me passa 5 animes de comédia " +
                "romântica dublados curtinhos.",
            "Quais 5 animes de comédia " +
                "romântica dublados curtinhos?",
            "Me dá 5 animes de comédia " +
                "romântica dublados curtinhos.",
        )) {
            assertTrue(
                "pedeLista: $pedido",
                ReiRespostaCurta.pedeLista(pedido),
            )
            assertEquals(
                5,
                ReiRespostaCurta
                    .quantidadeLista(pedido),
            )
            val pergunta = listOf(
                "4. Qual a diferença entre " +
                    "shounen, seinen e shoujo?",
                "5. $pedido",
                "6. Depois me fala só o segundo " +
                    "da lista e por quê.",
                "7. Se eu apagar um anime da " +
                    "biblioteca, o arquivo some?",
            ).joinToString("\n")
            val itens = ReiRespostaCurta
                .segmentarNumeradas(pergunta)
            assertEquals(
                listOf(4, 5, 6, 7),
                itens.map { it.numero },
            )
            val resposta = listOf(
                "4. Shounen é pra garotos, " +
                    "seinen pra adultos e " +
                    "shoujo pra garotas.",
                "5. Indico esses: $inline",
                "6. O segundo é Titulo Beta " +
                    "porque equilibra comédia " +
                    "e romance.",
                "7. Não some não: o arquivo " +
                    "continua no celular.",
            ).joinToString("\n")
            val completo = ReiRespostaCurta
                .completarNumeradas(resposta, itens)
            for (titulo in titulos) {
                assertTrue(
                    "$pedido titulo $titulo: " +
                        completo,
                    completo.contains(titulo),
                )
            }
            assertTrue(
                "$pedido item 6: $completo",
                completo.contains(
                    "6. O segundo é Titulo Beta",
                ),
            )
            assertTrue(
                completo.contains(
                    "7. Não some não",
                ),
            )
            assertFalse(
                completo.contains("Não consegui"),
            )
        }
        // "se passa" nao e pedido de lista.
        assertFalse(
            ReiRespostaCurta.pedeLista(
                "o que se passa em Frieren?",
            ),
        )
    }

    @Test
    fun factualSimplesTetoEExclusoes() {
        assertTrue(
            ReiRespostaCurta.ehFactualSimples(
                "quantos episodios tem Frieren?",
            ),
        )
        assertTrue(
            ReiRespostaCurta.ehFactualSimples(
                "qual o estudio e o ano de Frieren?",
            ),
        )
        assertTrue(
            ReiRespostaCurta.ehFactualSimples(
                "onde assistir Horimiya?",
            ),
        )
        assertEquals(
            450,
            ReiRespostaCurta.tetoTokens(
                "quantos episodios tem Frieren?",
            ),
        )
        assertEquals(
            900,
            ReiRespostaCurta.tetoCaracteres(
                "quantos episodios tem Frieren?",
            ),
        )
        // Opiniao/recomendacao/sinopse/resumo
        // e explicacao nao esfriam nem encurtam.
        for (pergunta in listOf(
            "Frieren e bom? qual a nota?",
            "vale a pena ver Frieren? quantos episodios tem?",
            "me recomenda um anime de 2020",
            "o que voce acha do estudio de Frieren?",
            "me conta a sinopse e o ano de Frieren",
            "resume Frieren, quantas temporadas tem?",
            "por que Frieren tem essa nota?",
        )) {
            assertFalse(
                pergunta,
                ReiRespostaCurta
                    .ehFactualSimples(pergunta),
            )
        }
    }

    @Test
    fun detalheEMultiIntactos() {
        assertEquals(
            6000,
            ReiRespostaCurta.tetoTokens(
                "explica tudo detalhado: quantos " +
                    "episodios tem Frieren?",
            ),
        )
        assertEquals(
            16000,
            ReiRespostaCurta.tetoCaracteres(
                "explica tudo detalhado: quantos " +
                    "episodios tem Frieren?",
            ),
        )
        val multi = "1. quantos episodios tem Frieren?\n" +
            "2. qual o ano de Horimiya?"
        assertFalse(
            ReiRespostaCurta.ehFactualSimples(multi),
        )
        assertEquals(
            600 + 2 * 350,
            ReiRespostaCurta.tetoTokens(multi),
        )
        assertEquals(
            3000 + 2 * 700,
            ReiRespostaCurta.tetoCaracteres(multi),
        )
    }

    @Test
    fun promptCurtoPreservaNumeradas() {
        val longo = "Pergunta atual: perguntas " +
            "numeradas\n" + exatas28 + "\n" +
            "[6] Cards deste item:\n" +
            "- 1. Romance Curto Um\n" +
            "x".repeat(2500)
        val curto = ReiKiloClient.promptCurto(longo)
        for (n in 2..8) {
            assertTrue(
                "item $n no promptCurto",
                curto.contains("$n."),
            )
        }
        assertTrue(curto.contains("Made in Abyss"))
        assertTrue(curto.contains("[6]"))
    }

    // Grupo 2: fala natural do print e
    // variacoes sao dica de card/fallback,
    // nunca portao do modelo.
    @Test
    fun totalEpisodiosFalaNatural() {
        for (q in listOf(
            "Horimiya é bom tem quanto episodios?",
            "Horimiya é bom tem quanto episodios",
            "Horimiya é bom quantos episodios tem",
            "Horimiya é bom tem qnt eps",
            "quantos eps tem Horimiya",
            "Horimiya tem quanto episodios",
        )) {
            assertTrue(
                q,
                ReiRespostaCurta
                    .perguntaTotalEpisodios(q),
            )
        }
        val horimiya = AiAnimeCard(
            animeId = 0L,
            title = "Horimiya",
            year = 2021,
            genres = listOf("Romance", "Drama"),
            scoreLabel = "★ 8,2",
            aniListId = 124080,
            episodes = 13,
        )
        val combinado = ReiRespostaCurta
            .respostaOpiniaoEEpisodiosConfirmados(
                "Horimiya é bom tem quanto episodios?",
                listOf(horimiya),
            )
        assertTrue(
            "combinado print: $combinado",
            combinado.orEmpty()
                .startsWith("É bom, sim") &&
                !combinado.orEmpty()
                    .contains("Vale a pena") &&
                combinado.orEmpty()
                    .contains("13 episódios"),
        )
    }

    // Resposta media valida nao e cortada
    // por limitarFrases; textao continua
    // limitado em frases completas.
    @Test
    fun limitarFrasesNaoCortaMediaValida() {
        val media = "Horimiya é bom, sim, porque " +
            "o romance é leve e direto. O casal " +
            "conversa de verdade, sem enrolação. " +
            "Ele tem 13 episódios no total."
        assertEquals(
            media,
            ReiRespostaCurta.limitarFrases(media, 2),
        )
        val textao = (1..40).joinToString(" ") {
            "Frase numero $it com bastante " +
                "conteudo pra passar do teto " +
                "padrao de caracteres do Rei."
        }
        val cortado = ReiRespostaCurta
            .limitarFrases(textao, 2)
        assertTrue(cortado.length < textao.length)
        assertTrue(cortado.endsWith("."))
    }
}
