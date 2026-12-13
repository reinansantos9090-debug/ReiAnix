package com.reianix.reianix_local.ui.artwork

import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiAnixHomeBackdropFramingTest {
    @Test fun primaryArtworkPrecedesFallbackAndRemotePreferenceIsRespected() {
        val poster = "https://example.org/poster.jpg"
        val banner = "https://example.org/banner.jpg"
        assertEquals(listOf("/local/poster.jpg", poster, "/local/banner.jpg", banner),
            homeHeroCandidates("/local/poster.jpg", "/local/banner.jpg", poster, banner, true))
        assertEquals(listOf("/local/banner.jpg", banner, "/local/poster.jpg", poster),
            homeHeroCandidates("/local/banner.jpg", "/local/poster.jpg", banner, poster, true))
        assertEquals(listOf("/local/banner.jpg"),
            homeHeroCandidates(null, "/local/banner.jpg", poster, banner, false))
    }

    @Test fun neutralImageStaysNearPreferredFraming() {
        assertEquals(.5f, heroCropStart(FloatArray(96) { 1f }, .35f, .5f), .0001f)
        assertEquals(.30f, heroCropStart(FloatArray(96) { 1f }, .35f, .30f), .0001f)
    }

    @Test fun cropMovesTowardStrongOffCenterSubject() {
        val energy = FloatArray(96) { if (it >= 75) 10f else .01f }
        assertTrue(heroCropStart(energy, .25f, .5f) > .9f)
        assertTrue(heroCropStart(energy.reversedArray(), .25f, .5f) < .1f)
    }

    @Test fun alignmentNeverIntroducesEmptySpaceForScaledCrop() {
        val focus = HomeHeroFocus(FloatArray(96) { if (it >= 75) 10f else .01f }, FloatArray(96) { 1f })
        val align = HomeHeroCropAlignment(focus)
        val size = IntSize(2000, 500)
        val space = IntSize(700, 500)
        val offset = align.align(size, space, LayoutDirection.Ltr)
        assertTrue(offset.x in -1300..0)
        assertEquals(0, offset.y)
        assertEquals(offset, align.align(size, space, LayoutDirection.Rtl))
    }

}
