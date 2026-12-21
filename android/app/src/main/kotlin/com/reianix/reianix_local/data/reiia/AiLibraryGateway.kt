package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
import com.reianix.reianix_local.data.sqlite.ReiAnixAnimeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixEpisodeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryQueryResult
import com.reianix.reianix_local.ui.model.ReiAnixContinueWatchingUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLibraryPresentationUiState
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

data class AiCounts(
    val animes: Int, val availableEpisodes: Int, val favorites: Int,
    val watching: Int, val scanInProgress: Boolean,
)

data class AiContinueItem(val card: AiAnimeCard, val where: String)
data class AiDetails(
    val card: AiAnimeCard, val synopsis: String?, val statusLabel: String?,
    val personalRating: String?, val available: Int, val watched: Int,
    val remaining: Int, val nextLabel: String?, val missingNumbers: List<String>,
    val seasons: List<Int>,
)
data class AiFavorites(val cards: List<AiAnimeCard>, val collections: List<Pair<String, Int>>)
data class AiCollector(
    val level: Int, val xp: Int, val xpToNext: Int,
    val unlocked: Int, val total: Int, val next: List<String>,
    val episodesCompleted: Int, val animesCompleted: Int,
)

/**
 * As 7 consultas internas somente leitura da fase 1 (juiz §6). Interface
 * interna do código local — nunca ferramentas expostas a um modelo.
 * Nenhuma função de escrita é alcançável daqui; loadJourney() só é chamado
 * em colecionador(), sob pergunta explícita de conquistas/nível.
 */
