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
import kotlinx.coroutines.channels.Channel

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
    private data class Pending(val animeId: Long, val candidate: ReiAnixCandidateMetadata)
    private val pending = LinkedHashSet<Pending>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val pendingUpdates = LinkedHashSet<Long>()
    private val updateWake = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (ignored in wake) {
                while (true) {
                    val next = synchronized(pending) {
                        pending.firstOrNull()?.also { pending.remove(it) }
                    } ?: break
                    try {
                        if (library.mergeCandidateMetadataGaps(next.animeId, next.candidate)) {
                            notifyVerifiedMetadataCommitted(next.animeId)
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        // A failed metadata-only candidate must not block the next one.
                    }
                }
            }
        }
        scope.launch {
            for (ignored in updateWake) {
                while (true) {
                    val id = synchronized(pendingUpdates) {
                        pendingUpdates.firstOrNull()?.also { pendingUpdates.remove(it) }
                    } ?: break
                    mutableUpdates.emit(id)
                }
            }
        }
    }

    fun notifyVerifiedMetadataCommitted(animeId: Long): Boolean {
        if (animeId <= 0L) return false
        val observed = mutableUpdates.subscriptionCount.value > 0
        synchronized(pendingUpdates) {
            if (pendingUpdates.isNotEmpty() || !mutableUpdates.tryEmit(animeId)) {
                pendingUpdates.add(animeId)
                updateWake.trySend(Unit)
            }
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
        synchronized(pending) { pending.add(Pending(animeId, candidate)) }
        wake.trySend(Unit)
    }
}
