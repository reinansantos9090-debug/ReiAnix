package com.reianix.reianix_local.data.library

import com.reianix.reianix_local.data.media.LocalCatalogLookup
import com.reianix.reianix_local.data.media.LocalCatalogLookupPolicy
import com.reianix.reianix_local.data.sqlite.localCatalogLookup

import com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
import com.reianix.reianix_local.data.organize.ReiAnixGenreNames
import com.reianix.reianix_local.data.organize.parseReiAnixGenreNames
import com.reianix.reianix_local.ui.model.ReiAnixGenreUiModel

import com.reianix.reianix_local.data.sqlite.ReiAnixEpisodeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryCatalogRow
import com.reianix.reianix_local.ui.mapper.LibraryUiMappers
import com.reianix.reianix_local.ui.model.ReiAnixArtworkUiModel
import com.reianix.reianix_local.ui.model.ReiAnixEpisodeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLocalMediaUiModel
import com.reianix.reianix_local.ui.model.ReiAnixSeasonUiModel
import com.reianix.reianix_local.data.contract.ReiAnixContractValues
import com.reianix.reianix_local.ui.model.ReiAnixAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixContinueWatchingUiModel
import com.reianix.reianix_local.ui.model.ReiAnixConsumptionState
import com.reianix.reianix_local.ui.model.ReiAnixMediaKind
import com.reianix.reianix_local.ui.model.ReiAnixMediaAvailability
import org.json.JSONArray
import java.io.File
import android.net.Uri
import com.reianix.reianix_local.ui.artwork.localArtworkSourceRevision

/** A single canonical SQLite read projected into the existing immutable Compose models. */
internal data class ReiAnixNativeLibraryCatalogSnapshot(
    val animes: List<ReiAnixAnimeUiModel>,
    val continueWatching: List<ReiAnixContinueWatchingUiModel>,
    val byId: Map<Long, ReiAnixAnimeUiModel> = animes.associateBy { it.id },
)

