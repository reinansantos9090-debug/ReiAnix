package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pensar mais tempo (ordem do Reinan 2026-12-22 15:43): incerto pensa e
 * tenta de novo antes de perguntar; conversa simples nunca trava.
 * Teste JVM manual (regra do AGENTS.md): não dispara sozinho no CI.
 */
class ReiIaThinkingTest {

    private fun reply(
        text: String,
        slot: String? = null,
        cards: Int = 0,
        source: String? = null,
        candidates: Int = 0,
        rethought: Boolean = false,
    ) = ReiIaReply(
        text = text,
        sourceLabel = source,
        cards = List(cards) { AiAnimeCard(animeId = it.toLong(), title = "Anime $it") },
        pendingCandidates = List(candidates) {
            AiAnimeCard(animeId = it.toLong(), title = "Candidato $it")
        },
        context = ReiConversationContext(pendingSlot = slot),
        rethought = rethought,
    )

    @Test
    fun `conversa simples nao pensa longo nem tenta de novo`() {
        val oi = reply("Opa! Me fala um gênero ou um nome que eu já procuro pra você.")
        assertEquals(ReiReplyKind.DIRECT, ReiIaThinking.classify("oi", oi))
        assertFalse(ReiIaThinking.needsRethink("oi", oi))
        assertTrue(ReiIaThinking.floorMs("oi", oi, ReiReplyKind.DIRECT) <= 800)
        val bem = reply("Tô bem! Me conta: qual anime você tá a fim de ver?")
        assertEquals(ReiReplyKind.DIRECT, ReiIaThinking.classify("tudo bem?", bem))
    }

    @Test
    fun `sim direto sem internet nao e generico`() {
        val q = "voce consegue me responder mesmo sem Internet?"
        val r = reply(
            "Consigo sim! Eu respondo e recomendo da sua biblioteca mesmo " +
                "sem internet. Só a busca no AniList precisa de conexão.",
        )
        assertEquals(ReiReplyKind.DIRECT, ReiIaThinking.classify(q, r))
        assertFalse(ReiIaThinking.needsRethink(q, r))
    }

    @Test
    fun `pergunta de volta com slot pensa e tenta de novo`() {
        val q = "The Seven Knights of the Marronnier Kingdom como as " +
            "discussões no comunidade?"
        val r = reply(
            "De qual anime? Me fala o nome que eu vejo isso dele no AniList.",
            slot = "communityTitle",
        )
        assertEquals(ReiReplyKind.ASKS_BACK, ReiIaThinking.classify(q, r))
        assertTrue(ReiIaThinking.needsRethink(q, r))
        assertTrue(ReiIaThinking.floorMs(q, r, ReiReplyKind.ASKS_BACK) >= 5_200)
    }

    @Test
    fun `nao achei com convite a reformular tenta de novo`() {
        val r = reply(
            "Procurei “dragon ball berus” na sua biblioteca e no AniList e " +
                "não achei com esse nome. Me fala do seu jeito de novo, ou " +
                "um gênero, que eu continuo procurando.",
            slot = "titleOrGenre",
        )
        assertTrue(ReiIaThinking.needsRethink("dragon ball berus", r))
    }

    @Test
    fun `pausa do anilist nao tenta de novo na hora`() {
        val r = reply(
            "Não consegui pesquisar “naruto” agora: o AniList pediu uma " +
                "pausa. Fala “tenta de novo” que eu busco outra vez.",
            slot = "titleOrGenre",
        )
        assertEquals(ReiReplyKind.SEARCHED, ReiIaThinking.classify("naruto", r))
        assertFalse(ReiIaThinking.needsRethink("naruto", r))
    }

    @Test
    fun `busca com cards e esclarecimento com candidatos nao repetem`() {
        val busca = reply("Separei estes romances:", cards = 3, source = "Segundo o AniList")
        assertEquals(
            ReiReplyKind.SEARCHED,
            ReiIaThinking.classify("recomenda romance", busca),
        )
        val ambiguidade = reply("Achei mais de um parecido. Qual deles?", candidates = 3)
        assertEquals(
            ReiReplyKind.CLARIFY_REAL,
            ReiIaThinking.classify("qual deles e o melhor", ambiguidade),
        )
        assertFalse(ReiIaThinking.needsRethink("qual deles e o melhor", ambiguidade))
    }

    @Test
    fun `resolvido pensando mais tem piso maior que busca comum`() {
        val comum = reply("As reviews são boas.", source = "Segundo o AniList")
        val pensado = reply(
            "As reviews são boas.", source = "Segundo o AniList", rethought = true,
        )
        assertTrue(
            ReiIaThinking.floorMs("e as reviews?", pensado, ReiReplyKind.SEARCHED) >
                ReiIaThinking.floorMs("e as reviews?", comum, ReiReplyKind.SEARCHED),
        )
    }
}