class AiLibraryGateway(
    private val deps: ReiAnixAppDependencies,
    private val presentation: () -> ReiAnixLibraryPresentationUiState,
    private val continueWatching: () -> List<ReiAnixContinueWatchingUiModel>,
) {
    // 1) contagens
    suspend fun contagens(): AiResult<AiCounts> = guard {
        val p = presentation()
        val watching = when (val r = deps.libraryQueryService.searchAnime("", watchingOnly = true, limit = 1)) {
            is ReiAnixLibraryQueryResult.Success -> r.value.totalCount
            is ReiAnixLibraryQueryResult.Empty -> 0
            else -> return@guard AiResult.Failure(UNAVAILABLE)
        }
        AiResult.Ok(AiCounts(p.animeCount, p.availableEpisodeCount, p.favoriteCount, watching, p.scanInProgress))
    }

    // 2) continuar + histórico recente
    suspend fun continuarEHistorico(limit: Int = 5): AiResult<List<AiContinueItem>> = guard {
        val items = continueWatching().take(limit.coerceIn(1, 10)).map { cw ->
            val where = buildString {
                cw.seasonNumber?.let { append("T").append(it).append(" ") }
                cw.number?.let { append("E").append(formatNumber(it)) }
                val remaining = remainingLabel(cw.progressSeconds, cw.durationSeconds)
                if (remaining != null) append(" · faltam ").append(remaining)
            }.trim().ifBlank { "Em andamento" }
            AiContinueItem(
                AiAnimeCard(
                    animeId = cw.animeId, title = cw.animeTitle, detail = where,
                    progressFraction = fraction(cw.progressSeconds, cw.durationSeconds),
                    coverPath = cw.artwork?.localPath,
                ), where,
            )
        }
        if (items.isEmpty()) {
            // Histórico: episódios reproduzidos recentemente (sem horários crus).
            when (val r = deps.libraryQueryService.recentlyPlayed(limit.coerceIn(1, 10))) {
                is ReiAnixLibraryQueryResult.Success -> {
                    val seen = linkedMapOf<Long, AiContinueItem>()
                    for (ep in r.value) {
                        if (ep.animeId in seen) continue
                        val anime = anime(ep.animeId) ?: continue
                        val where = "T${ep.season} E${ep.number?.let(::formatNumber) ?: "?"}"
                        seen[ep.animeId] = AiContinueItem(card(anime, where, fraction(ep.progress, ep.duration)), where)
                    }
                    if (seen.isEmpty()) AiResult.Empty("Você ainda não começou nenhum anime por aqui.")
                    else AiResult.Ok(seen.values.toList())
                }
                is ReiAnixLibraryQueryResult.Empty ->
                    AiResult.Empty("Você ainda não começou nenhum anime por aqui.")
                else -> AiResult.Failure(UNAVAILABLE)
            }
        } else AiResult.Ok(items)
    }

    // 3) buscar (busca existente + tolerância a apelido/erro sobre títulos locais)
    suspend fun buscar(term: String, limit: Int = 6): AiResult<List<AiAnimeCard>> = guard {
        val clean = term.trim().take(80)
        if (clean.isBlank()) return@guard AiResult.Empty("Me diz um pedaço do nome que eu procuro na sua biblioteca.")
        when (val r = deps.libraryQueryService.searchAnime(clean, limit = limit.coerceIn(1, 10))) {
            is ReiAnixLibraryQueryResult.Success -> {
                val cards = r.value.animeIds.mapNotNull { anime(it) }.map { card(it) }
                if (cards.isEmpty()) fuzzy(clean, limit) else AiResult.Ok(cards)
            }
            is ReiAnixLibraryQueryResult.Empty -> fuzzy(clean, limit)
            else -> AiResult.Failure(UNAVAILABLE)
        }
    }

    // 4) detalhes + progresso
    suspend fun detalhesEProgresso(animeId: Long): AiResult<AiDetails> = guard {
        val anime = anime(animeId) ?: return@guard AiResult.Empty("Esse anime não está mais na sua biblioteca.")
        val episodes = when (val r = deps.libraryQueryService.episodesForAnime(animeId)) {
            is ReiAnixLibraryQueryResult.Success -> r.value.filter { it.missing != true }
            is ReiAnixLibraryQueryResult.Empty -> emptyList()
            else -> return@guard AiResult.Failure(UNAVAILABLE)
        }
        val personal = runCatching { deps.personalAnimeService.load(animeId) }.getOrNull()
        val watched = episodes.count { isWatched(it) }
        val next = episodes.firstOrNull { !isWatched(it) }
        val present = episodes.mapNotNull { it.number?.roundToInt() }.toSet()
        val max = present.maxOrNull() ?: 0
        val missing = if (max in 2..500) (1..max).filter { it !in present }.take(12).map { it.toString() }
            else emptyList()
        AiResult.Ok(
            AiDetails(
                card = card(anime),
                synopsis = anime.description?.takeIf { it.isNotBlank() }?.take(600),
                statusLabel = personal?.status?.label,
                personalRating = personal?.ratingTenths?.let { String.format(Locale("pt", "BR"), "%.1f", it / 10.0) },
                available = episodes.size, watched = watched,
                remaining = (episodes.size - watched).coerceAtLeast(0),
                nextLabel = next?.let { "T${it.season} E${it.number?.let(::formatNumber) ?: "?"}" },
                missingNumbers = missing,
                seasons = episodes.map { it.season }.distinct().sorted(),
            ),
        )
    }

    // 5) favoritos + coleções
    suspend fun favoritosEColecoes(limit: Int = 8): AiResult<AiFavorites> = guard {
        val favs = when (val r = deps.personalListService.list()) {
            is com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Success -> r.value
            else -> return@guard AiResult.Failure(UNAVAILABLE)
        }
        val cards = favs.take(limit.coerceIn(1, 12)).mapNotNull { anime(it.animeId) }
            .map { card(it, "Na Minha Lista") }
        val collections = runCatching { deps.personalCollectionsRepository.load() }
            .getOrDefault(emptyList()).take(12).map { it.name.take(60) to it.animeIds.size }
        AiResult.Ok(AiFavorites(cards, collections))
    }

    // 6) recomendar (recommendLocal com semente e/ou gênero; só biblioteca)
    suspend fun recomendar(seedAnimeId: Long?, genre: String?, shortOnly: Boolean, limit: Int = 4): AiResult<List<AiAnimeCard>> = guard {
        val cap = limit.coerceIn(1, 8)
        if (seedAnimeId != null) {
            val recs = runCatching { deps.personalAnimeService.recommendLocal(seedAnimeId, cap) }
                .getOrElse { return@guard AiResult.Failure(UNAVAILABLE) }
            val cards = recs.mapNotNull { rec -> anime(rec.animeId)?.let { card(it, rec.reason.take(90)) } }
            return@guard if (cards.isEmpty()) AiResult.Empty("Não achei nada parecido o bastante na sua biblioteca.")
            else AiResult.Ok(cards)
        }
        val page = when (val r = deps.libraryQueryService.searchAnime(
            "", genreKey = genre?.takeIf { it.isNotBlank() }, limit = 40,
        )) {
            is ReiAnixLibraryQueryResult.Success -> r.value.animeIds
            is ReiAnixLibraryQueryResult.Empty -> return@guard AiResult.Empty(
                if (genre.isNullOrBlank()) "Sua biblioteca ainda está vazia para eu recomendar."
                else "Não achei $genre na sua biblioteca.",
            )
            else -> return@guard AiResult.Failure(UNAVAILABLE)
        }
        var records = page.mapNotNull { anime(it) }
        if (shortOnly) {
            // "Curto" = poucos episódios disponíveis, dito assim — sem duração inventada.
            val withCount = records.map { rec ->
                val count = when (val r = deps.libraryQueryService.episodesForAnime(rec.id)) {
                    is ReiAnixLibraryQueryResult.Success -> r.value.count { it.missing != true }
                    else -> Int.MAX_VALUE
                }
                rec to count
            }.filter { it.second in 1..14 }.sortedBy { it.second }
            records = withCount.map { it.first }
            val cards = withCount.take(cap).map { (rec, count) ->
                card(rec, "$count episódios disponíveis" + (genre?.let { " · $it" } ?: ""))
            }
            return@guard if (cards.isEmpty()) AiResult.Empty("Não achei um curto assim na sua biblioteca.")
            else AiResult.Ok(cards)
        }
        val cards = records
            .sortedWith(compareByDescending<ReiAnixAnimeRecord> { it.score ?: 0 }.thenBy { it.title.lowercase() })
            .take(cap).map { card(it, genre?.let { g -> "Gênero: $g" }) }
        if (cards.isEmpty()) AiResult.Empty("Sua biblioteca ainda está vazia para eu recomendar.")
        else AiResult.Ok(cards)
    }

    // 7) colecionador — SOMENTE sob pergunta explícita (loadJourney reconcilia
    // preferências de progressão, mesmo efeito de abrir a tela do Colecionador).
    suspend fun colecionador(): AiResult<AiCollector> = guard {
        val journey = runCatching { deps.collectorJourneyService.loadJourney() }
            .getOrElse { if (it is CancellationException) throw it; return@guard AiResult.Failure(UNAVAILABLE) }
        val next = journey.achievements.filter { !it.unlocked && it.target > 0 }
            .sortedByDescending { it.progress.toDouble() / it.target.toDouble() }
            .take(3).map { "${it.title.take(60)} (${it.progress}/${it.target})" }
        AiResult.Ok(
            AiCollector(
                journey.level, journey.xp, journey.xpToNext,
                journey.achievementsUnlocked, journey.achievementsTotal, next,
                journey.episodesCompleted, journey.animesCompleted,
            ),
        )
    }

    suspend fun existe(animeId: Long): Boolean = anime(animeId) != null

    private suspend fun anime(id: Long): ReiAnixAnimeRecord? =
        when (val r = deps.libraryQueryService.animeById(id)) {
            is ReiAnixLibraryQueryResult.Success -> r.value
            else -> null
        }

    private suspend fun fuzzy(term: String, limit: Int): AiResult<List<AiAnimeCard>> {
        val needle = normalize(term)
        val scored = mutableListOf<Pair<Int, ReiAnixAnimeRecord>>()
        var offset = 0
        while (offset < 600) {
            val page = when (val r = deps.libraryQueryService.animePage(100, offset)) {
                is ReiAnixLibraryQueryResult.Success -> r.value.items
                else -> break
            }
            if (page.isEmpty()) break
            for (rec in page) {
                val titles = listOfNotNull(rec.title, rec.romaji, rec.english)
                val best = titles.maxOfOrNull { titleScore(needle, normalize(it)) } ?: 0
                if (best >= 45) scored += best to rec
            }
            offset += page.size
            if (page.size < 100) break
        }
        val cards = scored.sortedByDescending { it.first }.take(limit.coerceIn(1, 10))
            .map { card(it.second) }
        return if (cards.isEmpty()) AiResult.Empty("Não achei “$term” na sua biblioteca.")
        else AiResult.Ok(cards)
    }

    private fun card(rec: ReiAnixAnimeRecord, detail: String? = null, progress: Float? = null): AiAnimeCard {
        val genres = parseGenres(rec.genresJson)
        return AiAnimeCard(
            animeId = rec.id,
            title = rec.title.take(120),
            year = rec.year,
            genres = genres.take(3),
            scoreLabel = rec.score?.takeIf { it > 0 }?.let {
                String.format(Locale("pt", "BR"), "★ %.1f", it / 10.0)
            },
            detail = detail,
            progressFraction = progress,
            favorite = rec.favorite == true,
            // Capa só local e respeitando a política de arte adulta existente.
            coverPath = rec.coverCache?.takeIf { it.isNotBlank() && !ReiAnixAdultArtworkPolicy.blocked(genres) },
        )
    }

    private suspend fun <T> guard(block: suspend () -> AiResult<T>): AiResult<T> = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        AiResult.Failure(UNAVAILABLE)
    }

    companion object {
        const val UNAVAILABLE =
            "Não consegui consultar sua biblioteca agora. Isso não quer dizer que ela esteja vazia; tenta de novo em instantes."

        fun normalize(value: String): String = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "").replace("[^a-z0-9 ]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ").trim()

        fun parseGenres(raw: String?): List<String> = runCatching {
            val array = JSONArray(raw ?: "[]")
            buildList {
                for (i in 0 until array.length()) {
                    val g = array.optString(i).trim()
                    if (g.isNotBlank()) add(g.take(40))
                }
            }
        }.getOrDefault(emptyList())

        fun formatNumber(value: Double): String =
            if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
            else String.format(Locale("pt", "BR"), "%.1f", value)

        fun fraction(progress: Double?, duration: Double?): Float? {
            val d = duration?.takeIf { it > 0 } ?: return null
            val p = progress?.takeIf { it >= 0 } ?: return null
            return (p / d).toFloat().coerceIn(0f, 1f)
        }

        fun remainingLabel(progress: Double?, duration: Double?): String? {
            val d = duration?.takeIf { it > 0 } ?: return null
            val p = progress ?: return null
            val remaining = (d - p).coerceAtLeast(0.0)
            val minutes = (remaining / 60).roundToInt()
            return if (minutes >= 1) "$minutes min" else "menos de 1 min"
        }

        fun isWatched(ep: ReiAnixEpisodeRecord): Boolean {
            if (ep.watched == true) return true
            val d = ep.duration?.takeIf { it > 0 } ?: return false
            val p = ep.progress ?: return false
            return p / d >= 0.90
        }

        private fun titleScore(needle: String, title: String): Int {
            if (needle.isBlank() || title.isBlank()) return 0
            if (title.contains(needle)) return 100
            val needleTokens = needle.split(" ").filter { it.length >= 3 }
            if (needleTokens.isEmpty()) return 0
            val titleTokens = title.split(" ")
            var hits = 0
            for (token in needleTokens) {
                if (titleTokens.any { it == token || it.startsWith(token) || levenshtein(it, token) <= 1 }) hits++
            }
            return hits * 100 / needleTokens.size
        }

        private fun levenshtein(a: String, b: String): Int {
            if (kotlin.math.abs(a.length - b.length) > 2) return 99
            var previous = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val current = IntArray(b.length + 1); current[0] = i
                for (j in 1..b.length) {
                    current[j] = minOf(
                        previous[j] + 1, current[j - 1] + 1,
                        previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1,
                    )
                }
                previous = current
            }
            return previous[b.length]
        }
    }
}
