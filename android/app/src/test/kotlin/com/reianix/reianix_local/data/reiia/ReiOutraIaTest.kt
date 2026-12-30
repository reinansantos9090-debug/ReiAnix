package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Outra IA sem excecoes (2026-12-27):
 * personalidade, liberdade, contexto,
 * fontes complementares e acao preparada. */
class ReiOutraIaTest {

    @Test
    fun promptsPersonalidadeLiberdadeSemProibicoes() {
        // Prompt unico curto/direto aprovado:
        // CURTO e o mesmo SYSTEM_PROMPT, sem
        // repetir regra no turno.
        assertEquals(
            ReiKiloClient.SYSTEM_PROMPT,
            ReiKiloClient.SYSTEM_PROMPT_CURTO,
        )
        val p = ReiKiloClient.SYSTEM_PROMPT
        assertTrue(p.contains("amigável"))
        assertTrue(p.contains("empatia"))
        assertTrue(p.contains("humor leve"))
        assertTrue(
            p.contains("sem repetir a pergunta"),
        )
        assertTrue(
            p.contains("2 a 3 frases médias"),
        )
        // Grupo 2: tamanho medio completo,
        // nao o mais curto possivel; factual
        // e frase completa natural e a
        // identidade e a apresentacao do Rei.
        assertTrue(
            p.contains(
                "geralmente 2 frases médias",
            ),
        )
        assertTrue(
            p.contains(
                "frase completa e natural",
            ),
        )
        // Identidade sem fala pronta entre
        // aspas (eco vazava no print 10941):
        // mascote/assistente, so anime e so
        // verdade confirmada sobre o app.
        // So prompt (2026-12-30): sem
        // frase de identidade pronta.
        assertFalse(
            p.contains(
                "Eu sou o Rei, o mascote e " +
                    "assistente virtual do " +
                    "ReiAnix, fui criado pela " +
                    "equipe do ReiAnix para " +
                    "ajudar você com tudo o que " +
                    "precisar por aqui.",
            ),
        )
        assertTrue(
            p.contains(
                "Sobre Rei/ReiAnix, só verdade " +
                    "confirmada",
            ),
        )
        assertFalse(
            p.contains("equipe do Reinan"),
        )
        assertTrue(
            p.contains("Sugestão só se útil e nova"),
        )
        // Receita Nyx: markdown so negrito
        // no titulo (marcador do card).
        assertTrue(p.contains("**negrito só em nome de anime**"))
        assertFalse(p.contains("Markdown suportado"))
        assertFalse(
            p.contains("sem alternativa que não"),
        )
        assertFalse(
            p.contains("Kitsu só quando pedirem"),
        )
        assertTrue(p.contains("complementares"))
        assertTrue(
            p.contains("fonte exclusiva pedida"),
        )
        assertTrue(p.contains("confirma"))
        assertTrue(p.contains("nunca finja"))
        // Delta do turno: vazio sem restricao;
        // sem violencia entra so quando pedido.
        assertEquals(
            "",
            ReiRespostaCurta
                .instrucaoCurta("recomenda romance"),
        )
        assertTrue(
            ReiRespostaCurta.instrucaoCurta(
                "recomenda romance sem violencia",
            ).contains("sem violencia"),
        )
    }

    @Test
    fun contextoUltimasTrocasEReferencias() {
        val historico = listOf(
            ReiIaMessage(
                "1", true,
                "recomenda romance curto",
            ),
            ReiIaMessage(
                "2", false,
                "Indico estes:\n" +
                    "1. Horimiya\n2. Toradora\n" +
                    "3. Lovely Complex",
                cards = listOf(
                    AiAnimeCard(
                        0, "Horimiya", aniListId = 1,
                    ),
                    AiAnimeCard(
                        0, "Toradora", aniListId = 2,
                    ),
                    AiAnimeCard(
                        0, "Lovely Complex",
                        aniListId = 3,
                    ),
                ),
            ),
            ReiIaMessage(
                "3", true, "quais sao meus favoritos",
            ),
        )
        val resumo = ReiContextoConversa.resumoMinimo(
            historico,
            "e a segunda opcao, vale a pena?",
            "Toradora",
        )
        assertTrue(resumo.contains("Toradora"))
        assertTrue(resumo.contains("Horimiya"))
        // Ordinal resolvido no resumo; a regra
        // de nao repetir mora no prompt unico.
        assertTrue(
            resumo.contains(
                "A opcao 2 citada e: Toradora",
            ),
        )
        assertTrue(
            resumo.contains("Opcoes ja mostradas"),
        )
        // Fala privada nao entra no resumo.
        assertFalse(resumo.contains("meus favoritos"))
        assertEquals(
            2,
            ReiContextoConversa.referenciaOrdinal(
                "a segunda opcao",
            ),
        )
    }

