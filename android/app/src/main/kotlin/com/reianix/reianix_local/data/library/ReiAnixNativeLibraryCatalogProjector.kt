package com.reianix.reianix_local.data.library

import com.reianix.reianix_local.data.media.LocalCatalogLookup
import com.reianix.reianix_local.data.media.LocalCatalogLookupPolicy
import com.reianix.reianix_local.data.sqlite.localCatalogLookup

import com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
import com.reianix.reianix_local.data.organize.ReiAnixGenreNames
import com.reianix.reianix_local.data.organize.parseReiAnixGenreNames
import com.reianix.reianix_local.ui.model.ReiAnixGenreUiModel

import com.reianix.reianix_local.data.sqlite.ReiAnixArtworkRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixEpisodeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryCatalogRow
import com.reianix.reianix_local.ui.mapper.LibraryUiMappers
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixArtworkUiModel
import com.reianix.reianix_local.ui.model.ReiAnixContinueWatchingUiModel
import com.reianix.reianix_local.ui.model.ReiAnixConsumptionState
import com.reianix.reianix_local.ui.model.ReiAnixEpisodeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixMediaKind
import com.reianix.reianix_local.ui.model.ReiAnixMediaAvailability
import org.json.JSONArray
import java.io.File
import android.net.Uri
import com.reianix.reianix_local.storage.ValidatedFileRevisions
import com.reianix.reianix_local.storage.imageFileRevision
import com.reianix.reianix_local.ui.artwork.localArtworkSourceRevision

/** A single canonical SQLite read projected into the existing immutable Compose models. */
internal data class ReiAnixNativeLibraryCatalogSnapshot(
    val animes: List<ReiAnixAnimeUiModel>,
    val continueWatching: List<ReiAnixContinueWatchingUiModel>,
)

internal object ReiAnixNativeLibraryCatalogProjector {
    private val readableArtworkRevisions = ValidatedFileRevisions()

    // Catalog worker only: stale pointers must not hide another saved poster.
    private fun hasReadableArtworkFile(path: String): Boolean {
        if (path.isBlank()) return false
        if (path.startsWith("content://") || path.startsWith("android.resource://")) return true
        return runCatching {
            val file = if (path.startsWith("file://")) {
                Uri.parse(path).path?.let(::File) ?: return@runCatching false
            } else File(path)
            if (!file.canRead()) return@runCatching false
            val revision = imageFileRevision(file) ?: return@runCatching false
            if (readableArtworkRevisions.isVerified(file, revision)) return@runCatching true
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            val readable = bounds.outWidth > 0 && bounds.outHeight > 0 && imageFileRevision(file) == revision
            if (readable) readableArtworkRevisions.recordVerified(file, revision)
            readable
        }.getOrDefault(false)
    }

    private val specialTypes = setOf("special", "ova", "oad", "ona", "extra")

    fun project(
        rows: List<ReiAnixLibraryCatalogRow>,
        unchangedAnimes: Map<Long, ReiAnixAnimeUiModel> = emptyMap(),
    ): ReiAnixNativeLibraryCatalogSnapshot {
        val animes = rows.map { unchangedAnimes[it.anime.id] ?: projectAnime(it) }
        return ReiAnixNativeLibraryCatalogSnapshot(
            animes = animes,
            continueWatching = combineContinueWatching(animes.asSequence().flatMap(::continueWatching)),
        )
    }

    internal data class ContinueWatchingCandidate(
        val model: ReiAnixContinueWatchingUiModel,
        val lastPlayedAt: Double,
    )

    private val continueWatchingOrder = compareByDescending<ContinueWatchingCandidate> { it.lastPlayedAt }
        .thenByDescending { it.model.episodeId }

    internal fun combineContinueWatching(candidates: Sequence<ContinueWatchingCandidate>): List<ReiAnixContinueWatchingUiModel> =
        candidates.sortedWith(continueWatchingOrder).take(CONTINUE_WATCHING_LIMIT).map { it.model }.toList()

