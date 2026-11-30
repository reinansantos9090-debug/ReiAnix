package com.reianix.reianix_local.ui.home

import androidx.compose.runtime.Immutable
import com.reianix.reianix_local.data.organize.ReiAnixGenreNames
import com.reianix.reianix_local.data.organize.normalizeReiAnixGenre
import com.reianix.reianix_local.ui.model.ReiAnixHomeAnimeUiModel
import com.reianix.reianix_local.ui.model.ReiAnixMediaKind
import java.util.Locale

/** Ranked Home membership, independent of card artwork and other display values. */
@Immutable
class ReiAnixHomeSections internal constructor(
    internal val heroIds: List<Long>,
    internal val newEpisodePreviewIds: List<Long>,
    internal val newEpisodeIds: List<Long>,
    internal val recentlyAddedIds: List<Long>,
    internal val availableIds: List<Long>,
    internal val recentlyWatchedIds: List<Long>,
    internal val favoriteIds: List<Long>,
    internal val airingIds: List<Long>,
    internal val topRatedIds: List<Long>,
    internal val recommendedIds: List<Long>,
    internal val genreSections: List<HomeGenreSectionPreview>,
    internal val movieIds: List<Long>,
    private val projectedAtSeconds: Double,
    private val nextNewEpisodeAtSeconds: Double,
    private val nextNewEpisodeExpirySeconds: Double,
) {
    /** The recency window includes both endpoints. Recheck when reusing a projection. */
    internal fun hasCurrentNewEpisodes(nowSeconds: Double = System.currentTimeMillis() / 1000.0): Boolean =
        nowSeconds >= projectedAtSeconds &&
            nowSeconds < nextNewEpisodeAtSeconds &&
            nowSeconds <= nextNewEpisodeExpirySeconds
}

private const val HOME_PREVIEW_LIMIT = 12
private const val NEW_EPISODE_WINDOW_SECONDS = 30 * 86_400.0

private val airingHomeStatuses = setOf(
    "RELEASING", "CURRENT", "AIRING", "CURRENTLY_AIRING", "EM_LANÇAMENTO", "EM_EXIBIÇÃO",
)

internal fun buildReiAnixHomeSections(animes: List<ReiAnixHomeAnimeUiModel>): ReiAnixHomeSections {
    val heroIds = if (animes.isEmpty()) {
        emptyList()
    } else {
        val featured = selectFeaturedAnime(animes)
        listOf(featured.id) + animes.asSequence()
            .filter { it.id != featured.id }
            .take(5)
            .map { it.id }
            .toList()
    }
    val now = System.currentTimeMillis() / 1000.0
    var nextNewEpisodeAt = Double.POSITIVE_INFINITY
    var nextNewEpisodeExpiry = Double.POSITIVE_INFINITY
    val newEpisodeIds = animes.asSequence()
        .filter { anime ->
            val timestamp = anime.latestUnwatchedEpisodeAt ?: return@filter false
            when {
                !timestamp.isFinite() -> false
                timestamp > now -> {
                    nextNewEpisodeAt = minOf(nextNewEpisodeAt, timestamp)
                    false
                }
                timestamp >= now - NEW_EPISODE_WINDOW_SECONDS -> {
                    nextNewEpisodeExpiry = minOf(nextNewEpisodeExpiry, timestamp + NEW_EPISODE_WINDOW_SECONDS)
                    true
                }
                else -> false
            }
        }
        .distinctBy { it.id }
        .sortedByDescending { it.latestUnwatchedEpisodeAt }
        .map { it.id }
        .toList()
    val available = topHomeItems(
        animes.asSequence().filter { it.availableContentCount > 0 }.distinctBy { it.id },
        compareByDescending<ReiAnixHomeAnimeUiModel> { it.isWatching }
            .thenByDescending { it.lastPlayedAt ?: Double.NEGATIVE_INFINITY }
            .thenByDescending { it.addedAt ?: Double.NEGATIVE_INFINITY }
            .thenBy { it.title.trim().lowercase() },
    )
    val topRated = topHomeItems(
        animes.asSequence().filter { (it.score ?: 0.0) > 0.0 }.distinctBy { it.id },
        compareByDescending<ReiAnixHomeAnimeUiModel> { it.score ?: 0.0 },
    )
    return ReiAnixHomeSections(
        heroIds = heroIds,
        newEpisodePreviewIds = newEpisodeIds.take(HOME_PREVIEW_LIMIT),
        newEpisodeIds = newEpisodeIds,
        recentlyAddedIds = buildRecentlyAddedItems(animes).map { it.id },
        availableIds = available.map { it.id },
        recentlyWatchedIds = buildRecentlyWatchedItems(animes).map { it.id },
        favoriteIds = animes.asSequence().filter { it.favorite }.map { it.id }.distinct().toList(),
        airingIds = animes.asSequence()
            .filter { it.status?.trim()?.uppercase(Locale.ROOT)?.replace(' ', '_') in airingHomeStatuses }
            .map { it.id }
            .distinct()
            .toList(),
        topRatedIds = topRated.map { it.id },
        recommendedIds = buildHomeRecommendations(animes).map { it.id },
        genreSections = buildHomeGenreSections(animes),
        movieIds = animes.asSequence()
            .filter { it.mediaKind == ReiAnixMediaKind.MOVIE }
            .map { it.id }
            .distinct()
            .toList(),
        projectedAtSeconds = now,
        nextNewEpisodeAtSeconds = nextNewEpisodeAt,
        nextNewEpisodeExpirySeconds = nextNewEpisodeExpiry,
    )
}