internal object ReiAnixNativeLibraryCatalogProjector {
    // Only successful validations are cached; a missing/invalid file is always retried.
    // The size/mtime signature is the same revision contract used by Coil.
    private data class ArtworkFileStamp(val length: Long, val modified: Long)
    private val validatedArtwork = object : LinkedHashMap<String, ArtworkFileStamp>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArtworkFileStamp>?): Boolean = size > 2048
    }

    // Catalog worker only: stale pointers must not hide another saved poster.
    private fun hasReadableArtworkFile(path: String): Boolean {
        if (path.isBlank()) return false
        if (path.startsWith("content://") || path.startsWith("android.resource://")) return true
        return runCatching {
            val file = if (path.startsWith("file://")) {
                Uri.parse(path).path?.let(::File) ?: return@runCatching false
            } else File(path)
            if (!file.isFile || !file.canRead()) return@runCatching false
            val stamp = ArtworkFileStamp(file.length(), file.lastModified())
            if (stamp.length <= 0L) return@runCatching false
            val key = file.absolutePath
            if (synchronized(validatedArtwork) { validatedArtwork[key] == stamp }) return@runCatching true
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            (bounds.outWidth > 0 && bounds.outHeight > 0).also { valid ->
                synchronized(validatedArtwork) {
                    if (valid) validatedArtwork[key] = stamp else validatedArtwork.remove(key)
                }
            }
        }.getOrDefault(false)
    }

    private val specialTypes = setOf("special", "ova", "oad", "ona", "extra")

    fun project(
        rows: List<ReiAnixLibraryCatalogRow>,
        unchangedAnimes: Map<Long, ReiAnixAnimeUiModel> = emptyMap(),
        previousAnimes: Map<Long, ReiAnixAnimeUiModel> = emptyMap(),
    ): ReiAnixNativeLibraryCatalogSnapshot {
        val animes = rows.map { row ->
            unchangedAnimes[row.anime.id] ?: projectAnime(row).let { candidate ->
                // Full reads still validate artwork and file revisions. Reuse the
                // old instance only when the newly projected result is identical.
                previousAnimes[row.anime.id]?.takeIf { it == candidate } ?: candidate.also { it.libraryCard }
            }
        }
        val lastPlayedByEpisodeId = rows.asSequence()
            .flatMap { it.episodes.asSequence() }
            .associate { it.id to (it.lastPlayedAt ?: 0.0) }
        val continueWatching = buildList {
            for (anime in animes) {
                val playable = if (anime.mediaKind == ReiAnixMediaKind.VIDEO) {
                    anime.contentEpisodes
                } else if (anime.mediaKind == ReiAnixMediaKind.MOVIE) {
                    anime.mediaFiles
                } else {
                    anime.seasons.flatMap { it.episodes }
                }
                for (episode in playable) {
                    if (episode.consumptionState != ReiAnixConsumptionState.IN_PROGRESS ||
                        episode.media.availability != ReiAnixMediaAvailability.AVAILABLE
                    ) continue
                    add(
                        ReiAnixContinueWatchingUiModel(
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
                    )
                }
            }
        }.sortedWith(
            compareByDescending<ReiAnixContinueWatchingUiModel> { lastPlayedByEpisodeId[it.episodeId] ?: 0.0 }
                .thenByDescending { it.episodeId },
        ).take(CONTINUE_WATCHING_LIMIT)

        return ReiAnixNativeLibraryCatalogSnapshot(
            animes = animes,
            continueWatching = continueWatching,
        )
    }

    private fun projectAnime(row: ReiAnixLibraryCatalogRow): ReiAnixAnimeUiModel {
        val anime = row.anime
        val orderedEpisodes = row.episodes.sortedWith(
            compareBy<ReiAnixEpisodeRecord> { it.season }
                .thenBy { it.number ?: -1.0 }
                .thenBy { it.fileName.lowercase() }
                .thenBy { it.path.lowercase() },
        )
        // Reuse the episodes already loaded by this background projection. Existing
        // automatic remote artwork on a personal capture is hidden, not deleted.
        val personalVideo = LocalCatalogLookupPolicy.needsEvidence(anime.lookupTitle, anime.mediaKind) &&
            anime.localCatalogLookup(row.episodes.sortedBy { it.id }.take(8).map { it.fileName }) == LocalCatalogLookup.PERSONAL
        // Presentation-only category: retain persisted episode IDs, file paths and
        // playback bookkeeping; do not migrate or re-index the library.
        val displayKind = if (personalVideo) "video" else anime.mediaKind
        val specialEpisodes = if (personalVideo) emptyList() else orderedEpisodes.filter { it.episodeType?.lowercase() in specialTypes }
        val movieEpisodes = if (personalVideo) orderedEpisodes else orderedEpisodes.filter { it.episodeType?.lowercase() == "movie" }
        val regularEpisodes = if (personalVideo) emptyList() else orderedEpisodes.filter {
            it.episodeType?.lowercase() !in specialTypes && it.episodeType?.lowercase() != "movie"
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
        val seasonGroups = regularEpisodes.groupBy { it.season }.toSortedMap().map { (season, episodes) ->
            ReiAnixSeasonUiModel(
                animeId = anime.id,
                number = season,
                title = "Temporada $season",
                episodes = episodes.map { projectEpisode(it, anime.id, row, adultArtwork) },
            )
        }
        val lastPlayed = row.episodes.mapNotNull { it.lastPlayedAt }.maxOrNull()
        val availableEpisodes = row.episodes.filter(::isAvailable)
        val target = playbackTarget(if (personalVideo) "movie" else anime.mediaKind, availableEpisodes)
        val coverUrl = anime.coverUrl.takeIf { showCoverUrl }.cleanText()
        val posterLocal = primaryLocalArtwork.cleanText()
        val posterExternal = primaryExternalArtwork.cleanText() ?: coverUrl
        val backdropLocal = (backdrop?.localPath ?: localVideoPoster).cleanText()
        val backdropExternal = backdrop?.externalUrl.cleanText()
            ?: anime.bannerUrl.takeIf { !adultArtwork && visibleField("banner_url") }.cleanText()
        val artwork = if (posterLocal == null && posterExternal == null &&
            backdropLocal == null && backdropExternal == null) null else ReiAnixArtworkUiModel(
            localPath = posterLocal,
            externalUrl = posterExternal,
            backdropLocalPath = backdropLocal,
            backdropExternalUrl = backdropExternal,
            sourceRevisions = (animeArtwork.mapNotNull { it.localPath } +
                listOfNotNull(anime.coverCache.takeIf { showCoverCache }, localVideoPoster))
                .distinct().associateWith(::localArtworkSourceRevision),
        )
        val metadataStatus = anime.metadataStatus.cleanText()
        require(anime.id > 0L) { "Invalid library identifier 'id': IDs must be positive." }
        val title = anime.title.cleanText() ?: anime.lookupTitle.cleanText()
            ?: throw IllegalArgumentException("Missing required library field: lookup_title")
        return ReiAnixAnimeUiModel(
            id = anime.id,
            title = title,
            year = anime.year.takeIf { visibleField("year") },
            aniListId = anime.anilistId?.toString()?.toIntOrNull()?.takeIf { it > 0 },
            genres = preservedGenres,
            favorite = anime.favorite == true,
            mediaKind = LibraryUiMappers.mediaKind(displayKind.cleanText()),
            artwork = artwork,
            metadataAvailability = LibraryUiMappers.metadataAvailability(metadataStatus),
            presentationState = LibraryUiMappers.presentationState(
                value = null,
                artworkAvailable = !adultArtwork && (!primaryLocalArtwork.isNullOrBlank() ||
                    (showCoverCache && !anime.coverCache.isNullOrBlank())),
                metadataAvailable = anime.anilistId != null || metadataStatus != null,
                hasLocalArtwork = artwork?.isAvailable == true,
                hasCoverUrl = coverUrl != null,
            ),
            seasons = seasonGroups,
            specials = specialEpisodes.map { projectEpisode(it, anime.id, row, adultArtwork) },
            mediaFiles = movieEpisodes.map { projectEpisode(it, anime.id, row, adultArtwork, personalVideo) },
            playbackTargetEpisodeId = target?.id,
            score = anime.score?.takeIf { visibleField("score") }?.toDouble(),
            addedAt = ReiAnixContractValues.doubleOrNull(anime.addedAt, "added_at"),
            lastPlayedAt = ReiAnixContractValues.doubleOrNull(lastPlayed, "last_played_at"),
            pinned = anime.isPinned == true,
            description = anime.description.takeIf { !adultArtwork && visibleField("description") }.cleanText(),
            romajiTitle = anime.romaji.takeIf { visibleField("romaji") }.cleanText(),
            englishTitle = anime.english.takeIf { visibleField("english") }.cleanText(),
            nativeTitle = anime.nativeTitle.takeIf { visibleField("native") }.cleanText(),
            aliases = parseStringArray(anime.aliasesJson).takeIf { visibleField("aliases") }.orEmpty(),
            userTags = parseStringArray(anime.userTagsJson),
            personalNote = anime.personalNote.cleanText(),
            status = anime.status.takeIf { visibleField("status") }.cleanText(),
            format = anime.format.takeIf { visibleField("format") }.cleanText(),
            durationMinutes = anime.duration.takeIf { visibleField("duration") },
            studio = anime.studio.takeIf { visibleField("studio") }.cleanText(),
            seasonLabel = anime.season.takeIf { visibleField("season") }.cleanText(),
            announcedEpisodeCount = anime.episodesCount.takeIf { visibleField("episodes_count") },
        )
    }

    private fun String?.cleanText(): String? = this?.trim()?.takeIf(String::isNotEmpty)

    private fun projectEpisode(
        episode: ReiAnixEpisodeRecord,
        animeId: Long,
        row: ReiAnixLibraryCatalogRow,
        adultArtwork: Boolean,
        personalVideo: Boolean = false,
    ): ReiAnixEpisodeUiModel {
        require(episode.id > 0L) { "Invalid library identifier 'id': IDs must be positive." }
        val availability = episode.availabilityState.cleanText()
            ?: if (episode.missing == true) "missing" else "available"
        val progress = episode.progress?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val duration = episode.duration?.takeIf { it.isFinite() && it > 0.0 }
        val completed = episode.watched == true ||
            (duration != null && (progress.coerceAtMost(duration) / duration) >= COMPLETION_RATIO)
        val state = when {
            completed && episode.watched == true -> ReiAnixConsumptionState.WATCHED
            completed -> ReiAnixConsumptionState.COMPLETED
            episode.missing != true && progress > 0.0 -> ReiAnixConsumptionState.IN_PROGRESS
            else -> ReiAnixConsumptionState.UNWATCHED
        }
        val reference = episode.path.cleanText()
        val isContent = reference?.startsWith("content://", ignoreCase = true) == true
        val mediaAvailability = if (episode.missing == true) ReiAnixMediaAvailability.MISSING
            else when (availability.lowercase()) {
                "available" -> ReiAnixMediaAvailability.AVAILABLE
                "missing" -> ReiAnixMediaAvailability.MISSING
                "scope_unavailable" -> ReiAnixMediaAvailability.SCOPE_UNAVAILABLE
                "volume_unavailable" -> ReiAnixMediaAvailability.VOLUME_UNAVAILABLE
                else -> ReiAnixMediaAvailability.UNKNOWN
            }
        val record = row.episodeArtwork[episode.id].takeUnless { adultArtwork }
        val posterLocal = record?.localPath.cleanText()
        val posterExternal = record?.externalUrl.cleanText()
        return ReiAnixEpisodeUiModel(
            id = episode.id,
            animeId = animeId,
            seasonNumber = episode.season.takeUnless { personalVideo },
            number = ReiAnixContractValues.doubleOrNull(episode.number.takeUnless { personalVideo }, "number"),
            title = episode.episodeTitle.cleanText(),
            fileName = episode.fileName.cleanText()
                ?: throw IllegalArgumentException("Missing required library field: file_name"),
            media = ReiAnixLocalMediaUiModel(
                reference = reference,
                uri = reference.takeIf { isContent },
                path = reference.takeUnless { isContent },
                mediaIdentity = episode.mediaIdentity.cleanText(),
                sourceAvailabilityState = availability,
                availability = mediaAvailability,
            ),
            progressSeconds = ReiAnixContractValues.doubleOrNull(episode.progress, "progress"),
            durationSeconds = ReiAnixContractValues.doubleOrNull(episode.duration, "duration"),
            watched = episode.watched == true,
            consumptionState = state,
            artwork = if (posterLocal == null && posterExternal == null) null else ReiAnixArtworkUiModel(
                localPath = posterLocal,
                externalUrl = posterExternal,
                sourceRevisions = listOfNotNull(record?.localPath).associateWith(::localArtworkSourceRevision),
            ),
            lastPlayedAt = ReiAnixContractValues.doubleOrNull(episode.lastPlayedAt, "last_played_at"),
            modifiedAt = ReiAnixContractValues.doubleOrNull(episode.modifiedAt, "modified_at"),
            fileSizeBytes = episode.fileSize,
            episodeType = if (personalVideo) "video" else episode.episodeType.cleanText(),
            manualOverride = episode.manualOverride == true,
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