    internal fun continueWatching(anime: ReiAnixAnimeUiModel): List<ContinueWatchingCandidate> {
        val playable = when (anime.mediaKind) {
            ReiAnixMediaKind.VIDEO -> anime.contentEpisodes.asSequence()
            ReiAnixMediaKind.MOVIE -> anime.mediaFiles.asSequence()
            else -> anime.seasons.asSequence().flatMap { it.episodes.asSequence() }
        }
        return playable.filter {
            it.consumptionState == ReiAnixConsumptionState.IN_PROGRESS &&
                it.media.availability == ReiAnixMediaAvailability.AVAILABLE
        }.map { episode ->
            ContinueWatchingCandidate(
                model = ReiAnixContinueWatchingUiModel(
                    episodeId = episode.id,
                    animeId = anime.id,
                    animeTitle = anime.title,
                    seasonNumber = episode.seasonNumber,
                    number = episode.number,
                    title = episode.title,
                    fileName = episode.fileName,
                    progressSeconds = episode.progressSeconds,
                    durationSeconds = episode.durationSeconds,
                    artwork = episode.artwork,
                ),
                lastPlayedAt = episode.lastPlayedAt ?: 0.0,
            )
        }.sortedWith(continueWatchingOrder).take(CONTINUE_WATCHING_LIMIT).toList()
    }

