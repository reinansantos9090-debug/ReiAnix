package com.reianix.reianix_local.ui.artwork

import com.reianix.reianix_local.ui.hybrid.LocalHybridArtwork
import com.reianix.reianix_local.ui.hybrid.NativeArtworkImage

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawWithCache
import android.content.Context
import android.net.Uri
import com.reianix.reianix_local.security.ReiAnixPrivateLog as Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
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

private data class BackdropLook(val focus: androidx.compose.ui.BiasAlignment, val color: androidx.compose.ui.graphics.Color)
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
    return BackdropLook(androidx.compose.ui.BiasAlignment(bias, 0f), color)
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

private class BackdropPresentation(cacheKey: String) {
    private var sourceBitmapReference by mutableStateOf<java.lang.ref.WeakReference<android.graphics.Bitmap>?>(null)
    var sourceBitmap: android.graphics.Bitmap?
        get() = sourceBitmapReference?.get()
        set(value) {
            if (sourceBitmapReference?.get() === value) return
            sourceBitmapReference = value?.let { java.lang.ref.WeakReference(it) }
        }
    var look by mutableStateOf(backdropLooks.get(cacheKey))
    var cinema by mutableStateOf<CinematicArtwork?>(null)
}

@Composable
private fun rememberBackdropPresentation(cacheKey: String, identity: String?): BackdropPresentation {
    val presentation = remember(cacheKey) { BackdropPresentation(cacheKey) }
    val receiver = LocalCinematicArtworkReceiver.current.takeIf { identity?.endsWith(":backdrop") == true }
    val needsCinema = receiver != null
    val cachedCinema = remember(cacheKey, needsCinema) { if (needsCinema) cinematicBackdrops.get(cacheKey) else null }
    val cinema = if (needsCinema) presentation.cinema ?: cachedCinema else null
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
        val slot = slot(identity, type)
        val previous = entries[slot]
        if (previous != null && previous.source == source && previous.revision == revision && previous.memoryKey == key) return
        entries[slot] = SuccessKeyEntry(source, revision, key)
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
    measuredLayoutSize: IntSize? = null,
    showMissingPosterLabel: Boolean = true,
) {
    val remoteAllowed = LocalReiAnixRemoteArtworkAllowed.current

    // Source selection and the Coil loader are independent of measurement.
    // Fixed-size callers can supply the exact pixel constraints and avoid
    // a second subcomposition inside every lazy item.
    val candidates = remember(localPath, fallbackLocalPath, externalUrl, fallbackExternalUrl, artworkType, remoteAllowed) {
        artworkCandidatesForType(
            artworkType = artworkType,
            localPath = localPath,
            fallbackLocalPath = fallbackLocalPath,
            externalUrl = externalUrl,
            fallbackExternalUrl = fallbackExternalUrl,
            allowRemoteArtwork = remoteAllowed,
        )
    }
    if (artworkType == "poster") {
        ReiAnixPosterImage(
            candidates = candidates,
            sourceRevisions = sourceRevisions,
            contentDescription = contentDescription,
            placeholder = placeholder,
            modifier = modifier.then(if (clipArtwork) Modifier.clip(shape) else Modifier),
            contentScale = contentScale,
            measuredSize = measuredLayoutSize,
            showMissingLabel = showMissingPosterLabel,
            nativeShape = shape.takeIf { clipArtwork },
        )
        return
    }

    val context = LocalContext.current
    val density = LocalDensity.current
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
    val artworkModifier = modifier
        .then(if (clipArtwork) Modifier.clip(shape) else Modifier)
        .background(MaterialTheme.colorScheme.surfaceVariant)
    val artworkContent: @Composable BoxScope.(Int, Int) -> Unit = { effectiveWidthPx, effectiveHeightPx ->
        if (source == null) {
            ReiAnixArtworkMissingState(label = placeholder)
            if (posterDecoration) PosterPlaceholderEffect(Modifier.matchParentSize(), shape)
        } else if (effectiveWidthPx <= 0 || effectiveHeightPx <= 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            )
            if (posterDecoration) PosterPlaceholderEffect(Modifier.matchParentSize(), shape)
        } else {
            // A regenerated local thumbnail can keep the same path; include its file
            // revision so Coil cannot continue serving a previously cached black frame.
            val imageLoader = remember(context) { ReiAnixArtworkImageLoader.get(context) }
            val banner = artworkType == "backdrop"
            val decodeScale = if (contentScale == ContentScale.Fit || contentScale == ContentScale.Inside) Scale.FIT else Scale.FILL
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
            val request = remember(
                context,
                source,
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
                    .crossfade(false)
                    .memoryCacheKey(memoryCacheKey)
                    .diskCacheKey(diskCacheKey)
                    .placeholderMemoryCacheKey(placeholderKey)
                    .build()
            }

            val backdrop = if (banner) rememberBackdropPresentation(memoryCacheKey, identity) else null
            // A state belongs to this exact request (including source revision
            // and dimensions), not to the recycled card or the anime ID alone.
            val imageVisible = if (posterDecoration) remember(request) { mutableStateOf(false) } else null
            if (posterDecoration && !isMissing && imageVisible?.value != true) {
                // Draw behind the image so an immediately available cached image
                // is never covered by a loading effect.
                PosterPlaceholderEffect(Modifier.matchParentSize(), shape)
            }
            val handleSuccess: (coil3.request.SuccessResult) -> Unit = { result ->
                    imageVisible?.value = true
                    backdrop?.sourceBitmap = (result.image as? BitmapImage)?.bitmap
                    if (artworkSourceKind(source) == "remote_http") recentRemoteArtworkFailures.recordSuccess(source)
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
            }
            val handleError: (coil3.request.ErrorResult) -> Unit = { result ->
                    imageVisible?.value = false
                    val error = result.throwable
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
            }
            if (LocalHybridArtwork.current && artworkType == "episode_thumbnail") {
                NativeArtworkImage(request, contentDescription, Modifier.fillMaxSize(), contentScale,
                    shape = shape.takeIf { clipArtwork },
                    onSuccess = handleSuccess, onError = handleError)
            } else {
                AsyncImage(
                    model = request,
                    imageLoader = imageLoader,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = contentScale,
                    alignment = backdrop?.look?.focus ?: Alignment.Center,
                    onLoading = { state -> imageVisible?.value = state.painter != null },
                    onSuccess = { handleSuccess(it.result) },
                    onError = { handleError(it.result) },
                )
            }

            backdrop?.look?.let { sampled ->
                // Keep the original artwork sharp. Feather only its lower edge.
                Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
                    0f to androidx.compose.ui.graphics.Color.Transparent,
                    .55f to androidx.compose.ui.graphics.Color.Transparent,
                    1f to sampled.color.copy(alpha = .30f))))
            }
            if (isMissing) {
                ReiAnixArtworkMissingState(label = placeholder)
                if (posterDecoration) PosterPlaceholderEffect(Modifier.matchParentSize(), shape)
            }
        }
    }

    // Missing artwork never needs a decode size. In the grid the parent
    // already knows the actual poster pixel dimensions on the first measure.
    // Keep the original constraints-aware path for unconstrained callers,
    // shared-element transitions and other genuinely adaptive artwork.
    if (source == null || measuredLayoutSize != null) {
        val size = remember(measuredLayoutSize, maxDimensionPx) {
            measuredLayoutSize?.let {
                resolveArtworkRequestSize(it.width, it.height, maxDimensionPx)
            } ?: IntSize.Zero
        }
        Box(modifier = artworkModifier, contentAlignment = Alignment.Center) {
            artworkContent(size.width, size.height)
        }
    } else {
        BoxWithConstraints(modifier = artworkModifier, contentAlignment = Alignment.Center) {
            val size = remember(maxWidth, maxHeight, density, maxDimensionPx) {
                val width = if (maxWidth != Dp.Infinity) with(density) { maxWidth.toPx().roundToInt() } else 0
                val height = if (maxHeight != Dp.Infinity) with(density) { maxHeight.toPx().roundToInt() } else 0
                resolveArtworkRequestSize(width, height, maxDimensionPx)
            }
            artworkContent(size.width, size.height)
        }
    }
}

