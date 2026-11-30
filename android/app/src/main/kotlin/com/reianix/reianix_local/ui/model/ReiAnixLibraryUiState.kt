package com.reianix.reianix_local.ui.model

import androidx.annotation.Keep

@Keep
enum class ReiAnixLibraryLoadStatus {
    LOADING,
    READY,
    EMPTY,
    SOURCE_UNAVAILABLE,
    ERROR,
}

@Keep
data class ReiAnixLibraryUiState(
    val status: ReiAnixLibraryLoadStatus = ReiAnixLibraryLoadStatus.LOADING,
    val storage: ReiAnixStorageUiState = ReiAnixStorageUiState(),
    val revision: Long = 0L,
    val animes: List<ReiAnixAnimeUiModel> = emptyList(),
    val continueWatching: List<ReiAnixContinueWatchingUiModel> = emptyList(),
    val sourceAvailable: Boolean = false,
    val sourceState: String = "UNKNOWN",
    val scanInProgress: Boolean = false,
    val scanState: String = "IDLE",
    val lastScanStatus: String? = null,
    val error: String? = null,
    val lastCommandId: String? = null,
    val lastCommandAction: String? = null,
    val lastCommandStatus: String? = null,
    val lastCommandError: String? = null,
) {
    val isEmpty: Boolean
        get() = status == ReiAnixLibraryLoadStatus.EMPTY

    val isAvailable: Boolean
        get() = sourceAvailable && status != ReiAnixLibraryLoadStatus.ERROR
}


@Keep
enum class ReiAnixLibraryDataState {
    INITIAL_LOADING,
    CANONICAL_READY,
    CANONICAL_READY_PAGE_LOADING,
    CANONICAL_READY_PAGE_ERROR,
    CANONICAL_READY_PAGE_READY,
    CANONICAL_EMPTY,
    CANONICAL_ERROR,
    SOURCE_UNAVAILABLE,
}

@Keep
data class ReiAnixLibraryPresentationUiState(
    val status: ReiAnixLibraryLoadStatus = ReiAnixLibraryLoadStatus.LOADING,
    val dataState: ReiAnixLibraryDataState = ReiAnixLibraryDataState.INITIAL_LOADING,
    val sourceAvailable: Boolean = false,
    val sourceState: String = "UNKNOWN",
    val scanInProgress: Boolean = false,
    val scanState: String = "IDLE",
    val error: String? = null,
    val animeCount: Int = 0,
    val availableEpisodeCount: Int = 0,
    val favoriteCount: Int = 0,
)

@Keep
data class ReiAnixHomeLibraryUiState(
    val status: ReiAnixLibraryLoadStatus = ReiAnixLibraryLoadStatus.LOADING,
    val animes: List<ReiAnixHomeAnimeUiModel> = emptyList(),
    val sourceAvailable: Boolean = false,
    val sourceState: String = "UNKNOWN",
    val error: String? = null,
) {
    // The production ViewModel warms this on Dispatchers.Default before publishing.
    // Test/standalone callers retain the exact synchronous fallback.
    internal val shelves by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        com.reianix.reianix_local.ui.home.projectHomeShelves(animes)
    }

    companion object {
        fun from(state: ReiAnixLibraryUiState): ReiAnixHomeLibraryUiState {
            // A first scan can legitimately publish an empty catalog while work
            // is still in progress. Keep Home in LOADING until the scanner settles
            // so the UI never presents a false empty state.
            val homeStatus = if (
                state.scanInProgress &&
                    state.animes.isEmpty() &&
                    state.status == ReiAnixLibraryLoadStatus.EMPTY
            ) {
                ReiAnixLibraryLoadStatus.LOADING
            } else {
                state.status
            }

            return ReiAnixHomeLibraryUiState(
                status = homeStatus,
                animes = state.animes.map { anime ->
                    val targetEpisode = anime.playbackTargetEpisodeId?.let { targetId ->
                        anime.contentEpisodes.firstOrNull { it.id == targetId }
                    }
                    ReiAnixHomeAnimeUiModel(
                        id = anime.id,
                        title = anime.title,
                        year = anime.year,
                        genres = anime.genres,
                        favorite = anime.favorite,
                        mediaKind = anime.mediaKind,
                        artwork = anime.artwork,
                        presentationState = anime.presentationState,
                        playbackTargetEpisodeId = anime.playbackTargetEpisodeId,
                        availableContentCount = anime.availableContentCount,
                        playbackActionLabel = targetEpisode?.playbackActionLabel ?: "Assistir",
                        isWatching = anime.isWatching,
                        score = anime.score,
                        addedAt = anime.addedAt,
                        lastPlayedAt = anime.lastPlayedAt,
                        pinned = anime.pinned,
                        description = anime.description,
                        status = anime.status,
                        format = anime.format,
                        studio = anime.studio,
                        localVideoDurationSeconds = anime.localVideoDurationSeconds,
                        latestUnwatchedEpisodeAt = if (anime.mediaKind == ReiAnixMediaKind.MOVIE || anime.mediaKind == ReiAnixMediaKind.VIDEO) null else
                            anime.seasons.asSequence().flatMap { it.episodes.asSequence() }
                                .filter { it.media.availability == ReiAnixMediaAvailability.AVAILABLE && !it.isWatched }
                                .mapNotNull { it.modifiedAt?.takeIf { time -> time.isFinite() && time > 0.0 } }
                                .map { if (it > 100_000_000_000.0) it / 1000.0 else it }
                                .maxOrNull(),
                    )
                },
                sourceAvailable = state.sourceAvailable,
                sourceState = state.sourceState,
                error = state.error,
            )
        }
    }
}