    internal fun projectAnime(
        row: ReiAnixLibraryCatalogRow,
        artworkOnlyUpdate: ReiAnixCatalogProjection.Entry? = null,
        revalidateAllEpisodes: Boolean = false,
        revalidateEpisodeIds: Set<Long> = emptySet(),
        thumbnailOnly: Boolean = false,
    ): ReiAnixAnimeUiModel {
        val anime = row.anime
        // When only artwork changed, a previous non-video projection already
        // rules out a personal capture: its classification depends on media
        // metadata and filenames, which are identical in the reused entry.
        val personalVideo = artworkOnlyUpdate?.anime?.mediaKind.let { previousKind ->
            (previousKind == null || previousKind == ReiAnixMediaKind.VIDEO) &&
                LocalCatalogLookupPolicy.needsEvidence(anime.lookupTitle, anime.mediaKind) &&
                anime.localCatalogLookup(row.episodes.sortedBy { it.id }.take(8).map { it.fileName }) ==
                LocalCatalogLookup.PERSONAL
        }
        val personalManualFields = if (personalVideo) parseStringArray(anime.metadataManualFieldsJson).toSet() else emptySet()
        fun visibleField(field: String): Boolean = !personalVideo || field in personalManualFields
        val legacyGenres = parseReiAnixGenreNames(anime.genresJson)
        val visibleLegacyGenres = legacyGenres.takeIf { visibleField("genres") }.orEmpty()
        val preservedGenres = ReiAnixGenreNames.preserveMetadataGenres(
            row.genres.takeIf { visibleField("genres") }.orEmpty().map { ReiAnixGenreUiModel(it.id, it.name) },
            visibleLegacyGenres,
        )
        val genreNames = preservedGenres.map { it.name }
        val adultArtwork = ReiAnixAdultArtworkPolicy.blocked(genreNames) ||
            ReiAnixAdultArtworkPolicy.blocked(legacyGenres) || ReiAnixAdultArtworkPolicy.blockedJson(anime.genresJson)
        val episodeProjection = artworkOnlyUpdate?.let { previous ->
            if (adultArtwork) previous.anime else updateEpisodeArtwork(
                previous.anime, previous.row.episodeArtwork, row.episodeArtwork, revalidateAllEpisodes, revalidateEpisodeIds,
            )
        }
        // Pure episode-artwork updates do not need to restat poster/banner
        // files or rebuild the full mapper payload. Keep the normal path
        // for metadata, duration, personal-video and anime artwork changes.
        if (thumbnailOnly && !personalVideo && !revalidateAllEpisodes && episodeProjection != null &&
            artworkOnlyUpdate?.row?.anime == row.anime &&
            artworkOnlyUpdate?.row?.animeArtwork == row.animeArtwork
        ) return episodeProjection
        val orderedEpisodes = if (artworkOnlyUpdate == null || artworkOnlyUpdate.anime.mediaKind == ReiAnixMediaKind.VIDEO) {
            row.episodes.sortedWith(
                compareBy<ReiAnixEpisodeRecord> { it.season }
                    .thenBy { it.number ?: -1.0 }
                    .thenBy { it.fileName.lowercase() }
                    .thenBy { it.path.lowercase() },
            )
        } else emptyList()
        // Presentation-only category: retain persisted episode IDs, file paths and
        // playback bookkeeping; do not migrate or re-index the library.
        val displayKind = if (personalVideo) "video" else anime.mediaKind
        val specialEpisodes = if (artworkOnlyUpdate != null || personalVideo) emptyList() else orderedEpisodes.filter { it.episodeType?.lowercase() in specialTypes }
        val movieEpisodes = when {
            artworkOnlyUpdate != null -> emptyList()
            personalVideo -> orderedEpisodes
            else -> orderedEpisodes.filter { it.episodeType?.lowercase() == "movie" }
        }
        val regularEpisodes = if (artworkOnlyUpdate != null || personalVideo) emptyList() else orderedEpisodes.filter {
            it.episodeType?.lowercase() !in specialTypes && it.episodeType?.lowercase() != "movie"
        }
        val animeArtwork = when {
            adultArtwork -> emptyList()
            !personalVideo -> row.animeArtwork
            else -> row.animeArtwork.filter {
                it.manual == true || it.source.equals("manual", true) ||
                    (it.externalUrl.isNullOrBlank() && !it.source.equals("anilist", true) && !it.source.equals("kitsu", true))
            }
        }
        val localVideoPoster = if (personalVideo && !adultArtwork) orderedEpisodes.firstNotNullOfOrNull {
            row.episodeArtwork[it.id]?.localPath?.takeIf(::hasReadableArtworkFile)
        } else null
        val showCoverCache = !adultArtwork && visibleField("cover_cache")
        val showCoverUrl = !adultArtwork && visibleField("cover_url")
        val backdrop = animeArtwork.firstOrNull {
            it.artworkType.equals("backdrop", ignoreCase = true) ||
                it.artworkType.equals("banner", ignoreCase = true)
        }
        val posterCandidates = animeArtwork.filterNot {
            it.artworkType.equals("backdrop", ignoreCase = true) ||
                it.artworkType.equals("banner", ignoreCase = true)
        }
        // A valid saved poster remains stable when background metadata changes
        // priorities or URLs. Explicit manual artwork still takes precedence.
        val manualPoster = posterCandidates.firstOrNull {
            (it.manual == true || it.source.equals("manual", true)) &&
                it.localPath?.let(::hasReadableArtworkFile) == true
        }
        val primaryLocalArtwork = manualPoster?.localPath
            ?: anime.coverCache?.takeIf { showCoverCache }?.takeIf(::hasReadableArtworkFile)
            ?: posterCandidates.mapNotNull { it.localPath }.firstOrNull(::hasReadableArtworkFile)
            ?: localVideoPoster
        val selectedPoster = posterCandidates.firstOrNull { it.localPath == primaryLocalArtwork && primaryLocalArtwork != null }
        val primaryExternalArtwork = selectedPoster?.externalUrl
            ?: anime.coverUrl?.takeIf { showCoverUrl }?.takeIf(String::isNotBlank)
            ?: posterCandidates.firstOrNull { !it.externalUrl.isNullOrBlank() }?.externalUrl
        val meta = linkedMapOf<String, Any?>(
            "title" to anime.title,
            "romaji" to anime.romaji.takeIf { visibleField("romaji") },
            "english" to anime.english.takeIf { visibleField("english") },
            "native" to anime.nativeTitle.takeIf { visibleField("native") },
            "aliases" to parseStringArray(anime.aliasesJson).takeIf { visibleField("aliases") }.orEmpty(),
            "description" to anime.description.takeIf { !adultArtwork && visibleField("description") },
            "cover_url" to anime.coverUrl.takeIf { showCoverUrl },
            "cover_cache" to anime.coverCache.takeIf { showCoverCache },
            "banner_url" to anime.bannerUrl.takeIf { !adultArtwork && visibleField("banner_url") },
            "genres" to genreNames,
            "year" to anime.year.takeIf { visibleField("year") },
            "season" to anime.season.takeIf { visibleField("season") },
            "status" to anime.status.takeIf { visibleField("status") },
            "episodes_count" to anime.episodesCount.takeIf { visibleField("episodes_count") },
            "duration" to anime.duration.takeIf { visibleField("duration") },
            "score" to anime.score?.takeIf { visibleField("score") }?.toDouble(),
            "format" to anime.format.takeIf { visibleField("format") },
            "studio" to anime.studio.takeIf { visibleField("studio") },
            "metadata_status" to anime.metadataStatus,
            "anilist_id" to anime.anilistId?.toString(),
            "favorite" to anime.favorite,
            "is_pinned" to anime.isPinned,
            "added_at" to anime.addedAt,
            "media_kind" to displayKind,
        )
        val seasonGroups = regularEpisodes.groupBy { it.season }.toSortedMap().map { (season, episodes) ->
            mapOf(
                "season" to season,
                "season_name" to "Temporada $season",
                "episodes" to episodes.map { episodeMap(it, anime.id, row, adultArtwork) },
            )
        }
        val lastPlayed = if (episodeProjection == null) row.episodes.mapNotNull { it.lastPlayedAt }.maxOrNull()
            else episodeProjection.lastPlayedAt
        val targetId = if (episodeProjection == null) {
            playbackTarget(if (personalVideo) "movie" else anime.mediaKind, row.episodes.filter(::isAvailable))?.id
        } else episodeProjection.playbackTargetEpisodeId

        val projection = linkedMapOf<String, Any?>(
            "id" to anime.id,
            "title" to anime.title,
            "main_title" to anime.title,
            "lookup_title" to anime.lookupTitle,
            "anilist_id" to anime.anilistId?.toString(),
            "meta" to meta,
            "favorite" to (anime.favorite == true),
            "is_pinned" to (anime.isPinned == true),
            "user_tags" to parseStringArray(anime.userTagsJson),
            "personal_note" to anime.personalNote,
            "genres" to genreNames,
            "seasons" to seasonGroups,
            "specials" to if (specialEpisodes.isEmpty()) emptyList<Any>() else listOf(
                mapOf(
                    "season_name" to "Especiais",
                    "season" to null,
                    "episodes" to specialEpisodes.map { episodeMap(it, anime.id, row, adultArtwork) },
                ),
            ),
            "media_files" to movieEpisodes.map {
                val mapped = episodeMap(it, anime.id, row, adultArtwork)
                if (personalVideo) mapped + mapOf("episode_type" to "video", "number" to null, "season" to null) else mapped
            },
            // File metadata is captured with the background catalog projection,
            // never during Compose composition. Preserve same-path regeneration keys.
            "artwork_source_revisions" to (animeArtwork.mapNotNull { it.localPath } +
                listOfNotNull(anime.coverCache.takeIf { showCoverCache }, localVideoPoster)).distinct().associateWith(::localArtworkSourceRevision),
            "artwork_available" to (!adultArtwork && (!primaryLocalArtwork.isNullOrBlank() || (showCoverCache && !anime.coverCache.isNullOrBlank()))),
            "artwork_local_path" to primaryLocalArtwork,
            "artwork_external_url" to primaryExternalArtwork,
            "artwork_backdrop_local_path" to (backdrop?.localPath ?: localVideoPoster),
            "backdrop_external_url" to backdrop?.externalUrl,
            "playback_target_episode_id" to targetId,
            "score" to anime.score?.takeIf { visibleField("score") }?.toDouble(),
            "year" to anime.year.takeIf { visibleField("year") },
            "added_at" to anime.addedAt,
            "last_played_at" to lastPlayed,
            "media_kind" to displayKind,
            "metadata_status" to anime.metadataStatus,
            "presentation_state" to null,
        )
        // Do not zip a shortened ID list against mixed legacy/registered names.
        return LibraryUiMappers.anime(projection, episodeProjection).copy(genres = preservedGenres)
    }

