package com.reianix.reianix_local.data.artwork

import android.os.SystemClock
import coil3.Extras
import com.reianix.reianix_local.storage.ImageFileRevision
import com.reianix.reianix_local.storage.imageFileRevision
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow

/**
 * Exact-URL handoff between the canonical artwork writer and Coil.
 * Never stores decoded bitmaps, waits for the writer or owns a second catalogue.
 */
internal object ReiAnixSharedArtworkCache {
    val POSTER_EXTRA = Extras.Key(false)
    private data class Entry(val file: File, val revision: ImageFileRevision, val completedAt: Long)
    private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)
    private const val TTL_MS = 30_000L
    private data class DownloadState(
        val flow: MutableStateFlow<Boolean>,
        var observers: Int = 0,
    )
    private val downloading = HashMap<String, DownloadState>()
    private val activeDownloadCounts = HashMap<String, Int>()

    /** Observe only the exact poster URL and release idle entries with the UI collector. */
    fun observeDownloading(url: String): Flow<Boolean> = flow {
        val state = synchronized(downloading) {
            downloading.getOrPut(url) {
                DownloadState(MutableStateFlow((activeDownloadCounts[url] ?: 0) > 0))
            }.also { it.observers++ }.flow
        }
        try {
            state.collect { emit(it) }
        } finally {
            synchronized(downloading) {
                val entry = downloading[url]
                if (entry?.flow === state) {
                    entry.observers = (entry.observers - 1).coerceAtLeast(0)
                    if (entry.observers == 0 && (activeDownloadCounts[url] ?: 0) == 0) {
                        downloading.remove(url)
                    }
                }
            }
        }
    }

    fun setDownloading(url: String, active: Boolean) {
        synchronized(downloading) {
            val count = if (active) {
                (activeDownloadCounts[url] ?: 0) + 1
            } else {
                ((activeDownloadCounts[url] ?: 1) - 1).coerceAtLeast(0)
            }
            if (count == 0) activeDownloadCounts.remove(url) else activeDownloadCounts[url] = count
            val state = downloading[url]
            if (state != null) {
                state.flow.value = count > 0
                if (count == 0 && state.observers == 0) downloading.remove(url)
            }
        }
    }

    fun diskKey(source: String, revision: String = ""): String =
        "reianix-artwork-disk|" + source +
            if (revision.isBlank()) "" else "|revision:" + revision

    fun record(url: String, file: File) {
        val revision = imageFileRevision(file) ?: return
        synchronized(entries) {
            val now = SystemClock.elapsedRealtime()
            entries.entries.removeAll { now - it.value.completedAt >= TTL_MS }
            entries[url] = Entry(file, revision, now)
            while (entries.size > 128) entries.remove(entries.keys.first())
        }
    }

    fun hasCandidate(url: String): Boolean = synchronized(entries) { entries.containsKey(url) }

    fun availableFile(url: String): File? {
        val entry = synchronized(entries) { entries[url] } ?: return null
        if (SystemClock.elapsedRealtime() - entry.completedAt >= TTL_MS ||
            imageFileRevision(entry.file) != entry.revision
        ) {
            synchronized(entries) { if (entries[url] === entry) entries.remove(url) }
            return null
        }
        return entry.file
    }

    fun clear() {
        synchronized(entries) { entries.clear() }
        synchronized(downloading) {
            downloading.values.forEach { it.flow.value = false }
            downloading.entries.removeAll { it.value.observers == 0 }
            activeDownloadCounts.clear()
        }
    }
}
