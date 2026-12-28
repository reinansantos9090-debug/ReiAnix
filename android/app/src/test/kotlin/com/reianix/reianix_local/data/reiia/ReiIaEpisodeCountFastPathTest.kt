package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiIaEpisodeCountFastPathTest {

    @Test
    fun `numero confirmado no card responde naturalmente sem chamar Kilo`() =
        runBlocking {
            val gateway = ReiIaBrainHarnessTest.FakeGateway().apply {
                factualCards = listOf(
                    AiAnimeCard(
                        animeId = 0,
                        title = "DARLING in the FRANXX",
                        year = 2018,
                        genres = listOf("Drama", "Mecha", "Romance"),
                        scoreLabel = "7.3",
                        detail = "24 episódios · Série · Fonte: Kitsu",
                        aniListId = null,
                        episodes = 24,
                    ),
                )
            }
            var chamadasKilo = 0
            val brain = ReiIaBrain(
                gateway = gateway,
                knowledge = ReiIaKnowledge(
                    RuntimeEnvironment.getApplication(),
                ),
                kiloAsk = {
                    chamadasKilo++
                    "Ainda não tenho esse total confirmado."
                },
                kiloOnline = { true },
            )

            val resposta = brain.reply(
                rawQuestion =
                    "Quantos episódios tem DARLING in the FRANXX?",
                personality = ReiIaPersonality.AMIGAVEL,
                session = ReiIaSession(),
                memories = emptyList(),
                memoryEnabled = true,
            )

            assertEquals(
                "Tem 24 episódios no total!",
                resposta.text,
            )
            assertEquals(0, chamadasKilo)
            assertEquals(1, resposta.cards.size)
            assertEquals(
                "DARLING in the FRANXX",
                resposta.cards.single().title,
            )
            assertEquals(24, resposta.cards.single().episodes)
            assertFalse(
                resposta.chips.any {
                    "quantos episódios" in it.lowercase()
                },
            )
        }

    @Test
    fun `sem total confirmado mantém resposta do Kilo`() =
        runBlocking {
            val gateway = ReiIaBrainHarnessTest.FakeGateway().apply {
                factualCards = listOf(
                    AiAnimeCard(
                        animeId = 0,
                        title = "DARLING in the FRANXX",
                        aniListId = null,
                    ),
                )
            }
            var chamadasKilo = 0
            val brain = ReiIaBrain(
                gateway = gateway,
                knowledge = ReiIaKnowledge(
                    RuntimeEnvironment.getApplication(),
                ),
                kiloAsk = {
                    chamadasKilo++
                    "Ainda não tenho esse total confirmado."
                },
                kiloOnline = { true },
            )

            val resposta = brain.reply(
                rawQuestion =
                    "Quantos episódios tem DARLING in the FRANXX?",
                personality = ReiIaPersonality.AMIGAVEL,
                session = ReiIaSession(),
                memories = emptyList(),
                memoryEnabled = true,
            )

            assertEquals(
                "Ainda não tenho esse total confirmado.",
                resposta.text,
            )
            assertEquals(1, chamadasKilo)
        }

    @Test
    fun `um episodio usa singular sem chamar o Kilo`() =
        runBlocking {
            val gateway = ReiIaBrainHarnessTest.FakeGateway().apply {
                factualCards = listOf(
                    AiAnimeCard(
                        animeId = 0,
                        title = "DARLING in the FRANXX",
                        aniListId = null,
                        detail = "Fonte: Kitsu · 1 episódio · Série",
                        episodes = 1,
                    ),
                )
            }
            var chamadasKilo = 0
            val brain = ReiIaBrain(
                gateway = gateway,
                knowledge = ReiIaKnowledge(
                    RuntimeEnvironment.getApplication(),
                ),
                kiloAsk = {
                    chamadasKilo++
                    "Ainda não tenho esse total confirmado."
                },
                kiloOnline = { true },
            )

            val resposta = brain.reply(
                rawQuestion =
                    "Quantos episódios tem DARLING in the FRANXX?",
                personality = ReiIaPersonality.AMIGAVEL,
                session = ReiIaSession(),
                memories = emptyList(),
                memoryEnabled = true,
            )

            assertEquals("Tem 1 episódio no total!", resposta.text)
            assertEquals(0, chamadasKilo)
        }
}