    private fun updateEpisodeArtwork(
        anime: ReiAnixAnimeUiModel,
        before: Map<Long, ReiAnixArtworkRecord>,
        after: Map<Long, ReiAnixArtworkRecord>,
        revalidateAll: Boolean,
        revalidateIds: Set<Long>,
    ): ReiAnixAnimeUiModel {
        if (!revalidateAll && revalidateIds.isEmpty() && before == after) return anime

        fun update(episode: ReiAnixEpisodeUiModel): ReiAnixEpisodeUiModel {
            val record = after[episode.id]
            if (!revalidateAll && episode.id !in revalidateIds && record == before[episode.id]) return episode
            val path = record?.localPath
            val localPath = path?.trim()?.takeIf(String::isNotEmpty)
            val externalUrl = record?.externalUrl?.trim()?.takeIf(String::isNotEmpty)
            val artwork = if (localPath != null || externalUrl != null) ReiAnixArtworkUiModel(
                localPath = localPath,
                externalUrl = externalUrl,
                sourceRevisions = if (path != null) mapOf(path to localArtworkSourceRevision(path)) else emptyMap(),
            ) else null
            return if (episode.artwork == artwork) episode else episode.copy(artwork = artwork)
        }

        val seasons = anime.seasons.reuseUnchanged { season ->
            val episodes = season.episodes.reuseUnchanged(::update)
            if (episodes === season.episodes) season else season.copy(episodes = episodes)
        }
        val specials = anime.specials.reuseUnchanged(::update)
        val mediaFiles = anime.mediaFiles.reuseUnchanged(::update)
        return if (seasons === anime.seasons && specials === anime.specials && mediaFiles === anime.mediaFiles) anime
        else anime.copy(seasons = seasons, specials = specials, mediaFiles = mediaFiles)
    }

