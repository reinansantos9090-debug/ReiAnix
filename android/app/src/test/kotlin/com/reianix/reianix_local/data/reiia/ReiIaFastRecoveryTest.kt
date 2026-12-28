package com.reianix.reianix_local.data.reiia

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [35])
class ReiIaFastRecoveryTest {

    private fun knowledge() = ReiIaKnowledge(
        RuntimeEnvironment.getApplication(),
    )

    @Test
    fun kaguyaSamaLoveIsWarUsesTheFastTitleOpinionPath() = runBlocking {
        val gateway = ReiIaBrainHarnessTest.FakeGateway()
        val brain = ReiIaBrain(
            gateway,
            knowledge(),
            kiloAsk = { "Kaguya-sama é uma ótima comédia romântica." },
            kiloOnline = { true },
        )

        val reply = brain.reply(
            "Explique por que Kaguya-sama: Love is War é conhecido como comédia romântica.",
            ReiIaPersonality.AMIGAVEL,
            ReiIaSession(),
            emptyList(),
            true,
        )

        assertEquals(
            listOf("Kaguya-sama: Love is War"),
            reply.cards.map { it.title },
        )
        assertTrue(reply.cards.single().ehPlaceholderRei())
        assertTrue(
            "a resposta direta não deve esperar a pesquisa de card",
            gateway.calls.isEmpty(),
        )
    }

    @Test
    fun kaguyaEnglishTitleMatchesItsRomajiDuringCardEnrichment() {
        assertTrue(
            AiLibraryGateway.casamentoPlaceholder(
                "Kaguya-sama: Love is War",
                "Kaguya-sama wa Kokurasetai: Tensai-tachi no Renai Zunousen",
            ),
        )
    }

    @Test
    fun timedOutDirectCallGetsOneBoundedRecoveryAttempt() = runBlocking {
        val gateway = ReiIaBrainHarnessTest.FakeGateway().apply {
            buscarExtra = listOf(
                AiAnimeCard(
                    animeId = 0,
                    title = "Kaguya-sama: Love is War",
                    year = 2019,
                    genres = listOf("Comedy", "Romance"),
                    scoreLabel = "8.4",
                    aniListId = 99999,
                    episodes = 12,
                ),
            )
        }
        val budgets = mutableListOf<Long>()
        var attempts = 0
        val brain = ReiIaBrain(
            gateway,
            knowledge(),
            // Mantém a rota online ativa no harness; a chamada com
            // orçamento explícito abaixo é a que deve ser selecionada.
            kiloAsk = { "rota sem orçamento não deveria ser usada" },
            kiloAskComOrcamento = { _, budgetMs ->
                attempts++
                budgets += budgetMs
                if (attempts == 1) {
                    delay(5_000L)
                    null
                } else {
                    "Kaguya-sama: Love is War é uma ótima comédia romântica."
                }
            },
            kiloOnline = { true },
            // 3.2s cruza o antigo corte de 3s que bloqueava o retry.
            orcamentoDiretoMs = 3_200L,
        )

        val reply = brain.reply(
            "Kaguya-sama: Love is War é bom?",
            ReiIaPersonality.AMIGAVEL,
            ReiIaSession(),
            emptyList(),
            true,
        )

        assertEquals("deve haver uma chamada inicial e uma recuperação", 2, attempts)
        assertEquals(3_050L, budgets.first())
        assertTrue(
            "a recuperação deve receber somente o tempo que restou: $budgets",
            budgets.last() in 2_500L..15_000L,
        )
        assertTrue(reply.text, reply.text.contains("Kaguya-sama", ignoreCase = true))
        assertEquals(
            listOf("Kaguya-sama: Love is War"),
            reply.cards.map { it.title },
        )
    }
}
