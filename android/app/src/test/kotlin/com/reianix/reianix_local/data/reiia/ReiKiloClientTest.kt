package com.reianix.reianix_local.data.reiia

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Cliente Kilo do Rei: so a pergunta atual sai do aparelho,
 * content vazio/quebrado vira falha do modelo (nunca
 * resposta vazia na tela) e markdown cru nao vaza.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReiKiloClientTest {

    @Test
    fun pedidoLevaSoSistemaEPerguntaAtual() {
        val json = JSONObject(
            ReiKiloClient.buildRequestJson(
                "kilo-auto/free",
                "o que e isekai?",
            ),
        )
        assertEquals("kilo-auto/free", json.getString("model"))
        // Teto folgado: raciocinio conta nos tokens e
        // teto pequeno devolve content vazio ao vivo.
        assertTrue(json.getInt("max_tokens") in 1200..2000)
        assertTrue(json.getDouble("temperature") in 0.7..0.9)
        val messages = json.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals(
            "system",
            messages.getJSONObject(0).getString("role"),
        )
        assertEquals(
            "o que e isekai?",
            messages.getJSONObject(1).getString("content"),
        )
        // Sem historico, biblioteca ou dado pessoal.
        val raw = json.toString()
        assertFalse(raw.contains("biblioteca do usuario"))
        assertFalse(raw.contains("history"))
    }

    @Test
    fun promptSabeQueReiAnixNaoEStreaming() {
        val prompt = ReiKiloClient.SYSTEM_PROMPT
        assertTrue(prompt.contains("biblioteca e player local"))
        assertTrue(prompt.contains("não é streaming"))
        assertTrue(
            prompt.contains(
                "não tem catálogo online de episódios",
            ),
        )
        assertTrue(
            prompt.contains("sem dizer que não tem certeza"),
        )
        assertTrue(prompt.contains("eu sugiro"))
        assertTrue(prompt.contains("eu indico"))
        assertFalse(prompt.contains("termine perguntando"))
        assertFalse(
            prompt.contains("direto na primeira frase"),
        )
    }

    @Test
    fun respostaBoaViraTextoLimpo() {
        val body = """
            {"choices":[{"finish_reason":"stop","message":
            {"role":"assistant","content":
            "**Isekai** é outro mundo."}}]}
        """.trimIndent()
        assertEquals(
            "Isekai é outro mundo.",
            ReiKiloClient.parseContent(body),
        )
    }

    @Test
    fun contentVazioOuNuloEFalhaDoModelo() {
        val vazio = """
            {"choices":[{"finish_reason":"length","message":
            {"role":"assistant","content":""}}]}
        """.trimIndent()
        assertNull(ReiKiloClient.parseContent(vazio))
        val nulo = """
            {"choices":[{"finish_reason":"length","message":
            {"role":"assistant","content":null}}]}
        """.trimIndent()
        assertNull(ReiKiloClient.parseContent(nulo))
        assertNull(ReiKiloClient.parseContent("{}"))
        assertNull(ReiKiloClient.parseContent("quebrado"))
        assertNull(
            ReiKiloClient.parseContent(
                """{"error":{"message":"limite"}}""",
            ),
        )
    }

    @Test
    fun tetoTotalCurtoSemMinutoPensando() {
        // Print 10795: mais de 1 minuto pensando
        // nao pode voltar. Print 10800: teto de 15s
        // com lotes de 2 matava resposta valida e
        // as reservas nunca entravam. Orcamento
        // novo: Kilo ate 28s (pesquisa ~9s antes,
        // turno abaixo de 45s), primeira corrida
        // 16s e retry curto no resto, largada
        // escalonada de 2s entre os 4 modelos.
        assertTrue(
            ReiKiloClient.TOTAL_TIMEOUT_MS <= 28_000L,
        )
        assertTrue(
            ReiKiloClient.FIRST_RACE_MS <
                ReiKiloClient.TOTAL_TIMEOUT_MS,
        )
        assertEquals(2_000L, ReiKiloClient.HEDGE_MS)
        // Ultimo modelo entra em 6s, bem dentro da
        // primeira corrida: reserva de verdade.
        assertTrue(
            ReiKiloClient.HEDGE_MS *
                (ReiKiloClient.MODELS.size - 1) <
                ReiKiloClient.FIRST_RACE_MS,
        )
        assertTrue(
            ReiKiloClient.SYSTEM_PROMPT.contains(
                "motivo de",
            ),
        )
        // Rapidos primeiro; kilo-auto (429 rapido
        // medido) nao e mais o porteiro do turno.
        assertFalse(
            ReiKiloClient.MODELS.first() ==
                "kilo-auto/free",
        )
    }

    @Test
    fun parcialCortadoNaoEDescartado() {
        // Leitura cortada no meio (IncompleteRead
        // medido ao vivo): content parcial legivel
        // vira resposta, nao falha generica.
        val cortado = "{\"choices\":[{\"message\":" +
            "{\"role\":\"assistant\",\"content\":" +
            "\"Your Lie in April emociona porque " +
            "junta romance e musica em 22 episodios"
        val parcial = ReiKiloClient.parseContent(cortado)
        assertTrue(
            "parcial: $parcial",
            parcial?.contains("Your Lie in April") ==
                true,
        )
        // Parcial curto demais nao vira resposta.
        assertNull(
            ReiKiloClient.parseContent(
                "{\"content\":\"oi",
            ),
        )
    }

    @Test
    fun promptCurtoPreservaCards() {
        val longo = "Pergunta atual: quero romance " +
            "que faca chorar, menos de 24 episodios, " +
            "o que indica e por que?\n" +
            "Resultado da ferramenta: " +
            "x".repeat(2000) + "\n" +
            "- 1. Your Lie in April (2014), 22 " +
            "episodios, nota 8.6\n" +
            "- 2. Charlotte (2015), 13 episodios, " +
            "nota 7.7"
        val curto = ReiKiloClient.promptCurto(longo)
        assertTrue(curto.length <= 1600)
        assertTrue(curto.contains("Your Lie in April"))
        assertTrue(curto.contains("Charlotte"))
        assertTrue(curto.contains("por que"))
    }

    @Test
    fun sseDeltaViraTexto() {
        val linha = "data: {\"choices\":[{\"delta\":" +
            "{\"content\":\"Charlotte emociona\"}}]}"
        assertEquals(
            "Charlotte emociona",
            ReiKiloClient.parseSseDelta(linha),
        )
        assertNull(ReiKiloClient.parseSseDelta("data: [DONE]"))
        assertNull(ReiKiloClient.parseSseDelta(""))
        assertNull(
            ReiKiloClient.parseSseDelta(
                "data: {\"choices\":[{\"delta\":{}}]}",
            ),
        )
        val json = JSONObject(
            ReiKiloClient.buildRequestJson(
                "liquid/lfm-3-1.7b:free", "oi",
                stream = true,
            ),
        )
        assertTrue(json.getBoolean("stream"))
    }

    @Test
    fun rotacaoTemReservaSemChave() {
        assertTrue(ReiKiloClient.MODELS.size >= 3)
        assertTrue(
            ReiKiloClient.MODELS.all { "free" in it },
        )
    }
}
