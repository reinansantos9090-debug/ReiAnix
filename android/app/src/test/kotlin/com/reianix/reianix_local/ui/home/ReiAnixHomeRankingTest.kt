package com.reianix.reianix_local.ui.home

import com.reianix.reianix_local.data.anilist.AniListHomeRank
import com.reianix.reianix_local.ui.model.ReiAnixHomeAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixMediaKind
import org.junit.Assert.assertEquals
import org.junit.Test

class ReiAnixHomeRankingTest {
    private fun anime(id: Int, score: Double = 75.0, status: String? = null) =
        ReiAnixHomeAnimeUiModel(
            id = id.toLong(), title = "Anime $id", year = null, genres = emptyList(),
            favorite = false, mediaKind = ReiAnixMediaKind.SERIES, artwork = null,
            playbackTargetEpisodeId = id.toLong(), availableContentCount = 1,
            score = score, addedAt = id.toDouble(), status = status, aniListId = id,
        )

    @Test fun ranksLocalTitlesByTrendInsteadOfAdditionDate() {
        val library = (1..8).reversed().map { anime(it) }
        val rankings = mapOf(1 to AniListHomeRank(100_000, 10_000), 2 to AniListHomeRank(200_000, 100))
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), selectHomeHeroIds(library, rankings))
    }

    @Test fun offlineRankingUsesAiringAndRatingWithoutRecency() {
        val library = listOf(anime(3, 60.0), anime(2, 90.0), anime(1, 80.0, "RELEASING"))
        assertEquals(listOf(1L, 2L, 3L), selectHomeHeroIds(library, emptyMap()))
        assertEquals(listOf(1L), buildReiAnixHomeSections(library).airingIds)
    }
}
