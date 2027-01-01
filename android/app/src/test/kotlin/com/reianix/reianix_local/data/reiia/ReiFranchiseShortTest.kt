package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiFranchiseShortTest {
    @Test fun bleachTybwNaoECurto() {
        assertTrue(reiIsLongFranchiseSeason(
            "Bleach: Thousand-Year Blood War"))
        assertEquals(
            reiFranchiseKey("Bleach"),
            reiFranchiseKey("Bleach: Thousand-Year Blood War"),
        )
    }
    @Test fun mhaTemporadaNaoECurta() {
        assertTrue(reiIsLongFranchiseSeason(
            "My Hero Academia Season 6"))
        assertTrue(reiIsLongFranchiseSeason(
            "Boku no Hero Academia 7th Season"))
    }
    @Test fun continuacoesDaFranquiaNaoVoltamComoObraNova() {
        assertEquals(
            reiFranchiseKey("Naruto"),
            reiFranchiseKey("Naruto: Shippuden"),
        )
        assertEquals(
            reiFranchiseKey("Naruto"),
            reiFranchiseKey("Boruto: Naruto Next Generations"),
        )
        assertEquals(
            reiFranchiseKey("My Hero Academia"),
            reiFranchiseKey("Boku no Hero Academia Season 7"),
        )
    }

    @Test fun obraCurtaPassa() {
        assertFalse(reiIsLongFranchiseSeason("Frieren"))
        assertTrue(reiIsLongFranchiseSeason("Mob Psycho 100"))
    }
}
