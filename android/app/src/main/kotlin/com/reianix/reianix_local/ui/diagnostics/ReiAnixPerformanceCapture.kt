package com.reianix.reianix_local.ui.diagnostics

import android.content.Context
import android.os.Build
import android.os.Debug
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.metrics.performance.FrameData
import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Process-local, explicitly started capture. No periodic work, file writes,
 * network requests or frame tracking when disabled. Only fixed operation labels
 * and aggregate timings are accepted; no media paths, URLs or account data.
 */
internal object ReiAnixPerformanceCapture {
    enum class Status { IDLE, RECORDING, READY }
    private val mutableStatus = MutableStateFlow(Status.IDLE)
    val status = mutableStatus.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val lock = Any()
    private const val MAX_SECONDS = 180
    private const val MAX_SLOW_FRAMES = 600
    @Volatile private var active: Session? = null
    @Volatile private var route = "unknown"
    private var finished: Session? = null
    private var sampler: Job? = null

    private class Stats {
        var count = 0L
        var totalNs = 0L
        var maxNs = 0L
        var mainCount = 0L
        var mainTotalNs = 0L
        var asyncCount = 0L
        var asyncStartedOnMain = 0L
        var jank = 0L
        var over60 = 0L
        var over90 = 0L
        var over120 = 0L
        var over100Ms = 0L
        fun add(ns: Long, main: Boolean = false, slow: Boolean = false,
            async: Boolean = false, startedOnMain: Boolean = false) {
            count++
            totalNs += ns
            maxNs = maxOf(maxNs, ns)
            if (main) { mainCount++; mainTotalNs += ns }
            if (async) {
                asyncCount++
                if (startedOnMain) asyncStartedOnMain++
            }
            if (slow) jank++
        }
        fun addFrame(ns: Long, jankStatsJank: Boolean) {
            add(ns, slow = jankStatsJank)
            if (ns > 16_666_667L) over60++
            if (ns > 11_111_111L) over90++
            if (ns > 8_333_333L) over120++
            if (ns >= 100_000_000L) over100Ms++
        }
        fun json(frameStats: Boolean = false) = JSONObject().put("count", count)
            .put("total_ms", totalNs / 1e6).put("max_ms", maxNs / 1e6)
            .put("main_count", mainCount).put("main_total_ms", mainTotalNs / 1e6)
            .put("jank_count", jank)
            .put("async_count", asyncCount)
            .put("async_started_on_main_count", asyncStartedOnMain)
            .apply {
                if (frameStats) {
                    put("ui_over_60fps_budget_count", over60)
                    put("ui_over_90fps_budget_count", over90)
                    put("ui_over_120fps_budget_count", over120)
                    put("ui_at_least_100ms_count", over100Ms)
                }
            }
    }

    private class Bucket {
        val operations = linkedMapOf<String, Stats>()
        val frames = linkedMapOf<String, Stats>()
    }

    private data class SlowFrame(val offsetMs: Long, val durationNs: Long, val route: String, val jankStatsJank: Boolean)
    private class Session(val startNs: Long, val startedAt: Long, val device: JSONObject) {
        var endNs = startNs
        var reason = "user"
        val buckets = sortedMapOf<Int, Bucket>()
        val operations = linkedMapOf<String, Stats>()
        val frames = linkedMapOf<String, Stats>()
        val slowFrames = ArrayList<SlowFrame>()
        var omittedSlowFrames = 0L
        val samples = ArrayList<JSONObject>()
        var foregroundTransitions = 0
        var trackingError = false
        var publishedBytes = 0L
        fun bucket(now: Long): Bucket = buckets.getOrPut(
            ((now - startNs).coerceAtLeast(0L) / 1_000_000_000L).toInt().coerceIn(0, MAX_SECONDS)
        ) { Bucket() }
    }

    internal class Span internal constructor(internal val sessionIdentity: Any, internal val startNs: Long,
        internal val name: String, internal val startedOnMain: Boolean, internal val async: Boolean)

    fun setRoute(value: String?) {
        val label = value?.substringBefore('/')?.substringBefore('?')
        route = when (label) {
            "home", "library", "search", "my_list", "collections", "settings",
            "settings_general", "profile", "storage", "organize", "recovery",
            "collector", "timeline", "details", "anilist_details", "player" ->
                label.orEmpty()
            else -> "other"
        }
    }

    fun start(context: Context) {
        synchronized(lock) {
            if (active != null) return
            val device = JSONObject().put("app_version", BuildConfig.VERSION_NAME)
                .put("android_api", Build.VERSION.SDK_INT)
                .put("manufacturer", Build.MANUFACTURER).put("model", Build.MODEL)
                .put("available_processors", Runtime.getRuntime().availableProcessors())
            val manager = context.getSystemService(android.app.ActivityManager::class.java)
            if (manager != null) device.put("low_ram_device", manager.isLowRamDevice)
            val session = Session(SystemClock.elapsedRealtimeNanos(), System.currentTimeMillis(), device)
            finished = null
            active = session
            mutableStatus.value = Status.RECORDING
            sampler = scope.launch {
                while (active === session) {
                    sample(session)
                    if (SystemClock.elapsedRealtimeNanos() - session.startNs >= MAX_SECONDS * 1_000_000_000L) {
                        synchronized(lock) { if (active === session) stop("time_limit") }
                        break
                    }
                    delay(1_000L)
                }
            }
        }
    }

    fun stop(reason: String = "user") {
        synchronized(lock) {
            val session = active ?: return
            session.endNs = SystemClock.elapsedRealtimeNanos()
            session.reason = reason
            active = null
            finished = session
            mutableStatus.value = Status.READY
            sampler?.cancel()
            sampler = null
        }
    }

