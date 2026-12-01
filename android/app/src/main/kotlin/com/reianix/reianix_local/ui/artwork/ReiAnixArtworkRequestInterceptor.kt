package com.reianix.reianix_local.ui.artwork

import coil.decode.DataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

import com.reianix.reianix_local.data.artwork.ReiAnixArtworkWorkPolicy

import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import kotlinx.coroutines.CompletableDeferred

/**
 * Coalesces simultaneous requests for the same artwork cache key and size.
 * The first request always runs immediately. Waiting requests proceed normally
 * after it has populated Coil's disk/memory cache. This neither changes the
 * canonical artwork source nor cancels work during scrolling.
 */
internal class ArtworkInFlightRequests {
    private val pending = HashMap<String, CompletableDeferred<Boolean>>()

    suspend fun <T> run(
        key: String,
        successful: (T) -> Boolean,
        work: suspend () -> T,
    ): T {
        while (true) {
            var leader = false
            val completion = synchronized(pending) {
                pending.getOrPut(key) {
                    leader = true
                    CompletableDeferred()
                }
            }

            if (!leader) {
                // If the leader failed, elect a new leader instead of making all
                // the waiters retry the same remote URL at once.
                if (completion.await()) return work()
                continue
            }

            var succeeded = false
            try {
                return work().also { succeeded = successful(it) }
            } finally {
                // Also release followers on failure or coroutine cancellation;
                // never leave a stale key that could block future artwork.
                synchronized(pending) {
                    if (pending[key] === completion) pending.remove(key)
                }
                completion.complete(succeeded)
            }
        }
    }
}

/** Coalesce remote reads through the disk cache and equivalent local decodes through memory. */
class ReiAnixArtworkRequestInterceptor : Interceptor {
    private val inFlight = ArtworkInFlightRequests()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val cover = chain.request.parameters.value<Boolean>(ReiAnixArtworkWorkPolicy.COVER_PARAMETER) == true
        if (!cover) return execute(chain)
        ReiAnixArtworkWorkPolicy.coverRequestStarted()
        try {
            val result = execute(chain)
            if (result is SuccessResult && result.dataSource != DataSource.MEMORY_CACHE) {
                withContext(Dispatchers.Main.immediate) { ReiAnixArtworkWorkPolicy.paceDecodedCover() }
            }
            return result
        } finally {
            ReiAnixArtworkWorkPolicy.coverRequestFinished()
        }
    }

    private suspend fun execute(chain: Interceptor.Chain): ImageResult {
        val diskKey = chain.request.diskCacheKey
        val memoryKey = chain.request.memoryCacheKey?.key
        val source = chain.request.data.toString()
        val remote = source.startsWith("https://", ignoreCase = true) || source.startsWith("http://", ignoreCase = true)
        val cacheKey = when {
            remote && diskKey?.startsWith("reianix-artwork-disk|") == true -> diskKey
            !remote && memoryKey?.startsWith("reianix-artwork|") == true -> memoryKey
            else -> return chain.proceed(chain.request)
        }
        return inFlight.run(
            key = cacheKey + "|" + chain.size,
            // Local misses should let every waiting item fall back without serial retries.
            successful = { !remote || it is SuccessResult },
        ) {
            chain.proceed(chain.request)
        }
    }
}
