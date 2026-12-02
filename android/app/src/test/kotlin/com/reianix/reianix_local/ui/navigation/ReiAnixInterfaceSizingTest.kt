package com.reianix.reianix_local.ui.navigation

import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiAnixInterfaceSizingTest {
    @Test fun hybridIsDefaultAndExplicitChoicesAreRetained() {
        val key = ReiAnixSettingsContract.INTERFACE_SCALE_KEY
        assertEquals("hybrid", ReiAnixSettingsContract.defaultFor(key))
        assertEquals("hybrid", ReiAnixSettingsContract.interfaceScale(null))
        assertEquals("hybrid", ReiAnixSettingsContract.interfaceScale("invalid"))
        for (mode in listOf("hybrid", "reianix", "system")) {
            assertEquals(mode, ReiAnixSettingsContract.withDefaults(mapOf(key to mode))[key])
        }
        assertEquals("5", ReiAnixSettingsContract.defaultFor("appearance.poster_size"))
        assertEquals("12", ReiAnixSettingsContract.withDefaults(mapOf("appearance.poster_size" to "12"))["appearance.poster_size"])
    }

    @Test fun hybridProtectsShellAndOnlyAdaptsChosenDestinations() {
        for (route in listOf(ReiAnixRoutes.HOME, ReiAnixRoutes.LIBRARY)) {
            assertEquals(ReiAnixHybridRouteSizing.POSTERS, reiAnixHybridRouteSizing(route))
        }
        for (route in listOf(ReiAnixRoutes.SEARCH, ReiAnixRoutes.COLLECTOR)) {
            assertEquals(ReiAnixHybridRouteSizing.SYSTEM, reiAnixHybridRouteSizing(route))
        }
        for (route in listOf(ReiAnixRoutes.DETAILS, ReiAnixRoutes.ANILIST_DETAILS,
            ReiAnixRoutes.PLAYER, ReiAnixRoutes.SETTINGS, ReiAnixRoutes.SETTINGS_GENERAL,
            ReiAnixRoutes.PROFILE, ReiAnixRoutes.STORAGE, ReiAnixRoutes.MY_LIST,
            ReiAnixRoutes.COLLECTIONS, ReiAnixRoutes.ORGANIZE, ReiAnixRoutes.TIMELINE,
            ReiAnixRoutes.RECOVERY, null)) {
            assertEquals(ReiAnixHybridRouteSizing.ORIGINAL, reiAnixHybridRouteSizing(route))
            assertFalse(reiAnixUsesSystemSizing("hybrid", route))
        }
    }

    @Test fun previousModesKeepTheirExistingBehavior() {
        assertFalse(reiAnixUsesSystemSizing("reianix", ReiAnixRoutes.HOME))
        assertTrue(reiAnixUsesSystemSizing("system", ReiAnixRoutes.HOME))
        assertTrue(reiAnixUsesSystemSizing("system", ReiAnixRoutes.LIBRARY))
        for (route in listOf(ReiAnixRoutes.DETAILS, ReiAnixRoutes.ANILIST_DETAILS, ReiAnixRoutes.PLAYER)) {
            assertFalse(reiAnixUsesSystemSizing("system", route))
        }
    }
}