    fun foregroundChanged() {
        val session = active ?: return
        synchronized(lock) { if (active === session) session.foregroundTransitions++ }
    }

    fun trackingFailed() {
        val session = active ?: return
        synchronized(lock) { if (active === session) session.trackingError = true }
    }

    fun begin(name: String, async: Boolean = false): Span? {
        val session = active ?: return null
        return Span(session, SystemClock.elapsedRealtimeNanos(), name,
            Looper.myLooper() == Looper.getMainLooper(), async)
    }

    fun end(span: Span?) {
        if (span == null) return
        val session = active ?: return
        if (session !== span.sessionIdentity) return
        val now = SystemClock.elapsedRealtimeNanos()
        val ns = (now - span.startNs).coerceAtLeast(0L)
        synchronized(lock) {
            if (active !== session) return
            val synchronousMain = span.startedOnMain && !span.async
            session.operations.getOrPut(span.name) { Stats() }
                .add(ns, main = synchronousMain, async = span.async, startedOnMain = span.startedOnMain)
            session.bucket(now).operations.getOrPut(span.name) { Stats() }
                .add(ns, main = synchronousMain, async = span.async, startedOnMain = span.startedOnMain)
        }
    }

    inline fun <T> measure(name: String, block: () -> T): T {
        val span = begin(name)
        try { return block() } finally { end(span) }
    }

    suspend inline fun <T> measureAsync(name: String, block: () -> T): T {
        val span = begin(name, async = true)
        try { return block() } finally { end(span) }
    }

    fun count(name: String, bytes: Long = 0L) {
        val session = active ?: return
        val now = SystemClock.elapsedRealtimeNanos()
        synchronized(lock) {
            if (active !== session) return
            session.operations.getOrPut(name) { Stats() }.add(0L)
            session.bucket(now).operations.getOrPut(name) { Stats() }.add(0L)
            session.publishedBytes += bytes.coerceAtLeast(0L)
        }
    }

    fun frame(frame: FrameData) {
        val session = active ?: return
        val now = SystemClock.elapsedRealtimeNanos()
        val label = route
        val duration = frame.frameDurationUiNanos.coerceAtLeast(0L)
        synchronized(lock) {
            if (active !== session) return
            val jankStatsJank = frame.isJank
            session.frames.getOrPut(label) { Stats() }.addFrame(duration, jankStatsJank)
            session.bucket(now).frames.getOrPut(label) { Stats() }.addFrame(duration, jankStatsJank)
            // Keep the raw JankStats decision, but count UI deadline overruns
            // independently, including stalls the platform heuristic missed.
            if (jankStatsJank || duration > 16_666_667L) {
                if (session.slowFrames.size < MAX_SLOW_FRAMES) {
                    session.slowFrames.add(SlowFrame((now - session.startNs) / 1_000_000L, duration, label, jankStatsJank))
                } else session.omittedSlowFrames++
            }
        }
    }

    private fun sample(session: Session) {
        val runtime = Runtime.getRuntime()
        val now = SystemClock.elapsedRealtimeNanos()
        val values = JSONObject().put("offset_ms", (now - session.startNs) / 1_000_000L)
            .put("process_cpu_ms_cumulative", Process.getElapsedCpuTime())
            .put("java_heap_used_bytes", runtime.totalMemory() - runtime.freeMemory())
            .put("java_heap_max_bytes", runtime.maxMemory())
            .put("native_heap_allocated_bytes", Debug.getNativeHeapAllocatedSize())
        for (key in listOf("art.gc.gc-count", "art.gc.gc-time", "art.gc.blocking-gc-count", "art.gc.blocking-gc-time")) {
            runCatching { Debug.getRuntimeStat(key)?.toLongOrNull() }.getOrNull()?.let { values.put(key, it) }
        }
        synchronized(lock) {
            if (active === session && session.samples.size <= MAX_SECONDS) session.samples.add(values)
        }
    }

    // Only completed captures are exported. The frozen session is never mutated.
    fun report(): String? {
        val session = synchronized(lock) { finished } ?: return null
        fun stats(map: Map<String, Stats>, frameStats: Boolean = false) = JSONObject().apply {
            map.forEach { (key, value) -> put(key, value.json(frameStats)) }
        }
        return JSONObject()
            .put("format", "reianix-performance-v2")
            .put("device", session.device)
            .put("started_at_epoch_ms", session.startedAt)
            .put("duration_ms", (session.endNs - session.startNs) / 1_000_000L)
            .put("stop_reason", session.reason)
            .put("foreground_transitions", session.foregroundTransitions)
            .put("frame_tracking_error", session.trackingError)
            .put("downloaded_artwork_bytes", session.publishedBytes)
            .put("operations", stats(session.operations))
            .put("frames_by_route", stats(session.frames, frameStats = true))
            .put("timeline_1s", JSONArray().apply {
                session.buckets.forEach { (second, bucket) ->
                    put(JSONObject().put("second", second).put("operations", stats(bucket.operations))
                        .put("frames_by_route", stats(bucket.frames, frameStats = true)))
                }
            })
            .put("slow_frames", JSONArray().apply {
                session.slowFrames.forEach { put(JSONObject().put("offset_ms", it.offsetMs)
                    .put("ui_duration_ms", it.durationNs / 1e6).put("route", it.route)
                    .put("jankstats_jank", it.jankStatsJank)) }
            })
            .put("slow_frames_omitted", session.omittedSlowFrames)
            .put("process_samples", JSONArray().apply { session.samples.forEach { put(it) } })
            .put("limitations", "UI frame budgets are fixed reference thresholds, not measured refresh rate or GPU time. jank_count is raw JankStats. Async operation times include suspension; main_count excludes those spans. Not a system Perfetto or scheduler trace.")
            .toString(2)
    }
}
