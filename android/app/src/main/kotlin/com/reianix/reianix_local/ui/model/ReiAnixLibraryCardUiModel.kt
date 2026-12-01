package com.reianix.reianix_local.ui.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.reianix.reianix_local.R

@Immutable
internal data class ReiAnixLibraryCardUiModel(
    val id: Long,
    val title: String,
    val artwork: ReiAnixArtworkUiModel?,
    val yearLabel: String?,
    val availableContentCount: Int,
    val progress: Float?,
    val favorite: Boolean,
    val watching: Boolean,
    val watched: Boolean,
    val completed: Boolean,
    @StringRes val badge: Int?,
    val isVideo: Boolean,
    val localVideoDurationSeconds: Double?,
) {
    val stableKey: String = "anime:" + id
}

internal fun ReiAnixAnimeUiModel.toLibraryCard() = ReiAnixLibraryCardUiModel(
    id = id,
    title = title,
    artwork = artwork?.let { image ->
        ReiAnixArtworkUiModel(
            localPath = image.localPath,
            externalUrl = image.externalUrl,
            sourceRevisions = image.sourceRevisions.filterKeys { it == image.localPath || it == image.externalUrl },
        )
    },
    yearLabel = year?.toString(),
    availableContentCount = availableContentCount,
    progress = resumeProgressFraction,
    favorite = favorite,
    watching = isWatching,
    watched = hasWatchedEpisode,
    completed = isCompleted,
    badge = presentationStateLabelRes(presentationState)
        ?: if (mediaKind == ReiAnixMediaKind.MOVIE) R.string.flow_movie else null,
    isVideo = mediaKind == ReiAnixMediaKind.VIDEO,
    localVideoDurationSeconds = localVideoDurationSeconds,
)

@Immutable
internal class ReiAnixLibraryGridContent(
    val cards: List<ReiAnixLibraryCardUiModel> = emptyList(),
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isLoadingFirstPage: Boolean = false,
)
