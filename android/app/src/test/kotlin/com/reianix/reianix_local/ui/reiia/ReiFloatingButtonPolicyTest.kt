package com.reianix.reianix_local.ui.reiia

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiFloatingButtonPolicyTest {

    @Test
    fun buttonMeetsSpecSizeAndTouchTarget() {
        assertTrue(ReiFloatingButtonSpec.size >= 52.dp)
        assertTrue(ReiFloatingButtonSpec.size <= 56.dp)
        assertTrue(ReiFloatingButtonSpec.size >= 48.dp)
        assertEquals(52.dp, ReiFloatingButtonSpec.avatarSize)
    }

    @Test
    fun clearanceSitsAboveEachBottomBarStyle() {
        // Bar height + 12dp gap; navigationBarsPadding adds the system inset.
        assertEquals(76.dp, reiFloatingBottomClearance(ReiFloatingNavBar.CLASSIC))
        assertEquals(92.dp, reiFloatingBottomClearance(ReiFloatingNavBar.CAPSULES))
        assertEquals(90.dp, reiFloatingBottomClearance(ReiFloatingNavBar.FLOATING))
        assertEquals(16.dp, reiFloatingBottomClearance(ReiFloatingNavBar.NONE))
    }

    @Test
    fun contentClearancePreservesHistoricBehaviourWithoutButton() {
        assertEquals(78.dp, reiFloatingContentClearance(ReiFloatingNavBar.FLOATING, false))
        assertEquals(0.dp, reiFloatingContentClearance(ReiFloatingNavBar.CLASSIC, false))
        assertEquals(0.dp, reiFloatingContentClearance(ReiFloatingNavBar.CAPSULES, false))
        assertEquals(0.dp, reiFloatingContentClearance(ReiFloatingNavBar.NONE, false))
    }

    @Test
    fun contentClearanceLetsLastRowScrollClearWithButton() {
        for (bar in ReiFloatingNavBar.values()) {
            assertTrue(reiFloatingContentClearance(bar, true) >= 56.dp)
        }
        // Floating keeps its larger historic clearance.
        assertEquals(78.dp, reiFloatingContentClearance(ReiFloatingNavBar.FLOATING, true))
    }

    @Test
    fun floatAnimationStaysSubtle() {
        assertTrue(ReiFloatingButtonSpec.FLOAT_LIFT_DP <= 3f)
        assertTrue(ReiFloatingButtonSpec.PULSE_SCALE <= 0.03f)
        assertTrue(ReiFloatingButtonSpec.FLOAT_MILLIS >= 2_000)
    }
}
