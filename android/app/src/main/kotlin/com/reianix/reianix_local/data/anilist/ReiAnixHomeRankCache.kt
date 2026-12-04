package com.reianix.reianix_local.data.anilist

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class AniListHomeRank(val popularity: Int?, val trending: Int?)

/** Persistent per-ID cache, isolated from the canonical library database. */
internal class ReiAnixHomeRankCache(context: Context) {
    private val preferences by lazy {
        context.applicationContext.getSharedPreferences("home_anilist_ranks_v1", Context.MODE_PRIVATE)
    }

    suspend fun read(ids: Set<Int>): Map<Int, AniListHomeRank> = withContext(Dispatchers.IO) {
        readCached(ids)
    }

    private fun readCached(ids: Set<Int>): Map<Int, AniListHomeRank> = buildMap {
        ids.forEach { id ->
            val fields = preferences.getString(id.toString(), null)?.split(':') ?: return@forEach
            if (fields.size != 3) return@forEach
            val popularity = fields[1].toIntOrNull()?.takeIf { it >= 0 }
            val trending = fields[2].toIntOrNull()?.takeIf { it >= 0 }
            if (popularity != null || trending != null) put(id, AniListHomeRank(popularity, trending))
        }
    }

    suspend fun refresh(ids: Set<Int>, service: ReiAnixAniListIntegrationService): Map<Int, AniListHomeRank> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val pending = ids.sorted().filter { id ->
                val last = preferences.getString(id.toString(), null)
                    ?.substringBefore(':')?.toLongOrNull() ?: 0L
                last <= 0L || now < last || now - last >= MAX_AGE_MS
            }
            for (batch in pending.chunked(50)) {
                val result = try {
                    service.getHomeRanks(batch)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    break
                }
                // Preserve last good data and stop on provider failure, including rate limits.
                if (result !is AniListResult.Success) break
                val editor = preferences.edit()
                batch.forEach { id ->
                    val rank = result.value[id]
                    editor.putString(id.toString(), "${now}:${rank?.popularity ?: -1}:${rank?.trending ?: -1}")
                }
                editor.apply()
            }
            readCached(ids)
        }

    private companion object {
        const val MAX_AGE_MS = 24 * 60 * 60 * 1000L
    }
}
