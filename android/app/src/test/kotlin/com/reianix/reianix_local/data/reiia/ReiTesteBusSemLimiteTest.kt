package com.reianix.reianix_local.data.reiia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ordem Reinan 2026-12-25: modo teste sem limite de fila nem de
 * validade de link. A fila aceita a leva inteira (500+500).
 */
class ReiTesteBusSemLimiteTest {
    @Test
    fun filaAceitaLevaInteiraSemTeto() {
        val antes = ReiTesteBus.queue.value.size
        val ids = mutableListOf<Long>()
        repeat(1000) { i ->
            assertTrue(
                ReiTesteBus.enqueue("sem-limite", "pergunta $i", "nonce-$i"),
            )
        }
        val fila = ReiTesteBus.queue.value
        assertEquals(antes + 1000, fila.size)
        fila.filter { it.session == "sem-limite" }
            .forEach { ids += it.id }
        ids.forEach { ReiTesteBus.consume(it) }
        assertEquals(antes, ReiTesteBus.queue.value.size)
    }
}
