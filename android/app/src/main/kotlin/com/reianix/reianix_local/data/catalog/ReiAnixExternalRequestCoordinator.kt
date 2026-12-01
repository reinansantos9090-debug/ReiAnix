package com.reianix.reianix_local.data.catalog

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * Shared bounded request executor for external anime catalogs.
 *
 * Requests with the same source/key share one Deferred. The timeout includes time waiting for a
 * permit. Work executes on the supplied IO dispatcher, and cancelling one caller's await never
 * cancels the shared lookup. Only explicit owner shutdown cancels registered work.
 */
class ReiAnixExternalRequestCoordinator(
    maxConcurrentRequests: Int = DEFAULT_MAX_CONCURRENT_REQUESTS,
    private val requestTimeoutMillis: Long = DEFAULT_REQUEST_TIMEOUT_MILLIS,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private data class RequestKey(val source: ReiAnixCatalogSource, val operationKey: String)

    init {
        require(maxConcurrentRequests in 1..MAX_ALLOWED_CONCURRENT_REQUESTS) {
            "Concurrent request limit must be between 1 and $MAX_ALLOWED_CONCURRENT_REQUESTS."
        }
        require(requestTimeoutMillis in MIN_TIMEOUT_MILLIS..MAX_TIMEOUT_MILLIS) {
            "Request timeout must be finite and between $MIN_TIMEOUT_MILLIS and $MAX_TIMEOUT_MILLIS ms."
        }
    }

    private val ownerJob = SupervisorJob()
    private val scope = CoroutineScope(ownerJob + dispatcher)
    private val permits = Semaphore(maxConcurrentRequests)
    private val mutex = Mutex()
    private val inFlight = mutableMapOf<RequestKey, Deferred<Any?>>()
    private val sourcePauseMutex = Mutex()
    private val sourceBlockedUntilMillis = mutableMapOf<ReiAnixCatalogSource, Long>()

    suspend fun <T> execute(
        source: ReiAnixCatalogSource,
        operationKey: String,
        operation: suspend () -> T,
    ): T {
        check(ownerJob.isActive) { "External catalog request coordinator is closed." }
        val normalizedKey = operationKey.trim()
        require(normalizedKey.isNotEmpty() && normalizedKey.length <= MAX_OPERATION_KEY_LENGTH) {
            "Operation key must contain between 1 and $MAX_OPERATION_KEY_LENGTH characters."
        }
        val key = RequestKey(source, normalizedKey)
        val deferred = mutex.withLock {
            check(ownerJob.isActive) { "External catalog request coordinator is closed." }
            inFlight[key] ?: run {
                lateinit var created: Deferred<Any?>
                created = scope.async(start = CoroutineStart.LAZY) {
                    try {
                        withTimeout(requestTimeoutMillis) {
                            executeWithSourcePermit(source, operation)
                        }
                    } finally {
                        // Timeout/owner cancellation must not leave a completed Deferred in the
                        // dedupe map. NonCancellable protects this tiny in-memory cleanup only.
                        withContext(NonCancellable) {
                            mutex.withLock {
                                if (inFlight[key] === created) inFlight.remove(key)
                            }
                        }
                    }
                }
                inFlight[key] = created
                created
            }
        }
        deferred.start()
        @Suppress("UNCHECKED_CAST")
        return deferred.await() as T
    }

    private suspend fun <T> executeWithSourcePermit(source: ReiAnixCatalogSource, operation: suspend () -> T): T {
        while (true) {
            awaitSourcePause(source)
            permits.acquire()
            try {
                if (sourcePauseMillis(source) > 0L) continue
                val result = operation()
                val rateLimit = (result as? ReiAnixCatalogResult.Failure)?.error as? ReiAnixCatalogError.RateLimited
                if (rateLimit != null) deferSource(source, rateLimit.retryAfterMillis ?: DEFAULT_RETRY_AFTER_MILLIS)
                return result
            } finally {
                permits.release()
            }
        }
    }

    /** Apply Retry-After to later requests from the same source without retry loops. */
    private suspend fun deferSource(source: ReiAnixCatalogSource, retryAfterMillis: Long) {
        val bounded = retryAfterMillis.coerceIn(1L, MAX_RETRY_AFTER_MILLIS)
        val until = System.currentTimeMillis() + bounded
        sourcePauseMutex.withLock {
            sourceBlockedUntilMillis[source] = maxOf(sourceBlockedUntilMillis[source] ?: 0L, until)
        }
    }

    private suspend fun awaitSourcePause(source: ReiAnixCatalogSource) {
        while (true) {
            val waitMillis = sourcePauseMillis(source)
            if (waitMillis == 0L) return
            delay(waitMillis)
        }
    }

    private suspend fun sourcePauseMillis(source: ReiAnixCatalogSource): Long = sourcePauseMutex.withLock {
        val until = sourceBlockedUntilMillis[source] ?: return@withLock 0L
        val wait = (until - System.currentTimeMillis()).coerceAtLeast(0L)
        if (wait == 0L) sourceBlockedUntilMillis.remove(source)
        wait
    }

    suspend fun activeRequestCount(): Int = mutex.withLock { inFlight.size }

    /** Cancels pending work and permanently closes this coordinator. */
    fun cancelAll() {
        ownerJob.cancel()
    }

    companion object {
        const val DEFAULT_MAX_CONCURRENT_REQUESTS = 4
        const val DEFAULT_REQUEST_TIMEOUT_MILLIS = 20_000L
        const val MAX_ALLOWED_CONCURRENT_REQUESTS = 16
        const val MIN_TIMEOUT_MILLIS = 100L
        const val MAX_TIMEOUT_MILLIS = 120_000L
        const val MAX_OPERATION_KEY_LENGTH = 256
        const val DEFAULT_RETRY_AFTER_MILLIS = 2_000L
        const val MAX_RETRY_AFTER_MILLIS = 6L * 60L * 60L * 1_000L
    }
}
