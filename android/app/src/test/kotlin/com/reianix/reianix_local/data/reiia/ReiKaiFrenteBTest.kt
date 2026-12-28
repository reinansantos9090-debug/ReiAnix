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

/**
 * Frente B (2026-12-25): frases EXATAS da Kai ids 1-15 em sequencia
 * (perguntas-rei-1000.jsonl), corrigindo SO os erros 3, 4, 5, 7, 12
 * e 14 do registro do treino no A15. Gateway falso deterministico
 * do harness; biblioteca com Naruto/Made in Abyss e AniList com
 * One Piece em lancamento (sem total fechado).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiKaiFrenteBTest {

    private fun gateway() = ReiIaBrainHarnessTest.FakeGateway().apply {
        local = listOf(
            AiAnimeCard(1, "Naruto", 2002, listOf("Action"), "8.0"),
            AiAnimeCard(2, "Made in Abyss", 2017,
                listOf("Adventure"), "8.7"),
        ) + (3..12).map {
            AiAnimeCard(it.toLong(), "Obra Local $it", 2020,
                listOf("Romance"), "8.$it")
        }
        factualCards = listOf(
            AiAnimeCard(0, "Naruto", 2002, listOf("Action"), "8.0",
                detail = "220 episódios", aniListId = 20,
                statusLabel = "FINISHED", episodes = 220),
            AiAnimeCard(0, "Naruto: Shippuuden", 2007,
                listOf("Action"), "8.3", detail = "500 episódios",
                aniListId = 1735, statusLabel = "FINISHED",
                episodes = 500),
            AiAnimeCard(0, "One Piece", 1999, listOf("Action"), "8.7",
                aniListId = 21, statusLabel = "RELEASING",
                episodes = null),
            AiAnimeCard(0, "Death Note", 2006,
                listOf("Psychological"), "8.5",
                detail = "37 episódios", aniListId = 1535,
                statusLabel = "FINISHED", episodes = 37),
            AiAnimeCard(0, "Made in Abyss", 2017,
                listOf("Adventure"), "8.7",
                detail = "13 episódios", aniListId = 97986,
                statusLabel = "FINISHED", episodes = 13),
        )
        threadTitle = "What did everyone think about Naruto?"
        threadTranslated = false
        reviewSummary = "A great shounen with amazing fights"
        reviewTranslated = false
    }

    private fun sequenciaKai1a15(): List<Pair<ReiIaReply, List<String>>> {
        val gw = gateway()
        val perguntas = listOf(
            "Me indica um anime de fantasia leve pra relaxar?",
            "Quantos episódios tem Naruto?",
            "Você conhece naruto shipuden? Quero salvar esse",
            "Onde eu parei em Naruto?",
            "O que a galera achou de Naruto?",
            "Qual a nota de Naruto?",
            "Não, eu quis dizer o outro",
            "Que horas são?",
            "Como adiciono um anime na lista?",
            "Me indica terror, mas sem terror",
            "Qual anime de seinen você recomenda pra hoje?",
            "Quantos episódios tem One Piece?",
            "Você conhece one pice? Quero salvar esse",
            "Eu já assisti Made in Abyss ou só coloquei na lista?",
            "Qual a nota média da comunidade pra Death Note?",
        )
        var session = ReiIaSession()
        var history = emptyList<ReiIaMessage>()
        return perguntas.mapIndexed { i, q ->
            gw.calls.clear()
            val r = runBlocking {
                ReiIaBrain(
                    gw,
                    ReiIaKnowledge(RuntimeEnvironment.getApplication()),
                ).reply(
                    q, ReiIaPersonality.AMIGAVEL,
                    session.copy(history = history), emptyList(), true,
                )
            }
            val calls = gw.calls.toList()
            val newFocusId = if (r.clearFocus) null
                else r.focusAnimeId ?: session.focusAnimeId
            val newFocusTitle = if (r.clearFocus) null
                else r.focusTitle ?: session.focusTitle
            session = ReiIaSession(
                focusAnimeId = newFocusId,
                focusTitle = newFocusTitle,
                pendingCandidates = r.pendingCandidates,
                context = (r.context
                    ?: session.context.copy(pendingSlot = null)).copy(
                    focusAnimeId = newFocusId,
                    focusTitle = newFocusTitle,
                    pendingCandidates = r.pendingCandidates,
                ),
            )
            history = history + ReiIaMessage("u${i + 1}", true, q) +
                ReiIaMessage("r${i + 1}", false, r.text, cards = r.cards)
            r to calls
        }
    }

    @Test
    fun `kai 3 4 5 7 12 14 na sequencia exata 1 a 15`() {
        val rs = sequenciaKai1a15()
        fun r(id: Int) = rs[id - 1].first
        fun calls(id: Int) = rs[id - 1].second

        // Kai3: typo resolvido, "conhece" nao vira titulo.
        assertTrue("kai3 calls=${calls(3)}",
            calls(3).any { it.contains("naruto shippuden") })
        assertFalse("kai3 texto=${r(3).text}",
            r(3).text.contains("conhece naruto", true))
        assertFalse("kai3 cards=${r(3).cards.map { it.title }}",
            r(3).cards.any { it.title.contains("conhece", true) })

        // Kai4: progresso do Naruto, nao lista de continuar nem ajuda.
        assertTrue("kai4 texto=${r(4).text}",
            r(4).text.contains("Naruto") &&
                r(4).text.contains("concluídos"))
        assertTrue("kai4 calls=${calls(4)}",
            calls(4).any { it.startsWith("detalhes:") })

        // Kai5: opiniao da comunidade em pt (reviews), sem forum.
        assertTrue("kai5 calls=${calls(5)}",
            calls(5).any { it.startsWith("reviews:") })
        assertFalse("kai5 calls=${calls(5)}",
            calls(5).any { it.startsWith("forum:") })
        assertFalse("kai5 texto=${r(5).text}",
            r(5).text.contains("great shounen", true) ||
                r(5).text.contains("em inglês", true))

        // Kai7: pergunta qual outro, chips sem "o outro" cru.
        assertTrue("kai7 texto=${r(7).text}",
            r(7).text.contains("qual outro", true))
        assertFalse("kai7 chips=${r(7).chips}",
            r(7).chips.any { it.contains("o outro", true) })
        assertFalse("kai7 calls=${calls(7)}",
            calls(7).any { it.contains("quis dizer") })

        // Kai12: em lancamento = sem total fechado, sem chute.
        assertTrue("kai12 texto=${r(12).text}",
            r(12).text.contains("ainda está lançando") &&
                r(12).text.contains("total fechado"))

        // Kai14: status na biblioteca (ja assistiu + proximo).
        assertTrue("kai14 texto=${r(14).text}",
            r(14).text.contains("já assistiu Made in Abyss", true))
        assertTrue("kai14 calls=${calls(14)}",
            calls(14).any { it.startsWith("detalhes:") })

        println("HARNESS kai-frenteB PASS")
    }
}
