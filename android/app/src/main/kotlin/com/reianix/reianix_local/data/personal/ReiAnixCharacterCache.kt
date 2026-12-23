package com.reianix.reianix_local.data.personal

import android.content.Context
import android.util.LruCache
import com.reianix.reianix_local.data.anilist.AniListResult
import com.reianix.reianix_local.data.anilist.ReiAnixAniListClient
import com.reianix.reianix_local.data.anilist.ReiAnixAnimeCharacter
import com.reianix.reianix_local.data.anilist.ReiAnixCharacterVoiceCast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Optional character-only cache. Never touched by artwork, scanner or metadata bootstrap. */
class ReiAnixCharacterCache(
    context: Context,
    private val client: ReiAnixAniListClient,
) {
    private data class CachedCharacters(
        val characters: List<ReiAnixAnimeCharacter>,
        val storedAt: Long,
    )

    private val folder = File(context.applicationContext.cacheDir, "characters")
    private val memory = LruCache<Int, CachedCharacters>(64)
    private data class CachedVoiceCast(val cast: Map<Int, ReiAnixCharacterVoiceCast>, val storedAt: Long)
    private val voiceCastMemory = LruCache<Int, CachedVoiceCast>(32)

    fun peekVoiceCast(anilistId: Int): Map<Int, ReiAnixCharacterVoiceCast>? =
        voiceCastMemory.get(anilistId)
            ?.takeIf { System.currentTimeMillis() - it.storedAt <= CACHE_TTL_MS }
            ?.cast

    suspend fun loadVoiceCast(anilistId: Int): AniListResult<Map<Int, ReiAnixCharacterVoiceCast>> {
        require(anilistId > 0)
        peekVoiceCast(anilistId)?.let { return AniListResult.Success(it) }
        val response = client.getCharacterVoiceCast(anilistId)
        if (response is AniListResult.Success) {
            voiceCastMemory.put(anilistId, CachedVoiceCast(response.value, System.currentTimeMillis()))
        }
        return response
    }


    fun peek(anilistId: Int): List<ReiAnixAnimeCharacter>? =
        memory.get(anilistId)
            ?.takeIf { System.currentTimeMillis() - it.storedAt <= CACHE_TTL_MS }
            ?.characters

    suspend fun load(anilistId: Int): AniListResult<List<ReiAnixAnimeCharacter>> {
        require(anilistId > 0)
        // Cache sem nenhuma foto (ex.: gravado quando só a variante medium
        // era pedida e ela não existia) não pode segurar a seção só com
        // nomes pelo TTL inteiro: trata como incompleto e busca de novo.
        peek(anilistId)?.takeIf(::hasAnyPhoto)?.let { return AniListResult.Success(it) }
        val cacheFile = File(folder, "$anilistId.json")
        val cached = withContext(Dispatchers.IO) {
            val storedAt = cacheFile.lastModified()
            if (!cacheFile.isFile || System.currentTimeMillis() - storedAt > CACHE_TTL_MS) {
                null
            } else runCatching {
                val array = JSONArray(cacheFile.readText())
                val characters = buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        val id = item.optInt("id")
                        val name = item.optString("name")
                        if (id <= 0 || name.isBlank()) continue
                        add(ReiAnixAnimeCharacter(id, name, item.optString("role"),
                            imageUrl = item.optString("image").takeIf { it.startsWith("https://") },
                            largeImageUrl = item.optString("imageLarge").takeIf { it.startsWith("https://") }))
                    }
                }
                CachedCharacters(characters, storedAt)
            }.getOrNull()
        }
        if (cached != null && hasAnyPhoto(cached.characters)) {
            memory.put(anilistId, cached)
            return AniListResult.Success(cached.characters)
        }
        val response = client.getCharacters(anilistId)
        if (response is AniListResult.Success) {
            memory.put(anilistId, CachedCharacters(response.value, System.currentTimeMillis()))
            withContext(Dispatchers.IO) {
                runCatching {
                    folder.mkdirs()
                    val array = JSONArray()
                    response.value.forEach {
                        array.put(JSONObject().put("id", it.id).put("name", it.name)
                            .put("role", it.role).put("image", it.imageUrl ?: "")
                            .put("imageLarge", it.largeImageUrl ?: ""))
                    }
                    val temporary = File(folder, "$anilistId.tmp")
                    temporary.writeText(array.toString())
                    if (!temporary.renameTo(cacheFile)) {
                        cacheFile.writeText(array.toString())
                        temporary.delete()
                    }
                }
            }
        }
        return response
    }

    private fun hasAnyPhoto(characters: List<ReiAnixAnimeCharacter>): Boolean =
        characters.isEmpty() || characters.any { it.imageUrl != null || it.largeImageUrl != null }

    companion object { private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000 }
}
