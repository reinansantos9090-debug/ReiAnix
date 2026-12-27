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
        assertTrue(json.getInt("max_tokens") >= 2000)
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
        // nao pode voltar; teto total do Kilo
        // fica em 15s com corrida de modelos.
        assertTrue(
            ReiKiloClient.TOTAL_TIMEOUT_MS <= 15_000L,
        )
        assertTrue(
            ReiKiloClient.SYSTEM_PROMPT.contains(
                "motivo de",
            ),
        )
    }

    @Test
    fun rotacaoTemReservaSemChave() {
        assertTrue(ReiKiloClient.MODELS.size >= 3)
        assertTrue(
            ReiKiloClient.MODELS.all { "free" in it },
        )
    }
}
