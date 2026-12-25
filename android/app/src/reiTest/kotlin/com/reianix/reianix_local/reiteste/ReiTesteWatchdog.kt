package com.reianix.reianix_local.reiteste

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.reianix.reianix_local.MainActivity
import com.reianix.reianix_local.R
import com.reianix.reianix_local.data.reiia.ReiTesteBus
import com.reianix.reianix_local.data.reiia.ReiTesteReturn
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Destrave do modo teste (2026-12-25, seq53 mudo): a fila so
 * anda com a conversa do Rei em foreground (navigator/sender
 * coletam com lifecycle), item velho nao expirava e rejeicao
 * era silencio. Este watchdog SO existe em src/reiTest:
 *
 * - link valido sem tela do Rei aberta: relanca a MainActivity
 *   (traz p/ frente, navigator abre a conversa) 2x;
 * - cabeca da fila travada sem nenhuma conclusao por >110s:
 *   descarta a cabeca, notifica o motivo e os proximos andam;
 * - item esperando >8min (janela do link): expirado, fora,
 *   com notificacao — nunca trava os frescos atras dele;
 * - turno consumido sem conclusao/retorno por >180s:
 *   notifica "sem-retorno" (nunca silencio).
 *
 * Servico foreground dataSync so p/ o processo nao morrer com
 * o app em segundo plano enquanto a fila drena; para sozinho
 * com a fila vazia. Nenhuma interface normal muda.
 */
object ReiTesteWatchdog {
    private const val PREFS = "rei_teste_fila"
    private const val EXPIRA_MS = 8 * 60_000L
    private const val TRAVADA_MS = 110_000L
    private const val SEM_RETORNO_MS = 180_000L
    private const val TETO_MS = 15 * 60_000L
    private val running = AtomicBoolean(false)

