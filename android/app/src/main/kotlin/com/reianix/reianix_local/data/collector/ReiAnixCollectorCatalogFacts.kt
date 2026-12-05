package com.reianix.reianix_local.data.collector

import android.content.Context
import com.reianix.reianix_local.data.anilist.AniListResult
import com.reianix.reianix_local.data.anilist.ReiAnixAniListIntegrationService
import com.reianix.reianix_local.data.sqlite.ReiAnixCollectorEpisodeRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class CollectorCatalogFact(
    val popularity: Int?,
    val status: String?,
    // Null means unknown; empty means a known standalone title.
    val related: Set<Int>?,
    val averageScore: Int? = null,
    val episodes: Int? = null,
)

internal fun completedCollectorAniListIds(rows: List<ReiAnixCollectorEpisodeRow>): Set<Int> =
    rows.asSequence().filter { it.missing != true && !it.mediaKind.equals("video", true) }
        .groupBy { it.animeId }.values.asSequence()
        .filter { episodes -> episodes.isNotEmpty() && episodes.all { row ->
            row.watched == true || ((row.duration ?: 0.0) > 0.0 &&
                (row.progress ?: 0.0) >= (row.duration ?: 0.0) * .90)
        } }
        .mapNotNull { it.first().aniListId?.takeIf { id -> id in 1L..Int.MAX_VALUE.toLong() }?.toInt() }.toSet()

/** Each connected main-line franchise counts once, only when every known part
 * is present, completed and finished. Unknown metadata cannot grant progress.
 */
internal fun completedCollectorFranchises(completed: Set<Int>, facts: Map<Int, CollectorCatalogFact>): Int {
    val edges = completed.associateWith { linkedSetOf<Int>() }
    completed.forEach { id ->
        facts[id]?.related.orEmpty().forEach { other ->
            edges.getValue(id).add(other)
            edges[other]?.add(id)
        }
    }
    val seen = hashSetOf<Int>()
    var count = 0
    completed.sorted().forEach { root ->
        if (!seen.add(root)) return@forEach
        val queue = ArrayDeque<Int>()
        val group = linkedSetOf(root)
        queue.add(root)
        var complete = true
        while (queue.isNotEmpty()) {
            val id = queue.removeFirst()
            val fact = facts[id]
            if (fact == null || fact.related == null || fact.status != "FINISHED") complete = false
            edges[id].orEmpty().forEach { other ->
                if (other !in completed) complete = false
                else if (group.add(other)) {
                    seen.add(other)
                    queue.add(other)
                }
            }
        }
        if (complete && group.size >= 2) count++
    }
    return count
}

/** Only completed local IDs; at most two requests per refresh. */
internal class ReiAnixCollectorCatalogFactsCache(context: Context) {
    private val prefs by lazy { context.applicationContext.getSharedPreferences("collector_catalog_facts_v2", Context.MODE_PRIVATE) }
    private val mutex = Mutex()

    suspend fun read(ids: Set<Int>): Map<Int, CollectorCatalogFact> = withContext(Dispatchers.IO) { readCached(ids) }

    private fun readCached(ids: Set<Int>): Map<Int, CollectorCatalogFact> = buildMap {
        ids.forEach { id ->
            val raw = prefs.getString(id.toString(), null) ?: return@forEach
            val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@forEach
            val related = obj.optJSONArray("related")?.let { array ->
                buildSet<Int> {
                    for (i in 0 until array.length()) array.optInt(i, -1).takeIf { it > 0 }?.let { add(it) }
                }
            }
            put(id, CollectorCatalogFact(obj.optInt("popularity", -1).takeIf { it > 0 },
                obj.optString("status").takeIf { it.isNotBlank() }, related,
                obj.optInt("averageScore", -1).takeIf { it in 1..100 },
                obj.optInt("episodes", -1).takeIf { it > 0 }))
        }
    }

    suspend fun refresh(ids: Set<Int>, integration: ReiAnixAniListIntegrationService): Map<Int, CollectorCatalogFact> =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val now = System.currentTimeMillis()
                val pending = ids.sorted().filter { id ->
                    val stamp = prefs.getLong("stamp_" + id, 0L)
                    stamp <= 0L || now < stamp || now - stamp >= 7L * 24 * 60 * 60 * 1000
                }
                for (batch in pending.take(100).chunked(50)) {
                    val result = try { integration.getCollectorCatalogFacts(batch) }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { break }
                    if (result !is AniListResult.Success) break
                    val editor = prefs.edit()
                    batch.forEach { id ->
                        val fact = result.value[id]
                        if (fact == null) editor.remove(id.toString())
                        else editor.putString(id.toString(), JSONObject()
                            .put("popularity", fact.popularity ?: -1)
                            .put("status", fact.status.orEmpty())
                            .put("averageScore", fact.averageScore ?: -1)
                            .put("episodes", fact.episodes ?: -1)
                            .put("related", fact.related?.let { JSONArray(it.sorted()) } ?: JSONObject.NULL).toString())
                        editor.putLong("stamp_" + id, now)
                    }
                    editor.apply()
                }
                readCached(ids)
            }
        }
}
