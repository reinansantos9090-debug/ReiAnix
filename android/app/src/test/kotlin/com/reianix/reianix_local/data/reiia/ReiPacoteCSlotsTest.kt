package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pacote C Frente A: slots antes do despachante (parser puro).
 * Frases das exportacoes + variantes da mesma familia.
 * Teste JVM manual (regra do AGENTS.md): nao dispara sozinho.
 */
class ReiPacoteCSlotsTest {

    private fun parse(q: String) = ReiPacoteCSlotsParser.parse(q)

    // ---- Negacao com escopo --------------------------------------

    @Test
    fun `nao gosto romance recomenda acao nao inverte`() {
        val s = parse(
            "não gosto de romance, recomenda 3 de ação no AniList",
        )
        assertEquals(ReiPacoteCIntent.RECOMMEND, s.intent)
        assertEquals(listOf("Action"), s.positiveGenres)
        assertEquals(listOf("Romance"), s.negativeGenres)
        assertEquals(3, s.quantity)
        assertEquals(ReiPacoteCSource.ANILIST, s.source)
    }

    @Test
    fun `negacao sem virgula fecha no verbo positivo`() {
        val s = parse("nao gosto de romance recomenda acao")
        assertEquals(listOf("Action"), s.positiveGenres)
        assertEquals(listOf("Romance"), s.negativeGenres)
    }

    @Test
    fun `sem romance nem drama nega os dois`() {
        val s = parse("recomenda 5 de comédia sem romance nem drama")
        assertEquals(listOf("Comedy"), s.positiveGenres)
        assertTrue("Romance" in s.negativeGenres)
        assertTrue("Drama" in s.negativeGenres)
        assertEquals(5, s.quantity)
    }

    @Test
    fun `romance sem drama mantem romance positivo`() {
        val (pos, neg) = ReiPacoteCSlotsParser.genrePolarity(
            "quero romance sem drama",
        )
        assertEquals(listOf("Romance"), pos)
        assertEquals(listOf("Drama"), neg)
    }

    @Test
    fun `odeio quando nao tem terror quer terror`() {
        val (pos, neg) = ReiPacoteCSlotsParser.genrePolarity(
            "odeio quando não tem terror, manda uns de terror",
        )
        assertTrue("Horror" in pos)
        assertTrue("Horror" !in neg)
    }

    @Test
    fun `dupla negacao nao nega o genero`() {
        val (pos, neg) = ReiPacoteCSlotsParser.genrePolarity(
            "não é que eu não goste de romance",
        )
        assertEquals(listOf("Romance"), pos)
        assertTrue(neg.isEmpty())
    }

    @Test
    fun `fonte negada biblioteca vira anilist`() {
        val s = parse(
            "recomenda 2 de ação fora da minha biblioteca",
        )
        assertEquals(ReiPacoteCSource.ANILIST, s.source)
        assertTrue(
            ReiPacoteCSource.LIBRARY in s.negatedSources,
        )
        assertEquals(2, s.quantity)
    }

    @Test
    fun `quantidade episodio nao e quantidade`() {
        assertNull(
            ReiPacoteCSlotsParser.quantityOf(
                "nota do episodio 6 de frieren",
            ),
        )
        assertEquals(
            8,
            ReiPacoteCSlotsParser.quantityOf(
                "recomenda 20 animes de acao",
            ),
        )
    }

    // ---- Personagem -> anime -------------------------------------

    @Test
    fun `gojo e kaneki sao slot de personagem`() {
        val gojo = parse("de que anime é o Gojo?")
        assertEquals(
            ReiPacoteCIntent.CHARACTER_ANIME, gojo.intent,
        )
        assertEquals("gojo", gojo.character)
        val kaneki = parse("qual anime é o Kaneki")
        assertEquals(
            ReiPacoteCIntent.CHARACTER_ANIME, kaneki.intent,
        )
        assertEquals("kaneki", kaneki.character)
        val inverso = parse("Kaneki é personagem de qual anime?")
        assertEquals("kaneki", inverso.character)
    }

    @Test
    fun `protagonista de titulo nao e personagem solto`() {
        val s = parse("quem é o protagonista de Frieren?")
        assertTrue(
            s.intent != ReiPacoteCIntent.CHARACTER_ANIME,
        )
    }

