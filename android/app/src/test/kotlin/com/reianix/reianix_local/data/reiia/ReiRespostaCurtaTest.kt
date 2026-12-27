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
            500 + 7 * 220,
            ReiRespostaCurta.tetoTokens(promptMulti),
        )
        assertEquals(
            400 + 7 * 320,
            ReiRespostaCurta
                .tetoCaracteres(promptMulti),
        )
        // Retry curto da multi: mesmo teto real.
        val curto = ReiKiloClient
            .promptCurto(promptMulti)
        assertEquals(
            500 + 7 * 220,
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
            900,
            ReiRespostaCurta
                .tetoTokens(promptSimples),
        )
        assertEquals(
            1100,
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
            1600,
            ReiRespostaCurta
                .tetoTokens(promptExplicacao),
        )
        assertEquals(
            1500,
            ReiRespostaCurta
                .tetoCaracteres(promptExplicacao),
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
