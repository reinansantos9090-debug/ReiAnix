package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frente 5/10 aba interna: inferencia de caixinha antiga, tetos,
 * builder de rota e resumo pt-BR — tudo puro JVM, sem rede/aparelho.
 * Held-out continua so medicao; isto e harness da frente.
 */
class ReiCommunityAbaTest {

    @Test
    fun historicoAntigoInfereKindEIdDaUrl() {
        val thread = ReiIaHistoryWindow.inferLinkIdentity(
            "https://anilist.co/forum/thread/123",
        )
        assertEquals(ReiLinkKind.THREAD, thread.first)
        assertEquals(123, thread.second)
        val activity = ReiIaHistoryWindow.inferLinkIdentity(
            "https://anilist.co/activity/456",
        )
        assertEquals(ReiLinkKind.ACTIVITY, activity.first)
        assertEquals(456, activity.second)
        val review = ReiIaHistoryWindow.inferLinkIdentity(
            "https://anilist.co/review/789",
        )
        assertEquals(ReiLinkKind.REVIEW, review.first)
        assertEquals(789, review.second)
    }

    @Test
    fun urlEstranhaNaoViraInterna() {
        for (url in listOf(
            "http://anilist.co/forum/thread/1",
            "https://example.com/forum/thread/1",
            "https://anilist.co/forum/thread/0",
            "https://anilist.co/anime/1",
            "",
        )) {
            val (kind, id) = ReiIaHistoryWindow.inferLinkIdentity(url)
            assertEquals(url, ReiLinkKind.EXTERNAL, kind)
            assertNull(url, id)
        }
    }

    @Test
    fun capNormalizaIdentidadeECapa() {
        val old = ReiLinkBox(
            title = "T".repeat(300),
            subtitle = "S".repeat(200),
            url = "https://anilist.co/forum/thread/42",
            mediaTitle = "M".repeat(300),
            coverUrl = "http://inseguro.example/c.jpg",
            scoreLabel = "★ 8,4 extra longo demais",
        )
        val capped = ReiIaHistoryWindow.capLinkBoxes(listOf(old)).single()
        assertEquals(ReiLinkKind.THREAD, capped.kind)
        assertEquals(42, capped.itemId)
        assertEquals(160, capped.title.length)
        assertEquals(80, capped.subtitle?.length)
        assertEquals(120, capped.mediaTitle?.length)
        assertNull(capped.coverUrl) // capa so HTTPS valida
        assertEquals(16, capped.scoreLabel?.length)
        assertTrue(ReiIaHistoryWindow.isInternal(capped))

        val https = capped.copy(
            coverUrl = "https://s4.anilist.co/file/c.jpg",
            mediaId = -3,
        )
        val recapped = ReiIaHistoryWindow.capLinkBoxes(listOf(https)).single()
        assertEquals("https://s4.anilist.co/file/c.jpg", recapped.coverUrl)
        assertNull(recapped.mediaId) // id <= 0 vira null
    }

    @Test
    fun rotaInternaCodificaENaoInventa() {
        val box = ReiLinkBox(
            title = "Discussão episódio 8 / final?",
            subtitle = "12 respostas · AniList",
            url = "https://anilist.co/forum/thread/42",
            kind = ReiLinkKind.THREAD,
            itemId = 42,
            mediaId = 7,
            mediaTitle = "Lord of Mysteries",
            coverUrl = "https://s4.anilist.co/file/c.jpg",
            scoreLabel = "★ 8,4",
        )
        val route = ReiLinkBoxRoute.build(box)
        assertTrue(route!!.startsWith("rei_community/THREAD/42?mediaId=7"))
        assertFalse(route.contains(" "))
        assertFalse(route.contains("episódio"))
        assertTrue(route.contains("%2F")) // '/' do titulo codificado
        assertTrue(route.contains("%3F")) // '?' do titulo codificado

        // Sem id / externo: nenhuma rota interna.
        assertNull(
            ReiLinkBoxRoute.build(
                box.copy(kind = ReiLinkKind.EXTERNAL, itemId = null),
            ),
        )
        assertNull(
            ReiLinkBoxRoute.build(box.copy(itemId = 0)),
        )
        // Caixinha antiga (so t/s/u) abre interna pela inferencia.
        val legacy = ReiLinkBox(
            "Topico",
            null,
            "https://anilist.co/review/9",
        )
        assertTrue(
            ReiLinkBoxRoute.build(legacy)!!
                .startsWith("rei_community/REVIEW/9"),
        )
    }

    @Test
    fun resumoPtBrSemInventarNumero() {
        val semDado = ReiCommunitySummary.lines(
            mediaTitle = "Lord of Mysteries",
            averageScore = null,
            reviewCount = null,
            threadCount = null,
            topReview = null,
            topThread = null,
            activityLine = null,
        )
        assertEquals(1, semDado.size)
        assertTrue(semDado.single().contains("não vou inventar"))
        assertFalse(semDado.single().contains("★"))

        val comDado = ReiCommunitySummary.lines(
            mediaTitle = "Lord of Mysteries",
            averageScore = 84,
            reviewCount = 8,
            threadCount = 3,
            topReview = AiCommunityReview(
                summary = "Great mystery",
                score = 90,
                userName = "ana",
                translated = false,
                id = 5,
            ),
            topThread = AiCommunityThread(
                id = 6,
                title = "Episode 8 discussion",
                replyCount = 12,
                userName = "bob",
                translated = false,
            ),
            activityLine = null,
        )
        assertTrue(comDado.first().contains("★ 8,4"))
        assertTrue(comDado.any { it.contains("8 das reviews") })
        // frente3 pt-BR: ingles nao traduzido nunca sai
        // cru nem rotulado — resumo/generico em portugues.
        assertTrue(comDado.none { it.contains("(em inglês)") })
        assertTrue(comDado.none { it.contains("Great mystery") })
        assertTrue(
            comDado.none { it.contains("Episode 8 discussion") },
        )
        assertTrue(
            comDado.any { it.contains("Resumindo em português") },
        )
        assertTrue(
            comDado.any { it.contains("não colei cru") },
        )
        assertEquals("9,0", ReiCommunitySummary.scoreLabel(90))
        assertNull(ReiCommunitySummary.scoreLabel(0))
        assertNull(ReiCommunitySummary.scoreLabel(101))
    }
}
