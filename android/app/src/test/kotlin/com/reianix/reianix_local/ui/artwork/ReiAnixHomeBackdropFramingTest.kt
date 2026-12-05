package com.reianix.reianix_local.ui.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiAnixHomeBackdropFramingTest {
    @Test
    fun onlyNearMatchingLandscapeRatiosMayCrop() {
        assertTrue(homeBackdropMayCrop(1500f, 1000f, 720f, 480f))
        assertFalse(homeBackdropMayCrop(1920f, 1080f, 720f, 480f))
        assertFalse(homeBackdropMayCrop(2560f, 1080f, 720f, 480f))
        assertFalse(homeBackdropMayCrop(600f, 900f, 720f, 480f))
        assertFalse(homeBackdropMayCrop(0f, 900f, 720f, 480f))
    }

    @Test
    fun realBannerPrecedesPosterAndRemotePreferenceIsRespected() {
        val banner = "https://example.org/banner.jpg"
        val poster = "https://example.org/poster.jpg"
        assertEquals(listOf("/local/banner.jpg", banner, "/local/poster.jpg", poster),
            homeBackdropCandidates("/local/banner.jpg", "/local/poster.jpg", banner, poster, true))
        assertEquals(listOf(banner, "/local/poster.jpg", poster),
            homeBackdropCandidates(null, "/local/poster.jpg", banner, poster, true))
        assertEquals(listOf("/local/poster.jpg"),
            homeBackdropCandidates(null, "/local/poster.jpg", banner, poster, false))
    }
}
