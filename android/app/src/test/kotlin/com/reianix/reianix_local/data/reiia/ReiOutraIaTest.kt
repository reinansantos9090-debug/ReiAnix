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
            assertTrue(p.contains("sem limite rígido"))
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
                    AiAnimeCard(1, "Horimiya"),
                    AiAnimeCard(2, "Toradora"),
                    AiAnimeCard(3, "Lovely Complex"),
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
}
