package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiKitsuPersonagensBrainTest {

    @Test
    fun personagemDeCardKitsuPodeSerConsultadoSemAniListId() =
        runBlocking {
            ReiParaphraseHybrid.init(
                RuntimeEnvironment.getApplication(),
            )
            val gateway =
                ReiIaBrainHarnessTest.FakeGateway().apply {
                    factualCards = listOf(
                        AiAnimeCard(
                            animeId = 0L,
                            title = "DARLING in the FRANXX",
                            year = 2018,
                            genres = listOf("Drama", "Mecha", "Romance"),
                            detail = "Fonte: Kitsu · 24 episódios · Série",
                            episodes = 24,
                        ),
                    )
                    personagens = listOf(
                        AiPersonagem(
                            "Hiro", "Principal", "Kitsu",
                        ),
                        AiPersonagem(
                            "Zero Two", "Principal", "Kitsu",
                        ),
                    )
                }
            val brain = ReiIaBrain(
                gateway,
                ReiIaKnowledge(
                    RuntimeEnvironment.getApplication(),
                ),
            )

            val resposta = brain.reply(
                "Quais são os personagens principais de DARLING in the FRANXX?",
                ReiIaPersonality.AMIGAVEL,
                ReiIaSession(),
                emptyList(),
                true,
            )

            assertTrue(
                "o Brain deve consultar o fallback sem id AniList: ${gateway.calls}",
                gateway.calls.contains("personagens:0"),
            )
            assertFalse(
                "o fallback Kitsu precisa permanecer permitido",
                gateway.calls.contains("personagensSemFallbackKitsu"),
            )
            assertTrue(resposta.text.contains("Hiro"))
            assertTrue(resposta.text.contains("Zero Two"))
            assertTrue(resposta.text.contains("Kitsu"))
        }
}
