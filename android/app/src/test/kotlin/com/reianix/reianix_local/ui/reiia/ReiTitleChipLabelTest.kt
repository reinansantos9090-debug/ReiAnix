package com.reianix.reianix_local.ui.reiia

import org.junit.Assert.assertEquals
import org.junit.Test

/** Chip pequeno titulo + seta: ano/nota saem da tela, ficam no rotulo. */
class ReiTitleChipLabelTest {

    @Test
    fun labelSoTituloSemMeta() {
        assertEquals(
            "Abrir só os detalhes deste anime: Frieren",
            reiTitleChipLabel("Frieren", null, null),
        )
    }

    @Test
    fun labelComAnoENota() {
        assertEquals(
            "Abrir só os detalhes deste anime: Frieren, 2023 · 9.3",
            reiTitleChipLabel("Frieren", 2023, "9.3"),
        )
    }

    @Test
    fun labelNotaEmBrancoIgnorada() {
        assertEquals(
            "Abrir só os detalhes deste anime: Frieren, 2023",
            reiTitleChipLabel("Frieren", 2023, "  "),
        )
    }
}
