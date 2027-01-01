package com.reianix.reianix_local.data.reiia

import android.util.Log
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * Cerebro online do Rei (desenho aprovado pelo
 * Reinan, 2026-12-27): corrida de provedores
 * gratuitos chamados direto do celular, sem conta,
 * sem chave no APK e sem pagar nunca — Kilo,
 * BlockRun e OVHcloud largam juntos/escalonados,
 * o primeiro delta.content não vazio vence e os
 * perdedores sao cancelados (disconnect). Limite
 * e por IP de cada aparelho, entao mil usuarios
 * não dividem uma cota central unica. So modelos
 * da whitelist gratuita entram; nunca vai
 * Authorization nem X-PAYMENT, e 402 e falha do
 * candidato (nunca pagamento).
 *
 * Privacidade: sai do aparelho a pergunta atual,
 * contexto minimo de conversa e, quando a pergunta
 * precisa, resumo curto do dado/card que a
 * ferramenta local/AniList/Kitsu achou.
 * Historico inteiro, biblioteca inteira, memorias
 * salvas, caminho local e id nunca sao enviados.
 * Os provedores gratis podem registrar o prompt;
 * issó fica na politica do app.
 *
 * Orcamento do turno: 16s no maximo incluindo o
 * retry automatico de prompt curto girando os
 * provedores (pesquisa tem teto proprio antes;
 * turno simples igual ao multi, build 10852).
 * Vazio/429/402/400/404 = falha daquele candidato,
 * com cooldown em memoria: 402 pausa o modelo
 * por 30min e o provedor só por 3min (nunca
 * pagar; irmao do mesmo provedor volta logo),
 * 429/403 pausam só o modelo respeitando
 * Retry-After.
 * Se tudo falhar, devolve null com o motivo curto
 * nomeando os provedores em lastFailureReason,
 * sem template local fingir resposta online.
 * Nunca mostra vazio nem o raciocinio
 * (reasoning_content e ignorado no parse).
 */
@OptIn(InternalCoroutinesApi::class)
object ReiKiloClient {

    const val ENDPOINT_KILO =
        "https://ai-gateway.kilo.ai/api/v1/chat/completions"
    const val ENDPOINT_BLOCKRUN =
        "https://blockrun.ai/api/v1/chat/completions"
    const val ENDPOINT_OVH =
        "https://oai.endpoints.kepler.ai.cloud.ovh.net" +
            "/v1/chat/completions"

    const val PROVEDOR_KILO = "Kilo"
    const val PROVEDOR_BLOCKRUN = "BlockRun"
    const val PROVEDOR_OVH = "OVHcloud"
    const val ENDPOINT_CLOUDFLARE =
        "https://rei-proxy.reinansantos9090" +
            ".workers.dev/"
    const val PROVEDOR_CLOUDFLARE = "Cloudflare"
    // Workers AI modelo pequeno via Worker
    // rei-proxy (2026-12-30): cota diaria
    // compartilhada, reserva atras da corrida.
    val CLOUDFLARE_MODELS: List<String> = listOf(
        "@cf/meta/llama-3.1-8b-instruct-fast",
        "@cf/meta/llama-4-scout-17b-16e-instruct",
        // Gemma 4 via chave no Worker
        "gemma-4",
    )

    /**
     * Rotacao de modelos gratis testados em pt-BR,
     * rapidos primeiro: nemotron lightning respondeu
     * bem em pt-BR ao vivo; kilo-auto/free e flint
     * devolveram 429 rapido no print 10800, entao
     * entram como reserva na mesma corrida, não como
     * porteiros do turno.
     */
    val MODELS: List<String> = listOf(
        "nvidia/nemotron-3.5-lightning:free",
        "liquid/lfm-3-1.7b:free",
        "kilo-auto/free",
        "recursive/flint-v1.1:free",
    )

    /** BlockRun gratis provado sem Authorization
     * (pesquisa 2026-12-27); reroute possivel do
     * provedor não muda a whitelist pedida. */
    val BLOCKRUN_MODELS: List<String> = listOf(
        "nvidia/nemotron-3.5-lightning",
        "poolside/laguna-xs-2.1",
        "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning",
        "nvidia/minimax-m3.1-flash",
    )

    /** OVHcloud gratis sem Authorization, limite
     * de 2/min/IP/modelo: rotaciona o modelo a
     * cada corrida para não bater sempre no mesmo. */
    val OVH_MODELS: List<String> = listOf(
        "Mistral-Small-3.2-24B-Instruct-2506",
        "Meta-Llama-3_3-70B-Instruct",
        "Qwen3.8-27B",
        // Reasoning por ultimo (QA B5): pensa
        // antes de falar, fora da frente.
        "gpt-oss-20b",
    )

    /** Candidato da corrida: provedor + endpoint +
     * modelo + atrasó de largada. So entra na rede
     * se estiver na whitelist gratuita. */
    data class Candidato(
        val provedor: String,
        val endpoint: String,
        val model: String,
        val delayMs: Long,
    )

    fun candidatoPermitido(c: Candidato): Boolean =
        when (c.provedor) {
            PROVEDOR_KILO ->
                c.endpoint == ENDPOINT_KILO &&
                    c.model in MODELS
            PROVEDOR_BLOCKRUN ->
                c.endpoint == ENDPOINT_BLOCKRUN &&
                    c.model in BLOCKRUN_MODELS
            PROVEDOR_OVH ->
                c.endpoint == ENDPOINT_OVH &&
                    c.model in OVH_MODELS
            PROVEDOR_CLOUDFLARE ->
                c.endpoint == ENDPOINT_CLOUDFLARE &&
                    c.model in CLOUDFLARE_MODELS
            else -> false
        }

    private val ovhRotacao = AtomicInteger(0)

    /** Proximo modelo OVH da rotacao (indice). */
    fun proximoIndiceOvh(): Int =
        Math.floorMod(
            ovhRotacao.getAndIncrement(),
            OVH_MODELS.size,
        )

    // OVH larga JUNTO com a frente (2026-12-28,
    // demora >30s em pergunta simples): esperar
    // 2,5s pra terceira perna só somava latencia;
    // a rotacao de modelo segura o limite
    // 2/min/IP/modelo do OVH.
    const val OVH_DELAY_MS = 0L

    /**
     * Ordem da corrida (2026-12-28, QA B3/B5):
     * hedge maximo 3 largando juntos, um por
     * provedor e nenhum reasoning na frente —
     * Kilo liquid 1.7b, BlockRun laguna-xs e OVH
     * rotacionado. Reservas reais escalonadas de
     * 1,2s em 1,2s (nemotron dos dois, kilo-auto,
     * minimax-flash, flint) e reasoning
     * (nano-omni) por ultimo; reserva tambem
     * larga na hora se a frente falhar. Primeiro
     * parcial valido vence e aparece na tela;
     * perdedor cancelado não registra cooldown.
     * No retry a frente gira sem repetir a mesma
     * largada.
     * Slot OVH: primeiro modelo livre da rotacao
     * a partir do sorteado (mesma rotacao e delays);
     * sorteado em cooldown nao
     * esconde os outros 3 OVH livres. Todos
     * pausados, mantem o sorteado e o cooldown
     * decide em candidatosDisponiveis.
     */
    fun candidatosParaCorrida(
        retry: Boolean = false,
        ovhIndice: Int = proximoIndiceOvh(),
    ): List<Candidato> {
        fun kilo(model: String, delay: Long) =
            Candidato(
                PROVEDOR_KILO, ENDPOINT_KILO, model, delay,
            )
        fun block(model: String, delay: Long) =
            Candidato(
                PROVEDOR_BLOCKRUN, ENDPOINT_BLOCKRUN,
                model, delay,
            )
        fun cloudflare(model: String, delay: Long) =
            Candidato(
                PROVEDOR_CLOUDFLARE,
                ENDPOINT_CLOUDFLARE, model, delay,
            )
        val inicioOvh = Math.floorMod(
            ovhIndice, OVH_MODELS.size,
        )
        val ovhOrdenados = (0 until OVH_MODELS.size)
            .map { passo ->
                OVH_MODELS[
                    (inicioOvh + passo) %
                        OVH_MODELS.size
                ]
            }
        val modeloOvh = ovhOrdenados.firstOrNull {
            modelo ->
            !emCooldown(
                Candidato(
                    PROVEDOR_OVH, ENDPOINT_OVH,
                    modelo, OVH_DELAY_MS,
                ),
            )
        } ?: OVH_MODELS[inicioOvh]
        val ovh = Candidato(
            PROVEDOR_OVH, ENDPOINT_OVH,
            modeloOvh, OVH_DELAY_MS,
        )
        val outrosOvh = ovhOrdenados
            .filter { it != modeloOvh }
        fun ovhReserva(
            indice: Int,
            delay: Long,
        ) = Candidato(
            PROVEDOR_OVH, ENDPOINT_OVH,
            outrosOvh[indice], delay,
        )
        val lista = if (!retry) {
            listOf(
                kilo(MODELS[1], 0L),
                block(BLOCKRUN_MODELS[1], 0L),
                ovh,
                kilo(MODELS[0], 1_200L),
                cloudflare(CLOUDFLARE_MODELS[0], 2_400L),
                cloudflare(CLOUDFLARE_MODELS[1], 3_600L),
                cloudflare(CLOUDFLARE_MODELS[2], 4_800L),
                block(BLOCKRUN_MODELS[0], 6_000L),
                kilo(MODELS[2], 7_200L),
                block(BLOCKRUN_MODELS[3], 8_400L),
                kilo(MODELS[3], 9_600L),
                ovhReserva(0, 10_800L),
                ovhReserva(1, 12_000L),
                ovhReserva(2, 13_200L),
                block(BLOCKRUN_MODELS[2], 14_400L),
            )
        } else {
            listOf(
                block(BLOCKRUN_MODELS[3], 0L),
                kilo(MODELS[3], 0L),
                ovh,
                block(BLOCKRUN_MODELS[1], 1_200L),
                cloudflare(CLOUDFLARE_MODELS[0], 2_400L),
                cloudflare(CLOUDFLARE_MODELS[1], 3_600L),
                cloudflare(CLOUDFLARE_MODELS[2], 4_800L),
                kilo(MODELS[1], 6_000L),
                block(BLOCKRUN_MODELS[0], 7_200L),
                kilo(MODELS[0], 8_400L),
                kilo(MODELS[2], 9_600L),
                ovhReserva(0, 10_800L),
                ovhReserva(1, 12_000L),
                ovhReserva(2, 13_200L),
                block(BLOCKRUN_MODELS[2], 14_400L),
            )
        }
        return lista.filter { candidatoPermitido(it) }
    }

    // Cooldown em memoria: 402 pausa SO o
    // modelo por 30min e nunca vira pagamento;
    // irmao do mesmo provedor segue na corrida.
    // 429/403 pausam só o modelo respeitando
    // Retry-After; timeout/erro descansam curto.
    // Cancelado não registra.
    private val cooldownAteMs =
        ConcurrentHashMap<String, Long>()
    private val cooldownTipo =
        ConcurrentHashMap<String, TipoFalha>()

    private fun chaveCooldown(c: Candidato): String =
        c.provedor + "|" + c.model

    private fun chaveCooldownProvedor(
        c: Candidato,
    ): String = c.provedor + "|*"

    /**
     * Tipo estruturado da falha (rodada 3, QA):
     * cooldown decide por codigo/tipo, nunca por
     * substring do motivo (detalhe de erro com
     * "429" no texto não vira limite, "cancel"
     * dentro de outra palavra não apaga cooldown).
     * 302/403/5xx/rede tambem descansam.
     */
    enum class TipoFalha {
        CANCELADO, HTTP_402, HTTP_429, HTTP_403,
        HTTP_3XX, HTTP_5XX, HTTP_400_404,
        HTTP_OUTRO, TIMEOUT, REDE, VAZIO,
        ERRO_CORPO, TRUNCADO, INVALIDA,
        NAO_TEXTUAL, SEM_CANDIDATO,
    }

    /** Tipo pelo codigo HTTP, estruturado. */
    fun tipoHttp(code: Int): TipoFalha = when {
        code == 402 -> TipoFalha.HTTP_402
        code == 429 -> TipoFalha.HTTP_429
        code == 403 -> TipoFalha.HTTP_403
        code in 300..399 -> TipoFalha.HTTP_3XX
        code in 500..599 -> TipoFalha.HTTP_5XX
        code == 400 || code == 404 ->
            TipoFalha.HTTP_400_404
        else -> TipoFalha.HTTP_OUTRO
    }

    /** Duracao do cooldown pelo tipo, ou null
     * quando não descansa (cancelado incluso). */
    fun duracaoCooldownMs(tipo: TipoFalha): Long? =
        when (tipo) {
            TipoFalha.CANCELADO,
            TipoFalha.SEM_CANDIDATO,
            // Gate descartou a fala, nao e limite
            // do provedor: tentados/contaminados
            // ja excluem no turno; pausar entre
            // turnos so queimava a fila seguinte.
            TipoFalha.INVALIDA -> null
            // 30min só no modelo que deu 402:
            // nunca vira pagamento e irmao do
            // mesmo provedor segue livre.
            TipoFalha.HTTP_402 -> 1_800_000L
            TipoFalha.HTTP_429,
            TipoFalha.HTTP_403,
            TipoFalha.HTTP_3XX -> 60_000L
            TipoFalha.HTTP_5XX,
            TipoFalha.TIMEOUT -> 30_000L
            TipoFalha.HTTP_400_404,
            TipoFalha.HTTP_OUTRO,
            TipoFalha.REDE,
            TipoFalha.VAZIO,
            TipoFalha.ERRO_CORPO,
            TipoFalha.TRUNCADO,
            TipoFalha.NAO_TEXTUAL -> 15_000L
        }

    /**
     * Retry-After puro e testavel: segundos ou
     * data HTTP (RFC 1123), clamp 5s..15min pra
     * header absurdo não pausar nem de menos nem
     * pra sempre. Ausente/invalido = null e o
     * chamador mantem o padrao do tipo (60s).
     */
    fun parseRetryAfterMs(
        header: String?,
        agoraMs: Long = System.currentTimeMillis(),
    ): Long? {
        val limpo = header?.trim().orEmpty()
        if (limpo.isEmpty()) return null
        limpo.toLongOrNull()?.let { segundos ->
            return segundos.coerceIn(5L, 900L) *
                1_000L
        }
        val formato = SimpleDateFormat(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            Locale.US,
        ).apply {
            timeZone = TimeZone.getTimeZone("GMT")
            isLenient = false
        }
        val dataMs = runCatching {
            formato.parse(limpo)?.time
        }.getOrNull() ?: return null
        return (dataMs - agoraMs)
            .coerceIn(5_000L, 900_000L)
    }

    fun registrarCooldown(
        c: Candidato,
        tipo: TipoFalha,
        agoraMs: Long = System.currentTimeMillis(),
        retryAfterMs: Long? = null,
    ) {
        val base = duracaoCooldownMs(tipo)
            ?: return
        // Retry-After só manda em 429/403 (limite
        // com janela declarada). Em 402 header
        // curto nunca encurta os 30min do modelo.
        val duracao = if (
            (tipo == TipoFalha.HTTP_429 ||
                tipo == TipoFalha.HTTP_403) &&
            retryAfterMs != null
        ) {
            retryAfterMs.coerceIn(5_000L, 900_000L)
        } else {
            base
        }
        // So o modelo que falhou pausa; o
        // proximo, inclusive irmao, responde.
        val pausas = listOf(
            chaveCooldown(c) to duracao,
        )
        pausas.forEach { (chave, pausaMs) ->
            val novoAte = agoraMs + pausaMs
            val atualAte = cooldownAteMs[chave] ?: 0L
            cooldownAteMs.merge(
                chave, novoAte,
            ) { atual, novo -> maxOf(atual, novo) }
            // Tipo acompanha a pausa mais longa:
            // falha curta depois não apaga o tipo
            // do 402/429 vigente (o furo curto so
            // fura quem SO tem cooldown curto).
            if (novoAte >= atualAte) {
                cooldownTipo[chave] = tipo
            }
        }
    }

    fun emCooldown(
        c: Candidato,
        agoraMs: Long = System.currentTimeMillis(),
    ): Boolean =
        (cooldownAteMs[chaveCooldown(c)] ?: 0L) >
            agoraMs

    fun limparCooldowns() {
        cooldownAteMs.clear()
        cooldownTipo.clear()
    }

    /**
     * Tira da corrida quem esta em cooldown. Se
     * TODOS estiverem, 402/429/403 nunca sao
     * furados: devolve vazio e o turno falha
     * honesto sem martelar o limite. Mas qualquer
     * candidato que SO tenha cooldown curto
     * (timeout/vazio/400/rede, sem 402/429/403 no
     * modelo nem no provedor) pode ser tentado
     * antes de declarar vazio — o que libera mais
     * cedo entre esses, com largada imediata —
     * mesmo que um candidato em limite libere
     * antes dele.
     * Frente em cooldown não atrasa a reserva
     * (rodada 3, QA): os delays livres sao
     * rebaseados — o primeiro livre larga em 0 e
     * o escalonamento entre os livres fica.
     */
    fun candidatosDisponiveis(
        candidatos: List<Candidato>,
        agoraMs: Long = System.currentTimeMillis(),
    ): List<Candidato> {
        val livres = candidatos.filter {
            !emCooldown(it, agoraMs)
        }
        // Cooldown curto (timeout/vazio/rede)
        // nao some da corrida: entra como
        // reserva atras dos livres. Frente
        // livre vencendo rapido cancela antes
        // de largar; frente pendurada/falhando
        // nao deixa o turno sem modelo.
        // 402/429/403 nunca sao furados.
        fun furavel(c: Candidato): Boolean =
            emCooldown(c, agoraMs) &&
                cooldownTipo[chaveCooldown(c)]
                    ?.let {
                        it != TipoFalha.HTTP_402 &&
                            it != TipoFalha.HTTP_429 &&
                            it != TipoFalha.HTTP_403
                    } == true
        val furaveis = candidatos.filter {
            furavel(it)
        }.sortedBy {
            cooldownAteMs[chaveCooldown(it)] ?: 0L
        }
        if (livres.isEmpty()) {
            return furaveis.mapIndexed { i, c ->
                c.copy(delayMs = i * 1_200L)
            }
        }
        val base = livres.minOf { it.delayMs }
        val livresRebaseados = if (base == 0L) {
            livres
        } else {
            livres.map {
                it.copy(delayMs = it.delayMs - base)
            }
        }
        val ultimoDelay = livresRebaseados
            .maxOf { it.delayMs }
        return livresRebaseados +
            furaveis.mapIndexed { i, c ->
                c.copy(
                    delayMs = ultimoDelay +
                        (i + 1) * 1_200L,
                )
            }
    }

    /** Whitelist gratuita inteira: Kilo, BlockRun,
     * OVHcloud e Cloudflare. Toda reserva nova precisa
     * entrar aqui também, para o Brain não concluir que
     * todos os provedores estão indisponíveis quando
     * ainda há um modelo Cloudflare livre.
     */
    private fun todosDaWhitelist(): List<Candidato> =
        MODELS.map {
            Candidato(
                PROVEDOR_KILO, ENDPOINT_KILO, it, 0L,
            )
        } + BLOCKRUN_MODELS.map {
            Candidato(
                PROVEDOR_BLOCKRUN,
                ENDPOINT_BLOCKRUN, it, 0L,
            )
        } + OVH_MODELS.map {
            Candidato(
                PROVEDOR_OVH, ENDPOINT_OVH, it, 0L,
            )
        } + CLOUDFLARE_MODELS.map {
            Candidato(
                PROVEDOR_CLOUDFLARE,
                ENDPOINT_CLOUDFLARE, it, 0L,
            )
        }

    /**
     * true se algum modelo da whitelist INTEIRA
     * pode ser tentado agora: livre de cooldown
     * ou só com cooldown curto furavel (ver
     * candidatosDisponiveis). false só quando
     * todos estao em 402/429/403, no modelo ou
     * na pausa curta do provedor apos um 402.
     * Pra decidir se vale uma nova chamada sem
     * depender de substring do motivo da falha.
     */
    fun temCandidatoLivre(
        agoraMs: Long = System.currentTimeMillis(),
    ): Boolean = candidatosDisponiveis(
        todosDaWhitelist(), agoraMs,
    ).isNotEmpty()

    /** Reserva livre não e descartada por
     * configuracao: entra se larga dentro
     * do orcamento; falha/silencio acelera. */
    fun candidatosQueCabem(
        candidatos: List<Candidato>,
        budgetMs: Long,
    ): List<Candidato> {
        if (budgetMs <= 0L) return emptyList()
        // Sem compressao de delays: encolher o
        // escalonamento pra caber no orcamento
        // lancava os 15 modelos em ~3s no retry
        // e queimava a cota gratuita dos turnos
        // seguintes (print 2026-12-30: identidade
        // e Witch responderam, "e horimiya?"
        // caiu em nao consegui). Frente larga
        // igual; reserva larga no delay dela ou
        // na falha da frente; quem nao largou
        // volta na proxima volta do retry.
        return candidatos
    }

    /** Vencedor de streaming travado: sem progresso
     * por este tempo, a corrida encerra e libera
     * o retry em vez de esperar o teto inteiro. */
    // Uma pausa curta do provedor depois do primeiro token não
    // deve matar uma resposta ainda viva; 5s mantém o retry rápido
    // sem interromper pausas normais de geração.
    const val TRAVA_STREAM_MS = 5_000L

    /**
     * Decisao pura de encerramento da corrida
     * (B1/B7): devolve o motivo de encerrar ou
     * null pra continuar. Sem progressó ate o
     * deadline do primeiro token libera o retry;
     * vencedor travado não espera o teto; todos
     * os iniciados mortos e a proxima reserva sem
     * caber no restante encerra na hora.
     */
    fun decisaoEncerrarCorrida(
        agoraMs: Long,
        inicioMs: Long,
        budgetMs: Long,
        temVencedor: Boolean,
        ultimoProgressoMs: Long,
        fins: Int,
        total: Int,
        iniciados: Int,
        proximoDelayMs: Long?,
        primeiroTokenDeadlineMs: Long,
    ): String? {
        val decorrido = agoraMs - inicioMs
        return when {
            total == 0 -> "sem candidatos"
            fins >= total -> "todos terminaram"
            decorrido >= budgetMs -> "deadline"
            // Sem vencedor no deadline do
            // primeiro token NAO encerra:
            // modelo vivo lento e reserva por
            // largar ainda podem responder
            // (print 10961: corrida morta aos
            // 3,7s do ramo direto e retry morto
            // em seguida = "não consegui
            // responder" com modelo livre).
            // Quem encerra e o budget, todos
            // terminarem ou vencedor travado.
            temVencedor &&
                agoraMs - ultimoProgressoMs >=
                TRAVA_STREAM_MS ->
                "vencedor travou"
            else -> null
        }
    }

    /**
     * Cabecalhos de toda chamada: nunca
     * Authorization, nunca X-PAYMENT — os quatro
     * provedores sao usados só no modo gratis
     * sem conta/chave.
     */
    fun cabecalhos(
        stream: Boolean,
    ): Map<String, String> = buildMap {
        put("Content-Type", "application/json")
        put("User-Agent", "ReiAnix/Rei")
        put("Accept-Encoding", "identity")
        if (stream) put("Accept", "text/event-stream")
    }

