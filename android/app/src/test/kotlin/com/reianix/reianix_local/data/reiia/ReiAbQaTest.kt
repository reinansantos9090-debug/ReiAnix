package com.reianix.reianix_local.data.reiia

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Frente 6 QA A/B (2026-12-25): normal x mistura, mesmas
 * perguntas, modo teste automatizado, registro pareavel.
 * Prova a convencao de sessao, o pareamento e a regua com
 * turnos sinteticos (nenhuma frase selada, nenhum treino)
 * e o contrato de fiacao do registro na fonte: sem
 * teste_session/ab_modo no log o A/B no aparelho nao
 * pareia. Qualidade da mistura NAO se prova aqui: PASS
 * da regua = pronto p/ julgamento do Reinan no A15.
 */
class ReiAbQaTest {

    private fun turno(
        pergunta: String,
        resposta: String = "Resposta direta.",
        status: String = "ok",
        duracaoMs: Long? = 100L,
        cards: Int = 0,
        fonte: String? = "biblioteca",
    ) = ReiAbQa.TurnoAb(
        pergunta, resposta, status, duracaoMs, cards, fonte,
    )

    private val bateria = listOf(
        "recomenda 3 de romance da biblioteca",
        "qual a nota de Frieren na comunidade do AniList?",
        "e o segundo?",
    )

    @Test
    fun `sessao monta e parseia os dois lados`() {
        assertEquals(
            "ab-20261225a-normal",
            ReiAbQa.sessao(
                "20261225a", ReiAbQa.Modo.NORMAL,
            ),
        )
        assertEquals(
            ReiAbQa.SessaoAb(
                "20261225a", ReiAbQa.Modo.MISTURA,
            ),
            ReiAbQa.parseSessao("ab-20261225a-mistura"),
        )
        // Rodada com hifen interno continua parseavel.
        assertEquals(
            "r25-b",
            ReiAbQa.parseSessao("ab-r25-b-normal")?.rodada,
        )
    }

    @Test
    fun `sessao comum nao e ab`() {
        assertNull(ReiAbQa.parseSessao(null))
        assertNull(ReiAbQa.parseSessao("sessao-1"))
        assertNull(ReiAbQa.parseSessao("ab-20261225a"))
        assertNull(ReiAbQa.parseSessao("ab--normal"))
        assertNull(
            ReiAbQa.parseSessao("ab-x-normal-mistura"),
        )
    }

    @Test
    fun `mesmas perguntas sem regressao passa e lista divergencia`() {
        val normal = bateria.map { turno(it) }
        val mistura = listOf(
            turno(bateria[0], cards = 3),
            turno(bateria[1], resposta = "Nota 8,9."),
            turno(bateria[2]),
        )
        val c = ReiAbQa.comparar("20261225a", normal, mistura)
        assertTrue(c.falhas.toString(), c.pass)
        assertEquals(listOf(0, 1), c.divergencias)
        assertEquals(
            c.normal.hashBateria, c.mistura.hashBateria,
        )
        val md = ReiAbQa.registroMarkdown(c)
        assertTrue(md.contains("A/B rodada 20261225a"))
        assertTrue(md.contains("divergencias (indices): 0, 1"))
        assertTrue(md.contains("nao aprovado"))
    }

    @Test
    fun `pergunta diferente ou faltando falha fechada`() {
        val normal = bateria.map { turno(it) }
        val trocada = listOf(
            turno(bateria[0]),
            turno("pergunta que nao estava na bateria"),
            turno(bateria[2]),
        )
        val c1 = ReiAbQa.comparar("r", normal, trocada)
        assertFalse(c1.pass)
        assertTrue(
            c1.falhas.any { "indice 1" in it },
        )
        // Falha nomeia indice, nunca o texto da pergunta.
        assertFalse(
            c1.falhas.any { "bateria" in it && "nao estava" in it },
        )
        val curta = bateria.take(2).map { turno(it) }
        val c2 = ReiAbQa.comparar("r", normal, curta)
        assertFalse(c2.pass)
        assertTrue(c2.falhas.any { "completude" in it })
        val c3 = ReiAbQa.comparar("r", normal, emptyList())
        assertFalse(c3.pass)
    }