/** The visible poster owns its Coil request and uses layout constraints when no size is known. */
@Composable
private fun ReiAnixPosterImage(
    candidates: List<String>,
    sourceRevisions: Map<String, String>,
    contentDescription: String?,
    placeholder: String,
    modifier: Modifier,
    contentScale: ContentScale,
    measuredSize: IntSize?,
    showMissingLabel: Boolean,
    nativeShape: Shape?,
) {
    val context = LocalContext.current
    val request = remember(context, candidates, sourceRevisions, measuredSize) {
        val sources = candidates.map { PosterArtworkSource(it, sourceRevisions[it].orEmpty()) }
        sources.firstOrNull()?.let { source ->
            ImageRequest.Builder(context)
                .crossfade(true)
                .posterSource(source)
                .apply {
                    if (sources.size > 1) {
                        val fallbacks = sources.drop(1)
                        extras[POSTER_FALLBACKS] = fallbacks
                        memoryCacheKeyExtra(POSTER_FALLBACK_CACHE_KEY, fallbacks.toString())
                    }
                    if (measuredSize != null && measuredSize.width > 0 && measuredSize.height > 0) {
                        size(measuredSize.width, measuredSize.height)
                    }
                }
                .build()
        }
    }
    var failed by remember(request) { mutableStateOf(false) }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (request != null) {
            if (LocalHybridArtwork.current) {
                NativeArtworkImage(request, contentDescription, Modifier.fillMaxSize(), contentScale,
                    shape = nativeShape, onSuccess = { failed = false }, onError = { failed = true })
            } else {
                AsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = contentScale,
                    onSuccess = { failed = false },
                    onError = { failed = true },
                )
            }
        }
        if (showMissingLabel && (request == null || failed)) {
            Text(
                text = contentDescription?.takeIf { it.isNotBlank() } ?: placeholder,
                modifier = Modifier.padding(horizontal = ReiAnixTokens.Spacing.sm),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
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

internal fun coilData(source: String): Any =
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

// Static placeholder decoration: no animation clock or frame callbacks.
@Composable
private fun PosterPlaceholderEffect(modifier: Modifier, shape: Shape) {
    Box(modifier = modifier.posterTopDecoration(shape))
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
    measuredLayoutSize: IntSize? = null,
    showMissingLabel: Boolean = true,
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
        measuredLayoutSize = measuredLayoutSize,
        showMissingPosterLabel = showMissingLabel,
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
) {
    ReiAnixLocalArtwork(
        localPath = localPath,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        placeholder = "Sem backdrop",
        maxDimensionPx = maxDimensionPx,
        shape = ReiAnixTokens.Shapes.hero,
        identity = identity,
        artworkType = "backdrop",
        fallbackLocalPath = fallbackLocalPath,
        externalUrl = externalUrl,
        fallbackExternalUrl = fallbackExternalUrl,
        sourceRevisions = sourceRevisions,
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
    measuredLayoutSize: IntSize? = null,
) {
    ReiAnixLocalArtwork(
        localPath = localPath,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = ContentScale.Crop,
        placeholder = "Sem thumbnail",
        measuredLayoutSize = measuredLayoutSize,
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

/** Same per-axis cap and unbounded-dimension fallback as the original artwork box. */
internal fun resolveArtworkRequestSize(widthPx: Int, heightPx: Int, maxDimensionPx: Int): IntSize {
    val width = requestDimension(widthPx, maxDimensionPx)
    val height = requestDimension(heightPx, maxDimensionPx)
    val fallback = if (width <= 0 || height <= 0) {
        resolveTargetDimensionPx(widthPx, heightPx, maxDimensionPx)
    } else 0
    return IntSize(if (width > 0) width else fallback, if (height > 0) height else fallback)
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
