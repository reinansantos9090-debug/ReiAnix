package com.reianix.reianix_local.ui.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.reianix.reianix_local.ui.library.toLibraryCard
import com.reianix.reianix_local.R

/**
 * Immutable presentation models for the existing local library projection.
 *
 * These types intentionally contain only data the Compose UI needs. They are
 * not persistence entities and never become a second source of truth.
 */

enum class ReiAnixMediaKind {
    SERIES,
    MOVIE,
    VIDEO,
    UNKNOWN,
}

enum class ReiAnixConsumptionState {
    UNWATCHED,
    IN_PROGRESS,
    COMPLETED,
    WATCHED,
    UNKNOWN,
}

enum class ReiAnixMediaAvailability {
    AVAILABLE,
    MISSING,
    SCOPE_UNAVAILABLE,
    VOLUME_UNAVAILABLE,
    UNKNOWN,
}

enum class ReiAnixPresentationState {
    METADATA_MISSING,
    METADATA_READY_ARTWORK_PENDING,
    READY,
    ARTWORK_FAILED,
}

/** Canonical artwork readiness labels used only by presentation surfaces. */
@StringRes
fun presentationStateLabelRes(state: ReiAnixPresentationState): Int? = when (state) {
    ReiAnixPresentationState.METADATA_MISSING -> R.string.common_metadata_pending
    ReiAnixPresentationState.METADATA_READY_ARTWORK_PENDING -> R.string.common_cover_pending
    ReiAnixPresentationState.READY -> null
    ReiAnixPresentationState.ARTWORK_FAILED -> R.string.common_cover_failed
}

enum class ReiAnixMetadataAvailability {
    AVAILABLE,
    STALE,
    MANUAL,
    AMBIGUOUS,
    UNRESOLVED,
    ERROR,
    UNKNOWN,
}

@Immutable
data class ReiAnixGenreUiModel(
    val id: String?,
    val name: String,
) {
    val stableKey: String
        get() = id?.takeIf { it.isNotBlank() } ?: "name:" + name.trim().lowercase()
}

@Immutable
data class ReiAnixArtworkUiModel(
    val localPath: String?,
    val externalUrl: String?,
    val backdropLocalPath: String? = null,
    val backdropExternalUrl: String? = null,
    val sourceRevisions: Map<String, String> = emptyMap(),
) {
    /** True only when Compose has a materialized local file to decode. */
    val isAvailable: Boolean
        get() = !localPath.isNullOrBlank()

    /** Remote URL is metadata/source information, never an offline UI dependency. */
    val hasExternalSource: Boolean
        get() = !externalUrl.isNullOrBlank()

    val hasBackdropLocalArtwork: Boolean
        get() = !backdropLocalPath.isNullOrBlank()
}

@Immutable
data class ReiAnixLocalMediaUiModel(
    /** The original local reference exactly as supplied by the source projection. */
    val reference: String?,
    /** Derived only when the original reference is a content URI. */
    val uri: String?,
    /** Derived only when the original reference is a filesystem path. */
    val path: String?,
    /** Persisted/stable media identity from the source, when available. */
    val mediaIdentity: String?,
    /** Exact source availability_state, retained so unknown values are not discarded. */
    val sourceAvailabilityState: String?,
    val availability: ReiAnixMediaAvailability,
)

