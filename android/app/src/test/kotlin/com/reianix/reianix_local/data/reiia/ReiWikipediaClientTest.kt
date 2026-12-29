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

    @Test
    fun wikidataClaimsAutorEDataReais() {
        val body = """
            {"entities":{"Q1":{
              "labels":{"pt":{"value":"Witch Hat Atelier"}},
              "descriptions":{"pt":{
                "value":"série de mangá japonesa"}},
              "claims":{
                "P50":[
                  {"rank":"normal","mainsnak":{
                    "snaktype":"value","datavalue":{
                      "value":{"id":"Q2"}}}},
                  {"rank":"deprecated","mainsnak":{
                    "snaktype":"value","datavalue":{
                      "value":{"id":"Q3"}}}}],
                "P170":[
                  {"rank":"normal","mainsnak":{
                    "snaktype":"value","datavalue":{
                      "value":{"id":"Q2"}}}}],
                "P577":[
                  {"rank":"normal","mainsnak":{
                    "snaktype":"value","datavalue":{
                      "value":{
                        "time":"+2017-00-00T00:00:00Z",
                        "precision":9}}}},
                  {"rank":"normal","mainsnak":{
                    "snaktype":"value","datavalue":{
                      "value":{
                        "time":"+2016-07-22T00:00:00Z",
                        "precision":11}}}}],
                "P571":[
                  {"rank":"normal","mainsnak":{
                    "snaktype":"value","datavalue":{
                      "value":{
                        "time":"+2016-00-00T00:00:00Z",
                        "precision":9}}}}]}}}}
        """.trimIndent()
        assertEquals(
            listOf("Q2"),
            ReiWikipediaClient.wikidataClaimIds(body, "Q1"),
        )
        val texto = ReiWikipediaClient
            .parseWikidataEntity(
                body, "Q1",
                mapOf(
                    "Q2" to "Kamome Shirahama",
                    "Q3" to "Autor Errado",
                ),
            )!!
        assertTrue(texto.contains(
            "Autor: Kamome Shirahama",
        ))
        assertTrue(!texto.contains("Autor Errado"))
        assertTrue(!texto.contains("Criador:"))
        assertTrue(texto.contains(
            "Publicado em 22/07/2016",
        ))
        assertTrue(texto.contains("Início em 2016"))
    }

    @Test
    fun wikidataNaoPegaPrimeiraEntidadeErrada() {
        val busca = """
            {"search":[
              {"id":"Q10","label":"Berserk",
               "description":"página de desambiguação"},
              {"id":"Q11","label":"Berserk",
               "description":"série de mangá japonesa"}]}
        """.trimIndent()
        val entidades = """
            {"entities":{
              "Q10":{"labels":{"pt":{"value":"Berserk"}},
                     "descriptions":{"pt":{
                       "value":"desambiguação"}}},
              "Q11":{"labels":{"pt":{"value":"Berserk"}},
                     "descriptions":{"pt":{
                       "value":"série de mangá"}},
                     "sitelinks":{"ptwiki":{
                       "title":"Berserk (mangá)"}},
                     "claims":{"P50":[
                       {"rank":"normal","mainsnak":{
                         "snaktype":"value","datavalue":{
                           "value":{"id":"Q12"}}}}]}}}}
        """.trimIndent()
        assertEquals(
            listOf("Q11"),
            ReiWikipediaClient.parseWikidataIds(
                busca, "berserk",
            ),
        )
        assertEquals(
            "Q11",
            ReiWikipediaClient.selecionarWikidata(
                busca, entidades, "berserk",
            ),
        )
        // Empate exato sem diferenciador: null,
        // nunca a primeira.
        val buscaAmbigua = """
            {"search":[
              {"id":"Q20","label":"Mercury",
               "description":"planeta"},
              {"id":"Q21","label":"Mercury",
               "description":"elemento químico"}]}
        """.trimIndent()
        assertNull(
            ReiWikipediaClient.parseWikidata(
                buscaAmbigua, "mercury",
            ),
        )
    }

    @Test
    fun wikipediaBuscaPontuaENaoPegaPrimeiro() {
        val body = """
            {"query":{"search":[
              {"title":"Lista de capítulos de Berserk",
               "snippet":"capítulos do mangá Berserk"},
              {"title":"Berserk (mangá)",
               "snippet":"série de mangá japonesa"}]}}
        """.trimIndent()
        assertEquals(
            "Berserk (mangá)",
            ReiWikipediaClient.parseWikipediaSearch(
                body, "berserk",
            ),
        )
        assertNull(
            ReiWikipediaClient.parseWikipedia(
                """{"type":"standard","title":"Outra",
                    "extract":"Texto sem relação."}""",
                "berserk",
            ),
        )
    }
}
