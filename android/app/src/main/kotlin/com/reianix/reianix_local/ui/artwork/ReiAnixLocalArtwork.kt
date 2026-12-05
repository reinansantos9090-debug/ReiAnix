package com.reianix.reianix_local.ui.artwork

import com.reianix.reianix_local.data.artwork.ReiAnixArtworkWorkPolicy

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithCache
import android.content.Context
import android.net.Uri
import com.reianix.reianix_local.security.ReiAnixPrivateLog as Log
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.reianix.reianix_local.data.artwork.ReiAnixActivePosterDownloads
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.BitmapImage
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Dimension
import coil3.size.Scale
import coil3.size.Size
import com.reianix.reianix_local.ui.ReiAnixArtworkMissingState
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal data class CinematicArtwork(val image: androidx.compose.ui.graphics.ImageBitmap, val tone: androidx.compose.ui.graphics.Color)
internal val LocalCinematicArtworkReceiver = staticCompositionLocalOf<((CinematicArtwork?) -> Unit)?> { null }

private data class BackdropLook(
    val focus: androidx.compose.ui.BiasAlignment,
    val color: androidx.compose.ui.graphics.Color,
    val contrast: BannerContrast,
)
private data class BackdropPixels(val width: Int, val height: Int, val pixels: IntArray)
private val backdropLooks = android.util.LruCache<String, BackdropLook>(32)
private val cinematicBackdrops = android.util.LruCache<String, CinematicArtwork>(32)

private fun sampleBackdrop(bitmap: android.graphics.Bitmap): BackdropPixels {
    // Work on a small, bounded copy of an already decoded banner, off the UI thread.
    val w = 96
    val h = (w.toFloat() * bitmap.height / bitmap.width).roundToInt().coerceIn(32, 96)
    val sample = android.graphics.Bitmap.createScaledBitmap(bitmap, w, h, true)
    val pixels = IntArray(w * h)
    sample.getPixels(pixels, 0, w, 0, 0, w, h)
    if (sample !== bitmap) sample.recycle()
    return BackdropPixels(w, h, pixels)
}

private fun analyzeBackdrop(sample: BackdropPixels): BackdropLook {
    val (w, h, pixels) = sample
    fun luminance(p: Int) = ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10
    val columns = FloatArray(w)
    var red = 0L
    var green = 0L
    var blue = 0L
    for (y in 0 until h) for (x in 0 until w) {
        val p = pixels[y * w + x]
        red += p shr 16 and 255
        green += p shr 8 and 255
        blue += p and 255
        if (x > 0 && x < w - 1 && y > h / 12 && y < h * 4 / 5) {
            val rowWeight = 1f - kotlin.math.abs(y.toFloat() / h - .40f)
            val contrast = kotlin.math.abs(luminance(pixels[y * w + x + 1]) -
                luminance(pixels[y * w + x - 1])) +
                kotlin.math.abs(luminance(p) - luminance(pixels[(y - 1) * w + x]))
            columns[x] += contrast.coerceAtMost(100) * rowWeight
        }
    }
    // Prefer a substantial contiguous region, rather than one isolated bright edge.
    val window = (w * .42f).roundToInt()
    var best = (w - window) / 2
    var score = -1f
    for (x in 0..w-window) {
        var sum = 0f
        for (j in x until x + window) sum += columns[j]
        sum *= 1f - .12f * kotlin.math.abs((x + window / 2f) / w - .5f)
        if (sum > score) { score = sum; best = x }
    }
    val bias = if (score <= 0f) 0f else (2f * best / (w - window) - 1f).coerceIn(-.8f, .8f)
    val count = pixels.size.toLong()
    val color = androidx.compose.ui.graphics.Color(android.graphics.Color.rgb(
        (red / count).toInt(), (green / count).toInt(), (blue / count).toInt()))
    return BackdropLook(androidx.compose.ui.BiasAlignment(bias, 0f), color, analyzeBannerContrast(w, h, pixels))
}

private fun createCinematicBackdrop(sample: BackdropPixels, color: androidx.compose.ui.graphics.Color): CinematicArtwork {
    val (w, h, pixels) = sample
    // Three separable box passes approximate a broad Gaussian blur without a GPU
    // effect on every frame. Cache only this tiny backdrop, not the source bitmap.
    val scratch = IntArray(pixels.size)
    val radius = (min(w, h) / 8).coerceAtLeast(3)
    fun pass(src: IntArray, dst: IntArray, horizontal: Boolean) {
        val length = if (horizontal) w else h
        val rows = if (horizontal) h else w
        val divisor = radius * 2 + 1
        for (row in 0 until rows) {
            fun index(i: Int) = if (horizontal) row * w + i else i * w + row
            var r = 0; var g = 0; var b = 0
            for (i in -radius..radius) {
                val p = src[index(i.coerceIn(0, length - 1))]
                r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255
            }
            for (i in 0 until length) {
                dst[index(i)] = android.graphics.Color.rgb(r / divisor, g / divisor, b / divisor)
                val left = src[index((i - radius).coerceIn(0, length - 1))]
                val right = src[index((i + radius + 1).coerceIn(0, length - 1))]
                r += (right shr 16 and 255) - (left shr 16 and 255)
                g += (right shr 8 and 255) - (left shr 8 and 255)
                b += (right and 255) - (left and 255)
            }
        }
    }
    repeat(3) { pass(pixels, scratch, true); pass(scratch, pixels, false) }
    val blurred = android.graphics.Bitmap.createBitmap(pixels, w, h, android.graphics.Bitmap.Config.ARGB_8888)
    return CinematicArtwork(blurred.asImageBitmap(), color)
}

