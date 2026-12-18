package com.reianix.reianix_local.data.sqlite

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.text.SimpleDateFormat
import java.util.Calendar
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
    const val REPLAY_PREFIX = "collector.history.replay."
    fun day(timestamp: Double): String? {
        if (!timestamp.isFinite() || timestamp <= 0.0 || timestamp >= 253402300800.0) return null
        return SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date((timestamp * 1000).toLong()))
    }
}

internal fun recordCollectorProgress(
    db: SQLiteDatabase, before: ReiAnixEpisodeRecord, after: ReiAnixEpisodeRecord, playbackCheckpoint: Boolean = true,
) {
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
    if (playbackCheckpoint) {
        recordCollectorMissionPlayback(db, before, after, day, timestamp)
        recordCollectorReplay(db, before, after, timestamp)
    }
    else if (after.watched != true) {
        db.delete("preferences", "key = ? AND value <> ?", arrayOf(ReiAnixCollectorHistory.REPLAY_PREFIX + after.id, "done"))
    }
    // Count both player completion and the explicit "mark watched" action.
    if (!completed(before) && completed(after)) {
        val dayOfWeek = Calendar.getInstance().apply {
            timeInMillis = (timestamp * 1000.0).toLong()
        }.get(Calendar.DAY_OF_WEEK)
        if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY) {
            recordCollectorAction(db, "weekend_episode", after.id.toString(), timestamp)
        }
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
    if (!unfinished) {
        recordOnce(ReiAnixCollectorHistory.COMPLETION_PREFIX + after.animeId, timestamp.toString())
        if(playbackCheckpoint) recordCollectorAction(db,"finish_anime",after.animeId.toString(),timestamp)
    }
}

/** Second pass must begin near zero and accrue plausible forward playback
 * between canonical checkpoints, rather than counting a jump to the ending. */
private fun recordCollectorReplay(db: SQLiteDatabase, before: ReiAnixEpisodeRecord, after: ReiAnixEpisodeRecord, timestamp: Double) {
    val duration = after.duration?.takeIf { it.isFinite() && it > 0 } ?: return
    val oldPosition = before.progress?.takeIf { it.isFinite() } ?: 0.0
    val position = after.progress?.takeIf { it.isFinite() } ?: return
    if (before.watched != true && oldPosition < duration * .90 && after.watched != true) return
    val key = ReiAnixCollectorHistory.REPLAY_PREFIX + after.id
    val stored = db.rawQuery("SELECT value FROM preferences WHERE key = ?", arrayOf(key)).use {
        if (it.moveToFirst()) it.getString(0) else null
    }
    if (stored == "done") return
    val coverage = stored?.toDoubleOrNull()
    var next = coverage
    if (coverage == null) {
        if ((before.watched == true || oldPosition >= duration * .90) && position <= duration * .08 && position < oldPosition) {
            next = 0.0
        }
    } else {
        val elapsed = timestamp - (before.lastPlayedAt ?: timestamp)
        val delta = position - oldPosition
        if (elapsed > 0.0 && elapsed <= 90.0 && delta > 0.0 && delta <= elapsed * 4.0 + 2.0) {
            // Never credit more than the highest continuous observed position.
            if (oldPosition <= coverage + duration * .08) next = maxOf(coverage, position).coerceAtMost(duration)
        }
        if (position <= duration * .08 && delta < -duration * .15) next = 0.0
    }
    val observed = next ?: return
    if (observed == coverage) return
    val value = if (observed >= duration * .85 && position >= duration * .90) "done" else observed.toString()
    val values = ContentValues().apply { put("value", value); put("updated_at", timestamp) }
    if (db.update("preferences", values, "key = ?", arrayOf(key)) == 0) {
        values.put("key", key)
        db.insertWithOnConflict("preferences", null, values, SQLiteDatabase.CONFLICT_IGNORE)
    }
}

/** Only committed forward playback, not manual watched-state changes or large seeks. */
private fun recordCollectorMissionPlayback(db: SQLiteDatabase, before: ReiAnixEpisodeRecord, after: ReiAnixEpisodeRecord, day: String, timestamp: Double) {
    val previousTime = before.lastPlayedAt ?: return
    val elapsed = timestamp - previousTime
    val delta = (after.progress ?: return) - (before.progress ?: 0.0)
    if (!elapsed.isFinite() || !delta.isFinite() || elapsed <= 0 || elapsed > 90 || delta <= 0 || delta > elapsed * 4 + 2) return
    val seconds = minOf(delta,elapsed).toInt()
    if (seconds <= 0) return
    val prefix = "collector.event.v2." + day + "."
    val key = prefix + "seconds"
    // Same transaction as the player's progress write. Integer credit avoids seek inflation.
    val old = db.rawQuery("SELECT value FROM preferences WHERE key = ?", arrayOf(key)).use {
        if (it.moveToFirst()) it.getString(0).toIntOrNull() ?: 0 else 0
    }
    val value = (old + seconds).coerceAtMost(86400)
    val data = ContentValues().apply { put("key",key);put("value",value.toString());put("updated_at",timestamp) }
    db.insertWithOnConflict("preferences",null,data,SQLiteDatabase.CONFLICT_REPLACE)
    recordCollectorAction(db,"titles",after.animeId.toString(),timestamp)
    val duration = after.duration?.takeIf { it.isFinite() && it > 0 } ?: return
    if ((before.progress ?: 0.0) < duration * .90 && (after.progress ?: 0.0) >= duration * .90) {
        recordCollectorAction(db,"episodes",after.id.toString(),timestamp)
    }
}

internal fun recordCollectorAction(db: SQLiteDatabase, kind: String, identity: String, timestamp: Double = System.currentTimeMillis()/1000.0) {
    val date = ReiAnixCollectorHistory.day(timestamp) ?: return
    val key = "collector.event.v2." + date + "." + kind + "." + identity
    db.insertWithOnConflict("preferences",null,ContentValues().apply {
        put("key",key);put("value","1");put("updated_at",timestamp)
    },SQLiteDatabase.CONFLICT_IGNORE)
}
