package com.reianix.reianix_local.data.anilist

import org.junit.Assert.*
import org.junit.Test

class CatalogTitleRecognitionTest {
    @Test fun portugueseTitleRejectsUnrelatedOva() {
        val e = CatalogTitleRecognition.Evidence(
            listOf("Minha História de Amor com Yamada-kun Nível 999 (2023)"), 2023, 24.0, 2,
        )
        assertNull(CatalogTitleRecognition.score(e, listOf("Extra Identification"), 2004, 5, "OVA"))
        assertNotNull(CatalogTitleRecognition.score(e,
            listOf("My Love Story with Yamada-kun at Lv999"), 2023, 24, "TV"))
        assertNull(CatalogTitleRecognition.score(e,
            listOf("My Love Story with Yamada-kun at Lv998"), 2023, 24, "TV"))
        assertTrue(e.queries().any { it.contains("Lv999", true) })
    }

    @Test fun translatedHypothesisNeedsIndependentEvidence() {
        val e = CatalogTitleRecognition.Evidence(listOf("Os Diários de uma Apotecária"), null, null, 1,
            translated = "The Apothecary Diaries")
        assertNull(CatalogTitleRecognition.score(e, listOf("The Apothecary Diaries"), 2023, 24, "TV"))
        assertNotNull(CatalogTitleRecognition.score(e.copy(year = 2023),
            listOf("The Apothecary Diaries"), 2023, 24, "TV"))
    }

    @Test fun genericNamesAndTiedCandidatesAreNotProof() {
        assertFalse(CatalogTitleRecognition.usableTitle("Arquivo não identificado"))
        assertTrue(CatalogTitleRecognition.variants("Arquivo não identificado").isEmpty())
        assertNull(CatalogTitleRecognition.unique(listOf("A" to 0.97, "B" to 0.96)))
        assertEquals("A", CatalogTitleRecognition.unique(listOf("A" to 0.97)))
    }
}
