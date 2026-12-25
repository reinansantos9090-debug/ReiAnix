package com.reianix.reianix_local.data.reiia

import android.content.Context
import android.util.Log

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
    // SEM limite de fila (ordem Reinan 2026-12-25: "remover os
    // limites deixa sem limites pra os testes"): leva de 500+
    // perguntas entra inteira; quem segura e assinatura+nonce
    // na porta reiTest, nao teto de fila.

    private val nextId = AtomicLong(1L)
    private val _queue = MutableStateFlow<List<ReiTesteRequest>>(emptyList())
    val queue: StateFlow<List<ReiTesteRequest>> = _queue.asStateFlow()

    private val _lastCompletion = MutableStateFlow<ReiTesteCompletion?>(null)
    /** Gancho da frente de captura de resultado: ultimo turno de teste encerrado. */
    val lastCompletion: StateFlow<ReiTesteCompletion?> = _lastCompletion.asStateFlow()

    // Dedup reenvio: mesma sessao + mesma pergunta
    // normalizada ja na fila ou concluida recente nao
    // entra de novo (10708 repetiu a mesma 3x). Sem teto
    // de fila pra perguntas distintas.
    private val concluidas = ArrayDeque<String>()
    private fun chaveDedup(session: String, q: String) =
        session + "|" + q.trim().lowercase()
            .replace(Regex("\\s+"), " ")
    fun enqueue(session: String, question: String, nonce: String?): Boolean {
        val chave = chaveDedup(session, question)
        var aceito = false
        _queue.update { current ->
            val duplicada = chave in concluidas ||
                current.any {
                    chaveDedup(it.session, it.question) == chave
                }
            if (duplicada) current else {
                aceito = true
                current + ReiTesteRequest(
                    nextId.getAndIncrement(), session,
                    question, nonce,
                )
            }
        }
        return aceito
    }

    fun consume(id: Long) {
        _queue.update { current -> current.filterNot { it.id == id } }
    }

    fun markCompleted(request: ReiTesteRequest, ok: Boolean) {
        concluidas.addLast(
            chaveDedup(request.session, request.question),
        )
        while (concluidas.size > 500) concluidas.removeFirst()
        _lastCompletion.value = ReiTesteCompletion(
            requestId = request.id,
            session = request.session,
            ok = ok,
            finishedAtMs = System.currentTimeMillis(),
        )
    }
}




/** Card resumido p/ o canal de retorno (sem capa/URL). */
data class ReiTesteReturnCard(
    val titulo: String,
    val ano: Int?,
    val aniListId: Int?,
    val removido: Boolean,
)

/**
 * Turno de teste encerrado, pronto p/ a Rem ler sem print.
 * [seq] e o seq do ReiTestLog (0 = log falhou; use [requestId]).
 * [liberado] so true com log gravado, status ok e sem PARAR:
 * notificacao sem registro no log nunca libera a proxima.
 */
data class ReiTesteReturnPayload(
    val seq: Long,
    val requestId: Long,
    val session: String,
    val status: String,
    val liberado: Boolean,
    val parar: Boolean,
    val filaRestantes: Int,
    val duracaoMs: Long?,
    val pergunta: String,
    val resposta: String,
    val fonte: String?,
    val origem: String?,
    val cards: List<ReiTesteReturnCard>,
    val chips: List<String>,
)

/**
 * Gancho do canal de retorno. No build de loja ninguem registra
 * [handler]: emit() e no-op e nenhum codigo de notificacao existe
 * no APK (implementacao em src/reiTest, registrada pela
 * ReiTestActivity a cada deep link). Falha nunca derruba a
 * conversa nem atrasa o markCompleted.
 */
object ReiTesteReturn {
    @Volatile
    var handler: ((Context, ReiTesteReturnPayload) -> Unit)? = null

    fun emit(context: Context, payload: ReiTesteReturnPayload) {
        val h = handler ?: return
        runCatching { h(context.applicationContext, payload) }
            .onFailure {
                Log.w("ReiTeste", "retorno falhou: " +
                    it.javaClass.simpleName)
            }
    }

    /** Monta e emite o retorno de um turno automatizado encerrado.
     *  Fora de send() p/ nao inchar o metodo gigante (VerifyError).
     *  Pergunta/resposta sensiveis saem redigidas mesmo se o log
     *  falhar (fallback redige de novo). */
    fun emitTurn(
        context: Context,
        teste: ReiTesteRequest,
        log: ReiTestLog.Resultado?,
        msg: ReiIaMessage?,
        status: String,
        duracaoMs: Long,
        pergunta: String,
    ) {
        fun segura(texto: String): String =
            if (ReiIaStore.looksSensitive(texto)) {
                "[trecho sensível não guardado]"
            } else {
                texto
            }
        emit(
            context,
            ReiTesteReturnPayload(
                seq = log?.seq ?: 0L,
                requestId = teste.id,
                session = teste.session,
                status = status,
                liberado = log?.liberado ?: false,
                parar = log?.parar ?: false,
                filaRestantes = log?.filaRestantes ?: 0,
                duracaoMs = duracaoMs,
                pergunta = log?.perguntaSegura
                    ?: segura(pergunta),
                resposta = log?.respostaSegura
                    ?: segura(
                        msg?.text
                            ?: "(sem resposta: turno " +
                                "encerrado antes do Rei " +
                                "responder)",
                    ),
                fonte = msg?.sourceLabel,
                origem = msg?.originLabel,
                cards = msg?.cards.orEmpty().map { c ->
                    ReiTesteReturnCard(
                        titulo = c.title,
                        ano = c.year,
                        aniListId = c.aniListId,
                        removido = c.gone,
                    )
                },
                chips = msg?.chips.orEmpty(),
            ),
        )
    }
}
