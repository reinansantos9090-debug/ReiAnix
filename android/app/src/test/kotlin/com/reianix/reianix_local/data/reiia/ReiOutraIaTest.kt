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
        for (p in listOf(
            ReiKiloClient.SYSTEM_PROMPT,
            ReiKiloClient.SYSTEM_PROMPT_CURTO,
        )) {
            assertTrue(p.contains("amigável"))
            assertTrue(p.contains("empatia"))
            assertTrue(p.contains("humor espontâneo"))
            assertTrue(p.contains("brincadeira"))
            assertTrue(p.contains("irritação"))
            assertTrue(p.contains("confusão"))
            assertTrue(p.contains("sem roteiro"))
            assertTrue(
                p.contains("Sugestão adicional") ||
                    p.contains("sugestão adicional"),
            )
            assertTrue(
                p.contains("Markdown") ||
                    p.contains("markdown"),
            )
            assertTrue(p.contains("teto generoso"))
            assertTrue(
                p.contains(
                    ReiRespostaCurta
                        .TETO_CHARS_PADRAO
                        .toString(),
                ),
            )
            assertFalse(
                p.contains("sem limite rígido"),
            )
            assertTrue(
                p.contains("pareado na mesma linha"),
            )
            assertFalse(p.contains("sem markdown"))
            assertFalse(
                p.contains("sem alternativa que não"),
            )
            assertFalse(
                p.contains("Kitsu só quando pedirem"),
            )
            assertTrue(
                p.contains("complementares"),
            )
            assertTrue(
                p.contains("fonte exclusiva pedida", true),
            )
            assertTrue(p.contains("confirma"))
            assertTrue(p.contains("nunca finja") ||
                p.contains("Nunca finja") ||
                p.contains("nunca diga que favoritou"))
        }
        val instrucao = ReiRespostaCurta
            .instrucaoCurta("recomenda romance")
        assertTrue(instrucao.contains("empatia"))
        assertTrue(instrucao.contains("Markdown"))
        assertTrue(
            instrucao.contains("complementares"),
        )
        assertFalse(instrucao.contains("sem markdown"))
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
        assertTrue(
            resumo.contains("nao repita pergunta"),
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
    fun tetoPadraoGenerosoIgualPrompt() {
        assertEquals(
            4000,
            ReiRespostaCurta.tetoTokens("oi"),
        )
        assertEquals(
            12000,
            ReiRespostaCurta.tetoCaracteres("oi"),
        )
        assertTrue(
            ReiRespostaCurta
                .instrucaoCurta("oi")
                .contains("12000"),
        )
        assertTrue(
            ReiRespostaCurta
                .instrucaoCurta("oi")
                .contains("pareado na mesma linha"),
        )
    }
}
