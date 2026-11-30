package com.reianix.macrobenchmark

import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReiAnixFrameBenchmark {
    @get:Rule val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun scrollHome() = benchmarkRule.measureReiAnixFrames(ReiAnixBenchmarkTab.HOME) {
        scrollContent(ReiAnixBenchmarkTab.HOME)
    }

    @Test
    fun scrollLibrary() = benchmarkRule.measureReiAnixFrames(ReiAnixBenchmarkTab.LIBRARY) {
        scrollContent(ReiAnixBenchmarkTab.LIBRARY)
    }

    @Test
    fun switchTabs() = benchmarkRule.measureReiAnixFrames(ReiAnixBenchmarkTab.HOME) {
        switchTabsFromHome(roundTrips = 8)
    }
}
