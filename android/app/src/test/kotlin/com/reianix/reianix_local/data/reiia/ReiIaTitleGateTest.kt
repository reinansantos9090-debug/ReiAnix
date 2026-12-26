package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frente 02 — harness de treino (spec 02 §5). Frases novas + catalogo fake;
 * nenhuma frase do held-out 120/Ram [H] entra aqui. Teste JVM manual.
 * Destino: android/app/src/test/.../data/reiia/ReiIaTitleGateTest.kt
 */
class ReiIaTitleGateTest {

    private val aliases = mapOf(
        "mysteries" to "Mystery", "mystery" to "Mystery",
        "misterio" to "Mystery", "romance" to "Romance",
        "romances" to "Romance", "comedias" to "Comedy",
        "family" to "Slice of Life", "triste" to "Drama",
    )

    private fun gate(q: String, focus: String?) =
        ReiIaTitleGate.decide(
            ReiIaTitleGate.extract(q, genreAliases = aliases).firstOrNull(),
            listOf(focus),
        )

    // S1: titulo novo com typo vence contexto; mesmo titulo com typo nao troca.
    @Test fun `S1 titulo novo com typo mata contexto`() {
        val same = gate("e o cowboy bepop e bom? quantos eps tem", "Cowboy Bebop")
        assertEquals(ReiIaTitleGate.Action.KEEP_CONTEXT, same.action)

        val novo = gate("pera, e o stains gate, tem final fechado?", "Trigun Stampede")
        assertEquals(ReiIaTitleGate.Action.NEW_TITLE, novo.action)
        assertEquals("stains gate", novo.explicit!!.raw)
        assertTrue("Trigun Stampede" in novo.forbiddenTitles)
        assertTrue(novo.clearGenre && novo.clearCommunity && novo.clearSeed)
        // Fuzzy valida o residual contra candidato real, nao keyword.
        val pick = ReiIaTitleGate.pickCandidate(
            novo.explicit.raw, listOf("Steins;Gate", "Trigun Stampede"))
        assertEquals("Steins;Gate",
            (pick as ReiIaTitleGate.Pick.Accepted).title)

        val outro = gate("agora me fala do evangelhon", "Parasyte")
        assertEquals(ReiIaTitleGate.Action.NEW_TITLE, outro.action)
        assertTrue("Parasyte" in outro.forbiddenTitles)
    }

    // S2: nome proprio x palavra comum (familia Lord/Loid, par fake).
    @Test fun `S2 sintagma de nome vence palavra comum`() {
        val vocab = setOf("a", "o", "luta", "bem", "mica")
        val prot = ReiIaTitleGate.protectedTokenIndexes(
            "o riku tanaka luta bem", null, vocab)
        assertTrue(1 in prot && 2 in prot && 3 !in prot)
        assertEquals("Mika Tanaka", ReiIaTitleGate.pickEntity(
            "mika tanaka", listOf("Mika Tanaka", "Mica")))
        val corr = gate("nao e a mica, e a mika tanaka", "Obra Fake A")
        assertEquals(ReiIaTitleGate.Origin.CORRECTION, corr.explicit!!.origin)
        assertTrue(corr.explicit.raw.contains("mika"))
        assertTrue(corr.forbiddenTitles.isNotEmpty())
    }

    // S3: titulo colado x frase colada.
    @Test fun `S3 colado segmenta competitivo`() {
        val lexicon = listOf("Made in Abyss", "Koe no Katachi", "Erased")
        val intent = setOf("me", "indica", "um", "anime", "curtinho", "ai",
            "recomenda", "bom")
        val t = ReiIaTitleGate.segmentGlued("madeinabyss", lexicon, intent)
        assertEquals("Made in Abyss", (t as ReiIaTitleGate.Glued.Title).title)
        val frase = ReiIaTitleGate.segmentGlued(
            "meindicaumanimecurtinhoai", lexicon, intent)
        assertTrue(frase is ReiIaTitleGate.Glued.IntentPhrase)
        val novo = gate("e koenokatachi presta?", "Erased")
        assertEquals(ReiIaTitleGate.Action.NEW_TITLE, novo.action)
        assertTrue("Erased" in novo.forbiddenTitles)
    }

    // S4: genero-alias dentro de titulo nao sequestra; no slot certo vale.
    @Test fun `S4 genero so em slot de genero`() {
        val q = "me fala de mysteries of the deep"
        val explicit = ReiIaTitleGate.extract(q, genreAliases = aliases).first()
        assertEquals("mysteries of the deep", explicit.raw)
        assertNull(ReiIaTitleGate.genreSlot(q, aliases, explicit))

        val pedido = "me recomenda mysteries de fora da biblioteca"
        assertEquals("Mystery",
            ReiIaTitleGate.genreSlot(pedido, aliases)?.genre)

        assertNull(ReiIaTitleGate.genreSlot("to triste hoje", aliases))
        assertTrue(ReiIaTitleGate.extract("to triste hoje").isEmpty())
        assertTrue(!ReiIaTitleGate.genreGuessAllowed("triste"))
        assertTrue(ReiIaTitleGate.genreGuessAllowed("quero um romance"))
    }

