package com.reianix.reianix_local.data.catalog

import com.reianix.reianix_local.data.anilist.AniListAnime
import com.reianix.reianix_local.data.sqlite.ReiAnixCandidateMetadata
import com.reianix.reianix_local.data.sqlite.ReiAnixSqliteLibraryRepository
import com.reianix.reianix_local.data.sqlite.mergeCandidateMetadataGaps
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * Independent metadata companion to the existing poster pipeline.
 *
 * The provider already fetched these fields alongside the image URL. Never wait for this
 * writer before searching, scheduling, downloading or displaying a poster; no artwork
 * services are referenced here.
 */
class ReiAnixCandidateMetadataService(
    private val library: ReiAnixSqliteLibraryRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutableUpdates = MutableSharedFlow<Long>(extraBufferCapacity = 128)
    val updates = mutableUpdates.asSharedFlow()

    fun notifyVerifiedMetadataCommitted(animeId: Long): Boolean {
        if (animeId <= 0L) return false
        val observed = mutableUpdates.subscriptionCount.value > 0
        if (!mutableUpdates.tryEmit(animeId)) {
            scope.launch { mutableUpdates.emit(animeId) }
        }
        return observed
    }

    fun offerKitsu(animeId: Long, remote: ReiAnixCatalogAnime) {
        if (remote.source != ReiAnixCatalogSource.KITSU) return
        queue(
            animeId,
            ReiAnixCandidateMetadata(
                source = "kitsu",
                synopsis = remote.synopsis,
                year = remote.releaseYear,
                season = remote.season,
                status = remote.status,
                episodes = remote.episodes,
                durationMinutes = remote.durationMinutes,
                score = remote.averageScore,
                format = remote.format,
            ),
        )
    }

    fun offerAniList(animeId: Long, remote: AniListAnime) {
        queue(
            animeId,
            ReiAnixCandidateMetadata(
                source = "anilist",
                synopsis = remote.description,
                year = remote.seasonYear,
                season = remote.season,
                status = remote.status,
                episodes = remote.episodes,
                durationMinutes = remote.durationMinutes,
                score = remote.averageScore,
                format = remote.format,
                studio = remote.studios.joinToString(", ").takeIf(String::isNotBlank),
                genres = remote.genres,
            ),
        )
    }

    private fun queue(animeId: Long, candidate: ReiAnixCandidateMetadata) {
        if (animeId <= 0L) return
        scope.launch {
            try {
                if (library.mergeCandidateMetadataGaps(animeId, candidate)) {
                    mutableUpdates.emit(animeId)

                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {

            }
        }
    }
}