@Immutable
data class ReiAnixEpisodeUiModel(
    val id: Long,
    val animeId: Long,
    val seasonNumber: Int?,
    val number: Double?,
    val title: String?,
    val fileName: String,
    val media: ReiAnixLocalMediaUiModel,
    val progressSeconds: Double?,
    val durationSeconds: Double?,
    val watched: Boolean?,
    val consumptionState: ReiAnixConsumptionState?,
    val artwork: ReiAnixArtworkUiModel?,
    val lastPlayedAt: Double? = null,
    val modifiedAt: Double? = null,
    val fileSizeBytes: Long? = null,
    val episodeType: String? = null,
    val manualOverride: Boolean = false,
) {
    /**
     * Episode identity is the persisted SQLite primary key. It is global and
     * remains stable across progress-only snapshot updates.
     */
    val stableKey: String
        get() = "episode:" + id

    val isCompleted: Boolean
        get() = consumptionState == ReiAnixConsumptionState.COMPLETED ||
            consumptionState == ReiAnixConsumptionState.WATCHED

    val isWatched: Boolean
        get() = watched == true || isCompleted

    /** Presentation-only progress fraction for the fixed progress slot in each card. */
    val progressFraction: Float
        get() {
            val duration = durationSeconds?.takeIf { it.isFinite() && it > 0.0 } ?: return 0f
            val progress = (progressSeconds ?: 0.0).coerceAtLeast(0.0)
            return (progress / duration).coerceIn(0.0, 1.0).toFloat()
        }

    val progressPercent: Int?
        get() = durationSeconds
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { (progressFraction * 100.0).toInt() }

    /**
     * Single Compose presentation label derived only from the canonical
     * persisted consumption state/availability. It never becomes state of its own.
     */
    val playbackActionLabel: String
        get() = when {
            !isPlayable -> "Indisponível"
            isCompleted -> "Reassistir"
            consumptionState == ReiAnixConsumptionState.IN_PROGRESS -> "Continuar"
            else -> "Assistir"
        }

    /**
     * Playback remains owned by the existing Python/Android bridge. This is
     * only a presentation guard for obviously unavailable local media.
     */
    val isPlayable: Boolean
        get() = !media.reference.isNullOrBlank() &&
            media.availability !in setOf(
                ReiAnixMediaAvailability.MISSING,
                ReiAnixMediaAvailability.SCOPE_UNAVAILABLE,
                ReiAnixMediaAvailability.VOLUME_UNAVAILABLE,
            )

    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: fileName
}

@Immutable
data class ReiAnixContinueWatchingUiModel(
    val episodeId: Long,
    val animeId: Long,
    val animeTitle: String,
    val seasonNumber: Int?,
    val number: Double?,
    val title: String?,
    val fileName: String,
    val progressSeconds: Double?,
    val durationSeconds: Double?,
    val artwork: ReiAnixArtworkUiModel?,
) {
    val stableKey: String
        get() = "episode:" + episodeId

    val displayTitle: String
        get() = title?.takeIf { it.isNotBlank() } ?: fileName
}

@Immutable
data class ReiAnixSeasonUiModel(
    /** Seasons have no independent SQLite ID in the current source projection. */
    val animeId: Long,
    val number: Int?,
    val title: String,
    val episodes: List<ReiAnixEpisodeUiModel>,
) {
    /**
     * Stable UI identity derived only from canonical season data.
     *
     * The season number is the strongest existing identity. When it is not
     * available, the normalized title is retained as the semantic identity
     * while the canonical episode-ID signature disambiguates duplicate titles.
     * If both number and title are missing, the episode-ID signature is the
     * only available deterministic discriminator.
     *
     * Episode IDs are sorted before signing so the identity never depends on
     * the current season/episode ordering in the Compose tree.
     */
    val stableKey: String
        get() {
            val normalizedTitle = title
                .trim()
                .lowercase()
                .replace(Regex("\\s+"), " ")
                .takeIf { it.isNotEmpty() }

            val episodeSignature = episodes
                .asSequence()
                .map { it.id }
                .sorted()
                .joinToString(separator = "-")
                .ifBlank { "empty" }

            return buildString {
                append("anime:")
                append(animeId)
                append(":season:")

                when {
                    number != null -> {
                        append("number:")
                        append(number)
                    }

                    normalizedTitle != null -> {
                        append("title:")
                        append(normalizedTitle)
                        append(":episodes:")
                        append(episodeSignature)
                    }

                    else -> {
                        append("episodes:")
                        append(episodeSignature)
                    }
                }
            }
        }
}

