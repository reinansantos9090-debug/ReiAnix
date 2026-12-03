package com.reianix.reianix_local.data.anilist

import android.util.AtomicFile
import org.json.JSONObject
import java.io.File
import java.util.LinkedHashMap

/**
 * Lazy, bounded process cache of the existing JSON file. A single lock
 * coordinates readers/writers even if two localizers share a file. All calls
 * are made on the existing translation IO path, not the Compose thread.
 */
internal class ReiAnixSynopsisCache(private val file: File) {
    private val partialDir = File(file.parentFile, "synopsis_partial_v1")

    fun readEntry(key: String): JSONObject? = synchronized(LOCK) {
        snapshotLocked().optJSONObject(key)
    }

    fun saveEntry(key: String, entry: JSONObject): Boolean = synchronized(LOCK) {
        val root = snapshotLocked()
        root.put(key, entry)
        trimEntries(root)
        val persisted = writeAtomic(file, root)
        if (!persisted) {
            // Reload durable state next time; a failed write must not corrupt it.
            snapshots.remove(file.absolutePath)
        } else {
            snapshots[file.absolutePath] = Snapshot(root, stamp(file))
        }
        persisted
    }

    fun readPartial(key: String): JSONObject = synchronized(LOCK) {
        val progress = File(partialDir, "$key.json")
        if (progress.length() > MAX_PARTIAL_FILE_BYTES) return@synchronized JSONObject()
        readAtomic(progress)
    }

    fun savePartial(key: String, progress: JSONObject) = synchronized(LOCK) {
        if (progress.toString().toByteArray(Charsets.UTF_8).size > MAX_PARTIAL_FILE_BYTES) return@synchronized
        if (writeAtomic(File(partialDir, "$key.json"), progress)) {
            // Only partial translations occupy this directory. Cap total storage
            // without touching any covers, quota ledger or original metadata.
            trimPartialLocked()
        }
    }

    fun removePartial(key: String) = synchronized(LOCK) {
        AtomicFile(File(partialDir, "$key.json")).delete()
    }

    private fun snapshotLocked(): JSONObject {
        val path = file.absolutePath
        val currentStamp = stamp(file)
        val previous = snapshots[path]
        if (previous != null && previous.stamp == currentStamp) return previous.root
        val root = readAtomic(file)
        snapshots[path] = Snapshot(root, stamp(file))
        while (snapshots.size > MAX_OPEN_CACHES) snapshots.remove(snapshots.entries.first().key)
        return root
    }

    private fun trimEntries(root: JSONObject) {
        if (root.length() <= ReiAnixAniListDescriptionLocalizer.MAX_CACHE_ENTRIES) return
        val ranked = root.keys().asSequence().map { key ->
            key to (root.optJSONObject(key)?.optDouble("updated_at", 0.0) ?: 0.0)
        }.sortedByDescending { it.second }.toList()
        ranked.drop(ReiAnixAniListDescriptionLocalizer.MAX_CACHE_ENTRIES).forEach { root.remove(it.first) }
    }

    private fun trimPartialLocked() {
        val entries = partialDir.listFiles().orEmpty().filter {
            it.isFile && (it.name.endsWith(".json") || it.name.endsWith(".json.bak"))
        }.sortedByDescending { it.lastModified() }
        var bytes = 0L
        entries.forEachIndexed { index, entry ->
            bytes += entry.length()
            if (index >= MAX_PARTIAL_FILES || bytes > MAX_PARTIAL_TOTAL_BYTES) {
                val base = File(partialDir, entry.name.removeSuffix(".bak"))
                AtomicFile(base).delete()
            }
        }
    }

    private data class Stamp(val modified: Long, val length: Long, val backup: Boolean, val exists: Boolean)
    private data class Snapshot(val root: JSONObject, val stamp: Stamp)

    private companion object {
        const val MAX_OPEN_CACHES = 4
        const val MAX_PARTIAL_FILES = 128
        const val MAX_PARTIAL_FILE_BYTES = 128 * 1024L
        const val MAX_PARTIAL_TOTAL_BYTES = 4 * 1024 * 1024L
        val LOCK = Any()
        val snapshots = LinkedHashMap<String, Snapshot>(4, 0.75f, true)

        fun stamp(file: File) = Stamp(
            file.lastModified(), file.length(), File(file.path + ".bak").exists(), file.exists(),
        )

        fun readAtomic(file: File): JSONObject {
            if (!file.isFile && !File(file.path + ".bak").isFile) return JSONObject()
            return try {
                JSONObject(AtomicFile(file).readFully().toString(Charsets.UTF_8))
            } catch (_: Exception) {
                JSONObject()
            }
        }

        fun writeAtomic(file: File, root: JSONObject): Boolean {
            return try {
                val parent = file.parentFile ?: return false
                if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) return false
                val atomic = AtomicFile(file)
                val stream = atomic.startWrite()
                try {
                    stream.write(root.toString().toByteArray(Charsets.UTF_8))
                    atomic.finishWrite(stream)
                    true
                } catch (_: Exception) {
                    atomic.failWrite(stream)
                    false
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
