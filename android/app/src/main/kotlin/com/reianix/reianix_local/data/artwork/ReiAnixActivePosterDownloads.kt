package com.reianix.reianix_local.data.artwork

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.concurrent.atomic.AtomicBoolean

/** Track admitted network transfers by anime identity and normalized URL, not queue position. */
internal object ReiAnixActivePosterDownloads {
    private val lock = Any()
    private val counts = HashMap<String, Int>()
    private val mutableKeys = MutableStateFlow<Set<String>>(emptySet())
    val activeKeys = mutableKeys.asStateFlow()

    fun urlKey(url: String?): String? =
        url?.trim()?.toHttpUrlOrNull()?.let { "url:" + it.newBuilder().fragment(null).build() }

    fun begin(url: String, animeId: Long? = null): AutoCloseable {
        val keys = listOfNotNull(urlKey(url), animeId?.let { "anime:$it" }).toSet()
        synchronized(lock) {
            keys.forEach { counts[it] = (counts[it] ?: 0) + 1 }
            mutableKeys.value = counts.keys.toSet()
        }
        val closed = AtomicBoolean(false)
        return AutoCloseable {
            if (closed.compareAndSet(false, true)) synchronized(lock) {
                keys.forEach {
                    val n = (counts[it] ?: 1) - 1
                    if (n <= 0) counts.remove(it) else counts[it] = n
                }
                mutableKeys.value = counts.keys.toSet()
            }
        }
    }
}
