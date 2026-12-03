package com.reianix.reianix_local

import com.reianix.reianix_local.ui.library.ReiAnixLibraryFilterEngine
import com.reianix.reianix_local.ui.library.ReiAnixLibraryFilters
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixArtworkUiModel
import com.reianix.reianix_local.ui.model.ReiAnixConsumptionState
import com.reianix.reianix_local.ui.model.ReiAnixEpisodeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixGenreUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLocalMediaUiModel
import com.reianix.reianix_local.ui.model.ReiAnixMediaAvailability
import com.reianix.reianix_local.ui.model.ReiAnixMediaKind
import com.reianix.reianix_local.ui.model.ReiAnixMetadataAvailability
import com.reianix.reianix_local.ui.model.ReiAnixSeasonUiModel
import org.junit.Assert.assertEquals
import org.junit.Test

class ReiAnixLibraryFiltersTest {

    @Test
    fun queryAndGenreUseOnlyRealCatalogFields() {
        val anime = anime(
            7L,
            "Example Anime",
            genres = listOf(ReiAnixGenreUiModel("action", "Action")),
        )
        val other = anime(
            8L,
            "Other",
            genres = listOf(ReiAnixGenreUiModel("drama", "Drama")),
        )

        assertEquals(
            listOf(7L),
            ReiAnixLibraryFilterEngine.filter(
                listOf(anime, other),
                ReiAnixLibraryFilters(query = "action"),
            ).map { it.id },
        )
        assertEquals(
            listOf(7L),
            ReiAnixLibraryFilterEngine.filter(
                listOf(anime, other),
                ReiAnixLibraryFilters(selectedGenreKey = "action"),
            ).map { it.id },
        )
    }

    @Test
    fun favoriteWatchingAndCompletedMatchPersistedStates() {
        val favorite = anime(1L, "Favorite", favorite = true)
        val watching = anime(2L, "Watching", episodeState = ReiAnixConsumptionState.IN_PROGRESS)
        val completed = anime(3L, "Completed", episodeState = ReiAnixConsumptionState.WATCHED)
        val completedMissing = anime(
            4L,
            "Completed Missing",
            episodeState = ReiAnixConsumptionState.WATCHED,
            availability = ReiAnixMediaAvailability.MISSING,
        )

        assertEquals(
            listOf(1L),
            ReiAnixLibraryFilterEngine.filter(
                listOf(favorite, watching, completed, completedMissing),
                ReiAnixLibraryFilters(favoritesOnly = true),
            ).map { it.id },
        )
        assertEquals(
            listOf(2L),
            ReiAnixLibraryFilterEngine.filter(
                listOf(favorite, watching, completed, completedMissing),
                ReiAnixLibraryFilters(watchingOnly = true),
            ).map { it.id },
        )
        assertEquals(
            listOf(3L),
            ReiAnixLibraryFilterEngine.filter(
                listOf(favorite, watching, completed, completedMissing),
                ReiAnixLibraryFilters(completedOnly = true),
            ).map { it.id },
        )
    }

    @Test
    fun quickFiltersMatchUnstartedAndPinnedAnimeIndependently() {
        val unstarted = anime(1L, "Unstarted").copy(pinned = true)
        val watched = anime(2L, "Watched", episodeState = ReiAnixConsumptionState.WATCHED).copy(pinned = true)
        val watching = anime(3L, "Watching", episodeState = ReiAnixConsumptionState.IN_PROGRESS)
        val other = anime(4L, "Other")
        val catalog = listOf(unstarted, watched, watching, other)
        fun ids(filters: ReiAnixLibraryFilters) = ReiAnixLibraryFilterEngine.filter(
            catalog, filters.copy(sort = "Nome A-Z"),
        ).map { it.id }
        assertEquals(listOf(4L, 1L), ids(ReiAnixLibraryFilters(unwatchedOnly = true)))
        assertEquals(listOf(1L, 2L), ids(ReiAnixLibraryFilters(pinnedOnly = true)))
        assertEquals(listOf(1L), ids(ReiAnixLibraryFilters(unwatchedOnly = true, pinnedOnly = true)))
    }

    @Test
    fun combinedFiltersRemainStableAndDoNotUseListPositionAsIdentity() {
        val first = anime(
            7L,
            "Target",
            genres = listOf(ReiAnixGenreUiModel("action", "Action")),
            favorite = true,
        )
        val second = anime(
            11L,
            "Target 2",
            genres = listOf(ReiAnixGenreUiModel("action", "Action")),
            favorite = true,
        )

        val result = ReiAnixLibraryFilterEngine.filter(
            listOf(first, second),
            ReiAnixLibraryFilters(
                query = "target",
                selectedGenreKey = "action",
                favoritesOnly = true,
            ),
        )

        assertEquals(listOf("anime:7", "anime:11"), result.map { it.stableKey })
    }

