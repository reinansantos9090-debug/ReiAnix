package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frente2-topico: tocar na caixinha abre so o item pedido (sem abas
 * mostrando tudo); o completo so com pedido explicito. Puro JVM.
 */
class ReiCommunityScopeTest {

    @Test
    fun topicoAbreSoOTopico() {
        assertEquals(
            listOf(ReiCommunitySection.TOPICO),
            ReiCommunityScope.visibleSections(
                ReiLinkKind.THREAD,
                completeRequested = false,
                hasMedia = true,
            ),
        )
        assertFalse(
            ReiCommunityScope.shouldFetchReviews(
                ReiLinkKind.THREAD, completeRequested = false, hasMedia = true,
            ),
        )
        assertFalse(
            ReiCommunityScope.shouldFetchThreads(
                ReiLinkKind.THREAD, completeRequested = false, hasMedia = true,
            ),
        )
    }

    @Test
    fun reviewAbreSoAReview() {
        assertEquals(
            listOf(ReiCommunitySection.REVIEW),
            ReiCommunityScope.visibleSections(
                ReiLinkKind.REVIEW,
                completeRequested = false,
                hasMedia = true,
            ),
        )
        assertFalse(
            ReiCommunityScope.shouldFetchReviews(
                ReiLinkKind.REVIEW, completeRequested = false, hasMedia = true,
            ),
        )
        assertFalse(
            ReiCommunityScope.shouldFetchThreads(
                ReiLinkKind.REVIEW, completeRequested = false, hasMedia = true,
            ),
        )
    }

    @Test
    fun completoSoComPedidoExplicito() {
        assertEquals(
            listOf(
                ReiCommunitySection.TOPICO,
                ReiCommunitySection.RESUMO,
                ReiCommunitySection.REVIEWS,
                ReiCommunitySection.FORUM,
            ),
            ReiCommunityScope.visibleSections(
                ReiLinkKind.THREAD,
                completeRequested = true,
                hasMedia = true,
            ),
        )
        assertTrue(
            ReiCommunityScope.shouldFetchReviews(
                ReiLinkKind.THREAD, completeRequested = true, hasMedia = true,
            ),
        )
        assertTrue(
            ReiCommunityScope.shouldFetchThreads(
                ReiLinkKind.REVIEW, completeRequested = true, hasMedia = true,
            ),
        )
        // Sem anime ligado nao ha "tudo" honesto: nem expande, nem busca.
        assertEquals(
            listOf(ReiCommunitySection.REVIEW),
            ReiCommunityScope.visibleSections(
                ReiLinkKind.REVIEW,
                completeRequested = true,
                hasMedia = false,
            ),
        )
        assertFalse(
            ReiCommunityScope.canRequestComplete(
                ReiLinkKind.REVIEW, hasMedia = false,
            ),
        )
        assertFalse(
            ReiCommunityScope.shouldFetchReviews(
                ReiLinkKind.REVIEW, completeRequested = true, hasMedia = false,
            ),
        )
    }

    @Test
    fun listaExplicitaMostraSoAquelaLista() {
        assertEquals(
            listOf(ReiCommunitySection.FORUM),
            ReiCommunityScope.visibleSections(
                ReiLinkKind.FORUM,
                completeRequested = true,
                hasMedia = true,
            ),
        )
        assertEquals(
            listOf(ReiCommunitySection.REVIEWS),
            ReiCommunityScope.visibleSections(
                ReiLinkKind.REVIEWS,
                completeRequested = true,
                hasMedia = true,
            ),
        )
        assertTrue(
            ReiCommunityScope.shouldFetchThreads(
                ReiLinkKind.FORUM, completeRequested = false, hasMedia = true,
            ),
        )
        assertFalse(
            ReiCommunityScope.shouldFetchReviews(
                ReiLinkKind.FORUM, completeRequested = true, hasMedia = true,
            ),
        )
        assertEquals(
            emptyList<ReiCommunitySection>(),
            ReiCommunityScope.visibleSections(
                ReiLinkKind.EXTERNAL,
                completeRequested = true,
                hasMedia = true,
            ),
        )
    }
}
