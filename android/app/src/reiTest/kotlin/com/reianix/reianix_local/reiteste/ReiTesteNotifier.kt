package com.reianix.reianix_local.reiteste

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.reianix.reianix_local.R
import com.reianix.reianix_local.data.reiia.ReiIaStore
import com.reianix.reianix_local.data.reiia.ReiTesteReturnCard
import com.reianix.reianix_local.data.reiia.ReiTesteReturnPayload

/**
 * Canal de retorno do rei-teste: 1 turno encerrado = 1..N
 * notificacoes BigText que a Rem le pelo aparelho pareado
 * (notifications.get), julga e dispensa (notifications.action)
 * antes de mandar a proxima pergunta. Sem print, sem abrir o app.
 *
 * SO existe em src/reiTest: o bundleRelease/loja nao compila este
 * arquivo, nao cria o canal e nao tem as strings. Registrado no
 * gancho ReiTesteReturn pela ReiTestActivity (deep link aceito).
 *
 * Formato (parseavel, cada parte se identifica sozinha):
 *  titulo: REI-TESTE seq=<n> sessao=<s> parte=<i>/<N>
 *          status=<ok|erro|interrompida> liberado=<0|1>
 *  BigText: linha REI1 com os mesmos campos + req/cards/dur/fila,
 *          depois o payload fatiado:
 *          Q: <pergunta> / A: <resposta> / FONTE: x / y /
 *          CARDS: Titulo (ano) [AniList id] | ... / CHIPS: ... /
 *          FIM seq=<n> liberado=<0|1>
 * Rem remonta por (sessao, seq, parte), confere FIM e so entao
 * dispensa todas as partes e manda a proxima se liberado=1.
 *
 * Por que fatiar: a gaveta trunca BigText longo na tela e o
 * aparelho pareado pode truncar o extra; 900 chars/parte fica
 * abaixo dos dois cortes conhecidos. Payload acima do teto e
 * cortado com marcador (inteiro fica no rei-teste-log.jsonl).
 */
object ReiTesteNotifier {
    private const val CHANNEL_ID = "rei_teste_retorno"
    private const val CHUNK_CHARS = 900
    private const val MAX_PAYLOAD_CHARS = 12_000
    private const val MAX_CARDS = 8

