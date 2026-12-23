package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Classificador de intenção leve (sinal auxiliar do Brain).
 * Casos são paráfrases FORA dos exemplos embutidos — se um caso
 * daqui virar exemplo de treino, troque-o por paráfrase nova,
 * senão o teste vira decoreba. Teste JVM manual (regra do
 * AGENTS.md): não dispara sozinho no CI.
 */
class ReiIntentClassifierTest {

    private fun intentOf(q: String): ReiIntent =
        ReiIntentClassifier.classify(q).intent

    @Test
    fun `parafrases de cada intencao classificam certo`() {
        val cases = mapOf(
            ReiIntent.RECOMENDACAO to listOf(
                "me arruma alguma coisa legal pra ver essa noite",
                "quero um romance bem fofinho pra assistir com calma",
                "to sem nada pra assistir me ajuda ai",
            ),
            ReiIntent.COMUNIDADE to listOf(
                "o que o pessoal ta achando do episodio novo",
                "como ta a nota dele la no anilist",
                "mais topicos dele ai por favor",
            ),
            ReiIntent.CONTEXTO_CONTINUACAO to listOf(
                "manda mais uns ai por favor",
                "e o terceiro daquela lista",
                "volta pra lista que voce mostrou antes",
            ),
            ReiIntent.CAPACIDADE to listOf(
                "o que voce consegue fazer aqui dentro do app",
                "sem internet voce ainda responde",
                "voce consegue me recomendar um romance",
            ),
            ReiIntent.FACTUAL to listOf(
                "quantos episodios faltam pra terminar esse anime",
                "em que ano esse anime foi lancado",
                "quem e o autor da obra original",
            ),
            ReiIntent.OPINIAO to listOf(
                "na sua opiniao esse anime vale meu tempo",
                "esse anime merece todo esse hype",
                "mais ou menos esse anime ne",
            ),
            ReiIntent.SOCIAL to listOf(
                "oi rei tudo bem por ai",
                "valeu demais pela ajuda de hoje",
                "boa noite rei ate amanha",
            ),
            ReiIntent.AJUDA_APP to listOf(
                "como eu adiciono uma pasta nova no app",
                "onde eu acho os animes que ja vi",
                "o video nao ta abrindo aqui o que eu faco",
            ),
            ReiIntent.MEMORIA to listOf(
                "guarda ai que eu prefiro anime dublado",
                "apaga tudo que voce guardou de mim",
                "nao esquece que eu odeio spoiler",
            ),
            ReiIntent.OUTRO to listOf(
                "qual a capital da italia",
                "me passa uma receita de bolo",
                "meu bolo de romance deu errado de novo",
            ),
        )
        for ((expected, questions) in cases) {
            for (q in questions) {
                assertEquals("$q -> $expected", expected, intentOf(q))
            }
        }
    }

    @Test
    fun `confiante so acima do limiar e da margem`() {
        val strong = ReiIntentClassifier.classify(
            "me recomenda um romance de fora da biblioteca",
        )
        assertEquals(ReiIntent.RECOMENDACAO, strong.intent)
        assertTrue("conf=${strong.confidence}", strong.isConfident)
        assertEquals(
            ReiIntent.RECOMENDACAO,
            ReiIntentClassifier.classifyOrNull(
                "me recomenda um romance de fora da biblioteca",
            ),
        )
        // Forma capacidade + tema comunidade: ambíguo de propósito,
        // confiança baixa devolve null e a regra atual decide.
        assertNull(
            ReiIntentClassifier.classifyOrNull(
                "vc consegue ver as reviews dele",
            ),
        )
    }

    @Test
    fun `vazio titulo solto e gibberish nao chutam`() {
        for (q in listOf("", "   ", "xyzqw blorpt", "frieren")) {
            val result = ReiIntentClassifier.classify(q)
            assertTrue("$q conf=${result.confidence}", !result.isConfident)
            assertNull(ReiIntentClassifier.classifyOrNull(q))
        }
        assertEquals(
            0.0,
            ReiIntentClassifier.classify("").confidence,
            0.0,
        )
    }

    @Test
    fun `entrada crua com acento caixa e giria normaliza`() {
        assertEquals(
            ReiIntent.RECOMENDACAO,
            intentOf("Me recomenda um ROMANCE de fora!!"),
        )
        assertEquals(
            ReiIntent.COMUNIDADE,
            intentOf("Qual a nota dele?"),
        )
        assertEquals(
            ReiIntent.MEMORIA,
            intentOf("lembra que eu gosto de comédia"),
        )
        assertEquals(
            ReiIntent.CONTEXTO_CONTINUACAO,
            intentOf("manda mais ai"),
        )
    }

    @Test
    fun `orcamento de tamanho leve`() {
        // Teto combinado: 1-5 MB somado ao cérebro. O modelo são só
        // os exemplos embutidos + tabelas derivadas em memória.
        assertTrue(
            "exemplos=${ReiIntentClassifier.exampleCount}",
            ReiIntentClassifier.exampleCount in 400..900,
        )
        assertTrue(
            "vocab=${ReiIntentClassifier.vocabularySize}",
            ReiIntentClassifier.vocabularySize in 1_000..6_000,
        )
    }
}
