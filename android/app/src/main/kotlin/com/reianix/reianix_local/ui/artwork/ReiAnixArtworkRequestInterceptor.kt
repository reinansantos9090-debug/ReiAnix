package com.reianix.reianix_local.ui.artwork

import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.SuccessResult
import kotlinx.coroutines.CompletableDeferred
import com.reianix.reianix_local.security.ReiAnixPrivateLog as Log
import java.net.SocketTimeoutException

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

internal data class ArtworkCandidate(val source: String, val memoryKey: String, val diskKey: String)
internal data class ArtworkLoad(val candidates: List<ArtworkCandidate>) {
    val sources = candidates.map { it.source }
}

/** Resolve local-first artwork in one painter request, including fallback and cancellation. */
class ReiAnixArtworkRequestInterceptor : Interceptor {
    private val inFlight = ArtworkInFlightRequests()
    private val failures = ArtworkRemoteFailureCooldown()

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val artwork = chain.request.data as? ArtworkLoad ?: return chain.proceed()
        val sources = artwork.sources
        var index = failures.nextCandidateIndex(sources, 0)
        var lastResult: ImageResult? = null
        while (index != null) {
            val candidate = artwork.candidates[index]
            val remote = artworkSourceKind(candidate.source) == "remote_http"
            val request = chain.request.newBuilder()
                .data(coilArtworkData(candidate.source))
                .memoryCacheKey(candidate.memoryKey)
                .diskCacheKey(candidate.diskKey.takeIf { remote })
                .build()
            val requestKey = if (remote) candidate.diskKey else candidate.memoryKey
            val result = inFlight.run(
                // Distinct sizes can decode independently; Coil still validates
                // cross-size hits on the size-independent memory key.
                key = requestKey + "|" + chain.size,
                successful = { !remote || it is SuccessResult },
            ) { chain.withRequest(request).proceed() }
            if (result is SuccessResult) {
                if (remote) failures.recordSuccess(candidate.source)
                return result
            }
            val error = (result as ErrorResult).throwable
            if (remote) failures.recordFailure(candidate.source)
            if (generateSequence(error) { it.cause }.any { it is SocketTimeoutException }) {
                Log.w("ReiAnixLocalArtwork", "Artwork candidate timed out candidateIndex=$index")
            } else {
                Log.w("ReiAnixLocalArtwork", "Artwork candidate failed candidateIndex=$index", error)
            }
            lastResult = result
            index = failures.nextCandidateIndex(sources, index + 1)
        }
        return checkNotNull(lastResult)
    }
}
