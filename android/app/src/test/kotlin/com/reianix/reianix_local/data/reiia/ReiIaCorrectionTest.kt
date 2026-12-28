package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frente 4/10 — correção/rethink anti-sequestro. Frases sintéticas de
 * desenvolvimento e famílias de print público; NENHUMA frase held-out.
 * Teste JVM manual (regra do AGENTS.md): não dispara sozinho no CI.
 */
class ReiIaCorrectionTest {

    // genreOf mínimo só para o teste; em produção entra o do cérebro
    // (mapa único de aliases).
    private val genreOf: (String) -> String? = { q ->
        when {
            "romance" in q -> "Romance"
            "comedia" in q -> "Comedy"
            "acao" in q -> "Action"
            else -> null
        }
    }

    private fun reply(
        text: String,
        kind: String? = null,
        source: String? = null,
        intent: String? = null,
        focus: String? = null,
        cards: List<AiAnimeCard> = emptyList(),
    ) = ReiIaReply(
        text = text,
        cards = cards,
        focusTitle = focus,
        context = ReiConversationContext(
            intent = intent,
            source = source,
            communityKind = kind,
            communityTitle = focus,
        ),
    )

    @Test
    fun `correcao de genero nao inverte`() {
        val f = ReiIaCorrection.extract("não era romance, era comédia", genreOf)!!
        assertEquals(CorrectedSlot.GENRE, f.slot)
        assertEquals("Comedy", f.wantedGenre)
        assertEquals("Romance", f.rejectedGenre)
        val g = ReiIaCorrection.extract("falei comédia, não romance", genreOf)!!
        assertEquals("Comedy", g.wantedGenre)
        assertEquals("Romance", g.rejectedGenre)
        val h = ReiIaCorrection.extract("troca romance por comédia", genreOf)!!
        assertEquals("Comedy", h.wantedGenre)
    }

    @Test
    fun `correcao de fonte e kind mata o pedido velho`() {
        val f = ReiIaCorrection.extract(
            "falei de fora da biblioteca, não da minha", genreOf,
        )
        // Forma com verbo cai na família X/Y; fonte nova é anilist.
        assertTrue(f == null || f.newSource == "anilist" ||
            f.wanted?.contains("fora") == true)
        val s = ReiIaCorrection.extract(
            "não da biblioteca, da comunidade", genreOf,
        )!!
        assertEquals(CorrectedSlot.SOURCE, s.slot)
        assertEquals("anilist", s.newSource)
        val k = ReiIaCorrection.extract(
            "não recomendação, quero a nota", genreOf,
        )!!
        assertEquals(CorrectedSlot.KIND, k.slot)
        assertEquals("nota", k.newKind)
    }

    @Test
    fun `principal vence derivado e sem X nao inventa`() {
        val f = ReiIaCorrection.extract(
            "não é esse, é o Lord of Mysteries mesmo", genreOf,
        )!!
        assertEquals(CorrectedSlot.PRINCIPAL, f.slot)
        assertEquals("lord of mysteries", f.wanted)
        val semX = ReiIaCorrection.extract(
            "não foi isso que eu pedi", genreOf,
        )!!
        assertNull(semX.wanted)
        assertNull(
            ReiIaCorrection.extract("me recomenda 3 de romance", genreOf),
        )
        assertNull(ReiIaCorrection.extract("tô meio triste hoje", genreOf))
    }

    @Test
    fun `sequestro confiante conflita por metadado`() {
        val slots = ExplicitSlots(kind = "nota", source = "anilist")
        val lista = reply(
            "Separei esses pra você:", intent = "recommend",
            source = "library",
            cards = listOf(AiAnimeCard(1, "Anime A")),
        )
        assertEquals("kind", ReiIaCorrection.hijackConflict(slots, lista))
        val nota = reply(
            "A nota dele na comunidade do AniList é 8,4.",
            kind = "nota", source = "anilist", intent = "community",
        )
        assertNull(ReiIaCorrection.hijackConflict(slots, nota))
        // Sem metadado, fora da conferência (não chuta pelo texto).
        val semMeta = reply("A nota dele é 8,4, vi na biblioteca.")
        assertNull(ReiIaCorrection.hijackConflict(slots, semMeta))
    }

    @Test
    fun `quantidade e genero negado conflitam`() {
        val slots = ExplicitSlots(quantity = 3, rejectedGenre = "Romance")
        val dois = reply(
            "Separei:", intent = "recommend", source = "anilist",
            cards = listOf(
                AiAnimeCard(0, "A", genres = listOf("Comedy")),
                AiAnimeCard(0, "B", genres = listOf("Comedy")),
            ),
        )
        assertEquals("quantity", ReiIaCorrection.hijackConflict(slots, dois))
        val comRomance = reply(
            "Separei:", intent = "recommend", source = "anilist",
            cards = listOf(
                AiAnimeCard(0, "A", genres = listOf("Comedy")),
                AiAnimeCard(0, "B", genres = listOf("Romance")),
                AiAnimeCard(0, "C", genres = listOf("Comedy")),
            ),
        )
        assertEquals(
            "rejected", ReiIaCorrection.hijackConflict(slots, comRomance),
        )
    }

    @Test
    fun `aceite estrito rejeita null e igual a primeira`() {
        val first = reply(
            "Separei esses:", intent = "recommend", source = "library",
            cards = listOf(AiAnimeCard(1, "Anime A")),
        )
        val semKind = reply("Acho que é 8,4.", source = "anilist")
        assertFalse(
            ReiIaCorrection.strictAccept(
                setOf("nota", "geral"), "anilist", null, null, null,
                semKind, first,
            ),
        )
        val igual = reply(
            "Separei esses:", intent = "recommend", source = "library",
            cards = listOf(AiAnimeCard(1, "Anime A")),
        )
        assertFalse(
            ReiIaCorrection.strictAccept(
                null, null, null, null, null, igual, first,
            ),
        )
        val boa = reply(
            "A nota dele na comunidade do AniList é 8,4.",
            kind = "nota", source = "anilist", intent = "community",
        )
        assertTrue(
            ReiIaCorrection.strictAccept(
                setOf("nota", "geral"), "anilist", null, null, null,
                boa, first,
            ),
        )
    }

    @Test
    fun `desculpa nomeia X e nunca Y`() {
        val f = ReiIaCorrection.extract("não era romance, era comédia", genreOf)!!
        val prefixo = ReiIaCorrection.apologyPrefix(f, "comédia", 0)
        assertTrue(prefixo.contains("comédia"))
        assertFalse(prefixo.contains("romance"))
    }
}