    /** Carimbo de entrada na fila (sobrevive a Activity). */
    fun registrarEntrada(context: Context, requestId: Long) {
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(requestId.toString(), System.currentTimeMillis())
                .apply()
        }
    }

    private fun entradaMs(context: Context, requestId: Long): Long {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ts = prefs.getLong(requestId.toString(), 0L)
        if (ts > 0L) return ts
        // Sem carimbo (item de antes deste build no mesmo
        // processo): conta de agora, nunca mata fresco.
        registrarEntrada(context, requestId)
        return System.currentTimeMillis()
    }

    private fun esquecer(context: Context, requestId: Long) {
        runCatching {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().remove(requestId.toString()).apply()
        }
    }

    /** Descarta expirados da fila notificando cada um. */
    fun pruneExpired(context: Context) {
        val now = System.currentTimeMillis()
        for (req in ReiTesteBus.queue.value) {
            if (now - entradaMs(context, req.id) > EXPIRA_MS) {
                ReiTesteBus.consume(req.id)
                esquecer(context, req.id)
                ReiTesteNotifier.notifyRejection(
                    context, req.session, "expirado-na-fila",
                    req = req.id,
                    fila = ReiTesteBus.queue.value.size,
                )
            }
        }
    }

    fun start(context: Context) {
        val app = context.applicationContext
        ReiTesteReturn.handler = ReiTesteNotifier::notify
        runCatching {
            ContextCompat.startForegroundService(
                app, Intent(app, ReiTesteWatchdogService::class.java),
            )
        }.onFailure {
            // Sem FGS (background negado): thread no processo
            // ainda destrava/notifica enquanto ele viver.
            Log.w("ReiTeste", "watchdog sem FGS: " +
                it.javaClass.simpleName)
            ensureThread(app)
        }
    }

    internal fun ensureThread(context: Context) {
        if (!running.compareAndSet(false, true)) return
        val app = context.applicationContext
        Thread({ loop(app) }, "rei-teste-watchdog").apply {
            isDaemon = true
            start()
        }
    }

    private fun relancar(app: Context) {
        runCatching {
            app.startActivity(
                Intent(app, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP,
                ),
            )
        }
    }

    private fun loop(app: Context) {
        val inicio = System.currentTimeMillis()
        var headId = -1L
        var headDesde = inicio
        var relancos = 0
        var conclusaoNaCabeca = -1L
        // id -> (consumidoEm, sessao)
        val consumidos = mutableMapOf<Long, Pair<Long, String>>()
        val sessoes = mutableMapOf<Long, String>()
        var conhecidos = ReiTesteBus.queue.value.map { it.id }.toSet()
        try {
            while (true) {
                val now = System.currentTimeMillis()
                pruneExpired(app)
                val fila = ReiTesteBus.queue.value
                val ids = fila.map { it.id }.toSet()
                // Quem saiu da fila foi consumido p/ envio:
                // cobra conclusao/retorno, nunca silencio.
                fila.forEach { sessoes[it.id] = it.session }
                for (id in conhecidos - ids) {
                    consumidos.putIfAbsent(
                        id, now to (sessoes[id] ?: "-"),
                    )
                }
                conhecidos = ids
                val conclusao = ReiTesteBus.lastCompletion.value
                val iter = consumidos.entries.iterator()
                while (iter.hasNext()) {
                    val (id, info) = iter.next()
                    val concluiu = conclusao != null &&
                        conclusao.requestId >= id &&
                        conclusao.finishedAtMs >= info.first - 5_000L
                    if (concluiu) {
                        iter.remove()
                        esquecer(app, id)
                    } else if (now - info.first > SEM_RETORNO_MS) {
                        ReiTesteNotifier.notifyRejection(
                            app, info.second, "sem-retorno",
                            req = id, fila = fila.size,
                        )
                        iter.remove()
                        esquecer(app, id)
                    }
                }
                val head = fila.firstOrNull()
                if (head == null) {
                    headId = -1L
                    if (consumidos.isEmpty()) break
                } else {
                    if (head.id != headId) {
                        headId = head.id
                        headDesde = now
                        relancos = 0
                        conclusaoNaCabeca =
                            conclusao?.requestId ?: -1L
                    }
                    // Conclusao nova = fila andando: zera o
                    // relogio da cabeca (leva longa legitima).
                    if ((conclusao?.requestId ?: -1L) !=
                        conclusaoNaCabeca
                    ) {
                        conclusaoNaCabeca =
                            conclusao?.requestId ?: -1L
                        headDesde = now
                        relancos = 0
                    }
                    val idade = now - headDesde
                    if (idade > 20_000L && relancos == 0) {
                        relancos++
                        relancar(app)
                    } else if (idade > 50_000L && relancos == 1) {
                        relancos++
                        relancar(app)
                    } else if (idade > TRAVADA_MS) {
                        ReiTesteBus.consume(head.id)
                        esquecer(app, head.id)
                        ReiTesteNotifier.notifyRejection(
                            app, head.session, "fila-travada",
                            req = head.id,
                            fila = ReiTesteBus.queue.value.size,
                        )
                        headId = -1L
                    }
                }
                if (now - inicio > TETO_MS) {
                    // Teto do watchdog: avisa o que sobrou em
                    // vez de sumir calado.
                    for (req in ReiTesteBus.queue.value) {
                        ReiTesteNotifier.notifyRejection(
                            app, req.session,
                            "watchdog-tempo-esgotado",
                            req = req.id,
                            fila = ReiTesteBus.queue.value.size,
                        )
                    }
                    break
                }
                Thread.sleep(2_000L)
            }
        } catch (_: InterruptedException) {
            // Processo morrendo: nada a fazer aqui.
        } finally {
            running.set(false)
            runCatching {
                app.stopService(
                    Intent(app, ReiTesteWatchdogService::class.java),
                )
            }
        }
    }
}

/** Casca FGS do watchdog (dataSync, so reiTest). */
class ReiTesteWatchdogService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?, flags: Int, startId: Int,
    ): Int {
        runCatching { startForegroundComTipo() }
            .onFailure {
                Log.w("ReiTeste", "watchdog FGS negado: " +
                    it.javaClass.simpleName)
            }
        ReiTesteWatchdog.ensureThread(this)
        return START_NOT_STICKY
    }

    private fun startForegroundComTipo() {
        ReiTesteNotifier.ensureChannel(this)
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm?.getNotificationChannel(CHANNEL) == null) {
                nm?.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL, "Teste do Rei em andamento",
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        setShowBadge(false)
                        lockscreenVisibility =
                            Notification.VISIBILITY_SECRET
                    },
                )
            }
        }
        val notif = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_reianix_notification)
            .setContentTitle("ReiAnix")
            .setContentText("Teste do Rei em andamento")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setSilent(true)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIF_ID, notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIF_ID, notif)
        }
    }

    companion object {
        private const val CHANNEL = "rei_teste_watchdog"
        private const val NOTIF_ID = 20261226
    }
}
