package com.reianix.reianix_local.storage

import com.reianix.reianix_local.ui.diagnostics.ReiAnixPerformanceCapture as Capture

import com.reianix.reianix_local.bridge.NativeMailbox
import com.reianix.reianix_local.ReiAnixAppDependencies
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import org.json.JSONObject

internal data class ImageFileRevision(val size: Long, val modifiedAt: Long, val fileKey: Any? = null)

internal fun imageFileRevision(file: File): ImageFileRevision? {
    if (Build.VERSION.SDK_INT >= 26) return readImageFileRevision(file)
    val length = file.length()
    if (length <= 0L || !file.isFile) return null
    return ImageFileRevision(length, file.lastModified())
}

@RequiresApi(26)
private fun readImageFileRevision(file: File): ImageFileRevision? = runCatching {
    val attributes = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
    if (!attributes.isRegularFile || attributes.size() <= 0L) return null
    ImageFileRevision(attributes.size(), attributes.lastModifiedTime().to(TimeUnit.NANOSECONDS), attributes.fileKey())
}.getOrNull()

/** Memoizes successful image validation for one file revision and one validation policy. */
internal class ValidatedFileRevisions(private val maxEntries: Int = 512) {
    init { require(maxEntries > 0) }

    private val verified = object : LinkedHashMap<String, ImageFileRevision>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageFileRevision>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun isVerified(file: File, revision: ImageFileRevision? = imageFileRevision(file)): Boolean =
        revision != null && verified[file.absolutePath] == revision

    @Synchronized
    fun recordVerified(file: File, revision: ImageFileRevision? = imageFileRevision(file)) {
        if (revision != null) verified[file.absolutePath] = revision
    }

    @Synchronized fun clear() = verified.clear()
}

internal typealias ValidatedThumbnailFiles = ValidatedFileRevisions

/** Back off only repeat failures for the SAME video revision, never the first extraction. */
internal class FailedThumbnailCooldown(
    private val retryAfterMillis: Long = 15_000L,
    private val maxEntries: Int = 256,
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L },
) {
    init { require(retryAfterMillis > 0); require(maxEntries > 0) }
    private val failures = object : LinkedHashMap<String, Long>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > maxEntries
    }

    @Synchronized
    fun isCoolingDown(key: String): Boolean {
        val lastFailure = failures[key] ?: return false
        val elapsed = nowMillis() - lastFailure
        if (elapsed >= retryAfterMillis || elapsed < 0L) {
            failures.remove(key)
            return false
        }
        return true
    }

    @Synchronized fun recordFailure(key: String) { failures[key] = nowMillis() }
    @Synchronized fun recordSuccess(key: String) { failures.remove(key) }
    @Synchronized fun clear() = failures.clear()
}

/**
 * Extracts a bounded local video frame and metadata without crossing the
 * Python/native mailbox boundary with a Bitmap. Results are persisted as
 * small JPEG files and are safe to regenerate when the source version changes.
 */
object VideoThumbnailExtractor {
    data class Result(
        val path: String,
        val durationMs: Long = 0L,
        val width: Int = 0,
        val height: Int = 0,
        val rotation: Int = 0,
        val title: String? = null,
        val mimeType: String? = null,
        val canonicalArtworkRegistered: Boolean = false,
    )

    private data class CachedResult(
        val result: Result,
        val durationRepaired: Boolean,
    )

    private data class CachedMetadata(
        val durationMs: Long?,
        val width: Int,
        val height: Int,
        val rotation: Int,
        val title: String?,
        val mimeType: String?,
    )

    /** Small, deterministic frame statistics; intentionally independent of Bitmap for JVM tests. */
    internal data class FrameQualityMetrics(
        val meanLuminance: Double,
        val standardDeviation: Double,
        val darkPixelFraction: Double,
        val brightPixelFraction: Double,
        val dynamicRange: Int,
        val sampleCount: Int,
        // Negative sentinel means luminance-only analysis (existing tests).
        val meanColorDeviation: Double = -1.0,
        val strongColorEdgeFraction: Double = -1.0,
    )

    private const val CACHE_METADATA_VERSION = 1
    private const val THUMBNAIL_ALGORITHM_VERSION = 3

