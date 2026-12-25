package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
            "gemini-3.8-flash",
            ReiProfessorGemini.MODELOS.first(),
        )
        assertEquals(
            "https://generativelanguage.googleapis.com" +
                "/v1beta/models/gemini-3.8-flash" +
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
            "{\"name\":\"models/gemini-3.1-flash-lite\"," +
            "\"supportedGenerationMethods\":" +
            "[\"generateContent\"]}," +
            "{\"name\":\"models/gemini-3.8-flash-image\"," +
            "\"supportedGenerationMethods\":" +
            "[\"generateContent\"]}]}"
        assertEquals(
            "gemini-3.1-flash-lite",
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
}
