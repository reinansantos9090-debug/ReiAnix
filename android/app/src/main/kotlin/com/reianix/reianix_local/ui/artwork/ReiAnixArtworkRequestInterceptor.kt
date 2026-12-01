package com.reianix.reianix_local.ui.artwork

import com.reianix.reianix_local.ui.diagnostics.ReiAnixPerformanceCapture as Capture

import coil3.Extras
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.request.addLastModifiedToFileCacheKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.reianix.reianix_local.data.artwork.ReiAnixRecentArtworkTransfers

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
                Capture.count("coil.in_flight_join")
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

internal val POSTER_FALLBACKS = Extras.Key<List<PosterArtworkSource>>(emptyList())
internal const val POSTER_FALLBACK_CACHE_KEY = "reianix.poster.fallbacks"
private val POSTER_SOURCE = Extras.Key<PosterArtworkSource?>(null)

internal data class PosterArtworkSource(val location: String, val revision: String)

internal fun ImageRequest.Builder.posterSource(source: PosterArtworkSource): ImageRequest.Builder =
    data(coilData(source.location))
        .addLastModifiedToFileCacheKey(source.revision.isEmpty())
        .memoryCacheKeyExtra("reianix.poster.revision", source.revision.takeIf { it.isNotEmpty() })
        .apply { extras[POSTER_SOURCE] = source }
        .diskCacheKey(buildArtworkDiskCacheKey(source.location, source.revision))

/** Coalesce remote reads through the disk cache and equivalent local decodes through memory. */
class ReiAnixArtworkRequestInterceptor : Interceptor {
    private val inFlight = ArtworkInFlightRequests()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        var result = loadCandidate(chain, request)
        val fallbacks = request.extras[POSTER_FALLBACKS].orEmpty()
        for (fallback in fallbacks) {
            if (result !is ErrorResult) break
            val alternative = request.newBuilder()
                .apply { extras[POSTER_FALLBACKS] = null }
                .memoryCacheKeyExtra(POSTER_FALLBACK_CACHE_KEY, null)
                .posterSource(fallback)
                .build()
            result = loadCandidate(chain, alternative)
        }
        return result
    }

    private suspend fun loadCandidate(chain: Interceptor.Chain, request: ImageRequest): ImageResult {
        val diskKey = request.diskCacheKey
        val memoryKey = request.memoryCacheKey
        val poster = request.extras[POSTER_SOURCE]
        val source = poster?.location ?: request.data.toString()
        val remote = source.startsWith("https://", ignoreCase = true) || source.startsWith("http://", ignoreCase = true)
        val cacheKey = when {
            remote && diskKey?.startsWith("reianix-artwork-disk|") == true -> diskKey
            !remote && memoryKey?.startsWith("reianix-artwork|") == true -> memoryKey
            poster != null -> buildArtworkDiskCacheKey(poster.location, poster.revision)
            else -> return chain.withRequest(request).proceed()
        }
        val result = Capture.measureAsync(if (remote) "coil.remote_request" else "coil.local_request") {
            inFlight.run(
                key = cacheKey + "|" + chain.size,
                // Local misses should let every waiting item fall back without serial retries.
                successful = { !remote || it is SuccessResult },
            ) {
                // Never wait for the writer. If exact URL bytes have just been
                // committed, let Coil decode them with its original size and keys.
                val shared = if (remote && source.startsWith("https://", true) &&
                    ReiAnixRecentArtworkTransfers.hasCandidate(source)
                ) {
                    withContext(Dispatchers.IO) { ReiAnixRecentArtworkTransfers.availableFile(source) }
                } else null
                if (shared != null) {
                    val local = chain.withRequest(request.newBuilder().data(shared).build()).proceed()
                    if (local is SuccessResult) local else chain.withRequest(request).proceed()
                } else chain.withRequest(request).proceed()
            }
        }
        // Coil may suspend and decode on workers even when started on Main.
        if (result is SuccessResult) {
            when (result.dataSource.name) {
                "MEMORY_CACHE" -> Capture.count("coil.result_memory_cache")
                "MEMORY" -> Capture.count("coil.result_memory")
                "DISK" -> Capture.count("coil.result_disk")
                "NETWORK" -> Capture.count("coil.result_network")
                else -> Capture.count("coil.result_other")
            }
        } else Capture.count("coil.result_error")
        return result
    }
}
