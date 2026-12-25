package com.reianix.reianix_local.data.reiia

import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Fila do modo teste automatizado do Rei. A porta de entrada (deep link
 * assinado) vive so no build type reiTest (src/reiTest), fora da loja;
 * aqui fica so a fila em memoria que a tela do Rei consome. Sem pedidos,
 * nada muda na interface normal. O envio usa a conversa real do Rei
 * (biblioteca + AniList reais, mesmo send() da tela). Sessao nova abre
 * conversa nova (anterior arquivada); mesma sessao continua a conversa.
 * Turno de teste nao grava nem apaga memoria do usuario.
 */

data class ReiTesteRequest(
    val id: Long,
    val session: String,
    val question: String,
    val nonce: String? = null,
)

data class ReiTesteCompletion(
    val requestId: Long,
    val session: String,
    val ok: Boolean,
    val finishedAtMs: Long,
)

/** Fila em memoria MainActivity -> host (navega) -> ReiIaRoute (envia). */
object ReiTesteBus {
    const val MAX_QUEUE = 32

    private val nextId = AtomicLong(1L)
    private val _queue = MutableStateFlow<List<ReiTesteRequest>>(emptyList())
    val queue: StateFlow<List<ReiTesteRequest>> = _queue.asStateFlow()

    private val _lastCompletion = MutableStateFlow<ReiTesteCompletion?>(null)
    /** Gancho da frente de captura de resultado: ultimo turno de teste encerrado. */
    val lastCompletion: StateFlow<ReiTesteCompletion?> = _lastCompletion.asStateFlow()

    /** false = fila cheia; o harness deve esperar a conclusao antes de disparar mais. */
    fun enqueue(session: String, question: String, nonce: String?): Boolean {
        var accepted = false
        _queue.update { current ->
            if (current.size >= MAX_QUEUE) {
                current
            } else {
                accepted = true
                current + ReiTesteRequest(nextId.getAndIncrement(), session, question, nonce)
            }
        }
        return accepted
    }

    fun consume(id: Long) {
        _queue.update { current -> current.filterNot { it.id == id } }
    }

    fun markCompleted(request: ReiTesteRequest, ok: Boolean) {
        _lastCompletion.value = ReiTesteCompletion(
            requestId = request.id,
            session = request.session,
            ok = ok,
            finishedAtMs = System.currentTimeMillis(),
        )
    }
}

