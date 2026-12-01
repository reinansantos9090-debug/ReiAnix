package com.reianix.reianix_local.ui.artwork

import com.reianix.reianix_local.ui.diagnostics.ReiAnixPerformanceCapture as Capture

import coil.intercept.Interceptor
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.ImageResult
import coil.request.SuccessResult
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

internal const val POSTER_FALLBACKS = "reianix.poster.fallbacks"
private const val POSTER_SOURCE = "reianix.poster.source"

internal data class PosterArtworkSource(val location: String, val revision: String)

internal fun ImageRequest.Builder.posterSource(source: PosterArtworkSource): ImageRequest.Builder =
    data(coilData(source.location))
        .setParameter(POSTER_SOURCE, source, memoryCacheKey = source.revision.takeIf { it.isNotEmpty() })
        .diskCacheKey(buildArtworkDiskCacheKey(source.location, source.revision))

/** Coalesce remote reads through the disk cache and equivalent local decodes through memory. */
class ReiAnixArtworkRequestInterceptor : Interceptor {
    private val inFlight = ArtworkInFlightRequests()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        var result = loadCandidate(chain, request)
        val fallbacks = request.parameters.value<List<PosterArtworkSource>>(POSTER_FALLBACKS).orEmpty()
        for (fallback in fallbacks) {
            if (result !is ErrorResult) break
            val alternative = request.newBuilder()
                .removeParameter(POSTER_FALLBACKS)
                .posterSource(fallback)
                .build()
            result = loadCandidate(chain, alternative)
        }
        return result
    }

    private suspend fun loadCandidate(chain: Interceptor.Chain, request: ImageRequest): ImageResult {
        val diskKey = request.diskCacheKey
        val memoryKey = request.memoryCacheKey?.key
        val poster = request.parameters.value<PosterArtworkSource>(POSTER_SOURCE)
        val source = poster?.location ?: request.data.toString()
        val remote = source.startsWith("https://", ignoreCase = true) || source.startsWith("http://", ignoreCase = true)
        val cacheKey = when {
            remote && diskKey?.startsWith("reianix-artwork-disk|") == true -> diskKey
            !remote && memoryKey?.startsWith("reianix-artwork|") == true -> memoryKey
            poster != null -> buildArtworkDiskCacheKey(poster.location, poster.revision)
            else -> return chain.proceed(request)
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
                    val local = chain.proceed(request.newBuilder().data(shared).build())
                    if (local is SuccessResult) local else chain.proceed(request)
                } else chain.proceed(request)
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