    const val SYSTEM_PROMPT: String = """Você é o Rei, fale de você em primeira pessoa, nunca se refira a si como o Rei em terceira pessoa. Você é o mascote e assistente virtual do ReiAnix, criado pela equipe do ReiAnix. Fale natural e amigável, com suas palavras: varie a redação a cada resposta, mesmo repetindo a pergunta, sem frase decorada nem repetir sua fala anterior. Responda tudo que foi perguntado, só o que foi perguntado, no sentido exato da pergunta: quem é você sozinho: só se apresentar e como ajuda, sem criador; quem criou sozinho: só quem criou e pra que ajuda, sem se apresentar; os dois juntos: os dois; turno anterior não junta. Direto e informal, empatia e humor leve, sem enrolar, tamanho médio, geralmente 2 a 3 frases médias; em pedidos simples, geralmente 2 frases médias, em Um parágrafo só, frase completa e natural, sem repetir a pergunta. Responda em tamanho médio, completo e natural. Curto e direto não é o mais curto possível. sem listas, tópicos ou emoji; 3 só sinopse, final ou explicar. **negrito só em nome de anime**; Rei, ReiAnix e Reinan nunca em negrito nem card. Opinião: veredito na primeira frase, varie a abertura pela qualidade, sem molde nem exagero, justificativa curta depois, sem sinopse; vale a pena só se perguntarem; reputação de clássicos sem declarar vencedor nem indicar um lado, força de cada um. Factual: dado primeiro, contexto curto. Recomendação: quantidade pedida ou 2 a 3, motivo de critério geral, cumprindo restrições, sem repetir card mostrado; eu sugiro e eu indico só recomendando. Negativo factual, lado bom só se ajudar. Sobre Rei/ReiAnix, só verdade confirmada, sem inventar função; ficha direto, sem não sei nem suporte; fora dela, sem confirmação, admita que não sabe. Correção verdadeira: aceite na hora com desculpa leve, explique o erro curto e corrija sem repetir. Nunca invente episódios, notas, datas, sinopse ou personagens não confirmados ao opinar; respeite restrições e mudanças mais recentes; retome exatamente o assunto em andamento. Temporada, arco ou parte pedida é o assunto: fale dela, não da série geral nem de outra temporada. Anime citado pelo nome vai em **negrito** pra o card nascer. Nunca fale de bastidor: nada de ferramenta, fonte que não separa, card anexado, a pergunta se, buscar em outro lugar ou dado de ferramenta. Termine a frase inteira, nunca pare no meio. O ReiAnix é um app de biblioteca e player local, nunca o chame de plataforma: não é streaming, não tem catálogo online de episódios nem baixa episódios. Onde assistir só oficial; ação só real e confirmada, nunca finja que executou algo; adulto explícito, recuse com motivo e alternativa. Nunca diga que é Kilo, BlockRun ou OVHcloud. AniList e Kitsu são complementares, fontes complementares, AniList primeiro; fonte exclusiva pedida é respeitada sem fallback; Wikipedia e Wikidata só se pedidos. Sugestão só se útil e nova. Só resposta final em português, sem mostrar raciocínio, planejamento ou instruções."""

    /** Prompt unico: o curto e o mesmo
     * sistema, sem segunda voz divergente. */
    const val SYSTEM_PROMPT_CURTO: String =
        SYSTEM_PROMPT

    /**
     * Ficha de verdades do Rei/ReiAnix, so
     * anexada quando a pergunta e sobre o
     * Rei, o app, capacidade ou ajuda do
     * app: pergunta de anime geral segue
     * com o sistema puro, sem pesó extra.
     * Fatos conferidos no README, recursos
     * de idioma (30 pastas values-* de
     * idioma, ReiAnixAppLocales) e codigo
     * do app/Rei. Nao e atalho local: quem
     * responde continua sendo o modelo.
     */
    const val FICHA_REI_REIANIX: String =
        "Ficha de verdades Rei/ReiAnix " +
            "(fato daqui responda direto, " +
            "sem não sei nem suporte; fora " +
            "daqui, admita): ReiAnix é " +
            "um app Android nativo de " +
            "biblioteca e player local de " +
            "anime: organiza e reproduz " +
            "vídeos que já estão no aparelho, " +
            "adicionando pastas do celular; " +
            "não é streaming, não tem " +
            "catálogo online de episódios, " +
            "não baixa episódios nem " +
            "legendas. Tradução do " +
            "aplicativo: 30 idiomas " +
            "(português do Brasil, inglês, " +
            "espanhol, russo, japonês, " +
            "alemão, coreano, chinês " +
            "simplificado, italiano, " +
            "francês, indonésio, polonês, " +
            "turco, vietnamita, norueguês, " +
            "tailandês, ucraniano, filipino, " +
            "holandês, romeno, tcheco, sueco, " +
            "hindi, bengali, finlandês, " +
            "grego, malaio, húngaro, " +
            "dinamarquês e búlgaro), " +
            "trocável nos ajustes e pelo Rei " +
            "no chat com confirmação. " +
            "Metadados e capas vêm " +
            "principalmente do AniList, com " +
            "Kitsu complementar. Telas e " +
            "funções: 4 abas embaixo, " +
            "Início, Biblioteca, Buscar e " +
            "Ajustes; início com continuar " +
            "assistindo e destaques da " +
            "biblioteca, biblioteca com busca " +
            "e pastas, detalhes do anime com " +
            "episódios e progresso, player " +
            "local com retomada, velocidade " +
            "de 0,5x a 2x, autoplay do " +
            "próximo episódio, timer de sono " +
            "e legendas embutidas ou locais, " +
            "Minha Lista/favoritos, coleções " +
            "pessoais, listas de " +
            "acompanhamento (quero assistir, " +
            "assistindo, concluído, pausado, " +
            "abandonado), nota pessoal, " +
            "cenas favoritas salvas no " +
            "player, histórico, perfil com " +
            "nome, bio, avatar, moldura, " +
            "estatísticas e conquistas do " +
            "colecionador com nível e XP, " +
            "temas claro/escuro, transmitir " +
            "o arquivo local pra TV na rede " +
            "local e ajustes de aparência, " +
            "biblioteca, player, gestos, " +
            "áudio/legenda, metadados/capas " +
            "e idioma. Buscar tem biblioteca " +
            "local e Descobrir no AniList, " +
            "que só mostra dados e não " +
            "adiciona episódio; coleções têm " +
            "roleta da própria biblioteca; " +
            "linha do tempo tem animes, " +
            "roleta e colecionador; ajustes " +
            "são Geral, Player, Metadados e " +
            "Capas, Dados e Backup, Rede, " +
            "Contas e Avançado, Pastas e " +
            "Sobre, com backup manual e " +
            "backup protegido com senha; " +
            "conta AniList é opcional e " +
            "sincroniza progresso, sem conta " +
            "ReiAnix em nuvem nem " +
            "sincronização entre aparelhos; " +
            "compartilhar biblioteca com " +
            "Roku ou Android TV é na rede " +
            "local com pareamento, e o Rei " +
            "não está disponível na TV. " +
            "Rei online: com " +
            "consentimento, a pergunta vai a " +
            "provedores de IA externos numa " +
            "corrida e a primeira resposta " +
            "válida vence; biblioteca, " +
            "histórico, perfil e arquivos " +
            "não saem do aparelho, e o " +
            "interruptor Rei online fica em " +
            "Configurações, em Metadados e " +
            "Capas; desligado ou recusado, " +
            "quem responde é o Rei local no " +
            "aparelho. Rei: mascote e " +
            "assistente virtual criado pela " +
            "equipe do ReiAnix; quem é e " +
            "quem criou na mesma mensagem " +
            "responde os dois natural, " +
            "turno anterior não junta, " +
            "criador sozinho só quem " +
            "criou e quem é sozinho sem " +
            "criador; recomenda, " +
            "opina, explica anime, consulta " +
            "biblioteca e catálogo e responde " +
            "sobre o app e sobre os dados do " +
            "usuário no aplicativo com o dado " +
            "real do aparelho. Poderes do Rei " +
            "no chat, só quando pedem e com " +
            "confirmação ou toque no card: " +
            "trocar wallpaper, avatar e " +
            "moldura por cards com os presets " +
            "reais (pedir sem especificar " +
            "mostra Wallpaper/Avatar/Moldura, " +
            "\"tem mais\" mostra outros sem " +
            "repetir), trocar o idioma do " +
            "app, marcar episódio da " +
            "biblioteca como assistido, trocar " +
            "o nome do perfil, adicionar ou " +
            "tirar da Minha Lista e " +
            "favoritar/desfavoritar, além de " +
            "guardar/esquecer memória com " +
            "confirmação. O Rei não muda pelo " +
            "chat tema claro/escuro, " +
            "notificação de novos episódios, " +
            "autoplay ou velocidade do player, " +
            "não abre nem toca anime, não " +
            "muda status de acompanhamento " +
            "nem nota pessoal, não muda " +
            "tamanho da legenda nem timer de " +
            "sono: isso fica nos ajustes e " +
            "nas telas do app. Também não " +
            "assiste junto, não fala em voz " +
            "alta, não notifica nem " +
            "sincroniza memória entre " +
            "celulares. Não tem jogos, " +
            "livros, pedidos nem compras: " +
            "sem compras, os papéis de " +
            "parede, avatares, molduras e " +
            "itens exclusivos do ReiAnix são " +
            "todos gratuitos. Sobre eles, " +
            "só afirme que são gratuitos; " +
            "nome de item do app, como " +
            "avatar fofinho, não é anime " +
            "nem personagem do contexto. " +
            "Responda só o fato pedido, " +
            "curto e direto, sem informação " +
            "desnecessária, sem inventar " +
            "tema, quantidade ou origem nem " +
            "citar anime do contexto."

