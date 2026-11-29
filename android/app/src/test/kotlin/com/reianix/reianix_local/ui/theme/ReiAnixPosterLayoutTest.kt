package com.reianix.reianix_local.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiAnixPosterLayoutTest {
    private val compact = ReiAnixResponsiveMetrics.compactDefaults()

    @Test
    fun posterSizeAloneDeterminesTheGridCardWidth() {
        for (widthClass in ReiAnixWindowWidthClass.values()) {
            val metrics = compact.copy(widthClass = widthClass)
            var previous = metrics.posterCardWidth(0)
            for (size in 1..16) {
                val current = metrics.posterCardWidth(size)
                assertTrue("Poster sizes must increase on $widthClass", current > previous)
                previous = current
            }
        }
    }

    @Test
    fun cardSizeChoicesStayDistinctAcrossPhoneAndTabletWidths() {
        for (widthClass in ReiAnixWindowWidthClass.values()) {
            val metrics = compact.copy(widthClass = widthClass)
            val small = metrics.gridItemMinWidth("small")
            val medium = metrics.gridItemMinWidth("medium")
            val large = metrics.gridItemMinWidth("large")
            assertTrue("Small cards should be narrower on $widthClass", small < medium)
            assertTrue("Large cards should be wider on $widthClass", medium < large)
        }
    }

    @Test
    fun compactViewportScalesVisualsWithoutChangingNormalPhoneMetrics() {
        assertEquals(1f, reiAnixCompactScale(360f), 0.001f)
        assertEquals(1f, reiAnixCompactScale(411f), 0.001f)
        assertEquals(0.72f, reiAnixCompactScale(220f), 0.001f)
        assertEquals(1f, reiAnixCompactScale(Float.POSITIVE_INFINITY), 0.001f)
        val narrow = compact.copy(maxWidth = 280.dp)
        assertTrue(narrow.posterCardWidth(5) < compact.posterCardWidth(5))
        assertTrue(narrow.detailsHeroHeight() < compact.detailsHeroHeight())
        assertTrue(narrow.detailsPosterWidth() < compact.detailsPosterWidth())
        assertEquals(112f, compact.detailsPosterWidth().value, 0.001f)
    }

    @Test
    fun posterOverlapCannotConsumeMoreThanHalfItsHeight() {
        for (width in listOf(240, 280, 320, 360, 411, 600, 840)) {
            val metrics = compact.copy(maxWidth = width.dp)
            val height = metrics.detailsPosterWidth() / ReiAnixTokens.Dimensions.posterAspectRatio
            assertTrue(metrics.detailsPosterOverlap() <= height * 0.5f)
            assertTrue(metrics.detailsHeroHeight() + height - metrics.detailsPosterOverlap() > metrics.detailsHeroHeight())
        }
    }

    @Test
    fun playerVisualScaleAccountsForShortLandscapeWindows() {
        assertEquals(1f, reiAnixPlayerVisualScale(800f, 400f, true), 0.001f)
        assertEquals(0.72f, reiAnixPlayerVisualScale(640f, 240f, true), 0.001f)
        assertEquals(0.8f, reiAnixPlayerVisualScale(800f, 288f, true), 0.001f)
        assertEquals(1f, reiAnixPlayerVisualScale(360f, 800f, false), 0.001f)
        assertEquals(280f / 360f, reiAnixPlayerVisualScale(280f, 600f, false), 0.001f)
    }
}
