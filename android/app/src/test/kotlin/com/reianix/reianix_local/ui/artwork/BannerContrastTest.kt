package com.reianix.reianix_local.ui.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BannerContrastTest {
    @Test fun darkArtworkNeedsNoExtraContrast() {
        val result = analyzeBannerContrast(10, 10, IntArray(100) { 0xff202020.toInt() })
        assertEquals(0f, result.top, .001f)
        assertEquals(0f, result.bottom, .001f)
    }

    @Test fun brightArtworkReceivesContrastAtBothEdges() {
        val result = analyzeBannerContrast(10, 10, IntArray(100) { -1 })
        assertEquals(1f, result.top, .001f)
        assertEquals(1f, result.bottom, .001f)
    }

    @Test fun edgesAreIndependentAndCenterDoesNotDriveContrast() {
        val pixels = IntArray(100) { if (it < 30) -1 else if (it < 70) -1 else 0xff202020.toInt() }
        val result = analyzeBannerContrast(10, 10, pixels)
        assertTrue(result.top > .9f)
        assertEquals(0f, result.bottom, .001f)
        val centerOnly = analyzeBannerContrast(10, 10, IntArray(100) { if (it in 30..69) -1 else 0 })
        assertEquals(0f, centerOnly.top, .001f)
        assertEquals(0f, centerOnly.bottom, .001f)
    }
}