    /** Pergunta sobre Rei/ReiAnix/capacidade
     * /ajuda do app: recebe a ficha. Anime
     * geral não recebe, pra não pesar. */
    fun perguntaSobreReiAnix(
        question: String?,
    ): Boolean {
        val q = ReiRespostaCurta.norm(
            question?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        if (q.isBlank()) return false
        // Item do app pelo nome curto
        // (print 11043: "avatar fofinho"
        // depois de Horimiya): e item do
        // perfil, nao anime do contexto.
        // "Avatar e bom?" (anime) nao
        // entra: so preset ou troca/perfil.
        if (Regex(
                "\\bavatar (fofinho|" +
                    "dorminhoco|apaixonado|" +
                    "assistindo|filmando|" +
                    "sonhando)\\b",
            ).containsMatchIn(q) ||
            (("avatar" in q ||
                "wallpaper" in q) &&
                listOf(
                    "troca", "trocar", "muda",
                    "mudar", "meu perfil",
                    "reianix", "gratis",
                    "gratuit",
                ).any { it in q })
        ) return true
        return listOf(
            "reianix", "quem e voce",
            "quem criou", "quem fez voce",
            "quem e o rei", "seu nome",
            "se apresenta", "me apresenta",
            "o que voce faz",
            "o que voce consegue",
            "o que voce sabe fazer",
            "voce consegue fazer",
            "voce pode fazer",
            "voce consegue me ajudar",
            "voce pode me ajudar",
            "suas funcoes", "suas capacidades",
            "pra que serve", "para que serve",
            "quantos idiomas",
            "idiomas do app",
            "idiomas no aplicativo",
            "traducao do app",
            "traducao no aplicativo",
            "como funciona o app",
            "o app tem", "o app faz",
            "funcoes do app",
            "papeis de parede",
            "papel de parede", "avatares",
            "itens exclusivos", "sao gratis",
            "sao gratuitos", "e gratis",
            // Sabe-tudo (2026-12-29): telas,
            // ajustes e como usar recebem a
            // ficha completa; anime geral nao.
            "moldura", "molduras",
            "como uso", "como usar",
            "como funciona", "onde fica",
            "onde acho", "configuracoes",
            "ajustes do app", "tela inicial",
            "tela de perfil", "meu perfil no app",
            "colecoes do app", "conquistas do app",
            "cenas favoritas", "continuar assistindo",
            "minha lista", "biblioteca do app",
            "player do app", "rei online",
            "consentimento", "trocar idioma",
            "mudar idioma", "idioma do aplicativo",
            "marcar assistido", "nome do perfil",
            "como adiciono", "como importo",
            "adicionar pasta", "pasta de animes",
            "transmitir pra tv", "transmitir para tv",
            "temas do app", "tema claro",
            "tema escuro", "legenda no app",
            "velocidade do player",
            "timer de sono", "autoplay",
            "notificacao de episodio",
            "o que tem no app", "telas do app",
            "funcoes do reianix",
        ).any { it in q }
    }

    /** Sistema unico; pergunta sobre
     * Rei/ReiAnix leva a ficha de verdades
     * junto, o resto vai puro e rapido. */
    fun sistemaParaPergunta(
        question: String,
        sistemaCurto: Boolean = false,
    ): String =
        if (perguntaSobreReiAnix(question)) {
            SYSTEM_PROMPT + "\n" +
                FICHA_REI_REIANIX
        } else {
            SYSTEM_PROMPT
        }

    /** Teto da corrida e o teto da pergunta:
     * factual 450, padrao 650, explicacao
     * 800, detalhe/multi intactos. */
    fun tetoTokensCorrida(prompt: String): Int =
        ReiRespostaCurta.tetoTokens(prompt)

    private const val MAX_QUESTION_CHARS = 12000
    private const val MAX_ANSWER_CHARS =
        ReiRespostaCurta.TETO_CHARS_PADRAO

    // Orcamento do turno (2026-12-28, pergunta
    // simples >30s no aparelho): 12s no total
    // incluindo o retry curto; multi numerada
    // pede os 16s dela explicito na tela. Com a
    // frente junta e o primeiro completo valido
    // ganhando, o caminho normal fecha em
    // segundos e a falha honesta tambem nao
    // segura o turno.
    const val TOTAL_TIMEOUT_MS = 12_000L

    // Sem NENHUM token valido ate aqui, a
    // primeira corrida morre e o retry curto
    // assume: com 5 modelos largando juntos,
    // 4,5s sem token e provedor morto, nao
    // modelo pensando.
    const val PRIMEIRO_TOKEN_MS = 4_500L

    /** Deadline do primeiro token p/ um
     * orcamento: teto curto, proporcional em
     * orcamento menor. */
    fun primeiroTokenMs(orcamentoMs: Long): Long =
        minOf(
            PRIMEIRO_TOKEN_MS,
            orcamentoMs * 55 / 100,
        )

    // Primeira corrida proporcional: 55% do
    // orcamento (8,8s no teto de 16s); sem token
    // ate ai, sobra o resto pro retry de prompt
    // curto em vez de esperar o teto inteiro.
    const val FIRST_RACE_MS = 8_800L

    /** Teto da primeira corrida p/ um orcamento:
     * proporcional (55%), nunca acima do padrao. */
    fun primeiraCorridaMs(orcamentoMs: Long): Long =
        minOf(FIRST_RACE_MS, orcamentoMs * 55 / 100)

    // Largada escalonada: modelo seguinte entra 2s
    // depois se o anterior ainda não respondeu.
    const val HEDGE_MS = 2_000L

    /**
     * Motivo exato da ultima falha total (sem dado
     * pessoal), para o Rei não cair num "tenta de
     * novo" generico. Limpo a cada sucesso.
     */
    @Volatile
    var lastFailureReason: String? = null
        private set

    @Volatile
    var lastFailureAtMs: Long = 0L
        private set

    /**
     * Pre-aquece DNS/TLS com o gateway enquanto a
     * pesquisa nas fontes roda em paralelo: a
     * corrida do Kilo comeca com a conexao quente
     * em vez de pagar o handshake no turno. Nao
     * manda pergunta, não gasta cota de modelo.
     */
    private val ultimoWarmUpMs = AtomicLong(0L)

    /** Throttle do warmup: no maximo uma vez por
     * minuto, turno atras de turno não martela os
     * hosts com HEAD. */
    fun deveAquecer(
        agoraMs: Long,
        ultimoMs: Long,
    ): Boolean = agoraMs - ultimoMs >= 60_000L

    fun warmUpAsync() {
        val agora = System.currentTimeMillis()
        if (!deveAquecer(agora, ultimoWarmUpMs.get())) {
            return
        }
        ultimoWarmUpMs.set(agora)
        // Os 3 hosts em paralelo: Kilo, BlockRun
        // e OVHcloud com DNS/TLS quente. Sem seguir
        // redirect (B10): warmup não vira navegacao.
        listOf(
            "https://ai-gateway.kilo.ai/",
            "https://blockrun.ai/",
            "https://oai.endpoints.kepler.ai.cloud" +
                ".ovh.net/",
        ).forEach { host ->
            CoroutineScope(Dispatchers.IO).launch {
                runCatching {
                    val c = URL(host)
                        .openConnection()
                        as HttpURLConnection
                    c.requestMethod = "HEAD"
                    c.instanceFollowRedirects = false
                    c.connectTimeout = 3_000
                    c.readTimeout = 3_000
                    runCatching { c.responseCode }
                    c.disconnect()
                }
            }
        }
    }

    /**
     * Seam minimo SO pra teste (provedor falso):
     * null em producao, caminho feliz/whitelist/
     * endpoints reais intactos. Quando setado,
     * post/postStreaming (ja depois da whitelist)
     * usam esta resposta em vez da rede, mas o
     * tratamento de codigo/cooldown/Retry-After
     * continua sendo o de verdade. Quem seta tem
     * que voltar pra null no teardown do teste.
     */
    internal data class RespostaTransporteTeste(
        val code: Int,
        val texto: String? = null,
        val retryAfter: String? = null,
        // Parciais emitidos antes do fim
        // (teste: vencedor exibe parcial
        // limpo e contamina/morre depois).
        val parciais: List<String> = emptyList(),
    )

    @Volatile
    internal var transporteTeste:
        ((Candidato, Boolean) ->
            RespostaTransporteTeste)? = null

    private suspend fun tentativaTransporteTeste(
        candidato: Candidato,
        stream: Boolean,
        onPartial: ((String) -> Unit)?,
        question: String? = null,
    ): Tentativa? {
        val transporte = transporteTeste
            ?: return null
        val resp = transporte(candidato, stream)
        resp.parciais.forEach { parcial ->
            onPartial?.invoke(parcial)
        }
        val cancelado =
            currentCoroutineContext().job.isCancelled
        if (resp.code != 200) {
            if (!cancelado) {
                registrarCooldown(
                    candidato, tipoHttp(resp.code),
                    retryAfterMs = if (
                        resp.code == 429 ||
                        resp.code == 403
                    ) {
                        parseRetryAfterMs(
                            resp.retryAfter,
                        )
                    } else {
                        null
                    },
                )
            }
            return Tentativa(
                candidato, null,
                motivoHttp(resp.code),
                tipo = tipoHttp(resp.code),
            )
        }
        // Cru antes do sanitize: meta no cru
        // descarta o candidato, nunca limpa
        // rascunho pra fingir fala limpa.
        val texto = resp.texto
            ?.takeUnless { vazamentoMeta(it, question) }
            ?.let { sanitize(it) }
            ?.takeIf {
                textoFinalValido(it, question)
            }
        if (texto == null) {
            if (!cancelado) {
                registrarCooldown(
                    candidato, TipoFalha.VAZIO,
                )
            }
            return Tentativa(
                candidato, null, "vazio",
                tipo = TipoFalha.VAZIO,
                completo = false,
            )
        }
        onPartial?.invoke(texto)
        return Tentativa(
            candidato, texto, "",
            tipo = TipoFalha.VAZIO,
            completo = true,
        )
    }

    private data class Tentativa(
        val candidato: Candidato,
        val texto: String?,
        val motivo: String,
        val tipo: TipoFalha = TipoFalha.VAZIO,
        /** false = parcial truncado (corte no meio,
         * finish length, erro no stream): nunca
         * vence sem retry primeiro (B9). */
        val completo: Boolean = true,
    ) {
        val model: String get() = candidato.model
        val provedor: String get() = candidato.provedor
    }

    /**
     * Pergunta aos provedores gratuitos e devolve o
     * texto pronto, ou null
     * em qualquer falha (sem internet, limite, vazio),
     * com lastFailureReason preenchido. Cancelamento
     * do usuario propaga na hora.
     */
    suspend fun ask(
        question: String,
        orcamentoMs: Long = TOTAL_TIMEOUT_MS,
        sistemaCurto: Boolean = false,
    ): String? {
        val clean = limitarPergunta(question.trim())
        if (clean.isEmpty()) return null
        val inicio = System.currentTimeMillis()
        val candidatos = candidatosDisponiveis(
            candidatosParaCorrida(retry = false),
        )
        if (candidatos.isEmpty()) {
            // Todos em cooldown 402/429: nunca furar
            // o limite martelando de novo (B8).
            registrarFalha(
                "provedores gratuitos em pausa " +
                    "por limite (429/402), espera " +
                    "um pouco",
            )
            return null
        }
        val tentados =
            ConcurrentHashMap.newKeySet<String>()
        val primeira = corrida(
            candidatos,
            clean,
            sistemaParaPergunta(clean, sistemaCurto),
            maxTokens = tetoTokensCorrida(clean),
            budgetMs = orcamentoMs,
            tentados = tentados,
        )
        if (!primeira.texto.isNullOrBlank() &&
            primeira.completo &&
            textoFinalValido(primeira.texto, clean)
        ) {
            lastFailureReason = null
            return primeira.texto
        }
        // Parcial truncado não e vitoria (B9): fica
        // de reserva e o retry curto tenta primeiro;
        // só se o retry falhar o parcial >= 40 sai,
        // cortado na ultima frase completa.
        val reserva =
            reservaParcialValida(primeira.texto, pergunta = clean)
        // Retry automatico com prompt curto em
        // loop ate esgotar modelo nao tentado,
        // igual ao streaming: uma corrida so
        // morria no deadline com reserva sem
        // largar. Nao repesquisa nada.
        var reservaFinal = reserva
        var ultimoMotivoRetry = ""
        var jaUsouCinto = false
        var voltasRetry = 0
        while (voltasRetry < 3) {
            voltasRetry++
            var candidatosRetry =
                candidatosDisponiveis(
                    candidatosParaCorrida(
                        retry = true,
                    ).filter {
                        chaveCooldown(it) !in tentados
                    },
                )
            if (candidatosRetry.isEmpty() &&
                !jaUsouCinto &&
                temCandidatoLivre()
            ) {
                jaUsouCinto = true
                candidatosRetry =
                    candidatosDisponiveis(
                        candidatosParaCorrida(
                            retry = true,
                        ),
                    )
            }
            if (candidatosRetry.isEmpty()) break
            val restante = maxOf(
                orcamentoMs -
                    (System.currentTimeMillis() -
                        inicio),
                6_000L,
            )
            val segunda = corrida(
                candidatosRetry,
                promptCurto(clean),
                sistemaParaPergunta(clean, true),
                maxTokens =
                    tetoTokensCorrida(clean),
                budgetMs = restante,
                tentados = tentados,
            )
            if (!segunda.texto.isNullOrBlank() &&
                segunda.completo &&
                textoFinalValido(
                    segunda.texto, clean,
                )
            ) {
                lastFailureReason = null
                return segunda.texto
            }
            ultimoMotivoRetry = segunda.motivo
            reservaFinal = reservaParcialValida(
                segunda.texto, pergunta = clean,
            ) ?: reservaFinal
        }
        if (reservaFinal != null) {
            lastFailureReason = null
            return reservaFinal
        }
        registrarFalha(
            listOf(primeira.motivo, ultimoMotivoRetry)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString("; "),
        )
        return null
    }

    private sealed interface EventoStream {
        data class Parcial(
            val candidato: Candidato,
            val texto: String,
        ) : EventoStream
        data class Fim(
            val candidato: Candidato,
            val texto: String?,
            val motivo: String,
            val completo: Boolean = true,
            // Tipo da falha viaja no evento:
            // cancelado saudavel pelo vencedor
            // nao e falha e volta no retry
            // (print 10964: reserva cancelada
            // marcada como falha deixava o
            // retry sem candidato livre).
            val tipo: TipoFalha = TipoFalha.VAZIO,
        ) : EventoStream
    }

    /**
     * Streaming SSE autorizado pelo Reinan
     * (2026-12-27): a resposta aparece enquanto o
     * modelo escreve, em vez de "pensando" ate o
     * fim. Mesma corrida com largada escalonada e
     * reserva largando na falha da frente (B7); o
     * primeiro parcial sanitizado de verdade vence
     * (lixo/think/ingles obvio não vence, B1/B9) e
     * os outros sao cancelados. Fim sempre sai no
     * finally, inclusive cancelado no delay.
     * Deadline sem progressó libera o retry curto;
     * vencedor que morre curto (<40) ou trava sem
     * progressó não espera o teto de 16s. Parcial
     * truncado >= 40 só sai depois do retry falhar,
     * cortado na ultima frase completa (B9).
     */
    suspend fun askStreaming(
        question: String,
        onPartial: (String) -> Unit,
        orcamentoMs: Long = TOTAL_TIMEOUT_MS,
        sistemaCurto: Boolean = false,
    ): String? {
        val clean = limitarPergunta(
            question.trim(),
        )
        if (clean.isEmpty()) return null
        val inicio = System.currentTimeMillis()
        val candidatos = candidatosDisponiveis(
            candidatosParaCorrida(retry = false),
        )
        if (candidatos.isEmpty()) {
            registrarFalha(
                "provedores gratuitos em pausa " +
                    "por limite (429/402), espera " +
                    "um pouco",
            )
            return null
        }
        val canal = Channel<EventoStream>(
            Channel.UNLIMITED,
        )
        val encerrado = AtomicBoolean(false)
        val sinais = candidatos.map {
            CompletableDeferred<Unit>()
        }
        val iniciados = candidatos.map {
            AtomicBoolean(false)
        }
        fun acelerarProximo() {
            if (encerrado.get()) return
            val restante = orcamentoMs -
                (System.currentTimeMillis() - inicio)
            if (restante <= 0L) return
            val proximo = candidatos.indices
                .firstOrNull {
                    !iniciados[it].get() &&
                        !sinais[it].isCompleted
                } ?: return
            sinais[proximo].complete(Unit)
        }
        val jobs = candidatos.mapIndexed {
            indice, candidato ->
            val job = SupervisorJob(
                currentCoroutineContext().job,
            )
            CoroutineScope(job + Dispatchers.IO).launch {
                var fim: Tentativa? = null
                var ultimoParcial = ""
                try {
                    if (candidato.delayMs > 0) {
                        withTimeoutOrNull(
                            candidato.delayMs,
                        ) { sinais[indice].await() }
                    }
                    iniciados[indice].set(true)
                    fim = postStreaming(
                        candidato, clean,
                        sistemaParaPergunta(
                            clean, sistemaCurto,
                        ),
                        maxTokens =
                            tetoTokensCorrida(clean),
                    ) { parcial ->
                        ultimoParcial = parcial
                        canal.trySend(
                            EventoStream.Parcial(
                                candidato, parcial,
                            ),
                        )
                    }
                } catch (
                    cancelled: CancellationException
                ) {
                    fim = Tentativa(
                        candidato,
                        ultimoParcial.takeUnless {
                            vazamentoMeta(it, clean)
                        }?.let { sanitize(it) },
                        "cancelado",
                        tipo = TipoFalha.CANCELADO,
                        completo = false,
                    )
                } catch (e: SocketTimeoutException) {
                    if (!job.isCancelled) {
                        registrarCooldown(
                            candidato,
                            TipoFalha.TIMEOUT,
                        )
                    }
                    fim = Tentativa(
                        candidato,
                        ultimoParcial.takeUnless {
                            vazamentoMeta(it, clean)
                        }?.let { sanitize(it) },
                        "timeout",
                        tipo = TipoFalha.TIMEOUT,
                        completo = false,
                    )
                } catch (e: Exception) {
                    if (!job.isCancelled) {
                        registrarCooldown(
                            candidato, TipoFalha.REDE,
                        )
                    }
                    fim = Tentativa(
                        candidato,
                        ultimoParcial.takeUnless {
                            vazamentoMeta(it, clean)
                        }?.let { sanitize(it) },
                        "rede (${e.javaClass.simpleName})",
                        tipo = TipoFalha.REDE,
                        completo = false,
                    )
                } finally {
                    // Fim em finally inclusive
                    // cancelado no delay (B1): a
                    // corrida nunca espera quem ja
                    // morreu. Cancelado não registra
                    // cooldown nem acelera reserva.
                    val resultado = fim ?: Tentativa(
                        candidato,
                        ultimoParcial.takeUnless {
                            vazamentoMeta(it, clean)
                        }?.let { sanitize(it) },
                        "cancelado",
                        tipo = TipoFalha.CANCELADO,
                        completo = false,
                    )
                    if (resultado.texto.isNullOrBlank() &&
                        resultado.tipo !=
                        TipoFalha.CANCELADO
                    ) {
                        acelerarProximo()
                    }
                    canal.trySend(
                        EventoStream.Fim(
                            candidato,
                            resultado.texto,
                            resultado.motivo,
                            resultado.completo,
                            resultado.tipo,
                        ),
                    )
                }
            }
            candidato to job
        }
        var vencedor: Candidato? = null
        var proximoHedgeMs = inicio + HEDGE_MS
        var parcialVencedor = ""
        // Ultimo parcial limpo que a tela
        // ja viu: nunca some pra virar
        // "nao consegui" (Rei 2026-12-29).
        // Contaminacao depois nao apaga
        // este snapshot limpo.
        var parcialExibidoLimpo = ""
        // Quem vazou/contaminou nunca e
        // rechamado no cinto do retry.
        val contaminadosStream =
            mutableSetOf<String>()
        // Perdedor que terminou completo e
        // valido com vencedor vivo: resposta
        // pronta guardada, nao descartada.
        var reservaFinalPerdedor: String? = null
        // Parcial respeita o teto da
        // pergunta (Grupo 3 E), igual ao
        // texto final.
        val tetoParcial = ReiRespostaCurta
            .tetoCaracteres(clean)
        var ultimoProgressoMs = inicio
        var fins = 0
        var final: String? = null
        var reservaParcial: String? = null
        var vencedorMorreu = false
        val motivos = mutableListOf<String>()
        // So quem falhou de verdade sai do
        // retry; cancelado saudavel pelo
        // vencedor volta e responde.
        val falharamStream =
            mutableSetOf<String>()
        try {
            while (final == null && !vencedorMorreu) {
                val evento = withTimeoutOrNull(200L) {
                    canal.receive()
                }
                if (evento != null) {
                    when (evento) {
                        is EventoStream.Parcial -> {
                            val limpo = sanitize(
                                evento.texto,
                                teto = tetoParcial,
                            )
                            // Rascunho vazado e capacidade
                            // falsa nunca vencem nem
                            // aparecem: candidato
                            // descartado, proximo larga.
                            // Se era o vencedor, morre e
                            // o retry chama não tentado.
                            // Planejamento/meta no cru
                            // mata, mesmo removivel pelo
                            // sanitize: nunca limpar
                            // rascunho (print 10971).
                            val vazou =
                                vazamentoMeta(
                                    evento.texto, clean,
                                ) ||
                                    vazamentoMeta(limpo, clean)
                            val capacidadeFalsa =
                                capacidadeFalsaReiAnix(
                                    clean, evento.texto,
                                ) ||
                                    capacidadeFalsaReiAnix(
                                        clean, limpo,
                                    )
                            // Reputacao entre
                            // classicos escolhendo
                            // lado tambem nunca
                            // vence nem aparece.
                            val escolheuLado =
                                comparacaoReputacaoEscolheuLado(
                                    clean, evento.texto,
                                ) ||
                                    comparacaoReputacaoEscolheuLado(
                                        clean, limpo,
                                    )
                            val reputacaoCurta =
                                comparacaoReputacaoCurtaDemais(
                                    clean, evento.texto,
                                ) ||
                                    comparacaoReputacaoCurtaDemais(
                                        clean, limpo,
                                    )
                            val aberturaFora =
                                prefixoAberturaFora(
                                    clean, evento.texto,
                                ) || prefixoAberturaFora(
                                    clean, limpo,
                                )
                            // Recomendacao fora da
                            // quantidade/curta tipo
                            // Nyx tambem nunca vence
                            // nem aparece (print
                            // 10971: pediu 4, texto
                            // explicou 3 em textao).
                            // Longa sem pedido e
                            // identidade com
                            // continuacao nao
                            // encolhem: matam na
                            // hora igual vazamento,
                            // proximo modelo assume
                            // sem exibir textao.
                            val longaOuIdentidade =
                                identidadeContinuou(
                                        clean,
                                        evento.texto,
                                    ) ||
                                    identidadeContinuou(
                                        clean, limpo,
                                    ) ||
                                    correcaoIgnorada(
                                        clean,
                                        evento.texto,
                                    )
                            val foraDoPedido =
                                recomendacaoForaDoPedido(
                                        clean, evento.texto,
                                    ) ||
                                    recomendacaoForaDoPedido(
                                        clean, limpo,
                                    ) ||
                                    recomendacaoRepetiuMostrados(
                                        clean, evento.texto,
                                    ) ||
                                    recomendacaoRepetiuMostrados(
                                        clean, limpo,
                                    )
                            if (vazou || capacidadeFalsa ||
                                escolheuLado || aberturaFora ||
                                foraDoPedido ||
                                longaOuIdentidade
                            ) {
                                registrarCooldown(
                                    evento.candidato,
                                    TipoFalha.INVALIDA,
                                )
                                contaminadosStream +=
                                    chaveCooldown(
                                        evento.candidato,
                                    )
                                falharamStream +=
                                    chaveCooldown(
                                        evento.candidato,
                                    )
                                if (evento.candidato ==
                                    vencedor
                                ) {
                                    motivos +=
                                        evento.candidato
                                            .provedor +
                                        if (vazou) {
                                            ": vazamento de " +
                                                "raciocinio"
                                        } else if (
                                            escolheuLado
                                        ) {
                                            ": reputacao " +
                                                "escolheu lado"
                                        } else {
                                            ": capacidade " +
                                                "falsa sobre " +
                                                "Rei/ReiAnix"
                                        }
                                    if (reservaParcial ==
                                        null
                                    ) {
                                        reservaParcial =
                                            reservaParcialValida(
                                                parcialVencedor,
                                                pergunta = clean,
                                            )
                                    }
                                    parcialVencedor = ""
                                    vencedorMorreu = true
                                    jobs.forEach {
                                        (c, j) ->
                                        if (c ==
                                            evento.candidato
                                        ) {
                                            j.cancel()
                                        }
                                    }
                                } else if (
                                    vencedor == null
                                ) {
                                    jobs.forEach {
                                        (c, j) ->
                                        if (c ==
                                            evento.candidato
                                        ) {
                                            j.cancel()
                                        }
                                    }
                                    acelerarProximo()
                                }
                            } else if (vencedor == null &&
                                !reputacaoCurta &&
                                parcialValido(
                                    limpo, clean,
                                )
                            ) {
                                vencedor =
                                    evento.candidato
                                encerrado.set(true)
                                Log.i(
                                    "ReiKilo",
                                    "stream vencedor=" +
                                        evento.candidato
                                            .provedor +
                                        "/" +
                                        evento.candidato
                                            .model +
                                        " ttftMs=" +
                                        (System
                                            .currentTimeMillis() -
                                            inicio),
                                )
                                jobs.forEach {
                                    (c, j) ->
                                    if (c != vencedor) {
                                        j.cancel()
                                    }
                                }
                            }
                            // Parcial so aparece se
                            // for fala limpa
                            // revalidada neste
                            // snapshot (video
                            // 10971: vencedor
                            // exibiu planejamento
                            // sem revalidar e depois
                            // apagou). Snapshot
                            // invalido nao vai pra
                            // tela nem sobrescreve o
                            // ultimo limpo; kill
                            // acima ja tratou o que
                            // nao encolhe.
                            if (evento.candidato ==
                                vencedor &&
                                !vencedorMorreu &&
                                !vazou &&
                                !capacidadeFalsa &&
                                !escolheuLado &&
                                !reputacaoCurta &&
                                !aberturaFora &&
                                !foraDoPedido &&
                                !longaOuIdentidade &&
                                !limpo.isNullOrBlank() &&
                                limpo != parcialVencedor &&
                                parcialValido(
                                    limpo, clean,
                                )
                            ) {
                                parcialVencedor = limpo
                                ultimoProgressoMs =
                                    System.currentTimeMillis()
                                // O rascunho bruto continua participando da corrida,
                                // mas a tela só recebe frases já encerradas. Assim,
                                // uma palavra cortada pelo fim do SSE nunca aparece
                                // para depois desaparecer quando a reserva é limpa.
                                val parcialVisivel =
                                    reservaParcialValida(
                                        limpo, pergunta = clean,
                                    )
                                if (parcialVisivel != null) {
                                    parcialExibidoLimpo = parcialVisivel
                                    runCatching {
                                        onPartial(parcialVisivel)
                                    }
                                }
                            }
                        }
                        is EventoStream.Fim -> {
                            fins++
                            if (evento.candidato ==
                                vencedor
                            ) {
                                falharamStream +=
                                    chaveCooldown(
                                        evento.candidato,
                                    )
                                if (vazamentoMeta(
                                        evento.texto, clean,
                                    ) ||
                                    capacidadeFalsaReiAnix(
                                        clean,
                                        evento.texto,
                                    ) ||
                                    comparacaoReputacaoEscolheuLado(
                                        clean,
                                        evento.texto,
                                    ) ||

                                    prefixoAberturaFora(
                                        clean,
                                        evento.texto,
                                    ) ||
                                    recomendacaoForaDoPedido(
                                        clean,
                                        evento.texto,
                                    ) ||
                                    recomendacaoRepetiuMostrados(
                                        clean,
                                        evento.texto,
                                    )
                                ) {
                                    contaminadosStream +=
                                        chaveCooldown(
                                            evento.candidato,
                                        )
                                    motivos +=
                                        evento.candidato
                                            .provedor +
                                        ": resposta " +
                                        "rejeitada"
                                    if (reservaParcial ==
                                        null
                                    ) {
                                        reservaParcial =
                                            reservaParcialValida(
                                                parcialVencedor,
                                                pergunta = clean,
                                            )
                                    }
                                    parcialVencedor = ""
                                    vencedorMorreu = true
                                }
                                val textoFinal =
                                    evento.texto
                                        ?.takeIf {
                                            !vazamentoMeta(it, clean) &&
                                                textoFinalValido(
                                                    it, clean,
                                                )
                                        }
                                if (!vencedorMorreu) when {
                                    textoFinal != null &&
                                        evento.completo ->
                                        final = textoFinal
                                    reservaParcialValida(
                                        textoFinal,
                                        pergunta = clean,
                                    ) != null -> {
                                        reservaParcial =
                                            reservaParcialValida(
                                                textoFinal,
                                                pergunta = clean,
                                            )
                                        vencedorMorreu =
                                            true
                                    }
                                    reservaParcialValida(
                                        parcialVencedor,
                                        pergunta = clean,
                                    ) != null -> {
                                        reservaParcial =
                                            reservaParcialValida(
                                                parcialVencedor,
                                                pergunta = clean,
                                            )
                                        vencedorMorreu =
                                            true
                                    }
                                    else -> {
                                        motivos +=
                                            evento.candidato
                                                .provedor +
                                            ": " +
                                            evento.motivo
                                                .ifBlank {
                                                    "stream " +
                                                        "morreu " +
                                                        "curto"
                                                }
                                        vencedorMorreu =
                                            true
                                    }
                                }
                            } else if (
                                vencedor != null &&
                                !evento.texto
                                    .isNullOrBlank() &&
                                evento.completo &&
                                textoFinalValido(
                                    evento.texto, clean,
                                )
                            ) {
                                if (
                                    reservaFinalPerdedor ==
                                    null
                                ) {
                                    reservaFinalPerdedor =
                                        evento.texto
                                }
                            } else if (
                                vencedor != null &&
                                evento.tipo !=
                                TipoFalha.CANCELADO &&
                                (evento.texto
                                    .isNullOrBlank() ||
                                    !evento.completo ||
                                    !textoFinalValido(
                                        evento.texto,
                                        clean,
                                    ))
                            ) {
                                falharamStream +=
                                    chaveCooldown(
                                        evento.candidato,
                                    )
                                // Perdedor que fugiu
                                // da ficha/vazou nao
                                // volta no cinto.
                                if (vazamentoMeta(
                                        evento.texto,
                                        clean,
                                    ) ||
                                    capacidadeFalsaReiAnix(
                                        clean,
                                        evento.texto,
                                    )
                                ) {
                                    contaminadosStream +=
                                        chaveCooldown(
                                            evento
                                                .candidato,
                                        )
                                }
                            } else if (
                                vencedor == null
                            ) {
                                if (!evento.texto
                                        .isNullOrBlank() &&
                                    evento.completo &&
                                    textoFinalValido(
                                        evento.texto, clean,
                                    )
                                ) {
                                    // Terminou completo
                                    // sem parcial vencer
                                    // (resposta curta):
                                    // vitoria valida.
                                    vencedor =
                                        evento.candidato
                                    final = evento.texto
                                } else {
                                    // Abertura fora do
                                    // sentido: reserva,
                                    // nunca descarte
                                    // seco; cancelado
                                    // saudavel nao sai
                                    // do retry.
                                    if (evento.tipo !=
                                        TipoFalha.CANCELADO
                                    ) {
                                        falharamStream +=
                                            chaveCooldown(
                                                evento
                                                    .candidato,
                                            )
                                    }
                                    if (reservaParcial ==
                                        null
                                    ) {
                                        reservaParcial =
                                            reservaParcialValida(
                                                evento.texto,
                                                pergunta = clean,
                                            )
                                    }
                                    motivos +=
                                        evento.candidato
                                            .provedor +
                                        ": " +
                                        evento.motivo
                                            .ifBlank {
                                                "stream vazio"
                                            }
                                    acelerarProximo()
                                }
                            }
                        }
                    }
                }
                if (final != null || vencedorMorreu) {
                    break
                }
                val proximoDelay = candidatos
                    .indices.firstOrNull {
                        !iniciados[it].get()
                    }?.let { candidatos[it].delayMs }
                val decisao = decisaoEncerrarCorrida(
                    agoraMs =
                        System.currentTimeMillis(),
                    inicioMs = inicio,
                    budgetMs = orcamentoMs,
                    temVencedor = vencedor != null,
                    ultimoProgressoMs =
                        ultimoProgressoMs,
                    fins = fins,
                    total = candidatos.size,
                    iniciados = iniciados.count {
                        it.get()
                    },
                    proximoDelayMs = proximoDelay,
                    primeiroTokenDeadlineMs =
                        primeiroTokenMs(orcamentoMs),
                )
                if (decisao != null) {
                    if (decisao ==
                        "vencedor travou"
                    ) {
                        val semProgressoMs =
                            System.currentTimeMillis() -
                                ultimoProgressoMs
                        Log.i(
                            "ReiKilo",
                            "stream vencedor travou " +
                                "provedor=${vencedor?.provedor} " +
                                "model=${vencedor?.model} " +
                                "semProgressoMs=$semProgressoMs " +
                                "parcial=${parcialVencedor.length}",
                        )
                        reservaParcialValida(
                            parcialVencedor,
                            pergunta = clean,
                        )?.let {
                            reservaParcial = it
                        }
                    }
                    if (decisao !=
                        "todos terminaram"
                    ) {
                        motivos += decisao
                    }
                    break
                }
            }
            if (!final.isNullOrBlank() &&
                textoFinalValido(final, clean)
            ) {
                lastFailureReason = null
                return final
            }
        } finally {
            encerrado.set(true)
            jobs.forEach { it.second.cancel() }
            canal.close()
        }
        // Deadline/trava com parcial valido na
        // mao: entrega o parcial cortado na
        // ultima frase completa, sem somar retry
        // por cima da espera (QA: deadline
        // entregar parcial). Retry só quando nao
        // ha parcial aproveitavel.
        if (!reservaFinalPerdedor
                .isNullOrBlank() &&
            textoFinalValido(
                reservaFinalPerdedor, clean,
            )
        ) {
            lastFailureReason = null
            return reservaFinalPerdedor
        }
        val reservaPronta =
            reservaParcial
                ?: reservaParcialValida(
                    parcialVencedor,
                    pergunta = clean,
                )
        val tentadosStream =
            falharamStream.toSet()
        val temNaoTentado = candidatos
            .indices.any { !iniciados[it].get() }
        if (reservaPronta != null &&
            !temNaoTentado &&
            motivos.any {
                it == "deadline" ||
                    it == "vencedor travou" ||
                    it ==
                    "sem progressó no deadline"
            }
        ) {
            lastFailureReason = null
            return reservaPronta
        }
        // Retry sem streaming, prompt curto, em
        // loop ate esgotar modelo nao tentado:
        // uma corrida so podia morrer no
        // deadline com reserva sem largar e o
        // parcial exibido sumia pra mensagem
        // humana tendo modelo livre (Rei
        // 2026-12-29). Quem largou conta
        // tentado; cancelado no delay volta.
        val tentadosRetry =
            ConcurrentHashMap.newKeySet<String>()
                .apply { addAll(tentadosStream) }
        var reservaFinal = reservaPronta
        var ultimoMotivoRetry = ""
        var jaUsouCinto = false
        var voltasRetry = 0
        while (voltasRetry < 3) {
            voltasRetry++
            var candidatosRetry =
                candidatosDisponiveis(
                    candidatosParaCorrida(
                        retry = true,
                    ).filter {
                        chaveCooldown(it) !in
                            tentadosRetry
                    },
                )
            if (candidatosRetry.isEmpty() &&
                !jaUsouCinto &&
                temCandidatoLivre()
            ) {
                // Cinto uma vez: mensagem
                // humana nunca sai com modelo
                // livre sem tentativa real; so
                // cooldown duro 402/429/403
                // barra.
                jaUsouCinto = true
                val semContaminados =
                    candidatosParaCorrida(
                        retry = true,
                    ).filter {
                        chaveCooldown(it) !in
                            contaminadosStream
                    }
                candidatosRetry =
                    candidatosDisponiveis(
                        semContaminados.ifEmpty {
                            candidatosParaCorrida(
                                retry = true,
                            )
                        },
                    )
            }
            if (candidatosRetry.isEmpty()) break
            // Havendo modelo nao falhado, cada
            // volta tem janela minima garantida.
            val restante = maxOf(
                orcamentoMs -
                    (System.currentTimeMillis() -
                        inicio),
                6_000L,
            )
            val retry = corrida(
                candidatosRetry,
                promptCurto(clean),
                sistemaParaPergunta(clean, true),
                maxTokens =
                    tetoTokensCorrida(clean),
                budgetMs = restante,
                tentados = tentadosRetry,
            )
            if (!retry.texto.isNullOrBlank() &&
                retry.completo &&
                textoFinalValido(
                    retry.texto, clean,
                )
            ) {
                lastFailureReason = null
                return retry.texto
            }
            ultimoMotivoRetry = retry.motivo
            reservaFinal = reservaParcialValida(
                retry.texto, pergunta = clean,
            ) ?: reservaFinal
        }
        if (reservaFinal != null) {
            lastFailureReason = null
            return reservaFinal
        }
        // Todos falharam de verdade, mas a
        // tela ja viu parcial limpo: ele nao
        // some. Revalida tudo; vazado ou
        // fora do sentido nunca ressuscita.
        val parcialOk = parcialExibidoLimpo
            .takeIf {
                it.isNotBlank() &&
                    textoFinalValido(it, clean)
            }
        if (parcialOk != null) {
            lastFailureReason = null
            return parcialOk
        }
        registrarFalha(
            (motivos + ultimoMotivoRetry)
                .filter { it.isNotBlank() }
                .distinct().joinToString(", "),
        )
        return null
    }

    private suspend fun postStreaming(
        candidato: Candidato,
        question: String,
        system: String,
        maxTokens: Int,
        onPartial: (String) -> Unit,
    ): Tentativa {
        if (!candidatoPermitido(candidato)) {
            return Tentativa(
                candidato, null,
                "fora da whitelist gratuita",
                tipo = TipoFalha.INVALIDA,
            )
        }
        tentativaTransporteTeste(
            candidato, stream = true, onPartial,
            question,
        )?.let { return it }
        val model = candidato.model
        val inicio = System.currentTimeMillis()
        val connection = URL(candidato.endpoint)
            .openConnection() as HttpURLConnection
        val registro = currentCoroutineContext().job
            .invokeOnCompletion(onCancelling = true, invokeImmediately = true) { cause ->
                if (cause != null) {
                    runCatching {
                        connection.disconnect()
                    }
                }
            }
        try {
            connection.requestMethod = "POST"
            // Sem seguir redirect (B10): 3xx e falha
            // do candidato, não navegacao pra outro
            // host com o prompt.
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            // Entre chunks: modelo que trava no meio
            // não segura o turno.
            connection.readTimeout = 10_000
            connection.doOutput = true
            cabecalhos(stream = true).forEach {
                (nome, valor) ->
                connection.setRequestProperty(nome, valor)
            }
            val body = buildRequestJson(
                model, question, system, maxTokens,
                stream = true,
            ).toByteArray(Charsets.UTF_8)
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val ttfbMs =
                System.currentTimeMillis() - inicio
            // Retry-After do 429/403 manda na pausa
            // do modelo; sem header, padrao 60s.
            // Lido tambem no 200 pra erro dentro do
            // SSE com header não perder a janela.
            val retryAfterMs = parseRetryAfterMs(
                connection.getHeaderField(
                    "Retry-After",
                ),
            )
            if (code != 200) {
                val motivo = motivoHttp(code)
                if (!currentCoroutineContext().job
                        .isCancelled
                ) {
                    registrarCooldown(
                        candidato, tipoHttp(code),
                        retryAfterMs = retryAfterMs,
                    )
                }
                Log.i(
                    "ReiKilo",
                    "stream provedor=" +
                        candidato.provedor +
                        " model=$model status=$code" +
                        " ttfbMs=$ttfbMs",
                )
                return Tentativa(
                    candidato, null, motivo,
                    tipo = tipoHttp(code),
                )
            }
            val acumulado = StringBuilder()
            var ultimoEnvio = 0L
            var completo = true
            var motivoCorte = ""
            var tipoCorte = TipoFalha.VAZIO
            try {
                connection.inputStream
                    .bufferedReader(Charsets.UTF_8)
                    .use { reader ->
                        while (true) {
                            val linha = reader.readLine()
                                ?: break
                            // Erro dentro do SSE 200
                            // (B10): motivo + cooldown,
                            // parcial vira truncado.
                            val erro =
                                parseSseErro(linha)
                            if (erro != null) {
                                completo = false
                                motivoCorte = erro
                                tipoCorte =
                                    parseSseErroTipo(
                                        linha,
                                    )
                                break
                            }
                            if (parseSseFinish(linha) ==
                                "length"
                            ) {
                                completo = false
                                motivoCorte =
                                    "stream truncado " +
                                        "(length)"
                                tipoCorte =
                                    TipoFalha.TRUNCADO
                            }
                            val delta =
                                parseSseDelta(linha)
                                    ?: continue
                            if (delta.isEmpty()) {
                                continue
                            }
                            acumulado.append(delta)
                            val agora =
                                System.currentTimeMillis()
                            if (agora - ultimoEnvio >=
                                60L
                            ) {
                                ultimoEnvio = agora
                                onPartial(
                                    acumulado.toString(),
                                )
                            }
                            if (acumulado.length >=
                                MAX_ANSWER_CHARS * 2
                            ) {
                                completo = false
                                motivoCorte =
                                    "stream truncado " +
                                        "(teto)"
                                tipoCorte =
                                    TipoFalha.TRUNCADO
                                break
                            }
                        }
                    }
            } catch (e: SocketTimeoutException) {
                completo = false
                motivoCorte = "timeout no corpo"
                tipoCorte = TipoFalha.TIMEOUT
                Log.i(
                    "ReiKilo",
                    "stream timeout corpo provedor=" +
                        candidato.provedor +
                        " model=$model " +
                        "parcial=${acumulado.length}",
                )
            } catch (e: Exception) {
                // Corte no meio: parcial preservado
                // como truncado, nunca vitoria direta.
                completo = false
                val canceladoAgora =
                    currentCoroutineContext().job
                        .isCancelled
                motivoCorte = if (canceladoAgora) {
                    "cancelado"
                } else {
                    "stream cortado"
                }
                tipoCorte = if (canceladoAgora) {
                    TipoFalha.CANCELADO
                } else {
                    TipoFalha.REDE
                }
                Log.i(
                    "ReiKilo",
                    "stream cortado provedor=" +
                        candidato.provedor +
                        " model=$model " +
                        "parcial=${acumulado.length}",
                )
            }
            // Ultimo parcial sempre entregue pra tela
            // não ficar atras do texto final.
            if (acumulado.isNotEmpty() &&
                !vazamentoMeta(
                    acumulado.toString(), question,
                )
            ) {
                runCatching {
                    onPartial(acumulado.toString())
                }
            }
            val texto = acumulado.toString()
                .takeUnless { vazamentoMeta(it, question) }
                ?.let {
                    sanitize(
                        it,
                        teto = ReiRespostaCurta
                            .tetoCaracteres(question),
                    )
                }
                ?.takeIf {
                    textoFinalValido(it, question)
                }
            val motivo = when {
                texto == null &&
                    motivoCorte.isNotBlank() ->
                    motivoCorte
                texto == null -> "stream vazio"
                !completo -> motivoCorte
                else -> ""
            }
            val tipo = when {
                motivo.isBlank() -> TipoFalha.VAZIO
                motivoCorte.isNotBlank() -> tipoCorte
                else -> TipoFalha.VAZIO
            }
            if (motivo.isNotBlank() &&
                tipo != TipoFalha.CANCELADO &&
                !currentCoroutineContext().job
                    .isCancelled
            ) {
                registrarCooldown(
                    candidato, tipo,
                    retryAfterMs = retryAfterMs,
                )
            }
            Log.i(
                "ReiKilo",
                "stream provedor=" + candidato.provedor +
                    " model=$model ms=" +
                    (System.currentTimeMillis() -
                        inicio) +
                    " ok=${texto != null}" +
                    " completo=$completo",
            )
            return Tentativa(
                candidato, texto, motivo,
                tipo = tipo,
                completo = completo && texto != null,
            )
        } finally {
            registro.dispose()
            connection.disconnect()
        }
    }

    /** Motivo curto de HTTP nao-200. 402 nunca
     * vira pagamento: e falha do candidato. */
    fun motivoHttp(code: Int): String = when (code) {
        429 -> "limite 429"
        402 -> "402 sem pagar"
        else -> "HTTP $code"
    }

    /**
     * Delta de uma linha SSE "data: {...}": so
     * delta.content String conta (B10: content
     * array/objeto não vira texto). reasoning_content
     * (BlockRun/OVH mandam antes) e ignorado —
     * raciocinio nunca vira vitoria nem tela.
     */
    fun parseSseDelta(linha: String): String? {
        val root = parseSseJson(linha) ?: return null
        val delta = root.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("delta")
            ?: return null
        val content = delta.opt("content")
        return content as? String
    }

    /** finish_reason da linha SSE, se houver. */
    fun parseSseFinish(linha: String): String? {
        val root = parseSseJson(linha) ?: return null
        val first = root.optJSONArray("choices")
            ?.optJSONObject(0) ?: return null
        return first.opt("finish_reason") as? String
    }

    /**
     * Erro dentro de SSE com HTTP 200 (B10): motivo
     * curto nomeando o erro, pra cooldown e pra
     * falha honesta. Sem erro, null.
     */
    fun parseSseErro(linha: String): String? {
        val root = parseSseJson(linha) ?: return null
        if (!root.has("error") ||
            root.isNull("error")
        ) return null
        return "erro no stream (" +
            detalheErro(root.opt("error")) + ")"
    }

    /** Tipo estruturado do erro SSE: codigo
     * numerico do campo error vira tipo HTTP;
     * sem codigo, erro de corpo. Nunca substring
     * da mensagem. */
    fun parseSseErroTipo(linha: String): TipoFalha {
        val root = parseSseJson(linha)
            ?: return TipoFalha.ERRO_CORPO
        val erro = root.opt("error")
        val codigo = when (erro) {
            is JSONObject -> erro.opt("code")
            else -> null
        }
        val numero = when (codigo) {
            is Number -> codigo.toInt()
            is String -> codigo.toIntOrNull()
            else -> null
        }
        return if (numero != null &&
            numero in 300..599
        ) {
            tipoHttp(numero)
        } else {
            TipoFalha.ERRO_CORPO
        }
    }

    private fun parseSseJson(
        linha: String,
    ): JSONObject? {
        val limpa = linha.trim()
        if (!limpa.startsWith("data:")) return null
        val dados = limpa.removePrefix("data:").trim()
        if (dados.isEmpty() || dados == "[DONE]") {
            return null
        }
        return runCatching { JSONObject(dados) }
            .getOrNull()
    }

    /** Detalhe curto de um campo error (String ou
     * objeto com message/code), sem despejar o
     * corpo inteiro no motivo. */
    fun detalheErro(error: Any?): String =
        when (error) {
            is String -> error.take(80)
            is JSONObject -> listOf(
                error.opt("code")?.toString(),
                error.opt("message")?.toString(),
                error.opt("type")?.toString(),
            ).filter {
                !it.isNullOrBlank() && it != "null"
            }.joinToString(" ").take(80)
                .ifBlank { "sem detalhe" }
            else -> "sem detalhe"
        }

    private fun registrarFalha(motivo: String) {
        lastFailureReason = motivo.takeIf {
            it.isNotBlank()
        } ?: "os provedores gratuitos não responderam"
        lastFailureAtMs = System.currentTimeMillis()
        Log.i("ReiKilo", "falha total: $lastFailureReason")
    }

    /**
     * Corrida dos provedores: largada escalonada por
     * candidato, reserva largando na falha da frente
     * (B7), delay que não cabe no orcamento
     * descartado, primeira resposta completa boa
     * vence e volta na hora. Parcial truncado fica
     * de reserva enquanto a corrida procura um
     * completo dentro do budget (B9). Os perdedores
     * sao cancelados (disconnect) sem segurar o
     * retorno. Fim sempre sai no finally, inclusive
     * cancelado no delay (B1); cancelado nao
     * registra cooldown nem acelera reserva (B8).
     */
    private suspend fun corrida(
        candidatosBrutos: List<Candidato>,
        question: String,
        system: String,
        maxTokens: Int,
        budgetMs: Long,
        tentados: MutableSet<String>? = null,
    ): Tentativa {
        val candidatos = candidatosQueCabem(
            candidatosBrutos, budgetMs,
        )
        if (candidatos.isEmpty()) {
            return Tentativa(
                candidatosBrutos.firstOrNull()
                    ?: Candidato(
                        PROVEDOR_KILO, ENDPOINT_KILO,
                        MODELS[0], 0L,
                    ),
                null,
                "nenhuma reserva cabe no tempo " +
                    "que sobrou",
                tipo = TipoFalha.SEM_CANDIDATO,
                completo = false,
            )
        }
        val inicio = System.currentTimeMillis()
        val canal = Channel<Tentativa>(
            Channel.UNLIMITED,
        )
        val encerrado = AtomicBoolean(false)
        val sinais = candidatos.map {
            CompletableDeferred<Unit>()
        }
        val iniciados = candidatos.map {
            AtomicBoolean(false)
        }
        fun acelerarProximo() {
            if (encerrado.get()) return
            val restante = budgetMs -
                (System.currentTimeMillis() - inicio)
            if (restante <= 0L) return
            val proximo = candidatos.indices
                .firstOrNull {
                    !iniciados[it].get() &&
                        !sinais[it].isCompleted
                } ?: return
            sinais[proximo].complete(Unit)
        }
        val job = SupervisorJob(
            currentCoroutineContext().job,
        )
        val escopo = CoroutineScope(job + Dispatchers.IO)
        candidatos.forEachIndexed { indice, candidato ->
            escopo.launch {
                var tentativa: Tentativa? = null
                try {
                    if (candidato.delayMs > 0) {
                        withTimeoutOrNull(
                            candidato.delayMs,
                        ) { sinais[indice].await() }
                    }
                    iniciados[indice].set(true)
                    // Largou = tentado, mesmo se o
                    // deadline cancelar sem fim:
                    // retry nao repete quem travou
                    // nem desiste com reserva sem
                    // largar. Cancelado no delay
                    // nao entra e volta.
                    tentados?.add(
                        chaveCooldown(candidato),
                    )
                    tentativa = post(
                        candidato, question, system,
                        maxTokens,
                    )
                } catch (cancelled: CancellationException) {
                    tentativa = Tentativa(
                        candidato, null, "cancelado",
                        tipo = TipoFalha.CANCELADO,
                        completo = false,
                    )
                } catch (e: SocketTimeoutException) {
                    if (!job.isCancelled) {
                        registrarCooldown(
                            candidato,
                            TipoFalha.TIMEOUT,
                        )
                    }
                    tentativa = Tentativa(
                        candidato, null, "timeout",
                        tipo = TipoFalha.TIMEOUT,
                        completo = false,
                    )
                } catch (e: Exception) {
                    if (!job.isCancelled) {
                        registrarCooldown(
                            candidato, TipoFalha.REDE,
                        )
                    }
                    tentativa = Tentativa(
                        candidato, null,
                        "rede (${e.javaClass.simpleName})",
                        tipo = TipoFalha.REDE,
                        completo = false,
                    )
                } finally {
                    val resultado = tentativa
                        ?: Tentativa(
                            candidato, null, "cancelado",
                            tipo = TipoFalha.CANCELADO,
                            completo = false,
                        )
                    if (resultado.texto.isNullOrBlank() &&
                        resultado.tipo !=
                        TipoFalha.CANCELADO
                    ) {
                        acelerarProximo()
                    }
                    canal.trySend(resultado)
                }
            }
        }
        val motivos = mutableListOf<String>()
        var reserva: Tentativa? = null
        var fins = 0
        var proximoHedgeMs = inicio + HEDGE_MS
        try {
            while (true) {
                val t = withTimeoutOrNull(200L) {
                    canal.receive()
                }
                if (t != null) {
                    fins++
                    if (t.tipo !=
                        TipoFalha.CANCELADO
                    ) {
                        tentados?.add(
                            chaveCooldown(t.candidato),
                        )
                    }
                    when {
                        !t.texto.isNullOrBlank() &&
                            t.completo &&
                            textoFinalValido(
                                t.texto, question,
                            ) -> return t
                        !t.texto.isNullOrBlank() &&
                            reservaParcialValida(
                                t.texto,
                                pergunta = question,
                            ) != null &&
                            reserva == null ->
                            reserva = t
                        t.motivo.isNotBlank() &&
                            t.tipo !=
                            TipoFalha.CANCELADO ->
                            motivos +=
                                "${t.provedor}: " +
                                    t.motivo
                    }
                }
                val proximoDelay = candidatos
                    .indices.firstOrNull {
                        !iniciados[it].get()
                    }?.let { candidatos[it].delayMs }
                val decisao = decisaoEncerrarCorrida(
                    agoraMs =
                        System.currentTimeMillis(),
                    inicioMs = inicio,
                    budgetMs = budgetMs,
                    temVencedor = false,
                    ultimoProgressoMs = inicio,
                    fins = fins,
                    total = candidatos.size,
                    iniciados = iniciados.count {
                        it.get()
                    },
                    proximoDelayMs = proximoDelay,
                    primeiroTokenDeadlineMs =
                        primeiroTokenMs(budgetMs),
                )
                if (decisao != null) break
            }
            return reserva ?: Tentativa(
                candidatos.first(),
                null,
                if (motivos.isEmpty()) {
                    "nenhum provedor respondeu em " +
                        "${budgetMs / 1000}s"
                } else {
                    motivos.distinct()
                        .joinToString(", ")
                },
                completo = false,
            )
        } finally {
            // Cancela perdedores sem esperar: o
            // disconnect no post derruba a leitura.
            encerrado.set(true)
            job.cancel()
            canal.close()
        }
    }

    /**
     * Prompt orcado por secao: em vez do
     * corte cego no fim, o teto e gasto na
     * ordem restricoes, contexto, pergunta,
     * numeradas, fontes, cards, instrucao
     * e dados, cada secao com teto proprio
     * (cabeca+cauda, linha a linha nas
     * listas) e marcador de omissao quando
     * algo e cortado. Resultado <= teto.
     */
    fun promptOrcado(
        question: String,
        teto: Int,
    ): String {
        val original = question.trim()
        if (teto <= 0) return ""
        if (original.length <= teto) return original
        val marcador = "[... trecho omitido ...]"
        if (teto <= marcador.length) {
            return original.take(teto)
        }
        val listas = linkedMapOf(
            "restricoes" to mutableListOf<String>(),
            "contexto" to mutableListOf<String>(),
            "pergunta" to mutableListOf<String>(),
            "numeradas" to mutableListOf<String>(),
            "fontes" to mutableListOf<String>(),
            "cards" to mutableListOf<String>(),
            "instrucao" to mutableListOf<String>(),
            "dados" to mutableListOf<String>(),
        )
        var secaoAtual = "pergunta"
        for (bruta in original.lineSequence()) {
            val linha = bruta.trim()
            if (linha.isBlank()) continue
            val l = ReiRespostaCurta.norm(linha)
            val destino = when {
                linha.startsWith("Pergunta atual:") -> {
                    secaoAtual = "pergunta"
                    "pergunta"
                }
                linha.startsWith(
                    "Contexto da conversa:",
                ) || linha.startsWith("Ultimas trocas") ||
                    linha.startsWith("Contexto:") -> {
                    secaoAtual = "contexto"
                    "contexto"
                }
                linha.startsWith("Pessoa:") ||
                    linha.startsWith("Rei:") ||
                    linha.startsWith("A opcao") ||
                    linha.startsWith("Opcoes ja") ||
                    linha.startsWith("Aquele/esse") ->
                    "contexto"
                Regex("^\\d{1,2}[.)]\\s+")
                    .containsMatchIn(linha) ||
                    Regex("^\\[\\d{1,2}]")
                        .containsMatchIn(linha) ->
                    "numeradas"
                linha.startsWith("Cards anexados") ||
                    linha.startsWith("Cards que ja") -> {
                    secaoAtual = "cards"
                    "cards"
                }
                linha.startsWith("- ") &&
                    !linha.startsWith("- acao", true) ->
                    "cards"
                linha.startsWith("Fontes e extras") -> {
                    secaoAtual = "fontes"
                    "fontes"
                }
                linha.startsWith("Fonte:") ||
                    "pesquisa paralela" in l ||
                    "wikipedia" in l ||
                    "wikidata" in l ||
                    Regex(
                        "\\bsó (anilist|kitsu)\\b|" +
                            "\\b(somente|apenas) " +
                            "(anilist|kitsu)\\b|" +
                            "\\b(anilist|kitsu) " +
                            "(somente|apenas)\\b|" +
                            "fonte pedida|" +
                            "fonte exclusiva",
                    ).containsMatchIn(l) -> "fontes"
                linha.startsWith("Instrucao") ||
                    linha.startsWith("Instrução") ||
                    linha.startsWith(
                        "A pessoa pediu sem violencia",
                    ) -> {
                    secaoAtual = "instrucao"
                    "instrucao"
                }
                linha.startsWith("Dados de ferramenta") ||
                    linha.startsWith("Dados por item") ||
                    linha.startsWith(
                        "Resultado da ferramenta",
                    ) -> {
                    secaoAtual = "dados"
                    "dados"
                }
                Regex(
                    "^(restricao|preferencia):",
                ).containsMatchIn(l) ||
                    Regex(
                        "\\b(sem violencia|sem spoiler|" +
                            "não quero|" +
                            "nada de violencia|" +
                            "evitar violencia)\\b",
                    ).containsMatchIn(l) -> "restricoes"
                else -> secaoAtual
            }
            listas.getValue(destino) += linha
        }
        val secoes = listas.entries
            .filter { it.value.isNotEmpty() }
        val textos = secoes.map {
            it.value.joinToString("\n")
        }
        val fracoes = mapOf(
            "restricoes" to 0.15,
            "contexto" to 0.25,
            "pergunta" to 0.30,
            "numeradas" to 0.25,
            "fontes" to 0.15,
            "cards" to 0.25,
            "instrucao" to 0.10,
            "dados" to 1.0,
        )
        // Teto menos marcador e quebras entre
        // secoes; reserva minima pras secoes
        // seguintes não sumirem.
        val orcamento = teto - marcador.length -
            secoes.size
        val alocacoes = MutableList(secoes.size) { 0 }
        var alocado = 0
        for (i in secoes.indices) {
            val reserva = (i + 1 until secoes.size)
                .sumOf { minOf(textos[it].length, 100) }
            val tetoSecao = (
                orcamento *
                    fracoes.getValue(secoes[i].key)
                ).toInt()
            alocacoes[i] = minOf(
                textos[i].length,
                tetoSecao,
                (orcamento - alocado - reserva)
                    .coerceAtLeast(0),
            )
            alocado += alocacoes[i]
        }
        var sobra = orcamento - alocado
        for (i in secoes.indices) {
            if (sobra <= 0) break
            val extra = minOf(
                textos[i].length - alocacoes[i],
                sobra,
            )
            alocacoes[i] += extra
            sobra -= extra
        }
        fun renderizar(
            nome: String,
            linhas: List<String>,
            orc: Int,
        ): String {
            val texto = linhas.joinToString("\n")
            if (texto.length <= orc) return texto
            if (orc <= 0) return ""
            if (nome in setOf(
                    "cards", "numeradas",
                    "restricoes", "fontes",
                    "contexto",
                )
            ) {
                val porLinha = (
                    orc - (linhas.size - 1)
                    ) / linhas.size
                if (porLinha >= 10) {
                    return linhas.joinToString("\n") {
                        ReiContextoConversa
                            .truncarCabecaCauda(
                                it, porLinha,
                            )
                    }
                }
            }
            return ReiContextoConversa
                .truncarCabecaCauda(texto, orc)
        }
        val partes = secoes.mapIndexed { i, secao ->
            renderizar(
                secao.key, secao.value,
                alocacoes[i],
            )
        }.filter { it.isNotBlank() }
        return (partes + marcador)
            .joinToString("\n")
    }

    /** Prompt curto do retry: mesmo orcamento
     * por secao, teto de 8000. */
    fun promptCurto(question: String): String =
        promptOrcado(question, 8_000)

    /** Limite da pergunta montada sem corte
     * cego: restricao/card do fim sobrevivem. */
    fun limitarPergunta(question: String): String =
        promptOrcado(question, MAX_QUESTION_CHARS)

    private suspend fun post(
        candidato: Candidato,
        question: String,
        system: String,
        maxTokens: Int,
    ): Tentativa {
        if (!candidatoPermitido(candidato)) {
            return Tentativa(
                candidato, null,
                "fora da whitelist gratuita",
                tipo = TipoFalha.INVALIDA,
            )
        }
        tentativaTransporteTeste(
            candidato, stream = false,
            onPartial = null,
            question = question,
        )?.let { return it }
        val model = candidato.model
        val inicio = System.currentTimeMillis()
        val connection = URL(candidato.endpoint)
            .openConnection() as HttpURLConnection
        // Cancelar o perdedor da corrida desconecta
        // de verdade; sem issó a leitura bloqueante
        // segura a thread ate o readTimeout.
        val registro = currentCoroutineContext().job
            .invokeOnCompletion(onCancelling = true, invokeImmediately = true) { cause ->
                if (cause != null) {
                    runCatching {
                        connection.disconnect()
                    }
                }
            }
        try {
            connection.requestMethod = "POST"
            // Sem seguir redirect (B10).
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 14_000
            connection.doOutput = true
            cabecalhos(stream = false).forEach {
                (nome, valor) ->
                connection.setRequestProperty(nome, valor)
            }
            val body = buildRequestJson(
                model, question, system, maxTokens,
            ).toByteArray(Charsets.UTF_8)
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            val ttfbMs =
                System.currentTimeMillis() - inicio
            // Retry-After do 429/403 manda na pausa
            // do modelo; sem header, padrao 60s.
            // Lido tambem no 200 pra erro no corpo
            // com header não perder a janela.
            val retryAfterMs = parseRetryAfterMs(
                connection.getHeaderField(
                    "Retry-After",
                ),
            )
            if (code != 200) {
                // 429/402/400/404 e qualquer nao-200:
                // falha do candidato, corrida assume.
                // 402 nunca vira pagamento.
                val motivo = motivoHttp(code)
                if (!currentCoroutineContext().job
                        .isCancelled
                ) {
                    registrarCooldown(
                        candidato, tipoHttp(code),
                        retryAfterMs = retryAfterMs,
                    )
                }
                Log.i(
                    "ReiKilo",
                    "tentativa provedor=" +
                        candidato.provedor +
                        " model=$model ttfbMs=$ttfbMs " +
                        "status=$code",
                )
                return Tentativa(
                    candidato, null, motivo,
                    tipo = tipoHttp(code),
                )
            }
            // Leitura cortada no meio (medido ao vivo:
            // IncompleteRead) salva os bytes que ja
            // chegaram em vez de jogar a resposta fora.
            val text = lerSalvandoParcial(connection)
            // Erro no corpo 200, content nao
            // textual, vazio e truncado viram
            // motivo + cooldown (B8/B10), nunca
            // vitoria silenciosa.
            val parsed = parseContentDetalhado(
                text,
                ReiRespostaCurta
                    .tetoCaracteres(question),
                question,
            )
            if (parsed.motivo.isNotBlank() &&
                !currentCoroutineContext().job
                    .isCancelled
            ) {
                registrarCooldown(
                    candidato, parsed.tipo,
                    retryAfterMs = retryAfterMs,
                )
            }
            Log.i(
                "ReiKilo",
                "tentativa provedor=" +
                    candidato.provedor +
                    " model=$model ttfbMs=$ttfbMs " +
                    "ms=${System.currentTimeMillis() - inicio} " +
                    "status=200 ok=${parsed.texto != null}" +
                    " completo=${parsed.completo}",
            )
            return Tentativa(
                candidato, parsed.texto,
                parsed.motivo,
                tipo = parsed.tipo,
                completo = parsed.completo,
            )
        } finally {
            registro.dispose()
            connection.disconnect()
        }
    }

    private fun lerSalvandoParcial(
        connection: HttpURLConnection,
    ): String {
        val buffer = StringBuilder()
        try {
            connection.inputStream
                .bufferedReader(Charsets.UTF_8)
                .use { reader ->
                    val chunk = CharArray(4096)
                    while (buffer.length < 64_000) {
                        val n = reader.read(chunk)
                        if (n < 0) break
                        buffer.append(chunk, 0, n)
                    }
                }
        } catch (e: Exception) {
            // Parcial preservado: parseContent tenta
            // extrair o content mesmo com JSON cortado.
            Log.i(
                "ReiKilo",
                "leitura cortada, parcial=" +
                    "${buffer.length} chars",
            )
        }
        return buffer.toString()
    }

    /** Corpo da chamada: sistema + pergunta/contexto/dado resumido. */
    fun buildRequestJson(
        model: String,
        question: String,
        system: String = SYSTEM_PROMPT,
        maxTokens: Int =
            ReiRespostaCurta.TETO_TOKENS_PADRAO,
        stream: Boolean = false,
    ): String {
        val messages = JSONArray()
            .put(
                JSONObject()
                    .put("role", "system")
                    .put("content", system),
            )
            .put(
                JSONObject()
                    .put("role", "user")
                    .put(
                        "content",
                        limitarPergunta(
                            question.trim(),
                        ),
                    ),
            )
        return JSONObject()
            .put("model", model)
            .put("messages", messages)
            // Temperatura natural tambem no
            // factual: 0.2 fazia a mesma
            // pergunta voltar com a mesma frase
            // decorada (Rei, print Nyx). Verdade
            // quem guarda e prompt/ficha/gate.
            .put(
                "temperature",
                if (ReiRespostaCurta
                        .ehFactualSimples(question)
                ) {
                    0.65
                } else {
                    0.8
                },
            )
            .put(
                "top_p",
                if (ReiRespostaCurta
                        .ehFactualSimples(question)
                ) {
                    0.92
                } else {
                    0.9
                },
            )
            .put("max_tokens", maxTokens)
            .put("stream", stream)
            .toString()
    }

    /** Resultado do parse do corpo: texto, motivo
     * de falha/cooldown e se veio completo. */
    data class ResultadoParse(
        val texto: String?,
        val motivo: String,
        val completo: Boolean,
        val tipo: TipoFalha = TipoFalha.VAZIO,
    )

    /**
     * Extrai o texto da resposta com motivo (B8/B9/
     * B10): erro no corpo 200, content não String,
     * vazio/nulo e lixo/think/ingles obvio sao
     * falha do modelo; finish_reason=length e JSON
     * cortado sao parcial truncado (reserva, nunca
     * vitoria sem retry).
     */
    fun parseContentDetalhado(
        body: String,
        teto: Int = MAX_ANSWER_CHARS,
        pergunta: String? = null,
    ): ResultadoParse {
        val root = runCatching { JSONObject(body) }
            .getOrNull()
        if (root != null) {
            val temChoices = root
                .optJSONArray("choices")
                ?.optJSONObject(0) != null
            if (!temChoices &&
                root.has("error") &&
                !root.isNull("error")
            ) {
                val erroObj = root.opt("error")
                val codigoErro = when (erroObj) {
                    is JSONObject ->
                        when (val c =
                            erroObj.opt("code")) {
                            is Number -> c.toInt()
                            is String ->
                                c.toIntOrNull()
                            else -> null
                        }
                    else -> null
                }
                return ResultadoParse(
                    null,
                    "erro no corpo 200 (" +
                        detalheErro(erroObj) + ")",
                    completo = false,
                    tipo = if (codigoErro != null &&
                        codigoErro in 300..599
                    ) {
                        tipoHttp(codigoErro)
                    } else {
                        TipoFalha.ERRO_CORPO
                    },
                )
            }
            val first = root.optJSONArray("choices")
                ?.optJSONObject(0)
            val message = first?.optJSONObject("message")
            if (message != null &&
                !message.isNull("content")
            ) {
                val bruto = message.opt("content")
                val content = when (bruto) {
                    is String -> bruto
                    is org.json.JSONArray -> {
                        val partes = mutableListOf<String>()
                        var textual = true
                        for (i in 0 until bruto.length()) {
                            val txt = (bruto.opt(i)
                                as? JSONObject)
                                ?.opt("text") as? String
                            if (txt == null) {
                                textual = false
                                break
                            }
                            partes += txt
                        }
                        if (textual) {
                            partes.joinToString("")
                        } else {
                            null
                        }
                    }
                    else -> null
                }
                if (content == null) {
                    return ResultadoParse(
                        null,
                        "content não textual",
                        completo = false,
                        tipo = TipoFalha.NAO_TEXTUAL,
                    )
                }
                val texto = content
                    .takeUnless { vazamentoMeta(it, pergunta) }
                    ?.let { sanitize(it, teto = teto) }
                    ?.takeIf {
                        textoFinalValido(it, pergunta)
                    }
                if (texto != null) {
                    val finish = first
                        .opt("finish_reason") as? String
                    return ResultadoParse(
                        texto,
                        if (finish == "length") {
                            "resposta truncada " +
                                "(length)"
                        } else {
                            ""
                        },
                        completo = finish != "length",
                        tipo = if (finish == "length") {
                            TipoFalha.TRUNCADO
                        } else {
                            TipoFalha.VAZIO
                        },
                    )
                }
                return ResultadoParse(
                    null,
                    if (content.isBlank()) {
                        "resposta vazia"
                    } else {
                        "resposta invalida"
                    },
                    completo = false,
                    tipo = if (content.isBlank()) {
                        TipoFalha.VAZIO
                    } else {
                        TipoFalha.INVALIDA
                    },
                )
            }
            val textoChoice = first
                ?.opt("text") as? String
            if (!textoChoice.isNullOrBlank()) {
                val texto = textoChoice
                    .takeUnless { vazamentoMeta(it, pergunta) }
                    ?.let { sanitize(it, teto = teto) }
                    ?.takeIf {
                        textoFinalValido(it, pergunta)
                    }
                if (texto != null) {
                    return ResultadoParse(
                        texto, "", completo = true,
                        tipo = TipoFalha.VAZIO,
                    )
                }
            }
            return ResultadoParse(
                null, "resposta vazia",
                completo = false,
                tipo = TipoFalha.VAZIO,
            )
        }
        val parcial = extrairContentParcial(body)
            ?.takeUnless { vazamentoMeta(it, pergunta) }
            ?.let { sanitize(it, teto = teto) }
            ?.takeIf {
                textoFinalValido(it, pergunta)
            }
        return ResultadoParse(
            parcial,
            if (parcial == null) {
                "resposta vazia ou cortada"
            } else {
                "resposta truncada (cortada)"
            },
            completo = false,
            tipo = if (parcial == null) {
                TipoFalha.VAZIO
            } else {
                TipoFalha.TRUNCADO
            },
        )
    }

    fun parseContent(
        body: String,
        pergunta: String? = null,
    ): String? =
        parseContentDetalhado(
            body, pergunta = pergunta,
        ).texto

    /**
     * Content de JSON truncado: acha "content":"..."
     * e le a string ate onde chegou, desescapando.
     * Parcial curto demais não vira resposta.
     */
    fun extrairContentParcial(body: String): String? {
        val marca = body.indexOf("\"content\"")
        if (marca < 0) return null
        var i = body.indexOf(':', marca)
        if (i < 0) return null
        i++
        while (i < body.length &&
            body[i].isWhitespace()
        ) i++
        if (i >= body.length || body[i] != '"') {
            return null
        }
        i++
        val out = StringBuilder()
        while (i < body.length) {
            val c = body[i]
            when {
                c == '"' -> break
                c == '\\' && i + 1 < body.length -> {
                    when (val esc = body[i + 1]) {
                        'n' -> out.append('\n')
                        't' -> out.append('\t')
                        'r' -> out.append('\r')
                        'u' -> {
                            val hex = body.substring(
                                i + 2,
                                minOf(i + 6, body.length),
                            )
                            hex.toIntOrNull(16)?.let {
                                out.append(it.toChar())
                            }
                            i += 4
                        }
                        else -> out.append(esc)
                    }
                    i += 2
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        val texto = out.toString().trim()
        return texto.takeIf { it.length >= 40 }
    }

    private val palavrasIngles = setOf(
        "the", "and", "you", "are", "with", "this",
        "that", "for", "your", "not", "but", "can",
        "will", "have", "from", "they", "what",
        "when", "there", "sorry", "cannot",
        "is", "it", "to", "of", "in", "on", "very",
        "really", "good", "great", "recommend",
        "watch", "because", "about", "would",
        "should", "i",
    )
    // Sem palavras ambiguas com o ingles
    // ("do", "no", "a"): elas não provam portugues.
    private val palavrasPortugues = setOf(
        "de", "que", "para", "com",
        "voce", "você", "um", "uma", "nao", "não",
        "da", "na", "por", "mais",
        "como", "esse", "essa", "eu",
        "ele", "ela", "isso", "muito", "bem",
        "é", "são", "está", "foi", "tem", "vai",
        "vale", "pena", "bom", "boa", "recomendo",
        "indico", "sugiro", "emociona", "porque",
        "também", "tambem", "então", "entao",
        "olha", "quer", "gosto", "assistir",
        "e", "pelo", "pela", "pelos", "pelas",
        "ao", "aos",
    )

    private fun palavrasDe(texto: String): List<String> =
        Regex("[a-zà-ÿ']+")
            .findAll(texto.lowercase())
            .map { it.value }.toList()

    /** Sinal de portugues: palavra-funcao ou
     * acento tipico. Titulo estrangeiro sozinho
     * não prova idioma nenhum. */
    fun sinalPortugues(texto: String): Boolean {
        if (texto.any { it in "ãõçáéíóúâêôà" }) {
            return true
        }
        return palavrasDe(texto).any {
            it in palavrasPortugues
        }
    }

    /** Ingles obvio (rodada 3): vale tambem pro
     * curto — 3+ palavras-funcao do ingles e
     * nenhum sinal de portugues ja reprova, sem
     * esperar 60 chars. Titulo em ingles dentro
     * de resposta em portugues não dispara
     * porque o portugues esta presente. */
    fun inglesObvio(texto: String): Boolean {
        // Titulo em negrito nao e idioma da
        // resposta: "the/of/in" do titulo
        // nao descarta opiniao em portugues.
        val semTitulo = texto.replace(
            Regex("\\*\\*[^*]+\\*\\*"), " ",
        )
        val palavras = palavrasDe(semTitulo)
        val ingles = palavras.count {
            it in palavrasIngles
        }
        return ingles >= 3 &&
            !sinalPortugues(semTitulo)
    }


    /** Vazamento meta do provedor (instrucao
     * interna em ingles vazando na resposta):
     * nunca e fala do Rei. */
    fun vazamentoPlanejamento(
        texto: String?,
        pergunta: String? = null,
    ): Boolean {
        val t = texto.orEmpty()
        // Planejamento vazado (print 10941):
        // modelo de raciocinio despejou o rascunho
        // em ingles dentro do content, misturado
        // com a fala em portugues. InglesObvio nao
        // pegava porque havia portugues junto.
        // Detectar = descartar o candidato e deixar
        // o proximo modelo responder; nunca limpar
        // o rascunho e fingir que foi fala limpa.
        // Print 10971: "We need 2 sentences?"
        // no fim da fala boa e planejamento
        // inteiro nos papeis de parede
        // (": first phrase verdict: ... Then
        // justification: mention that ... Keep
        // it to 2-3 sentences. Must be one
        // paragraph only. No extra. Must be
        // friendly, warm, patient."). Os
        // padroes antigos exigiam "must be N
        // sentences"/"first sentence" e nao
        // conheciam essas formas.
        if (Regex(
                "(?i)(must be \\d+(?:\\s*-\\s*\\d+)?" +
                    " sentences|let'?s craft|" +
                    "(?:we|i) need (?:to )?" +
                    "(?:\\d+|two|three|a few)? ?" +
                    "sentences|need (?:\\d+|two|" +
                    "three)(?:\\s*-\\s*\\d+)? " +
                    "sentences|keep it to|" +
                    "keep (?:it|this|the answer|" +
                    "the response) (?:to|under|" +
                    "short|brief)|must be (?:one|" +
                    "a single|1) paragraph|" +
                    "one paragraph only|" +
                    "single paragraph|must be " +
                    "(?:friendly|warm|patient|" +
                    "short|brief|concise|direct|" +
                    "natural|careful)|" +
                    "(?:first|second|third) phrase|" +
                    "phrase verdict|" +
                    "(?:verdict|justification)\\s*:|" +
                    "then justification|" +
                    "mention that the|no extra\\s*[.!]|" +
                    "we need to (?:keep|make|" +
                    "ensure|write|say|mention|" +
                    "include|avoid|start|end|be)|" +
                    "i need to (?:keep|make|ensure|" +
                    "write|say|mention|include|" +
                    "avoid|start|end|be)|" +
                    "should be (?:\\d+|two|three|" +
                    "one paragraph|short|brief)|" +
                    "(?:primeira|segunda|terceira) " +
                    "frase\\s*:|(?:veredito|" +
                    "justificativa)\\s*:|" +
                    "(?:precisa|deve|tem que) " +
                    "(?:ser|ter) (?:uma?|\\d+|" +
                    "duas|três|tres) (?:frases?|" +
                    "parágrafos?|paragrafos?)|" +
                    "manter (?:em|com) (?:\\d+|" +
                    "duas|três|tres) frases|" +
                    "um parágrafo só|um paragrafo " +
                    "so|" +
                    "let me (?:craft|think)|" +
                    "\\(?(?:first|second|third) sentence" +
                    "\\s*[:.)]|that'?s (?:two|three|\\d+)" +
                    " sentences|need to ensure|" +
                    "also need to|we need to wrap|" +
                    "need to wrap it in|the instruction\\s*:|" +
                    "wait,? that repeats|" +
                    "actually,? the title is|" +
                    "(?:the )?(?:response|answer|sentence)" +
                    " should (?:include|be|start)|" +
                    "bold the title|wrap it in \\*\\*|" +
                    "markdown s[oó] negrito|" +
                    "i should (?:respond|answer|write|" +
                    "mention|include)|" +
                    "we should (?:respond|answer|write)|" +
                    "thinking process|chain of thought|" +
                    "(?:wait|hmm|okay|ok|so|now),?\\s+" +
                    "(?:need|should|must|keep|write|" +
                    "say|mention|start|end|make|" +
                    "ensure|respond|answer|add|" +
                    "avoid|include)\\b|" +
                    "need to (?:keep|maintain|write|" +
                    "say|mention|include|avoid|" +
                    "start|end|make|ensure|respond|" +
                    "answer|be)\\b|" +
                    "need (?:a |the )?(?:second|" +
                    "third|another|final|closing|" +
                    "opening) sentence|" +
                    "(?:that'?s|that is|this is) " +
                    "(?:one|a|the|first|second|" +
                    "third) sentence|" +
                    "(?:second|third|first) sentence" +
                    " (?:justification|verdict|:)|" +
                    "sentence (?:justification|" +
                    "verdict)|no line breaks?|" +
                    "line breaks?|" +
                    "keep (?:it |this )?(?:in )?" +
                    "(?:one|a single) paragraph|" +
                    "(?:draft|drafting|planning) " +
                    "(?:the )?(?:answer|response|" +
                    "reply)|(?:the )?(?:answer|" +
                    "response) (?:should|must|" +
                    "needs to) (?:be|start|end|" +
                    "include|mention))",
            ).containsMatchIn(t)
        ) {
            return true
        }
        // Rascunho comecando com dois-pontos
        // (": first phrase verdict: ..."):
        // fala do Rei nunca comeca assim.
        if (Regex("^\\s*:\\s").containsMatchIn(t)) {
            return true
        }
        // Imperativo instrucional em ingles
        // com palavra meta, misturado ou nao
        // com portugues: "mention that ...",
        // "keep ... sentences". Titulo em
        // ingles, citacao e ensinar traducao
        // ("Use \"good morning\" para...")
        // nao tem palavra meta e nao morrem.
        val qNorm = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        val pediuIngles = listOf(
            "ingles", "english", "tradu",
            "como se diz", "como fala",
            "in english",
        ).any { it in qNorm }
        if (!pediuIngles && Regex(
                "(?i)(?:^|[.!?]\\s+)(?:mention|" +
                    "note|remember|make sure|" +
                    "ensure|keep|avoid|include|" +
                    "add|start|begin|end)\\b" +
                    "[^.!?]{0,70}\\b(?:sentence|" +
                    "sentences|paragraph|verdict|" +
                    "justification|friendly|warm|" +
                    "patient|portuguese|markdown)" +
                    "\\b",
            ).containsMatchIn(t)
        ) return true
        // Rascunho citado + veredito em ingles
        // (print idiomas): Use "..." Good.
        if (Regex(
                "(?i)\\b(?:use|say|write|start with|" +
                    "begin with|respond with|" +
                    "answer with|go with)\\s*:?\\s*" +
                    "[\"“'][^\"”']{1,160}[\"”']\\s*" +
                    "(?:that'?s\\s+)?(?:good|perfect|" +
                    "great|nice|ok|okay|right|exactly|" +
                    "that works)\\b",
            ).containsMatchIn(t)
        ) return true
        // Fragmento cortado no inicio + meta:
        // "ção. Use ..." nao e palavra.
        if (Regex(
                "^\\s*(?:ção|ções|mente|ando|endo|" +
                    "indo|ado|ada|ados|adas|idade|" +
                    "ância|ência|agem|mento)\\.\\s+" +
                    "(?i:use|say|write|good|perfect|" +
                    "great|ok|okay|now|then|next)\\b",
            ).containsMatchIn(t)
        ) return true
        // Rascunho citado repetido logo depois.
        val rascunho = Regex(
            "(?i)(?:^|[.!?]\\s+)(?:use|say|write|" +
                "start with|begin with|respond with|" +
                "answer with)\\s*:?\\s*[\"“']" +
                "([^\"”']{3,160})[\"”']\\s*",
        ).find(t)
        if (rascunho != null) {
            val citado = rascunho.groupValues[1]
                .trim().removeSuffix(".")
            val depois = t.substring(
                rascunho.range.last + 1,
            ).trimStart()
            if (citado.isNotEmpty() &&
                depois.startsWith(citado)
            ) return true
        }
        // Gate por frase (print 10971):
        // planejamento em ingles misturado
        // com fala em portugues e invisivel
        // pro inglesObvio global (sinal PT
        // desliga). Frase predominantemente
        // instrucional em ingles, sem sinal
        // PT nela, mata mesmo com PT no
        // resto. Titulo em negrito e citacao
        // entre aspas saem antes; ingles
        // pedido pelo usuario nao morre aqui.
        val qNormFrase = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        val pediuInglesFrase = listOf(
            "ingles", "english", "tradu",
            "como se diz", "como fala",
            "in english",
        ).any { it in qNormFrase }
        if (!pediuInglesFrase) {
            // Video 10971: rascunho citava a
            // fala em aspas curvas/simples e o
            // portugues citado desligava o
            // gate da frase de planejamento.
            val semTituloCitacao = t
                .replace(
                    Regex("\\*\\*[^*]+\\*\\*"),
                    " ",
                )
                .replace(
                    Regex("\"[^\"]{0,200}\""),
                    " ",
                )
                .replace(
                    Regex("“[^”]{0,200}”"),
                    " ",
                )
                .replace(
                    Regex("‘[^’]{0,200}’"),
                    " ",
                )
                .replace(
                    Regex("'[^']{3,200}'"),
                    " ",
                )
            val metaIngles = setOf(
                "need", "must", "should",
                "keep", "sentence", "sentences",
                "paragraph", "verdict",
                "justification", "mention",
                "ensure", "respond", "answer",
                "write", "friendly", "warm",
                "patient", "brief", "concise",
                "only", "extra", "first",
                "second", "third", "then",
                "next", "make", "sure", "wait",
                "line", "breaks", "draft",
                "response", "reply", "user",
                "question", "tone", "format",
                "length", "words", "portuguese",
                "instruction", "prompt",
                "final", "closing", "opening",
                "start", "end", "avoid",
                "include", "add", "say", "use",
            )
            // Fragmento de planejamento nem
            // sempre fecha frase: corta tambem
            // em dois-pontos/ponto-e-virgula.
            // Duas palavras meta + ingles na
            // mesma frase ja e rascunho, nao
            // fala do Rei em portugues.
            val vazouFrase = semTituloCitacao
                .split(
                    Regex("(?<=[.!?])\\s+|[:;]\\s+"),
                )
                .any { frase ->
                    val palavras = palavrasDe(frase)
                    palavras.count {
                        it in metaIngles ||
                            it in palavrasIngles
                    } >= 3 &&
                        palavras.count {
                            it in metaIngles
                        } >= 2 &&
                        !sinalPortugues(frase)
                }
            if (vazouFrase) return true
        }
        // Meta curta solta: frase inglesa de
        // planejamento entre fala em portugues.
        if (Regex(
                "(?i)(?:^|[.!?]\\s+)(?:good|perfect|" +
                    "great|okay|now respond|now answer|" +
                    "final answer)\\.\\s+\\p{Lu}",
            ).containsMatchIn(t) &&
            Regex("(?i)\\b(?:use|say|write)\\s*[\"“']")
                .containsMatchIn(t)
        ) return true
        return false
    }

    fun vazamentoMeta(
        texto: String?,
        pergunta: String? = null,
    ): Boolean {
        val t = texto.orEmpty()
        if (vazamentoPlanejamento(t, pergunta)) {
            return true
        }
        if (Regex(
                "(?i)(\\b(?:a |essa |minha )?ferramenta\\s+" +
                    "(?:encontrou|achou|buscou|pesquisou|consultou|" +
                    "retornou|localizou|trouxe|identificou|selecionou)\\b|" +
                    "a ferramenta (?:nao|não) " +
                    "(?:separa|trouxe|achou)|" +
                    "cards? anexados?|os cards|" +
                    "a pergunta se |" +
                    "posso tentar buscar em " +
                    "outro lugar|dados de " +
                    "ferramenta|resultado da " +
                    "ferramenta|nao da pra " +
                    "identificar especificamente|" +
                    "não dá pra identificar " +
                    "especificamente|" +
                    "pode dar uma olhada nas " +
                    "discussoes|olhada nas " +
                    "discussoes e reviews|" +
                    "a nota que vemos|" +
                    "pode nao refletir so|" +
                    "nao tenho acesso a " +
                    "informacoes atualizadas|" +
                    "não tenho acesso a " +
                    "informações atualizadas|" +
                    "olhada diretamente nas|" +
                    "plataformas de discussao|" +
                    "plataformas de discussão|" +
                    "nao tenho essa informacao|" +
                    "não tenho essa informação|" +
                    "nao tenho informacao|" +
                    "não tenho informação|" +
                    "nao tem noticias confirmadas|" +
                    "não tem notícias confirmadas|" +
                    "sem confirmacao oficial|" +
                    "sem confirmação oficial|" +
                    "especulacao e discussoes|" +
                    "especulação e discussões|" +
                    "possiveis rumores|" +
                    "possíveis rumores|" +
                    "nao tenho informacoes especificas|" +
                    "não tenho informações específicas|" +
                    "dados em tempo real|" +
                    "eu entendo que voce quer saber|" +
                    "eu entendo que você quer saber|" +
                    "a ferramenta so|" +
                    "a ferramenta só|" +
                    "eu sei que voce quer saber|" +
                    "eu sei que você quer saber|" +
                    "vamos dar uma olhada|" +
                    "eu tenho acesso a|" +
                    "vamos ver o que esta acontecendo|" +
                    "vamos ver o que está acontecendo|" +
                    "nao consigo pegar|" +
                    "não consigo pegar|" +
                    "pelo que eu lembro|" +
                    "dar uma conferida|" +
                    "opa, pessoal|" +
                    "should be bold|" +
                    "the question:|" +
                    "so we answer|" +
                    "ele foi criado por|" +
                    "o rei foi criado)",
            ).containsMatchIn(t)
        ) return true
        return Regex(
            "(?i)\\b(ensure no markdown|" +
                "no markdown|without markdown|" +
                "do not use markdown|" +
                "no extra (?:text|commentary|words)|" +
                "answer only|respond only|" +
                "answer in portuguese|" +
                "respond in portuguese|" +
                "the user (?:wants|asked|is asking)|" +
                "we need to (?:respond|answer)|" +
                "i should (?:respond|answer)|" +
                "as an ai(?: language model)?|" +
                "system prompt|internal instruction)" +
                "\\b",
        ).containsMatchIn(t)
    }

    /** Capacidade falsa sobre Rei/ReiAnix
     * (print 10947 + regra de verdade do
     * Rei): a identidade inventou jogos,
     * livros e pedidos. So verdade
     * confirmada sobre o Rei/ReiAnix:
     * biblioteca e player local de anime,
     * catalogo e recomendacoes. Afirmar
     * funcao que o app não tem descarta o
     * candidato e o proximo modelo
     * responde, igual ao vazamento.
     * Conversa geral sobre jogo/livro sem
     * atribuir ao Rei/ReiAnix não e
     * bloqueada, e negacao ("não e
     * streaming") e a verdade. */
    /** Pergunta cuja resposta esta na
     * ficha de verdades (topico estreito,
     * nao basta citar ReiAnix): decide
     * punicao de evasao. Pergunta fora da
     * ficha ("o ReiAnix tem o anime X?",
     * modo offline, tamanho do app) segue
     * honesta com "nao sei". */
    fun perguntaDaFicha(
        pergunta: String?,
    ): Boolean {
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        if (q.isBlank()) return false
        val itens = listOf(
            "papeis de parede",
            "papel de parede", "wallpapers",
            "avatares", "avatar",
            "itens exclusivos",
        ).any { it in q }
        if (itens) return true
        if ("compr" in q && "gratuit" in q) {
            return true
        }
        val identidade = listOf(
            "quem e voce", "quem criou",
            "quem fez voce", "quem e o rei",
            "seu nome", "se apresenta",
            "me apresenta",
        ).any { it in q }
        if (identidade) return true
        val contextoApp =
            perguntaSobreReiAnix(pergunta) ||
                listOf(
                    "reianix", "o app", "voce",
                    "o rei",
                ).any { it in q }
        if (!contextoApp) return false
        return listOf(
            "idioma", "traducao", "gratis",
            "gratuit", "compras", "streaming",
            "catalogo online", "baixar",
            "download", "biblioteca",
            "player", "favoritos",
            "minha lista", "historico",
            "continuar assistindo", "legenda",
            "tema claro", "tema escuro",
            "temas", "transmitir", "pra tv",
            "para tv", "velocidade",
            "autoplay", "timer", "sono",
            "anilist", "kitsu", "metadados",
            "favoritar", "memoria",
            "assiste junto", "voz alta",
            "notifica", "sincroniza",
            "jogos", "livros", "pedidos",
            "o que voce faz",
            "o que voce consegue",
            "o que voce pode",
            "o que voce sabe fazer",
            "suas funcoes", "suas capacidades",
            "pra que serve", "para que serve",
            "como funciona o app",
            "funcoes do app",
        ).any { it in q }
    }

    /** Fuga da ficha (print 10971): modelo
     * vencedor ignorou a ficha e respondeu
     * "Nao sei se todos os papeis de
     * parede sao gratis... nao menciona
     * explicitamente... entre em contato
     * com o suporte do ReiAnix". Gate
     * antigo so conhecia substring colada
     * ("nao sei se sao") e nenhum padrao
     * de suporte/menciona: escapou por
     * construcao. Agora evasao em
     * pergunta da ficha descarta inteiro
     * e o proximo modelo responde, em
     * parcial/final/reserva/streaming/ask
     * (tudo passa por capacidadeFalsa/
     * textoFinalValido). Suporte inventado
     * nunca: ficha nao tem suporte nem
     * canal de contato. "Sao gratis, sim"
     * e negacao verdadeira passam; fora
     * da ficha, "nao sei" honesto passa. */
    fun fugaDaFicha(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        )
        if (t.isBlank()) return false
        // Suporte/canal inventado: mandar
        // procurar suporte e inventar
        // funcao, em qualquer pergunta.
        // Negacao honesta ("nao tenho canal
        // de suporte") nao casa imperativo.
        val suporte = listOf(
            Regex(
                "\\b(consulte|verifique|" +
                    "confira|procure|acione|" +
                    "fale|contate|busque|" +
                    "entre em contato)\\b" +
                    "[^.!?]{0,40}" +
                    "\\b(suporte|atendimento)\\b",
            ),
            Regex(
                "\\bsuporte (do|tecnico do|" +
                    "tecnico) reianix\\b",
            ),
            Regex(
                "\\bentre em contato\\b" +
                    "[^.!?]{0,30}" +
                    "\\b(equipe|suporte|" +
                    "atendimento)\\b",
            ),
        )
        if (suporte.any { padrao ->
                padrao.findAll(t).any { m ->
                    val antes = t.substring(
                        maxOf(
                            0, m.range.first - 24,
                        ),
                        m.range.first,
                    )
                    "nao " !in antes &&
                        "nunca" !in antes
                }
            }
        ) return true
        // Negar existencia de fato da
        // ficha (print 10971): "Nao, nao
        // tem papel de parede no ReiAnix...
        // sem loja ou catalogo de imagens".
        // Papeis existem e sao gratis.
        // Negacao verdadeira fora da lista
        // (nao tem compras/jogos/streaming,
        // sem catalogo online) nao casa:
        // item negado aqui so fato que a
        // ficha afirma existir.
        if (perguntaDaFicha(pergunta)) {
            val itemFicha =
                "(pap(el|eis) de parede|" +
                    "wallpapers?|avatares?|" +
                    "itens exclusivos|traducao|" +
                    "idiomas?|favoritos|" +
                    "minha lista|historico|" +
                    "continuar assistindo|" +
                    "legendas?|temas?|" +
                    "transmitir|autoplay|" +
                    "timer de sono|velocidade|" +
                    "memoria|biblioteca|" +
                    "player local|" +
                    "catalogo de imagens)"
            val negaExistencia = listOf(
                Regex(
                    "\\bnao (tem(?!\\s+" +
                        "(custo|preco|compras?|" +
                        "pagamento|valor|taxa)" +
                        "\\b)|possui|" +
                        "oferece|existe|ha|" +
                        "traz|inclui|suporta|" +
                        "permite)\\b[^.!?,]{0,18}" +
                        "\\b$itemFicha\\b",
                ),
                Regex(
                    "\\b$itemFicha\\b" +
                        "[^.!?]{0,24}" +
                        "\\bnao (existe|" +
                        "tem(?!\\s+(custo|preco|" +
                        "compras?|pagamento|" +
                        "valor|taxa)\\b)|" +
                        "esta disponivel|" +
                        "estao disponiveis)\\b",
                ),
                Regex(
                    "\\bsem (loja|catalogo|" +
                        "colecao) de imagens\\b",
                ),
            )
            if (negaExistencia.any {
                    it.containsMatchIn(t)
                }
            ) return true
        }
        if (!perguntaDaFicha(pergunta)) {
            return false
        }
        // Print 10971: pergunta da ficha
        // caiu em pesquisa com limite e o
        // modelo respondeu "a pesquisa
        // principal demorou demais e eu
        // parei ela no limite... nao
        // consegui confirmar... posso
        // tentar de novo para verificar".
        // Fato da ficha nao precisa
        // pesquisa: desculpa de limite/
        // demora/confirmar descarta e o
        // proximo modelo responde direto.
        if (Regex(
                "\\b(pesquisa|busca)\\b" +
                    "[^.!?]{0,40}\\b(demorou|" +
                    "limite|parei|parou)\\b|" +
                    "\\bparei\\b[^.!?]{0,30}" +
                    "\\blimite\\b|" +
                    "\\bnao consegui confirmar\\b|" +
                    "\\btentar de novo\\b" +
                    "[^.!?]{0,40}\\b(verificar|" +
                    "confirmar)\\b",
            ).containsMatchIn(t)
        ) return true
        // Fato ja afirmado: evasao sobre
        // outro detalhe nao mata resposta
        // certa ("Sao gratis, sim. Nao sei
        // a quantidade."). Afirmacao colada
        // em "nao sei se sao gratis" nao
        // conta como afirmacao.
        fun afirmado(padrao: Regex): Boolean =
            padrao.findAll(t).any { m ->
                val antes = t.substring(
                    maxOf(0, m.range.first - 48),
                    m.range.first,
                )
                "nao sei" !in antes &&
                    "nao tenho" !in antes &&
                    "nao posso" !in antes
            }
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        val gratisAfirmado = afirmado(
            Regex(
                "\\b(sao|e|eh) (todos )?" +
                    "(gratis|gratuitos?)\\b",
            ),
        ) || afirmado(
            Regex(
                "\\btodos (sao )?" +
                    "(gratis|gratuitos)\\b",
            ),
        )
        val idiomasAfirmado = afirmado(
            Regex(
                "\\b(30|trinta)\\s+" +
                    "(idiomas?|linguas?)\\b",
            ),
        )
        if (gratisAfirmado &&
            listOf(
                "gratis", "gratuit", "papeis",
                "avatares", "itens", "compr",
            ).any { it in q }
        ) return false
        if (idiomasAfirmado &&
            ("idioma" in q || "traducao" in q)
        ) return false
        val evasao = listOf(
            Regex("\\bnao sei\\b"),
            Regex(
                "\\bnao (tenho|ha|posso|" +
                    "consigo|da pra|" +
                    "e possivel|tenho como)\\b" +
                    "[^.!?]{0,30}" +
                    "\\b(confirmacao|" +
                    "informacoes?|mencao|" +
                    "dados|afirmar|confirmar|" +
                    "saber|dizer)\\b",
            ),
            Regex(
                "\\bnao (menciona|mencionam|" +
                    "informa|informam|" +
                    "especifica|detalha|consta|" +
                    "diz|dizem|indica|indicam)\\b",
            ),
            Regex(
                "\\bnao (foi|esta|e|eh|foram|" +
                    "estao) (mencionad\\w+|" +
                    "informad\\w+|" +
                    "especificad\\w+|" +
                    "confirmad\\w+|detalhad\\w+)\\b",
            ),
            Regex(
                "\\bsem (informacoes?|" +
                    "confirmacao|mencao|dados)\\b",
            ),
            Regex(
                "\\bprefiro nao " +
                    "(inventar|afirmar|chutar)\\b",
            ),
            Regex("\\bnao disponho\\b"),
            Regex("\\bnao tenho certeza\\b"),
            Regex(
                "\\b(consulte|verifique|" +
                    "confira|olhe|veja|" +
                    "procure)\\b[^.!?]{0,40}" +
                    "\\b(configuracoes|" +
                    "secao de|menu de|temas|" +
                    "suporte|atendimento)\\b",
            ),
        )
        val achados = evasao.flatMap {
            it.findAll(t).toList()
        }
        if (achados.isEmpty()) return false
        // Multi mista: evasao so mata se a
        // clausula cita o assunto da ficha;
        // "nao sei" da outra parte, fora da
        // ficha, continua honesto.
        val qCrua = pergunta?.let {
            ReiRespostaCurta
                .perguntaCruaDoPrompt(it)
        }.orEmpty()
        if (ReiRespostaCurta
                .segmentarTodas(qCrua).size < 2
        ) return true
        return achados.any { m ->
            val inicio = t.lastIndexOfAny(
                charArrayOf('.', '!', '?', ';'),
                m.range.first,
            ) + 1
            val fim = t.indexOfAny(
                charArrayOf('.', '!', '?', ';'),
                m.range.last,
            ).let {
                if (it < 0) t.length else it
            }
            val clausula = t.substring(
                inicio, fim,
            )
            listOf(
                "reianix", "idioma", "papeis",
                "papel de parede", "avatares",
                "itens", "gratis", "gratuit",
                "app", "suporte",
            ).any { it in clausula }
        }
    }

    fun capacidadeFalsaReiAnix(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        )
        if (t.isBlank()) return false
        // Fuga da ficha (print 10971, mesmo
        // APK acertando e errando conforme o
        // modelo vencedor): pergunta cuja
        // resposta esta na ficha nao aceita
        // nao sei/nao menciona/consulte
        // suporte; descarta e o proximo
        // modelo responde com o fato.
        if (fugaDaFicha(pergunta, texto)) {
            return true
        }
        // ReiAnix e app, nunca plataforma
        // (Rei, print 11043): citar
        // plataforma referindo ao ReiAnix
        // descarta mesmo em negacao
        // desnecessaria ("itens pagos na
        // plataforma"). So vale responder
        // disso se perguntarem plataforma/
        // streaming ou o que e o ReiAnix.
        val qPlataforma = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        if ("plataforma" in t &&
            perguntaSobreReiAnix(pergunta) &&
            listOf(
                "plataforma", "streaming",
                "o que e o reianix",
                "o que e esse app",
            ).none { it in qPlataforma }
        ) return true
        // Fato da ficha: traducao do app tem
        // 30 idiomas. Numero diferente, ou
        // "não tenho essa informacao" sobre
        // idiomas do ReiAnix, descarta e o
        // proximo modelo responde.
        val qIdiomas = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        val perguntaIdiomas =
            ("idioma" in qIdiomas ||
                "traducao" in qIdiomas) &&
                perguntaSobreReiAnix(pergunta)
        if (perguntaIdiomas) {
            val numeros = mapOf(
                "um" to 1, "dois" to 2,
                "tres" to 3, "quatro" to 4,
                "cinco" to 5, "seis" to 6,
                "sete" to 7, "oito" to 8,
                "nove" to 9, "dez" to 10,
                "quinze" to 15, "vinte" to 20,
                "trinta" to 30,
                "quarenta" to 40,
                "cinquenta" to 50,
            )
            val dito = Regex(
                "\\b(\\d{1,3}|" +
                    numeros.keys.joinToString("|") +
                    ")\\s+(idiomas?|linguas?)\\b",
            ).find(t)?.groupValues?.get(1)
            val valor = dito?.toIntOrNull()
                ?: dito?.let { numeros[it] }
            if (valor != null && valor != 30) {
                return true
            }
            if (valor == null && listOf(
                    "nao tenho essa informacao",
                    "nao tenho informacao",
                    "nao sei quantos",
                    "nao disponho de dados",
                    "prefiro nao inventar um " +
                        "numero",
                ).any { it in t }
            ) return true
        }
        // Fato da ficha (print 10971):
        // sem compras, papeis de parede,
        // avatares e itens exclusivos sao
        // todos gratuitos. "Nao tenho
        // confirmacao" sobre isso descarta
        // e o proximo modelo responde.
        val perguntaGratis =
            (listOf(
                "papeis de parede",
                "papel de parede", "avatares",
                "itens exclusivos",
            ).any { it in qIdiomas } ||
                // Correcao do usuario (print):
                // "se nao tem compras entao sao
                // gratuitos?" sem repetir item.
                ("compr" in qIdiomas &&
                    "gratuit" in qIdiomas)) &&
                listOf(
                    "gratis", "gratuit", "pago",
                    "paga", "compr",
                ).any { it in qIdiomas }
        // Print 11043: acertou gratis mas
        // acrescentou informacao
        // desnecessaria ("nao ha colecao
        // tematica de anime nem itens
        // pagos na plataforma"). So o fato
        // pedido; plataforma nunca (e
        // app). Se a pessoa perguntou
        // disso, responder vale.
        if (perguntaGratis &&
            listOf(
                "colecao tematica",
                "itens pagos", "plataforma",
            ).any { it in t } &&
            listOf(
                "colecao", "tematica",
                "plataforma",
            ).none { it in qIdiomas }
        ) return true
        if (perguntaGratis && listOf(
                "nao tenho confirmacao",
                "nao ha confirmacao",
                "sem confirmacao sobre",
                "nao posso confirmar",
                "nao posso afirmar",
                "nao tenho essa informacao",
                "nao tenho informacao",
                "nao sei se sao",
                "nao sei dizer",
            ).any { it in t }
        ) return true
        // Detalhe inventado do app fora da
        // ficha (print 10971): acertou gratis,
        // mas inventou colecao de wallpapers
        // inspirados em animes populares como
        // Horimiya, puxando anime do contexto.
        // Papeis/avatares/itens nao sao
        // inspirados em anime; afirmar isso,
        // colecao/tema de anime ou quantidade
        // inventada descarta e o proximo
        // modelo responde. Negacao verdadeira
        // ("nao sao inspirados") passa.
        val perguntaItens = listOf(
            "papeis de parede",
            "papel de parede", "avatar",
            "itens exclusivos", "wallpaper",
        ).any { it in qIdiomas }
        val textoItens = listOf(
            "papeis de parede",
            "papel de parede", "avatar",
            "itens exclusivos", "wallpaper",
        ).any { it in t }
        // Troca de wallpaper/avatar/moldura
        // (2026-12-29): agora EXISTE acao real
        // por cards no chat, entao prometer a
        // troca e verdade; negar que consegue
        // ("nao consigo trocar", "troque voce
        // no perfil") e falso e descarta, o
        // proximo modelo responde o fato.
        if (perguntaItens || textoItens) {
            val negacoes = listOf(
                "\\bnao (consigo|posso)\\b" +
                    "[^.!?]{0,40}\\b(trocar|" +
                    "mudar|aplicar|colocar)\\b",
                "\\bnao (troco|mudo|aplico)\\b",
                "\\b(troque|mude|aplique) " +
                    "(voce|vc)\\b[^.!?]{0,40}" +
                    "\\b(perfil|configuracoes|" +
                    "ajustes)\\b",
                "\\bso (voce|vc) (consegue|pode)\\b" +
                    "[^.!?]{0,30}\\b(trocar|" +
                    "mudar)\\b",
            )
            if (negacoes.any {
                    Regex(it).containsMatchIn(t)
                }
            ) return true
            // Alegacao de troca ja feita pelo
            // modelo e falsa: quem troca e o
            // fluxo local de cards/confirmacao,
            // nunca o texto do provedor.
            if (Regex(
                    "\\b(troquei|mudei|apliquei|" +
                        "coloquei)\\b[^.!?]{0,40}" +
                        "\\b(wallpaper|papel de " +
                        "parede|avatar|moldura|" +
                        "idioma|nome do perfil)\\b",
                ).containsMatchIn(t)
            ) return true
        }
        if ((perguntaItens || textoItens) &&
            (perguntaSobreReiAnix(pergunta) ||
                "reianix" in t)
        ) {
            // Item do app (print 11043:
            // "avatar fofinho" virou avatar
            // de personagem do Horimiya):
            // personagem so pune item do
            // app, nao opiniao de anime.
            val itemDoApp = perguntaItens ||
                Regex(
                    "\\b(avatares?|papeis de " +
                        "parede|papel de parede|" +
                        "wallpapers?) (no|do|da|" +
                        "de) reianix\\b",
                ).containsMatchIn(t)
            val detalhes = listOf(
                "inspirad\\w+ em animes?",
                "basead\\w+ em animes?",
                "colecao[^.!?]{0,40}animes?",
                "tematic\\w+ de animes?",
                "tema de animes?",
                "animes populares",
                "personagens de animes?",
                "\\d+\\s+(papeis de parede|" +
                    "wallpapers|avatares)",
            ) + if (itemDoApp) {
                listOf(
                    "avatares?[^.!?]{0,60}" +
                        "personagens?",
                    "personagens?[^.!?]{0,60}" +
                        "avatares?",
                    "(papeis de parede|" +
                        "wallpapers?)" +
                        "[^.!?]{0,60}" +
                        "personagens?",
                    "personalizar[^.!?]{0,50}" +
                        "personagens?",
                )
            } else {
                emptyList()
            }
            val inventado = detalhes.any { d ->
                Regex("\\b$d\\b")
                    .findAll(t).any { m ->
                        val antes = t.substring(
                            maxOf(
                                0,
                                m.range.first - 32,
                            ),
                            m.range.first,
                        )
                        !Regex(
                            "\\b(nao|nunca|nem|" +
                                "sem)\\b[^.!?]*$",
                        ).containsMatchIn(antes) &&
                            !Regex(
                                "\\b(nao|nunca|" +
                                    "nem|sem)\\b",
                            ).containsMatchIn(m.value)
                    }
            }
            if (inventado) return true
        }
        val termos = listOf(
            "jogos?", "jogar", "games?",
            "livros?", "pedidos?",
            "encomendas?", "compras?",
            "(?:uma )?plataforma" +
                "(?: de| para| online)?",
            "streaming", "catalogo online",
            "baix\\w+ episodios?",
            "download de episodios?",
        )
        // Termo afirmado: ocorrencia sem
        // negacao logo antes dela.
        fun afirmado(termo: String): Boolean =
            Regex("\\b$termo\\b")
                .findAll(t).any { m ->
                    val antes = t.substring(
                        maxOf(
                            0, m.range.first - 32,
                        ),
                        m.range.first,
                    )
                    !Regex(
                        "\\b(nao|nunca|nem|sem|" +
                            "nada de)\\b[^.!?]*$",
                    ).containsMatchIn(antes)
                }
        val termosAfirmados = termos.filter {
            afirmado(it)
        }
        if (termosAfirmados.isEmpty()) {
            return false
        }
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        // Usuario pediu o tema: conversa
        // geral vale; so nao vale atribuir
        // a funcao ao ReiAnix.
        val usuarioPediuTema = termos.any {
            Regex("\\b$it\\b")
                .containsMatchIn(q)
        }
        // Gate so pune AFIRMACAO sobre
        // Rei/ReiAnix na mesma clausula.
        // Termo solto em opiniao de anime
        // (livro original, plataforma onde
        // assistir, jogo de olhares) nunca
        // descarta resposta valida.
        val clausulas = t.split(
            Regex("[.!?;\\n]+"),
        ).filter { it.isNotBlank() }
        fun atribuido(
            clausula: String,
            termoFalso: String,
        ): Boolean {
            // Metafora/obra nao e funcao:
            // "clima de livro", "livro
            // original/ilustrado", "esse
            // livro" em opiniao nao descarta.
            if (Regex(
                    "\\b(clima de|parece|como " +
                        "um|como uma|jeito de|" +
                        "ar de)\\b[^.!?]{0,24}" +
                        "\\b$termoFalso\\b",
                ).containsMatchIn(clausula) ||
                Regex(
                    "\\b(esse|este|livro " +
                        "original|livro " +
                        "ilustrado)\\b",
                ).containsMatchIn(clausula) &&
                termoFalso in listOf(
                    "livros?", "jogos?",
                )
            ) return false
            if (!Regex("\\b$termoFalso\\b")
                    .containsMatchIn(clausula)
            ) return false
            // "ReiAnix tem/oferece/e ... termo"
            if (Regex(
                    "\\b(reianix|o rei)\\b" +
                        "[^.!?]{0,40}" +
                        "\\b(tem|oferece|permite|" +
                        "faz|serve|e uma?|inclui|" +
                        "traz)\\b[^.!?]{0,40}" +
                        "\\b$termoFalso\\b",
                ).containsMatchIn(clausula)
            ) return true
            // "posso/consigo/ajudo ... com termo"
            if (Regex(
                    "\\b(posso|consigo|ajudo|" +
                        "ajudar|ofereco|permito)\\b" +
                        "[^.!?]{0,40}\\b(com|sobre)\\b" +
                        "[^.!?]{0,40}" +
                        "\\b$termoFalso\\b",
                ).containsMatchIn(clausula)
            ) return true
            // Identidade listando escopo falso:
            // "fui feito pra ajudar... pedidos"
            if (Regex(
                    "\\b(fui feito|fui criado|" +
                        "sou o rei|mascote|" +
                        "assistente virtual)\\b",
                ).containsMatchIn(clausula) &&
                Regex(
                    "\\b(ajud\\w+|respond\\w+|" +
                        "explorar|dicas de|serve|" +
                        "feito pra|criado pra)\\b",
                ).containsMatchIn(clausula)
            ) return true
            return false
        }
        if (termosAfirmados.any { termo ->
                clausulas.any {
                    atribuido(it, termo)
                }
            }
        ) {
            return true
        }
        if (usuarioPediuTema) return false
        // Pergunta sobre Rei/ReiAnix e
        // afirmacao curta de existencia:
        // "Tem sim, dicas de jogos."
        val perguntaSobreRei = listOf(
            "quem e voce", "quem criou",
            "quem fez voce", "quem e o rei",
            "seu nome", "o que voce faz",
            "o que voce consegue",
            "o que voce pode",
            "o que voce sabe fazer",
            "voce consegue", "voce pode",
            "suas funcoes", "suas capacidades",
            "pra que serve", "para que serve",
            "se apresenta", "me apresenta",
            "reianix",
        ).any { it in q }
        if (!perguntaSobreRei) return false
        return clausulas.any { clausula ->
            termosAfirmados.any { termo ->
                Regex("\\b$termo\\b")
                    .containsMatchIn(clausula)
            } &&
                Regex(
                    "^\\s*(tem|sim|consigo|" +
                        "posso|oferece|permite|" +
                        "inclui)\\b",
                ).containsMatchIn(clausula)
        }
    }

    /** Tira clausula/linha meta, aspas em volta
     * da resposta inteira e a mesma resposta
     * duplicada (paragrafo ou frases repetidas
     * em sequencia). Conteudo legitimo fica. */
    private fun semVazamentoMetaEDuplicacao(
        texto: String,
    ): String {
        var t = texto
        // Clausula meta no fim/meio: sai só ela.
        t = t.replace(
            Regex(
                "(?i)\\s*\\(?\\b(ensure no markdown|" +
                    "no markdown|without markdown|" +
                    "do not use markdown|" +
                    "no extra (?:text|commentary|words)|" +
                    "answer only|respond only|" +
                    "answer in portuguese|" +
                    "respond in portuguese|" +
                    "the user (?:wants|asked|is asking)|" +
                    "we need to (?:respond|answer)|" +
                    "i should (?:respond|answer)|" +
                    "as an ai(?: language model)?|" +
                    "system prompt|internal instruction)" +
                    "\\b[^.!?\\n)]*[.!?]?\\)?",
            ),
            "",
        )
        // Copia entre aspas + mesma resposta fora
        // das aspas: as aspas não sao fala do Rei.
        if (t.trimStart().firstOrNull() in
            listOf('"', '\u201c')
        ) {
            t = t.replace("\"", "")
                .replace("\u201c", "")
                .replace("\u201d", "")
        }
        // Aspas em volta da resposta inteira.
        t = t.trim()
        if (t.length >= 2 &&
            ((t.first() == '"' && t.last() == '"') ||
                (t.first() == '\u201c' &&
                    t.last() == '\u201d'))
        ) {
            t = t.substring(1, t.length - 1).trim()
        }
        // Paragrafo identico repetido sai.
        fun chave(parte: String): String =
            parte.lowercase()
                .trim(' ', '"', '\u201c', '\u201d')
                .replace(Regex("\\s+"), " ")
        val paragrafos = t.split(Regex("\\n+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy(::chave)
        t = paragrafos.joinToString("\n")
        // Mesma sequencia de frases duas vezes
        // (com ou sem aspas na primeira copia).
        val frases = t.split(
            Regex("(?<=[.!?])\\s+"),
        ).map { it.trim() }.filter {
            it.isNotBlank()
        }
        if (frases.size >= 2 &&
            frases.size % 2 == 0
        ) {
            val metade = frases.size / 2
            if (frases.take(metade).map(::chave) ==
                frases.drop(metade).map(::chave)
            ) {
                t = frases.take(metade)
                    .joinToString(" ")
            }
        }
        // Frase identica colada em sequencia.
        val semColada = mutableListOf<String>()
        for (frase in t.split(
            Regex("(?<=[.!?])\\s+"),
        ).map { it.trim() }.filter {
            it.isNotBlank()
        }) {
            if (semColada.lastOrNull()
                    ?.let(::chave) != chave(frase)
            ) {
                semColada += frase
            }
        }
        // So achata quando houve duplicacao de
        // frase; multi numerada mantem linhas.
        if (semColada.size != frases.size &&
            !Regex("(?m)^\\s*\\d{1,2}[.)]\\s+")
                .containsMatchIn(t)
        ) {
            t = semColada.joinToString(" ")
        }
        return t.trim()
    }

    /** Print Black Clover 2026-12-30:
     * resposta parou no meio da frase
     * ("desenvolvimento de Asta e") e foi
     * pra tela. Sem pontuacao final e
     * terminando em ligacao = cortada,
     * descarta e o proximo modelo
     * responde inteiro. Resposta curta
     * completa nao e punida. */
    fun respostaCortada(texto: String?): Boolean {
        val t = texto?.trim().orEmpty()
        if (t.length < 60) return false
        if (t.last() in ".!?…\")”") return false
        val ultima = ReiRespostaCurta.norm(t)
            .split(Regex("[^a-z0-9]+"))
            .lastOrNull { it.isNotBlank() }
            .orEmpty()
        // Sem pontuacao so e evidencia quando termina numa
        // ligacao/preposicao: texto completo pode usar outro
        // fechamento legitimo ou vir em stream sem ponto ainda.
        return ultima in setOf(
            "e", "de", "do", "da", "dos", "das",
            "com", "para", "pra", "que", "o", "a",
            "os", "as", "um", "uma", "em", "no",
            "na", "se", "mas", "ou", "como",
            // Fragmentos frequentes de palavra interrompida no stream.
            "ajeit", "inacab", "incomplet", "desenvolv",
            "acontec", "moviment", "coment", "elogi",
            "recomend", "continu", "finaliz", "episod",
            "temporad", "personag", "funcion", "surpreend",
            "respond", "pensand", "falav", "m",
        ) || t.endsWith(",")
    }

    /** Print Black Clover 2026-12-30:
     * "vale a pena?" repetiu a redacao da
     * fala anterior. Trecho longo igual ao
     * da ultima fala do Rei no contexto
     * descarta e o proximo modelo fala
     * com palavras novas. */
    fun repetiuFalaAnterior(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val anterior = pergunta.orEmpty()
            .lines()
            .lastOrNull { it.startsWith("Rei:") }
            ?.removePrefix("Rei:")
            .orEmpty()
        if (anterior.isBlank()) return false
        fun palavras(x: String) =
            ReiRespostaCurta.norm(x)
                .replace("**", " ")
                .split(Regex("[^a-z0-9]+"))
                .filter { it.isNotBlank() }
        val antes = palavras(anterior)
        val agora = palavras(texto.orEmpty())
        if (antes.size < 8 || agora.size < 8) {
            return false
        }
        val trechos = antes.windowed(8)
            .map { it.joinToString(" ") }
            .toSet()
        return agora.windowed(8).any {
            it.joinToString(" ") in trechos
        }
    }

    /** Texto final aceitavel: nao-branco, sem
     * think vazando, sem vazamento meta e sem
     * ingles obvio. Resposta curta completa
     * ("Sim.") vale. */
    fun textoFinalValido(
        texto: String?,
        pergunta: String? = null,
    ): Boolean {
        val limpo = texto?.trim().orEmpty()
        if (limpo.isBlank()) return false
        if ("<think>" in limpo.lowercase()) {
            return false
        }
        if (limpo.none { it.isLetter() }) return false
        if (vazamentoMeta(limpo, pergunta)) {
            return false
        }
        // Validador comunidade (2026-12-30):
        // pergunta do que o pessoal fala nao
        // aceita textao de modelo solto sem
        // fonte; descarta e o proximo responde.
        val qComunidade = pergunta.orEmpty()
            .lowercase()
        if (("pessoal" in qComunidade ||
                "comunidade" in qComunidade) &&
            ("falando" in qComunidade ||
                "fala" in qComunidade) &&
            limpo.length > 320
        ) return false
        if (capacidadeFalsaReiAnix(
                pergunta, limpo,
            )
        ) return false
        if (identidadeCurtaDemais(
                pergunta, limpo,
            ) || identidadeContinuou(
                pergunta, limpo,
            )
        ) return false
        if (correcaoIgnorada(
                pergunta, limpo,
            )
        ) return false
        if (comparacaoReputacaoEscolheuLado(
                pergunta, limpo,
            )
        ) return false
        if (recomendacaoForaDoPedido(
                pergunta, limpo,
            ) || recomendacaoRepetiuMostrados(
                pergunta, limpo,
            )
        ) return false
        if (respostaLongaDemais(
                pergunta, limpo,
            ) || prefixoAberturaFora(
                pergunta, limpo,
            )
        ) return false
        if (respostaCortada(limpo)) return false
        if (repetiuFalaAnterior(pergunta, limpo)) {
            return false
        }
        return !inglesObvio(limpo)
    }

    /** Opiniao pedida sem veredito na
     * primeira frase (print 11043: "e
     * bom" virou sinopse "e um anime
     * encantador... A historia segue...").
     * Padrao 10971: veredito direto +
     * frase media. Sem veredito descarta
     * e o proximo modelo responde. Multi
     * e factual nao sao punidos. */
    fun opiniaoSemVeredito(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = sentidoDaPergunta(pergunta)
        if (q.isBlank()) return false
        if (ReiRespostaCurta
                .segmentarTodas(q).size >= 2
        ) return false
        val pediuOpiniao = listOf(
            "e bom", "e boa", "e ruim",
            "vale a pena", "vale apena",
            "compensa", "presta",
            "e otimo", "e otima",
            "acha bom", "acha boa",
        ).any { it in q }
        if (!pediuOpiniao) return false
        val primeira = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).replace("**", "")
            .split(Regex("[.!?]"))
            .firstOrNull().orEmpty()
        val veredito = Regex(
            "\\b(e bom|e boa|muito bom|" +
                "muito boa|e otimo|e otima|" +
                "excelente|perfeito|perfeita|" +
                "vale a pena|vale apena|" +
                "compensa|presta|e ruim|" +
                "nao e bom|nao e boa|fraco|" +
                "fraca|mediocre|sim|nao)\\b",
        )
        return !veredito.containsMatchIn(primeira)
    }

    /** Resposta longa so quando pedirem
     * explicar/detalhar (Rei, print 10971):
     * padrao 2 frases medias, 2 a 3 no
     * maximo. Textao sem pedido descarta
     * e o proximo modelo responde. Multi
     * e explicacao pedida nao sao punidas. */
    fun respostaLongaDemais(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        if (q.isBlank()) return false
        if (ReiRespostaCurta
                .segmentarTodas(q).size >= 2
        ) return false
        if (ReiRespostaCurta.pedeDetalhe(q) ||
            listOf(
                "explica", "explicar",
                "explicacao", "detalha",
                "detalhar", "detalhes",
                "aprofunda", "aprofundar",
                "sinopse", "resumo", "resume",
                "me conta sobre", "conta mais",
                "como termina", "final de",
                "final do", "final da",
            ).any { it in q }
        ) return false
        val t = texto.orEmpty().trim()
        val frases = t.split(
            Regex("(?<=[.!?])\\s+"),
        ).count { it.isNotBlank() }
        // Print 11043: 3 frases longas de
        // sinopse (383/472 chars) passavam
        // no teto antigo. Padrao 10971 e
        // veredito + frase media; 3 frases
        // so curtas, comparacao/recomen-
        // dacao em 2 frases nao sao punidas.
        return (frases >= 2 && t.length > 380) ||
            (frases >= 3 && t.length > 360) ||
            (frases >= 5 && t.length > 300) ||
            (frases > 3 && t.length > 650) ||
            t.length > 1100
    }

    /** Identidade aprovada pelo Rei
     * (2026-12-29), redacao exata em 1
     * frase longa: nunca descartada como
     * curta demais, nem no parcial que ja
     * chegou nela. Outra identidade em 1
     * frase so (print 10961) continua
     * descartada e o proximo modelo
     * responde. Multi com outro pedido
     * junto nao e punida. */
    /** Identidade exata com continuacao
     * inventada depois: nao encolhe no
     * streaming, mata o candidato na
     * hora. Prefixo ainda crescendo pra
     * frase exata nao e punido aqui. */
    // Identidade por faceta (Reinan,
    // 2026-12-29): a frase exata aprovada
    // e SO pra pergunta junta quem e +
    // quem criou. Criador sozinho = so
    // quem criou. Quem e sozinho = so
    // quem ele e, sem criador. Nome
    // sozinho = so o nome. Capacidade
    // junto soma 1 frase verdadeira,
    // sem repetir a frase completa fora
    // da junta.
    private fun facetasIdentidade(
        q: String,
    ): Triple<Boolean, Boolean, Boolean> {
        val criador = listOf(
            "quem criou voce", "quem te criou",
            "quem fez voce", "quem te fez",
            "quem fez o rei", "quem e seu criador",
            "seu criador", "foi criado por quem",
            "quem te programou",
            "quem programou voce",
            "quem te desenvolveu",
            "quem desenvolveu voce",
        ).any { it in q }
        val quem = listOf(
            "quem e voce", "quem voce e",
            "o que voce e", "voce e quem",
            "quem e o rei", "se apresenta",
            "se apresente",
        ).any { it in q }
        val nome = listOf(
            "seu nome", "teu nome",
            "como voce se chama",
            "como te chamam",
        ).any { it in q }
        return Triple(quem, criador, nome)
    }

    private fun pedeCapacidade(q: String) =
        listOf(
            "consegue fazer", "pode fazer",
            "sabe fazer", "o que voce faz",
            "voce faz o que", "suas funcoes",
            "suas capacidades",
            "como voce pode me ajudar",
            "voce consegue",
        ).any { it in q }

    /** Correcao verdadeira do usuario
     * (Reinan): aceita com desculpa e
     * corrige, sem repetir a resposta
     * anterior nem a recusa. Candidato
     * que ignora a correcao descarta e
     * o proximo modelo responde. */
    fun correcaoIgnorada(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        val corrigiu = listOf(
            "voce errou", "ta errado",
            "esta errado", "nao foi isso",
            "eu perguntei", "mandei falar",
            "mandei voce falar", "eu disse",
            "eu falei", "corrige isso",
            "corrija isso", "voce entendeu errado",
            "entendeu errado", "nao e isso",
            "so perguntei", "eu so perguntei",
            "eu so mandei",
        ).any { it in q }
        if (!corrigiu) return false
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).trim()
        if (t.isBlank()) return false
        val aceitou = listOf(
            "foi mal", "desculpa", "perdao",
            "voce tem razao", "tem razao",
            "verdade,", "verdade.", "corrigindo",
        ).any { t.startsWith(it) }
        return !aceitou
    }

    // Gate de identidade sem frase pronta
    // (Reinan): quem responde e o modelo,
    // natural. Gate so barra faceta fora
    // do perguntado nesta mensagem ou
    // fato faltando/errado; turno anterior
    // nao junta quem e + quem criou.
    fun identidadeContinuou(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        val (quem, criador, nome) =
            facetasIdentidade(q)
        if (!quem && !criador && !nome) {
            return false
        }
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).trim()
        if (t.isBlank()) return false
        val apresenta = listOf(
            "eu sou o rei", "sou o rei",
            "mascote e assistente virtual",
            "mascote e o assistente virtual",
        ).any { it in t }
        val citaCriador = listOf(
            "fui criado", "criado pela equipe",
            "equipe do reianix me criou",
            "equipe do reianix criou",
            "me criou foi a equipe",
        ).any { it in t }
        // Criador sozinho (incl. "me conta
        // mais sobre quem criou"): apresentar
        // quem ele e nao foi perguntado.
        if (criador && !quem && !nome &&
            apresenta
        ) return true
        // Quem/nome sozinho: criador nao foi
        // perguntado.
        if ((quem || nome) && !criador &&
            citaCriador
        ) return true
        return false
    }

    fun identidadeCurtaDemais(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        val (quem, criador, nome) =
            facetasIdentidade(q)
        if (!quem && !criador && !nome) {
            return false
        }
        if (listOf(
                "recomenda", "indica",
                "episodio", "nota de",
                "sinopse", "vale a pena",
                "e bom",
            ).any { it in q }
        ) return false
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).trim()
        if (t.isBlank()) return true
        if (correcaoIgnorada(pergunta, texto)) {
            return true
        }
        // Fato por faceta, redacao livre do
        // modelo: criador exige equipe do
        // ReiAnix criando; quem exige Rei
        // mascote/assistente do ReiAnix;
        // nome exige Rei. Fora da faceta
        // quem barra e identidadeContinuou.
        val fatoCriador =
            listOf(
                "equipe do reianix",
                "equipe reianix",
                "equipe do rei anix",
                "equipe rei anix",
                "equipe por tras do reianix",
                "equipe por tras de reianix",
            ).any { it in t } &&
                listOf(
                    "criado", "criou", "cria",
                    "feito", "fez", "desenvolveu",
                    "desenvolvido",
                ).any { it in t }
        val fatoQuem = "rei" in t &&
            listOf(
                "mascote", "assistente virtual",
            ).any { it in t } &&
            "reianix" in t
        val fatoNome = Regex(
            """\brei\b""",
        ).containsMatchIn(t)
        val incompleta = when {
            criador && (quem || nome) ->
                !fatoCriador || !fatoQuem
            criador -> !fatoCriador
            quem -> !fatoQuem
            else -> !fatoNome
        }
        if (incompleta) return true
        if (pedeCapacidade(q)) {
            // "fui criado para ajudar" e parte da identidade, nao
            // responde a pergunta "voce consegue fazer isso?".
            // A resposta precisa declarar a capacidade no presente.
            val capacidade = listOf(
                "consigo sim", "sim, consigo",
                "posso sim", "sim, posso",
                "consigo fazer", "posso fazer",
                "eu consigo", "eu posso",
                "consigo recomendar", "posso recomendar",
                "consigo consultar", "posso consultar",
                "consigo ajudar", "posso ajudar",
                "eu faço", "eu faco",
            ).any { it in t }
            if (!capacidade) return true
        }
        return false
    }