private val ReiAnixHomeAnimeUiModel.canFeaturePlayback: Boolean
    get() = playbackTargetEpisodeId != null && playbackActionLabel != "Indisponível"

internal fun ReiAnixHomeAnimeUiModel.sameHomeSectionInputs(other: ReiAnixHomeAnimeUiModel): Boolean =
    id == other.id &&
        title == other.title &&
        genres == other.genres &&
        favorite == other.favorite &&
        mediaKind == other.mediaKind &&
        canFeaturePlayback == other.canFeaturePlayback &&
        (availableContentCount > 0) == (other.availableContentCount > 0) &&
        isWatching == other.isWatching &&
        compareValues(score, other.score) == 0 &&
        compareValues(addedAt, other.addedAt) == 0 &&
        compareValues(lastPlayedAt, other.lastPlayedAt) == 0 &&
        pinned == other.pinned &&
        status == other.status &&
        compareValues(latestUnwatchedEpisodeAt, other.latestUnwatchedEpisodeAt) == 0

private fun selectFeaturedAnime(items: List<ReiAnixHomeAnimeUiModel>): ReiAnixHomeAnimeUiModel =
    items.firstOrNull {
        it.canFeaturePlayback
    }
        ?: items.firstOrNull { it.isWatching }
        ?: items.firstOrNull { it.favorite }
        ?: items.firstOrNull { it.pinned }
        ?: items.firstOrNull()
        ?: error("Home hero requested without library data")

/**
 * Maintain only the twelve best cards rather than sorting a full large catalog.
 * Original input order is retained for equal-ranked cards (stable sort semantics).
 */
private fun topHomeItems(
    items: Sequence<ReiAnixHomeAnimeUiModel>,
    comparator: Comparator<ReiAnixHomeAnimeUiModel>,
    limit: Int = HOME_PREVIEW_LIMIT,
): List<ReiAnixHomeAnimeUiModel> {
    data class Ranked(val anime: ReiAnixHomeAnimeUiModel, val index: Int)
    val order = Comparator<Ranked> { left, right ->
        val ranked = comparator.compare(left.anime, right.anime)
        if (ranked != 0) ranked else left.index.compareTo(right.index)
    }
    val top = java.util.PriorityQueue<Ranked>(limit, order.reversed())
    items.forEachIndexed { index, anime ->
        if (top.size < limit) {
            top.add(Ranked(anime, index))
        } else if (comparator.compare(anime, top.peek().anime) < 0) {
            // Allocate a wrapper only for cards that actually enter the top twelve.
            // Equal-ranked later cards never replace earlier cards.
            top.poll()
            top.add(Ranked(anime, index))
        }
    }
    return top.sortedWith(order).map { it.anime }
}

