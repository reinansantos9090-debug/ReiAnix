package com.reianix.macrobenchmark

import android.os.SystemClock
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until

internal const val REIANIX_PACKAGE = "com.reianix.app"
private const val LIBRARY_CARD = "reianix-benchmark-library-card"
private const val DETAILS_LIST = "details-episode-list"
private const val DETAILS_SETTLED = "reianix-benchmark-details-settled"
private const val LIBRARY_SETTLED = "reianix-benchmark-library-settled"
private const val UI_TIMEOUT_MS = 15_000L
private const val SCROLL_GESTURES = 4

internal enum class ReiAnixBenchmarkTab(val tabTag: String, val contentTag: String) {
    HOME("reianix-benchmark-home-tab", "reianix-benchmark-home-list"),
    LIBRARY("reianix-benchmark-library-tab", "reianix-benchmark-library-grid"),
}

internal fun MacrobenchmarkRule.measureReiAnixFrames(
    startTab: ReiAnixBenchmarkTab,
    measureBlock: MacrobenchmarkScope.() -> Unit,
) = measureRepeated(
    packageName = REIANIX_PACKAGE,
    metrics = listOf(FrameTimingMetric()),
    compilationMode = CompilationMode.Partial(),
    iterations = 7,
    setupBlock = {
        // Begin at the same scroll position on each run, outside the measured interval.
        killProcess()
        launchReiAnix()
        if (startTab == ReiAnixBenchmarkTab.LIBRARY) selectTab(startTab)
    },
    measureBlock = measureBlock,
)

internal fun MacrobenchmarkScope.launchReiAnix() {
    startActivityAndWait()
    requireNode(ReiAnixBenchmarkTab.HOME.contentTag)
}

internal fun MacrobenchmarkScope.selectTab(tab: ReiAnixBenchmarkTab) {
    val previousTab = when (tab) {
        ReiAnixBenchmarkTab.HOME -> ReiAnixBenchmarkTab.LIBRARY
        ReiAnixBenchmarkTab.LIBRARY -> ReiAnixBenchmarkTab.HOME
    }
    requireNode(tab.tabTag).click()
    requireNode(tab.contentTag)
    awaitGone(previousTab.contentTag)
    if (tab == ReiAnixBenchmarkTab.LIBRARY) requireNode(LIBRARY_CARD)
}

internal fun MacrobenchmarkScope.scrollContent(tab: ReiAnixBenchmarkTab) {
    val content = requireNode(tab.contentTag)
    // Keep gestures above the floating navigation and away from system gesture edges.
    content.setGestureMarginPercentage(0.16f)
    repeat(SCROLL_GESTURES) { index ->
        val canContinue = content.scroll(Direction.DOWN, 0.65f)
        check(canContinue || index == SCROLL_GESTURES - 1) {
            "${tab.name} stopped scrolling too early. Configure a fixture with several screens of content."
        }
        // Allow newly visible artwork to enter composition before the next gesture.
        SystemClock.sleep(250)
    }
}

internal fun MacrobenchmarkScope.openAnimeAndReturn() {
    requireNode(LIBRARY_CARD).click()
    requireNode(DETAILS_LIST)
    requireNode(DETAILS_SETTLED)
    check(device.pressBack()) { "Could not send Back from Details" }
    requireNode(LIBRARY_SETTLED)
    requireNode(LIBRARY_CARD)
}

internal fun MacrobenchmarkScope.switchTabsFromHome(roundTrips: Int) {
    repeat(roundTrips) {
        selectTab(ReiAnixBenchmarkTab.LIBRARY)
        selectTab(ReiAnixBenchmarkTab.HOME)
    }
}

// Compose exposes the raw testTag as a resource ID, without a ':id/' prefix.
private fun selector(tag: String) = when (tag) {
    ReiAnixBenchmarkTab.HOME.contentTag, ReiAnixBenchmarkTab.LIBRARY.contentTag, DETAILS_LIST ->
        By.res(REIANIX_PACKAGE, tag.replace('-', '_'))
    else -> By.res(tag).pkg(REIANIX_PACKAGE)
}

private fun MacrobenchmarkScope.requireNode(tag: String): UiObject2 =
    device.wait(Until.findObject(selector(tag)), UI_TIMEOUT_MS)
        ?: error("Missing $tag. Install the benchmark variant and configure a populated local library.")

private fun MacrobenchmarkScope.awaitGone(tag: String) {
    check(device.wait(Until.gone(selector(tag)), UI_TIMEOUT_MS)) { "$tag did not leave the screen" }
}
