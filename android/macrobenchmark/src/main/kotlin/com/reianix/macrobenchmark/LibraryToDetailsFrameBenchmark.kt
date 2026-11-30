package com.reianix.macrobenchmark

import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryToDetailsFrameBenchmark {
    @get:Rule val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun openAnimeAndReturnToLibrary() =
        benchmarkRule.measureReiAnixFrames(ReiAnixBenchmarkTab.LIBRARY) {
            openAnimeAndReturn()
        }
}
