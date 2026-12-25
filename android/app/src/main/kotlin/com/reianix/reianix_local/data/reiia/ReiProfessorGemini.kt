package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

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
    @Volatile var diagnosticos: List<String> = emptyList()
    /** Persistencia imediata (prefs privadas, so licoes,
     * nunca chave/diagnostico). Registrado pela UI reiTest;
     * sem ele, memoria apenas. 10708 perdia licao se o app
     * fechasse antes de Exportar. */
    @Volatile var persistirLicoes: ((List<String>) -> Unit)? =
        null
    fun definir(valor: Boolean) { _ligado.value = valor }
    fun definirStatus(valor: String) { _status.value = valor }
    fun ativo(buildType: String = BuildConfig.BUILD_TYPE): Boolean =
        buildType == "reiTest" && _ligado.value && chave.isNotBlank()
    fun registrarLicao(licao: String) {
        val limpa = licao.trim()
        if (limpa.isBlank() || limpa in licoes) return
        licoes = (licoes + limpa).takeLast(2000)
        runCatching { persistirLicoes?.invoke(licoes) }
    }
    /** Recarrega do aparelho: dedup exata e separa
     * diagnosticos que a versao antiga misturava nas
     * licoes ao exportar. Acumula todas, nao so a conversa
     * atual. */
    fun carregarLicoes(linhas: List<String>) {
        val unicas = linhas.map { it.trim() }
            .filter { it.isNotBlank() }.distinct()
        licoes = unicas.filterNot {
            "\"diagnostico_professor\"" in it
        }.takeLast(2000)
        diagnosticos = unicas.filter {
            "\"diagnostico_professor\"" in it
        }.takeLast(100)
    }
    fun registrarDiagnostico(diag: String) {
        diagnosticos = (diagnosticos + diag).takeLast(100)
    }
    fun exportarLicoes(): String =
        (licoes.distinct() + diagnosticos.distinct())
            .joinToString("\n")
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
    // 10708 no A15: 3.8-flash levou 58-63s e timeout de
    // 90s; 3.5-flash-lite respondeu em 3,1s. Rapido
    // primeiro, forte so de reserva com teto curto.
    val MODELOS: List<String> = listOf(
        "gemini-3.5-flash-lite",
        "gemini-3.8-flash",
    )

    const val TIMEOUT_CONECTAR_MS = 10000
    const val TIMEOUT_LER_MS = 25000
    fun timeoutLerMs(modelo: String): Int =
        if ("lite" in modelo) 25000 else 40000

    fun urlModelo(modelo: String): String =
        "https://generativelanguage.googleapis.com" +
            "/v1beta/models/" + modelo + ":generateContent"

    fun sanitizarChave(chave: String): String =
        chave.filterNot { it.isWhitespace() }

    fun redigir(texto: String, chave: String): String {
        val limpa = sanitizarChave(chave)
        return if (limpa.isBlank()) texto
        else texto.replace(limpa, "[chave oculta]")
    }

    fun motivoErro(
        code: Int,
        modelo: String,
        detalhe: String = "",
        chave: String = "",
    ): String {
        val extra = redigir(detalhe.trim(), chave)
            .take(160).takeIf { it.isNotBlank() }
            ?.let { " Detalhe do Google: $it" }.orEmpty()
        return when (code) {
            404 -> "modelo $modelo não existe ou foi " +
                "desligado pelo Google (erro 404); não é " +
                "problema da sua chave.$extra"
            400 -> if ("API key not valid" in detalhe) {
                "o Google recusou a chave colada " +
                    "(erro 400, modelo $modelo).$extra"
            } else {
                "o Google recusou o pedido enviado " +
                    "(erro 400, modelo $modelo).$extra"
            }
            403 -> "chave sem permissão ou projeto " +
                "restrito no Google (erro 403, " +
                "modelo $modelo).$extra"
            429 -> "limite de uso do Gemini atingido " +
                "agora (erro 429, modelo $modelo); " +
                "pode ser por minuto ou por dia.$extra"
            500, 502, 503, 504 -> "servidor do Google " +
                "falhou ou está sobrecarregado " +
                "(erro $code, modelo $modelo).$extra"
            else -> "Gemini respondeu erro $code no " +
                "modelo $modelo.$extra"
        }
    }

    /** Motivo EXATO de excecao, nunca generico. */
    fun motivoExcecao(
        e: Throwable,
        modelo: String,
        segundos: Long,
        chave: String = "",
    ): String {
        val detalhe = redigir(
            e.message.orEmpty().trim(), chave,
        ).take(120).takeIf { it.isNotBlank() }
            ?.let { " ($it)" }.orEmpty()
        return when (e) {
            is SocketTimeoutException ->
                "tempo esgotado após ${segundos}s " +
                    "esperando o modelo $modelo responder" +
                    detalhe
            is UnknownHostException ->
                "sem internet ou DNS não resolveu o " +
                    "endereço do Google (modelo $modelo)" +
                    detalhe
            is SSLException ->
                "falha de conexão segura (SSL) com o " +
                    "Google (modelo $modelo)$detalhe"
            is ConnectException ->
                "não conseguiu conectar no Google " +
                    "(modelo $modelo)$detalhe"
            is IOException ->
                "falha de rede ${e.javaClass.simpleName} " +
                    "falando com o Google " +
                    "(modelo $modelo)$detalhe"
            else ->
                "erro inesperado ${e.javaClass.simpleName} " +
                    "no professor (modelo $modelo)$detalhe"
        }
    }

    /** Fallback so onde outro modelo pode resolver. */
    fun deveTentarProximo(code: Int): Boolean =
        code in setOf(404, 429, 500, 502, 503, 504, -1)

    /**
     * Payload montado SO com JSONObject/JSONArray.
     * 10707: concatenacao manual esquecia o } da raiz e o
     * Google recusava com HTTP 400 Invalid JSON payload.
     * Nunca voltar a montar JSON com texto do usuario ou
     * contexto na mao.
     */
    /** Surrogate solitario (emoji cortado no take) vira �. */
    fun sanitizarTexto(v: String): String = buildString {
        var i = 0
        while (i < v.length) {
            val c = v[i]
            when {
                c.isHighSurrogate() &&
                    i + 1 < v.length &&
                    v[i + 1].isLowSurrogate() -> {
                    append(c); append(v[i + 1]); i += 2
                }
                c.isHighSurrogate() ||
                    c.isLowSurrogate() -> {
                    append('\uFFFD'); i++
                }
                else -> { append(c); i++ }
            }
        }
    }

    fun payloadTexto(
        promptTexto: String,
        systemInstruction: String = "",
    ): String {
        val raiz = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put(
                                    "text",
                                    sanitizarTexto(promptTexto),
                                ),
                            ),
                        ),
                ),
            )
            .put(
                "generationConfig",
                JSONObject()
                    .put("maxOutputTokens", 1024)
                    .put(
                        "thinkingConfig",
                        JSONObject().put(
                            "thinkingLevel", "low",
                        ),
                    ),
            )
        if (systemInstruction.isNotBlank()) {
            raiz.put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(
                        JSONObject().put(
                            "text",
                            sanitizarTexto(
                                systemInstruction,
                            ),
                        ),
                    ),
                ),
            )
        }
        return raiz.toString()
    }

    fun diagnostico(
        modelo: String,
        code: Int,
        tempoMs: Long,
        detalhe: String,
        chave: String = "",
    ): String = JSONObject()
        .put("diagnostico_professor", true)
        .put("modelo", modelo)
        .put("http", code)
        .put("tempo_ms", tempoMs)
        .put(
            "detalhe",
            redigir(detalhe.take(240), chave),
        )
        .toString()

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

    fun sistemaControle(): String =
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
            "sem o dado, diga exatamente o que falta. " +
            "Quando couber, termine com uma perguntinha " +
            "curta oferecendo o proximo passo. " +
            "Nunca invente tela, botao ou configuracao " +
            "do ReiAnix que nao esteja nos dados; sem " +
            "confirmar, diga que nao confirma esse " +
            "caminho no app. Nao prometa salvar, marcar, " +
            "trocar audio/legenda nem apagar: nesta fase " +
            "voce conversa e consulta, quem toca e o " +
            "usuario. Hora e data so dos dados locais, " +
            "nunca chutadas."

    fun contextoControle(
        pergunta: String,
        historico: String,
        respostaLocal: String,
        cartoes: String,
    ): String =
        "Histórico recente:\n" + historico.take(1800) +
            "\nResposta local (apoio, pode estar errada): " +
            respostaLocal.take(1200) +
            "\nCartões já buscados: " + cartoes.take(600) +
            "\nPergunta do usuário: " + pergunta.take(500)

    fun promptControle(
        pergunta: String,
        historico: String,
        respostaLocal: String,
        cartoes: String,
    ): String = sistemaControle() + "\n" +
        contextoControle(
            pergunta, historico, respostaLocal, cartoes,
        )

    fun parseResposta(bruto: String): String? {
        val limpo = bruto.trim()
            .removePrefix("```").trim()
            .removeSuffix("```").trim()
        return limpo.takeIf { it.isNotBlank() }?.take(4000)
    }

    fun licaoResposta(pergunta: String, resposta: String): String =
        JSONObject()
            .put("pergunta", pergunta.take(500))
            .put("resposta_professor", resposta.take(2000))
            .toString()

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

    fun licao(pergunta: String, i: ReiInterpretacao): String =
        JSONObject()
            .put("pergunta", pergunta.take(500))
            .put("intencao", i.intencao)
            .put("entidade", i.entidade)
            .put("negacao", i.negacao)
            .put(
                "quantidade",
                i.quantidade ?: JSONObject.NULL,
            )
            .put("fonte", i.fonte)
            .put("pergunta_canonica", i.perguntaCanonica)
            .toString()

    internal data class Tentativa(
        val code: Int,
        val resultado: ReiProfessorResposta,
        val diagnostico: String = "",
    )

    private fun gerarNoModelo(
        promptTexto: String,
        chaveBruta: String,
        modelo: String,
        systemInstruction: String = "",
    ): Tentativa {
        val chave = sanitizarChave(chaveBruta)
        val inicio = System.currentTimeMillis()
        fun tempo() = System.currentTimeMillis() - inicio
        return try {
            val conn = URL(urlModelo(modelo))
                .openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = TIMEOUT_CONECTAR_MS
            conn.readTimeout = timeoutLerMs(modelo)
            conn.doOutput = true
            conn.setRequestProperty(
                "Content-Type",
                "application/json; charset=utf-8",
            )
            // Chave so no cabecalho, nunca na URL/log.
            conn.setRequestProperty("x-goog-api-key", chave)
            conn.outputStream.use {
                it.write(
                    payloadTexto(
                        promptTexto, systemInstruction,
                    )
                        .toByteArray(Charsets.UTF_8),
                )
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
                val motivo = motivoErro(
                    code, modelo, detalhe, chave,
                )
                Tentativa(
                    code,
                    ReiProfessorResposta.Falha(motivo),
                    diagnostico(
                        modelo, code, tempo(), motivo, chave,
                    ),
                )
            } else {
                val candidato = JSONObject(texto)
                    .optJSONArray("candidates")
                    ?.optJSONObject(0)
                val partes = candidato
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                val resposta = buildString {
                    if (partes != null) {
                        for (i in 0 until partes.length()) {
                            append(
                                partes.optJSONObject(i)
                                    ?.optString("text")
                                    .orEmpty(),
                            )
                        }
                    }
                }
                val fim = candidato
                    ?.optString("finishReason").orEmpty()
                if (resposta.isBlank()) {
                    val motivo = "professor devolveu " +
                        "resposta vazia (modelo $modelo" +
                        (if (fim.isNotBlank()) {
                            ", fim: $fim"
                        } else "") + ")"
                    Tentativa(
                        code,
                        ReiProfessorResposta.Falha(motivo),
                        diagnostico(
                            modelo, code, tempo(),
                            motivo, chave,
                        ),
                    )
                } else {
                    Tentativa(
                        code,
                        ReiProfessorResposta.Ok(resposta),
                        diagnostico(
                            modelo, code, tempo(),
                            "ok", chave,
                        ),
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val motivo = motivoExcecao(
                e, modelo, tempo() / 1000, chave,
            )
            Tentativa(
                -1,
                ReiProfessorResposta.Falha(motivo),
                diagnostico(
                    modelo, -1, tempo(),
                    e.javaClass.simpleName + ": " + motivo,
                    chave,
                ),
            )
        }
    }

    private fun listarModeloDisponivel(
        chaveBruta: String,
    ): String? {
        val chave = sanitizarChave(chaveBruta)
        return try {
            val conn = URL(
                "https://generativelanguage.googleapis.com" +
                    "/v1beta/models",
            ).openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = TIMEOUT_CONECTAR_MS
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ReiProfessorGeminiToggle.registrarDiagnostico(
                diagnostico(
                    "lista-modelos", -1, 0,
                    e.javaClass.simpleName, chave,
                ),
            )
            null
        }
    }

    /**
     * Loop de fallback testavel: timeout/excecao/404/429/
     * 5xx tentam o proximo modelo vivo; 400/403 param na
     * hora (outro modelo nao conserta chave/pedido).
     */
    internal fun gerarComTentativas(
        modelos: List<String>,
        tentar: (String) -> Tentativa,
        aoDiagnosticar: (String) -> Unit = {},
    ): ReiProfessorResposta {
        var ultima: ReiProfessorResposta.Falha? = null
        val tentativas = mutableListOf<String>()
        for (modelo in modelos) {
            val t = tentar(modelo)
            if (t.diagnostico.isNotBlank()) {
                aoDiagnosticar(t.diagnostico)
            }
            when (val r = t.resultado) {
                is ReiProfessorResposta.Ok -> return r
                is ReiProfessorResposta.Falha -> {
                    tentativas += modelo + " -> " +
                        if (t.code == -1) {
                            "exceção"
                        } else "HTTP " + t.code
                    ultima = r
                    if (!deveTentarProximo(t.code)) {
                        return r
                    }
                }
            }
        }
        val base = ultima?.motivo
            ?: "professor não respondeu"
        return ReiProfessorResposta.Falha(
            base + " Tentativas: " +
                tentativas.joinToString("; ") + ".",
        )
    }

    private suspend fun gerar(
        promptTexto: String,
        chave: String,
        systemInstruction: String = "",
    ): ReiProfessorResposta = withContext(Dispatchers.IO) {
        if (sanitizarChave(chave).isBlank()) {
            return@withContext ReiProfessorResposta.Falha(
                "sem chave colada",
            )
        }
        ReiProfessorGeminiToggle.definirStatus(
            "Gemini pensando…",
        )
        val r = gerarComTentativas(
            MODELOS,
            tentar = { modelo ->
                gerarNoModelo(
                    promptTexto, chave, modelo,
                    systemInstruction,
                )
            },
            aoDiagnosticar = {
                ReiProfessorGeminiToggle
                    .registrarDiagnostico(it)
            },
        )
        // Todos vivos deram 404: pergunta ao Google quais
        // modelos existem pra esta chave e tenta um novo.
        if (r is ReiProfessorResposta.Falha &&
            "erro 404" in r.motivo
        ) {
            val daLista = listarModeloDisponivel(chave)
            if (daLista != null && daLista !in MODELOS) {
                val t = gerarNoModelo(
                    promptTexto, chave, daLista,
                    systemInstruction,
                )
                if (t.diagnostico.isNotBlank()) {
                    ReiProfessorGeminiToggle
                        .registrarDiagnostico(t.diagnostico)
                }
                return@withContext t.resultado
            }
        }
        r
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
            contextoControle(
                pergunta, historico, respostaLocal, cartoes,
            ),
            chave,
            sistemaControle(),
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