private object ArtworkPulse : android.view.Choreographer.FrameCallback {
    private var users = 0
    val phase = androidx.compose.runtime.mutableFloatStateOf(0f)
    fun attach() {
        if (++users == 1) android.view.Choreographer.getInstance().postFrameCallback(this)
    }
    fun detach() {
        if (--users == 0) android.view.Choreographer.getInstance().removeFrameCallback(this)
    }
    override fun doFrame(frameTimeNanos: Long) {
        phase.floatValue = (frameTimeNanos % 1400000000L) / 1400000000f
        if (users > 0) android.view.Choreographer.getInstance().postFrameCallback(this)
    }
}

private val artworkShimmerColors = listOf(
    androidx.compose.ui.graphics.Color.Transparent,
    androidx.compose.ui.graphics.Color.White.copy(alpha = .09f),
    androidx.compose.ui.graphics.Color.Transparent,
)

// Observe only the matching boolean. Other posters remain static and never
// subscribe to the frame clock. A newly admitted native retry can animate
// even if the earlier Coil request failed or no provider URL was known.
@Composable
private fun DownloadingPosterPlaceholder(modifier: Modifier, shape: Shape, decorated: Boolean, keys: Set<String>) {
    Box(modifier = if (decorated) modifier.posterTopDecoration(shape) else modifier) {
        if (keys.isNotEmpty() &&
            com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive.current &&
            com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy.systemAnimationsEnabled()
        ) {
            val matching = remember(keys) {
                ReiAnixActivePosterDownloads.activeKeys.map { active -> keys.any { it in active } }.distinctUntilChanged()
            }
            val downloading by matching.collectAsStateWithLifecycle(
                initialValue = keys.any { it in ReiAnixActivePosterDownloads.activeKeys.value },
            )
            if (downloading) PosterPlaceholderShimmer(Modifier.matchParentSize())
        }
    }
}

// Same 1.4-second empty-poster shimmer as the animated revision of PR #569.
// Reuse the existing clock instead of running a second animation scheduler.
@Composable
private fun PosterPlaceholderShimmer(modifier: Modifier) {
    val active = com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive.current &&
        com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy.systemAnimationsEnabled()
    if (!active) return

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        var attached = false
        fun sync() {
            val shouldAttach = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            if (attached != shouldAttach) {
                attached = shouldAttach
                if (attached) ArtworkPulse.attach() else ArtworkPulse.detach()
            }
        }
        val observer = LifecycleEventObserver { _, _ -> sync() }
        lifecycle.addObserver(observer)
        sync()
        onDispose {
            lifecycle.removeObserver(observer)
            if (attached) ArtworkPulse.detach()
        }
    }
    Box(modifier.drawWithCache {
        val halfWidth = size.width * .3f
        val gradientSize = DrawSize(halfWidth * 2f + 1f, size.height)
        val brush = Brush.horizontalGradient(artworkShimmerColors, endX = gradientSize.width)
        onDrawBehind {
            val x = (ArtworkPulse.phase.floatValue * 2f - .5f) * size.width
            translate(left = x - halfWidth) { drawRect(brush, size = gradientSize) }
        }
    })
}

private class BackdropPresentation(cacheKey: String) {
    var sourceBitmap by mutableStateOf<android.graphics.Bitmap?>(null)
    var look by mutableStateOf(backdropLooks.get(cacheKey))
    var cinema by mutableStateOf<CinematicArtwork?>(null)
}

@Composable
private fun rememberBackdropPresentation(
    cacheKey: String,
    identity: String?,
    localCinema: Boolean = false,
): BackdropPresentation {
    val presentation = remember(cacheKey) { BackdropPresentation(cacheKey).apply {
        if (localCinema || identity?.endsWith(":backdrop") == true) cinema = cinematicBackdrops.get(cacheKey)
    } }
    val receiver = LocalCinematicArtworkReceiver.current.takeIf { identity?.endsWith(":backdrop") == true }
    val needsCinema = receiver != null || localCinema
    val cinema = if (needsCinema) presentation.cinema else null
    val bitmap = if (presentation.look == null || (needsCinema && cinema == null)) presentation.sourceBitmap else null
    androidx.compose.runtime.LaunchedEffect(bitmap, cacheKey, needsCinema) {
        val image = bitmap ?: return@LaunchedEffect
        val cachedLook = presentation.look
        val makeCinema = needsCinema && cinema == null
        val analyzed = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching {
                val sample = sampleBackdrop(image)
                val look = cachedLook ?: analyzeBackdrop(sample)
                look to if (makeCinema) createCinematicBackdrop(sample, look.color) else null
            }.getOrNull()
        } ?: return@LaunchedEffect
        val (look, cinema) = analyzed
        if (cachedLook == null) {
            backdropLooks.put(cacheKey, look)
            presentation.look = look
        }
        if (cinema != null) {
            cinematicBackdrops.put(cacheKey, cinema)
            presentation.cinema = cinema
        }
    }
    androidx.compose.runtime.LaunchedEffect(cinema, receiver) {
        if (cinema != null) receiver?.invoke(cinema)
    }
    return presentation
}

