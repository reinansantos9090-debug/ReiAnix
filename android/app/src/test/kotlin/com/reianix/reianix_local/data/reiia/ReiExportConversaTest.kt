package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertTrue
import org.junit.Test

class ReiExportConversaTest {

    @Test
    fun exportaPerguntasRespostasCardsECaixinhas() {
        val messages = listOf(
            ReiIaMessage(
                id = "1",
                fromUser = true,
                text = "Oshi no Ko é bom mesmo?",
                createdAtMs = 1_700_000_000_000,
            ),
            ReiIaMessage(
                id = "2",
                fromUser = false,
                text = "Vale a pena sim.",
                sourceLabel = "AniList",
                cards = listOf(
                    AiAnimeCard(
                        animeId = 0,
                        title = "OSHI NO KO",
                        year = 2023,
                        genres = listOf("Drama"),
                        scoreLabel = "★ 8,4",
                        aniListId = 150672,
                        episodes = 11,
                        coverUrl = "https://s4.anilist.co/capa.jpg",
                    ),
                ),
                linkBoxes = listOf(
                    ReiLinkBox(
                        title = "O que o pessoal fala",
                        subtitle = "fórum",
                        url = "https://anilist.co/forum/thread/1",
                        kind = ReiLinkKind.THREAD,
                        mediaTitle = "OSHI NO KO",
                    ),
                ),
                chips = listOf("Ver reviews"),
                createdAtMs = 1_700_000_060_000,
            ),
        )
        val md = ReiExportConversa.markdown(messages, build = 10634, exportedAtMs = 1_700_000_120_000)
        assertTrue(md.contains("Build: 10634"))
        assertTrue(md.contains("Mensagens: 2"))
        assertTrue(md.contains("Você"))
        assertTrue(md.contains("Oshi no Ko é bom mesmo?"))
        assertTrue(md.contains("Rei"))
        assertTrue(md.contains("Vale a pena sim."))
        assertTrue(md.contains("OSHI NO KO"))
        assertTrue(md.contains("AniList 150672"))
        assertTrue(md.contains("Caixinhas:"))
        assertTrue(md.contains("Ver reviews"))
        val html = ReiExportConversa.html(messages, build = 10634, exportedAtMs = 1_700_000_120_000)
        assertTrue(html.contains("<html"))
        assertTrue(html.contains("OSHI NO KO"))
        assertTrue(html.contains("https://anilist.co/anime/150672"))
        assertTrue(html.contains("150x216"))
        assertTrue(html.contains("https://s4.anilist.co/capa.jpg"))
        assertTrue(html.contains("https://anilist.co/forum/thread/1"))
        assertTrue(ReiExportConversa.fileNameHtml(0).endsWith(".html"))
    }

    @Test
    fun conversaVaziaNaoQuebra() {
        val md = ReiExportConversa.markdown(emptyList(), build = 1, exportedAtMs = 0)
        assertTrue(md.contains("conversa vazia"))
        assertTrue(ReiExportConversa.fileName(0).startsWith("conversa-rei-"))
        assertTrue(ReiExportConversa.fileName(0).endsWith(".md"))
    }
}
