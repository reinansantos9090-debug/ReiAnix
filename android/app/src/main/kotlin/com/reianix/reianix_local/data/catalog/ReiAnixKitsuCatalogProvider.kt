package com.reianix.reianix_local.data.catalog

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/** Public Kitsu JSON:API reader. It never calls OAuth or write endpoints. */
class ReiAnixKitsuCatalogProvider(
    private val transport: ReiAnixCatalogGetTransport = HttpUrlConnectionReiAnixCatalogGetTransport(),
) : ReiAnixAnimeCatalogProvider {
    override val source: ReiAnixCatalogSource = ReiAnixCatalogSource.KITSU

    override suspend fun searchAnime(
        query: String,
        limit: Int,
    ): ReiAnixCatalogResult<List<ReiAnixCatalogAnime>> {
        val normalized = query.trim()
        if (normalized.isEmpty()) return ReiAnixCatalogResult.Success(emptyList())
        if (limit !in 1..20) {
            return ReiAnixCatalogResult.Failure(
                ReiAnixCatalogError.InvalidRequest("Kitsu result limit must be between 1 and 20."),
            )
        }
        val encoded = encodeQuery(normalized)
        val url = "$BASE_URL/anime?filter%5Btext%5D=$encoded&page%5Blimit%5D=$limit"
        return execute(url, SEARCH_CACHE_TTL_MILLIS) { root ->
            val data = root.optJSONArray("data")
                ?: throw JSONException("Kitsu search response is missing the JSON:API data array.")
            val validResources = buildList {
                for (index in 0 until data.length()) {
                    val item = data.optJSONObject(index) ?: continue
                    val resourceId = item.catalogText("id")
                    if (resourceId == null || !resourceId.matches(Regex("[A-Za-z0-9_-]{1,128}"))) {
                        continue
                    }
                    if (isExplicitAdult(item)) continue
                    parseAnime(item)?.let(::add)
                }
            }
            if (data.length() > 0 && validResources.isEmpty() &&
                (0 until data.length()).any { data.optJSONObject(it)?.let(::isExplicitAdult) != true }) {
                throw JSONException("Kitsu search response contains no valid anime resources.")
            }
            validResources
        }
    }

    override suspend fun getAnime(externalId: String): ReiAnixCatalogResult<ReiAnixCatalogAnime?> {
        val id = externalId.trim()
        if (!id.matches(Regex("[A-Za-z0-9_-]{1,128}"))) {
            return ReiAnixCatalogResult.Failure(
                ReiAnixCatalogError.InvalidRequest("Kitsu ID is invalid."),
            )
        }
        return execute("$BASE_URL/anime/$id", DETAIL_CACHE_TTL_MILLIS) { root ->
            if (!root.has("data") || root.isNull("data")) return@execute null
            val data = root.optJSONObject("data")
                ?: throw JSONException("Kitsu detail response contains an invalid JSON:API data object.")
            if (isExplicitAdult(data)) return@execute null
            parseAnime(data)
                ?: throw JSONException("Kitsu detail resource is missing its ID or canonical title.")
        }
    }

    /** Personagens de um anime Kitsu (somente leitura, sem OAuth).
     * Retorna pares nome to papel bruto (main/supporting). */
    suspend fun charactersForAnime(
        externalId: String,
        limit: Int = 18,
    ): ReiAnixCatalogResult<List<Pair<String, String>>> {
        val id = externalId.trim()
        if (!id.matches(Regex("[A-Za-z0-9_-]{1,128}")) || limit !in 1..20) {
            return ReiAnixCatalogResult.Failure(
                ReiAnixCatalogError.InvalidRequest("Kitsu ID/limit is invalid."),
            )
        }
        val url = "$BASE_URL/anime/$id/anime-characters" +
            "?include=character&page%5Blimit%5D=$limit"
        return execute(url, DETAIL_CACHE_TTL_MILLIS) { root ->
            val included = root.optJSONArray("included")
            val names = mutableMapOf<String, String>()
            if (included != null) {
                for (i in 0 until included.length()) {
                    val item = included.optJSONObject(i) ?: continue
                    if (item.catalogText("type") != "characters") continue
                    val cid = item.catalogText("id") ?: continue
                    val attrs = item.optJSONObject("attributes") ?: continue
                    val name = attrs.catalogText("canonicalName")
                        ?: attrs.catalogText("name") ?: continue
                    names[cid] = name
                }
            }
            val data = root.optJSONArray("data") ?: return@execute emptyList()
            buildList {
                for (i in 0 until data.length()) {
                    val item = data.optJSONObject(i) ?: continue
                    val role = item.optJSONObject("attributes")
                        ?.catalogText("role") ?: "supporting"
                    val cid = item.optJSONObject("relationships")
                        ?.optJSONObject("character")
                        ?.optJSONObject("data")
                        ?.catalogText("id") ?: continue
                    names[cid]?.let { add(it to role) }
                }
            }.sortedBy { if (it.second == "main") 0 else 1 }
        }
    }

    private suspend fun <T> execute(
        url: String,
        fallbackTtlMillis: Long,
        decode: (JSONObject) -> T,
    ): ReiAnixCatalogResult<T> = try {
        val response = transport.get(url, ACCEPT)
        if (response.statusCode !in 200..299) {
            ReiAnixCatalogResult.Failure(
                reiAnixCatalogHttpError(response.statusCode, response.header("Retry-After")),
            )
        } else {
            val now = System.currentTimeMillis()
            val root = JSONObject(response.body)
            ReiAnixCatalogResult.Success(
                value = decode(root),
                fetchedAtMillis = now,
                expiresAtMillis = response.cacheExpiryMillis(now, fallbackTtlMillis),
            )
        }
    } catch (_: TimeoutCancellationException) {
        ReiAnixCatalogResult.Failure(ReiAnixCatalogError.TimedOut)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        ReiAnixCatalogResult.Failure(reiAnixCatalogErrorFor(error))
    }

    private fun isExplicitAdult(resource: JSONObject): Boolean {
        val attributes = resource.optJSONObject("attributes") ?: return false
        return attributes.optBoolean("nsfw", false) || attributes.optBoolean("isAdult", false) ||
            attributes.optString("ageRating").uppercase(Locale.ROOT) in setOf("R18", "RX", "X", "R18+")
    }

    private fun parseAnime(resource: JSONObject): ReiAnixCatalogAnime? {
        if (isExplicitAdult(resource)) return null
        if (resource.catalogText("type")?.equals("anime", ignoreCase = true) != true) return null
        val id = resource.catalogText("id")
            ?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,128}")) }
            ?: return null
        val attributes = resource.optJSONObject("attributes") ?: return null
        val titles = attributes.optJSONObject("titles")
        val canonical = attributes.catalogText("canonicalTitle")
            ?: titles?.catalogText("en")
            ?: titles?.catalogText("en_jp")
            ?: titles?.catalogText("ja_jp")
            ?: titles?.catalogText("en_us")
            ?: return null

        val alternativeTitles = linkedSetOf<String>().apply {
            titles?.let { objectValue ->
                val keys = objectValue.keys()
                while (keys.hasNext()) {
                    objectValue.catalogText(keys.next())?.let(::add)
                }
            }
            attributes.optJSONArray("abbreviatedTitles")?.addStringValues(this)
            add(canonical)
        }.filterTo(linkedSetOf()) { !it.equals(canonical, ignoreCase = true) }

        val subtype = attributes.catalogText("subtype")
        val format = normalizeFormat(subtype)
        val year = attributes.catalogText("startDate")?.take(4)?.toIntOrNull()
            ?.takeIf { it in 1900..2200 }
        val poster = attributes.optJSONObject("posterImage")?.bestImage()
        val cover = attributes.optJSONObject("coverImage")?.bestImage()
        // Kitsu's REST schema defines coverImage as the banner displayed at the top of a media page.
        val rating = attributes.catalogNumber("averageRating")
            ?.takeIf { it.isFinite() && it in 0.0..100.0 }
            ?.toInt()

        return ReiAnixCatalogAnime(
            source = source,
            ids = ReiAnixExternalCatalogIds(kitsuId = id),
            title = canonical,
            alternativeTitles = alternativeTitles,
            synopsis = attributes.catalogText("synopsis"),
            coverUrl = poster?.first,
            coverImageField = "posterImage",
            coverVariant = poster?.second,
            bannerUrl = cover?.first,
            bannerImageField = "coverImage",
            bannerVariant = cover?.second,
            releaseYear = year,
            format = format,
            mediaKind = subtype.toCatalogMediaKind(),
            episodes = attributes.catalogInt("episodeCount"),
            durationMinutes = attributes.catalogInt("episodeLength"),
            status = attributes.catalogText("status"),
            averageScore = rating,
            contentRating = attributes.catalogText("ageRatingGuide")
                ?: attributes.catalogText("ageRating"),
            startDate = attributes.catalogText("startDate"),
            endDate = attributes.catalogText("endDate"),
        )
    }

    private fun JSONArray.addStringValues(target: MutableSet<String>) {
        for (index in 0 until length()) {
            optString(index).trim().takeIf { it.isNotEmpty() && it != "null" }?.let(target::add)
        }
    }

    private fun JSONObject.bestImage(): Pair<String, String>? =
        listOf("original", "large", "medium", "small", "tiny")
            .firstNotNullOfOrNull { variant ->
                catalogText(variant)?.takeIf(::isValidCatalogArtworkUrl)?.let { it to variant }
            }

    private fun String?.toCatalogMediaKind(): ReiAnixCatalogMediaKind = when (
        this?.trim()?.lowercase(Locale.ROOT)
    ) {
        "tv", "tv_short" -> ReiAnixCatalogMediaKind.SERIES
        "movie" -> ReiAnixCatalogMediaKind.MOVIE
        "ova" -> ReiAnixCatalogMediaKind.OVA
        "ona" -> ReiAnixCatalogMediaKind.ONA
        "special" -> ReiAnixCatalogMediaKind.SPECIAL
        "music" -> ReiAnixCatalogMediaKind.MUSIC
        else -> ReiAnixCatalogMediaKind.UNKNOWN
    }

    private fun normalizeFormat(value: String?): String? = when (
        value?.trim()?.lowercase(Locale.ROOT)
    ) {
        "tv", "tv_short" -> "TV"
        "movie" -> "MOVIE"
        "ova" -> "OVA"
        "ona" -> "ONA"
        "special" -> "SPECIAL"
        "music" -> "MUSIC"
        else -> value?.trim()?.takeIf(String::isNotEmpty)?.uppercase(Locale.ROOT)
    }

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.name()).replace("+", "%20")

    companion object {
        const val BASE_URL = "https://kitsu.io/api/edge"
        const val ACCEPT = "application/vnd.api+json, application/json"
        const val SEARCH_CACHE_TTL_MILLIS = 30L * 60L * 1000L
        const val DETAIL_CACHE_TTL_MILLIS = 24L * 60L * 60L * 1000L
    }
}

private fun JSONObject.catalogText(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return (opt(key) as? String)?.trim()?.takeIf { it.isNotEmpty() && it != "null" }
}

private fun JSONObject.catalogNumber(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return when (val raw = opt(key)) {
        is Number -> raw.toDouble()
        is String -> raw.toDoubleOrNull()
        else -> null
    }
}

private fun JSONObject.catalogInt(key: String): Int? =
    catalogNumber(key)?.takeIf { it.isFinite() && it >= 0.0 && it <= Int.MAX_VALUE }?.toInt()
