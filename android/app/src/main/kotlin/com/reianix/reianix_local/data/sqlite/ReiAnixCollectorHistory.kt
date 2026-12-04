package com.reianix.reianix_local.data.sqlite

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** History is committed with the canonical episode checkpoint. A date is stored once;
 * completion dates are recorded only when a title actually crosses the local threshold.
 * Never infer an old completion date from a later replay timestamp.
 */
internal object ReiAnixCollectorHistory {
    const val DAY_PREFIX = "collector.history.day."
    const val COMPLETION_PREFIX = "collector.history.completed."
    const val ROULETTE_PREFIX = "collector.history.roulette."
    fun day(timestamp: Double): String? {
        if (!timestamp.isFinite() || timestamp <= 0.0 || timestamp >= 253402300800.0) return null
        return SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date((timestamp * 1000).toLong()))
    }
}

internal fun recordCollectorProgress(db: SQLiteDatabase, before: ReiAnixEpisodeRecord, after: ReiAnixEpisodeRecord) {
    if (after.missing == true) return
    val timestamp = after.lastPlayedAt ?: return
    val day = ReiAnixCollectorHistory.day(timestamp) ?: return
    fun ratio(row: ReiAnixEpisodeRecord): Double {
        val duration = row.duration?.takeIf { it.isFinite() && it > 0 } ?: return 0.0
        return (row.progress ?: 0.0) / duration
    }
    fun completed(row: ReiAnixEpisodeRecord) = row.watched == true || ratio(row) >= .90
    fun recordOnce(key: String, value: String) {
        db.insertWithOnConflict("preferences", null, ContentValues().apply {
            put("key", key)
            put("value", value)
            put("updated_at", timestamp)
        }, SQLiteDatabase.CONFLICT_IGNORE)
    }
    if (after.watched == true || ratio(after) >= .05) {
        // An already-recorded local day incurs no additional write.
        recordOnce(ReiAnixCollectorHistory.DAY_PREFIX + day, "1")
    }
    if (completed(before) || !completed(after)) return
    val unfinished = db.rawQuery(
        """SELECT 1 FROM episodes WHERE anime_id = ?
            AND COALESCE(missing, 0) = 0
            AND NOT (COALESCE(watched, 0) = 1 OR
                (COALESCE(duration, 0) > 0 AND COALESCE(progress, 0) >= duration * 0.90))
            LIMIT 1""".trimIndent(),
        arrayOf(after.animeId.toString()),
    ).use { it.moveToFirst() }
    if (!unfinished) recordOnce(ReiAnixCollectorHistory.COMPLETION_PREFIX + after.animeId, timestamp.toString())
}
