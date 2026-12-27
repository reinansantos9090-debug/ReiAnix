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
        val instrucao = ReiRespostaCurta
            .instrucaoCurta(exatas28)
        assertTrue(instrucao.contains("curto e natural"))
        assertTrue(
            instrucao.contains(
                "Responda tudo que foi perguntado",
            ),
        )
        assertTrue(
            instrucao.contains(
                "explique o porque mesmo sem " +
                    "pedirem explicacao",
            ),
        )
        assertTrue(
            instrucao.contains(
                "tamanho e curto ou grande " +
                    "dependendo da explicacao",
            ),
        )
        assertTrue(
            instrucao.contains("sem violencia"),
        )
        assertTrue(
            instrucao.contains("sem sermao"),
        )
        assertFalse(
            instrucao.contains("responda completo"),
        )
        // Prompt online na mesma linha.
        val sistema = ReiKiloClient.SYSTEM_PROMPT
        assertTrue(sistema.contains("Curto e natural"))
        assertTrue(
            sistema.contains(
                "explique o porquê mesmo sem pedirem",
            ),
        )
        assertFalse(
            sistema.contains("responda completo"),
        )
        assertFalse(
            sistema.contains("sem resumir"),
        )
        assertFalse(
            sistema.contains(
                "Quando a fonte importar, cite",
            ),
        )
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
    fun tetoBaixoComExcecaoExplicacaoEMulti() {
        assertEquals(
            900,
            ReiRespostaCurta.tetoTokens(
                "Pergunta atual: oi, tudo bem?",
            ),
        )
        assertTrue(
            ReiRespostaCurta.tetoTokens(
                "qual a diferenca entre shounen " +
                    "e seinen?",
            ) > 900,
        )
        assertTrue(
            ReiRespostaCurta.tetoTokens(exatas28) >
                900,
        )
        assertTrue(
            ReiRespostaCurta
                .tetoCaracteres(exatas28) > 1100,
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
}