    @Test
    fun fontesFallbackGateExclusiva() {
        assertTrue(
            ReiFontes.fallbackKitsuPermitido(
                "recomenda romance",
            ),
        )
        assertFalse(
            ReiFontes.fallbackKitsuPermitido(
                "recomenda romance so do anilist",
            ),
        )
        assertFalse(
            ReiFontes.fallbackKitsuPermitido(
                "recomenda romance sem kitsu",
            ),
        )
        assertTrue(
            ReiFontes.fallbackAniListPermitido(
                "recomenda romance pelo kitsu",
            ),
        )
        assertFalse(
            ReiFontes.fallbackAniListPermitido(
                "recomenda romance so do kitsu",
            ),
        )
        assertFalse(
            ReiFontes.fallbackAniListPermitido(
                "recomenda romance sem anilist",
            ),
        )
        // Complemento parcial preenche vagas.
        assertTrue(
            ReiKitsuFallback.deveCompletarComKitsu(
                aniListQtd = 2, cap = 5,
                toggleAtivo = true,
            ),
        )
        assertFalse(
            ReiKitsuFallback.deveCompletarComKitsu(
                aniListQtd = 5, cap = 5,
                toggleAtivo = true,
            ),
        )
    }

    @Test
    fun acaoPedidoFavoritarSemFingir() {
        val p = ReiAcao.pedido(
            "favorita horimiya pra mim",
        )
        assertTrue(p!!.favoritar)
        assertEquals("horimiya", p.termo)
        val r = ReiAcao.pedido(
            "remove toradora dos favoritos",
        )
        assertFalse(r!!.favoritar)
        assertEquals("toradora", r.termo)
        val esse = ReiAcao.pedido("favorita esse")
        assertTrue(esse!!.favoritar)
        assertNull(esse.termo)
        assertNull(
            ReiAcao.pedido("quais sao meus favoritos"),
        )
        assertNull(
            ReiAcao.pedido("recomenda um romance"),
        )
    }

    @Test
    fun sanitizePreservaMarkdownEListas() {
        assertEquals(
            "## Indico\n- **Horimiya**\n- Toradora",
            ReiKiloClient.sanitize(
                "## Indico\n- **Horimiya**\n" +
                    "- Toradora",
            ),
        )
    }

    @Test
    fun privacidadeAllowlistSoAnimeRecomendacao() {
        val historico = listOf(
            ReiIaMessage(
                "1", true, "recomenda romance curto",
            ),
            ReiIaMessage(
                "2", false,
                "Indico estes:\n1. Horimiya\n" +
                    "2. Toradora",
                cards = listOf(
                    AiAnimeCard(
                        0, "Horimiya",
                        aniListId = 1,
                    ),
                    AiAnimeCard(
                        0, "Toradora",
                        aniListId = 2,
                    ),
                ),
            ),
            ReiIaMessage(
                "3", false,
                "Seus favoritos sao:\n" +
                    "1. Segredo Um\n2. Segredo Dois",
                cards = listOf(
                    AiAnimeCard(10, "Segredo Um"),
                    AiAnimeCard(11, "Segredo Dois"),
                ),
            ),
            ReiIaMessage(
                "4", false,
                "Na sua biblioteca tem Segredo Tres " +
                    "e guardei na memoria que voce " +
                    "gosta de Segredo Quatro",
            ),
            ReiIaMessage(
                "5", true, "meu nome e Teste e " +
                    "moro em Lugar Nenhum",
            ),
            ReiIaMessage(
                "6", true, "to triste hoje",
            ),
        )
        val resumo = ReiContextoConversa.resumoMinimo(
            historico,
            "e a segunda opcao, vale a pena?",
            null,
        )
        assertTrue(resumo.contains("Horimiya"))
        assertFalse(resumo.contains("Segredo"))
        assertFalse(resumo.contains("favoritos"))
        assertFalse(resumo.contains("biblioteca"))
        assertFalse(resumo.contains("Teste"))
        assertFalse(resumo.contains("triste"))
        // Ordinal nao resolve fala privada: a
        // ultima fala do Rei e a biblioteca/
        // memoria, entao opcoes vem vazia.
        assertTrue(
            ReiContextoConversa
                .opcoesDaUltimaFala(historico)
                .isEmpty(),
        )
        assertFalse(
            ReiContextoConversa.falaPermitida(
                historico[2],
            ),
        )
        assertTrue(
            ReiContextoConversa.falaPermitida(
                historico[1],
            ),
        )
    }

    @Test
    fun acaoNegacaoInterrogativaEMulti() {
        assertNull(
            ReiAcao.pedido("nao favorita horimiya"),
        )
        assertNull(
            ReiAcao.pedido(
                "nunca remove toradora dos favoritos",
            ),
        )
        assertNull(
            ReiAcao.pedido("sem favoritar horimiya"),
        )
        assertNull(
            ReiAcao.pedido("voce favoritou horimiya?"),
        )
        assertNull(
            ReiAcao.pedido(
                "se eu favoritar horimiya o que acontece?",
            ),
        )
        assertNull(
            ReiAcao.pedido("favorita horimiya?"),
        )
        assertNull(
            ReiAcao.pedido("da pra favoritar horimiya?"),
        )
        // Pedido educado e positivo continua.
        val educado = ReiAcao.pedido(
            "pode favoritar horimiya pra mim?",
        )
        assertTrue(educado!!.favoritar)
        assertEquals("horimiya", educado.termo)
        val esquece = ReiAcao.pedido(
            "nao esquece de favoritar horimiya",
        )
        assertEquals("horimiya", esquece!!.termo)
        // Multi nao e sequestrado pela acao.
        assertTrue(
            ReiAcao.ehMultiPedido(
                "favorita horimiya e recomenda " +
                    "um romance",
            ),
        )
        assertTrue(
            ReiAcao.ehMultiPedido(
                "1. favorita horimiya " +
                    "2. recomenda romance",
            ),
        )
        assertFalse(
            ReiAcao.ehMultiPedido(
                "favorita horimiya pra mim",
            ),
        )
    }