// Deliberately not @Immutable: this large model contains nested episode lists.
// With Kotlin 2.2's strong skipping, Compose compares an unchanged item by
// instance identity instead of walking its entire episode tree for each grid
// recomposition. Canonical projection changes still supply a new instance.
data class ReiAnixAnimeUiModel(
    val id: Long,
    val title: String,
    val year: Int?,
    val genres: List<ReiAnixGenreUiModel>,
    val favorite: Boolean,
    val mediaKind: ReiAnixMediaKind,
    val artwork: ReiAnixArtworkUiModel?,
    val metadataAvailability: ReiAnixMetadataAvailability,
    val presentationState: ReiAnixPresentationState = ReiAnixPresentationState.METADATA_MISSING,
    val seasons: List<ReiAnixSeasonUiModel>,
    val specials: List<ReiAnixEpisodeUiModel>,
    val mediaFiles: List<ReiAnixEpisodeUiModel>,
    val playbackTargetEpisodeId: Long? = null,
    /** Source score in the library metadata (0..100), when actually stored. */
    val score: Double? = null,
    /** Canonical local-library timestamps used only for existing sort semantics. */
    val addedAt: Double? = null,
    val lastPlayedAt: Double? = null,
    val pinned: Boolean = false,
    // Editorial metadata comes from the existing SQLite/AniList-derived projection.
    // Defaults keep older library screens source-compatible.
    val description: String? = null,
    val romajiTitle: String? = null,
    val englishTitle: String? = null,
    val nativeTitle: String? = null,
    /** Persisted alternate titles used by the canonical local search projection. */
    val aliases: List<String> = emptyList(),
    /** Existing local user tags; presentation only and never a second source of truth. */
    val userTags: List<String> = emptyList(),
    /** Existing local note; searchable only because it is already canonical library data. */
    val personalNote: String? = null,
    val status: String? = null,
    val format: String? = null,
    val durationMinutes: Int? = null,
    val studio: String? = null,
    val seasonLabel: String? = null,
    /** Episode count announced by stored metadata; never inferred from local files. */
    val announcedEpisodeCount: Int? = null,
    val aniListId: Int? = null,
) {
    val stableKey: String
        get() = "anime:" + id

    /**
     * Flattened once per immutable anime instance. The previous computed getter
     * allocated a new list every time cards, filters and projections queried it.
     */
    private val flattenedEpisodes: List<ReiAnixEpisodeUiModel> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        buildList {
            seasons.forEach { season -> addAll(season.episodes) }
            addAll(specials)
            addAll(mediaFiles)
        }
    }

    val contentEpisodes: List<ReiAnixEpisodeUiModel>
        get() = flattenedEpisodes

    private val episodesById by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        // Preserve first match semantics of the old linear lookup.
        buildMap<Long, ReiAnixEpisodeUiModel> {
            for (episode in contentEpisodes) if (!containsKey(episode.id)) put(episode.id, episode)
        }
    }

    internal fun episodeById(id: Long): ReiAnixEpisodeUiModel? = episodesById[id]

    internal val libraryCard by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { toLibraryCard() }

    // Materialize each summary once for an immutable canonical anime; changed
    // IDs receive new instances, while other entries reuse the same summaries.
    internal val continueWatchingEntries: List<Pair<Double, ReiAnixContinueWatchingUiModel>> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val playable = when (mediaKind) {
            ReiAnixMediaKind.VIDEO -> contentEpisodes.asSequence()
            ReiAnixMediaKind.MOVIE -> mediaFiles.asSequence()
            else -> seasons.asSequence().flatMap { it.episodes.asSequence() }
        }
        playable.filter {
            it.consumptionState == ReiAnixConsumptionState.IN_PROGRESS &&
                it.media.availability == ReiAnixMediaAvailability.AVAILABLE
        }.map { episode ->
            (episode.lastPlayedAt ?: 0.0) to ReiAnixContinueWatchingUiModel(
                episodeId = episode.id, animeId = id, animeTitle = title,
                seasonNumber = episode.seasonNumber, number = episode.number,
                title = episode.title, fileName = episode.fileName,
                progressSeconds = episode.progressSeconds, durationSeconds = episode.durationSeconds,
                artwork = episode.artwork,
            )
        }.toList()
    }

    internal val homeCard: ReiAnixHomeAnimeUiModel by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val target = playbackTargetEpisodeId?.let(::episodeById)
        ReiAnixHomeAnimeUiModel(
            id = id, title = title, year = year, genres = genres, favorite = favorite,
            mediaKind = mediaKind, artwork = artwork, presentationState = presentationState,
            playbackTargetEpisodeId = playbackTargetEpisodeId,
            availableContentCount = availableContentCount,
            playbackActionLabel = target?.playbackActionLabel ?: "Assistir",
            isWatching = isWatching, score = score, addedAt = addedAt, lastPlayedAt = lastPlayedAt,
            pinned = pinned, description = description, status = status, format = format, studio = studio,
            localVideoDurationSeconds = localVideoDurationSeconds,
            latestUnwatchedEpisodeAt = if (mediaKind == ReiAnixMediaKind.MOVIE || mediaKind == ReiAnixMediaKind.VIDEO) null else
                seasons.asSequence().flatMap { it.episodes.asSequence() }
                    .filter { it.media.availability == ReiAnixMediaAvailability.AVAILABLE && !it.isWatched }
                    .mapNotNull { it.modifiedAt?.takeIf { time -> time.isFinite() && time > 0.0 } }
                    .map { if (it > 100_000_000_000.0) it / 1000.0 else it }.maxOrNull(),
        )
    }

    // The Home, Library, filters and counters access these getters repeatedly.
    // Cache their immutable per-anime result in one pass instead of scanning
    // episodes three separate times for every unrelated state emission.
    private data class EpisodeSummary(
        val availableCount: Int,
        val isWatching: Boolean,
        val isCompleted: Boolean,
        val hasWatchedEpisode: Boolean,
        val resumeProgress: Float?,
    )

    private val episodeSummary: EpisodeSummary by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val episodes = contentEpisodes
        var availableCount = 0
        var watching = false
        var completed = episodes.isNotEmpty()
        var watched = false
        var resumeProgress: Float? = null
        for (episode in episodes) {
            if (episode.media.availability == ReiAnixMediaAvailability.AVAILABLE) {
                availableCount++
            }
            if (episode.consumptionState == ReiAnixConsumptionState.IN_PROGRESS) {
                watching = true
            }
            if (episode.isWatched) watched = true
            if (resumeProgress == null && !episode.isCompleted) {
                episode.progressFraction.takeIf { it > 0f }?.let { resumeProgress = it }
            }
            if (episode.media.availability == ReiAnixMediaAvailability.MISSING ||
                episode.media.availability == ReiAnixMediaAvailability.SCOPE_UNAVAILABLE ||
                episode.media.availability == ReiAnixMediaAvailability.VOLUME_UNAVAILABLE ||
                !episode.isCompleted
            ) completed = false
        }
        EpisodeSummary(availableCount, watching, completed, watched, resumeProgress)
    }

    val availableContentCount: Int
        get() = episodeSummary.availableCount

    val localVideoDurationSeconds: Double?
        get() = if (mediaKind == ReiAnixMediaKind.VIDEO) contentEpisodes.firstOrNull()?.durationSeconds
            ?.takeIf { it.isFinite() && it > 0.0 } else null

    val episodeCountLabel: String
        get() = if (mediaKind == ReiAnixMediaKind.VIDEO) {
            if (availableContentCount == 1) "1 vídeo" else "$availableContentCount vídeos"
        } else when (availableContentCount) {
            1 -> "1 episódio"
            else -> "$availableContentCount episódios"
        }

    val isWatching: Boolean
        get() = episodeSummary.isWatching

    val isCompleted: Boolean
        get() = episodeSummary.isCompleted

    /** Cached card flags; avoids walking every episode again while grid cards enter composition. */
    val hasWatchedEpisode: Boolean
        get() = episodeSummary.hasWatchedEpisode

    val resumeProgressFraction: Float?
        get() = episodeSummary.resumeProgress
}

@Immutable
data class ReiAnixHomeAnimeUiModel(
    val id: Long,
    val title: String,
    val year: Int?,
    val genres: List<ReiAnixGenreUiModel>,
    val favorite: Boolean,
    val mediaKind: ReiAnixMediaKind,
    val artwork: ReiAnixArtworkUiModel?,
    val presentationState: ReiAnixPresentationState = ReiAnixPresentationState.METADATA_MISSING,
    val playbackTargetEpisodeId: Long?,
    val availableContentCount: Int,
    val playbackActionLabel: String = "Assistir",
    val isWatching: Boolean = false,
    val score: Double? = null,
    val addedAt: Double? = null,
    val lastPlayedAt: Double? = null,
    val pinned: Boolean = false,
    val description: String? = null,
    val status: String? = null,
    val format: String? = null,
    val studio: String? = null,
    val latestUnwatchedEpisodeAt: Double? = null,
    val localVideoDurationSeconds: Double? = null,
) {
    val stableKey: String
        get() = "anime:" + id
}
