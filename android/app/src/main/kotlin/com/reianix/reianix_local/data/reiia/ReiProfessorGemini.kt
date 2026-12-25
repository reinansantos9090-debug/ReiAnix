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
 * APK/repo/chat/log/exportacao. ORDEM Reinan 2026-12-25:
 * ligado, o Gemini ASSUME o controle da resposta de teste
 * (responde como Rei, resposta local entra so como dado de
 * apoio); desligado/sem chave, Rei local identico. Licoes
 * pergunta+resposta exportaveis pra destilacao, sem chave.
 * Cota/erro/sem internet cai pro local com motivo honesto.
 * Sem ML Kit.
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

sealed interface ReiProfessorResposta {
    data class Ok(val texto: String) : ReiProfessorResposta
    data class Falha(val motivo: String) : ReiProfessorResposta
}

object ReiProfessorGemini {
    /**
     * Modelos validos conferidos na doc oficial Google AI em
     * 2026-12-25: gemini-2.0-flash esta DESLIGADO (shut down)
     * e respondia 404 no aparelho do Reinan. Primario estavel
     * com faixa gratis; fallbacks estaveis se um der 404.
     * Fonte: ai.google.dev/gemini-api/docs/models
     */
    val MODELOS: List<String> = listOf(
        "gemini-3.8-flash",
        "gemini-3.6-flash",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash-lite",
    )

    fun urlModelo(modelo: String): String =
        "https://generativelanguage.googleapis.com" +
            "/v1beta/models/" + modelo + ":generateContent"

    fun motivoErro(
        code: Int,
        modelo: String,
        detalhe: String = "",
    ): String {
        val extra = detalhe.trim().take(160)
            .takeIf { it.isNotBlank() }
            ?.let { " Detalhe do Google: $it" }.orEmpty()
        return when (code) {
            404 -> "modelo $modelo não existe ou foi " +
                "desligado pelo Google (erro 404); não é " +
                "problema da sua chave.$extra"
            400, 403 -> "o Google recusou a chave ou o " +
                "pedido (erro $code) no modelo $modelo.$extra"
            429 -> "cota do Gemini acabou por hoje " +
                "(erro 429, modelo $modelo).$extra"
            else -> "Gemini respondeu erro $code no " +
                "modelo $modelo.$extra"
        }
    }

    /** Escolhe modelo flash de texto da lista oficial. */
    fun escolherModeloDaLista(json: String): String? {
        val nomes = Regex(
            """"name"\s*:\s*"models/([^"]+)"""",
        ).findAll(json).map { it.groupValues[1] }.toList()
        val metodos = Regex(
            """"supportedGenerationMethods"\s*:\s*\[([^]]*)]""",
        ).findAll(json).map { it.groupValues[1] }.toList()
        val candidatos = nomes.filterIndexed { i, nome ->
            "flash" in nome &&
                listOf(
                    "image", "tts", "live", "audio",
                    "embedding", "preview",
                ).none { it in nome } &&
                (metodos.getOrNull(i)
                    ?.contains("generateContent") ?: true)
        }
        return MODELOS.firstOrNull { it in candidatos }
            ?: candidatos.firstOrNull()
    }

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

    /** Ligado = assume TODA resposta, nao so baixa confianca. */
    fun deveAssumir(toggleAtivo: Boolean): Boolean = toggleAtivo

    fun promptControle(
        pergunta: String,
        historico: String,
        respostaLocal: String,
        cartoes: String,
    ): String =
        "Você é o Rei, mascote e assistente virtual do " +
            "ReiAnix, criado pela equipe do Reinan. Responda " +
            "direto ao usuário, em português brasileiro " +
            "natural, curto e completo, sem frase cortada e " +
            "sem dizer que é Gemini, professor ou IA externa. " +
            "Você consegue: conversar sobre animes, recomendar " +
            "e comparar, explicar sinopse/personagem/gênero, " +
            "ler a biblioteca local do usuário, buscar no " +
            "AniList e no Kitsu, ler nota, reviews, fórum e " +
            "feed da comunidade do AniList, lembrar fatos com " +
            "permissão e fazer contas de episódios/tempo. " +
            "Use a resposta local e os cartões abaixo só como " +
            "dado de apoio: se ela recusar, disser que não " +
            "entendeu ou estiver errada, corrija e responda " +
            "você mesmo. Nunca invente nota, episódio ou dado " +
            "da biblioteca que não esteja nos dados abaixo; " +
            "sem o dado, diga exatamente o que falta.\n" +
            "Histórico recente:\n" + historico.take(1800) +
            "\nResposta local (apoio, pode estar errada): " +
            respostaLocal.take(1200) +
            "\nCartões já buscados: " + cartoes.take(600) +
            "\nPergunta do usuário: " + pergunta.take(500)