private const val TAG = "ReiAnixLocalArtwork"

/** A single shell-provided preference. The default keeps existing fast image rendering. */
val LocalReiAnixRemoteArtworkAllowed = staticCompositionLocalOf { true }

/**
 * Holds ONLY memory-cache keys (never Bitmaps or Drawables). On a return from
 * Home/Details to Library, Coil can paint the previous successful decode while
 * resolving a changed target size or local-file revision of that SAME source.
 *
 * This supplements Coil's memory/disk caches without pinning large posters or
 * modifying their download order. An evicted entry simply yields no placeholder.
 */
internal class ArtworkLastSuccessfulMemoryKeys(private val maxEntries: Int = 128) {
    init { require(maxEntries > 0) }
    private data class SuccessKeyEntry(
        val source: String,
        val revision: String,
        val memoryKey: String,
    )
    private val entries = object : LinkedHashMap<String, SuccessKeyEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, SuccessKeyEntry>?,
        ): Boolean = size > maxEntries
    }

    private fun slot(identity: String, type: String) = type + "|" + identity

    @Synchronized
    fun placeholderKey(
        identity: String,
        type: String,
        source: String,
        revision: String,
        currentKey: String,
    ): String {
        // Never show a different candidate or stale regenerated file.
        return entries[slot(identity, type)]?.takeIf {
            it.source == source && it.revision == revision
        }?.memoryKey ?: currentKey
    }

    @Synchronized
    fun recordSuccess(
        identity: String,
        type: String,
        source: String,
        revision: String,
        key: String,
    ) {
        entries[slot(identity, type)] = SuccessKeyEntry(source, revision, key)
    }
}

private val lastSuccessfulArtworkKeys = ArtworkLastSuccessfulMemoryKeys()

/**
 * Skips recently failed remote URLs only when another artwork candidate exists.
 * The first request is always immediate; a failed URL becomes eligible again
 * after a short cooldown. Local files are never suppressed.
 */
internal class ArtworkRemoteFailureCooldown(
    private val retryAfterMillis: Long = 15_000L,
    private val maxEntries: Int = 128,
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    init {
        require(retryAfterMillis > 0)
        require(maxEntries > 0)
    }
    private val failedAt = object : LinkedHashMap<String, Long>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun recordFailure(source: String) {
        if (artworkSourceKind(source) == "remote_http") failedAt[source] = nowMillis()
    }

    @Synchronized
    fun recordSuccess(source: String) {
        failedAt.remove(source)
    }

    @Synchronized
    fun nextCandidateIndex(candidates: List<String>, fromIndex: Int): Int? {
        var fallback: Int? = null
        for (index in fromIndex.coerceAtLeast(0) until candidates.size) {
            if (fallback == null) fallback = index
            val source = candidates[index]
            val failedTime = failedAt[source] ?: return index
            val elapsed = nowMillis() - failedTime
            if (elapsed >= retryAfterMillis || elapsed < 0L) {
                failedAt.remove(source)
                return index
            }
        }
        // Preserve the ability to recover even if every candidate recently failed.
        return fallback
    }
}

private val recentRemoteArtworkFailures = ArtworkRemoteFailureCooldown()

/**
 * One process-wide Coil loader for Compose artwork.
 *
 * ReiAnixArtworkService owns persistent artwork materialization for Compose.
 * Coil renders local results and may temporarily use an external URL while native
 * download completes; Coil caches do not replace canonical SQLite artwork records.
 */
private object ReiAnixArtworkImageLoader {
    // Reuse the Application's Coil image loader. A second loader used to create
    // an independent bitmap cache and could fetch an identical cover again.
    fun get(context: Context): ImageLoader = SingletonImageLoader.get(context.applicationContext)
}

/**
 * Artwork resolution order:
 * 1. materialized/local path
 * 2. cache/fallback local path
 * 3. external URL
 * 4. external fallback URL
 *
 * A failed candidate advances once. There is no retry loop and no permanent
 * "missing" state while a viable later candidate exists.
 */
