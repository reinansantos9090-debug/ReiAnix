package com.reianix.reianix_local.data.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiCardCoverChainTest {
    private val extra = "https://img.example/extra.jpg"
    private val large = "https://img.example/large.jpg"
    private val banner = "https://img.example/banner.jpg"

    @Test
    fun chainIsExtraLargeThenLargeThenBanner() {
        assertEquals(listOf(extra, large, banner), reiCardCoverChain(extra, large, banner))
        assertEquals(listOf(large, banner), reiCardCoverChain(null, large, banner))
        assertEquals(listOf(banner), reiCardCoverChain(null, null, banner))
        assertTrue(reiCardCoverChain(null, null, null).isEmpty())
    }

    @Test
    fun cleartextStepIsDroppedWithoutDroppingTheRest() {
        assertEquals(
            listOf(large, banner),
            reiCardCoverChain("http://img.example/extra.jpg", large, banner),
        )
        // Card local: coverUrl gravado cleartext, banner HTTPS assume.
        assertEquals(
            listOf(banner),
            reiCardCoverChain(null, "http://img.example/cover.jpg", banner),
        )
    }

    @Test
    fun invalidStepsAreDropped() {
        assertTrue(reiCardCoverChain("  ", "null", "file:///tmp/c.jpg").isEmpty())
        assertEquals(
            listOf(large),
            reiCardCoverChain("https://img.example/with space.jpg", large, null),
        )
        assertEquals(
            listOf(large),
            reiCardCoverChain("https://user:pass@img.example/x.jpg", large, null),
        )
    }

    @Test
    fun duplicatesCollapseKeepingOrderAndTrimming() {
        assertEquals(
            listOf(extra, banner),
            reiCardCoverChain(" $extra ", extra, banner),
        )
        assertEquals(
            listOf(large),
            reiCardCoverChain(null, large, large),
        )
    }
}
