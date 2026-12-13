package com.reianix.reianix_local.ui.artwork

import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Small, resolution-independent saliency profile. Compute once on the existing
 * sampled bitmap, cache the profiles (not the bitmap), and choose a crop window
 * matching the actual scaled image and available viewport.
 */
internal data class HomeHeroFocus(val columns: FloatArray, val rows: FloatArray)

/** A conservative center/top preference avoids choosing a busy background edge.
 * A sliding window evaluates only the part actually visible after Crop. */
internal fun heroCropStart(energy: FloatArray, fraction: Float, preferredStart: Float): Float {
    val preference = preferredStart.coerceIn(0f, 1f)
    if (energy.size < 2 || !fraction.isFinite() || fraction >= .97f) return preference
    val window = (energy.size * fraction.coerceIn(0f, 1f)).roundToInt().coerceIn(1, energy.size)
    val travel = energy.size - window
    if (travel == 0) return preference
    val preferred = (travel * preference).roundToInt()
    var sum = 0f
    for (i in 0 until window) sum += energy[i]
    var preferredScore = 0f
    for (i in preferred until preferred + window) preferredScore += energy[i]
    var best = preferred
    var score = preferredScore
    for (start in 0..travel) {
        if (start > 0) sum += energy[start + window - 1] - energy[start - 1]
        if (sum > score) {
            best = start
            score = sum
        }
    }
    if (score <= preferredScore * 1.15f || score <= 0f) return preference
    return best.toFloat() / travel
}

/** Coarse shape contrast and local color separation, not face detection.
 * Small box averages suppress individual line/texture noise in anime art.
 * Downweight the lower poster area, which often contains lettering and credits. */
internal fun analyzeHomeHeroFocus(width: Int, height: Int, pixels: IntArray): HomeHeroFocus {
    if (width < 3 || height < 3 || pixels.size != width * height)
        return HomeHeroFocus(FloatArray(0), FloatArray(0))
    val luma = FloatArray(pixels.size) { i ->
        val p = pixels[i]
        (.299f * ((p ushr 16) and 255) + .587f * ((p ushr 8) and 255) + .114f * (p and 255)) / 255f
    }
    val coarse = FloatArray(pixels.size)
    for (y in 0 until height) for (x in 0 until width) {
        var sum = 0f
        var count = 0
        for (dy in -2..2) for (dx in -2..2) {
            val xx = x + dx
            val yy = y + dy
            if (xx in 0 until width && yy in 0 until height) {
                sum += luma[yy * width + xx]
                count++
            }
        }
        coarse[y * width + x] = sum / count
    }
    val columns = FloatArray(width)
    val rows = FloatArray(height)
    for (y in 1 until height - 1) for (x in 1 until width - 1) {
        val i = y * width + x
        val edge = abs(coarse[i + 1] - coarse[i - 1]) + abs(coarse[i + width] - coarse[i - width])
        val vertical = y.toFloat() / (height - 1)
        val weight = when {
            vertical > .82f -> .30f
            vertical < .08f -> .65f
            else -> 1f
        }
        val value = edge.coerceAtMost(.35f) * weight
        columns[x] += value
        rows[y] += value
    }
    return HomeHeroFocus(columns, rows)
}

/** Crop fills every pixel without stretching. The poster defaults slightly
 * toward the top; salient content may shift the crop when clearly beneficial.
 * Alignment uses physical image coordinates regardless of UI language. */
internal class HomeHeroCropAlignment(private val focus: HomeHeroFocus?) : Alignment {
    override fun align(size: IntSize, space: IntSize, layoutDirection: LayoutDirection): IntOffset {
        val extraX = (size.width - space.width).coerceAtLeast(0)
        val extraY = (size.height - space.height).coerceAtLeast(0)
        val x = if (extraX == 0 || size.width <= 0) .5f else
            focus?.let { heroCropStart(it.columns, space.width.toFloat() / size.width, .5f) } ?: .5f
        val y = if (extraY == 0 || size.height <= 0) .30f else
            focus?.let { heroCropStart(it.rows, space.height.toFloat() / size.height, .30f) } ?: .30f
        val offsetX = if (size.width < space.width) (space.width - size.width) / 2
            else -(extraX * x).roundToInt()
        val offsetY = if (size.height < space.height) (space.height - size.height) / 2
            else -(extraY * y).roundToInt()
        return IntOffset(offsetX, offsetY)
    }
}

/** Crop slightly less aggressively so a little more of each source image remains visible. */
internal object HomeHeroReducedZoomCrop : ContentScale {
    private const val zoomOutFactor = .97f

    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
        val crop = ContentScale.Crop.computeScaleFactor(srcSize, dstSize)
        return ScaleFactor(crop.scaleX * zoomOutFactor, crop.scaleY * zoomOutFactor)
    }
}
