package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiFts5BuscaTest {

    @Test
    fun buscaPorTrigramasMantemCorrespondenciaOrSemSQLiteTemporario() {
        val titulos = mapOf(
            1L to listOf("horimiya", "hori-san to miyamura-kun"),
            2L to listOf("kaguya-sama love is war"),
            3L to listOf("your lie in april"),
        )

        assertEquals(
            setOf(1L, 3L),
            ReiFts5Busca.idsQueCasam(titulos, "HOR apr"),
        )
    }

    @Test
    fun termosCurtosNaoCriamCandidatos() {
        assertTrue(
            ReiFts5Busca.idsQueCasam(
                mapOf(1L to listOf("horimiya")),
                "ho",
            ).isEmpty(),
        )
    }
}