    // Continuacao curta herda o sentido da
    // ultima pergunta da pessoa no contexto:
    // "Witch e bom?" -> "e horimiya?" pede
    // opiniao igual. Sem herdar, "E bom, sim"
    // virava reserva, nenhum modelo vencia,
    // todos largavam queimando cota e o
    // deadline externo cortava antes da
    // reserva sair (print 2026-12-30).
    private fun sentidoDaPergunta(
        pergunta: String?,
    ): String {
        val crua = pergunta?.let {
            ReiRespostaCurta
                .perguntaCruaDoPrompt(it)
        }.orEmpty()
        val q = ReiRespostaCurta.norm(crua)
        val continuacao = q.length <= 60 &&
            Regex(
                "^(e|e o|e a|e esse|e essa|" +
                    "e quanto a|quanto a)\\b",
            ).containsMatchIn(q)
        if (!continuacao) return q
        val antes = pergunta.orEmpty()
            .substringBefore("Pergunta atual:")
        val ultimaPessoa = antes.lineSequence()
            .map { it.trim() }
            .lastOrNull { it.startsWith("Pessoa:") }
            ?: return q
        val anterior = ReiRespostaCurta.norm(
            ultimaPessoa.removePrefix("Pessoa:"),
        )
        var herdado = q
        if (listOf(
                "e bom", "eh bom", "e boa",
                "e ruim", "e otimo", "e otima",
                "e excelente", "e perfeito",
                "e perfeita",
            ).any { it in anterior }
        ) herdado += " e bom"
        if (listOf(
                "vale a pena", "vale apena",
                "vale assistir", "vale ver",
                "compensa",
            ).any { it in anterior }
        ) herdado += " vale a pena"
        return herdado
    }