    @Test
    fun fonteExclusivaMultiPropagaGateItem() {
        val toda = "recomenda romance " +
            "so do anilist e indica comedia"
        assertFalse(
            ReiFontes.fallbackKitsuPermitidoItem(
                "indica comedia", toda,
            ),
        )
        assertTrue(
            ReiFontes.fallbackAniListPermitidoItem(
                "indica comedia", toda,
            ),
        )
        // Item com fonte propria manda nele.
        assertTrue(
            ReiFontes.fallbackKitsuPermitidoItem(
                "recomenda romance so do kitsu",
                toda,
            ),
        )
        assertFalse(
            ReiFontes.fallbackAniListPermitidoItem(
                "recomenda romance so do kitsu",
                toda,
            ),
        )
        val semKitsu = "recomenda romance sem kitsu"
        assertFalse(
            ReiFontes.fallbackKitsuPermitidoItem(
                "indica comedia", semKitsu,
            ),
        )
    }

    @Test
    fun completarVagasParcialViceVersa() {
        val principal = listOf(
            AiAnimeCard(0, "Horimiya"),
            AiAnimeCard(0, "Toradora"),
        )
        val complemento = listOf(
            AiAnimeCard(0, "horimiya"),
            AiAnimeCard(0, "Lovely Complex"),
            AiAnimeCard(0, "Fruits Basket"),
            AiAnimeCard(0, "Extra"),
        )
        assertEquals(
            listOf(
                "Horimiya", "Toradora",
                "Lovely Complex", "Fruits Basket",
            ),
            ReiKitsuFallback.completarVagas(
                principal, complemento, 4,
            ).map { it.title },
        )
        assertTrue(
            ReiKitsuFallback.deveCompletarComAniList(
                kitsuQtd = 2, cap = 5,
            ),
        )
        assertFalse(
            ReiKitsuFallback.deveCompletarComAniList(
                kitsuQtd = 5, cap = 5,
            ),
        )
    }

    @Test
    fun capaCardKitsuCadeiaHttps() {
        val anime =
            com.reianix.reianix_local.data.catalog
                .ReiAnixCatalogAnime(
                    source = com.reianix
                        .reianix_local.data.catalog
                        .ReiAnixCatalogSource.KITSU,
                    ids = com.reianix
                        .reianix_local.data.catalog
                        .ReiAnixExternalCatalogIds(
                            kitsuId = "1",
                        ),
                    title = "Horimiya",
                    coverUrl =
                        "https://media.kitsu.app/poster.jpg",
                    backdropUrl =
                        "https://media.kitsu.app/back.jpg",
                    bannerUrl =
                        "https://media.kitsu.app/banner.jpg",
                )
        val card = ReiKitsuFallback.card(anime)
        assertEquals(
            "https://media.kitsu.app/poster.jpg",
            card.coverUrl,
        )
        assertEquals(3, card.coverUrls.size)
        assertTrue(
            card.detail!!.contains("Fonte: Kitsu"),
        )
    }

    @Test
    fun markdownSanitizePareadoMesmaLinha() {
        assertEquals(
            "**Horimiya** e *Toradora* `codigo` " +
                "[link](https://example.com)",
            ReiKiloClient.sanitize(
                "**Horimiya** e *Toradora* " +
                    "`codigo` " +
                    "[link](https://example.com)",
            ),
        )
        // ** sem par na linha sai, nao pareia
        // com a linha seguinte.
        assertEquals(
            "Horimiya solto\n**Toradora**",
            ReiKiloClient.sanitize(
                "**Horimiya solto\n**Toradora**",
            ),
        )
    }

    @Test
    fun tetoPadraoCurtoIgualPrompt() {
        // Teto padrao medio (Grupo 2): 650
        // tokens / 1800 caracteres, sem
        // forcar ultra-curto nem virar textao.
        assertEquals(
            650,
            ReiRespostaCurta.tetoTokens("oi"),
        )
        assertEquals(
            1800,
            ReiRespostaCurta.tetoCaracteres("oi"),
        )
        assertEquals(
            ReiRespostaCurta.TETO_TOKENS_PADRAO,
            ReiRespostaCurta.tetoTokens("oi"),
        )
        assertTrue(
            ReiKiloClient.SYSTEM_PROMPT.contains(
                "2 a 3 frases médias",
            ),
        )
        assertEquals(
            "",
            ReiRespostaCurta.instrucaoCurta("oi"),
        )
    }
}
