package com.reianix.reianix_local.data.artwork

import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import android.os.Process
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import android.os.Handler
import android.os.HandlerThread
import android.view.Choreographer
import java.io.InterruptedIOException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import okhttp3.Interceptor
import okhttp3.ResponseBody
import okio.BufferedSource
import okio.ForwardingSource
import okio.Buffer
import okio.buffer

/**
 * Process-wide artwork-only admission policy. No changes to player, scanner,
 * episode extraction, stored resolutions, caches or Android's main thread.
 */
internal object ReiAnixArtworkWorkPolicy {
    private val lock = java.lang.Object()
    private data class Viewport(val scrolling: Boolean, val ids: Set<Long>)
    private val viewports = HashMap<Any, Viewport>()
    @Volatile private var visibleIds: Set<Long> = emptySet()
    @Volatile private var scrolling = false
    @Volatile private var pressureUntil = 0L
    private var slowFrames = 0
    private var transferActive = false
    private val activeUrl = MutableStateFlow<String?>(null)
    // One shared network lane: null while queued, decoding or reading cache.
    val activeTransferUrl = activeUrl.asStateFlow()
    private val activeCoverRequests = AtomicInteger(0)
    private val presentationMutex = Mutex()
    private val waiters = ArrayList<Waiter>()
    private class Waiter(val since: Long, val visible: () -> Boolean)

    private fun backgroundExecutor(name: String, count: Int) =
        Executors.newFixedThreadPool(count) { runnable ->
            Thread({
                runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
                runnable.run()
            }, name).apply { isDaemon = true }
        }

    // Native image validation and non-thumbnail Coil decoding share a single
    // background CPU lane. Network/disk waiting never uses this executor.
    val decodeDispatcher = backgroundExecutor("ReiAnix-cover-decode", 1).asCoroutineDispatcher()
    val transferDispatcher = backgroundExecutor("ReiAnix-cover-transfer", 2).asCoroutineDispatcher()

    fun <T> validate(block: () -> T): T {
        coverRequestStarted()
        try { return runBlocking(decodeDispatcher) { block() } }
        finally { coverRequestFinished() }
    }

    fun coverRequestStarted() { activeCoverRequests.incrementAndGet() }
    fun coverRequestFinished() { activeCoverRequests.decrementAndGet() }

    suspend fun paceDecodedCover() = presentationMutex.withLock { awaitPresentationFrame() }

    fun updateViewport(owner: Any, isScrolling: Boolean, ids: Set<Long>) {
        synchronized(lock) {
            val value = Viewport(isScrolling, ids)
            if (viewports[owner] == value) return
            viewports[owner] = value
            rebuildViewport()
        }
    }

    fun removeViewport(owner: Any) {
        synchronized(lock) {
            if (viewports.remove(owner) != null) rebuildViewport()
        }
    }

    private fun rebuildViewport() {
        visibleIds = viewports.values.flatMapTo(HashSet()) { it.ids }
        scrolling = viewports.values.any { it.scrolling }
        lock.notifyAll()
    }

    fun isVisible(id: Long): Boolean = id in visibleIds
    fun prioritize(ids: List<Long>): List<Long> {
        val visible = visibleIds
        if (visible.isEmpty() || ids.size < 2) return ids
        val (foreground, background) = ids.partition { it in visible }
        return foreground + background
    }
    fun underPressure(): Boolean = scrolling || SystemClock.elapsedRealtime() < pressureUntil

    // Require repeated slow frames, not a single transient frame. A quiet
    // interval automatically restores normal admission. No per-frame UI state.
    private fun recordFrame(durationNs: Long, budgetNs: Long) {
        synchronized(lock) {
            if (durationNs > budgetNs * 2) slowFrames = (slowFrames + 1).coerceAtMost(4)
            else slowFrames = (slowFrames - 1).coerceAtLeast(0)
            if (slowFrames >= 3) {
                pressureUntil = SystemClock.elapsedRealtime() + 450L
                lock.notifyAll()
            }
        }
    }