@Composable
fun ReiAnixLocalArtwork(
    localPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: String = "Sem arte",
    maxDimensionPx: Int = 1024,
    shape: Shape = ReiAnixTokens.Shapes.artwork,
    identity: String? = null,
    artworkType: String = "poster",
    fallbackLocalPath: String? = null,
    externalUrl: String? = null,
    fallbackExternalUrl: String? = null,
    sourceRevisions: Map<String, String> = emptyMap(),
    clipArtwork: Boolean = true,
    posterDecoration: Boolean = false,
    exactPosterSlotPx: IntSize? = null,
    adaptiveBannerContrast: Boolean = true,
    preserveBannerFraming: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val remoteAllowed = LocalReiAnixRemoteArtworkAllowed.current

    // Source selection, identity and the Coil loader are independent of layout.
    // Hoist them out of BoxWithConstraints so each lazy item subcomposes only
    // the image request whose first-frame dimensions must remain exact.
    val candidates = remember(localPath, fallbackLocalPath, externalUrl, fallbackExternalUrl, artworkType, remoteAllowed, preserveBannerFraming) {
        if (preserveBannerFraming) homeBackdropCandidates(localPath, fallbackLocalPath, externalUrl, fallbackExternalUrl, remoteAllowed)
        else artworkCandidatesForType(
            artworkType = artworkType,
            localPath = localPath,
            fallbackLocalPath = fallbackLocalPath,
            externalUrl = externalUrl,
            fallbackExternalUrl = fallbackExternalUrl,
            allowRemoteArtwork = remoteAllowed,
        )
    }
    val stableIdentity = remember(
        identity,
        localPath,
        fallbackLocalPath,
        externalUrl,
        fallbackExternalUrl,
    ) {
        identity?.trim().takeUnless { it.isNullOrEmpty() }
            ?: candidates.firstOrNull().orEmpty()
    }
    var candidateIndex by remember(stableIdentity, candidates) {
        mutableIntStateOf(recentRemoteArtworkFailures.nextCandidateIndex(candidates, 0) ?: 0)
    }
    val source = candidates.getOrNull(candidateIndex)
    var isMissing by remember(stableIdentity, candidates) {
        mutableStateOf(false)
    }
    val imageLoader = ReiAnixArtworkImageLoader.get(context)
    val downloadKeys = remember(stableIdentity, candidates) {
        buildSet {
            if (stableIdentity.startsWith("anime:") && stableIdentity.substringAfter(':').toLongOrNull() != null) add(stableIdentity)
            candidates.mapNotNullTo(this, ReiAnixActivePosterDownloads::urlKey)
        }
    }

    val artworkModifier = modifier
        .then(if (clipArtwork) Modifier.clip(shape) else Modifier)
        .then(if (posterDecoration && artworkType != "poster") Modifier.posterTopDecoration(shape) else Modifier)
        .background(MaterialTheme.colorScheme.surfaceVariant)
    val artworkContent: @Composable BoxScope.(Int, Int) -> Unit = { measuredWidthPx, measuredHeightPx ->
        // Match the actual poster slot as in #565, while retaining the existing
        // maximum decode dimension and aspect ratio when a large card exceeds it.
        val posterDimensions = if (artworkType == "poster") {
            resolvePosterDecodeDimensions(measuredWidthPx, measuredHeightPx, maxDimensionPx)
        } else null
        val requestWidthPx = posterDimensions?.first ?: requestDimension(measuredWidthPx, maxDimensionPx)
        val requestHeightPx = posterDimensions?.second ?: requestDimension(measuredHeightPx, maxDimensionPx)
        val fallbackDimensionPx = resolveTargetDimensionPx(
            widthPx = measuredWidthPx,
            heightPx = measuredHeightPx,
            maxDimensionPx = maxDimensionPx,
        )
        val effectiveWidthPx = if (requestWidthPx > 0) requestWidthPx else fallbackDimensionPx
        val effectiveHeightPx = if (requestHeightPx > 0) requestHeightPx else fallbackDimensionPx

        if (source == null) {

            ReiAnixArtworkMissingState(label = placeholder)
            if (artworkType == "poster") DownloadingPosterPlaceholder(Modifier.matchParentSize(), shape, posterDecoration, downloadKeys)
        } else if (effectiveWidthPx <= 0 || effectiveHeightPx <= 0) {

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            if (artworkType == "poster") DownloadingPosterPlaceholder(Modifier.matchParentSize(), shape, posterDecoration, downloadKeys)
        } else {
            // A regenerated local thumbnail can keep the same path; include its file
            // revision so Coil cannot continue serving a previously cached black frame.
            val banner = artworkType == "backdrop"
            val decodeScale = if (preserveBannerFraming || contentScale == ContentScale.Fit || contentScale == ContentScale.Inside) Scale.FIT else Scale.FILL
            val sourceRevision = sourceRevisions[source].orEmpty()
            val decodeSource = remember(source) { canonicalArtworkDecodeSource(source) }
            val memoryCacheKey = remember(
                decodeSource,
                sourceRevision,
                effectiveWidthPx,
                effectiveHeightPx,
                decodeScale,
                banner,
            ) {
                buildArtworkMemoryCacheKey(
                    stableIdentity = stableIdentity,
                    source = decodeSource,
                    widthPx = effectiveWidthPx,
                    heightPx = effectiveHeightPx,
                    sourceRevision = sourceRevision,
                    decodeScale = decodeScale,
                    allowHardware = !banner,
                )
            }
            val diskCacheKey = remember(source, sourceRevision) {
                buildArtworkDiskCacheKey(source, sourceRevision)
            }
            val placeholderKey = remember(stableIdentity, artworkType, decodeSource, sourceRevision, memoryCacheKey) {
                lastSuccessfulArtworkKeys.placeholderKey(
                    identity = stableIdentity,
                    type = artworkType,
                    source = decodeSource,
                    revision = sourceRevision,
                    currentKey = memoryCacheKey,
                )
            }
            val posterAnimationsEnabled = artworkType == "poster" &&
                com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive.current &&
                com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy.systemAnimationsEnabled()
            val request = remember(
                context,
                posterAnimationsEnabled,
                memoryCacheKey,
                diskCacheKey,
                placeholderKey,
                effectiveWidthPx,
                effectiveHeightPx,
            ) {
                ImageRequest.Builder(context)
                    .data(coilData(source))
                    .size(
                        Size(
                            Dimension.Pixels(effectiveWidthPx),
                            Dimension.Pixels(effectiveHeightPx),
                        ),
                    )
                    .scale(decodeScale)
                    .allowHardware(!banner)
                    .crossfade(artworkType == "poster" && posterAnimationsEnabled)
                    .memoryCacheKey(memoryCacheKey)
                    .diskCacheKey(diskCacheKey)
                    .placeholderMemoryCacheKey(placeholderKey)
                    .apply {
                        if (artworkType != "episode_thumbnail") {
                            decoderCoroutineContext(ReiAnixArtworkWorkPolicy.decodeDispatcher)
                            extras[ReiAnixArtworkWorkPolicy.COVER_EXTRA] = true
                        }
                    }
                    .build()
            }

            val backdrop = if (banner) rememberBackdropPresentation(memoryCacheKey, identity, localCinema = preserveBannerFraming) else null
            // Prefer a genuine backdrop. If the selected source is a poster,
            // always preserve its complete composition, even when unusually wide.
            val posterFallback = preserveBannerFraming && source !in
                homeBackdropCandidates(localPath, null, externalUrl, null, remoteAllowed)
            val framingScale = remember(posterFallback, preserveBannerFraming, contentScale) {
                if (!preserveBannerFraming) contentScale
                else if (posterFallback) ContentScale.Fit
                else HomeBackdropContentScale
            }
            var loading by remember(memoryCacheKey) { mutableStateOf(true) }
            // A cached placeholder is already a visible image; never animate over it.
            val posterImageVisible = if (artworkType == "poster") remember(request) { mutableStateOf(false) } else null
            if (posterImageVisible != null && !posterImageVisible.value && !isMissing) {
                DownloadingPosterPlaceholder(Modifier.matchParentSize(), shape, posterDecoration, downloadKeys)
            }
            if (loading && artworkType != "poster" && artworkType != "episode_thumbnail" && !isMissing && com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive.current &&
                com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy.systemAnimationsEnabled()) {
                androidx.compose.runtime.DisposableEffect(Unit) {
                    ArtworkPulse.attach()
                    onDispose { ArtworkPulse.detach() }
                }
                Box(Modifier.fillMaxSize().drawWithCache {
                    val halfWidth = size.width * .3f
                    val gradientSize = DrawSize(halfWidth * 2f + 1f, size.height)
                    val brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        artworkShimmerColors, endX = gradientSize.width,
                    )
                    onDrawBehind {
                        val x = (ArtworkPulse.phase.floatValue * 2f - .5f) * size.width
                        translate(left = x - halfWidth) { drawRect(brush, size = gradientSize) }
                    }
                })
            }
            if (preserveBannerFraming) {
                // Reuse the small cached cinematic bitmap generated from the
                // successful Coil decode. No second full-resolution request,
                // GPU blur, or per-frame bitmap processing.
                backdrop?.cinema?.let { cinema ->
                    Image(
                        bitmap = cinema.image,
                        contentDescription = null,
                        modifier = Modifier.matchParentSize(),
                        contentScale = ContentScale.Crop,
                    )
                    Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = .18f)))
                }
            }
            AsyncImage(
                model = request,
                imageLoader = imageLoader,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = framingScale,
                alignment = if (preserveBannerFraming) Alignment.Center else backdrop?.look?.focus ?: Alignment.Center,
                onLoading = { state ->
                    posterImageVisible?.value = state.painter != null
                },
                onSuccess = {
                    posterImageVisible?.value = true
                    loading = false
                    backdrop?.sourceBitmap = (it.result.image as? BitmapImage)?.bitmap
                    recentRemoteArtworkFailures.recordSuccess(source)
                    // The same source may become readable after its revision
                    // changes. A prior terminal failure must not keep the
                    // "Sem poster" overlay above a successfully decoded image.
                    if (isMissing) isMissing = false
                    lastSuccessfulArtworkKeys.recordSuccess(
                        identity = stableIdentity,
                        type = artworkType,
                        source = decodeSource,
                        revision = sourceRevision,
                        key = memoryCacheKey,
                    )
                },
                onError = { state ->
                    posterImageVisible?.value = false
                    loading = false
                    val error = state.result.throwable
                    recentRemoteArtworkFailures.recordFailure(source)
                    if (generateSequence(error) { it.cause }.any { it is java.net.SocketTimeoutException }) {
                        // A timeout is expected to be recoverable by another candidate.
                        // Avoid emitting an entire OkHttp stack trace for every recycled grid item.
                        Log.w(TAG, "Artwork candidate timed out candidateIndex=" + candidateIndex)
                    } else {
                        Log.w(TAG, "Artwork candidate failed candidateIndex=" + candidateIndex, error)
                    }

                    val next = recentRemoteArtworkFailures.nextCandidateIndex(candidates, candidateIndex + 1)
                    if (next != null) {
                        isMissing = false
                        candidateIndex = next
                    } else {
                        isMissing = true
                    }
                },
            )

            backdrop?.look?.takeIf { adaptiveBannerContrast }?.let { sampled ->
                val background = MaterialTheme.colorScheme.background
                val top = sampled.contrast.top * .52f
                val bottom = sampled.contrast.bottom
                // Single cached brush: no blur, extra decode, or frame-by-frame
                // pixel analysis. Preserve the middle and fade the very bottom
                // into the theme background even on an already dark banner.
                Box(Modifier.matchParentSize().drawWithCache {
                    val brush = Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = top),
                        .18f to Color.Black.copy(alpha = top * .90f),
                        .38f to Color.Transparent,
                        .58f to Color.Transparent,
                        .76f to Color.Black.copy(alpha = bottom * .16f),
                        .88f to background.copy(alpha = .18f + bottom * .30f),
                        1f to background,
                    )
                    onDrawBehind { drawRect(brush) }
                })
            }
            if (isMissing) {
                ReiAnixArtworkMissingState(label = placeholder)
                if (artworkType == "poster") DownloadingPosterPlaceholder(Modifier.matchParentSize(), shape, posterDecoration, downloadKeys)
            }
        }
    }
    val exactSize = exactPosterSlotPx?.takeIf { artworkType == "poster" && it.width > 0 && it.height > 0 }
    if (exactSize != null) {
        Box(modifier = artworkModifier, contentAlignment = Alignment.Center) {
            artworkContent(this, exactSize.width, exactSize.height)
        }
    } else {
        BoxWithConstraints(modifier = artworkModifier, contentAlignment = Alignment.Center) {
            val measuredWidthPx = if (maxWidth == Dp.Infinity) 0 else with(density) { maxWidth.toPx().roundToInt() }
            val measuredHeightPx = if (maxHeight == Dp.Infinity) 0 else with(density) { maxHeight.toPx().roundToInt() }
            artworkContent(this, measuredWidthPx, measuredHeightPx)
        }
    }
}

