package com.reianix.macrobenchmark

import androidx.annotation.RequiresApi
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RequiresApi(28)
@SdkSuppress(minSdkVersion = 28)
@RunWith(AndroidJUnit4::class)
class ReiAnixBaselineProfile {
    @get:Rule val baselineProfileRule = BaselineProfileRule()

    @Test
    fun collectStartup() = baselineProfileRule.collect(
        packageName = REIANIX_PACKAGE,
        outputFilePrefix = "reianix-startup",
        includeInStartupProfile = true,
    ) {
        launchReiAnix()
    }

    @Test
    fun collectNavigationAndScrolling() = baselineProfileRule.collect(
        packageName = REIANIX_PACKAGE,
        outputFilePrefix = "reianix",
    ) {
        launchReiAnix()
        scrollContent(ReiAnixBenchmarkTab.HOME)
        selectTab(ReiAnixBenchmarkTab.LIBRARY)
        openAnimeAndReturn()
        scrollContent(ReiAnixBenchmarkTab.LIBRARY)
        selectTab(ReiAnixBenchmarkTab.HOME)
        switchTabsFromHome(roundTrips = 2)
    }
}
