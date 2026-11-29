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
    fun visualScaleIsOrientationIndependentAndBounded() {
        for (width in listOf(280, 320, 360, 411, 480, 600, 640, 690, 840)) {
            val scale = reiAnixVisualScale(width, 1000, 1f)
            assertTrue(scale in 0.60f..1f)
            assertEquals(scale, reiAnixVisualScale(1000, width, 1f), 0.001f)
        }
        assertEquals(1f, reiAnixVisualScale(690, 1500, 1f), 0.001f)
        assertEquals(0.60f, reiAnixVisualScale(320, 700, 1f), 0.001f)
        assertEquals(1f, reiAnixVisualScale(0, 700, 1f), 0.001f)
    }

    @Test
    fun accessibilityFontScalingRestoresSystemDensity() {
        val normal = reiAnixVisualScale(320, 700, 1f)
        val larger = reiAnixVisualScale(320, 700, 1.25f)
        assertTrue(larger > normal)
        assertEquals(1f, reiAnixVisualScale(320, 700, 1.5f), 0.001f)
        assertEquals(1f, reiAnixVisualScale(320, 700, 2f), 0.001f)
    }

    @Test
    fun detailArtworkGeometryPreservesReferenceAndScalesForNarrowWindows() {
        val reference = compact.copy(maxWidth = 640.dp, horizontalPadding = 16.dp)
        assertEquals(300f, reference.detailsHeroHeight().value, 0.001f)
        assertEquals(112f, reference.detailsPosterWidth().value, 0.001f)
        assertEquals(64f, reference.detailsPosterOverlap().value, 0.001f)
        for (width in listOf(280, 320, 360, 411, 480, 600)) {
            val narrow = reference.copy(maxWidth = width.dp)
            assertTrue(narrow.detailsHeroHeight() <= reference.detailsHeroHeight())
            assertTrue(narrow.detailsPosterWidth() < reference.detailsPosterWidth())
            assertTrue(narrow.detailsPosterOverlap() < narrow.detailsPosterWidth() / ReiAnixTokens.Dimensions.posterAspectRatio)
        }
    }
}