    // S5/S6: correcao, pronome segue foco, seed nao vira foco, kind carrega.
    @Test fun `S5 S6 correcao seed e kind`() {
        val corr = gate("nao, quero saber de berserk", "Pluto")
        assertEquals("berserk", corr.explicit!!.raw)
        assertEquals(ReiIaTitleGate.Action.NEW_TITLE, corr.action)
        // Pronome/volta nao citam titulo novo: contexto resolve.
        assertTrue(ReiIaTitleGate.extract("volta pro outro, qual era a nota mesmo?")
            .isEmpty())
        assertTrue(ReiIaTitleGate.extract("e as reviews dele?").isEmpty())

        val seed = gate("me recomenda algo tipo berserk mas mais leve", null)
        assertEquals(ReiIaTitleGate.Action.SEED_ONLY, seed.action)
        assertEquals(listOf("berserk"), seed.forbiddenTitles)

        val kind = gate("e a nota de pluto?", "Berserk")
        assertEquals("nota", kind.explicit!!.kind)
        assertEquals("pluto", kind.explicit.raw)
        assertEquals(ReiIaTitleGate.Action.NEW_TITLE, kind.action)
    }

    // Fuzzy §3.2: ancora, margem, palavra pt comum, token curto.
    @Test fun `fuzzy ancora margem e controles`() {
        assertEquals("Cowboy Bebop", (ReiIaTitleGate.pickCandidate(
            "cowboy bepop", listOf("Cowboy Bebop", "Trigun")) as
            ReiIaTitleGate.Pick.Accepted).title)
        assertEquals("Chainsaw Man", (ReiIaTitleGate.pickCandidate(
            "chainsaw mam", listOf("Chainsaw Man")) as
            ReiIaTitleGate.Pick.Accepted).title)
        assertTrue(ReiIaTitleGate.pickCandidate(
            "nota", listOf("Cowboy Bebop")) is ReiIaTitleGate.Pick.None)
        assertTrue(ReiIaTitleGate.pickCandidate(
            "mob", listOf("Mob Psycho 100")) is ReiIaTitleGate.Pick.None)
        // Empate/perto = pergunta, nunca chute confiante.
        assertTrue(ReiIaTitleGate.pickCandidate(
            "dragon bal", listOf("Dragon Ball", "Dragon Balx"))
            is ReiIaTitleGate.Pick.Ambiguous)
    }

    // §3.4 + negativos §5.3.
    @Test fun `validacao pos busca e negativos`() {
        val v = ReiIaTitleGate.validateSearch("frirem", listOf(
            "Fire Force" to emptyList(), "Frieren" to listOf("Sousou no Frieren")))
        assertEquals("Frieren", (v as ReiIaTitleGate.Validation.Accepted).title)
        val inexistente = ReiIaTitleGate.validateSearch("xyzqwerty123", listOf(
            "Frieren" to emptyList()))
        assertTrue(inexistente is ReiIaTitleGate.Validation.NotFound)

        assertTrue(ReiIaTitleGate.extract("anotei aqui, depois vejo").isEmpty())
        assertTrue(ReiIaTitleGate.extract("jamais vou ver isso de novo").isEmpty())
        assertTrue(ReiIaTitleGate.extract("tenta de novo").isEmpty())
        assertEquals("Comedy", ReiIaTitleGate.genreSlot(
            "3 comedias de fora", aliases)?.genre)
    }

    // frente2 wiring: sequencia Oshi -> Lord -> Loid -> correcao ->
    // pessoal fala (pendentes05 §5), no nivel puro do portao.
    @Test fun `sequencia prints titulo novo mata contexto`() {
        // Turno 2: titulo na frente, sem coletivo = detalhe do novo.
        val t2 = gate(
            "lord of mysteries me oque fala a respeito dele",
            "OSHI NO KO",
        )
        assertEquals(ReiIaTitleGate.Action.NEW_TITLE, t2.action)
        assertEquals("lord of mysteries", t2.explicit!!.raw)
        assertFalse(t2.explicit.collective)
        assertTrue("OSHI NO KO" in t2.forbiddenTitles)
        assertTrue(t2.clearGenre && t2.clearCommunity && t2.clearSeed)

        // Turno 3: bare com typo e incerto no portao (quem resolve
        // p/ Lord e alias/fuzzy no wiring); nunca KEEP do velho.
        val t3 = gate("loid of mysteries", "OSHI NO KO")
        assertEquals(
            ReiIaTitleGate.Action.ASK_OR_VALIDATE, t3.action)
        assertTrue("OSHI NO KO" in t3.forbiddenTitles)

        // Turno 4: "falei X nao Y" — X novo, Y proibido.
        val t4 = gate(
            "falei lord of mysteries nao loid", "OSHI NO KO")
        assertEquals(
            ReiIaTitleGate.Origin.CORRECTION, t4.explicit!!.origin)
        assertEquals("lord of mysteries", t4.explicit.raw)
        assertEquals("loid", t4.explicit.forbidden)
        assertTrue(t4.forbiddenTitles.any { it.contains("loid") })

        // Turno 5: coletivo troca a fonte p/ comunidade; genero
        // "mysteries" dentro do span nao vira slot Mystery.
        val q5 = "lord of mysteries oque o pessoal fala a respeito"
        val t5 = gate(q5, "OSHI NO KO")
        assertEquals(ReiIaTitleGate.Action.NEW_TITLE, t5.action)
        assertEquals("lord of mysteries", t5.explicit!!.raw)
        assertTrue(t5.explicit.collective)
        assertNull(ReiIaTitleGate.genreSlot(
            q5, aliases, t5.explicit))

        // Turno 6: continuacao nao cita titulo novo.
        assertTrue(ReiIaTitleGate.extract(
            "resume esse topico").isEmpty())
        assertTrue(ReiIaTitleGate.extract(
            "e as reviews dele").isEmpty())

        // Derivado pedido continua no residual (nao e cortado).
        val esp = gate("lord of mysteries especiais", "OSHI NO KO")
        assertEquals(
            "lord of mysteries especiais", esp.explicit!!.raw)
    }
}