    @Test
    fun `ranking personagem nome exato e papel principal vencem`() {
        val ranked = ReiPacoteCSlotsParser.rankCharacterMedia(
            "gojo",
            listOf(
                ReiCharacterMediaCandidate(
                    "Satoru Gojo", mediaTitle = "Jujutsu Kaisen 0",
                    aniListId = 2, role = "SUPPORTING",
                    popularity = 900_000,
                ),
                ReiCharacterMediaCandidate(
                    "Satoru Gojo", mediaTitle = "Jujutsu Kaisen",
                    aniListId = 1, role = "MAIN",
                    popularity = 500_000,
                ),
                ReiCharacterMediaCandidate(
                    "Outro Gojo", mediaTitle = "Adulto",
                    aniListId = 3, role = "MAIN",
                    popularity = 999_999, isAdult = true,
                ),
            ),
        )
        assertEquals(listOf(1, 2), ranked.map { it.aniListId })
    }

    // ---- Descricao -> titulo -------------------------------------

    @Test
    fun `slime e farmacia resolvem pelo dicionario`() {
        val slime = parse("aquele anime do slime, qual o nome?")
        assertEquals(
            ReiPacoteCIntent.DESCRIPTION_ID, slime.intent,
        )
        assertEquals(
            "That Time I Got Reincarnated as a Slime",
            slime.descriptionTitle,
        )
        val farmacia = parse("qual é o anime da farmácia?")
        assertEquals(
            "The Apothecary Diaries", farmacia.descriptionTitle,
        )
        val apotecaria = parse(
            "esqueci o nome daquele anime da apotecária do palácio",
        )
        assertEquals(
            "The Apothecary Diaries",
            apotecaria.descriptionTitle,
        )
    }

    @Test
    fun `descricao com par de tokens resolve e generico nao chuta`() {
        assertEquals(
            "One Piece",
            ReiPacoteCSlotsParser.descriptionTitle(
                "anime do pirata de borracha",
            )?.first,
        )
        assertNull(
            ReiPacoteCSlotsParser.descriptionTitle(
                "anime do pirata",
            ),
        )
    }

    // ---- Pilha de entidades / o outro ----------------------------

    @Test
    fun `o outro troca e de novo alterna de volta`() {
        val stack = ReiEntityStack.fromTitles(
            focusTitle = "Frieren",
            previousFocusTitles = listOf("Vinland Saga"),
        )
        assertEquals("Frieren", stack.current?.title)
        val (swapped, ref) = stack.other()!!
        assertEquals("Vinland Saga", ref.title)
        assertEquals("Vinland Saga", swapped.current?.title)
        val (back, ref2) = swapped.other()!!
        assertEquals("Frieren", ref2.title)
        assertEquals("Frieren", back.current?.title)
    }

    @Test
    fun `o outro sem segundo nao inventa`() {
        val stack = ReiEntityStack.fromTitles("Frieren", emptyList())
        assertNull(stack.other())
        val s = parse("e o outro?")
        assertEquals(
            ReiPacoteCIntent.OTHER_REFERENCE, s.intent,
        )
        assertTrue(s.otherReference)
    }

    @Test
    fun `push dedup e teto da pilha`() {
        var stack = ReiEntityStack()
        for (i in 1..12) {
            stack = stack.push(ReiEntityRef("Anime $i"))
        }
        assertEquals(ReiEntityStack.MAX, stack.items.size)
        stack = stack.push(ReiEntityRef("Anime 12"))
        assertEquals(
            1, stack.items.count { it.title == "Anime 12" },
        )
        assertEquals("Anime 12", stack.current?.title)
    }

    // ---- Slots gerais --------------------------------------------

    @Test
    fun `nota com titulo e fonte comunidade`() {
        val s = parse("qual a nota de Frieren na comunidade?")
        assertEquals(ReiPacoteCIntent.RATING, s.intent)
        assertEquals(ReiPacoteCSource.COMMUNITY, s.source)
    }

    @Test
    fun `titulo entre aspas vence entidade`() {
        val s = parse("qual a nota de \"Lord of Mysteries\"?")
        assertEquals("lord of mysteries", s.entity)
    }
}
