package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.data.catalog.ReiAnixCatalogAnime
import com.reianix.reianix_local.data.catalog.ReiAnixCatalogSource
import com.reianix.reianix_local.data.catalog.ReiAnixExternalCatalogIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiKitsuFallbackTest {
    @Test fun kitsuPermanenteAtivo() {
        assertTrue(ReiKitsuToggle.ativo("release"))
        assertTrue(ReiKitsuToggle.ativo("debug"))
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

    @Test fun personagensKitsuExigemIdentidadeDoTitulo() {
        assertTrue(
            AiLibraryGateway.casamentoPlaceholder(
                "Kaguya-sama: Love is War",
                "Kaguya-sama: Love is War",
            ),
        )
        assertFalse(
            AiLibraryGateway.casamentoPlaceholder(
                "Kaguya-sama: Love is War",
                "Demon Slayer",
            ),
        )
        // Nome inglês e romaji da mesma obra permanecem compatíveis.
        assertTrue(
            AiLibraryGateway.casamentoPlaceholder(
                "Kaguya-sama: Love is War",
                "Kaguya-sama wa Kokurasetai: Tensai-tachi no Renai Zunousen",
            ),
        )
    }

    @Test fun adultoNaoGanhaCapaKitsuNemMescla() {
        // QA B2: card Kitsu adulto nasce sem
        // capa e a mescla AniList+Kitsu nao
        // devolve capa a adulto de nenhum lado.
        val adulto = ReiKitsuFallback.card(
            ReiAnixCatalogAnime(
                source = ReiAnixCatalogSource.KITSU,
                ids = ReiAnixExternalCatalogIds(kitsuId = "2"),
                title = "Adulto",
                coverUrl = "https://media.kitsu.app/anime/2/poster.jpg",
                genres = listOf("Hentai"),
            ),
        )
        assertEquals(null, adulto.coverUrl)
        assertTrue(adulto.coverUrls.isEmpty())

        val aniAdulto = AiAnimeCard(
            animeId = 0, title = "Adulto",
            aniListId = 9,
            genres = listOf("Hentai"),
        )
        val kitsuComCapa = AiAnimeCard(
            animeId = 0, title = "Adulto",
            detail = "Fonte: Kitsu",
            coverUrl = "https://media.kitsu.app/a.jpg",
            coverUrls = listOf(
                "https://media.kitsu.app/a.jpg",
            ),
        )
        val mesclado = ReiKitsuFallback
            .mesclarCapas(
                listOf(aniAdulto),
                listOf(kitsuComCapa),
            ).single()
        assertEquals(null, mesclado.coverUrl)
        assertTrue(mesclado.coverUrls.isEmpty())

        val aniLimpo = aniAdulto.copy(
            genres = listOf("Romance"),
        )
        val kitsuAdulto = kitsuComCapa.copy(
            genres = listOf("Adult"),
        )
        val semMescla = ReiKitsuFallback
            .mesclarCapas(
                listOf(aniLimpo),
                listOf(kitsuAdulto),
            ).single()
        assertEquals(null, semMescla.coverUrl)
        assertTrue(semMescla.coverUrls.isEmpty())
    }
}
