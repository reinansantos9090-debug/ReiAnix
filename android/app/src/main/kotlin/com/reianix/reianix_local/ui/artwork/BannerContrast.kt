package com.reianix.reianix_local.ui.artwork

/**
 * The upper and lower regions are evaluated independently. A bright patch
 * covering a meaningful portion of the region must not be hidden by averaging
 * the entire banner. The center of the artwork does not need a contrast scrim.
 */
internal data class BannerContrast(val top: Float, val bottom: Float)

internal fun analyzeBannerContrast(width: Int, height: Int, pixels: IntArray): BannerContrast {
    require(width > 0 && height > 0 && pixels.size == width * height)
    val rows = (height * .30f).toInt().coerceIn(1, height)
    fun region(start: Int, end: Int): Float {
        val histogram = IntArray(256)
        var count = 0
        for (y in start until end) for (x in 0 until width) {
            val p = pixels[y * width + x]
            val luma = ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10
            histogram[luma]++
            count++
        }
        val target = (count * .85f).toInt().coerceIn(0, count - 1)
        var accumulated = 0
        for (luma in histogram.indices) {
            accumulated += histogram[luma]
            if (accumulated > target) {
                return ((luma / 255f - .32f) / .68f).coerceIn(0f, 1f)
            }
        }
        return 0f
    }
    return BannerContrast(region(0, rows), region(height - rows, height))
}
