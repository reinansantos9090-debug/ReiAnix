package com.reianix.reianix_local.ui.navigation

import com.reianix.reianix_local.data.settings.ReiAnixSettingsContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiAnixInterfaceSizingTest {
    @Test fun defaultIsUnchangedAndSystemModeIsOptIn() {
        val key = ReiAnixSettingsContract.INTERFACE_SCALE_KEY
        assertEquals("reianix", ReiAnixSettingsContract.defaultFor(key))
        assertEquals("reianix", ReiAnixSettingsContract.interfaceScale(null))
        assertEquals("reianix", ReiAnixSettingsContract.interfaceScale("invalid"))
        assertEquals("system", ReiAnixSettingsContract.withDefaults(mapOf(key to "system"))[key])
        assertFalse(reiAnixUsesSystemSizing("reianix", ReiAnixRoutes.HOME))
        assertTrue(reiAnixUsesSystemSizing("system", ReiAnixRoutes.HOME))
        assertTrue(reiAnixUsesSystemSizing("system", ReiAnixRoutes.LIBRARY))
    }

    @Test fun protectedScreensKeepOriginalSizingInBothModes() {
        for (mode in listOf("reianix", "system")) {
            for (route in listOf(ReiAnixRoutes.DETAILS, ReiAnixRoutes.ANILIST_DETAILS, ReiAnixRoutes.PLAYER)) {
                assertFalse(reiAnixUsesSystemSizing(mode, route))
            }
        }
    }
}
