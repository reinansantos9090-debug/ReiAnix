package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Inteligência máxima do Rei: entender mesmo com letra errada.
 * Casos do print do Reinan (2026-12-22) e anti-sequestro.
 * Teste JVM manual (regra do AGENTS.md): não dispara sozinho no CI.
 */
class ReiIaFuzzyTest {

    @Test
    fun `titulo solto com typo vira busca corrigida`() {
        assertEquals("dragon ball beerus", ReiIaFuzzy.bareTitleTerm("dragon ball berus"))
        assertEquals(
            "dragon ball super beerus",
            ReiIaFuzzy.bareTitleTerm("pragon ball super beerus"),
        )
        assertEquals(
            "dragon ball super beerus",
            ReiIaFuzzy.bareTitleTerm("dragon ball super beerus"),
        )
    }

    @Test
    fun `intencao com typo nao vira titulo solto`() {
        assertNull(ReiIaFuzzy.bareTitleTerm("reviu dragon ball"))
        assertNull(ReiIaFuzzy.bareTitleTerm("romance"))
        assertNull(ReiIaFuzzy.bareTitleTerm("mais"))
    }

    @Test
    fun `typo de intencao e corrigido sem tocar no titulo`() {
        assertEquals(
            "qual a nota de death note",
            ReiIaFuzzy.correctIntentTokens("qual a notta de death note").corrected,
        )
        assertEquals(
            "me recomenda um romance no anilist",
            ReiIaFuzzy.correctIntentTokens("me recomeda um romance no anilis").corrected,
        )
        assertEquals(
            "o que falam no forum de one piece",
            ReiIaFuzzy.correctIntentTokens("o que falam no forun de one piece").corrected,
        )
        // Print 2026-12-23: titulo novo com typo
        // ("death notta presta") e titulo, nao
        // intencao nota; sem par conhecido, o typo
        // invertido segue nota ("frieren notta").
        assertEquals(
            "death note presta e quantos episodios " +
                "ele tem e quem fez",
            ReiIaFuzzy.correctIntentTokens(
                "death notta presta e quantos " +
                    "episodios ele tem e quem fez",
            ).corrected,
        )
        assertEquals(
            "frieren nota",
            ReiIaFuzzy.correctIntentTokens(
                "frieren notta").corrected,
        )
    }

    @Test
    fun `frase normal nao e sequestrada`() {
        assertEquals(false, ReiIaFuzzy.correctIntentTokens("de que forma eu vejo").changed)
        assertEquals("naruto", ReiIaFuzzy.correctKnownTitle("naruto").corrected)
    }

    @Test
    fun `escada de variantes desce do fiel ao largo`() {
        assertEquals(
            listOf("dragon ball beerus", "dragon ball berus", "dragon ball"),
            ReiIaFuzzy.searchTermVariants("dragon ball berus"),
        )
    }

    @Test
    fun `transposicao custa uma edicao`() {
        assertEquals(1, ReiIaFuzzy.damerauLevenshtein("anilits", "anilist"))
    }

    @Test
    fun `score de titulo parecido fica na faixa honesta`() {
        val score = ReiIaFuzzy.titleScore("dragon ball super beerus", "dragon ball super")
        assertTrue("score=$score", score in 0.60..0.90)
    }

    @Test
    fun `comunidade exata nao vira titulo solto`() {
        // Equipe nova 2026-12-22: palavra de comunidade correta tem que
        // chegar ao despachante de comunidade, nunca virar busca do termo.
        assertNull(ReiIaFuzzy.bareTitleTerm("discussao de naruto"))
        assertNull(ReiIaFuzzy.bareTitleTerm("resenha de naruto"))
        assertNull(ReiIaFuzzy.bareTitleTerm("topicos de naruto"))
        assertNull(ReiIaFuzzy.bareTitleTerm("comentarios de naruto"))
        assertNull(ReiIaFuzzy.bareTitleTerm("avaliacao de naruto"))
    }

    @Test
    fun `truncamento nao sequestra palavra real`() {
        assertEquals(
            "nota de naruto por favor",
            ReiIaFuzzy.correctIntentTokens("nota de naruto por favor").corrected,
        )
        assertEquals(
            "comenta la para mim no anilist",
            ReiIaFuzzy.correctIntentTokens("comenta la para mim no anilist").corrected,
        )
        assertEquals(
            "me conta a historia de naruto",
            ReiIaFuzzy.correctIntentTokens("me conta a historia de naruto").corrected,
        )
    }

    @Test
    fun `biblioteca fuzzy transposicao e colado`() {
        // Auditoria 2026-12-25: motor da biblioteca dava 0
        // nesses dois; limiar de candidato e 45.
        assertTrue(AiLibraryGateway.titleScore("nrauto", "naruto") >= 45)
        assertTrue(
            AiLibraryGateway.titleScore("dragonball", "dragon ball") >= 45,
        )
        assertTrue(AiLibraryGateway.titleScore("naruto", "boruto") < 45)
    }

    @Test
    fun `palavra colada conhecida tenta separado`() {
        assertTrue("dragon ball" in ReiIaFuzzy.searchTermVariants("dragonball"))
        assertTrue("death note" in ReiIaFuzzy.searchTermVariants("deathnote"))
    }