    // Fixed lock stripes cannot be removed while another extraction waits on
    // them. The old inFlight map removed a lock before its waiters acquired it,
    // allowing a third request to decode the same source concurrently.
    private val extractionLocks = Array(32) { Any() }
    private val latestKeyByUri = ConcurrentHashMap<String, String>()
    private val validatedThumbnailFiles = ValidatedThumbnailFiles()
    // A successful decode of the generated JPEG can also satisfy the artwork
    // registration's dimensions check. Store revisions only, never bitmaps.
    private data class DecodedJpegProof(val revision: ImageFileRevision, val dimensions: Pair<Int, Int>)
    private val decodedJpegProofs = object : LinkedHashMap<String, DecodedJpegProof>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DecodedJpegProof>?): Boolean = size > 512
    }

    internal fun validatedGeneratedJpegDimensions(file: File, revision: ImageFileRevision): Pair<Int, Int>? =
        synchronized(decodedJpegProofs) {
            decodedJpegProofs[file.absolutePath]?.takeIf { it.revision == revision }?.dimensions
        }
    private val failedThumbnailCooldown = FailedThumbnailCooldown()
    private val extractionPermits = Semaphore(2)
    private const val MAX_CACHE_BYTES = 128L * 1024L * 1024L
    private val thumbnailCacheAccountingLock = Any()
    private var thumbnailCacheDirectory: String? = null
    private var thumbnailCacheBytes = 0L
    private var thumbnailCacheLastReconciled = 0L
    private val thumbnailCacheSizes = mutableMapOf<String, Long>()
    private val activeThumbnailTargets = mutableSetOf<String>()
    private const val MAX_FRAME_DIMENSION = 320
    internal fun cacheKey(mediaIdentity: String, size: Long, modifiedAt: Long): String =
        // Version the file identity so old black-frame files and Coil's old disk entry
        // cannot win again after the visual selector has been corrected.
        sha256("thumbnail-algorithm-" + THUMBNAIL_ALGORITHM_VERSION + "|" + mediaIdentity + "|" + size + "|" + modifiedAt)

    internal fun parseDurationMs(raw: String?): Long =
        raw?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L

    /**
     * True only when a cached local thumbnail decodes and has useful visual
     * structure. Used by the library before deciding to skip regeneration.
     * This is intentionally called from an IO dispatcher.
     */
    internal fun isUsableThumbnailFile(path: String?): Boolean {
        val file = localThumbnailFile(path) ?: return false
        return isValidCachedThumbnail(file)
    }

    /** Validates the encoded JPEG container independently from source-frame quality. */
    internal fun isDecodableThumbnailFile(path: String?): Boolean {
        val file = localThumbnailFile(path) ?: return false
        return isDecodableImageFile(file)
    }

    private fun localThumbnailFile(path: String?): File? {
        val value = path?.trim()?.takeIf(String::isNotEmpty) ?: return null
        // Absolute paths may contain spaces, so handle them before URI parsing.
        if (value.startsWith("/") && !value.startsWith("//")) return File(value)
        val parsed = runCatching { java.net.URI(value) }.getOrNull()
            ?: return if (!value.contains("://")) File(value) else null
        return when {
            parsed.scheme.equals("file", ignoreCase = true) ->
                parsed.path?.takeIf(String::isNotBlank)?.let(::File)
            parsed.scheme.isNullOrBlank() -> File(value)
            else -> null
        }
    }

    private fun isDecodableImageFile(file: File): Boolean = runCatching {
        // Generated files must be complete JPEGs. Some platform decoders are
        // permissive with truncated data, so validate both container markers first.
        if (!file.isFile || file.length() < 4L) return false
        val revision = imageFileRevision(file) ?: return false
        var hasJpegMarker = false
        val hasJpegStart = file.inputStream().use { input ->
            val start = input.read() == 0xFF && input.read() == 0xD8
            if (start) hasJpegMarker = input.read() == 0xFF
            start
        }
        val hasJpegEnd = java.io.RandomAccessFile(file, "r").use { input ->
            input.seek(file.length() - 2L)
            input.readUnsignedByte() == 0xFF && input.readUnsignedByte() == 0xD9
        }
        if (!hasJpegStart || !hasJpegEnd) return false

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sampleSize = 1
        val largestDimension = maxOf(bounds.outWidth, bounds.outHeight)
        while (largestDimension / sampleSize > MAX_FRAME_DIMENSION && sampleSize <= Int.MAX_VALUE / 2) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return false
        try {
            val decodable = decoded.width > 0 && decoded.height > 0
            if (!decodable || imageFileRevision(file) != revision) return false
            // At the generated thumbnail size both validators use an unsampled
            // decode. Reuse this exact decode for visual quality as well, without
            // making container validity depend on the visual-quality policy.
            if (hasJpegMarker && sampleSize == 1) {
                val usable = runCatching { frameQualityMetrics(decoded)?.let(::isUsableFrame) == true }
                    .getOrDefault(false)
                if (imageFileRevision(file) != revision) return false
                synchronized(decodedJpegProofs) {
                    decodedJpegProofs[file.absolutePath] =
                        DecodedJpegProof(revision, bounds.outWidth to bounds.outHeight)
                }
                if (usable) validatedThumbnailFiles.recordVerified(file, revision)
            }
            true
        } finally {
            decoded.recycle()
        }
    }.getOrDefault(false)

    /** Whether the library must regenerate a thumbnail instead of reusing its path. */
    internal fun thumbnailNeedsRegeneration(
        localPath: String?,
        isUsable: Boolean,
    ): Boolean = localPath.isNullOrBlank() || !isUsable

    /**
     * Prefer one fast key frame from the first ten minutes, not a scored search
     * throughout the episode. An episode-specific stable offset gives varied
     * previews without changing the image on every retry/cache lookup.
     *
     * The second position is used ONLY if decoding the first frame fails or
     * returns a blank image. Short clips are clamped before their ending.
     */
    internal fun frameCandidateTimestampsUs(durationMs: Long, mediaIdentity: String): List<Long> {
        val durationUs = durationMs.coerceAtLeast(0L)
            .coerceAtMost(Long.MAX_VALUE / 1_000L) * 1_000L
        val latestUs = if (durationUs > 0L) {
            (durationUs - maxOf(1_000L, durationUs / 100L)).coerceAtLeast(1L)
        } else {
            // With missing duration, retain the safe five-minute fallback;
            // seeking to minute ten could exceed an unknown short source.
            300_000_000L
        }
        val upperUs = minOf(600_000_000L, latestUs)
        if (upperUs <= 100_000L) return listOf((upperUs / 2L).coerceAtLeast(1L))

        val lowerUs = minOf(60_000_000L, (upperUs / 2L).coerceAtLeast(1L))
        val availableSeconds = (upperUs - lowerUs) / 1_000_000L
        val offsetSeconds =
            (mediaIdentity.hashCode().toLong() and 0xffff_ffffL) % (availableSeconds + 1L)
        val firstUs = (lowerUs + offsetSeconds * 1_000_000L).coerceAtMost(upperUs)

        // Keep the one fallback far from the first frame, still within minute 1–10
        // when the video is long enough.
        val separationUs = maxOf(1_000_000L, (upperUs - lowerUs) / 2L)
        val fallbackUs = if (firstUs + separationUs <= upperUs) {
            firstUs + separationUs
        } else {
            (firstUs - separationUs).coerceAtLeast(lowerUs)
        }
        return listOf(firstUs, fallbackUs).distinct()
    }

    /** Calculate basic visual usefulness from sampled luminance values (0..255). */
    internal fun analyzeLuminanceSamples(samples: IntArray): FrameQualityMetrics? {
        if (samples.isEmpty()) return null
        var sum = 0.0
        var minValue = 255
        var maxValue = 0
        var darkCount = 0
        var brightCount = 0
        val normalized = IntArray(samples.size)
        samples.forEachIndexed { index, raw ->
            val value = raw.coerceIn(0, 255)
            normalized[index] = value
            sum += value.toDouble()
            minValue = minOf(minValue, value)
            maxValue = maxOf(maxValue, value)
            if (value <= 12) darkCount++
            if (value >= 244) brightCount++
        }
        val mean = sum / normalized.size.toDouble()
        var squaredError = 0.0
        normalized.forEach { value ->
            val delta = value.toDouble() - mean
            squaredError += delta * delta
        }
        val deviation = kotlin.math.sqrt(squaredError / normalized.size.toDouble())
        return FrameQualityMetrics(
            meanLuminance = mean,
            standardDeviation = deviation,
            darkPixelFraction = darkCount.toDouble() / normalized.size.toDouble(),
            brightPixelFraction = brightCount.toDouble() / normalized.size.toDouble(),
            dynamicRange = maxValue - minValue,
            sampleCount = normalized.size,
        )
    }

    /**
     * Detect nearly solid-color frames from the SAME 20x20 pixel sample.
     * No additional video seeking, decoding or Bitmap sampling is required.
     */
    internal fun analyzeRgbSamples(pixels: IntArray, columns: Int): FrameQualityMetrics? {
        if (pixels.isEmpty() || columns <= 0 || columns > pixels.size) return null
        val luminances = IntArray(pixels.size)
        var totalRed = 0L
        var totalGreen = 0L
        var totalBlue = 0L
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val red = (pixel ushr 16) and 0xff
            val green = (pixel ushr 8) and 0xff
            val blue = pixel and 0xff
            totalRed += red
            totalGreen += green
            totalBlue += blue
            luminances[index] = (77 * red + 150 * green + 29 * blue) ushr 8
        }
        val base = analyzeLuminanceSamples(luminances) ?: return null
        val meanRed = totalRed.toDouble() / pixels.size
        val meanGreen = totalGreen.toDouble() / pixels.size
        val meanBlue = totalBlue.toDouble() / pixels.size
        var deviation = 0.0
        var edgePixels = 0
        for (index in pixels.indices) {
            val pixel = pixels[index]
            deviation += kotlin.math.abs(((pixel ushr 16) and 0xff) - meanRed) +
                kotlin.math.abs(((pixel ushr 8) and 0xff) - meanGreen) +
                kotlin.math.abs((pixel and 0xff) - meanBlue)
            // A visible horizontal or vertical outline counts just once.
            if (
                (index % columns != 0 && isStrongColorEdge(pixel, pixels[index - 1])) ||
                (index >= columns && isStrongColorEdge(pixel, pixels[index - columns]))
            ) {
                edgePixels++
            }
        }
        return base.copy(
            meanColorDeviation = deviation / pixels.size,
            strongColorEdgeFraction = edgePixels.toDouble() / pixels.size,
        )
    }

    private fun isStrongColorEdge(first: Int, second: Int): Boolean = maxOf(
        kotlin.math.abs(((first ushr 16) and 0xff) - ((second ushr 16) and 0xff)),
        kotlin.math.abs(((first ushr 8) and 0xff) - ((second ushr 8) and 0xff)),
        kotlin.math.abs((first and 0xff) - (second and 0xff)),
    ) >= 28

    /**
     * Rejects near-empty frames while allowing genuinely dark scenes when they
     * still contain meaningful tonal structure.
     */
    internal fun isUsableFrame(metrics: FrameQualityMetrics): Boolean {
        if (metrics.sampleCount < 16) return false

        // Do not reject a dark/bright frame on clipping ratio alone: a small
        // subject can occupy fewer than 1.5% of samples while still carrying real
        // scene detail. Reject near-solid black/white only when tonal variation
        // is also very low. This preserves dark scenes without accepting blank frames.
        if (
            metrics.meanLuminance < 20.0 &&
            metrics.darkPixelFraction >= 0.985 &&
            metrics.standardDeviation < 4.0
        ) return false
        if (
            metrics.meanLuminance > 235.0 &&
            metrics.brightPixelFraction >= 0.985 &&
            metrics.standardDeviation < 4.0
        ) return false
        // Equal luminance does not mean equal color: a red/green anime scene
        // can contain clearly visible subjects despite low grayscale contrast.
        val hasColorStructure = metrics.meanColorDeviation >= 55.0 &&
            metrics.strongColorEdgeFraction >= 0.025
        if (metrics.standardDeviation < 1.8 && metrics.dynamicRange < 7 &&
            !hasColorStructure
        ) return false

        // A softly shaded solid orange/blue/etc. frame can pass the old
        // luminance-only filter. Reject it if the same pixels contain almost
        // no variation and almost no meaningful outlines.
        val meaningfulDarkDetails = metrics.meanLuminance < 25.0 &&
            metrics.standardDeviation >= 4.0 &&
            metrics.dynamicRange >= 20
        if (!meaningfulDarkDetails && metrics.meanColorDeviation >= 0.0 &&
            metrics.meanColorDeviation < 55.0 &&
            metrics.strongColorEdgeFraction < 0.025
        ) return false
        return true
    }

    /** Higher values favor visible detail without treating darkness alone as failure. */
    internal fun frameQualityScore(metrics: FrameQualityMetrics): Double {
        val tonalDetail = minOf(metrics.standardDeviation, 64.0) * 0.65
        val dynamicDetail = minOf(metrics.dynamicRange, 180).toDouble() * 0.10
        val brightnessPenalty = kotlin.math.abs(metrics.meanLuminance - 127.5) / 127.5 * 12.0
        val clippingPenalty = (metrics.darkPixelFraction + metrics.brightPixelFraction) * 12.0
        return tonalDetail + dynamicDetail - brightnessPenalty - clippingPenalty
    }

    private fun frameQualityMetrics(bitmap: Bitmap): FrameQualityMetrics? {
        if (bitmap.width <= 0 || bitmap.height <= 0) return null
        val columns = minOf(20, bitmap.width)
        val rows = minOf(20, bitmap.height)
        val pixels = IntArray(columns * rows)
        var index = 0
        for (row in 0 until rows) {
            val y = if (rows == 1) 0 else row * (bitmap.height - 1) / (rows - 1)
            for (column in 0 until columns) {
                val x = if (columns == 1) 0 else column * (bitmap.width - 1) / (columns - 1)
                pixels[index++] = bitmap.getPixel(x, y)
            }
        }
        return analyzeRgbSamples(pixels, columns)
    }

    /** Pure source-reference normalization, testable without Android framework stubs. */
    internal fun normalizeLocalMediaReference(raw: String?): String? {
        val value = raw?.trim()?.takeIf(String::isNotEmpty) ?: return null
        val parsed = runCatching { java.net.URI(value) }.getOrNull()
        val scheme = parsed?.scheme
        return when {
            scheme.isNullOrBlank() && value.startsWith("/") ->
                runCatching { File(value).canonicalFile.toURI().toString() }.getOrNull()
            scheme.equals("content", ignoreCase = true) || scheme.equals("file", ignoreCase = true) ->
                value
            else -> null
        }
    }

    /** Android URI adapter used by the thumbnail extractor. */
    internal fun normalizeLocalMediaUri(raw: String?): Uri? =
        normalizeLocalMediaReference(raw)?.let { runCatching { Uri.parse(it) }.getOrNull() }

    /**
     * Clear only generated episode images/metadata from the app's cache.
     * Synchronize with active frame decoders; never touch videos or poster files.
     * Called from the Settings repository's IO coroutine, never Compose.
     */
    fun clearCachedThumbnails(context: Context): Int {
        val directory = File(context.cacheDir, "reianix/thumbnails")
        if (!directory.isDirectory) return 0
        extractionPermits.acquire(2)
        return try {
            val deleted = synchronized(thumbnailCacheAccountingLock) {
                var count = 0
                directory.listFiles()?.forEach { file ->
                    if (file.isFile && file.delete()) count++
                }
                thumbnailCacheDirectory = null
                thumbnailCacheBytes = 0L
                thumbnailCacheLastReconciled = 0L
                thumbnailCacheSizes.clear()
                count
            }
            latestKeyByUri.clear()
            validatedThumbnailFiles.clear()
            synchronized(decodedJpegProofs) { decodedJpegProofs.clear() }
            failedThumbnailCooldown.clear()
            deleted
        } finally {
            extractionPermits.release(2)
        }
    }

    fun extract(
        context: Context,
        uri: Uri,
        size: Long = 0L,
        modifiedAt: Long = 0L,
        mediaIdentity: String? = null,
        episodeIdHint: Long? = null,
    ): Result? {
        val cacheDir = File(context.cacheDir, "reianix/thumbnails")
        if (!cacheDir.exists() && !cacheDir.mkdirs()) {

            return null
        }
        if (!cacheDir.isDirectory || !cacheDir.canRead() || !cacheDir.canWrite()) {

            return null
        }

        val identity = mediaIdentity?.trim().takeUnless { it.isNullOrEmpty() } ?: uri.toString()
        val key = cacheKey(identity, size, modifiedAt)
        latestKeyByUri[uri.toString()] = key
        if (latestKeyByUri.size > 2048) {
            latestKeyByUri.keys.asSequence().filter { it != uri.toString() }.take(1024).forEach(latestKeyByUri::remove)
        }
        val target = File(cacheDir, key + ".jpg")
        val initialCacheEntryValid = target.isFile && target.length() > 0L &&
            isValidCachedThumbnail(target)

        
        if (initialCacheEntryValid) {
            val cached = readCachedResult(context, uri, target, key, size, modifiedAt)
            if (cached != null) {
                failedThumbnailCooldown.recordSuccess(key)
                return registerGeneratedArtwork(context, uri, identity, size, modifiedAt, cached.result, episodeIdHint)
            }
        }

        // The original decode was already attempted. Do not repeatedly invoke
        // the platform video decoder for an unchanged, recently failed source.
        if (failedThumbnailCooldown.isCoolingDown(key)) return null

        val lock = extractionLocks[(key.hashCode() and Int.MAX_VALUE) % extractionLocks.size]
        synchronized(lock) {
            if (target.isFile && target.length() > 0L && isValidCachedThumbnail(target)) {
                val cached = readCachedResult(context, uri, target, key, size, modifiedAt)
                if (cached != null) {
                    failedThumbnailCooldown.recordSuccess(key)
                    return registerGeneratedArtwork(context, uri, identity, size, modifiedAt, cached.result, episodeIdHint)
                }
            }
            if (failedThumbnailCooldown.isCoolingDown(key)) return null
            var permitAcquired = false
            var producedThumbnail = false
            try {
                extractionPermits.acquire()
                permitAcquired = true
                synchronized(thumbnailCacheAccountingLock) { activeThumbnailTargets.add(target.absolutePath) }
                if (target.exists() && !target.delete()) {
                    val error = IOException("THUMBNAIL_INVALID_CACHE_ENTRY_COULD_NOT_BE_REMOVED")

                    return null
                }

                
                if (target.isFile && target.length() > 0L && isValidCachedThumbnail(target)) {
                    val cached = readCachedResult(context, uri, target, key, size, modifiedAt)
                    if (cached != null) return registerGeneratedArtwork(context, uri, identity, size, modifiedAt, cached.result, episodeIdHint)
                }
                val result = Capture.measure("thumbnail.extract_frame") { extractLocked(context, uri, target, key, size, modifiedAt) }
                if (result == null) {
                    failedThumbnailCooldown.recordFailure(key)
                    return null
                }
                failedThumbnailCooldown.recordSuccess(key)
                producedThumbnail = true
                return registerGeneratedArtwork(context, uri, identity, size, modifiedAt, result, episodeIdHint)
            } finally {
                if (permitAcquired) {
                    extractionPermits.release()
                    try {
                        if (producedThumbnail) Capture.measure("thumbnail.cache_trim") { trimCache(cacheDir, target) }
                    } finally {
                        synchronized(thumbnailCacheAccountingLock) { activeThumbnailTargets.remove(target.absolutePath) }
                    }
                }
            }
        }
    }

    private fun registerGeneratedArtwork(
        context: Context,
        uri: Uri,
        identity: String,
        size: Long,
        modifiedAt: Long,
        result: Result,
        episodeIdHint: Long?,
    ): Result {
        // A delayed extraction for an older source revision must not overwrite
        // the artwork row produced for the latest URI version.
        if (latestKeyByUri[uri.toString()] != cacheKey(identity, size, modifiedAt)) {
            return result.copy(canonicalArtworkRegistered = false)
        }
        val registered = runCatching {
            Capture.measure("thumbnail.register") {
            ReiAnixAppDependencies.existingOrNull(context.applicationContext)
                ?.artworkService
                ?.registerGeneratedThumbnail(
                    mediaUri = uri.toString(),
                    thumbnailPath = result.path,
                    size = size,
                    modifiedAt = modifiedAt,
                    mediaIdentity = identity,
                    durationMs = result.durationMs,
                    episodeIdHint = episodeIdHint,
                ) == true
            }
        }.getOrElse { error ->
            com.reianix.reianix_local.security.ReiAnixPrivateLog.w("VideoThumbnailExtractor", "Canonical thumbnail registration failed", error)

            false
        }
        return result.copy(canonicalArtworkRegistered = registered)
    }

    private fun isValidCachedThumbnail(file: File): Boolean {
        val revision = imageFileRevision(file) ?: return false
        if (validatedThumbnailFiles.isVerified(file, revision)) return true
        val valid = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false

            var sampleSize = 1
            val largestDimension = maxOf(bounds.outWidth, bounds.outHeight)
            while (largestDimension / sampleSize > MAX_FRAME_DIMENSION && sampleSize <= Int.MAX_VALUE / 2) {
                sampleSize *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, options) ?: return false
            try {
                val metrics = frameQualityMetrics(decoded) ?: return false
                isUsableFrame(metrics)
            } finally {
                decoded.recycle()
            }
        }.getOrDefault(false)
        if (!valid || imageFileRevision(file) != revision) return false
        validatedThumbnailFiles.recordVerified(file, revision)
        return true
    }

    private fun extractLocked(
        context: Context,
        uri: Uri,
        target: File,
        key: String,
        size: Long,
        modifiedAt: Long,
    ): Result? {
        val temp = File(target.parentFile, ".$key.tmp")
        val retriever = MediaMetadataRetriever()
        var retrieverReleased = false
        var bitmap: Bitmap? = null
        var diagnosticStage = "source_read"
        return try {
            when (uri.scheme?.lowercase()) {
                "content" -> retriever.setDataSource(context, uri)
                "file" -> {
                    val path = uri.path
                    if (path.isNullOrBlank()) {

                        return null
                    }
                    retriever.setDataSource(path)
                }
                else -> {

                    return null
                }
            }

            diagnosticStage = "metadata_read"
            val durationMs = parseDurationMs(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            )
            val width = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val height = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            val rotation = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
            )?.toIntOrNull()?.let { ((it % 360) + 360) % 360 } ?: 0
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            val mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)

            diagnosticStage = "frame_decode"
            // One key-frame decode in minutes 1–5. Stop immediately on success;
            // use just one other timestamp if the first decode is blank or fails.
            for (timestampUs in frameCandidateTimestampsUs(durationMs, key)) {
                val decoded = runCatching {
                    if (android.os.Build.VERSION.SDK_INT >= 27) {
                        retriever.getScaledFrameAtTime(
                            timestampUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                            MAX_FRAME_DIMENSION,
                            MAX_FRAME_DIMENSION,
                        )
                    } else {
                        retriever.getFrameAtTime(
                            timestampUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        )
                    }
                }.getOrNull() ?: continue

                val usable = runCatching {
                    frameQualityMetrics(decoded)?.let(::isUsableFrame) == true
                }.getOrDefault(false)
                if (usable) {
                    bitmap = decoded
                    break
                }
                decoded.recycle()
            }

            if (bitmap == null) {

                return null
            }

            // The frame and metadata no longer need native decoder resources.
            retrieverReleased = runCatching { retriever.release() }.isSuccess
            diagnosticStage = "image_transform"
            var outputBitmap = bitmap ?: return null

            if (outputBitmap.width > MAX_FRAME_DIMENSION || outputBitmap.height > MAX_FRAME_DIMENSION) {
                val scale = minOf(
                    MAX_FRAME_DIMENSION.toFloat() / outputBitmap.width.toFloat(),
                    MAX_FRAME_DIMENSION.toFloat() / outputBitmap.height.toFloat(),
                )
                val scaledWidth = (outputBitmap.width * scale).toInt().coerceAtLeast(1)
                val scaledHeight = (outputBitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(outputBitmap, scaledWidth, scaledHeight, true)
                if (scaled !== outputBitmap) {
                    outputBitmap.recycle()
                    bitmap = scaled
                    outputBitmap = scaled
                }
            }

            if (rotation != 0 && outputBitmap.width > 1 && outputBitmap.height > 1) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(outputBitmap, 0, 0, outputBitmap.width, outputBitmap.height, matrix, true)
                if (rotated !== outputBitmap) {
                    outputBitmap.recycle()
                    bitmap = rotated
                    outputBitmap = rotated
                }
            }

            temp.delete()
            diagnosticStage = "cache_write"
            FileOutputStream(temp).use { output ->
                if (!outputBitmap.compress(Bitmap.CompressFormat.JPEG, 84, output)) {
                    throw IOException("THUMBNAIL_JPEG_COMPRESSION_FAILED")
                }
                outputBitmap.recycle()
                bitmap = null
                output.fd.sync()
            }

            if (target.isFile && target.length() > 0L && isValidCachedThumbnail(target)) {
                // Another valid entry won a race; discard the redundant temporary file.
                temp.delete()
            } else {
                if (target.exists() && !target.delete()) {
                    temp.delete()

                    return null
                }
                if (!temp.renameTo(target)) {
                temp.delete()

                    return null
                }
            }

            // The selected in-memory frame has already passed visual validation.
            // Validate the persisted JPEG for decodeability, not a second time with
            // stricter pixel heuristics: JPEG quantization can alter low-contrast metrics.
            if (!isDecodableThumbnailFile(target.absolutePath)) {
                target.delete()
                cacheMetadataFile(target).delete()

                return null
            }

            val result = Result(
                path = target.absolutePath,
                durationMs = durationMs,
                width = width,
                height = height,
                rotation = rotation,
                title = title,
                mimeType = mimeType,
            )
            writeCacheMetadata(target, key, size, modifiedAt, result)
            result
        } catch (error: Exception) {
            temp.delete()
            val eventName = when (diagnosticStage) {
                "source_read" -> "THUMBNAIL_SOURCE_READ_FAILED"
                "metadata_read" -> "THUMBNAIL_SOURCE_METADATA_READ_FAILED"
                "frame_decode" -> "THUMBNAIL_DECODE_FAILED"
                "cache_write" -> "THUMBNAIL_CACHE_WRITE_FAILED"
                else -> "THUMBNAIL_IMAGE_PROCESSING_FAILED"
            }

            null
        } finally {
            bitmap?.recycle()
            if (!retrieverReleased) runCatching { retriever.release() }
        }
    }



    private fun readCachedResult(
        context: Context,
        uri: Uri,
        target: File,
        key: String,
        size: Long,
        modifiedAt: Long,
    ): CachedResult? {
        val metadataFile = cacheMetadataFile(target)
        val metadata = readCacheMetadata(metadataFile, key, size, modifiedAt)
        if (metadataFile.exists() && metadata == null) {

        }
        if (metadata?.durationMs == null) {
            val durationMs = readDurationMs(context, uri)
            val repairedResult = Result(
                path = target.absolutePath,
                durationMs = durationMs,
                width = metadata?.width ?: 0,
                height = metadata?.height ?: 0,
                rotation = metadata?.rotation ?: 0,
                title = metadata?.title,
                mimeType = metadata?.mimeType,
            )
            writeCacheMetadata(target, key, size, modifiedAt, repairedResult)
            return CachedResult(repairedResult, durationRepaired = true)
        }

        val result = Result(
            path = target.absolutePath,
            durationMs = metadata.durationMs,
            width = metadata.width,
            height = metadata.height,
            rotation = metadata.rotation,
            title = metadata.title,
            mimeType = metadata.mimeType,
        )
        return CachedResult(result, durationRepaired = false)
    }

    private fun readDurationMs(context: Context, uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            when (uri.scheme?.lowercase()) {
                "content" -> retriever.setDataSource(context, uri)
                "file" -> retriever.setDataSource(uri.path ?: return 0L)
                else -> return 0L
            }
            parseDurationMs(
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            )
        } catch (error: Exception) {

            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun cacheMetadataFile(target: File): File =
        File(target.parentFile, target.nameWithoutExtension + ".json")

    private fun readCacheMetadata(
        file: File,
        key: String,
        size: Long,
        modifiedAt: Long,
    ): CachedMetadata? = runCatching {
        if (!file.isFile || file.length() <= 0L) return@runCatching null
        val json = JSONObject(file.readText(Charsets.UTF_8))
        if (json.optInt("version", 0) != CACHE_METADATA_VERSION) return@runCatching null
        if (json.optString("cacheKey") != key) return@runCatching null
        if (json.optLong("size", Long.MIN_VALUE) != size) return@runCatching null
        if (json.optLong("modifiedAt", Long.MIN_VALUE) != modifiedAt) return@runCatching null
        val durationMs = when {
            !json.has("durationMs") || json.isNull("durationMs") -> null
            else -> json.optLong("durationMs", 0L).coerceAtLeast(0L)
        }
        CachedMetadata(
            durationMs = durationMs,
            width = json.optInt("width", 0).coerceAtLeast(0),
            height = json.optInt("height", 0).coerceAtLeast(0),
            rotation = ((json.optInt("rotation", 0) % 360) + 360) % 360,
            title = json.optString("title").takeIf { it.isNotBlank() },
            mimeType = json.optString("mimeType").takeIf { it.isNotBlank() },
        )
    }.getOrNull()

    private fun writeCacheMetadata(
        target: File,
        key: String,
        size: Long,
        modifiedAt: Long,
        result: Result,
    ) {
        runCatching {
            val metadataFile = cacheMetadataFile(target)
            val temporary = File(
                metadataFile.parentFile,
                "." + metadataFile.name + ".tmp",
            )
            val json = JSONObject()
                .put("version", CACHE_METADATA_VERSION)
                .put("cacheKey", key)
                .put("size", size)
                .put("modifiedAt", modifiedAt)
                .put("durationMs", if (result.durationMs > 0L) result.durationMs else JSONObject.NULL)
                .put("width", result.width)
                .put("height", result.height)
                .put("rotation", result.rotation)
                .put("title", result.title ?: "")
                .put("mimeType", result.mimeType ?: "")
            temporary.writeText(json.toString(), Charsets.UTF_8)
            if (metadataFile.isFile) metadataFile.delete()
            if (!temporary.renameTo(metadataFile)) {
                temporary.delete()
                throw IOException("THUMBNAIL_CACHE_METADATA_ATOMIC_RENAME_FAILED")
            }
        }.onFailure { error ->

        }
    }

    private fun trimCache(directory: File, protected: File) {
        runCatching {
            synchronized(thumbnailCacheAccountingLock) {
                val now = android.os.SystemClock.elapsedRealtime()
                val directoryPath = directory.absolutePath
                val path = protected.absolutePath
                if (!protected.isFile) return
                val size = protected.length()
                if (thumbnailCacheDirectory == directoryPath &&
                    now - thumbnailCacheLastReconciled < 30_000L
                ) {
                    thumbnailCacheBytes += size - (thumbnailCacheSizes.put(path, size) ?: 0L)
                    if (thumbnailCacheBytes <= MAX_CACHE_BYTES) return
                }

                // Reconcile the real directory before deleting anything. A stale
                // estimate can only cause a scan, never a premature eviction.
                val files = directory.listFiles()
                    ?.filter { it.isFile && it.extension.equals("jpg", ignoreCase = true) }
                    ?: return
                thumbnailCacheDirectory = directoryPath
                thumbnailCacheLastReconciled = now
                thumbnailCacheSizes.clear()
                files.forEach { thumbnailCacheSizes[it.absolutePath] = it.length() }
                thumbnailCacheBytes = thumbnailCacheSizes.values.sum()
                if (thumbnailCacheBytes <= MAX_CACHE_BYTES) return
                for (file in files.sortedBy { it.lastModified() }) {
                    if (file == protected || file.absolutePath in activeThumbnailTargets) continue
                    if (thumbnailCacheBytes <= MAX_CACHE_BYTES) break
                    if (file.delete()) {
                        thumbnailCacheBytes -= thumbnailCacheSizes.remove(file.absolutePath) ?: 0L
                        cacheMetadataFile(file).delete()
                    }
                }
                directory.listFiles()
                    ?.filter { it.isFile && it.extension.equals("json", ignoreCase = true) }
                    ?.forEach { metadata ->
                        val jpg = File(directory, metadata.nameWithoutExtension + ".jpg")
                        if (!jpg.isFile) metadata.delete()
                    }
            }
        }.onFailure {
            synchronized(thumbnailCacheAccountingLock) {
                thumbnailCacheDirectory = null
                thumbnailCacheSizes.clear()
                thumbnailCacheBytes = 0L
                thumbnailCacheLastReconciled = 0L
            }
        }
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
