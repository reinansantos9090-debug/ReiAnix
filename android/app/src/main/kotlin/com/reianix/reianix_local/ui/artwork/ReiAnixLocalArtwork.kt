package com.reianix.reianix_local.ui.artwork

import androidx.compose.ui.graphics.asImageBitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.AsyncImage
import coil3.BitmapImage
import coil3.compose.rememberConstraintsSizeResolver
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.SizeResolver
import coil3.size.pxOrElse
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import coil3.size.Dimension
import coil3.size.Precision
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
    var look by mutableStateOf(backdropLooks.get(cacheKey))
    var cinema by mutableStateOf<CinematicArtwork?>(null)
}

@Composable
private fun rememberBackdropPresentation(
    cacheKey: String,
    identity: String?,
    sourceBitmap: android.graphics.Bitmap?,
): BackdropPresentation {
    val presentation = remember(cacheKey) { BackdropPresentation(cacheKey) }
    val receiver = LocalCinematicArtworkReceiver.current.takeIf { identity?.endsWith(":backdrop") == true }
    val needsCinema = receiver != null
    val cachedCinema = remember(cacheKey, needsCinema) { if (needsCinema) cinematicBackdrops.get(cacheKey) else null }
    val cinema = if (needsCinema) presentation.cinema ?: cachedCinema else null
    val bitmap = if (presentation.look == null || (needsCinema && cinema == null)) sourceBitmap else null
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

/** A single shell-provided preference. */
val LocalReiAnixRemoteArtworkAllowed = staticCompositionLocalOf { true }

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
) {
    val context = LocalContext.current
    val remoteAllowed = LocalReiAnixRemoteArtworkAllowed.current
    val banner = artworkType == "backdrop"
    val decodeScale = if (contentScale == ContentScale.Fit || contentScale == ContentScale.Inside) Scale.FIT else Scale.FILL
    val artwork = remember(localPath, fallbackLocalPath, externalUrl, fallbackExternalUrl, artworkType,
        remoteAllowed, sourceRevisions, decodeScale, banner) {
        ArtworkLoad(artworkCandidatesForType(
            artworkType, localPath, fallbackLocalPath, externalUrl, fallbackExternalUrl, remoteAllowed,
        ).map { source ->
            val revision = sourceRevisions[source].orEmpty()
            val decodeSource = canonicalArtworkDecodeSource(source)
            ArtworkCandidate(
                source = source,
                memoryKey = buildArtworkMemoryCacheKey(decodeSource, revision, decodeScale, !banner),
                diskKey = buildArtworkDiskCacheKey(source, revision),
            )
        })
    }

    Box(
        modifier = modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        val first = artwork.candidates.firstOrNull()
        if (first == null) {
            ReiAnixArtworkMissingState(label = placeholder)
        } else if (maxDimensionPx > 0) {
            val constraints = rememberConstraintsSizeResolver()
            val sizeResolver = remember(constraints, maxDimensionPx) {
                SizeResolver { constrainArtworkSize(constraints.size(), maxDimensionPx) }
            }
            val request = remember(context, artwork, sizeResolver, decodeScale, banner) {
                ImageRequest.Builder(context)
                    .data(artwork)
                    .size(sizeResolver)
                    .scale(decodeScale)
                    .precision(Precision.INEXACT)
                    .allowHardware(!banner)
                    .crossfade(false)
                    .placeholderMemoryCacheKey(first.memoryKey)
                    .build()
            }
            var isMissing by remember(artwork) { mutableStateOf(false) }
            val loadedBackdrop = if (banner) remember(artwork) {
                mutableStateOf<Pair<String, android.graphics.Bitmap>?>(null)
            } else null
            val backdrop = if (loadedBackdrop != null) rememberBackdropPresentation(
                loadedBackdrop.value?.first ?: first.memoryKey, identity, loadedBackdrop.value?.second,
            ) else null

            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize().then(constraints),
                contentScale = contentScale,
                alignment = backdrop?.look?.focus ?: Alignment.Center,
                onSuccess = {
                    if (isMissing) isMissing = false
                    if (loadedBackdrop != null) {
                        val bitmap = (it.result.image as? BitmapImage)?.bitmap
                        if (bitmap != null) {
                            loadedBackdrop.value = (it.result.request.memoryCacheKey ?: first.memoryKey) to bitmap
                        }
                    }
                },
                onError = { isMissing = true },
            )

            backdrop?.look?.let { sampled ->
                Box(Modifier.fillMaxSize().drawWithCache {
                    val gradient = androidx.compose.ui.graphics.Brush.verticalGradient(
                        0f to androidx.compose.ui.graphics.Color.Transparent,
                        .55f to androidx.compose.ui.graphics.Color.Transparent,
                        1f to sampled.color.copy(alpha = .30f),
                    )
                    onDrawBehind { drawRect(gradient) }
                })
            }
            if (isMissing) ReiAnixArtworkMissingState(label = placeholder)
        }
    }
}

/** Apply the existing decode limit to the same constraints used to measure AsyncImage. */
internal fun constrainArtworkSize(size: Size, maxDimensionPx: Int): Size {
    val measuredWidth = size.width.pxOrElse { 0 }
    val measuredHeight = size.height.pxOrElse { 0 }
    val fallback = resolveTargetDimensionPx(measuredWidth, measuredHeight, maxDimensionPx)
    return Size(
        if (measuredWidth > 0) min(measuredWidth, maxDimensionPx) else fallback,
        if (measuredHeight > 0) min(measuredHeight, maxDimensionPx) else fallback,
    )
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
    source: String,
    sourceRevision: String = "",
    decodeScale: Scale = Scale.FILL,
    allowHardware: Boolean = true,
): String {
    val decodeConfig = if (allowHardware) "default" else "software"
    // Coil checks the cached bitmap against the resolved request size. Sharing
    // the source key lets a larger decode satisfy a smaller compatible request.
    return "reianix-artwork|${source.length}:$source|${sourceRevision.length}:$sourceRevision|$decodeScale|$decodeConfig"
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

internal fun coilArtworkData(source: String): Any =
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
