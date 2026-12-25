package com.reianix.reianix_local.data.reiia

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cascata mistura (frente 2): NB manda, encoder só desempata o
 * incerto. Fake determinístico, sem modelo nem rede. Teste JVM
 * manual (regra do AGENTS.md): não dispara sozinho no CI.
 */
class ReiCascadeTest {

    private class FakeEngine(
        override val alpha: Double = 0.7,
        private val probs: Map<ReiIntent, Double>?,
        private val delayMs: Long = 0,
        private val fail: Boolean = false,
    ) : ReiEncoderEngine {
        var calls = 0
        override suspend fun probabilities(
            normalizedText: String,
        ): Map<ReiIntent, Double>? {
            calls++
            if (delayMs > 0) delay(delayMs)
            if (fail) throw IllegalStateException("sem pacote")
            return probs
        }
    }

    private fun distribution(
        top: ReiIntent,
        topP: Double,
        second: ReiIntent,
        secondP: Double,
    ): Map<ReiIntent, Double> {
        val rest = (1.0 - topP - secondP) / 8.0
        return ReiIntent.entries.associateWith {
            when (it) {
                top -> topP
                second -> secondP
                else -> rest
            }
        }
    }

    private fun nbResult(
        intent: ReiIntent,
        confidence: Double,
        margin: Double,
        coverage: Double,
        scores: Map<ReiIntent, Double>,
    ) = ReiIntentResult(intent, confidence, margin, scores, coverage)

    /** NB incerto: conf/margem/cobertura abaixo do portão. */
    private fun uncertainNb() = nbResult(
        ReiIntent.OUTRO, 0.30, 0.05, 0.4,
        distribution(ReiIntent.OUTRO, 0.30, ReiIntent.RECOMENDACAO, 0.25),
    )

    private fun strongEncoder() = FakeEngine(
        probs = distribution(
            ReiIntent.RECOMENDACAO, 0.80, ReiIntent.OUTRO, 0.05,
        ),
    )

    @Test
    fun `nb confiante manda e encoder nem e chamado`() = runBlocking {
        val engine = strongEncoder()
        val cascade = ReiIntentCascade(engine, enabled = { true })
        val nb = nbResult(
            ReiIntent.COMUNIDADE, 0.70, 0.40, 0.9,
            distribution(
                ReiIntent.COMUNIDADE, 0.70, ReiIntent.OUTRO, 0.30,
            ),
        )
        val result = cascade.resolve("qual a nota dele", nb)
        assertSame(nb, result)
        assertEquals(0, engine.calls)
    }

    @Test
    fun `toggle desligado nao chama encoder nem muda o nb`() =
        runBlocking {
            val engine = strongEncoder()
            val cascade = ReiIntentCascade(engine, enabled = { false })
            val nb = uncertainNb()
            assertSame(nb, cascade.resolve("me arruma algo pra ver", nb))
            assertEquals(0, engine.calls)
        }

    @Test
    fun `sem engine e exatamente o comportamento de hoje`() =
        runBlocking {
            val cascade = ReiIntentCascade(null, enabled = { true })
            val nb = uncertainNb()
            assertSame(nb, cascade.resolve("me arruma algo pra ver", nb))
        }

    @Test
    fun `incerto com encoder forte desempata pela mistura`() =
        runBlocking {
            val engine = strongEncoder()
            val cascade = ReiIntentCascade(engine, enabled = { true })
            val result = cascade.resolve(
                "me arruma algo pra ver", uncertainNb(),
            )
            assertEquals(1, engine.calls)
            assertEquals(ReiIntent.RECOMENDACAO, result.intent)
            assertTrue(result.viaEncoder)
            // 0,3*0,25 + 0,7*0,80 = 0,635; margem larga: passa no
            // portão mesmo com cobertura do NB abaixo de 0,5.
            assertEquals(0.635, result.confidence, 1e-9)
            assertTrue(result.coverage < 0.5)
            assertTrue(result.isConfident)
        }

    @Test
    fun `mistura fraca nao vira certeza`() = runBlocking {
        val engine = FakeEngine(
            alpha = 0.2,
            probs = distribution(
                ReiIntent.RECOMENDACAO, 0.35, ReiIntent.OUTRO, 0.30,
            ),
        )
        val cascade = ReiIntentCascade(engine, enabled = { true })
        val result = cascade.resolve(
            "me arruma algo pra ver", uncertainNb(),
        )
        assertTrue(result.viaEncoder)
        assertFalse(result.isConfident)
    }

    @Test
    fun `erro timeout e distribuicao invalida voltam ao nb`() =
        runBlocking {
            val nb = uncertainNb()
            val throwing = FakeEngine(probs = null, fail = true)
            assertSame(
                nb,
                ReiIntentCascade(throwing, { true })
                    .resolve("me arruma algo pra ver", nb),
            )
            val slow = FakeEngine(
                probs = distribution(
                    ReiIntent.RECOMENDACAO, 0.8, ReiIntent.OUTRO, 0.05,
                ),
                delayMs = 500,
            )
            assertSame(
                nb,
                ReiIntentCascade(slow, { true }, timeoutMs = 50)
                    .resolve("me arruma algo pra ver", nb),
            )
            val invalid = FakeEngine(
                probs = mapOf(ReiIntent.RECOMENDACAO to 2.0),
            )
            assertSame(
                nb,
                ReiIntentCascade(invalid, { true })
                    .resolve("me arruma algo pra ver", nb),
            )
        }

    @Test
    fun `disjuntor abre apos falhas seguidas`() = runBlocking {
        val engine = FakeEngine(probs = null)
        val cascade = ReiIntentCascade(
            engine, enabled = { true }, maxConsecutiveFailures = 3,
        )
        val nb = uncertainNb()
        repeat(3) { cascade.resolve("me arruma algo pra ver", nb) }
        assertEquals(3, engine.calls)
        cascade.resolve("me arruma algo pra ver", nb)
        assertEquals(3, engine.calls)
    }

    @Test
    fun `texto fora do tamanho util nao chama encoder`() =
        runBlocking {
            val engine = strongEncoder()
            val cascade = ReiIntentCascade(engine, enabled = { true })
            val nb = uncertainNb()
            assertSame(nb, cascade.resolve("a", nb))
            assertSame(nb, cascade.resolve("a".repeat(281), nb))
            assertEquals(0, engine.calls)
        }
}
