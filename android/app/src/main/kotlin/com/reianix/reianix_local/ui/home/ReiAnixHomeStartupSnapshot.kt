package com.reianix.reianix_local.ui.home

import android.content.Context
import android.util.AtomicFile
import java.io.File

/** Disposable presentation hint. Only IDs are saved, never canonical library data. */
internal class ReiAnixHomeStartupSnapshot(context: Context) {
    private val file = AtomicFile(File(context.applicationContext.cacheDir, "home-startup-v1.txt"))
    private var lastWritten: List<Long>? = null

    @Synchronized
    fun read(): List<Long> = runCatching {
        file.openRead().bufferedReader().use { reader ->
            reader.readLine().orEmpty().take(512).split(',')
                .mapNotNull { it.toLongOrNull()?.takeIf { id -> id > 0 } }
                .distinct().take(PREFIX_LIMIT)
        }
    }.getOrDefault(emptyList())

    @Synchronized
    fun write(ids: List<Long>) {
        val normalized = ids.filter { it > 0 }.distinct().take(PREFIX_LIMIT)
        if (normalized == lastWritten) return
        if (normalized == read()) {
            lastWritten = normalized
            return
        }
        val stream = runCatching { file.startWrite() }.getOrNull() ?: return
        try {
            stream.write(normalized.joinToString(",").toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
            lastWritten = normalized
        } catch (_: Exception) {
            runCatching { file.failWrite(stream) }
        }
    }

    companion object {
        const val PREFIX_LIMIT = 18
    }
}