    /** true se pode postar agora (permissao runtime + canal ligado). */
    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context)
                .areNotificationsEnabled()

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = context.getSystemService(NotificationManager::class.java)
            ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Retorno do teste do Rei",
                // LOW: sem heads-up/som a cada resposta enquanto o
                // Reinan assiste; a leitura e pelo pareado, nao
                // pela gaveta. Se o pareado nao enxergar LOW no
                // aparelho dele, subir p/ DEFAULT aqui (1 linha).
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Resposta de cada pergunta do " +
                    "teste automatizado do Rei (so build reiTest)."
                setShowBadge(false)
                // Juiz R9: lockscreen/AOD nunca mostram o turno.
                lockscreenVisibility =
                    Notification.VISIBILITY_SECRET
            },
        )
    }

    fun notify(context: Context, p: ReiTesteReturnPayload) {
        if (!allowed(context)) {
            // Sem permissao o Android descarta em silencio; deixar
            // rastro no logcat p/ nao parecer "Rei nao respondeu".
            Log.w("ReiTeste", "retorno sem permissao de " +
                "notificacao seq=" + p.seq)
            return
        }
        ensureChannel(context)
        val chunks = chunk(payload(p))
        val tag = "rei-teste:" + p.session + ":" + p.seq +
            ":" + p.requestId
        val nm = NotificationManagerCompat.from(context)
        chunks.forEachIndexed { index, body ->
            val part = index + 1
            val header = header(p, part, chunks.size)
            val notification =
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_reianix_notification)
                    .setContentTitle(
                        "REI-TESTE seq=" + p.seq +
                            " sessao=" + p.session +
                            " parte=" + part + "/" + chunks.size +
                            " status=" + p.status +
                            " liberado=" + if (p.liberado) 1 else 0,
                    )
                    // contentText = fatia INTEIRA (a gaveta corta
                    // na tela, o extra guarda tudo): se o pareado
                    // so ler titulo+texto, ainda recebe a fatia.
                    // BigText repete com o cabecalho REI1.
                    .setContentText(body)
                    .addExtras(Bundle().apply {
                        putLong("rei_seq", p.seq)
                        putLong("rei_req", p.requestId)
                        putString("rei_sessao", p.session)
                        putInt("rei_parte", part)
                        putInt("rei_partes", chunks.size)
                        putString("rei_status", p.status)
                        putBoolean("rei_liberado", p.liberado)
                    })
                    .setStyle(
                        NotificationCompat.BigTextStyle()
                            .setBigContentTitle(
                                "REI-TESTE seq=" + p.seq +
                                    " parte=" + part + "/" +
                                    chunks.size,
                            )
                            .bigText(header + "\n" + body),
                    )
                    .setSubText("rei-teste " + p.session)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .setSilent(true)
                    .setShowWhen(true)
                    // Toque nao apaga (sem contentIntent/autoCancel):
                    // quem dispensa e a Rem depois de ler, ou o
                    // Reinan deslizando. Nao-ongoing p/ o dismiss
                    // do pareado funcionar.
                    .setAutoCancel(false)
                    .setOngoing(false)
                    // Juiz R9: SECRET fora da gaveta desbloqueada;
                    // publicVersion generica, sem pergunta/resposta/
                    // titulo/memoria, se o sistema a exibir.
                    .setVisibility(
                        NotificationCompat.VISIBILITY_SECRET,
                    )
                    .setPublicVersion(
                        NotificationCompat.Builder(
                            context, CHANNEL_ID,
                        )
                            .setSmallIcon(
                                R.drawable
                                    .ic_reianix_notification,
                            )
                            .setContentTitle("ReiAnix")
                            .setContentText(
                                "Teste em andamento",
                            )
                            .build(),
                    )
                    .build()
            try {
                // tag+id deterministicos: repostar o mesmo turno
                // substitui as partes, nao duplica.
                nm.notify(tag, part, notification)
            } catch (_: SecurityException) {
                Log.w("ReiTeste", "retorno negado seq=" + p.seq)
                return
            }
        }
    }

    /**
     * Rejeicao/destrave tambem retorna (seq53: silencio nunca
     * mais). Mesmo formato REI1, status=rejeitado, liberado=1
     * p/ o harness reenviar link novo; motivo no corpo, sem
     * pergunta/assinatura/nonce do link rejeitado.
     */
    fun notifyRejection(
        context: Context,
        session: String,
        motivo: String,
        req: Long = 0L,
        fila: Int = 0,
    ) {
        notify(
            context,
            ReiTesteReturnPayload(
                seq = 0L,
                requestId = if (req > 0L) req else
                    System.currentTimeMillis() / 1000L % 1_000_000L,
                session = session,
                status = "rejeitado",
                liberado = true,
                parar = false,
                filaRestantes = fila,
                duracaoMs = null,
                pergunta = "(link do teste rejeitado)",
                resposta = "MOTIVO: " + motivo +
                    " — reenvia um link novo assinado.",
                fonte = null,
                origem = "rei-teste",
                cards = emptyList<ReiTesteReturnCard>(),
                chips = emptyList(),
            ),
        )
    }

    private fun header(
        p: ReiTesteReturnPayload, part: Int, total: Int,
    ): String =
        "REI1 seq=" + p.seq + " req=" + p.requestId +
            " sessao=" + p.session +
            " parte=" + part + "/" + total +
            " status=" + p.status +
            " liberado=" + (if (p.liberado) 1 else 0) +
            " parar=" + (if (p.parar) 1 else 0) +
            " fila=" + p.filaRestantes +
            " dur_ms=" + (p.duracaoMs?.toString() ?: "-") +
            " cards=" + p.cards.size

    private fun payload(p: ReiTesteReturnPayload): String {
        // Segunda linha de redacao (a primeira e o ReiTestLog):
        // trecho sensivel nunca entra na notificacao.
        fun segura(texto: String): String =
            if (ReiIaStore.looksSensitive(texto)) {
                "[trecho sensível não guardado]"
            } else {
                texto
            }
        val pergunta = segura(p.pergunta)
        val resposta = segura(p.resposta)
        val cards = p.cards.take(MAX_CARDS).joinToString(" | ") { c ->
            buildString {
                append(c.titulo)
                c.ano?.let { append(" (").append(it).append(")") }
                c.aniListId?.let {
                    append(" [AniList ").append(it).append("]")
                }
                if (c.removido) append(" [removido]")
            }
        }
        val full = buildString {
            append("Q: ").append(pergunta).append("\n")
            append("A: ").append(resposta).append("\n")
            append("FONTE: ").append(p.fonte ?: "-")
                .append(" / ").append(p.origem ?: "-").append("\n")
            append("CARDS: ")
                .append(if (cards.isEmpty()) "(nenhum)" else cards)
            if (p.cards.size > MAX_CARDS) {
                append(" | (+").append(p.cards.size - MAX_CARDS)
                    .append(" no log)")
            }
            append("\n")
            if (p.chips.isNotEmpty()) {
                append("CHIPS: ")
                    .append(p.chips.joinToString(" | ")).append("\n")
            }
            append("FIM seq=").append(p.seq)
                .append(" liberado=")
                .append(if (p.liberado) 1 else 0)
        }
        if (full.length <= MAX_PAYLOAD_CHARS) return full
        // Corta o meio da resposta, preserva Q/FONTE/CARDS/FIM:
        // julgar erro nao pode depender da parte cortada.
        val marker = "\n[TRUNCADO total_chars=" + full.length +
            " inteiro no rei-teste-log.jsonl seq=" + p.seq + "]\n"
        val keep = MAX_PAYLOAD_CHARS - marker.length
        return full.take(keep * 2 / 3) + marker +
            full.takeLast(keep / 3)
    }

    /** Fatias de ate CHUNK_CHARS sem partir par surrogate (emoji). */
    private fun chunk(text: String): List<String> {
        if (text.length <= CHUNK_CHARS) return listOf(text)
        val parts = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(start + CHUNK_CHARS, text.length)
            if (end < text.length &&
                Character.isHighSurrogate(text[end - 1])
            ) end--
            parts += text.substring(start, end)
            start = end
        }
        return parts
    }
}
