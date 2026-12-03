package com.reianix.reianix_local.data.anilist

import android.content.Context
import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

/** Localized metadata, never title guessing. Uses the existing AniMap crosswalk. */
internal class ReiAnixTmdbSynopsis(context: Context) {
    private val cache = ReiAnixSynopsisCache(File(context.applicationContext.filesDir, "data/covers/tmdb_synopses_v1.json"))

    suspend fun fetch(anilistId: Int?, language: String): String? = withContext(Dispatchers.IO) {
        if (BuildConfig.TMDB_API_KEY.isBlank() || anilistId == null || anilistId <= 0) return@withContext null
        val locale = Locale.forLanguageTag(language)
        val lang = locale.language
        val country = locale.country.ifBlank { if (lang == "pt") "BR" else "" }
        if (lang.isBlank()) return@withContext null
        val cacheKey = sha256("$anilistId|$language")
        val cached = cache.readEntry(cacheKey)
        cached?.optString("translated")?.takeIf {
            it.isNotBlank() && System.currentTimeMillis() / 1000.0 - cached.optDouble("updated_at", 0.0) < 30 * 86400
        }?.let { return@withContext it }
        val mapping = get("https://animap.id/api/map/anilist/$anilistId") ?: return@withContext null
        val target = exactTarget(mapping, anilistId) ?: return@withContext null
        val imdb = ids(mapping, "imdb_id").singleOrNull()?.takeIf { it.matches(Regex("tt[0-9]{7,10}")) }
            ?: return@withContext null
        val reverse = get("https://animap.id/api/map/imdb/$imdb") ?: return@withContext null
        if (exactTarget(reverse, anilistId) != target ||
            ids(reverse, "mal_id") != ids(mapping, "mal_id")) return@withContext null
        val key = URLEncoder.encode(BuildConfig.TMDB_API_KEY, Charsets.UTF_8.name())
        val response = get("https://api.themoviedb.org/3/" + target.first + "/" + target.second + "/translations?api_key=" + key)
            ?: return@withContext null
        val text = localizedOverview(response, lang, country) ?: return@withContext null
        cache.saveEntry(cacheKey, JSONObject()
            .put("status", "ok").put("translated", text)
            .put("updated_at", System.currentTimeMillis() / 1000.0))
        text
    }

    private suspend fun get(url: String): JSONObject? = try {
        val result = transport.get(url)
        if (result.statusCode == 200) JSONObject(result.body) else null
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) { null }

    companion object {
        private val transport = OkHttpAniListTranslationTransport(3500, 4500)

        internal fun exactTarget(json: JSONObject, anilistId: Int): Pair<String, Int>? {
            if (ids(json, "anilist_id") != listOf(anilistId.toString()) ||
                ids(json, "mal_id").singleOrNull()?.toIntOrNull()?.let { it > 0 } != true) return null
            val list = json.optJSONArray("tmdb_id") ?: return null
            if (list.length() != 1) return null
            val item = list.optJSONObject(0) ?: return null
            val type = item.optString("type").takeIf { it == "tv" || it == "movie" } ?: return null
            val id = item.optInt("id", -1).takeIf { it > 0 } ?: return null
            return type to id
        }

        internal fun localizedOverview(json: JSONObject, language: String, country: String): String? {
            val list = json.optJSONArray("translations") ?: return null
            return (0 until list.length()).firstNotNullOfOrNull { i ->
                val item = list.optJSONObject(i) ?: return@firstNotNullOfOrNull null
                if (!item.optString("iso_639_1").equals(language, true)) return@firstNotNullOfOrNull null
                if (country.isNotBlank() && !item.optString("iso_3166_1").equals(country, true)) return@firstNotNullOfOrNull null
                item.optJSONObject("data")?.optString("overview")?.trim()?.takeIf { it.length in 8..32_000 && it != "null" }
            }
        }

        private fun ids(json: JSONObject, key: String): List<String> {
            val array = json.optJSONArray(key)
            if (array != null) return (0 until array.length()).map { array.optString(it) }.distinct().sorted()
            return if (json.has(key) && !json.isNull(key)) listOf(json.optString(key)) else emptyList()
        }

        private fun sha256(value: String) = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