    private inline fun <T : Any> List<T>.reuseUnchanged(transform: (T) -> T): List<T> {
        var changed: MutableList<T>? = null
        for (index in indices) {
            val before = this[index]
            val after = transform(before)
            if (before !== after) {
                val entries = changed ?: toMutableList().also { changed = it }
                entries[index] = after
            }
        }
        return changed ?: this
    }

    private fun episodeMap(
        episode: ReiAnixEpisodeRecord,
        animeId: Long,
        row: ReiAnixLibraryCatalogRow,
        adultArtwork: Boolean,
    ): Map<String, Any?> {
        val availability = episode.availabilityState?.trim()?.takeIf { it.isNotEmpty() }
            ?: if (episode.missing == true) "missing" else "available"
        val progress = episode.progress?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val duration = episode.duration?.takeIf { it.isFinite() && it > 0.0 }
        val completed = episode.watched == true ||
            (duration != null && (progress.coerceAtMost(duration) / duration) >= COMPLETION_RATIO)
        val state = when {
            completed && episode.watched == true -> "watched"
            completed -> "completed"
            episode.missing != true && progress > 0.0 -> "in_progress"
            else -> "unwatched"
        }
        val artwork = row.episodeArtwork[episode.id].takeUnless { adultArtwork }
        return linkedMapOf(
            "id" to episode.id,
            "anime_id" to animeId,
            "season" to episode.season,
            "number" to episode.number,
            "absolute_number" to episode.absoluteNumber,
            "episode_title" to episode.episodeTitle,
            "title" to episode.fileName,
            "file_name" to episode.fileName,
            "path" to episode.path,
            "uri" to episode.path,
            "progress" to episode.progress,
            "duration" to episode.duration,
            "watched" to (episode.watched == true),
            "consumption_state" to state,
            "missing" to (episode.missing == true),
            "availability_state" to availability,
            "last_played_at" to episode.lastPlayedAt,
            "modified_at" to episode.modifiedAt,
            "file_size" to episode.fileSize,
            "media_identity" to episode.mediaIdentity,
            "mime_type" to episode.mimeType,
            "episode_type" to episode.episodeType,
            "identification_source" to episode.identificationSource,
            "identification_confidence" to episode.identificationConfidence,
            "manual_override" to (episode.manualOverride == true),
            "source_folder" to episode.sourceFolder,
            "relative_path" to episode.relativePath,
            "volume_id" to episode.volumeId,
            "volume_uuid" to episode.volumeUuid,
            "artwork_source_revisions" to listOfNotNull(artwork?.localPath)
                .associateWith(::localArtworkSourceRevision),
            "artwork_local_path" to artwork?.localPath,
            "artwork_external_url" to artwork?.externalUrl,
        )
    }

