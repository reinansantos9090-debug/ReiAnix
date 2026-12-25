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