internal fun artworkSourceKind(source: String?): String = when {
    source.isNullOrBlank() -> "none"
    source.startsWith("https://", ignoreCase = true) ||
        source.startsWith("http://", ignoreCase = true) -> "remote_http"
    source.startsWith("content://", ignoreCase = true) -> "content_uri"
    source.startsWith("file://", ignoreCase = true) -> "file_uri"
    source.startsWith("android.resource://", ignoreCase = true) -> "android_resource"
    else -> "local_file"
}

internal fun bucketDimensionPx(dimension: Int, step: Int = 32): Int {
    if (dimension <= 0) return 0
    return ((dimension + step / 2) / step) * step
}

internal fun localArtworkSourceRevision(source: String?): String {
    if (source.isNullOrBlank()) return ""
    val file = when {
        source.startsWith("file://", ignoreCase = true) ->
            runCatching { Uri.parse(source).path?.let(::File) }.getOrNull()
        source.startsWith("content://", ignoreCase = true) ||
            source.startsWith("android.resource://", ignoreCase = true) ||
            source.startsWith("http://", ignoreCase = true) ||
            source.startsWith("https://", ignoreCase = true) -> null
        else -> runCatching { File(source) }.getOrNull()
    } ?: return ""
    if (!file.isFile) return ""
    return file.length().toString() + "-" + file.lastModified().toString()
}