    @Test
    fun titleSortDirectionsAreDeterministicAndMissingTimestampsSortLast() {
        val alpha = anime(10L, "Alpha").copy(addedAt = 100.0)
        val beta = anime(20L, "Beta").copy(addedAt = 200.0)
        val untimestamped = anime(30L, "Gamma").copy(addedAt = null)

        assertEquals(
            listOf(10L, 20L, 30L),
            ReiAnixLibraryFilterEngine.filter(
                listOf(beta, untimestamped, alpha),
                ReiAnixLibraryFilters(sort = "Nome A-Z"),
            ).map { it.id },
        )
        assertEquals(
            listOf(30L, 20L, 10L),
            ReiAnixLibraryFilterEngine.filter(
                listOf(alpha, untimestamped, beta),
                ReiAnixLibraryFilters(sort = "Nome Z-A"),
            ).map { it.id },
        )
        assertEquals(
            listOf(20L, 10L, 30L),
            ReiAnixLibraryFilterEngine.filter(
                listOf(untimestamped, alpha, beta),
                ReiAnixLibraryFilters(sort = "Mais recentes"),
            ).map { it.id },
        )
    }

    @Test
    fun episodeSortsUseOnlyTheirRequestedMetricsAndPreserveOrder() {
        fun updated(
            base: ReiAnixAnimeUiModel,
            season: Int,
            number: Double,
            progress: Double,
            duration: Double,
            modified: Double,
            size: Long,
        ): ReiAnixAnimeUiModel {
            val original = base.seasons.single()
            val episode = original.episodes.single().copy(
                seasonNumber = season,
                number = number,
                progressSeconds = progress,
                durationSeconds = duration,
                modifiedAt = modified,
                fileSizeBytes = size,
            )
            return base.copy(seasons = listOf(original.copy(episodes = listOf(episode))))
        }

        val alpha = updated(anime(1L, "Alpha"), 2, 9.0, 80.0, 100.0, 100.0, 20L)
        val beta = updated(anime(2L, "Beta"), 1, 2.0, 10.0, 40.0, 200.0, 500L)
        val animes = listOf(alpha, beta)
        val expectedOrders = mapOf(
            "Episódio" to listOf(2L, 1L),
            "Temporada + episódio" to listOf(2L, 1L),
            "Progresso" to listOf(1L, 2L),
            "Modificação" to listOf(2L, 1L),
            "Duração" to listOf(1L, 2L),
            "Tamanho" to listOf(2L, 1L),
        )
        for ((sort, expected) in expectedOrders) {
            assertEquals(
                "Unexpected order for $sort",
                expected,
                ReiAnixLibraryFilterEngine.sortForLibrary(animes, sort).map { it.id },
            )
        }
    }

    @Test
    fun titleAndRecentSortDoNotMaterializeLazyEpisodeLists() {
        val alpha = anime(1L, "Alpha").copy(addedAt = 100.0)
        val beta = anime(2L, "Beta").copy(addedAt = 200.0)
        val flattenedField = ReiAnixAnimeUiModel::class.java
            .getDeclaredField("flattenedEpisodes\$delegate")
            .apply { isAccessible = true }
        val lazyLists = listOf(alpha, beta).map { flattenedField.get(it) as Lazy<*> }
        org.junit.Assert.assertTrue(lazyLists.none { it.isInitialized() })

        ReiAnixLibraryFilterEngine.sortForLibrary(listOf(beta, alpha), "Mais recentes")
        ReiAnixLibraryFilterEngine.sortForLibrary(listOf(beta, alpha), "Nome A-Z")
        org.junit.Assert.assertTrue(lazyLists.none { it.isInitialized() })
    }

    private fun anime(
        id: Long,
        title: String,
        genres: List<ReiAnixGenreUiModel> = emptyList(),
        favorite: Boolean = false,
        episodeState: ReiAnixConsumptionState = ReiAnixConsumptionState.UNWATCHED,
        availability: ReiAnixMediaAvailability = ReiAnixMediaAvailability.AVAILABLE,
    ) = ReiAnixAnimeUiModel(
        id = id,
        title = title,
        year = 2026,
        genres = genres,
        favorite = favorite,
        mediaKind = ReiAnixMediaKind.SERIES,
        artwork = ReiAnixArtworkUiModel(null, null),
        metadataAvailability = ReiAnixMetadataAvailability.UNRESOLVED,
        seasons = listOf(
            ReiAnixSeasonUiModel(
                animeId = id,
                number = 1,
                title = "Season 1",
                episodes = listOf(
                    ReiAnixEpisodeUiModel(
                        id = id * 10 + 1,
                        animeId = id,
                        seasonNumber = 1,
                        number = 1.0,
                        title = "Episode 1",
                        fileName = "episode.mkv",
                        media = ReiAnixLocalMediaUiModel(
                            reference = "content://example/$id",
                            uri = "content://example/$id",
                            path = null,
                            mediaIdentity = "identity-$id",
                            sourceAvailabilityState = availability.name.lowercase(),
                            availability = availability,
                        ),
                        progressSeconds = if (episodeState == ReiAnixConsumptionState.IN_PROGRESS) 10.0 else null,
                        durationSeconds = 100.0,
                        watched = episodeState != ReiAnixConsumptionState.UNWATCHED,
                        consumptionState = episodeState,
                        artwork = null,
                    ),
                ),
            ),
        ),
        specials = emptyList(),
        mediaFiles = emptyList(),
        playbackTargetEpisodeId = null,
    )
}
