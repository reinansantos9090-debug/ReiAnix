package com.reianix.reianix_local.data.reiia

import android.app.Application
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiProfessorGeminiTest {
    @Test fun toggleSoReiTestComChave() {
        ReiProfessorGeminiToggle.definir(true)
        ReiProfessorGeminiToggle.chave = "x"
        assertTrue(ReiProfessorGeminiToggle.ativo("reiTest"))
        assertFalse(ReiProfessorGeminiToggle.ativo("release"))
        ReiProfessorGeminiToggle.chave = ""
        assertFalse(ReiProfessorGeminiToggle.ativo("reiTest"))
        ReiProfessorGeminiToggle.definir(false)
    }

    @Test fun soConsultaBaixaConfianca() {
        assertTrue(
            ReiProfessorGemini.deveConsultar(
                "Essa eu não fechei.", true,
            ),
        )
        assertFalse(
            ReiProfessorGemini.deveConsultar(
                "Recomendo Frieren.", true,
            ),
        )
        assertFalse(
            ReiProfessorGemini.deveConsultar(
                "Essa eu não fechei.", false,
            ),
        )
    }

    @Test fun ligadoAssumeTodaResposta() {
        // Frase exata do print do Reinan: mesmo com resposta
        // local confiante/recusa, ligado assume; desligado nao.
        assertTrue(ReiProfessorGemini.deveAssumir(true))
        assertFalse(ReiProfessorGemini.deveAssumir(false))
        val prompt = ReiProfessorGemini.promptControle(
            "me fala tudo que você consegue fazer",
            "Usuário: quem é você?",
            "Isso eu não consigo fazer por aqui não",
            "",
        )
        assertTrue(
            "me fala tudo que você consegue fazer" in prompt,
        )
        assertTrue("biblioteca local" in prompt)
        assertTrue("comunidade do AniList" in prompt)
        assertEquals(
            "Consigo te ajudar com animes.",
            ReiProfessorGemini.parseResposta(
                "```\nConsigo te ajudar com animes.\n```",
            ),
        )
        assertNull(ReiProfessorGemini.parseResposta("  "))
        val licao = ReiProfessorGemini.licaoResposta(
            "me fala tudo que você consegue fazer",
            "Consigo te ajudar com animes.",
        )
        assertTrue("resposta_professor" in licao)
        assertFalse("chave" in licao)
    }

    @Test fun modeloValidoNaoDesligado() {
        // Regressao 10702: gemini-2.0-flash desligado = 404
        // no A15 do Reinan. Primario tem que ser modelo vivo.
        assertFalse(
            ReiProfessorGemini.MODELOS.any {
                it.startsWith("gemini-2.0")
            },
        )
        assertEquals(
            "gemini-3.5-flash-lite",
            ReiProfessorGemini.MODELOS.first(),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com" +
                "/v1beta/models/gemini-3.5-flash-lite" +
                ":generateContent",
            ReiProfessorGemini.urlModelo(
                ReiProfessorGemini.MODELOS.first(),
            ),
        )
        val motivo = ReiProfessorGemini.motivoErro(
            404, "gemini-2.0-flash",
        )
        assertTrue("desligado" in motivo)
        assertTrue("não é problema da sua chave" in motivo)
        val lista = "{\"models\":[" +
            "{\"name\":\"models/gemini-2.0-flash\"," +
            "\"supportedGenerationMethods\":" +
            "[\"generateContent\"]}," +
            "{\"name\":\"models/gemini-3.5-flash-lite\"," +
            "\"supportedGenerationMethods\":" +
            "[\"generateContent\"]}," +
            "{\"name\":\"models/gemini-3.8-flash-image\"," +
            "\"supportedGenerationMethods\":" +
            "[\"generateContent\"]}]}"
        assertEquals(
            "gemini-3.5-flash-lite",
            ReiProfessorGemini.escolherModeloDaLista(lista),
        )
    }

    @Test fun parseInterpretacaoELicaoSemChave() {
        val i = ReiProfessorGemini.parse(
            "```json {\"intencao\":\"recomendar\"," +
                "\"entidade\":\"slime\",\"negacao\":\"romance\"," +
                "\"quantidade\":3,\"fonte\":\"anilist\"," +
                "\"pergunta_canonica\":\"Recomenda 3 animes " +
                "de fantasia sem romance\"} ```",
        )!!
        assertEquals(3, i.quantidade)
        assertEquals("slime", i.entidade)
        val licao = ReiProfessorGemini.licao("oi", i)
        assertTrue("pergunta_canonica" in licao)
        assertFalse("chave" in licao)
        assertNull(ReiProfessorGemini.parse("sem json"))
    }

    @Test fun modelosVivosEPayloadThinkingLow() {
        // 10706: thinking medium padrao + read 30s estourou.
        assertEquals(
            listOf(
                "gemini-3.5-flash-lite",
                "gemini-3.8-flash",
            ),
            ReiProfessorGemini.MODELOS,
        )
        assertTrue(
            ReiProfessorGemini.TIMEOUT_LER_MS <= 25000,
        )
        val payload = ReiProfessorGemini.payloadTexto(
            "quem criou você?",
        )
        assertTrue("\"thinkingLevel\":\"low\"" in payload)
        assertTrue("\"maxOutputTokens\":1024" in payload)
        assertFalse("temperature" in payload)
        assertFalse("topP" in payload)
        assertFalse("thinkingBudget" in payload)
        assertFalse("minimal" in payload)
    }

    @Test fun payloadJsonValidoParseDeVolta() {
        // Regressao 10707: payload manual sem } da raiz =
        // HTTP 400 Invalid JSON no A15. Parse de volta
        // obrigatorio, nunca so conferir trecho.
        val casos = listOf(
            "quem é você?",
            "aspas \"duplas\" e 'simples'",
            "quebra\nde\rlinha\tcom tab",
            "barra invertida \\ e barra /",
            "emoji \uD83D\uDC99 acentos áéíóú çãõ",
            "longo ".repeat(2000),
            "\",\"generationConfig\":{\"x\":1}",
            "controle \u0001\u0008\u000C fim",
            ReiProfessorGemini.promptControle(
                "quem é você?",
                "Usuário: \"oi\"\nRei: olá \\ teste",
                "Eu sou o Rei, mascote do ReiAnix.",
                "[{\"titulo\":\"Frieren\"}]",
            ),
        )
        for (caso in casos) {
            val payload = ReiProfessorGemini
                .payloadTexto(caso)
            val raiz = JSONObject(payload)
            val conteudo = raiz.getJSONArray("contents")
                .getJSONObject(0)
            assertEquals("user", conteudo.getString("role"))
            assertEquals(
                caso,
                conteudo.getJSONArray("parts")
                    .getJSONObject(0).getString("text"),
            )
            assertEquals(
                setOf("contents", "generationConfig"),
                raiz.keys().asSequence().toSet(),
            )
            val config = raiz
                .getJSONObject("generationConfig")
            assertEquals(
                setOf("maxOutputTokens", "thinkingConfig"),
                config.keys().asSequence().toSet(),
            )
            assertTrue(
                config.get("maxOutputTokens") is Int,
            )
            assertEquals(
                1024, config.getInt("maxOutputTokens"),
            )
            assertEquals(
                "low",
                config.getJSONObject("thinkingConfig")
                    .getString("thinkingLevel"),
            )
            assertFalse(raiz.has("systemInstruction"))
            val tokener = JSONTokener(payload)
            JSONObject(tokener)
            assertEquals(0, tokener.nextClean().code)
        }
        val comSistema = JSONObject(
            ReiProfessorGemini.payloadTexto(
                "quem é você?",
                ReiProfessorGemini.sistemaControle(),
            ),
        )
        assertEquals(
            ReiProfessorGemini.sistemaControle(),
            comSistema.getJSONObject("systemInstruction")
                .getJSONArray("parts").getJSONObject(0)
                .getString("text"),
        )
        val cortado = JSONObject(
            ReiProfessorGemini.payloadTexto(
                "emoji cortado \uD83D fim",
            ),
        ).getJSONArray("contents").getJSONObject(0)
            .getJSONArray("parts").getJSONObject(0)
            .getString("text")
        assertEquals("emoji cortado \uFFFD fim", cortado)
        // Licao/diagnostico tambem JSON de verdade.
        val licao = JSONObject(
            ReiProfessorGemini.licaoResposta(
                "quem é \"você\"?\n",
                "Sou o Rei \\ mascote \uD83D\uDC99",
            ),
        )
        assertEquals(
            "quem é \"você\"?\n",
            licao.getString("pergunta"),
        )
        val diag = JSONObject(
            ReiProfessorGemini.diagnostico(
                "gemini-3.8-flash", 400, 12,
                "detalhe \"x\"\n", "",
            ),
        )
        assertEquals(400, diag.getInt("http"))
    }

    @Test fun motivoExatoTimeoutRedeEHttp() {
        val timeout = ReiProfessorGemini.motivoExcecao(
            java.net.SocketTimeoutException("Read timed out"),
            "gemini-3.8-flash", 90,
        )
        assertTrue("tempo esgotado após 90s" in timeout)
        assertFalse("sem internet ou professor" in timeout)
        val dns = ReiProfessorGemini.motivoExcecao(
            java.net.UnknownHostException("host"),
            "gemini-3.8-flash", 2,
        )
        assertTrue("DNS" in dns)
        assertTrue(
            "limite de uso" in ReiProfessorGemini
                .motivoErro(429, "gemini-3.8-flash"),
        )
        assertTrue(
            "servidor do Google" in ReiProfessorGemini
                .motivoErro(503, "gemini-3.8-flash"),
        )
        assertTrue(
            "recusou a chave" in ReiProfessorGemini
                .motivoErro(
                    400, "gemini-3.8-flash",
                    "API key not valid. Please pass a " +
                        "valid API key.",
                ),
        )
    }

    @Test fun fallbackTimeoutE5xxMasNao400() {
        val ordem = mutableListOf<String>()
        val ok = ReiProfessorGemini.gerarComTentativas(
            ReiProfessorGemini.MODELOS,
            tentar = { modelo ->
                ordem += modelo
                if (modelo == "gemini-3.5-flash-lite") {
                    ReiProfessorGemini.Tentativa(
                        -1,
                        ReiProfessorResposta.Falha(
                            "tempo esgotado após 90s",
                        ),
                    )
                } else {
                    ReiProfessorGemini.Tentativa(
                        200,
                        ReiProfessorResposta.Ok("Sou o Rei."),
                    )
                }
            },
        )
        assertTrue(ok is ReiProfessorResposta.Ok)
        assertEquals(ReiProfessorGemini.MODELOS, ordem)
        var chamadas = 0
        val falha400 = ReiProfessorGemini
            .gerarComTentativas(
                ReiProfessorGemini.MODELOS,
                tentar = {
                    chamadas++
                    ReiProfessorGemini.Tentativa(
                        400,
                        ReiProfessorResposta.Falha(
                            "o Google recusou o pedido",
                        ),
                    )
                },
            )
        assertEquals(1, chamadas)
        assertTrue(falha400 is ReiProfessorResposta.Falha)
        assertTrue(ReiProfessorGemini.deveTentarProximo(503))
        assertTrue(ReiProfessorGemini.deveTentarProximo(429))
        assertFalse(ReiProfessorGemini.deveTentarProximo(403))
    }

    @Test fun chaveNuncaEmMotivoDiagnosticoOuUrl() {
        val sentinela = "CHAVE-SENTINELA-123"
        val motivo = ReiProfessorGemini.motivoErro(
            400, "gemini-3.8-flash",
            "erro com $sentinela dentro", sentinela,
        )
        assertFalse(sentinela in motivo)
        val diag = ReiProfessorGemini.diagnostico(
            "gemini-3.8-flash", -1, 90000,
            "SocketTimeoutException $sentinela", sentinela,
        )
        assertFalse(sentinela in diag)
        assertTrue("tempo_ms" in diag)
        assertFalse(
            sentinela in ReiProfessorGemini
                .urlModelo("gemini-3.8-flash"),
        )
        assertEquals(
            sentinela,
            ReiProfessorGemini.sanitizarChave(
                " CHAVE-SENTINELA-123\n",
            ),
        )
    }

    @Test fun rapidoPrimeiroTimeoutCurto() {
        // A15 10708: lite 3,1s x flash 58-90s.
        assertEquals(
            "gemini-3.5-flash-lite",
            ReiProfessorGemini.MODELOS.first(),
        )
        assertTrue(
            ReiProfessorGemini.timeoutLerMs(
                "gemini-3.5-flash-lite",
            ) <= 25000,
        )
        assertTrue(
            ReiProfessorGemini.timeoutLerMs(
                "gemini-3.8-flash",
            ) <= 40000,
        )
    }

    @Test fun licoesAcumulamDedupPersistem() {
        var salvo: List<String> = emptyList()
        ReiProfessorGeminiToggle.persistirLicoes = {
            salvo = it
        }
        ReiProfessorGeminiToggle.carregarLicoes(
            listOf(
                "{\"pergunta\":\"a\"}",
                "{\"pergunta\":\"a\"}",
                "{\"diagnostico_professor\":true}",
            ),
        )
        assertEquals(1, ReiProfessorGeminiToggle.licoes.size)
        assertEquals(
            1, ReiProfessorGeminiToggle.diagnosticos.size,
        )
        ReiProfessorGeminiToggle.registrarLicao(
            "{\"pergunta\":\"a\"}",
        )
        assertEquals(1, ReiProfessorGeminiToggle.licoes.size)
        ReiProfessorGeminiToggle.registrarLicao(
            "{\"pergunta\":\"b\"}",
        )
        assertEquals(2, salvo.size)
        val exportado =
            ReiProfessorGeminiToggle.exportarLicoes()
        assertEquals(
            3, exportado.lines().filter {
                it.isNotBlank()
            }.size,
        )
        ReiProfessorGeminiToggle.persistirLicoes = null
        ReiProfessorGeminiToggle.carregarLicoes(emptyList())
    }

    @Test fun filaTesteDedupMesmaPerguntaSessao() {
        val sessao = "dedup-teste-10709"
        assertTrue(
            ReiTesteBus.enqueue(
                sessao, "Quantos episódios tem Sonny Boy?",
                "nonce-a",
            ),
        )
        assertFalse(
            ReiTesteBus.enqueue(
                sessao, "  quantos episódios tem sonny boy? ",
                "nonce-b",
            ),
        )
        assertTrue(
            ReiTesteBus.enqueue(
                sessao, "Outra pergunta?", "nonce-c",
            ),
        )
        ReiTesteBus.queue.value
            .filter { it.session == sessao }
            .forEach { ReiTesteBus.consume(it.id) }
    }
}
