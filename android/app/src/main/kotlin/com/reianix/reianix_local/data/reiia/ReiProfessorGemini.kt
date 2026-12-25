package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Professor Gemini (teste, ordem Reinan 2026-12-25): segundo
 * cerebro SO no build reiTest e so no aparelho dele, pra
 * treinar o Rei por destilacao e depois remover a API.
 * Chave colada por ele em campo seguro local, nunca no
 * APK/repo/chat/log/exportacao. Baixa confianca do Rei ->
 * Gemini devolve interpretacao estruturada, Rei valida e
 * responde com o cerebro escrito. Cota/erro/sem internet
 * cai pro local com motivo honesto. Sem ML Kit.
 */
object ReiProfessorGeminiToggle {
    private val _ligado = MutableStateFlow(false)
    val ligado: StateFlow<Boolean> = _ligado.asStateFlow()
    private val _status = MutableStateFlow("desligado")
    val status: StateFlow<String> = _status.asStateFlow()
    @Volatile var chave: String = ""
    @Volatile var licoes: List<String> = emptyList()
    fun definir(valor: Boolean) { _ligado.value = valor }
    fun definirStatus(valor: String) { _status.value = valor }
    fun ativo(buildType: String = BuildConfig.BUILD_TYPE): Boolean =
        buildType == "reiTest" && _ligado.value && chave.isNotBlank()
    fun registrarLicao(licao: String) {
        licoes = (licoes + licao).takeLast(500)
    }
    fun exportarLicoes(): String = licoes.joinToString("\n")
}

data class ReiInterpretacao(
    val intencao: String,
    val entidade: String,
    val negacao: String,
    val quantidade: Int?,
    val fonte: String,
    val perguntaCanonica: String,
)

sealed interface ReiProfessorResultado {
    data class Ok(val interpretacao: ReiInterpretacao) :
        ReiProfessorResultado
    data class Falha(val motivo: String) : ReiProfessorResultado
}

object ReiProfessorGemini {
    /** Baixa confianca = resposta generica/recusa do local. */
    fun baixaConfianca(textoResposta: String): Boolean {
        val t = textoResposta.lowercase()
        return listOf(
            "não fechei", "nao fechei", "não entendi",
            "nao entendi", "não achei", "nao achei",
            "fora do meu assunto", "não consegui fechar",
            "nao consegui fechar", "me fala de outro jeito",
            "tenta de novo", "não sei te dizer",
        ).any { it in t }
    }

    fun deveConsultar(
        textoResposta: String,
        toggleAtivo: Boolean,
    ): Boolean = toggleAtivo && baixaConfianca(textoResposta)

    fun prompt(pergunta: String): String =
        "Você é professor de um assistente de animes. " +
            "Interprete a pergunta e responda SOMENTE JSON: " +
            "{\"intencao\":\"\",\"entidade\":\"\"," +
            "\"negacao\":\"\",\"quantidade\":null," +
            "\"fonte\":\"anilist|biblioteca|nenhuma\"," +
            "\"pergunta_canonica\":\"pergunta clara em " +
            "português que o assistente entenda\"}. " +
            "Pergunta: " + pergunta.take(500)

    fun parse(json: String): ReiInterpretacao? = runCatching {
        val limpo = json.substring(
            json.indexOf('{'), json.lastIndexOf('}') + 1,
        )
        val o = JSONObject(limpo)
        val canonica = o.optString("pergunta_canonica").trim()
        if (canonica.isBlank()) return null
        ReiInterpretacao(
            intencao = o.optString("intencao").take(80),
            entidade = o.optString("entidade").take(120),
            negacao = o.optString("negacao").take(80),
            quantidade = o.optInt("quantidade", -1)
                .takeIf { it in 1..8 },
            fonte = o.optString("fonte").take(20),
            perguntaCanonica = canonica.take(300),
        )
    }.getOrNull()

    fun licao(pergunta: String, i: ReiInterpretacao): String =
        JSONObject()
            .put("pergunta", pergunta.take(500))
            .put("intencao", i.intencao)
            .put("entidade", i.entidade)
            .put("negacao", i.negacao)
            .put("quantidade", i.quantidade ?: JSONObject.NULL)
            .put("fonte", i.fonte)
            .put("pergunta_canonica", i.perguntaCanonica)
            .toString()

    suspend fun consultar(
        pergunta: String,
        chave: String,
    ): ReiProfessorResultado = withContext(Dispatchers.IO) {
        if (chave.isBlank()) {
            return@withContext ReiProfessorResultado.Falha(
                "sem chave colada",
            )
        }
        runCatching {
            val url = URL(
                "https://generativelanguage.googleapis.com" +
                    "/v1beta/models/gemini-2.0-flash" +
                    ":generateContent",
            )
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 15000
            conn.readTimeout = 30000
            conn.doOutput = true
            conn.setRequestProperty(
                "Content-Type", "application/json",
            )
            conn.setRequestProperty("x-goog-api-key", chave)
            val body = JSONObject().put(
                "contents",
                org.json.JSONArray().put(
                    JSONObject().put(
                        "parts",
                        org.json.JSONArray().put(
                            JSONObject().put(
                                "text", prompt(pergunta),
                            ),
                        ),
                    ),
                ),
            ).toString()
            conn.outputStream.use {
                it.write(body.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val texto = (if (code in 200..299) {
                conn.inputStream
            } else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            when {
                code == 429 -> ReiProfessorResultado.Falha(
                    "cota do Gemini acabou por hoje",
                )
                code !in 200..299 ->
                    ReiProfessorResultado.Falha(
                        "Gemini respondeu erro $code",
                    )
                else -> {
                    val resposta = JSONObject(texto)
                        .optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text").orEmpty()
                    parse(resposta)?.let {
                        ReiProfessorResultado.Ok(it)
                    } ?: ReiProfessorResultado.Falha(
                        "professor não devolveu interpretação",
                    )
                }
            }
        }.getOrElse {
            ReiProfessorResultado.Falha(
                "sem internet ou professor não respondeu",
            )
        }
    }
}
