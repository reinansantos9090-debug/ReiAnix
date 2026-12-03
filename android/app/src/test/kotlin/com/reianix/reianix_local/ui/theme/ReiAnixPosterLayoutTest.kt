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
    fun landscapeUsesCompactPosterScaleAndShorterHeroWithoutChangingPortrait() {
        val portrait = reiAnixResponsiveMetrics(640.dp, 1000.dp)
        val landscape = reiAnixResponsiveMetrics(1000.dp, 400.dp)
        assertTrue(!portrait.usesWideLayout)
        assertTrue(landscape.usesWideLayout)
        assertEquals(compact.posterCardWidth(3), landscape.posterCardWidth(3))
        assertTrue(landscape.detailsHeroHeight() <= landscape.maxHeight * .5f)
        assertTrue(landscape.homeHeroHeight() <= landscape.maxHeight * .5f)
        assertTrue(landscape.detailsInlineActions(1f))
        assertTrue(!landscape.detailsInlineActions(3f))
        assertEquals(420.dp, landscape.detailsPlayMaxWidth)
    }

    @Test
    fun realTabletUsesWideDetailsInPortraitAndLandscape() {
        for (metrics in listOf(
            reiAnixResponsiveMetrics(800.dp, 1200.dp, isTablet = true),
            reiAnixResponsiveMetrics(1200.dp, 800.dp, isTablet = true),
        )) {
            assertTrue(metrics.usesWideLayout)
            assertEquals(144.dp, metrics.detailsPosterWidth())
            assertTrue(metrics.detailsHeroHeight() <= 320.dp)
            assertEquals(16.dp, metrics.detailsPosterOverlap())
        }
        assertTrue(!reiAnixResponsiveMetrics(480.dp, 320.dp).usesWideLayout)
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