    private fun playbackTarget(
        mediaKind: String?,
        available: List<ReiAnixEpisodeRecord>,
    ): ReiAnixEpisodeRecord? {
        if (available.isEmpty()) return null
        val ordered = available.sortedWith(episodeIdentityComparator)
        if (mediaKind.equals("movie", ignoreCase = true)) {
            return ordered.firstOrNull { it.episodeType.equals("movie", ignoreCase = true) } ?: ordered.firstOrNull()
        }
        val regular = ordered.filter {
            it.episodeType?.lowercase() !in specialTypes && it.episodeType?.lowercase() != "movie"
        }
        if (regular.isEmpty()) {
            return ordered.firstOrNull { it.episodeType?.lowercase() in specialTypes } ?: ordered.firstOrNull()
        }
        val active = regular.filter { episode ->
            val progress = episode.progress?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            val duration = episode.duration?.takeIf { it.isFinite() && it > 0.0 }
            val completed = episode.watched == true ||
                (duration != null && progress.coerceAtMost(duration) / duration >= COMPLETION_RATIO)
            episode.missing != true && progress > 0.0 && !completed
        }.maxWithOrNull(compareBy<ReiAnixEpisodeRecord> { it.lastPlayedAt ?: 0.0 }.thenBy { it.id })
        if (active != null) return active

        val completed = regular.filter { episode ->
            val duration = episode.duration?.takeIf { it.isFinite() && it > 0.0 }
            episode.watched == true ||
                (duration != null && (episode.progress ?: 0.0).coerceAtLeast(0.0).coerceAtMost(duration) / duration >= COMPLETION_RATIO)
        }
        if (completed.isNotEmpty()) {
            val furthest = completed.maxWithOrNull(episodeIdentityComparator) ?: return regular.first()
            val next = regular.filter { episodeIdentityComparator.compare(it, furthest) > 0 }
                .minWithOrNull(episodeIdentityComparator)
            if (next != null) return next
        }
        return regular.firstOrNull { episode ->
            val duration = episode.duration?.takeIf { it.isFinite() && it > 0.0 }
            val progress = episode.progress?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            !(episode.watched == true || (duration != null && progress.coerceAtMost(duration) / duration >= COMPLETION_RATIO))
        } ?: regular.firstOrNull()
    }

    private fun isAvailable(episode: ReiAnixEpisodeRecord): Boolean =
        episode.missing != true && (episode.availabilityState.isNullOrBlank() ||
            episode.availabilityState.equals("available", ignoreCase = true))

    private fun parseStringArray(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val value = array.opt(index)?.toString()?.trim().orEmpty()
                    if (value.isNotEmpty() && value != "null") add(value)
                }
            }
        }.getOrDefault(emptyList())
    }

    private val episodeIdentityComparator = compareBy<ReiAnixEpisodeRecord> { it.season }
        .thenBy { if (it.number != null) 1 else 0 }
        .thenBy { it.number ?: it.absoluteNumber ?: Double.MAX_VALUE }
        .thenBy { it.mediaIdentity.orEmpty() }
        .thenBy { it.fileName.lowercase() }
        .thenBy { it.path.lowercase() }

    private const val COMPLETION_RATIO = 0.90
    private const val CONTINUE_WATCHING_LIMIT = 12
}
