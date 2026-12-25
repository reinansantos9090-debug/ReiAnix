package com.reianix.reianix_local.data.reiia

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Frente 3: registro de teste legível pela Rem.
 *
 * Cada turno do Rei (pergunta, resposta, cards, fonte, ts, sessão)
 * é anexado em dois arquivos na pasta `rei-teste/` dos arquivos
 * externos do app (sem permissão nova, visível em gerenciador de
 * arquivos e via adb pull, compartilhável):
 *  - rei-teste-log.jsonl: 1 JSON por turno, p/ leitura automática.
 *  - rei-teste-log.md: mesmo conteúdo em Markdown, p/ leitura humana.
 *
 * Fila/parar: quem injeta perguntas mantém `fila.txt` (1 pergunta
 * por linha, só as ainda não enviadas) e pode criar o arquivo
 * `PARAR` na mesma pasta. O log apenas espelha os dois em cada
 * registro (`fila.proxima_pergunta`, `fila.parar`,
 * `fila.liberado_proxima`): ele nunca envia pergunta sozinho,
 * nunca muda a interface e nunca executa ação no app.
 *
 * Privacidade: pergunta sensível entra redigida (mesmo filtro da
 * tela); caminho local de capa nunca é gravado (só a URL pública
 * do AniList, p/ diagnosticar capa preta/errada). Falha aqui
 * nunca derruba a conversa: tudo em runCatching.
 */
object ReiTestLog {

    /** O que o canal de retorno precisa do registro recem-gravado. */
    data class Resultado(
        val seq: Long,
        val liberado: Boolean,
        val parar: Boolean,
        val filaRestantes: Int,
        val perguntaSegura: String,
        val respostaSegura: String,
    )
    private const val DIR = "rei-teste"
    private const val JSONL = "rei-teste-log.jsonl"
    private const val MD = "rei-teste-log.md"
    private const val FILA = "fila.txt"
    private const val PARAR = "PARAR"
    private const val SEQ = "seq.txt"
    private const val MAX_BYTES = 2L * 1024 * 1024
    private val lock = Any()

    private fun dir(context: Context): File {
        val base = context.getExternalFilesDir(null)
            ?: context.filesDir
        return File(base, DIR).apply { mkdirs() }
    }

    /**
     * Grava um turno. Chamado no `finally` do envio, então cobre
     * ok, interrompida e erro/crash com um ponto só. NonCancellable:
     * turno interrompido pelo usuário também fica registrado.
     */
    suspend fun registrar(
        context: Context,
        sessionId: String,
        pergunta: String,
        resposta: ReiIaMessage,
        status: String,
        duracaoMs: Long?,
        // Frente 6 QA A/B: sessao do modo automatizado
        // (ab-<rodada>-normal|mistura). null = envio
        // manual ou sessao comum; campos saem null e o
        // registro fica como sempre foi.
        testeSession: String? = null,
        conversationId: String? = null,
    ): Resultado? =
        withContext(NonCancellable + Dispatchers.IO) {
            runCatching {
                synchronized(lock) {
                    gravar(
                        context, sessionId, pergunta,
                        resposta, status, duracaoMs,
                        testeSession, conversationId,
                    )
                }
            }.onFailure {
                Log.w("ReiTeste", "log falhou: " +
                    it.javaClass.simpleName)
            }.getOrNull()
        }