    @Test
    fun `normalizacao entende o jeito do usuario`() {
        assertEquals(
            "the seven knights of the marronnier kingdom como as discussoes no comunidade",
            ReiIaBrain.normalizeInformal(
                "The Seven Knights of the Marronnier Kingdom como as discussões no comunidade?",
            ),
        )
        assertEquals(
            "sinco romances de fora da biblioteca".replace("sinco", "cinco"),
            ReiIaBrain.normalizeInformal("sinco romances de fora da biblioteca"),
        )
        assertEquals(
            "voce consegue me responder mesmo sem internet",
            ReiIaBrain.normalizeInformal("voce consegue me responder mesmo sem Internet?"),
        )
    }

    @Test
    fun `comando de repeticao nunca vira titulo solto`() {
        // Print 2026-12-22 15:38: Rei mandou falar "tenta de novo" e
        // depois pesquisou a frase como anime no AniList.
        assertNull(ReiIaFuzzy.bareTitleTerm("tenta de novo"))
        assertNull(ReiIaFuzzy.bareTitleTerm("tenta denovo"))
        assertNull(ReiIaFuzzy.bareTitleTerm("de novo"))
        assertNull(ReiIaFuzzy.bareTitleTerm("denovo"))
        assertNull(ReiIaFuzzy.bareTitleTerm("novamente"))
        assertNull(ReiIaFuzzy.bareTitleTerm("outra vez"))
        assertNull(ReiIaFuzzy.bareTitleTerm("repete"))
        assertNull(ReiIaFuzzy.bareTitleTerm("tenta novamente"))
        assertNull(ReiIaFuzzy.bareTitleTerm("tenta outra vez"))
    }
    @Test
    fun `intencao informal e titulo com typo nao se sequestram`() {
        assertEquals("death note", ReiIaFuzzy.bareTitleTerm("death notta"))
        assertNull(ReiIaFuzzy.bareTitleTerm("slice of life"))
        assertNull(ReiIaFuzzy.bareTitleTerm("isekai"))
        assertNull(ReiIaFuzzy.bareTitleTerm("minhas conquitas"))
        assertNull(ReiIaFuzzy.bareTitleTerm("resumo de naruto"))
        assertEquals(
            "qual a nota de naruto",
            ReiIaFuzzy.correctIntentTokens("qual a mota de naruto").corrected,
        )
        assertEquals(
            "qual o feed de naruto",
            ReiIaFuzzy.correctIntentTokens("qual o fed de naruto").corrected,
        )
        assertEquals(
            "me indica um romance",
            ReiIaFuzzy.correctIntentTokens("me indique um romance").corrected,
        )
        assertEquals("to love ru", ReiIaBrain.normalizeInformal("to love ru"))
        assertEquals("nao quero romance", ReiIaBrain.normalizeInformal("naoo quero romance"))
        assertEquals("quatro romances", ReiIaBrain.normalizeInformal("quato romances"))
    }

    @Test
    fun `span protegido nao reescreve titulo e fora corrige`() {
        // frente2: indice protegido (span citado) fica; typo de
        // intencao fora do span continua corrigindo.
        assertEquals(
            "qual a nota de loid of mysteries",
            ReiIaFuzzy.correctIntentTokens(
                "qual a notta de loid of mysteries",
                protectedIndexes = setOf(4, 5, 6),
            ).corrected,
        )
        assertEquals(
            "lord of mysteries",
            ReiIaFuzzy.aliasInPhrase("loid of mysteries oque o pessoal fala"),
        )
    }

    @Test
    fun `principal vence especiais nao pedido`() {
        // frente2: penalidade unica x0,62 no bestTitleMatch.
        val titulos = listOf(
            "Lord of Mysteries Especiais", "Lord of Mysteries",
        )
        val best = ReiIaFuzzy.bestTitleMatch(
            "lord of mysteries", titulos)
        assertEquals(1, best!!.first)
        // Pediu o derivado pelo nome: sem penalidade, ele vence.
        val pedido = ReiIaFuzzy.bestTitleMatch(
            "lord of mysteries especiais", titulos)
        assertEquals(0, pedido!!.first)
        assertTrue(ReiIaFuzzy.derivativeAsked(
            "lord of mysteries especiais"))
        assertEquals(false, ReiIaFuzzy.derivativeAsked(
            "lord of mysteries"))
        // So derivado no catalogo: nao casa forte como principal.
        val soDerivado = ReiIaFuzzy.bestTitleMatch(
            "lord of mysteries",
            listOf("Lord of Mysteries Especiais"),
        )
        assertTrue(
            soDerivado == null || soDerivado.second < 0.75)
    }

    @Test
    fun `sinonimo exato nao vence titulo principal`() {
        // FrenteA treino100 Reinan6: "Demon Slayer" e sinonimo
        // exato de Onigiri (2016) e parte do titulo ingles de
        // Kimetsu no Yaiba; a semente do parecido tem que ser
        // Kimetsu, nunca Onigiri.
        val kimetsu = AiLibraryGateway.aliasScore(
            "demon slayer",
            listOf(
                "Kimetsu no Yaiba",
                "Demon Slayer: Kimetsu no Yaiba",
            ),
            listOf("Blade of Demon Destruction"),
        )
        val onigiri = AiLibraryGateway.aliasScore(
            "demon slayer",
            listOf("Onigiri"),
            listOf("Demon Cutter", "Demon Slayer"),
        )
        assertTrue("kimetsu $kimetsu > onigiri $onigiri",
            kimetsu > onigiri)
        // Sinonimo sozinho continua achavel no re-ranque.
        assertTrue("sinonimo achavel $onigiri", onigiri >= 0.60)
    }
}
