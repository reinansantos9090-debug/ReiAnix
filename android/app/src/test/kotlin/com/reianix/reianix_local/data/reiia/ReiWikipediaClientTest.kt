package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Wikipedia/Wikidata: fonte nomeada, desambiguacao
 * nao vira fato e JSON quebrado vira falha honesta.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReiWikipediaClientTest {

    @Test
    fun resumoWikipediaNomeiaFonte() {
        val body = """
            {"type":"standard","title":"Isekai",
            "extract":"Isekai é um gênero de fantasia."}
        """.trimIndent()
        assertEquals(
            "Segundo a Wikipedia: Isekai é um " +
                "gênero de fantasia.",
            ReiWikipediaClient.parseWikipedia(body),
        )
    }

    @Test
    fun desambiguacaoEQuebradoNaoViramFato() {
        assertNull(
            ReiWikipediaClient.parseWikipedia(
                """{"type":"disambiguation","extract":"x"}""",
            ),
        )
        assertNull(ReiWikipediaClient.parseWikipedia("{}"))
        assertNull(ReiWikipediaClient.parseWikidata("{}"))
        assertNull(
            ReiWikipediaClient.parseWikidata("quebrado"),
        )
    }

    @Test
    fun wikidataNomeiaFonte() {
        val body = """
            {"search":[{"label":"Witch Hat Atelier",
            "description":"série de mangá japonesa"}]}
        """.trimIndent()
        val texto = ReiWikipediaClient.parseWikidata(body)
        assertTrue(
            texto!!.startsWith("Segundo o Wikidata:"),
        )
        assertTrue(texto.contains("Witch Hat Atelier"))
    }

    @Test
    fun buscaWikipediaEWikidataEntidadePt() {
        assertEquals(
            "Isekai",
            ReiWikipediaClient.parseWikipediaSearch(
                """{"query":{"search":[{"title":"Isekai"}]}}""",
            ),
        )
        assertEquals(
            "Q53911753",
            ReiWikipediaClient.parseWikidataId(
                """{"search":[{"id":"Q53911753"}]}""",
            ),
        )
        val texto = ReiWikipediaClient.parseWikidataEntity(
            """
            {"entities":{"Q1":{
              "labels":{"pt":{"value":"isekai"},
                        "en":{"value":"isekai en"}},
              "descriptions":{
                "pt":{"value":"gênero de fantasia"},
                "en":{"value":"fantasy genre"}}}}}
            """.trimIndent(),
            "Q1",
        )
        assertEquals(
            "Segundo o Wikidata: isekai — gênero de fantasia.",
            texto,
        )
    }
}