    private fun gravar(
        context: Context,
        sessionId: String,
        pergunta: String,
        resposta: ReiIaMessage,
        status: String,
        duracaoMs: Long?,
        testeSession: String?,
        conversationId: String?,
    ): Resultado {
        val ab = ReiAbQa.parseSessao(testeSession)
        val pasta = dir(context)
        val seqFile = File(pasta, SEQ)
        val seq = (seqFile.readTextOrNull()
            ?.trim()?.toLongOrNull() ?: 0L) + 1
        seqFile.writeText(seq.toString())
        val agora = System.currentTimeMillis()
        val fila = File(pasta, FILA).readLinesOrEmpty()
            .map { it.trim() }.filter { it.isNotBlank() }
        val parar = File(pasta, PARAR).exists()
        val perguntaSegura = if (
            ReiIaStore.looksSensitive(pergunta)
        ) "[trecho sensível não guardado]" else pergunta
        // Juiz: resposta sensivel tambem redigida (log e
        // notificacao), nao so a pergunta.
        val respostaSegura = if (
            ReiIaStore.looksSensitive(resposta.text)
        ) "[trecho sensível não guardado]" else resposta.text
        val registro = JSONObject()
            .put("schema", "rei-teste-log/1")
            .put("seq", seq)
            .put("ts_ms", agora)
            .put("ts_iso", isoUtc(agora))
            .put("session_id", sessionId)
            .put("teste_session",
                testeSession ?: JSONObject.NULL)
            .put("conversation_id",
                conversationId ?: JSONObject.NULL)
            .put("ab_rodada",
                ab?.rodada ?: JSONObject.NULL)
            .put("ab_modo",
                ab?.modo?.id ?: JSONObject.NULL)
            .put("turn_id", resposta.id)
            .put("status", status)
            .put("duracao_ms", duracaoMs ?: JSONObject.NULL)
            .put("pergunta", perguntaSegura)
            .put("resposta", respostaSegura)
            .put("fonte", JSONObject()
                .put("source_label",
                    resposta.sourceLabel ?: JSONObject.NULL)
                .put("origin_label",
                    resposta.originLabel ?: JSONObject.NULL))
            .put("cards", JSONArray(resposta.cards.map { c ->
                JSONObject()
                    .put("titulo", c.title)
                    .put("ano", c.year ?: JSONObject.NULL)
                    .put("generos", JSONArray(c.genres))
                    .put("nota", c.scoreLabel ?: JSONObject.NULL)
                    .put("detalhe", c.detail ?: JSONObject.NULL)
                    .put("anilist_id",
                        c.aniListId ?: JSONObject.NULL)
                    .put("anime_id_local", c.animeId)
                    .put("capa_url_publica",
                        c.coverUrl ?: JSONObject.NULL)
                    .put("removido_da_biblioteca", c.gone)
            }))
            .put("chips", JSONArray(resposta.chips))
            .put("link_boxes", JSONArray(
                resposta.linkBoxes.map { b ->
                    JSONObject()
                        .put("titulo", b.title)
                        .put("kind", b.kind.name)
                        .put("url", b.url)
                }))
            // Diagnostico (auditoria 2026-12-25): intencao do
            // classificador + top3, so neste log de teste
            // automatizado (registrar so e chamado nele).
            // Regra/handler exato nao existe como sinal unico
            // no Brain; fonte/cards/duracao ja vao acima.
            .put("diagnostico", runCatching {
                if (perguntaSegura != pergunta) {
                    JSONObject().put("intencao", JSONObject.NULL)
                } else {
                    val r = ReiIntentClassifier.classify(pergunta)
                    JSONObject()
                        .put("intencao", r.intent.id)
                        .put("confianca", r.confidence)
                        .put("margem", r.margin)
                        .put("cobertura", r.coverage)
                        .put("confiante", r.isConfident)
                        .put("via_encoder", r.viaEncoder)
                        .put("top3", JSONArray(
                            r.scores.entries
                                .sortedByDescending { it.value }
                                .take(3).map { e ->
                                    JSONObject()
                                        .put("intencao", e.key.id)
                                        .put("score", e.value)
                                },
                        ))
                        .put("cards_n", resposta.cards.size)
                        .put("link_boxes_n",
                            resposta.linkBoxes.size)
                }
            }.getOrElse {
                JSONObject().put("erro", it.javaClass.simpleName)
            })
            .put("fila", JSONObject()
                .put("proxima_pergunta",
                    fila.firstOrNull() ?: JSONObject.NULL)
                .put("restantes", fila.size)
                .put("parar", parar)
                .put("liberado_proxima",
                    status == "ok" && !parar))
        appendRotating(File(pasta, JSONL),
            registro.toString() + "\n")
        appendRotating(File(pasta, MD),
            markdown(seq, agora, sessionId, status,
                perguntaSegura, resposta, fila, parar,
                ab, respostaSegura))
        return Resultado(
            seq = seq,
            liberado = status == "ok" && !parar,
            parar = parar,
            filaRestantes = fila.size,
            perguntaSegura = perguntaSegura,
            respostaSegura = respostaSegura,
        )
    }

    private fun markdown(
        seq: Long, tsMs: Long, sessionId: String,
        status: String, pergunta: String,
        resposta: ReiIaMessage,
        fila: List<String>, parar: Boolean,
        ab: ReiAbQa.SessaoAb?,
        respostaSegura: String,
    ): String = buildString {
        append("## Turno ").append(seq)
            .append(" · ").append(isoUtc(tsMs))
            .append(" · ").append(status)
            .append(" · sessão ").append(sessionId)
        if (ab != null) {
            append(" · A/B ").append(ab.rodada)
                .append("/").append(ab.modo.id)
        }
        append("\n\n**Pergunta:** ").append(pergunta)
            .append("\n\n**Rei** (fonte: ")
            .append(resposta.sourceLabel ?: "-")
            .append(" / ")
            .append(resposta.originLabel ?: "-")
            .append("): ").append(respostaSegura).append("\n")
        resposta.cards.forEach { c ->
            append("- card: ").append(c.title)
            c.year?.let { append(" (").append(it).append(")") }
            c.aniListId?.let {
                append(" [AniList ").append(it).append("]")
            }
            if (c.gone) append(" [removido]")
            append("\n")
        }
        if (resposta.chips.isNotEmpty()) {
            append("- chips: ")
                .append(resposta.chips.joinToString(" | "))
                .append("\n")
        }
        append("- fila: próxima=")
            .append(fila.firstOrNull() ?: "(vazia)")
            .append(" restantes=").append(fila.size)
            .append(" parar=").append(parar)
            .append("\n\n")
    }

    /** Intent de exportação pronta, sem UI: quem tiver um gatilho
     * oculto futuro compartilha o .md pelo FileProvider existente
     * (external-path já cobre a pasta). Não é chamada pela tela. */
    fun exportIntent(context: Context): Intent? {
        val arquivo = File(dir(context), MD)
        if (!arquivo.isFile) return null
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".videoexports",
            arquivo,
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun appendRotating(file: File, texto: String) {
        if (file.length() > MAX_BYTES) {
            val old = File(file.parentFile, file.name + ".old")
            old.delete()
            file.renameTo(old)
        }
        file.appendText(texto, Charsets.UTF_8)
    }

    private fun isoUtc(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(ms))

    private fun File.readTextOrNull(): String? =
        if (isFile) runCatching { readText() }.getOrNull()
        else null

    private fun File.readLinesOrEmpty(): List<String> =
        if (isFile) runCatching { readLines() }
            .getOrDefault(emptyList())
        else emptyList()
}