    fun parseResposta(bruto: String): String? {
        val limpo = bruto.trim()
            .removePrefix("```").trim()
            .removeSuffix("```").trim()
        return limpo.takeIf { it.isNotBlank() }?.take(4000)
    }

    fun licaoResposta(pergunta: String, resposta: String): String =
        "{\"pergunta\":\"" + esc(pergunta.take(500)) +
            "\",\"resposta_professor\":\"" +
            esc(resposta.take(2000)) + "\"}"

    fun prompt(pergunta: String): String =
        "Você é professor de um assistente de animes. " +
            "Interprete a pergunta e responda SOMENTE JSON: " +
            "{\"intencao\":\"\",\"entidade\":\"\"," +
            "\"negacao\":\"\",\"quantidade\":null," +
            "\"fonte\":\"anilist|biblioteca|nenhuma\"," +
            "\"pergunta_canonica\":\"pergunta clara em " +
            "português que o assistente entenda\"}. " +
            "Pergunta: " + pergunta.take(500)

    private fun campo(json: String, nome: String): String {
        val chave = "\"" + nome + "\""
        val i = json.indexOf(chave)
        if (i < 0) return ""
        val dois = json.indexOf(':', i + chave.length)
        if (dois < 0) return ""
        val abre = json.indexOf('"', dois)
        if (abre < 0) return ""
        val sb = StringBuilder()
        var j = abre + 1
        while (j < json.length) {
            val c = json[j]
            if (c == '\\' && j + 1 < json.length) {
                sb.append(json[j + 1]); j += 2
            } else if (c == '"') {
                return sb.toString()
            } else { sb.append(c); j++ }
        }
        return ""
    }

    fun parse(json: String): ReiInterpretacao? {
        val canonica = campo(json, "pergunta_canonica").trim()
        if (canonica.isBlank()) return null
        val qtd = json.substringAfter("\"quantidade\"", "")
            .substringAfter(':', "")
            .trimStart().takeWhile { it.isDigit() }
            .toIntOrNull()
        return ReiInterpretacao(
            intencao = campo(json, "intencao").take(80),
            entidade = campo(json, "entidade").take(120),
            negacao = campo(json, "negacao").take(80),
            quantidade = qtd?.takeIf { it in 1..8 },
            fonte = campo(json, "fonte").take(20),
            perguntaCanonica = canonica.take(300),
        )
    }

    private fun esc(v: String): String = v
        .replace("\\", "\\\\").replace("\"", "\\\"")
        .replace("\n", " ")

    fun licao(pergunta: String, i: ReiInterpretacao): String =
        "{\"pergunta\":\"" + esc(pergunta.take(500)) +
            "\",\"intencao\":\"" + esc(i.intencao) +
            "\",\"entidade\":\"" + esc(i.entidade) +
            "\",\"negacao\":\"" + esc(i.negacao) +
            "\",\"quantidade\":" + (i.quantidade ?: "null") +
            ",\"fonte\":\"" + esc(i.fonte) +
            "\",\"pergunta_canonica\":\"" +
            esc(i.perguntaCanonica) + "\"}"

    private data class Tentativa(
        val code: Int,
        val resultado: ReiProfessorResposta,
    )