internal fun buildArtworkMemoryCacheKey(
    @Suppress("UNUSED_PARAMETER") stableIdentity: String,
    source: String,
    widthPx: Int,
    heightPx: Int,
    sourceRevision: String = "",
    decodeScale: Scale = Scale.FILL,
    allowHardware: Boolean = true,
): String {
    val decodeConfig = if (allowHardware) "default" else "software"
    return "reianix-artwork|${source.length}:$source|${sourceRevision.length}:$sourceRevision|" +
        "${bucketDimensionPx(widthPx)}x${bucketDimensionPx(heightPx)}|$decodeScale|$decodeConfig"
}

private fun canonicalArtworkDecodeSource(source: String): String = when (artworkSourceKind(source)) {
    "local_file" -> File(source).absolutePath
    "file_uri" -> {
        val uri = runCatching { java.net.URI(source) }.getOrNull()
        if (uri?.rawAuthority.isNullOrEmpty() && uri?.rawQuery == null && uri?.rawFragment == null) uri?.path ?: source
        else source
    }
    "remote_http" -> source.substringBefore(':').lowercase() + ":" + source.substringAfter(':')
    else -> source
}

internal fun buildArtworkDiskCacheKey(source: String, sourceRevision: String = ""): String =
    "reianix-artwork-disk|" + source +
        if (sourceRevision.isBlank()) "" else "|revision:" + sourceRevision