private fun buildRecentlyAddedItems(
    items: List<ReiAnixHomeAnimeUiModel>,
): List<ReiAnixHomeAnimeUiModel> =
    topHomeItems(
        items.asSequence().filter { it.addedAt?.isFinite() == true }.distinctBy { it.id },
        compareByDescending<ReiAnixHomeAnimeUiModel> { it.addedAt ?: Double.NEGATIVE_INFINITY }
            .thenBy { it.title.trim().lowercase() },
    )

private fun buildRecentlyWatchedItems(
    items: List<ReiAnixHomeAnimeUiModel>,
): List<ReiAnixHomeAnimeUiModel> =
    topHomeItems(
        items.asSequence()
            .filter { it.lastPlayedAt?.isFinite() == true && (it.lastPlayedAt ?: 0.0) > 0.0 }
            .distinctBy { it.id },
        compareByDescending<ReiAnixHomeAnimeUiModel> { it.lastPlayedAt ?: Double.NEGATIVE_INFINITY }
            .thenBy { it.title.trim().lowercase() },
    )

private fun buildHomeGenreSections(
    items: List<ReiAnixHomeAnimeUiModel>,
): List<HomeGenreSectionPreview> {
    data class MutableSection(
        val key: String,
        val title: String,
        val animeIds: LinkedHashSet<Long>,
    )

    val sections = linkedMapOf<String, MutableSection>()

    items.forEach { anime ->
        anime.genres.forEach { genre ->
            val title = genre.name.trim()
            if (title.isNotEmpty()) {
                val key = ReiAnixGenreNames.key(title)
                val section = sections.getOrPut(key) {
                    MutableSection(
                        key = key,
                        title = ReiAnixGenreNames.label(title),
                        animeIds = linkedSetOf(),
                    )
                }
                section.animeIds.add(anime.id)
            }
        }
    }

    return sections.values
        .sortedBy { normalizeReiAnixGenre(it.title) }
        .map { HomeGenreSectionPreview(it.key, it.title, it.animeIds.toList()) }
}

private fun buildHomeRecommendations(items: List<ReiAnixHomeAnimeUiModel>): List<ReiAnixHomeAnimeUiModel> {
    val liked = items.filter { it.favorite || it.isWatching || (it.lastPlayedAt ?: 0.0) > 0.0 }
    val likedIds = liked.mapTo(hashSetOf()) { it.id }
    val genreWeights = mutableMapOf<String, Int>()
    liked.forEach { anime ->
        anime.genres.map { ReiAnixGenreNames.key(it.name) }.distinct().forEach { key ->
            genreWeights[key] = (genreWeights[key] ?: 0) + if (anime.favorite) 2 else 1
        }
    }
    if (genreWeights.isEmpty()) return emptyList()
    val candidates = items.asSequence().filter { it.id !in likedIds && it.availableContentCount > 0 }
        .distinctBy { it.id }
        .map { anime ->
            anime to anime.genres.map { ReiAnixGenreNames.key(it.name) }.distinct().sumOf { genreWeights[it] ?: 0 }
        }.filter { it.second > 0 }
    return candidates.sortedWith(compareByDescending<Pair<ReiAnixHomeAnimeUiModel, Int>> { it.second }
        .thenByDescending { it.first.score ?: 0.0 }.thenBy { it.first.id })
        .take(HOME_PREVIEW_LIMIT).map { it.first }.toList()
}

internal data class HomeGenreSectionPreview(
    val key: String,
    val title: String,
    val animeIds: List<Long>,
)