    /** Attach only while the foreground UI is resumed. */
    fun observeWindow(window: Window): AutoCloseable {
        val thread = HandlerThread("ReiAnix-cover-frames", Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
        val rate = window.decorView.display?.refreshRate?.takeIf { it >= 30f } ?: 60f
        val budgetNs = (1_000_000_000.0 / rate).toLong()
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, _ ->
            // Ignore historical metrics when no artwork transfer is pending.
            val busy = activeCoverRequests.get() > 0 || synchronized(lock) { transferActive || waiters.isNotEmpty() }
            if (busy) recordFrame(metrics.getMetric(FrameMetrics.TOTAL_DURATION), budgetNs)
            else synchronized(lock) { slowFrames = 0 }
        }
        window.addOnFrameMetricsAvailableListener(listener, Handler(thread.looper))
        return AutoCloseable {
            window.removeOnFrameMetricsAvailableListener(listener)
            thread.quitSafely()
            synchronized(lock) {
                slowFrames = 0
                pressureUntil = 0L
                lock.notifyAll()
            }
        }
    }

    class Lease internal constructor(private val release: () -> Unit) : AutoCloseable {
        private val closed = AtomicBoolean(false)
        override fun close() { if (closed.compareAndSet(false, true)) release() }
    }

    /**
     * One HTTP body at a time across the canonical downloader and Coil.
     * Visible requests can pass waiting background requests, but waiting work
     * ages into the same priority class to avoid indefinite starvation.
     * Admission checks do not delay an idle queue in normal conditions.
     */
    fun acquireTransfer(visible: () -> Boolean, transferUrl: String? = null, checkActive: () -> Unit): Lease {
        val waiter = Waiter(SystemClock.elapsedRealtime(), visible)
        synchronized(lock) {
            waiters.add(waiter)
            try {
                while (true) {
                    checkActive()
                    val now = SystemClock.elapsedRealtime()
                    fun urgent(w: Waiter) = w.visible() || now - w.since >= 900L
                    val next = waiters.firstOrNull(::urgent) ?: waiters.firstOrNull()
                    if (!transferActive && next === waiter &&
                        (urgent(waiter) || !underPressure())) {
                        transferActive = true
                        activeUrl.value = transferUrl
                        waiters.remove(waiter)
                        return Lease {
                            synchronized(lock) {
                                activeUrl.value = null
                                transferActive = false
                                lock.notifyAll()
                            }
                        }
                    }
                    try { lock.wait(40L) }
                    catch (interrupted: InterruptedException) {
                        Thread.currentThread().interrupt()
                        throw InterruptedIOException("Artwork transfer interrupted")
                    }
                }
            } finally {
                waiters.remove(waiter)
                lock.notifyAll()
            }
        }
    }

    /** Hold admission through actual body consumption, not only HTTP headers. */
    fun coilNetworkInterceptor(): Interceptor = Interceptor { chain ->
        val lease = acquireTransfer(visible = { true }, transferUrl = chain.request().url.toString()) {
            if (chain.call().isCanceled()) throw InterruptedIOException("Artwork request cancelled")
        }
        try {
            val response = chain.proceed(chain.request())
            val body = response.body
            if (body == null) {
                lease.close()
                response
            } else {
                response.newBuilder().body(object : ResponseBody() {
                    private val buffered = object : ForwardingSource(body.source()) {
                        override fun read(sink: Buffer, byteCount: Long): Long {
                            try {
                                return super.read(sink, byteCount).also { if (it == -1L) lease.close() }
                            } catch (failure: Throwable) {
                                lease.close()
                                throw failure
                            }
                        }
                        override fun close() {
                            try { super.close() } finally { lease.close() }
                        }
                    }.buffer()
                    override fun contentType() = body.contentType()
                    override fun contentLength() = body.contentLength()
                    override fun source(): BufferedSource = buffered
                }).build()
            }
        } catch (failure: Throwable) {
            lease.close()
            throw failure
        }
    }

    /** Yield catalogue presentation to a frame; bounded if the window is hidden. */
    suspend fun awaitPresentationFrame() {
        withTimeoutOrNull(50L) {
            suspendCancellableCoroutine<Unit> { continuation ->
                val choreographer = Choreographer.getInstance()
                val callback = Choreographer.FrameCallback {
                    if (continuation.isActive) continuation.resume(Unit)
                }
                choreographer.postFrameCallback(callback)
                continuation.invokeOnCancellation { choreographer.removeFrameCallback(callback) }
            }
        }
    }

    val COVER_EXTRA = coil3.Extras.Key(false)
    fun publicationBatchLimit(): Int = if (underPressure()) 2 else 6
}
