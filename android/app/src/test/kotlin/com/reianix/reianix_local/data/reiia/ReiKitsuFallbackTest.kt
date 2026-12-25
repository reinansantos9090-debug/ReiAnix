package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.data.catalog.ReiAnixCatalogAnime
import com.reianix.reianix_local.data.catalog.ReiAnixCatalogSource
import com.reianix.reianix_local.data.catalog.ReiAnixExternalCatalogIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiKitsuFallbackTest {
    @Test fun toggleSoReiTest() {
        ReiKitsuToggle.definir(true)
        assertTrue(ReiKitsuToggle.ativo("reiTest"))
        assertFalse(ReiKitsuToggle.ativo("release"))
        ReiKitsuToggle.definir(false)
        assertFalse(ReiKitsuToggle.ativo("reiTest"))
    }

    @Test fun fallbackSoSemResultadoAniList() {
        assertTrue(ReiKitsuFallback.deveConsultarKitsu(false, true))
        assertFalse(ReiKitsuFallback.deveConsultarKitsu(true, true))
        assertFalse(ReiKitsuFallback.deveConsultarKitsu(false, false))
    }

    @Test fun cardDeclaraFonteCapaSinopse() {
        val card = ReiKitsuFallback.card(
            ReiAnixCatalogAnime(
                source = ReiAnixCatalogSource.KITSU,
                ids = ReiAnixExternalCatalogIds(kitsuId = "1"),
                title = "Cowboy Bebop",
                synopsis = "Space bounty hunters.",
                coverUrl = "https://media.kitsu.app/anime/1/poster.jpg",
                releaseYear = 1998,
                format = "TV",
                episodes = 26,
                averageScore = 82,
            ),
        )
        assertEquals("Cowboy Bebop", card.title)
        assertTrue(card.detail!!.contains("Fonte: Kitsu"))
        assertTrue(card.detail.contains("Sinopse do Kitsu (em inglês):"))
        assertEquals("★ 8,2", card.scoreLabel)
        assertEquals(26, card.episodes)
        assertTrue(card.coverUrl!!.startsWith("https://"))
        assertEquals(null, card.aniListId)
    }
}
