package com.reianix.reianix_local.ui.reiia

import com.reianix.reianix_local.data.reiia.ReiLinkBox
import com.reianix.reianix_local.data.reiia.ReiLinkKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frente 5: chip pequeno titulo + seta, abre so o pedido, pt-BR sem
 * ingles cru no titulo visivel nem no rotulo. Funcoes puras do chip;
 * o destino do toque (tela de item unico) e da frente do topico.
 */
class ReiChipPtTest {

    private fun box(
        title: String,
        kind: ReiLinkKind = ReiLinkKind.THREAD,
        subtitle: String? = null,
    ) = ReiLinkBox(
        title = title,
        subtitle = subtitle,
        url = "https://anilist.co/forum/thread/1",
        kind = kind,
        itemId = 1,
    )

    @Test
    fun episodeDiscussionViraPt() {
        assertEquals(
            "Discussão do episódio 11",
            reiChipTitlePt(box("Episode 11 Discussion")),
        )
        assertEquals(
            "Discussão do episódio 6",
            reiChipTitlePt(box("Episode 6 Discussion (em inglês)")),
        )
        assertEquals("Episódio 3", reiChipTitlePt(box("Episode 3")))
    }

    @Test
    fun tituloInglesDeTerceiroNaoVaiCru() {
        val title = reiChipTitlePt(
            box("What are your thoughts about the ending of this season?"),
        )
        assertEquals("Tópico da comunidade do AniList", title)
        assertFalse(title.contains("thoughts"))
        assertFalse(title.contains("(em inglês)"))
    }

    @Test
    fun tituloComRotuloEmInglesViraGenericoPt() {
        assertEquals(
            "Review da comunidade do AniList",
            reiChipTitlePt(
                box("A beautiful journey (em inglês)", ReiLinkKind.REVIEW),
            ),
        )
    }

    @Test
    fun tituloPtENomeProprioFicam() {
        assertEquals(
            "O que acharam do episódio final?",
            reiChipTitlePt(box("O que acharam do episódio final?")),
        )
        assertEquals(
            "Frieren",
            reiChipTitlePt(box("Frieren", ReiLinkKind.ACTIVITY)),
        )
        assertEquals(
            "Sousou no Frieren",
            reiChipTitlePt(box("Sousou no Frieren")),
        )
    }

    @Test
    fun tituloEmBrancoViraGenericoPt() {
        assertEquals(
            "Atividade da comunidade do AniList",
            reiChipTitlePt(box("  ", ReiLinkKind.ACTIVITY)),
        )
    }

    @Test
    fun rotuloPrometeSoOItemPedido() {
        assertEquals(
            "Abrir só este tópico aqui no ReiAnix: " +
                "Discussão do episódio 11",
            reiLinkBoxLabel(box("Episode 11 Discussion"), internal = true),
        )
        assertTrue(
            reiLinkBoxLabel(
                box("Review boa demais", ReiLinkKind.REVIEW),
                internal = true,
            ).startsWith("Abrir só esta review aqui no ReiAnix:"),
        )
        assertTrue(
            reiLinkBoxLabel(
                box("Atividade recente", ReiLinkKind.ACTIVITY),
                internal = true,
            ).startsWith("Abrir só esta atividade aqui no ReiAnix:"),
        )
    }

    @Test
    fun rotuloExternalNaoPrometeTelaInterna() {
        val label = reiLinkBoxLabel(
            box("Frieren", ReiLinkKind.EXTERNAL),
            internal = false,
        )
        assertEquals("Abrir no AniList: Frieren", label)
        assertFalse(label.contains("ReiAnix"))
    }

    @Test
    fun subtituloInglesSaiDoRotuloPtFica() {
        val en = reiLinkBoxLabel(
            box(
                "Discussão do episódio 11",
                subtitle = "the best episode of the season",
            ),
            internal = true,
        )
        assertFalse(en.contains("best episode"))
        val pt = reiLinkBoxLabel(
            box("Discussão do episódio 11", subtitle = "12 respostas"),
            internal = true,
        )
        assertTrue(pt.endsWith(", 12 respostas"))
    }
}