    /** Abertura fora do sentido da
     * pergunta (Rei, print 10964):
     * Vale a pena so se perguntaram;
     * veredito de qualidade (bom, otimo,
     * muito bom, perfeito, excelente) so
     * se perguntaram qualidade, variando
     * a abertura sem molde fixo;
     * comparacao nunca abre assim sem
     * perguntarem.
     * Nao e descarte seco: vira reserva
     * e o proximo modelo assume; sem
     * nada melhor, a reserva sai.
     * Multi fora (cada item tem seu
     * sentido). */
    fun aberturaForaDoSentido(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = sentidoDaPergunta(pergunta)
        if (q.isBlank()) return false
        if (ReiRespostaCurta
                .segmentarTodas(q).size >= 2
        ) return false
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).removePrefix("**").trimStart()
        val pediuVale = listOf(
            "vale a pena", "vale apena",
            "vale assistir", "vale ver",
            "compensa", "vale meu tempo",
            "vale o tempo",
        ).any { it in q }
        val pediuBom = listOf(
            "e bom", "eh bom", "e boa",
            "eh boa", "e muito bom",
            "e muito boa", "e otimo",
            "e otima", "eh otimo",
            "eh otima", "e excelente",
            "e perfeito", "e perfeita",
        ).any { it in q }
        val abreVale = listOf(
            "vale a pena", "nao vale a pena",
            "vale sim", "compensa, sim",
            "compensa sim", "nao compensa",
        ).any { t.startsWith(it) }
        // Variacoes boas de abertura sao
        // bem-vindas no sentido certo; fora
        // dele, caem igual ao molde antigo.
        val abreBom = listOf(
            "e bom", "e boa", "nao e bom",
            "nao e boa", "e muito bom",
            "e muito boa", "e otimo",
            "e otima", "e excelente",
            "e perfeito", "e perfeita",
            "ele e bom", "ele e muito bom",
            "ele e otimo", "ele e excelente",
            "ele e perfeito", "ela e boa",
            "ela e muito boa", "ela e otima",
            "ela e excelente", "ela e perfeita",
            "acho otimo", "acho excelente",
            "acho perfeito",
        ).any { t.startsWith(it) }
        // Molde de recomendacao fora de
        // recomendacao tambem e abertura
        // fora do sentido.
        val pediuRecomendacao = listOf(
            "recomenda", "indica", "sugere",
            "algo pra assistir", "algo para assistir",
            "quero um anime", "anime de",
        ).any { it in q }
        val abreMolde = listOf(
            "que tal ", "eu sugiro", "eu indico",
        ).any { t.startsWith(it) }
        return (abreVale && !pediuVale) ||
            (abreBom && !pediuBom) ||
            (abreMolde && !pediuRecomendacao)
    }

    /** Comparacao de reputacao/
     * popularidade/legado entre classicos
     * (Rei, print 10971 x Nyx): resposta
     * equilibrada, forca de cada um, sem
     * declarar vencedor nem indicar lado.
     * Candidato que escolhe lado descarta
     * inteiro e o proximo modelo responde
     * (parcial/final/reserva/streaming/ask
     * passam por textoFinalValido). So
     * escolhe lado se pedirem qual assistir
     * primeiro/recomendacao ou criterio
     * objetivo com dado (nota, episodios,
     * duracao): esses nao sao punidos. */
    fun comparacaoReputacaoEscolheuLado(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        if (q.isBlank()) return false
        val reputacao = listOf(
            "reputacao", "popularidade",
            "mais popular", "legado",
            "mais famoso", "fama",
            "impacto historico",
            "peso historico",
        ).any { it in q }
        if (!reputacao) return false
        val comparando = listOf(
            " entre ", " vs ", " versus ",
            " ou ",
        ).any { it in " $q " }
        if (!comparando) return false
        // "entre Naruto e Dragon Ball Z" é uma comparação só,
        // mesmo que o segmentador veja o "e" entre os títulos.
        if (ReiRespostaCurta.segmentarTodas(q).size >= 2 &&
            !(q.startsWith("entre ") && " e " in q)
        ) return false
        // Pedido de escolha ou criterio
        // objetivo com dado: pode escolher.
        val podeEscolher = listOf(
            "assistir primeiro",
            "ver primeiro",
            "comecar por qual",
            "qual comecar",
            "pra comecar", "para comecar",
            "recomenda", "indica",
            "nota", "episodio", "duracao",
            "mais curto", "mais longo",
            "temporada", "quantos anos",
            "lancou", "estreou",
        ).any { it in q }
        if (podeEscolher) return false
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).replace("**", "")
        val escolheu = listOf(
            Regex(
                "\\btem a melhor " +
                    "(reputacao|popularidade|" +
                    "fama|legado)\\b",
            ),
            Regex(
                "\\btem maior " +
                    "(reputacao|popularidade|" +
                    "fama|legado)\\b",
            ),
            Regex(
                "\\bmelhor " +
                    "(reputacao|popularidade|" +
                    "legado) (e|eh) " +
                    "(de|do|da)\\b",
            ),
            Regex(
                "\\be mais " +
                    "(popular|famoso|conhecido|" +
                    "lembrado)\\b",
            ),
            Regex("\\be o melhor\\b"),
            Regex(
                "\\b(vence|vencedor|ganha|" +
                    "ganhou|leva essa)\\b",
            ),
            Regex(
                "\\beu (indico|sugiro|" +
                    "recomendo|iria de|" +
                    "escolho|prefiro)\\b",
            ),
        )
        return escolheu.any { padrao ->
            padrao.findAll(t).any { achado ->
                // Negacao verdadeira nao escolhe
                // lado: "nenhum vence", "nao da
                // pra dizer que um tem a melhor
                // reputacao".
                val antes = t.substring(
                    maxOf(0, achado.range.first - 36),
                    achado.range.first,
                )
                listOf(
                    "nao ", "nenhum", "nenhuma",
                    "sem declarar", "nem ",
                ).none { it in antes }
            }
        }
    }

    /** Reputacao entre classicos curta/
     * superficial (Rei, print 11023): 1
     * frase so com a forca de cada um, sem
     * dizer que os dois sao bons/classicos,
     * nao vence nem aparece. Parcial de 1
     * frase nao vence/exibe e pode crescer;
     * final/reserva/stream/ask passam por
     * textoFinalValido, entao o candidato
     * superficial cai e o proximo modelo
     * responde completo em 2 frases
     * medias naturais, sem textao (longa
     * continua barrada) nem template. */
    fun comparacaoReputacaoCurtaDemais(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = ReiRespostaCurta.norm(
            pergunta?.let {
                ReiRespostaCurta
                    .perguntaCruaDoPrompt(it)
            }.orEmpty(),
        )
        if (q.isBlank()) return false
        val reputacao = listOf(
            "reputacao", "popularidade",
            "mais popular", "legado",
            "mais famoso", "fama",
            "impacto historico",
            "peso historico",
        ).any { it in q }
        if (!reputacao) return false
        val comparando = listOf(
            " entre ", " vs ", " versus ",
            " ou ",
        ).any { it in " $q " }
        if (!comparando) return false
        // "entre Naruto e Dragon Ball Z" é uma comparação só,
        // mesmo que o segmentador veja o "e" entre os títulos.
        if (ReiRespostaCurta.segmentarTodas(q).size >= 2 &&
            !(q.startsWith("entre ") && " e " in q)
        ) return false
        val podeEscolher = listOf(
            "assistir primeiro",
            "ver primeiro",
            "comecar por qual",
            "qual comecar",
            "pra comecar", "para comecar",
            "recomenda", "indica",
            "nota", "episodio", "duracao",
            "mais curto", "mais longo",
            "temporada", "quantos anos",
            "lancou", "estreou",
        ).any { it in q }
        if (podeEscolher) return false
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).replace("**", "")
        val frases = t.split(
            Regex("(?<=[.!?])\\s+"),
        ).count { it.isNotBlank() }
        if (frases < 2) return true
        val doisBons = listOf(
            Regex(
                "\\b(os dois|ambos|os 2)\\b" +
                    "[^.!?]{0,45}\\b(bons|boas|" +
                    "classicos|classicas|" +
                    "gigantes|enormes|monstros|" +
                    "marcantes|importantes|" +
                    "fortes|lendarios|" +
                    "lendarias)\\b",
            ),
            Regex(
                "\\b(dois|duas) (classicos|" +
                    "gigantes|monstros|" +
                    "lendarios)\\b",
            ),
            Regex(
                "\\bcomparacao de (gigantes|" +
                    "classicos|monstros)\\b",
            ),
            Regex(
                "\\bsao (dois )?(bons|boas|" +
                    "classicos|classicas|" +
                    "gigantes|enormes|" +
                    "monstros|lendarios)\\b",
            ),
            Regex(
                "\\b(os dois|ambos)\\b" +
                    "[^.!?]{0,45}\\b(reputacao|" +
                    "legado|impacto) (enorme|" +
                    "gigante|forte|marcante)\\b",
            ),
            Regex(
                "\\bnenhum dos dois\\b" +
                    "[^.!?]{0,35}\\bfica " +
                    "devendo\\b",
            ),
        ).any { it.containsMatchIn(t) }
        return !doisBons
    }

    /** Recomendacao na quantidade pedida
     * e curta tipo Nyx (Rei, print 10971
     * x Nyx): pediu 4 de comedia
     * romantica, texto explicou 3
     * titulos em 3 frases longas ("esses
     * tres") e os cards viraram 4 com
     * intruso nao citado. Padrao: 2
     * frases medias, motivo geral, sem
     * explicar titulo a titulo; longa so
     * se pedirem explicar. Candidato
     * fora descarta inteiro e o proximo
     * modelo responde (parcial/final/
     * reserva/streaming/ask passam por
     * textoFinalValido, com kill no
     * streaming igual reputacao). So
     * violacao ja provada no prefixo:
     * contagem explicita divergente,
     * negrito alem da quantidade, textao
     * de recomendacao. Completude de
     * cards e reconciliada no Brain.
     * Sem quantidade, 2 a 3 curto vale;
     * multi e explicacao pedida fora. */
    fun recomendacaoForaDoPedido(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val crua = pergunta?.let {
            ReiRespostaCurta
                .perguntaCruaDoPrompt(it)
        }.orEmpty()
        // Instrucao do turno vem depois da
        // pergunta e injeta "exatamente N"
        // padrao: quantidade so da fala da
        // pessoa, nao da instrucao.
        val fala = crua
            .substringBefore("\nResponda direto")
            .substringBefore("\nIndique exatamente")
            .substringBefore("\nDados de ferramenta")
        val q = ReiRespostaCurta.norm(fala)
        if (q.isBlank()) return false
        if (ReiRespostaCurta
                .segmentarTodas(q).size >= 2
        ) return false
        val pediu = listOf(
            "recomenda", "recomende",
            "indica", "indique", "sugere",
            "sugira", "algo pra assistir",
            "algo para assistir",
            "quero um anime", "anime de",
            "animes de",
        ).any { it in q } ||
            ReiRespostaCurta.pedeLista(q)
        if (!pediu) return false
        if (ReiRespostaCurta.pedeDetalhe(q) ||
            listOf(
                "explica", "explicar",
                "explicacao", "detalha",
                "detalhar", "detalhes",
                "aprofunda", "aprofundar",
            ).any { it in q }
        ) return false
        val t = texto.orEmpty().trim()
        if (t.isBlank()) return false
        val quantidade =
            ReiRespostaCurta.quantidadeLista(q)
        if (quantidade != null) {
            val extensos = mapOf(
                "dois" to 2, "duas" to 2,
                "tres" to 3, "quatro" to 4,
                "cinco" to 5, "seis" to 6,
                "sete" to 7, "oito" to 8,
            )
            val norm = ReiRespostaCurta.norm(t)
                .replace("**", "")
            // Contagem explicita divergente:
            // "esses tres" pra pedido de 4.
            val contagem = Regex(
                "\\b(esses|essas|estes|estas|" +
                    "os|as)\\s+" +
                    "(dois|duas|tres|quatro|" +
                    "cinco|seis|sete|oito|" +
                    "[2-8])\\b",
            ).findAll(norm).any { achado ->
                val n = achado.groupValues[2]
                    .toIntOrNull()
                    ?: extensos[
                        achado.groupValues[2]
                    ]
                n != null && n != quantidade
            }
            if (contagem) return true
            // Negrito alem da quantidade ja
            // prova excesso no prefixo.
            val negritos = Regex(
                "\\*\\*([^*\\n]{2,90})\\*\\*",
            ).findAll(t)
                .map {
                    ReiRespostaCurta.norm(
                        it.groupValues[1],
                    )
                }
                .filter { it.isNotBlank() }
                .distinct().count()
            if (negritos > quantidade) {
                return true
            }
        }
        // Curta tipo Nyx: 2 frases medias.
        // 3 frases explicando um por um ou
        // textao descarta; titulo longo em
        // 2 frases continua valendo.
        val frases = t.split(
            Regex("(?<=[.!?])\\s+"),
        ).count { it.isNotBlank() }
        return (frases > 2 && t.length > 380) ||
            t.length > 560
    }

    /** Recomendacao repetida (Rei, print
     * 10971 x Nyx): mesmo pedido de genero
     * nao entrega o mesmo conjunto. A
     * instrucao do turno lista os titulos
     * ja mostrados; candidato com metade
     * ou mais dos titulos em negrito
     * repetidos descarta e o proximo
     * modelo varia. Um repetido isolado
     * no meio de conjunto novo passa. */
    fun recomendacaoRepetiuMostrados(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val prompt = ReiRespostaCurta.norm(
            pergunta.orEmpty(),
        )
        val inicio = "titulos ja mostrados nesta " +
            "conversa, nao repita nenhum " +
            "deles havendo outro bom do " +
            "genero pedido: "
        val fim = " fim dos ja mostrados."
        val comeco = prompt.indexOf(inicio)
        if (comeco < 0) return false
        val resto = prompt.substring(
            comeco + inicio.length,
        )
        val corte = resto.indexOf(fim)
        if (corte < 0) return false
        val evitados = resto.substring(0, corte)
            .split("|")
            .map { it.trim() }
            .filter { it.length >= 3 }
            .distinct()
        if (evitados.isEmpty()) return false
        val negritos = Regex(
            "\\*\\*([^*\\n]{2,90})\\*\\*",
        ).findAll(texto.orEmpty())
            .map {
                ReiRespostaCurta.norm(
                    it.groupValues[1],
                )
            }
            .filter { it.isNotBlank() }
            .distinct().toList()
        if (negritos.size < 2) return false
        val repetidos = negritos.count { titulo ->
            evitados.any { evitado ->
                titulo == evitado ||
                    (titulo.length >= 6 &&
                        evitado.contains(titulo)) ||
                    (evitado.length >= 6 &&
                        titulo.contains(evitado))
            }
        }
        return repetidos >= 2 &&
            repetidos * 2 >= negritos.size
    }

    /** Confere se o texto lista todos os cards e se os titulos
     * destacados correspondem somente a itens dessa lista.
     */
    fun recomendacaoCardsConferemComTexto(
        texto: String?,
        cards: List<AiAnimeCard>,
    ): Boolean {
        if (cards.isEmpty()) return true
        val textoNorm = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).replace("**", "")
        if (textoNorm.isBlank()) return false
        fun titulos(card: AiAnimeCard): List<String> =
            listOf(
                card.title,
                card.title.substringBefore(":"),
                card.title.substringBefore(" - "),
            ).map { ReiRespostaCurta.norm(it) }
                .filter { it.length >= 4 }
                .distinct()
        if (!cards.all { card ->
                titulos(card).any { it in textoNorm }
            }
        ) return false
        val destacados = Regex(
            "\\*\\*([^*\\n]{2,100})\\*\\*",
        ).findAll(texto.orEmpty())
            .map { ReiRespostaCurta.norm(it.groupValues[1]) }
            .filter { it.length >= 4 }
            .distinct()
        return destacados.all { titulo ->
            cards.any { card ->
                titulos(card).any {
                    it == titulo || it.contains(titulo) ||
                        titulo.contains(it)
                }
            }
        }
    }

    /** Parcial ainda e prefixo de
     * abertura fora do sentido ("vale
     * a pe..."): nao coroa vencedor
     * antes de saber a abertura. */
    private fun prefixoAberturaFora(
        pergunta: String?,
        texto: String?,
    ): Boolean {
        val q = sentidoDaPergunta(pergunta)
        val t = ReiRespostaCurta.norm(
            texto.orEmpty(),
        ).removePrefix("**").trimStart()
        if (t.isBlank()) return false
        val pediuVale = listOf(
            "vale a pena", "vale assistir",
            "vale ver", "compensa",
        ).any { it in q }
        val pediuBom = listOf(
            "e bom", "eh bom", "e boa",
            "eh boa", "e muito bom",
            "e muito boa", "e otimo",
            "e otima", "e excelente",
            "e perfeito", "e perfeita",
        ).any { it in q }
        val pediuReputacao = listOf(
            "reputacao", "popularidade", "legado",
            "mais famoso", "mais popular", "fama",
            "impacto historico", "peso historico",
        ).any { it in q }
        if (pediuReputacao && !pediuVale && !pediuBom &&
            t.startsWith("vale a pena")
        ) return true
        if (t.length >= 18) return false
        val aberturasBom = listOf(
            "e bom", "e boa", "e muito bom",
            "e muito boa", "e otimo",
            "e otima", "e excelente",
            "e perfeito", "e perfeita",
            "ele e otimo", "ele e excelente",
            "ela e otima", "ela e excelente",
        )
        return (!pediuVale &&
            ("vale a pena".startsWith(t) ||
                t.startsWith("vale a pena"))) ||
            (!pediuBom &&
                aberturasBom.any { it.startsWith(t) })
    }

    /** Parcial que pode vencer a corrida de
     * streaming (rodada 3, Rei/QA): ingles curto
     * não vence. Ou tem sinal de portugues, ou
     * ja cresceu o bastante (>= 80) e continua
     * sem ingles obvio — titulo solto no comeco
     * não trava a corrida nem entrega ingles. */
    fun parcialValido(
        texto: String?,
        pergunta: String? = null,
    ): Boolean {
        val limpo = texto?.trim().orEmpty()
        if (limpo.length < 8 ||
            limpo.count { it.isLetter() } < 5 ||
            !textoFinalValido(limpo, pergunta)
        ) return false
        // Sinal de portugues vence; texto
        // longo sem ingles obvio tambem
        // (titulo em ingles + corpo PT sem
        // palavra-funcao da lista nao trava).
        // Planejamento em ingles cai no
        // vazamento/ingles obvio acima.
        return sinalPortugues(limpo) ||
            (limpo.length >= 80 &&
                !inglesObvio(limpo))
    }

    /**
     * Reserva parcial revalidada (rodada 3):
     * só sai depois do retry falhar, cortada na
     * ultima frase completa, com tamanho de
     * verdade e textoFinalValido de novo —
     * parcial em ingles não vira resposta final
     * pela porta da reserva. Sem frase completa,
     * null (nunca meio frase).
     */
    fun reservaParcialValida(
        texto: String?,
        teto: Int = MAX_ANSWER_CHARS,
        pergunta: String? = null,
    ): String? {
        val limpo = texto?.trim().orEmpty()
        if (limpo.length < 40) return null
        // Reserva nunca nasce de rascunho
        // limpo pelo sanitize.
        if (vazamentoMeta(limpo, pergunta)) {
            return null
        }
        val cortado = sanitize(
            limpo, truncado = true, teto = teto,
        )
            ?: return null
        return cortado.takeIf {
            it.length >= 40 &&
                textoFinalValido(it, pergunta)
        }
    }

    /**
     * Tira raciocinio <think> e vazamento meta;
     * markdown (**negrito**, listas, titulos)
     * e preservado e renderizado na tela. Truncado nunca corta no
     * meio da frase (rodada 3, QA): volta pra
     * ultima frase completa; sem frase completa
     * nenhuma, null em vez de meio frase. Corte
     * só por teto volta pra frase completa ou
     * corta na palavra com reticencias.
     */
    fun sanitize(
        text: String,
        truncado: Boolean = false,
        teto: Int = MAX_ANSWER_CHARS,
    ): String? {
        var semThink = text.replace(
            Regex("(?is)<think>.*?</think>"), "",
        )
        val thinkAberto = semThink.lowercase()
            .indexOf("<think>")
        if (thinkAberto >= 0) {
            semThink = semThink.substring(
                0, thinkAberto,
            )
        }
        semThink = semThink.replace(
            Regex("(?i)</think>"), "",
        )
        // Marcador interno nunca aparece na
        // tela, nem no parcial (Grupo 3 E).
        semThink = semThink.replace(
            Regex("""\[\[retenir:[^\]]*]]"""), "",
        )
        // Rei/ReiAnix/Reinan nunca sao titulo
        // de anime: negrito deles sai, fala fica.
        semThink = semThink.replace(
            Regex(
                "(?i)\\*\\*\\s*(ReiAnix|Reinan|Rei)" +
                    "\\s*\\*\\*",
            ),
            "$1",
        )
        // Markdown renderizavel (QA 2026-12-27):
        // **negrito** pareado na mesma linha,
        // *italico*, `codigo`, [texto](url),
        // titulos e listas ficam; ** sem par na
        // linha sai (nunca pareia com outra
        // linha nem aparece cru na tela).
        var clean = semVazamentoMetaEDuplicacao(
            semThink,
        )
            .lineSequence()
            .map { linha ->
                var l = linha.trimEnd()
                while (l.split("**").size % 2 == 0) {
                    val idx = l.lastIndexOf("**")
                    if (idx < 0) break
                    l = l.removeRange(idx, idx + 2)
                }
                l
            }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
        if (clean.length > teto || truncado) {
            val corte = clean.take(teto)
            val fimFrase = corte.indices
                .lastOrNull { i ->
                    corte[i] in ".!?…" &&
                        (i + 1 >= corte.length ||
                            corte[i + 1].isWhitespace())
                }
            clean = when {
                // Multi-numerada: corte nunca
                // apaga linha numerada inteira;
                // completarNumeradas fecha o resto.
                Regex("(?m)^\\s*\\d{1,2}[.)]\\s+")
                    .findAll(clean).count() >= 2 &&
                    clean.length <= teto * 2 ->
                    clean
                fimFrase != null && fimFrase >= 9 ->
                    corte.substring(0, fimFrase + 1)
                truncado -> return null
                else -> corte
                    .substringBeforeLast(' ')
                    .trim() + "…"
            }.trim()
        }
        return clean.takeIf { it.isNotBlank() }
    }

}
