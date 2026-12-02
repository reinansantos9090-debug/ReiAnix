package com.reianix.reianix_local.ui.navigation

import com.reianix.reianix_local.ui.motion.SCREEN_TRANSITION_MILLIS
import com.reianix.reianix_local.ui.motion.reiAnixPrimaryTabProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiAnixNavigationMotionPolicyTest {
    @Test fun differentRecommendedAnimesStillAnimateOnSameRoute() {
        assertEquals(ReiAnixRouteAnimation.DETAILS,
            reiAnixRouteAnimation(ReiAnixRoutes.DETAILS, ReiAnixRoutes.DETAILS,
                sameEntry = false, systemAnimationsEnabled = true))
    }

    @Test fun unchangedEntryAndSystemMotionOffNeverAnimate() {
        assertEquals(ReiAnixRouteAnimation.NONE,
            reiAnixRouteAnimation(ReiAnixRoutes.HOME, ReiAnixRoutes.HOME,
                sameEntry = true, systemAnimationsEnabled = true))
        assertEquals(ReiAnixRouteAnimation.NONE,
            reiAnixRouteAnimation(ReiAnixRoutes.LIBRARY, ReiAnixRoutes.DETAILS,
                sameEntry = false, systemAnimationsEnabled = false))
    }

    @Test fun detailAndAniListKeepTargetedMotionWhilePrimaryTabsSwitchDirectly() {
        assertEquals(ReiAnixRouteAnimation.DETAILS,
            reiAnixRouteAnimation(ReiAnixRoutes.LIBRARY, ReiAnixRoutes.DETAILS,
                sameEntry = false, systemAnimationsEnabled = true))
        assertEquals(ReiAnixRouteAnimation.DETAILS,
            reiAnixRouteAnimation(ReiAnixRoutes.ANILIST_DETAILS, ReiAnixRoutes.SEARCH,
                sameEntry = false, systemAnimationsEnabled = true))
        assertEquals(ReiAnixRouteAnimation.NONE,
            reiAnixRouteAnimation(ReiAnixRoutes.LIBRARY, ReiAnixRoutes.SEARCH,
                sameEntry = false, systemAnimationsEnabled = true))
    }

    @Test fun everyDistinctPrimaryTabPairSwitchesWithoutScreenFade() {
        val tabs = listOf(ReiAnixRoutes.HOME, ReiAnixRoutes.LIBRARY, ReiAnixRoutes.SEARCH, ReiAnixRoutes.SETTINGS)
        for (from in tabs) for (to in tabs) {
            assertEquals(from != to, reiAnixIsPrimaryTabTransition(from, to))
            assertEquals(ReiAnixRouteAnimation.NONE,
                reiAnixRouteAnimation(from, to, sameEntry = from == to, systemAnimationsEnabled = true))
        }
        assertFalse(reiAnixIsPrimaryTabTransition(ReiAnixRoutes.SEARCH, ReiAnixRoutes.DETAILS))
        assertFalse(reiAnixIsPrimaryTabTransition(null, ReiAnixRoutes.SEARCH))
    }

    @Test fun settingsInternalNavigationAndSecondaryRoutesKeepExistingMotion() {
        assertEquals(ReiAnixRouteAnimation.STANDARD,
            reiAnixRouteAnimation(ReiAnixRoutes.SETTINGS, ReiAnixRoutes.SETTINGS_GENERAL,
                sameEntry = false, systemAnimationsEnabled = true))
        assertEquals(ReiAnixRouteAnimation.STANDARD,
            reiAnixRouteAnimation(ReiAnixRoutes.SETTINGS_GENERAL, ReiAnixRoutes.SETTINGS,
                sameEntry = false, systemAnimationsEnabled = true))
        assertEquals(ReiAnixRouteAnimation.STANDARD,
            reiAnixRouteAnimation(ReiAnixRoutes.LIBRARY, ReiAnixRoutes.MY_LIST,
                sameEntry = false, systemAnimationsEnabled = true))
    }

    @Test fun sharedTabProgressReducesOutgoingOpacityWithoutAnArtificialDelay() {
        assertEquals(150, SCREEN_TRANSITION_MILLIS)
        assertEquals(0f, reiAnixPrimaryTabProgress(0f), 0.0001f)
        assertEquals(1f, reiAnixPrimaryTabProgress(1f), 0.0001f)
        assertEquals(0.75f, reiAnixPrimaryTabProgress(0.5f), 0.0001f)
        var previous = 0f
        for (frame in 1..150) {
            val progress = reiAnixPrimaryTabProgress(frame / 150f)
            assertTrue(progress >= previous)
            assertTrue(progress in 0f..1f)
            previous = progress
        }
    }

    @Test fun profileNavigationUsesOneSymmetricPolicyInBothDirections() {
        for (route in listOf(ReiAnixRoutes.HOME, ReiAnixRoutes.LIBRARY,
            ReiAnixRoutes.SEARCH, ReiAnixRoutes.SETTINGS, ReiAnixRoutes.COLLECTOR,
            ReiAnixRoutes.COLLECTIONS, ReiAnixRoutes.SETTINGS_GENERAL)) {
            assertEquals(ReiAnixRouteAnimation.PROFILE,
                reiAnixRouteAnimation(route, ReiAnixRoutes.PROFILE, false, true))
            assertEquals(ReiAnixRouteAnimation.PROFILE,
                reiAnixRouteAnimation(ReiAnixRoutes.PROFILE, route, false, true))
        }
        assertEquals(ReiAnixRouteAnimation.NONE,
            reiAnixRouteAnimation(ReiAnixRoutes.HOME, ReiAnixRoutes.PROFILE, false, false))
        assertEquals(ReiAnixRouteAnimation.DETAILS,
            reiAnixRouteAnimation(ReiAnixRoutes.PROFILE, ReiAnixRoutes.DETAILS, false, true))
    }

    @Test fun tappingActiveTabDoesNotRestartItsTransitionOrResetState() {
        assertFalse(shouldNavigateToTopLevel(ReiAnixRoutes.LIBRARY, ReiAnixRoutes.LIBRARY))
        assertTrue(shouldNavigateToTopLevel(ReiAnixRoutes.DETAILS, ReiAnixRoutes.LIBRARY))
        assertTrue(shouldNavigateToTopLevel(ReiAnixRoutes.LIBRARY, ReiAnixRoutes.HOME))
    }
}
