package com.reianix.reianix_local.data.anilist

import com.reianix.reianix_local.data.media.MediaTitleNormalizer
import com.reianix.reianix_local.data.sqlite.ReiAnixAnimeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixEpisodeRecord
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/** Local evidence shared by AniList and Kitsu; query variants never prove identity. */
internal object CatalogTitleRecognition {
    private val yearSuffix = Regex("""\s*(?:\(((?:19|20)\d{2})\)|\[((?:19|20)\d{2})\]|\s+((?:19|20)\d{2}))\s*$""")
    private val yearInFile = Regex("""[\[(]((?:19|20)\d{2})[\])]""")
    private val level = Regex("""(?i)\b(?:n[ií]vel|level|lv\.?)\s*(\d{1,5})\b""")
    private val nameAndLevel = Regex("""(?i)([\p{L}\d]+(?:[- ](?:kun|chan|san|sama))?)\s+(?:n[ií]vel|level|lv\.?)\s*(\d{1,5})\b""")
    private val portuguese = Regex("""(?i)\b(?:minha|meu|minhas|meus|hist[oó]ria|amor|n[ií]vel|mundo|garota|garoto|reencarna[çc][ãa]o|di[aá]rios|aventuras|irm[ãa]o|irm[ãa]|princesa|her[oó]i|vila|casamento|fam[ií]lia|dos|das|uma|um|com|não|cavaleiro|feiticeiro|dem[oô]nio|escola|temporada)\b""")
    private val generic = setOf("arquivo nao identificado", "unknown", "sem titulo", "video", "videos", "anime", "animes", "download", "downloads", "pasta", "folder", "episodio", "episode", "home", "storage", "internal", "android", "adm")
    private val stop = generic + setOf("a","o","as","os","de","da","do","das","dos","um","uma","com","em","no","na","the","of","and","with","at","in","to","my","love","story","historia","amor","minha","meu","season","temporada","level","nivel","lv","kun","chan","san","sama","suru","wo","wa","ga","koi")
    private fun plain(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
        .replace(Regex("""\p{M}+"""), "").lowercase(Locale.ROOT)
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
    internal fun key(value: String): String =
        plain(level.replace(yearSuffix.replace(value.trim(), " "), "lv$1")).replace(" ", "")

    internal fun usableTitle(value: String): Boolean {
        val normalized = plain(value)
        return normalized.length in 3..120 && normalized !in generic &&
            normalized.any(Char::isLetter) && !Regex("""(?i)^(?:e|ep|s|episodio|episode)\s*\d+$""").matches(normalized)
    }

    internal fun variants(value: String): List<String> {
        if (!usableTitle(value)) return emptyList()
        val cleaned = yearSuffix.replace(value, " ").trim()
        val leveled = level.replace(cleaned, "Lv$1")
        val compact = nameAndLevel.find(cleaned)?.let {
            it.groupValues[1] + " Lv" + it.groupValues[2]
        }
        return (listOfNotNull(value.trim(), cleaned, leveled, compact) + MediaTitleNormalizer.searchTitleVariants(cleaned))
            .filter(::usableTitle).distinctBy(MediaTitleNormalizer::normalizeTitle)
    }

    internal data class Evidence(
        val titles: List<String>,
        val year: Int?,
        val duration: Double?,
        val count: Int,
        val translated: String? = null,
    ) {
        fun queries(limit: Int = 6): List<String> =
            titles.flatMap(::variants).distinctBy(MediaTitleNormalizer::normalizeTitle).take(limit)
        fun translationInput(): String? = titles.firstOrNull { portuguese.containsMatchIn(it) }
            ?.let { yearSuffix.replace(it, " ").trim() }
    }

    fun evidence(local: ReiAnixAnimeRecord, episodes: List<ReiAnixEpisodeRecord>): Evidence {
        val parsed = explicitAniListLocalEvidence(episodes)
        val independent = parsed.fileTitles.filter(::usableTitle)
        val localTitle = local.lookupTitle.takeIf(::usableTitle)
        val titles = (independent + listOfNotNull(localTitle) + parsed.titles.filter(::usableTitle) +
            if (local.anilistMatchManual == true) listOfNotNull(local.title, local.english, local.romaji, local.nativeTitle) else emptyList())
            .distinctBy(::key).take(8)
        val rawYears = episodes.asSequence().filter { it.missing != true }.take(8)
            .flatMap { yearInFile.findAll(it.fileName).map { match -> match.groupValues[1].toInt() } }.toSet()
        val titleYears = titles.flatMap { title -> yearSuffix.findAll(title).mapNotNull { match ->
            match.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.toIntOrNull()
        }.toList() }.toSet()
        return Evidence(titles, (rawYears + titleYears).singleOrNull(), parsed.durationMinutes, parsed.episodeCount)
    }

    private fun distinctive(value: String): Set<String> = plain(level.replace(value, "lv$1"))
        .split(" ").filter { it.length >= 4 && it !in stop && it.any(Char::isLetter) }.toSet()
    private fun levelNumber(value: String): String? = level.find(value)?.groupValues?.get(1)

    fun score(evidence: Evidence, titles: List<String>, year: Int?, duration: Int?, format: String?): Double? {
        if (evidence.titles.isEmpty() || titles.isEmpty()) return null
        if (evidence.year != null && year != null && evidence.year != year) return null
        val localDuration = evidence.duration
        val closeDuration = localDuration != null && duration != null && abs(localDuration - duration) <= 5.0
        val sameYear = evidence.year != null && evidence.year == year
        if (localDuration != null && duration != null && localDuration >= 8 &&
            abs(localDuration - duration) >= maxOf(10.0, localDuration * 0.45)) return null
        if (format.equals("MUSIC", true) && (evidence.count >= 2 || (localDuration ?: 0.0) >= 10)) return null
        val keys = titles.filter(::usableTitle).map(::key).filter(String::isNotEmpty).toSet()
        if (evidence.titles.any { key(it) in keys })
            return (0.94 + (if (sameYear) 0.03 else 0.0) + (if (closeDuration) 0.03 else 0.0)).coerceAtMost(1.0)
        if (evidence.translated?.let { key(it) in keys } == true && (sameYear || closeDuration))
            return if (sameYear && closeDuration) 0.98 else 0.91
        if (sameYear && closeDuration && evidence.titles.any { local ->
                val n = levelNumber(local) ?: return@any false
                titles.any { remote -> levelNumber(remote) == n &&
                    distinctive(local).intersect(distinctive(remote)).any { it.length >= 4 && !it.startsWith("lv") } }
            }) return 0.93
        return null
    }

    fun <T> rank(evidence: Evidence, candidates: Collection<T>, titles: (T) -> List<String>,
                 year: (T) -> Int?, duration: (T) -> Int?, format: (T) -> String?): List<Pair<T, Double>> =
        candidates.mapNotNull { candidate ->
            score(evidence, titles(candidate), year(candidate), duration(candidate), format(candidate))
                ?.let { candidate to it }
        }.sortedByDescending { it.second }

    fun <T> unique(ranked: List<Pair<T, Double>>): T? {
        val best = ranked.firstOrNull() ?: return null
        return best.first.takeIf { best.second - (ranked.getOrNull(1)?.second ?: 0.0) >= 0.05 }
    }
}
