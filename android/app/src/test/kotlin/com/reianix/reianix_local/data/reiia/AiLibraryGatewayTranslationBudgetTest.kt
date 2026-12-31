package com.reianix.reianix_local.data.reiia

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AiLibraryGatewayTranslationBudgetTest {
    @Test
    fun `slow community translations fall back without delaying the result list`() = runBlocking {
        val topics = (1..15).toList()
        val result = withTimeoutOrNull(2_000L) {
            mapCommunityWithTranslationBudget(
                values = topics,
                timeoutMs = 500L,
                translate = {
                    delay(10_000L)
                    "traduzido-$it"
                },
                fallback = { "original-$it" },
            )
        }

        assertNotNull("A lista de tópicos não pode esperar a tradução.", result)
        assertEquals(topics.map { "original-$it" }, result)
    }

    @Test
    fun `fast community translations are preserved`() = runBlocking {
        val result = mapCommunityWithTranslationBudget(
            values = listOf("Episode 1 Discussion", "Episode 2 Discussion"),
            timeoutMs = 500L,
            translate = { "Discussão $it" },
            fallback = { it },
        )

        assertEquals(
            listOf("Discussão Episode 1 Discussion", "Discussão Episode 2 Discussion"),
            result,
        )
    }

    @Test
    fun `parent cancellation is not converted into untranslated text`() = runBlocking {
        val result = withTimeoutOrNull(80L) {
            mapCommunityWithTranslationBudget(
                values = listOf("topic"),
                timeoutMs = 10_000L,
                translate = {
                    delay(10_000L)
                    "translated"
                },
                fallback = { "fallback-$it" },
            )
        }

        assertNull("O cancelamento do turno precisa continuar propagando.", result)
    }
}
