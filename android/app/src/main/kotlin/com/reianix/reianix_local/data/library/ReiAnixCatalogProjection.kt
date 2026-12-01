package com.reianix.reianix_local.data.library

import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryCatalogRow
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixHomeLibraryUiState
import com.reianix.reianix_local.ui.model.ReiAnixHomeAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLibraryCardUiModel
import com.reianix.reianix_local.ui.model.toLibraryCard
import kotlinx.collections.immutable.PersistentList
import kotlinx.collections.immutable.persistentListOf

/** Immutable view of canonical rows, sharing its ID index whenever ordering is unchanged. */
internal class ReiAnixCatalogProjection(
    val entries: PersistentList<Entry> = persistentListOf(),
    val positions: Map<Long, Int> = emptyMap(),
    val episodeOwners: Map<Long, Long> = emptyMap(),
) {
    val animes: List<ReiAnixAnimeUiModel> = object : AbstractList<ReiAnixAnimeUiModel>() {
        override val size: Int get() = entries.size
        override fun get(index: Int): ReiAnixAnimeUiModel = entries[index].anime
    }

    operator fun get(id: Long): Entry? = positions[id]?.let(entries::get)

    class Entry(
        val row: ReiAnixLibraryCatalogRow,
        val anime: ReiAnixAnimeUiModel,
        previous: Entry?,
        onlyArtwork: Boolean,
    ) {
        private val sameEpisodes = previous != null &&
            anime.seasons === previous.anime.seasons &&
            anime.specials === previous.anime.specials &&
            anime.mediaFiles === previous.anime.mediaFiles
        val mediaRevision: Long = if (previous == null) 1L else previous.mediaRevision +
            if (sameThumbnailSources(previous.row, row)) 0L else 1L
        // Warm the derived values used by the synchronous first frame of Details.
        init {
            anime.playbackTargetEpisode
            anime.detailsArtwork
        }
        val episodesById by lazy(LazyThreadSafetyMode.PUBLICATION) {
            anime.contentEpisodes.associateBy { it.id }
        }
        val home: ReiAnixHomeAnimeUiModel = (if (previous != null && onlyArtwork) {
            previous.home.copy(artwork = anime.artwork, presentationState = anime.presentationState)
        } else ReiAnixHomeLibraryUiState.projectAnime(anime)).let { projected ->
            previous?.home?.takeIf { it == projected } ?: projected
        }
        val card: ReiAnixLibraryCardUiModel = anime.toLibraryCard().let { projected ->
            previous?.card?.takeIf { it == projected } ?: projected
        }
        val continueWatching: List<ReiAnixNativeLibraryCatalogProjector.ContinueWatchingCandidate> = if (previous != null && sameEpisodes && anime.title == previous.anime.title &&
            anime.mediaKind == previous.anime.mediaKind
        ) {
            previous.continueWatching
        } else {
            ReiAnixNativeLibraryCatalogProjector.continueWatching(anime)
        }
    }
}

private fun sameThumbnailSources(before: ReiAnixLibraryCatalogRow, after: ReiAnixLibraryCatalogRow): Boolean {
    if (before.episodes == after.episodes) return true
    if (before.episodes.size != after.episodes.size) return false
    return before.episodes.indices.all { index ->
        val a = before.episodes[index]
        val b = after.episodes[index]
        a.id == b.id && a.path == b.path && a.mediaIdentity == b.mediaIdentity &&
            a.fileSize == b.fileSize && a.modifiedAt == b.modifiedAt &&
            a.missing == b.missing && a.availabilityState == b.availabilityState
    }
}

internal fun ReiAnixLibraryCatalogRow.differsOnlyInArtworkFrom(previous: ReiAnixLibraryCatalogRow): Boolean =
    anime.copy(
        coverCache = previous.anime.coverCache,
        coverUrl = previous.anime.coverUrl,
        bannerUrl = previous.anime.bannerUrl,
    ) == previous.anime && episodes == previous.episodes && genres == previous.genres
