package com.reianix.macrobenchmark

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Opt-in collection on an authorized device or disposable emulator with a populated local
 * library and Portuguese (Brazil) interface. Never invoked by PR CI.
 * Startup and navigation are collected separately so startup profile does not
 * pull every later UI path into the first dex files.
 */
@RunWith(AndroidJUnit4::class)
class ReiAnixProfileGenerator {
    @get:Rule val profiles = BaselineProfileRule()

    @Test fun startup() = profiles.collect(
        packageName = PACKAGE,
        includeInStartupProfile = true,
        maxIterations = 3,
        stableIterations = 2,
    ) {
        launchHome()
    }

    @Test fun libraryAndNavigation() = profiles.collect(
        packageName = PACKAGE,
        includeInStartupProfile = false,
        maxIterations = 3,
        stableIterations = 2,
    ) {
        launchHome()
        scroll()
        selectTab("Biblioteca")
        val poster = device.wait(Until.findObject(By.descStartsWith("Abrir ")), 15_000L)
            ?: error("A biblioteca local precisa conter pelo menos um anime.")
        poster.click()
        check(device.wait(Until.hasObject(By.desc("Voltar")), 10_000L)) { "Detalhes não abriu." }
        scroll()
        device.pressBack()
        check(device.wait(Until.hasObject(By.descStartsWith("Abrir ")), 10_000L))
        scroll()
        selectTab("Buscar")
        selectTab("Configurações")
        selectTab("Biblioteca")
        selectTab("Início")
    }

    private fun MacrobenchmarkScope.launchHome() {
        pressHome()
        startActivityAndWait()
        check(device.wait(Until.hasObject(By.desc("Início")), 20_000L)) {
            "Conclua o onboarding e mantenha o idioma Português (Brasil)."
        }
    }

    private fun MacrobenchmarkScope.selectTab(label: String) {
        val tab = device.wait(Until.findObject(By.desc(label)), 10_000L)
            ?: error("Aba indisponível: " + label)
        tab.click()
        device.waitForIdle()
    }

    private fun MacrobenchmarkScope.scroll() {
        val x = device.displayWidth / 2
        val top = device.displayHeight / 4
        val bottom = device.displayHeight * 3 / 4
        repeat(2) { device.swipe(x, bottom, x, top, 25); device.waitForIdle() }
        repeat(2) { device.swipe(x, top, x, bottom, 25); device.waitForIdle() }
    }

    private companion object { const val PACKAGE = "com.reianix.app" }
}