    @Test
    fun `mistura com mais crash ou generico reprova`() {
        val normal = bateria.map { turno(it) }
        val crash = listOf(
            turno(bateria[0]),
            turno(
                bateria[1],
                resposta = "Travei aqui, tenta de novo.",
                status = "erro",
            ),
            turno(bateria[2]),
        )
        val c1 = ReiAbQa.comparar("r", normal, crash)
        assertFalse(c1.pass)
        assertTrue(c1.falhas.any { "crash" in it })
        assertTrue(c1.falhas.any { "turnos ok" in it })

        val generico = listOf(
            turno(bateria[0]),
            turno(
                bateria[1],
                resposta = "Não entendi, reformula?",
            ),
            turno(
                bateria[2],
                resposta = "Nesta fase eu nao faco isso.",
            ),
        )
        val c2 = ReiAbQa.comparar("r", normal, generico)
        assertFalse(c2.pass)
        assertTrue(c2.falhas.any { "genericos" in it })
        assertEquals(2, c2.mistura.genericos)
    }

    @Test
    fun `latencia so reprova fora da folga`() {
        val normal = bateria.map {
            turno(it, duracaoMs = 1_000L)
        }
        val dentro = bateria.map {
            turno(it, duracaoMs = 2_500L)
        }
        assertTrue(
            ReiAbQa.comparar("r", normal, dentro).pass,
        )
        val fora = bateria.map {
            turno(it, duracaoMs = 9_000L)
        }
        val c = ReiAbQa.comparar("r", normal, fora)
        assertFalse(c.pass)
        assertTrue(c.falhas.any { "latencia" in it })
        // Sem duracao registrada nao inventa latencia.
        val semTempo = bateria.map {
            turno(it, duracaoMs = null)
        }
        assertTrue(
            ReiAbQa.comparar("r", normal, semTempo).pass,
        )
    }

    @Test
    fun `hash muda com ordem e nao com espaco nas pontas`() {
        val a = ReiAbQa.hashBateria(bateria)
        assertEquals(
            a,
            ReiAbQa.hashBateria(
                bateria.map { "  $it  " },
            ),
        )
        assertFalse(
            a == ReiAbQa.hashBateria(bateria.reversed()),
        )
    }

    // Contrato de fiacao: registro grava a sessao A/B e a
    // tela passa a sessao do pedido automatizado. Sem
    // isso o pareamento no aparelho volta a ser chute.
    @Test
    fun `registro grava teste_session e ab_modo`() {
        val log = fonte(
            "data/reiia", "ReiTestLog.kt",
        )
        for (campo in listOf(
            "\"teste_session\"", "\"ab_rodada\"",
            "\"ab_modo\"", "ReiAbQa.parseSessao",
        )) {
            assertTrue(
                "ReiTestLog sem $campo",
                campo in log,
            )
        }
        val tela = fonte("ui/reiia", "ReiIaScreen.kt")
        // Registro so do turno automatizado: dentro de
        // if (teste != null) o smart cast dispensa o ?. e
        // a sessao do deep link vai como session_id E
        // teste_session (pareamento A/B). Literal exato:
        // nao afrouxar p/ aceitar sessao de outra origem.
        assertTrue(
            "tela nao passa teste.session ao registro",
            "testeSession = teste.session" in tela,
        )
        assertTrue(
            "session_id nao e a sessao do teste",
            "sessionId = teste.session" in tela,
        )
    }

    private fun fonte(pasta: String, nome: String): String {
        var dir: File? = File(
            System.getProperty("user.dir"),
        )
        val rel = "app/src/main/kotlin/com/reianix/" +
            "reianix_local/$pasta"
        while (dir != null) {
            for (candidate in listOf(
                File(dir, rel), File(dir, "android/$rel"),
            )) {
                val arquivo = File(candidate, nome)
                if (arquivo.isFile) {
                    return arquivo.readText()
                }
            }
            dir = dir.parentFile
        }
        fail("$nome nao encontrado de " +
            System.getProperty("user.dir"))
        return ""
    }
}
