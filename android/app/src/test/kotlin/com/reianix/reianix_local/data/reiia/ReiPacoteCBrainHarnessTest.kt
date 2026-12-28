package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Pacote C Frente A no Brain REAL (harness): frases das
 * exportacoes com o gate reiTest ligado x desligado. Gateway
 * falso deterministico do harness existente; personagem vem do
 * override abaixo, nunca inventado pelo cerebro.
 * Teste JVM manual (regra do AGENTS.md): nao dispara sozinho.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiPacoteCBrainHarnessTest {

    class PacoteCFakeGateway :
        ReiIaBrainHarnessTest.FakeGateway() {
        override suspend fun buscarAnimeDoPersonagem(
            name: String,
            limit: Int,
        ): AiResult<List<AiPersonagemAnime>> = run {
            calls += "personagemAnime:$name"
            val hit = when (name.lowercase()) {
                "gojo" -> AiPersonagemAnime(
                    "Satoru Gojo", "MAIN",
                    AiAnimeCard(
                        0, "Jujutsu Kaisen", aniListId = 101,
                    ),
                )
                "kaneki" -> AiPersonagemAnime(
                    "Ken Kaneki", "MAIN",
                    AiAnimeCard(
                        0, "Tokyo Ghoul", aniListId = 102,
                    ),
                )
                else -> null
            }
            if (hit == null) {
                AiResult.Empty("Não achei esse personagem.")
            } else {
                AiResult.Ok(listOf(hit))
            }
        }
    }

    private fun brain(
        gw: PacoteCFakeGateway,
        ligado: Boolean,
    ) = ReiIaBrain(
        gw,
        ReiIaKnowledge(RuntimeEnvironment.getApplication()),
        pacoteCEnabled = { ligado },
    )

    private fun ask(
        gw: PacoteCFakeGateway,
        q: String,
        session: ReiIaSession = ReiIaSession(),
        ligado: Boolean = true,
    ): ReiIaReply = runBlocking {
        brain(gw, ligado).reply(
            q, ReiIaPersonality.AMIGAVEL, session,
            emptyList(), true,
        )
    }

    @Test
    fun `nao gosto romance recomenda acao com avoid romance`() {
        val gw = PacoteCFakeGateway()
        val r = ask(
            gw,
            "não gosto de romance, recomenda 3 de ação " +
                "no AniList",
        )
        assertTrue(
            gw.calls.toString(),
            gw.calls.any { it == "generoAni:Action" },
        )
        assertTrue(
            gw.calls.toString(),
            gw.calls.any {
                it.startsWith("avoidAni:") &&
                    "Romance" in it
            },
        )
        assertTrue(
            gw.calls.toString(),
            gw.calls.any { it == "recomendarAniList:3" },
        )
        assertTrue(r.cards.isNotEmpty())
        println("HARNESS pacoteC negacao PASS")
    }

    @Test
    fun `gojo e kaneki resolvem personagem para anime`() {
        val gw = PacoteCFakeGateway()
        val gojo = ask(gw, "de que anime é o Gojo?")
        assertTrue(gojo.text, "Jujutsu Kaisen" in gojo.text)
        assertEquals(
            101, gojo.cards.firstOrNull()?.aniListId,
        )
        assertEquals("Jujutsu Kaisen", gojo.focusTitle)
        val kaneki = ask(gw, "qual anime é o Kaneki?")
        assertTrue(kaneki.text, "Tokyo Ghoul" in kaneki.text)
        assertEquals(
            102, kaneki.cards.firstOrNull()?.aniListId,
        )
        println("HARNESS pacoteC personagem PASS")
    }

    @Test
    fun `slime e farmacia resolvem descricao para titulo`() {
        val gw = PacoteCFakeGateway()
        val slime = ask(gw, "aquele anime do slime, qual o nome?")
        assertTrue(
            gw.calls.toString(),
            gw.calls.any {
                it.startsWith("buscarAniList:") &&
                    "Slime" in it
            },
        )
        assertTrue(slime.cards.isNotEmpty())
        val farmacia = ask(gw, "qual é o anime da farmácia?")
        assertTrue(
            gw.calls.toString(),
            gw.calls.any {
                it.startsWith("buscarAniList:") &&
                    "Apothecary" in it
            },
        )
        assertTrue(farmacia.cards.isNotEmpty())
        println("HARNESS pacoteC descricao PASS")
    }

    @Test
    fun `o outro resolve na pilha e troca o foco`() {
        val gw = PacoteCFakeGateway()
        val session = ReiIaSession(
            focusTitle = "Frieren",
            context = ReiConversationContext(
                focusTitle = "Frieren",
                previousFocusTitles = listOf("Vinland Saga"),
            ),
        )
        val r = ask(gw, "e o outro?", session)
        assertEquals("Vinland Saga", r.focusTitle)
        assertEquals(
            "Frieren",
            r.context?.previousFocusTitles?.firstOrNull(),
        )
        println("HARNESS pacoteC outro PASS")
    }

    @Test
    fun `o outro sem pilha clarifica sem inventar`() {
        val gw = PacoteCFakeGateway()
        val r = ask(gw, "e o outro?")
        assertTrue(r.text, "O outro de qual" in r.text)
        println("HARNESS pacoteC outro-vazio PASS")
    }

    @Test
    fun `desligado nao chama personagem nem rouba a rota`() {
        val gw = PacoteCFakeGateway()
        ask(gw, "de que anime é o Gojo?", ligado = false)
        assertTrue(
            gw.calls.toString(),
            gw.calls.none {
                it.startsWith("personagemAnime:")
            },
        )
        println("HARNESS pacoteC desligado PASS")
    }
}