internal fun localArtworkCandidates(
    localPath: String?,
    fallbackLocalPath: String?,
): List<String> =
    listOf(localPath, fallbackLocalPath)
        .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        .filterNot { candidate ->
            val scheme = candidate.substringBefore(':')
            scheme.equals("http", ignoreCase = true) ||
                scheme.equals("https", ignoreCase = true)
        }
        .distinct()

/**
 * Resolve materialized local artwork first, then configured remote candidates for
 * poster/backdrop UI. Episode thumbnails are different: they must represent pixels
 * extracted from the local video and must never silently fall back to a series poster.
 */
internal fun artworkCandidatesForType(
    artworkType: String,
    localPath: String?,
    fallbackLocalPath: String?,
    externalUrl: String?,
    fallbackExternalUrl: String?,
    allowRemoteArtwork: Boolean = true,
): List<String> = if (artworkType.equals("episode_thumbnail", ignoreCase = true)) {
    localArtworkCandidates(localPath, fallbackLocalPath)
} else {
    artworkCandidates(
        localPath, fallbackLocalPath,
        externalUrl.takeIf { allowRemoteArtwork },
        fallbackExternalUrl.takeIf { allowRemoteArtwork },
    )
}

/** Resolve materialized local artwork first, then configured remote poster/backdrop candidates. */
internal fun artworkCandidates(
    localPath: String?,
    fallbackLocalPath: String?,
    externalUrl: String?,
    fallbackExternalUrl: String?,
): List<String> {
    val local = localArtworkCandidates(localPath, fallbackLocalPath)
    val remote = listOf(externalUrl, fallbackExternalUrl)
        .mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }
        .filter { it.startsWith("https://", ignoreCase = true) }
    return (local + remote).distinct()
}

/** Home alone prioritizes the banner over a cached poster while respecting
 * the existing remote-artwork preference. Other artwork paths are unchanged. */
internal fun homeBackdropCandidates(
    localPath: String?,
    fallbackLocalPath: String?,
    externalUrl: String?,
    fallbackExternalUrl: String?,
    allowRemoteArtwork: Boolean,
): List<String> = (
    artworkCandidates(localPath, null, externalUrl.takeIf { allowRemoteArtwork }, null) +
        artworkCandidates(fallbackLocalPath, null, fallbackExternalUrl.takeIf { allowRemoteArtwork }, null)
    ).distinct()

/** Crop only when at least 90% of the original frame will stay visible.
 * Compare the decoded image aspect ratio to the actual viewport, not file names. */
internal fun homeBackdropMayCrop(sourceWidth: Float, sourceHeight: Float, targetWidth: Float, targetHeight: Float): Boolean {
    if (listOf(sourceWidth, sourceHeight, targetWidth, targetHeight).any { !it.isFinite() || it <= 0f }) return false
    val sourceRatio = sourceWidth / sourceHeight
    val targetRatio = targetWidth / targetHeight
    return min(sourceRatio / targetRatio, targetRatio / sourceRatio) >= .90f && sourceRatio >= 1f
}

private object HomeBackdropContentScale : ContentScale {
    override fun computeScaleFactor(srcSize: DrawSize, dstSize: DrawSize): androidx.compose.ui.layout.ScaleFactor {
        val scale = if (homeBackdropMayCrop(srcSize.width, srcSize.height, dstSize.width, dstSize.height))
            ContentScale.Crop else ContentScale.Fit
        return scale.computeScaleFactor(srcSize, dstSize)
    }
}

private fun coilData(source: String): Any =
    when {
        source.startsWith("content://", ignoreCase = true) ||
            source.startsWith("file://", ignoreCase = true) ||
            source.startsWith("android.resource://", ignoreCase = true) ||
            source.startsWith("http://", ignoreCase = true) ||
            source.startsWith("https://", ignoreCase = true) ->
            Uri.parse(source)
        else ->
            File(source)
    }

