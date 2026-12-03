package com.reianix.reianix_local.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonsTitleLogoPolicyTest {
    @Test
    fun matchesOnlyExactAnimeLogoNames() {
        val categories = "Anime and manga logos|2017 anime television series"
        assertEquals(2, CommonsTitleLogoPolicy.matchRank("Black Clover", "File:Black Clover (English) logo.svg", categories))
        assertNull(CommonsTitleLogoPolicy.matchRank("Black Clover", "File:Black Clover season 2 logo.svg", categories))
        assertNull(CommonsTitleLogoPolicy.matchRank("Black Clover", "File:Black Clover logo.jpg", categories))
        assertNull(CommonsTitleLogoPolicy.matchRank("Black Clover", "File:Black Clover logo.svg", "Company logos"))
    }

    @Test
    fun acceptsExactFranchiseLogoWithoutAnimeCategory() {
        assertEquals(4, CommonsTitleLogoPolicy.matchRank("ONE PIECE", "File:One piece logo.svg", "One Piece|Logos"))
        assertNull(CommonsTitleLogoPolicy.matchRank("ONE PIECE", "File:One piece unrelated logo.svg", "One Piece"))
        assertNull(CommonsTitleLogoPolicy.matchRank("ONE PIECE", "File:One piece logo.svg", "Company logos"))
    }

    @Test
    fun acceptsPublicDomainAndCc0ButNotUnclearOrRestrictedCopyright() {
        fun allowed(license: String, copyrighted: String = "False", restrictions: List<String> = emptyList(),
                    attribution: String = "False", deletion: String = "") =
            CommonsTitleLogoPolicy.allowed(license, copyrighted, attribution, "False", restrictions, deletion)
        assertTrue(allowed("Public domain"))
        assertTrue(allowed("CC0 1.0"))
        assertTrue(allowed("Public domain", restrictions = listOf("trademarked")))
        assertFalse(allowed("Public domain", copyrighted = "True"))
        assertFalse(allowed("Public domain", copyrighted = ""))
        assertFalse(allowed("CC BY-SA 4.0"))
        assertFalse(allowed("CC BY-NC 4.0"))
        assertFalse(allowed(""))
        assertFalse(allowed("Public domain", restrictions = listOf("personality")))
        assertFalse(allowed("Public domain", attribution = "True"))
        assertFalse(allowed("Public domain", deletion = "Pending deletion"))
    }
}
