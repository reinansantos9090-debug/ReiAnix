package com.reianix.reianix_local.data.reiia

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReiIntelligenceLibrariesTest {

    @Test
    fun serializationEJTokkitFuncionam() {
        val snapshot = ReiIntelligenceLibraries.snapshot(
            listOf("gosta de romance", "prefere dublado"),
        )
        val decoded = ReiIntelligenceLibraries.decode(
            ReiIntelligenceLibraries.encode(snapshot),
        )
        assertEquals(snapshot, decoded)
        assertTrue(snapshot.tokenCount > 0)
        assertTrue(
            ReiIntelligenceLibraries.tokenCount(
                "uma pergunta qualquer do Rei",
            ) > 0,
        )
        val trimmed = ReiIntelligenceLibraries
            .trimToTokenBudget(
                listOf("um", "dois tres quatro cinco seis"),
                budget = 1,
            )
        assertEquals(listOf("um"), trimmed)
    }

    @Test
    fun dataStoreGuardaSnapshot() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val snapshot = ReiIntelligenceLibraries.snapshot(
            listOf("gosta de comedia romantica"),
        )
        ReiIntelligenceLibraries.saveSnapshot(
            context,
            snapshot,
        )
        assertEquals(
            snapshot,
            ReiIntelligenceLibraries.loadSnapshot(context),
        )
    }

    @Test
    fun fts5BuscaOuFallbackSemQuebrar() {
        val context = RuntimeEnvironment.getApplication()
        val docs = listOf(
            "gosta de romance escolar",
            "prefere anime dublado",
        )
        val hits = ReiIntelligenceLibraries.fts5Search(
            context,
            "romance",
            docs,
        )
        // Aparelho sem modulo FTS5 devolve vazio e o
        // ranking local assume; com modulo, acha o fato.
        assertTrue(hits.isEmpty() || hits.first() == 0)
        val ranked = ReiMemorySearch.rankFts5(
            context,
            "romance",
            docs,
        )
        assertEquals(docs[0], ranked.first().text)
    }
}