// Static decoration inside the existing poster clip. Cache brushes and draw
// only the non-transparent upper portion; no animation or extra graphicsLayer.
private fun Modifier.posterTopDecoration(shape: Shape): Modifier = this
    .border(
        width = 0.7.dp,
        brush = Brush.linearGradient(listOf(Color.White.copy(alpha = .22f), Color.Transparent, Color.Black.copy(alpha = .16f))),
        shape = shape,
    )
    .drawWithCache {
        val sheenHeight = size.height * .24f
        val sheen = Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = .10f), Color.Transparent),
            endY = sheenHeight.coerceAtLeast(1f),
        )
        onDrawWithContent {
            drawContent()
            if (sheenHeight > 0f && size.width > 0f) {
                drawRect(brush = sheen, size = DrawSize(size.width, sheenHeight))
            }
        }
    }

@Composable
fun ReiAnixPoster(
    localPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    identity: String? = null,
    fallbackLocalPath: String? = null,
    maxDimensionPx: Int = 512,
    externalUrl: String? = null,
    fallbackExternalUrl: String? = null,
    sourceRevisions: Map<String, String> = emptyMap(),
    clipArtwork: Boolean = true,
    posterDecoration: Boolean = false,
    exactPosterSlotPx: IntSize? = null,
) {
    ReiAnixLocalArtwork(
        localPath = localPath,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        placeholder = "Sem poster",
        maxDimensionPx = maxDimensionPx,
        shape = ReiAnixTokens.Shapes.artwork,
        identity = identity,
        artworkType = "poster",
        clipArtwork = clipArtwork,
        posterDecoration = posterDecoration,
        exactPosterSlotPx = exactPosterSlotPx,
        fallbackLocalPath = fallbackLocalPath,
        externalUrl = externalUrl,
        fallbackExternalUrl = fallbackExternalUrl,
        sourceRevisions = sourceRevisions,
    )
}

@Composable
fun ReiAnixBackdrop(
    localPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    identity: String? = null,
    fallbackLocalPath: String? = null,
    maxDimensionPx: Int = 1024,
    externalUrl: String? = null,
    fallbackExternalUrl: String? = null,
    sourceRevisions: Map<String, String> = emptyMap(),
    shape: Shape = ReiAnixTokens.Shapes.hero,
    adaptiveBannerContrast: Boolean = true,
    preserveBannerFraming: Boolean = false,
) {
    ReiAnixLocalArtwork(
        localPath = localPath,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        placeholder = "Sem backdrop",
        maxDimensionPx = maxDimensionPx,
        shape = shape,
        identity = identity,
        artworkType = "backdrop",
        fallbackLocalPath = fallbackLocalPath,
        externalUrl = externalUrl,
        fallbackExternalUrl = fallbackExternalUrl,
        sourceRevisions = sourceRevisions,
        adaptiveBannerContrast = adaptiveBannerContrast,
        preserveBannerFraming = preserveBannerFraming,
    )
}

@Composable
fun ReiAnixEpisodeThumbnail(
    localPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    identity: String? = null,
    fallbackLocalPath: String? = null,
    externalUrl: String? = null,
    fallbackExternalUrl: String? = null,
    sourceRevisions: Map<String, String> = emptyMap(),
) {
    ReiAnixLocalArtwork(
        localPath = localPath,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        placeholder = "Sem thumbnail",
        maxDimensionPx = 320,
        shape = ReiAnixTokens.Shapes.small,
        identity = identity,
        artworkType = "episode_thumbnail",
        fallbackLocalPath = fallbackLocalPath,
        externalUrl = externalUrl,
        fallbackExternalUrl = fallbackExternalUrl,
        sourceRevisions = sourceRevisions,
    )
}

internal fun resolvePosterDecodeDimensions(width: Int, height: Int, limit: Int): Pair<Int, Int>? {
    if (width <= 0 || height <= 0 || limit <= 0) return null
    val largest = max(width, height)
    if (largest <= limit) return width to height
    val scale = limit.toDouble() / largest
    return (width * scale).roundToInt().coerceAtLeast(1) to
        (height * scale).roundToInt().coerceAtLeast(1)
}

private fun requestDimension(measured: Int, maxDimensionPx: Int): Int {
    if (maxDimensionPx <= 0) return 0
    return if (measured > 0) min(measured, maxDimensionPx) else 0
}

internal fun resolveTargetDimensionPx(
    widthPx: Int,
    heightPx: Int,
    maxDimensionPx: Int,
): Int {
    if (maxDimensionPx <= 0) return 0
    val measured = max(widthPx, heightPx)
    return if (measured > 0) min(measured, maxDimensionPx) else maxDimensionPx
}

internal fun calculateSampleSize(width: Int, height: Int, maxDimensionPx: Int): Int {
    if (width <= 0 || height <= 0 || maxDimensionPx <= 0) return 1

    var sample = 1
    val largest = max(width, height)
    while (largest / sample > maxDimensionPx) {
        if (sample > Int.MAX_VALUE / 2) break
        sample *= 2
    }
    return sample
}