    private fun gerarNoModelo(
        promptTexto: String,
        chave: String,
        modelo: String,
    ): Tentativa {
        val conn = URL(urlModelo(modelo))
            .openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.doOutput = true
        conn.setRequestProperty(
            "Content-Type", "application/json",
        )
        // Chave so no cabecalho, nunca na URL/log.
        conn.setRequestProperty("x-goog-api-key", chave)
        val body = JSONObject().put(
            "contents",
            org.json.JSONArray().put(
                JSONObject().put(
                    "parts",
                    org.json.JSONArray().put(
                        JSONObject().put(
                            "text", promptTexto,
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
        if (code !in 200..299) {
            val detalhe = runCatching {
                JSONObject(texto)
                    .optJSONObject("error")
                    ?.optString("message").orEmpty()
            }.getOrDefault("")
            return Tentativa(
                code,
                ReiProfessorResposta.Falha(
                    motivoErro(code, modelo, detalhe),
                ),
            )
        }
        val resposta = JSONObject(texto)
            .optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?.optJSONObject(0)
            ?.optString("text").orEmpty()
        return Tentativa(
            code,
            if (resposta.isBlank()) {
                ReiProfessorResposta.Falha(
                    "professor não devolveu resposta " +
                        "(modelo $modelo)",
                )
            } else ReiProfessorResposta.Ok(resposta),
        )
    }

    private fun listarModeloDisponivel(
        chave: String,
    ): String? = runCatching {
        val conn = URL(
            "https://generativelanguage.googleapis.com" +
                "/v1beta/models",
        ).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15000
        conn.readTimeout = 30000
        conn.setRequestProperty("x-goog-api-key", chave)
        if (conn.responseCode !in 200..299) {
            null
        } else {
            escolherModeloDaLista(
                conn.inputStream.bufferedReader()
                    .readText(),
            )
        }
    }.getOrNull()

    private suspend fun gerar(
        promptTexto: String,
        chave: String,
    ): ReiProfessorResposta = withContext(Dispatchers.IO) {
        if (chave.isBlank()) {
            return@withContext ReiProfessorResposta.Falha(
                "sem chave colada",
            )
        }
        runCatching {
            var ultima: ReiProfessorResposta =
                ReiProfessorResposta.Falha(
                    "professor não respondeu",
                )
            // 404 = modelo desligado/inexistente: tenta o
            // proximo modelo valido, sem culpar a chave.
            for (modelo in MODELOS) {
                val t = gerarNoModelo(
                    promptTexto, chave, modelo,
                )
                if (t.code != 404) {
                    return@runCatching t.resultado
                }
                ultima = t.resultado
            }
            // Todos conhecidos deram 404: pergunta ao Google
            // quais modelos existem pra esta chave.
            val daLista = listarModeloDisponivel(chave)
            if (daLista != null && daLista !in MODELOS) {
                return@runCatching gerarNoModelo(
                    promptTexto, chave, daLista,
                ).resultado
            }
            ultima
        }.getOrElse {
            ReiProfessorResposta.Falha(
                "sem internet ou professor não respondeu",
            )
        }
    }

    suspend fun consultar(
        pergunta: String,
        chave: String,
    ): ReiProfessorResultado =
        when (val r = gerar(prompt(pergunta), chave)) {
            is ReiProfessorResposta.Falha ->
                ReiProfessorResultado.Falha(r.motivo)
            is ReiProfessorResposta.Ok -> parse(r.texto)?.let {
                ReiProfessorResultado.Ok(it)
            } ?: ReiProfessorResultado.Falha(
                "professor não devolveu interpretação",
            )
        }

    /** Gemini no controle: texto final e dele, como Rei. */
    suspend fun responderControle(
        pergunta: String,
        historico: String,
        respostaLocal: String,
        cartoes: String,
        chave: String,
    ): ReiProfessorResposta =
        when (val r = gerar(
            promptControle(
                pergunta, historico, respostaLocal, cartoes,
            ),
            chave,
        )) {
            is ReiProfessorResposta.Falha -> r
            is ReiProfessorResposta.Ok ->
                parseResposta(r.texto)?.let {
                    ReiProfessorResposta.Ok(it)
                } ?: ReiProfessorResposta.Falha(
                    "professor não devolveu resposta",
                )
        }

}
