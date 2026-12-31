package com.reianix.reianix_local.data.reiia

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Cliente Kilo do Rei: so a pergunta atual sai do aparelho,
 * content vazio/quebrado vira falha do modelo (nunca
 * resposta vazia na tela) e markdown cru nao vaza.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReiKiloClientTest {

    // Cooldown e seam de transporte sao estado
    // global do object: limpa antes e depois pra
    // um teste nao pausar o provedor do outro.
    @Before
    fun limparEstadoGlobal() {
        ReiKiloClient.limparCooldowns()
        ReiKiloClient.transporteTeste = null
    }

    @After
    fun limparEstadoGlobalDepois() {
        ReiKiloClient.limparCooldowns()
        ReiKiloClient.transporteTeste = null
    }

    @Test
    fun pedidoLevaSoSistemaEPerguntaAtual() {
        val json = JSONObject(
            ReiKiloClient.buildRequestJson(
                "kilo-auto/free",
                "o que e isekai?",
            ),
        )
        assertEquals("kilo-auto/free", json.getString("model"))
        // Default e o teto padrao medio (650);
        // explicacao nao esfria a temperatura.
        assertEquals(650, json.getInt("max_tokens"))
        assertEquals(
            0.8, json.getDouble("temperature"), 0.001,
        )
        assertEquals(
            0.9, json.getDouble("top_p"), 0.001,
        )
        val messages = json.getJSONArray("messages")
        assertEquals(2, messages.length())
        assertEquals(
            "system",
            messages.getJSONObject(0).getString("role"),
        )
        assertEquals(
            "o que e isekai?",
            messages.getJSONObject(1).getString("content"),
        )
        // Sem historico, biblioteca ou dado pessoal.
        val raw = json.toString()
        assertFalse(raw.contains("biblioteca do usuario"))
        assertFalse(raw.contains("history"))
    }

    @Test
    fun promptSabeQueReiAnixNaoEStreaming() {
        val prompt = ReiKiloClient.SYSTEM_PROMPT
        assertTrue(prompt.contains("é um app de biblioteca e player local"))
        assertTrue(prompt.contains("nunca o chame de plataforma"))
        // Rei: abertura variada pela
        // qualidade, sem molde repetido.
        assertTrue(
            prompt.contains(
                "varie a abertura pela qualidade",
            ),
        )
        assertTrue(
            prompt.contains("sem molde nem exagero"),
        )
        assertFalse(prompt.contains("É bom, sim"))
        assertTrue(
            prompt.contains(
                "vale a pena só se perguntarem",
            ),
        )
        assertTrue(
            prompt.contains(
                "sem declarar vencedor nem indicar um lado",
            ),
        )
        assertFalse(prompt.contains("Vale a pena, sim"))
        assertTrue(prompt.contains("não é streaming"))
        assertTrue(
            prompt.contains(
                "não tem catálogo online de episódios",
            ),
        )
        assertTrue(
            prompt.contains("fora dela, sem confirmação"),
        )
        assertTrue(prompt.contains("eu sugiro"))
        assertTrue(prompt.contains("eu indico"))
        assertFalse(prompt.contains("termine perguntando"))
        assertFalse(
            prompt.contains("direto na primeira frase"),
        )
        // Receita Nyx adaptada ao Rei (estudo
        // 50 respostas): paragrafo unico,
        // veredito + justificativa, sem lista/
        // emoji/saudacao; negrito so no titulo
        // (marcador do card, renderizado).
        assertTrue(prompt.contains("Um parágrafo só"))
        assertTrue(prompt.contains("sem listas, tópicos ou emoji"))
        assertTrue(prompt.contains("**negrito só em nome de anime**"))
        assertTrue(prompt.contains("Rei, ReiAnix e Reinan nunca em negrito"))
        assertTrue(prompt.contains("sem mostrar raciocínio, planejamento"))
        assertFalse(prompt.contains("Markdown suportado"))
        assertTrue(prompt.contains("geralmente 2 a 3 frases médias"))
        assertTrue(prompt.contains("Opinião: veredito na primeira frase"))
        assertFalse(prompt.contains("se você gosta de..."))
        assertTrue(prompt.contains("Negativo factual"))
        assertTrue(prompt.contains("Factual: dado primeiro"))
        assertFalse(prompt.contains("Que tal X, Y e Z"))
        assertTrue(prompt.contains("cumprindo restrições"))
        assertTrue(prompt.contains("sem repetir card mostrado"))
        assertTrue(prompt.contains("desculpa leve"))
    }

    @Test
    fun respostaBoaViraTextoLimpo() {
        val body = """
            {"choices":[{"finish_reason":"stop","message":
            {"role":"assistant","content":
            "**Isekai** é outro mundo."}}]}
        """.trimIndent()
        assertEquals(
            "**Isekai** é outro mundo.",
            ReiKiloClient.parseContent(body),
        )
    }

    @Test
    fun contentVazioOuNuloEFalhaDoModelo() {
        val vazio = """
            {"choices":[{"finish_reason":"length","message":
            {"role":"assistant","content":""}}]}
        """.trimIndent()
        assertNull(ReiKiloClient.parseContent(vazio))
        val nulo = """
            {"choices":[{"finish_reason":"length","message":
            {"role":"assistant","content":null}}]}
        """.trimIndent()
        assertNull(ReiKiloClient.parseContent(nulo))
        assertNull(ReiKiloClient.parseContent("{}"))
        assertNull(ReiKiloClient.parseContent("quebrado"))
        assertNull(
            ReiKiloClient.parseContent(
                """{"error":{"message":"limite"}}""",
            ),
        )
    }

    @Test
    fun tetoTotalCurtoSemMinutoPensando() {
        // Build 10852 (Reinan: resposta logo,
        // card preto, capa depois): turno
        // simples igual ao multi, provedor
        // 16s no total com retry curto dentro,
        // primeira corrida proporcional de
        // 55% (8,8s) e largada escalonada.
        assertEquals(
            12_000L,
            ReiKiloClient.TOTAL_TIMEOUT_MS,
        )
        // QA B1-B5: primeiro token 4,5s, trava
        // 3,5s, sistema curto sempre e teto de
        // geracao do vencedor 650 no padrao.
        assertEquals(
            4_500L,
            ReiKiloClient.primeiroTokenMs(12_000L),
        )
        assertEquals(
            5_000L, ReiKiloClient.TRAVA_STREAM_MS,
        )
        assertEquals(
            ReiKiloClient.SYSTEM_PROMPT,
            ReiKiloClient.sistemaParaPergunta(
                "Pergunta atual: Horimiya e bom?",
            ),
        )
        // Capacidade leva a ficha de verdades
        // junto do sistema unico.
        assertEquals(
            ReiKiloClient.SYSTEM_PROMPT + "\n" +
                ReiKiloClient.FICHA_REI_REIANIX,
            ReiKiloClient.sistemaParaPergunta(
                "Pergunta atual: o que voce " +
                    "consegue fazer?",
            ),
        )
        assertEquals(
            650,
            ReiKiloClient.tetoTokensCorrida(
                "Pergunta atual: Horimiya e bom?",
            ),
        )
        assertEquals(
            8_800L,
            ReiKiloClient.FIRST_RACE_MS,
        )
        assertEquals(
            8_800L,
            ReiKiloClient.primeiraCorridaMs(
                16_000L,
            ),
        )
        assertEquals(
            5_500L,
            ReiKiloClient.primeiraCorridaMs(
                10_000L,
            ),
        )
        assertTrue(
            ReiKiloClient.FIRST_RACE_MS <
                ReiKiloClient.TOTAL_TIMEOUT_MS,
        )
        // Ferramenta/pesquisa externa do
        // turno simples: 10s por ordem do
        // Rei (era 7s) + extras curtos;
        // multi mantem o deadline proprio
        // de 9s e ficha nao pesquisa.
        assertEquals(
            10_000L,
            ReiIaBrain.FERRAMENTA_SIMPLES_MS,
        )
        assertTrue(
            ReiIaBrain.REPESQUISA_EXTRA_MS <
                6_000L,
        )
        assertTrue(
            ReiIaBrain.ROTACAO_EXTRA_MS <
                ReiIaBrain.REPESQUISA_EXTRA_MS,
        )
        assertEquals(2_000L, ReiKiloClient.HEDGE_MS)
        // Ultimo modelo entra em 6s, bem dentro da
        // primeira corrida: reserva de verdade.
        assertTrue(
            ReiKiloClient.HEDGE_MS *
                (ReiKiloClient.MODELS.size - 1) <
                ReiKiloClient.FIRST_RACE_MS,
        )
        assertTrue(
            ReiKiloClient.SYSTEM_PROMPT.contains(
                "motivo de",
            ),
        )
        // Rapidos primeiro; kilo-auto (429 rapido
        // medido) nao e mais o porteiro do turno.
        assertFalse(
            ReiKiloClient.MODELS.first() ==
                "kilo-auto/free",
        )
    }

    @Test
    fun parcialCortadoNaoEDescartado() {
        // Leitura cortada no meio (IncompleteRead
        // medido ao vivo): content parcial legivel
        // vira resposta, nao falha generica.
        val cortado = "{\"choices\":[{\"message\":" +
            "{\"role\":\"assistant\",\"content\":" +
            "\"Your Lie in April emociona porque " +
            "junta romance e musica em 22 episodios"
        val parcial = ReiKiloClient.parseContent(cortado)
        assertTrue(
            "parcial: $parcial",
            parcial?.contains("Your Lie in April") ==
                true,
        )
        // Parcial curto demais nao vira resposta.
        assertNull(
            ReiKiloClient.parseContent(
                "{\"content\":\"oi",
            ),
        )
    }

    @Test
    fun promptCurtoPreservaCards() {
        val longo = "Pergunta atual: quero romance " +
            "que faca chorar, menos de 24 episodios, " +
            "o que indica e por que?\n" +
            "Resultado da ferramenta: " +
            "x".repeat(2000) + "\n" +
            "- 1. Your Lie in April (2014), 22 " +
            "episodios, nota 8.6\n" +
            "- 2. Charlotte (2015), 13 episodios, " +
            "nota 7.7"
        val curto = ReiKiloClient.promptCurto(longo)
        assertTrue(curto.length <= 8000)
        assertTrue(curto.contains("Your Lie in April"))
        assertTrue(curto.contains("Charlotte"))
        assertTrue(curto.contains("por que"))
    }

    @Test
    fun sseDeltaViraTexto() {
        val linha = "data: {\"choices\":[{\"delta\":" +
            "{\"content\":\"Charlotte emociona\"}}]}"
        assertEquals(
            "Charlotte emociona",
            ReiKiloClient.parseSseDelta(linha),
        )
        assertNull(ReiKiloClient.parseSseDelta("data: [DONE]"))
        assertNull(ReiKiloClient.parseSseDelta(""))
        assertNull(
            ReiKiloClient.parseSseDelta(
                "data: {\"choices\":[{\"delta\":{}}]}",
            ),
        )
        val json = JSONObject(
            ReiKiloClient.buildRequestJson(
                "liquid/lfm-3-1.7b:free", "oi",
                stream = true,
            ),
        )
        assertTrue(json.getBoolean("stream"))
    }

    @Test
    fun rotacaoTemReservaSemChave() {
        assertTrue(ReiKiloClient.MODELS.size >= 3)
        assertTrue(
            ReiKiloClient.MODELS.all { "free" in it },
        )
    }

    // Desenho aprovado 2026-12-27: corrida
    // Kilo+BlockRun+OVHcloud, primeiro certo
    // ganha, whitelist gratis, sem pagamento.
    @Test
    fun corridaTresProvedoresLargadaEWhitelist() {
        ReiKiloClient.limparCooldowns()
        val c = ReiKiloClient.candidatosParaCorrida(
            retry = false, ovhIndice = 0,
        )
        // Hedge maximo 3 juntos, um por
        // provedor, reasoning fora da frente
        // (QA B3/B5): liquid, laguna-xs, OVH.
        assertEquals(3, c.count { it.delayMs == 0L })
        assertEquals("Kilo", c[0].provedor)
        assertEquals(
            "liquid/lfm-3-1.7b:free", c[0].model,
        )
        assertEquals("BlockRun", c[1].provedor)
        assertEquals(
            "poolside/laguna-xs-2.1", c[1].model,
        )
        assertEquals("OVHcloud", c[2].provedor)
        assertEquals(0L, c[2].delayMs)
        assertTrue(
            c.take(3).none {
                "reasoning" in it.model ||
                    "gpt-oss" in it.model ||
                    "nemotron" in it.model
            },
        )
        // Reservas escalonadas: Cloudflare entra antes
        // das reservas mais tardias; reasoning continua
        // no fim da cadeia.
        assertTrue(
            c.drop(3).all { it.delayMs in 1..14_400L },
        )
        // O reasoning continua entre as reservas antigas;
        // a reserva final da nova cadeia é Gemma 4 no Worker.
        assertTrue(
            c.drop(3).any { "reasoning" in it.model },
        )
        assertEquals(
            ReiKiloClient.OVH_MODELS[0], c[2].model,
        )
        val reservasCloudflare = c.filter {
            it.provedor == ReiKiloClient.PROVEDOR_CLOUDFLARE
        }
        assertEquals(
            ReiKiloClient.CLOUDFLARE_MODELS,
            reservasCloudflare.map { it.model },
        )
        assertEquals(
            listOf(2_400L, 3_600L, 4_800L),
            reservasCloudflare.map { it.delayMs },
        )
        assertEquals("gemma-4", reservasCloudflare.last().model)
        // A frente original continua intacta: Kilo,
        // BlockRun e OVH largam juntos. Cloudflare
        // fica na cauda de reserva, dentro do teto
        // normal de 12s.
        val cabem = ReiKiloClient
            .candidatosQueCabem(
                c,
                ReiKiloClient.FIRST_RACE_MS,
            )
        assertTrue(
            cabem.map { it.provedor }
                .containsAll(
                    listOf(
                        "Kilo", "BlockRun",
                        "OVHcloud",
                    ),
                ),
        )
        // Sem compressao: reserva tardia
        // mantem o delay e nao queima cota
        // lancando junto com a frente.
        assertEquals(
            c.map { it.delayMs },
            cabem.map { it.delayMs },
        )
        assertTrue(
            c.all {
                ReiKiloClient.candidatoPermitido(it)
            },
        )
        // Fora da whitelist nao entra na rede.
        assertFalse(
            ReiKiloClient.candidatoPermitido(
                ReiKiloClient.Candidato(
                    "BlockRun",
                    ReiKiloClient.ENDPOINT_BLOCKRUN,
                    "modelo/pago-qualquer", 0L,
                ),
            ),
        )
        assertFalse(
            ReiKiloClient.candidatoPermitido(
                ReiKiloClient.Candidato(
                    "Kilo",
                    ReiKiloClient.ENDPOINT_BLOCKRUN,
                    ReiKiloClient.MODELS[0], 0L,
                ),
            ),
        )
        // Retry gira os provedores da frente.
        val r = ReiKiloClient.candidatosParaCorrida(
            retry = true, ovhIndice = 1,
        )
        assertEquals("BlockRun", r[0].provedor)
        assertEquals("Kilo", r[1].provedor)
        assertEquals(
            ReiKiloClient.OVH_MODELS[1], r[2].model,
        )
        assertEquals(3, r.count { it.delayMs == 0L })
        val reservasRetry = r.filter {
            it.provedor == ReiKiloClient.PROVEDOR_CLOUDFLARE
        }
        assertEquals(
            ReiKiloClient.CLOUDFLARE_MODELS,
            reservasRetry.map { it.model },
        )
        assertEquals(
            listOf(2_400L, 3_600L, 4_800L),
            reservasRetry.map { it.delayMs },
        )
    }

    @Test
    fun rotacaoOvhAvancaModelo() {
        val a = ReiKiloClient.proximoIndiceOvh()
        val b = ReiKiloClient.proximoIndiceOvh()
        assertEquals(
            (a + 1) % ReiKiloClient.OVH_MODELS.size, b,
        )
        assertEquals(4, ReiKiloClient.OVH_MODELS.size)
    }

    @Test
    fun cooldown429402Timeout() {
        ReiKiloClient.limparCooldowns()
        val agora = 1_000_000L
        val c = ReiKiloClient.candidatosParaCorrida(
            retry = false, ovhIndice = 0,
        )
        ReiKiloClient.registrarCooldown(
            c[0], ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        ReiKiloClient.registrarCooldown(
            c[1], ReiKiloClient.TipoFalha.HTTP_402, agora,
        )
        assertTrue(
            ReiKiloClient.emCooldown(c[0], agora + 1),
        )
        // 429 libera em 60s; 402 fica fora mais.
        assertFalse(
            ReiKiloClient.emCooldown(
                c[0], agora + 61_000L,
            ),
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                c[1], agora + 61_000L,
            ),
        )
        // 402 e 30min do modelo: aos 601s (onde
        // antes liberava) segue fora. O provedor
        // descansa so 3min: o irmao BlockRun volta
        // depois da pausa curta.
        assertEquals(
            1_800_000L,
            ReiKiloClient.duracaoCooldownMs(
                ReiKiloClient.TipoFalha.HTTP_402,
            ),
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                c[1], agora + 601_000L,
            ),
        )
        val irmaoBlock = c.first {
            it.provedor == "BlockRun" && it != c[1]
        }
        assertFalse(
            ReiKiloClient.emCooldown(
                irmaoBlock, agora + 1L,
            ),
        )
        val livres = ReiKiloClient
            .candidatosDisponiveis(c, agora + 1)
        assertFalse(livres.contains(c[0]))
        assertFalse(livres.contains(c[1]))
        assertTrue(livres.isNotEmpty())
        // Todos em cooldown curto: furaveis
        // entram todos escalonados (limite
        // 429/402 continua fora).
        c.forEach {
            ReiKiloClient.registrarCooldown(
                it, ReiKiloClient.TipoFalha.TIMEOUT, agora,
            )
        }
        val um = ReiKiloClient
            .candidatosDisponiveis(c, agora + 1)
        assertTrue(um.size > 1)
        assertEquals(0L, um[0].delayMs)
        ReiKiloClient.limparCooldowns()
    }

    @Test
    fun reasoningIgnoradoESemPagamento() {
        // SSE: reasoning_content antes, sem content
        // nao e vitoria; content junto vence.
        assertNull(
            ReiKiloClient.parseSseDelta(
                "data: {\"choices\":[{\"delta\":" +
                    "{\"reasoning_content\":" +
                    "\"pensando...\"}}]}",
            ),
        )
        assertEquals(
            "Oi!",
            ReiKiloClient.parseSseDelta(
                "data: {\"choices\":[{\"delta\":" +
                    "{\"reasoning_content\":\"x\"," +
                    "\"content\":\"Oi!\"}}]}",
            ),
        )
        // Nao-streaming: so reasoning = falha.
        assertNull(
            ReiKiloClient.parseContent(
                "{\"choices\":[{\"message\":" +
                    "{\"reasoning_content\":\"x\"," +
                    "\"content\":\"\"}}]}",
            ),
        )
        // Nunca Authorization/X-PAYMENT; 402 nao paga.
        val cab = ReiKiloClient.cabecalhos(true) +
            ReiKiloClient.cabecalhos(false)
        assertFalse(
            cab.keys.any {
                it.equals("Authorization", true) ||
                    it.equals("X-PAYMENT", true)
            },
        )
        assertEquals(
            "402 sem pagar",
            ReiKiloClient.motivoHttp(402),
        )
        // Prompt nomeia os tres, sem ser eles.
        val prompt = ReiKiloClient.SYSTEM_PROMPT
        assertTrue(prompt.contains("BlockRun"))
        assertTrue(prompt.contains("OVHcloud"))
        assertFalse(
            prompt.contains("consulta o Kilo Gateway"),
        )
    }

    // Print 10941: planejamento em ingles
    // dentro do content, misturado com PT.
    // Nao vence parcial, nao e final, nao sai
    // na reserva; proximo modelo responde.
    @Test
    fun vazamentoRaciocinioPrint10941() {
        val vazado = ". Must be 2-3 sentences. " +
            "Let's craft: Eu sou o Rei, o mascote " +
            "e assistente virtual do ReiAnix! " +
            "(first sentence). Then second " +
            "sentence: Criado pela equipe do " +
            "Reinan. That's two sentences. Need " +
            "to ensure it's one paragraph. Also " +
            "need to bold the title ReiAnix. " +
            "Wait that repeats."
        assertTrue(ReiKiloClient.vazamentoMeta(vazado))
        assertFalse(ReiKiloClient.parcialValido(vazado))
        assertFalse(
            ReiKiloClient.textoFinalValido(
                ReiKiloClient.sanitize(vazado),
            ),
        )
        assertNull(
            ReiKiloClient.reservaParcialValida(vazado),
        )
        assertNull(
            ReiKiloClient.parseContent(
                "{\"choices\":[{\"message\":" +
                    "{\"content\":\"" +
                    vazado.replace("\"", "\\\"") +
                    "\"}}]}",
            ),
        )
        // Identidade limpa segue valida e sem
        // negrito de Rei/ReiAnix.
        val limpa = "Eu sou o Rei, o mascote e assistente virtual do ReiAnix, fui criado pela equipe do ReiAnix para ajudar você com tudo o que precisar por aqui."
        assertTrue(ReiKiloClient.parcialValido(limpa))
        assertTrue(ReiKiloClient.textoFinalValido(limpa))
        assertEquals(
            limpa,
            ReiKiloClient.sanitize(
                "Eu sou o **Rei**, o mascote e " +
                    "assistente virtual do " +
                    "**ReiAnix**, fui criado pela " +
                    "equipe do **ReiAnix** para ajudar " +
                    "você com tudo o que precisar " +
                    "por aqui.",
            ),
        )
        // Titulo em ingles em frase PT nao reprova.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "**The Apothecary Diaries** é bom, " +
                    "sim: mistura mistério e humor.",
            ),
        )
    }

    @Test
    fun vazadoDescartadoProximoModeloGanha() {
        val vazado = ". Must be 2-3 sentences. " +
            "Let's craft: Eu sou o Rei! " +
            "(first sentence). Then second " +
            "sentence: criado pela equipe."
        ReiKiloClient.transporteTeste = { candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "Eu sou o Rei, o mascote e assistente virtual do ReiAnix, fui criado pela equipe do ReiAnix para ajudar você com tudo o que precisar por aqui.",
                )
            } else {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200, texto = vazado,
                )
            }
        }
        val parciais = ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "quem é você quem criou voce?",
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "resposta: $resposta",
            resposta?.startsWith("Eu sou o Rei") == true,
        )
        assertFalse(
            parciais.any { "Must be" in it },
        )
        assertFalse(
            resposta.orEmpty().contains("sentence"),
        )
    }

    // Print 10947: identidade inventou
    // pedidos, dicas de jogos e livros.
    // Regra do Rei: so verdade confirmada
    // sobre Rei/ReiAnix; capacidade falsa
    // descarta e o proximo modelo responde.
    // Jogo/livro em conversa geral, sem
    // atribuir ao Rei/ReiAnix, nao bloqueia.
    @Test
    fun capacidadeFalsaPrint10947() {
        val pergunta =
            "quem é você quem criou voce?"
        val inventado = "Sou o Rei, mascote e " +
            "assistente virtual do ReiAnix, " +
            "criado pela equipe do Reinan. " +
            "Fui feito pra te ajudar no app " +
            "de biblioteca e player local, " +
            "respondendo rápido sobre " +
            "pedidos, catálogos e dicas de " +
            "jogos. Se você gosta de explorar " +
            "livros ou jogar, eu tô aqui pra " +
            "dar uma mãozinha."
        assertTrue(
            ReiKiloClient.capacidadeFalsaReiAnix(
                pergunta, inventado,
            ),
        )
        assertFalse(
            ReiKiloClient.parcialValido(
                inventado, pergunta,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                ReiKiloClient.sanitize(inventado),
                pergunta,
            ),
        )
        assertNull(
            ReiKiloClient.reservaParcialValida(
                inventado, pergunta = pergunta,
            ),
        )
        assertNull(
            ReiKiloClient.parseContent(
                "{\"choices\":[{\"message\":" +
                    "{\"content\":\"" +
                    inventado.replace("\"", "\\\"") +
                    "\"}}]}",
                pergunta,
            ),
        )
        // Identidade limpa, so anime, aceita.
        val limpa = "Eu sou o Rei, o mascote e assistente virtual do ReiAnix, fui criado pela equipe do ReiAnix para ajudar você com tudo o que precisar por aqui."
        assertFalse(
            ReiKiloClient.capacidadeFalsaReiAnix(
                pergunta, limpa,
            ),
        )
        assertTrue(
            ReiKiloClient.parcialValido(
                limpa, pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                limpa, pergunta,
            ),
        )
        // Negacao verdadeira nao e capacidade
        // falsa: nao e streaming/plataforma.
        val verdade = "Sou o Rei, mascote do " +
            "ReiAnix. O ReiAnix não é " +
            "streaming nem plataforma: é um " +
            "app de biblioteca e player local " +
            "de anime, sem catálogo online."
        assertFalse(
            ReiKiloClient.capacidadeFalsaReiAnix(
                "o que é o ReiAnix?", verdade,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                verdade, "o que é o ReiAnix?",
            ),
        )
        // Capacidade falsa fora da identidade
        // tambem descarta.
        assertTrue(
            ReiKiloClient.capacidadeFalsaReiAnix(
                "o que você consegue fazer?",
                "Consigo te ajudar com pedidos, " +
                    "compras e livros também.",
            ),
        )
        assertTrue(
            ReiKiloClient.capacidadeFalsaReiAnix(
                "o ReiAnix tem jogos?",
                "Tem sim, o ReiAnix tem dicas " +
                    "de jogos pra você.",
            ),
        )
        // Conversa geral sobre jogo/livro,
        // pedida pelo usuario e sem atribuir
        // ao Rei/ReiAnix, segue valida.
        val jogo = "Que tal Elden Ring? É um " +
            "jogo difícil e enorme, pra quem " +
            "curte explorar sem pressa."
        assertFalse(
            ReiKiloClient.capacidadeFalsaReiAnix(
                "me indica um jogo bom", jogo,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                jogo, "me indica um jogo bom",
            ),
        )
        val livro = "Dom Casmurro é um livro " +
            "curto e clássico, bom pra quem " +
            "curte romance e ciúme."
        assertTrue(
            ReiKiloClient.textoFinalValido(
                livro, "me indica um livro",
            ),
        )
        // Prompt obriga so verdade confirmada
        // e identidade so com anime.
        val prompt = ReiKiloClient.SYSTEM_PROMPT
        assertFalse(prompt.contains("ajuda só com anime"))
        assertTrue(
            prompt.contains(
                "Sobre Rei/ReiAnix, só verdade " +
                    "confirmada",
            ),
        )
        assertTrue(
            prompt.contains("sem inventar função"),
        )
        assertTrue(
            prompt.contains(
                "sem confirmação, admita",
            ),
        )
        assertFalse(prompt.contains("dicas de jogos"))
    }

    @Test
    fun capacidadeFalsaDescartadaProximoGanha() {
        val inventado = "Sou o Rei, mascote e " +
            "assistente virtual do ReiAnix, " +
            "criado pela equipe do Reinan. " +
            "Fui feito pra te ajudar com " +
            "pedidos, dicas de jogos e " +
            "explorar livros ou jogar."
        ReiKiloClient.transporteTeste = { candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "Eu sou o Rei, o mascote e assistente virtual do ReiAnix, fui criado pela equipe do ReiAnix para ajudar você com tudo o que precisar por aqui.",
                )
            } else {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200, texto = inventado,
                )
            }
        }
        val parciais = ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "quem é você quem criou voce?",
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "resposta: $resposta",
            resposta?.startsWith("Eu sou o Rei") ==
                true,
        )
        assertFalse(
            parciais.any { "dicas de jogos" in it },
        )
        assertFalse(
            resposta.orEmpty().contains("livros"),
        )
        assertFalse(
            resposta.orEmpty().contains("pedidos"),
        )
    }

    // Print 10947: pergunta de idiomas do
    // ReiAnix e o Rei disse que nao tinha a
    // informacao. Ficha de verdades (30
    // idiomas conferidos nos recursos) vai
    // so em pergunta sobre Rei/ReiAnix;
    // anime geral segue sem ficha. Numero
    // errado ou "nao tenho informacao"
    // descarta e o proximo modelo responde.
    @Test
    fun fichaReiAnix30Idiomas() {
        val pergunta = "o ReiAnix tem " +
            "tradução pra quanto idioma no " +
            "aplicativo?"
        val sistema = ReiKiloClient
            .sistemaParaPergunta(pergunta)
        assertTrue(
            sistema.contains("30 idiomas"),
        )
        assertTrue(
            sistema.contains(
                ReiKiloClient.FICHA_REI_REIANIX,
            ),
        )
        // Identidade tambem recebe a ficha.
        assertTrue(
            ReiKiloClient.sistemaParaPergunta(
                "quem é você quem criou voce?",
            ).contains("30 idiomas"),
        )
        // Anime geral: sistema puro, sem
        // ficha, sem peso extra.
        val geral = ReiKiloClient
            .sistemaParaPergunta(
                "Horimiya é bom?",
            )
        assertEquals(
            ReiKiloClient.SYSTEM_PROMPT, geral,
        )
        assertFalse(geral.contains("30 idiomas"))
        // Resposta certa aceita.
        val certa = "Tem tradução pra 30 " +
            "idiomas no aplicativo, então dá " +
            "pra usar o ReiAnix em bastante " +
            "língua além do português."
        assertFalse(
            ReiKiloClient.capacidadeFalsaReiAnix(
                pergunta, certa,
            ),
        )
        assertTrue(
            ReiKiloClient.parcialValido(
                certa, pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                certa, pergunta,
            ),
        )
        // Numero errado descarta em parcial,
        // final, reserva e parse.
        val errada = "Tem tradução pra 20 " +
            "idiomas no aplicativo, incluindo " +
            "português, inglês e espanhol."
        assertTrue(
            ReiKiloClient.capacidadeFalsaReiAnix(
                pergunta, errada,
            ),
        )
        assertFalse(
            ReiKiloClient.parcialValido(
                errada, pergunta,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                errada, pergunta,
            ),
        )
        assertNull(
            ReiKiloClient.reservaParcialValida(
                errada, pergunta = pergunta,
            ),
        )
        assertNull(
            ReiKiloClient.parseContent(
                "{\"choices\":[{\"message\":" +
                    "{\"content\":\"" + errada +
                    "\"}}]}",
                pergunta,
            ),
        )
        // Texto do print: nao saber fato da
        // ficha tambem descarta.
        val naoSei = "Não tenho essa " +
            "informação confirmada no " +
            "momento, então prefiro não " +
            "inventar um número de idiomas " +
            "para o ReiAnix."
        assertTrue(
            ReiKiloClient.capacidadeFalsaReiAnix(
                pergunta, naoSei,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                naoSei, pergunta,
            ),
        )
        // Identidade limpa segue valida.
        val limpa = "Eu sou o Rei, o mascote e assistente virtual do ReiAnix, fui criado pela equipe do ReiAnix para ajudar você com tudo o que precisar por aqui."
        assertTrue(
            ReiKiloClient.textoFinalValido(
                limpa,
                "quem é você quem criou voce?",
            ),
        )
    }

    @Test
    fun idiomasErradoDescartadoProximoGanha() {
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "Tem tradução pra " +
                        "30 idiomas no " +
                        "aplicativo, então dá " +
                        "pra usar em bastante " +
                        "língua além do " +
                        "português.",
                )
            } else {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "Tem tradução pra " +
                        "20 idiomas no " +
                        "aplicativo, incluindo " +
                        "português e inglês.",
                )
            }
        }
        val parciais = ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "o ReiAnix tem tradução pra " +
                    "quanto idioma no " +
                    "aplicativo?",
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "resposta: $resposta",
            resposta?.contains("30 idiomas") ==
                true,
        )
        assertFalse(
            parciais.any { "20 idiomas" in it },
        )
    }

    // Geral: termo solto em opiniao de
    // anime (livro original, plataforma
    // onde assistir, jogo de olhares) nao
    // e capacidade falsa. So afirmacao
    // atribuida ao Rei/ReiAnix descarta.
    @Test
    fun geralOpiniaoTermoSoltoAceita() {
        val casos = listOf(
            "Horimiya é bom?" to
                "É bom, sim: adapta bem o " +
                "livro original e o casal " +
                "conversa em vez de enrolar. " +
                "Se você gosta de romance " +
                "leve, vale assistir.",
            "Frieren vale a pena?" to
                "Vale a pena, sim, mesmo " +
                "sendo lento. Dá pra ver na " +
                "plataforma oficial de " +
                "streaming que você já usa.",
            "Jujutsu Kaisen é bom?" to
                "É bom, sim: o jogo de " +
                "olhares nas lutas segura a " +
                "tensão. Se você curte ação " +
                "direta, vai gostar.",
            "One Piece é bom mesmo?" to
                "É bom, sim, posso afirmar: " +
                "a aventura cresce muito com " +
                "o tempo. Se você gosta de " +
                "mundo enorme, vale entrar.",
            "Monster vale a pena?" to
                "Vale a pena, sim. Sou o Rei, " +
                "mascote do ReiAnix, e acho " +
                "o suspense dele raro de tão " +
                "bem amarrado.",
        )
        for ((pergunta, resposta) in casos) {
            assertFalse(
                pergunta,
                ReiKiloClient
                    .capacidadeFalsaReiAnix(
                        pergunta, resposta,
                    ),
            )
            assertTrue(
                pergunta,
                ReiKiloClient.textoFinalValido(
                    resposta, pergunta,
                ),
            )
            assertTrue(
                pergunta,
                ReiKiloClient.parcialValido(
                    resposta, pergunta,
                ),
            )
        }
        // Atribuicao falsa continua fora.
        assertTrue(
            ReiKiloClient.capacidadeFalsaReiAnix(
                "o ReiAnix tem jogos?",
                "Tem sim, o ReiAnix tem dicas " +
                    "de jogos pra você.",
            ),
        )
        assertTrue(
            ReiKiloClient.capacidadeFalsaReiAnix(
                "o que você consegue fazer?",
                "Consigo te ajudar com " +
                    "pedidos, compras e livros " +
                    "também.",
            ),
        )
    }

    // Sequencia geral: turno do app com
    // gate descartando, turno seguinte de
    // anime responde sem limpar cooldown
    // e sem ficha contaminar a opiniao.
    @Test
    fun sequenciaAppDepoisAnimeResponde() {
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "Tem tradução pra " +
                        "30 idiomas no " +
                        "aplicativo, então dá " +
                        "pra usar em bastante " +
                        "língua além do " +
                        "português.",
                )
            } else {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "Tem tradução pra " +
                        "20 idiomas no " +
                        "aplicativo, incluindo " +
                        "português e inglês.",
                )
            }
        }
        val idiomas = runBlocking {
            ReiKiloClient.askStreaming(
                "o ReiAnix tem tradução pra " +
                    "quanto idioma no " +
                    "aplicativo?",
                onPartial = {},
            )
        }
        assertTrue(
            idiomas?.contains("30 idiomas") ==
                true,
        )
        val prompt = "Contexto da conversa:\n" +
            "Pessoa: o ReiAnix tem tradução " +
            "pra quanto idioma no " +
            "aplicativo?\n" +
            "Rei: Tem tradução pra 30 " +
            "idiomas no aplicativo.\n" +
            "Pergunta atual: Horimiya é bom?"
        assertEquals(
            ReiKiloClient.SYSTEM_PROMPT,
            ReiKiloClient.sistemaParaPergunta(
                prompt,
            ),
        )
        assertEquals(
            650,
            ReiKiloClient.tetoTokensCorrida(
                prompt,
            ),
        )
        val opiniao = "É bom, sim: " +
            "**Horimiya** é um romance leve " +
            "e direto, com um casal que " +
            "conversa em vez de enrolar. Se " +
            "você gosta de comédia " +
            "romântica curta, vale muito " +
            "assistir."
        // Sem limpar cooldown do turno 1.
        ReiKiloClient.transporteTeste = { _, _ ->
            ReiKiloClient.RespostaTransporteTeste(
                code = 200, texto = opiniao,
            )
        }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                prompt,
                onPartial = { parciais.add(it) },
            )
        }
        assertEquals(opiniao, resposta)
        assertTrue(parciais.contains(opiniao))
        assertNull(ReiKiloClient.lastFailureReason)
    }

    // Print 2026-12-29: frase completa so
    // na junta; criador sozinho so criador;
    // quem e sozinho sem criador; correcao
    // verdadeira aceita com desculpa e nao
    // repete a frase completa.
    @Test
    fun identidadeFacetaECorrecaoPrint() {
        val completa = "Eu sou o Rei, o " +
            "mascote e assistente virtual " +
            "do ReiAnix, fui criado pela " +
            "equipe do ReiAnix para ajudar " +
            "você com tudo o que precisar " +
            "por aqui."
        assertFalse(
            ReiKiloClient.textoFinalValido(
                completa, "quem criou voce?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Fui criado pela equipe do " +
                    "ReiAnix.",
                "quem criou voce?",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                completa, "quem é você?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Eu sou o Rei, o mascote e " +
                    "assistente virtual do " +
                    "ReiAnix.",
                "quem é você?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                completa,
                "quem é você quem criou voce?",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                completa,
                "mandei falar quem criou voce",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Foi mal, você tem razão: " +
                    "você só perguntou quem me " +
                    "criou. Fui criado pela " +
                    "equipe do ReiAnix.",
                "mandei falar quem criou voce",
            ),
        )
        // Modelo responde natural, sem
        // frase pronta: redacao livre com
        // o fato certo passa em cada faceta.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Quem me criou foi a equipe " +
                    "do ReiAnix.",
                "e quem criou voce?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Sou o Rei, mascote e " +
                    "assistente virtual do " +
                    "ReiAnix, pra te ajudar " +
                    "por aqui.",
                "quem é você?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Sou o Rei, mascote e " +
                    "assistente virtual do " +
                    "ReiAnix, e fui criado " +
                    "pela equipe do ReiAnix.",
                "quem é você quem criou voce?",
            ),
        )
        // Turno anterior nao junta: completa
        // em "e quem criou" separado e em
        // "me conta mais sobre quem criou"
        // continua fora do perguntado.
        assertFalse(
            ReiKiloClient.textoFinalValido(
                completa,
                "Contexto da conversa:\n" +
                    "Pessoa: quem é você?\n" +
                    "Rei: Eu sou o Rei, o " +
                    "mascote e assistente " +
                    "virtual do ReiAnix.\n" +
                    "Pergunta atual: e quem " +
                    "criou voce?",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                completa,
                "me conta mais sobre quem " +
                    "criou voce",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Fui criado pela equipe do " +
                    "ReiAnix, que me fez pra " +
                    "ajudar você aqui no app.",
                "me conta mais sobre quem " +
                    "criou voce",
            ),
        )
        // Print 2026-12-29 23:48: final
        // completo sem parcial vencedor
        // escapava do gate de faceta.
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Sou o Rei, o mascote e " +
                    "assistente virtual do " +
                    "ReiAnix. Fui criado pela " +
                    "equipe do ReiAnix.",
                "quem e voce?",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Eu sou o Rei, o mascote e " +
                    "assistente virtual criado " +
                    "pela equipe do ReiAnix " +
                    "— e sim, a gente faz " +
                    "todo esse papel com " +
                    "muito carinho e " +
                    "paciência!",
                "quem criou voce?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Eu sou o Rei, o mascote e " +
                    "assistente virtual do " +
                    "ReiAnix! Estou aqui pra " +
                    "te ajudar a encontrar " +
                    "anime e cuidar da sua " +
                    "biblioteca.",
                "quem e voce?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Fui criado pela equipe do " +
                    "ReiAnix para ajudar você " +
                    "a organizar e assistir " +
                    "seus animes no app.",
                "quem criou voce?",
            ),
        )
        assertTrue(
            ReiKiloClient.correcaoIgnorada(
                "voce errou, sao gratis sim",
                "Não tenho confirmação disso.",
            ),
        )
        assertFalse(
            ReiKiloClient.correcaoIgnorada(
                "voce errou, sao gratis sim",
                "Foi mal, você tem razão: " +
                    "são grátis, sim.",
            ),
        )
    }

    // Rei, print Nyx 2026-12-30: modelo
    // fala com as palavras dele; estilo
    // e do prompt, gate nao descarta
    // resposta certa com outra redacao.
    @Test
    fun estiloNaturalNaoDescartaModelo() {
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Horimiya e um romance " +
                    "escolar bem gostoso de " +
                    "acompanhar, com um casal " +
                    "que funciona demais.",
                "Horimiya e bom?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Quem me desenvolveu foi a " +
                    "equipe por tras do " +
                    "ReiAnix, pra eu te ajudar " +
                    "com sua biblioteca.",
                "quem criou voce?",
            ),
        )
    }

    // Print Black Clover 2026-12-30:
    // bastidor de ferramenta/card, fala
    // cortada no meio e repeticao da fala
    // anterior descartam o candidato.
    @Test
    fun blackCloverBastidorCortadaRepetida() {
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "A nota e 7,9, mas como a " +
                    "ferramenta nao separa por " +
                    "temporada, nao da pra " +
                    "identificar. Os cards " +
                    "anexados sao Black Clover.",
                "o que falam da segunda " +
                    "temporada de Black Clover?",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "A pergunta se vale a pena " +
                    "assistir ao Black Clover e " +
                    "um bom comeco, sim, com o " +
                    "desenvolvimento de Asta e",
                "Vale a pena assistir " +
                    "Black Clover?",
            ),
        )
        val ctx = "Contexto da conversa:\n" +
            "Pessoa: segunda temporada de " +
            "Black Clover\n" +
            "Rei: A segunda temporada e " +
            "frequentemente citada como a " +
            "mais polida e emocional da " +
            "serie inteira.\n" +
            "Pessoa: vale a pena?"
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Vale a pena, sim, porque a " +
                    "segunda temporada e " +
                    "frequentemente citada como " +
                    "a mais polida e emocional.",
                ctx,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Vale a pena, sim. **Black " +
                    "Clover** cresce muito na " +
                    "segunda temporada, com " +
                    "lutas melhores e o Asta " +
                    "evoluindo de verdade.",
                ctx,
            ),
        )
    }

    // Print 2026-12-30: Witch respondeu,
    // "e horimiya?" caiu em nao consegui.
    // Continuacao herda o sentido da
    // pergunta anterior.
    @Test
    fun continuacaoHerdaSentidoOpiniao() {
        val prompt = "Contexto da conversa:\n" +
            "Pessoa: Witch Hat Atelier e " +
            "bom mesmo ou e ruim?\n" +
            "Rei: E muito bom.\n" +
            "Pergunta atual: e horimiya?"
        assertFalse(
            ReiKiloClient.aberturaForaDoSentido(
                prompt,
                "E bom, sim. Horimiya traz " +
                    "um romance escolar leve.",
            ),
        )
        assertTrue(
            ReiKiloClient.opiniaoSemVeredito(
                prompt,
                "Horimiya e um romance " +
                    "escolar sobre dois alunos.",
            ),
        )
        assertFalse(
            ReiKiloClient.opiniaoSemVeredito(
                prompt,
                "E bom, sim. Horimiya traz " +
                    "um romance escolar leve.",
            ),
        )
    }

    // Print 10961: identidade de 1 frase
    // e descartada e o proximo modelo
    // responde com 2 frases medias; turno
    // seguinte "Witch Hat Atelier e bom?"
    // responde opiniao de modelo sem
    // limpar cooldown e sem ficha.
    @Test
    fun sequenciaIdentidadeDepoisWitchResponde() {
        val curta = "Sou o Rei, mascote e " +
            "assistente virtual do ReiAnix, " +
            "criado pela equipe do Reinan " +
            "para ajudar com anime, " +
            "biblioteca e player local."
        // Identidade exata aprovada pelo
        // Rei (2026-12-29): 1 frase longa,
        // equipe do ReiAnix.
        val completa = "Eu sou o Rei, o " +
            "mascote e assistente virtual " +
            "do ReiAnix, fui criado pela " +
            "equipe do ReiAnix para ajudar " +
            "você com tudo o que precisar " +
            "por aqui."
        assertTrue(
            ReiKiloClient.identidadeCurtaDemais(
                "quem é você quem criou voce?",
                curta,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                curta,
                "quem é você quem criou voce?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                completa,
                "quem é você quem criou voce?",
            ),
        )
        // Multi identidade+capacidade: frase
        // exata + capacidade verdadeira passa;
        // exata sozinha nao responde a
        // capacidade e continuacao inventada
        // continua descartada.
        val multiCapacidade = completa +
            " Consigo sim: eu acho e recomendo " +
            "anime da sua biblioteca local e " +
            "leio nota, reviews, fórum e feed " +
            "da comunidade do AniList."
        val perguntaMulti =
            "voce consegue fazer mesmo? quais " +
                "seu nome? e quem te criou?"
        assertTrue(
            ReiKiloClient.textoFinalValido(
                multiCapacidade, perguntaMulti,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                completa, perguntaMulti,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                completa +
                    " Sinto que fui feito pra ser " +
                    "seu companheiro.",
                perguntaMulti,
            ),
        )
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200, texto = completa,
                )
            } else {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200, texto = curta,
                )
            }
        }
        val identidade = runBlocking {
            ReiKiloClient.askStreaming(
                "quem é você quem criou voce?",
                onPartial = {},
            )
        }
        assertEquals(completa, identidade)
        val prompt = "Contexto da conversa:\n" +
            "Pessoa: quem é você quem criou " +
            "voce?\nRei: " + completa + "\n" +
            "Pergunta atual: Witch Hat " +
            "Atelier é bom?"
        assertEquals(
            ReiKiloClient.SYSTEM_PROMPT,
            ReiKiloClient.sistemaParaPergunta(
                prompt,
            ),
        )
        val opiniao = "É bom, sim: " +
            "**Witch Hat Atelier** tem um " +
            "mundo de magia lindo e uma " +
            "protagonista fácil de torcer. " +
            "Se você gosta de fantasia com " +
            "arte caprichada, vale assistir."
        // Sem limpar cooldown do turno 1.
        ReiKiloClient.transporteTeste = { _, _ ->
            ReiKiloClient.RespostaTransporteTeste(
                code = 200, texto = opiniao,
            )
        }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                prompt,
                onPartial = { parciais.add(it) },
            )
        }
        assertEquals(opiniao, resposta)
        assertTrue(parciais.contains(opiniao))
        assertNull(ReiKiloClient.lastFailureReason)
    }

    // Opiniao valida nao morre por
    // metafora de livro, titulo em ingles
    // nem parcial longo sem palavra-funcao.
    @Test
    fun opiniaoValidaNaoDescartadaPorGate() {
        val casos = listOf(
            "É bom, sim. **Witch Hat " +
                "Atelier** parece um livro " +
                "ilustrado, e posso te ajudar " +
                "com esse livro se quiser " +
                "começar.",
            "É bom, sim, e o ReiAnix tem " +
                "na biblioteca esse clima de " +
                "livro ilustrado de **Witch " +
                "Hat Atelier**.",
            "**Witch Hat Atelier**, the art " +
                "of magic in cores vivas, " +
                "encanta pelo visual " +
                "caprichado e ritmo calmo.",
        )
        for (resposta in casos) {
            assertTrue(
                resposta,
                ReiKiloClient.textoFinalValido(
                    resposta,
                    "Witch Hat Atelier é bom?",
                ),
            )
        }
        assertTrue(
            ReiKiloClient.parcialValido(
                "**Witch Hat Atelier** " +
                    "encanta pelo visual " +
                    "caprichado, ritmo calmo, " +
                    "personagens cativantes",
                "Witch Hat Atelier é bom?",
            ),
        )
        // Identidade nao e factual curto.
        assertEquals(
            650,
            ReiKiloClient.tetoTokensCorrida(
                "quem é você quem criou voce?",
            ),
        )
        // Content em array de partes vale.
        assertEquals(
            "É bom, sim, arte linda e " +
                "magia criativa que prende.",
            ReiKiloClient.parseContent(
                "{\"choices\":[{\"message\":" +
                    "{\"content\":[{\"type\":" +
                    "\"text\",\"text\":\"É " +
                    "bom, sim, arte linda e " +
                    "magia criativa que " +
                    "prende.\"}]}}]}",
                "Witch Hat Atelier é bom?",
            ),
        )
    }

    // Frente falhando/descartando em
    // perguntas diferentes: proximo
    // modelo ganha, streaming e ask.
    @Test
    fun frenteFalhaProximoGanhaGeral() {
        val opiniao = "Vale a pena, sim: " +
            "**Frieren** é calmo e bonito, " +
            "com o tempo passando de um " +
            "jeito que emociona. Se você " +
            "gosta de fantasia sem pressa, " +
            "vai gostar."
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            when (candidato.provedor) {
                ReiKiloClient.PROVEDOR_KILO ->
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 429,
                            retryAfter = "120",
                        )
                ReiKiloClient.PROVEDOR_BLOCKRUN ->
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = "Sou o Rei, " +
                                "mascote do " +
                                "ReiAnix, fui " +
                                "feito pra ajudar " +
                                "com pedidos e " +
                                "dicas de jogos.",
                        )
                else -> {
                    Thread.sleep(50L)
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = opiniao,
                        )
                }
            }
        }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "Frieren vale a pena?",
                onPartial = { parciais.add(it) },
            )
        }
        assertEquals(opiniao, resposta)
        assertFalse(
            parciais.any { "jogos" in it },
        )
        ReiKiloClient.limparCooldowns()
        val respostaAsk = runBlocking {
            ReiKiloClient.ask(
                "Frieren vale a pena?",
            )
        }
        assertEquals(opiniao, respostaAsk)
    }

    // Mensagem humana so depois de todos
    // os 12 tentados e indisponiveis.
    @Test
    fun todosTentadosAntesMensagemHumana() {
        val chamadas =
            ConcurrentLinkedQueue<
                ReiKiloClient.Candidato>()
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            chamadas.add(candidato)
            ReiKiloClient.RespostaTransporteTeste(
                code = 429, retryAfter = "120",
            )
        }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "Horimiya é bom?",
                onPartial = { parciais.add(it) },
            )
        }
        assertNull(resposta)
        assertTrue(parciais.isEmpty())
        assertEquals(15, chamadas.size)
        val chaves = chamadas.map {
            it.provedor + "|" + it.model
        }
        assertEquals(
            chaves.size, chaves.distinct().size,
        )
        assertEquals(
            setOf("Kilo", "BlockRun", "OVHcloud", "Cloudflare"),
            chamadas.map { it.provedor }.toSet(),
        )
        assertTrue(
            ReiKiloClient.lastFailureReason !=
                null,
        )
    }

    // Sentido exato (Rei, print 10964):
    // vale a pena so se perguntaram,
    // e bom so se perguntaram, comparacao
    // nunca abre vale a pena nem e bom.
    @Test
    fun aberturaSentidoExatoTresCasos() {
        assertFalse(
            ReiKiloClient.aberturaForaDoSentido(
                "Frieren vale a pena?",
                "Vale a pena, sim, mesmo lento.",
            ),
        )
        assertFalse(
            ReiKiloClient.aberturaForaDoSentido(
                "Horimiya é bom?",
                "É bom, sim, romance leve.",
            ),
        )
        assertTrue(
            ReiKiloClient.aberturaForaDoSentido(
                "Horimiya é bom?",
                "Vale a pena, sim, romance leve.",
            ),
        )
        assertTrue(
            ReiKiloClient.aberturaForaDoSentido(
                "Frieren vale a pena?",
                "É bom, sim, fantasia calma.",
            ),
        )
        val comparacao =
            "entre Naruto e dragon ball z " +
                "qual tem a melhor reputação?"
        assertTrue(
            ReiKiloClient.aberturaForaDoSentido(
                comparacao,
                "Vale a pena, sim. Naruto tem " +
                    "reputação mais consolidada.",
            ),
        )
        assertTrue(
            ReiKiloClient.aberturaForaDoSentido(
                comparacao,
                "É bom, sim. Naruto tem " +
                    "reputação mais consolidada.",
            ),
        )
        assertFalse(
            ReiKiloClient.aberturaForaDoSentido(
                comparacao,
                "**Naruto** tem a melhor " +
                    "reputação entre os dois.",
            ),
        )
        // Vale a pena no meio nao e abertura.
        assertFalse(
            ReiKiloClient.aberturaForaDoSentido(
                comparacao,
                "**Naruto** tem a melhor " +
                    "reputação. Vale a pena ver " +
                    "os dois com calma.",
            ),
        )
    }

    // Abertura variada (Rei): mesmo
    // sentido sem repetir sempre o molde;
    // vale a pena fora do sentido cai.
    @Test
    fun aberturaVariadaMesmoSentido() {
        for (resposta in listOf(
            "É ótimo, romance leve e direto.",
            "Ele é muito bom, romance leve.",
            "É perfeita pra quem curte romance.",
            "É excelente, comédia romântica afiada.",
            "É bom, sim, romance leve.",
        )) {
            assertFalse(
                resposta,
                ReiKiloClient.aberturaForaDoSentido(
                    "Horimiya é bom?",
                    resposta,
                ),
            )
        }
        assertTrue(
            ReiKiloClient.aberturaForaDoSentido(
                "Horimiya é bom?",
                "Vale a pena, sim, romance leve.",
            ),
        )
        // Variacao tambem e abertura fora do
        // sentido em comparacao/reputacao.
        assertTrue(
            ReiKiloClient.aberturaForaDoSentido(
                "entre Naruto e dragon ball z " +
                    "qual tem a melhor reputação?",
                "É excelente. Naruto tem " +
                    "reputação mais consolidada.",
            ),
        )
        assertFalse(
            ReiKiloClient.aberturaForaDoSentido(
                "Frieren vale a pena?",
                "Vale muito a pena, mesmo lento.",
            ),
        )
    }

    // Recomendacao repetida varia o
    // conjunto (print 10971 x Nyx):
    // mesmo pedido, mesmos 4 cai e o
    // proximo modelo responde diferente.
    @Test
    fun recomendacaoRepetidaVariaConjunto() {
        val pergunta = "Pergunta atual: me " +
            "recomenda 4 animes de comédia " +
            "romântica que eu possa gostar\n\n" +
            "Responda direto como Rei. " +
            "Titulos ja mostrados nesta " +
            "conversa, nao repita nenhum " +
            "deles havendo outro bom do " +
            "genero pedido: " +
            "Kaguya-sama: Love is War? | " +
            "Gurren Lagann | DAN DA DAN | " +
            "My Dress-Up Darling " +
            "fim dos ja mostrados."
        val repetida = "Separei quatro comédias " +
            "românticas pra você: " +
            "**Kaguya-sama: Love is War?**, " +
            "**Gurren Lagann**, " +
            "**DAN DA DAN** e " +
            "**My Dress-Up Darling**. " +
            "Todas misturam romance e humor."
        val variada = "Separei quatro comédias " +
            "românticas pra você: " +
            "**Horimiya**, **Toradora!**, " +
            "**Lovely Complex** e " +
            "**Monthly Girls' Nozaki-kun**. " +
            "Todas misturam romance e humor."
        assertTrue(
            ReiKiloClient
                .recomendacaoRepetiuMostrados(
                    pergunta, repetida,
                ),
        )
        assertFalse(
            ReiKiloClient
                .recomendacaoRepetiuMostrados(
                    pergunta, variada,
                ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                repetida, pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                variada, pergunta,
            ),
        )
    }

    // Comparacao: abertura errada nao
    // vence nem aparece; proximo modelo
    // com veredito ganha, streaming e ask.
    @Test
    fun comparacaoAberturaErradaProximoGanha() {
        val errada = "Vale a pena, sim. " +
            "Os dois são clássicos enormes, " +
            "cada um com sua força. " +
            "Dragon Ball Z abriu caminho pro " +
            "anime no mundo, enquanto Naruto " +
            "marcou uma geração com " +
            "personagens e superação."
        val certa = "Os dois são clássicos " +
            "enormes e a reputação de cada " +
            "um vem de um lugar diferente. " +
            "**Dragon Ball Z** abriu caminho " +
            "pro anime no mundo com ação e " +
            "batalhas icônicas, enquanto " +
            "**Naruto** marcou uma geração " +
            "com personagens, laços e " +
            "superação."
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient
                    .RespostaTransporteTeste(
                        code = 200, texto = certa,
                    )
            } else {
                ReiKiloClient
                    .RespostaTransporteTeste(
                        code = 200, texto = errada,
                    )
            }
        }
        val pergunta =
            "entre Naruto e dragon ball z " +
                "qual tem a melhor reputação?"
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                pergunta,
                onPartial = { parciais.add(it) },
            )
        }
        assertEquals(certa, resposta)
        assertFalse(
            parciais.any {
                it.contains("Vale a pena")
            },
        )
        ReiKiloClient.limparCooldowns()
        val respostaAsk = runBlocking {
            ReiKiloClient.ask(pergunta)
        }
        assertEquals(certa, respostaAsk)
    }

    // Todos abrem fora do sentido:
    // nenhum candidato válido vence; a resposta
    // incorreta não é mostrada como fallback.
    @Test
    fun comparacaoTodosAberturaErradaNaoVence() {
        val errada = "Vale a pena, sim. " +
            "Os dois são clássicos enormes, " +
            "cada um com sua força. " +
            "Dragon Ball Z abriu caminho pro " +
            "anime no mundo, enquanto Naruto " +
            "marcou uma geração com " +
            "personagens e superação."
        ReiKiloClient.transporteTeste = {
                _, _ ->
            ReiKiloClient.RespostaTransporteTeste(
                code = 200, texto = errada,
            )
        }
        val resposta = runBlocking {
            ReiKiloClient.ask(
                "entre Naruto e dragon ball z " +
                    "qual tem a melhor " +
                    "reputação?",
            )
        }
        assertNull(resposta)
    }

    // Reputacao entre classicos (Rei,
    // print 10971 x Nyx): equilibrada,
    // sem declarar vencedor nem indicar
    // lado. Texto exato do print cai e
    // o proximo modelo responde; pedir
    // qual assistir primeiro ou criterio
    // objetivo pode escolher.
    @Test
    fun reputacaoEquilibradaSemVencedor() {
        val pergunta =
            "entre Naruto e dragon ball z " +
                "qual tem a melhor reputação?"
        val print10971 =
            "Naruto tem a melhor reputação " +
                "entre os dois, pois costuma " +
                "ser mais lembrado pela " +
                "construção de personagens e " +
                "pela jornada emocional ao " +
                "longo dos anos. Dragon Ball Z " +
                "é um marco clássico de ação e " +
                "batalhas icônicas, ideal se " +
                "você gosta de confrontos " +
                "diretos e poder crescente. Se " +
                "o critério é impacto narrativo " +
                "e vínculo com o elenco, eu " +
                "indico Naruto."
        assertTrue(
            ReiKiloClient
                .comparacaoReputacaoEscolheuLado(
                    pergunta, print10971,
                ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                print10971, pergunta,
            ),
        )
        val equilibrada =
            "Os dois são clássicos enormes " +
                "e a reputação de cada um vem " +
                "de um lugar diferente. " +
                "Dragon Ball Z abriu caminho " +
                "pro anime no mundo com ação " +
                "e batalhas icônicas, enquanto " +
                "Naruto marcou uma geração com " +
                "personagens, laços e " +
                "superação."
        assertFalse(
            ReiKiloClient
                .comparacaoReputacaoEscolheuLado(
                    pergunta, equilibrada,
                ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                equilibrada, pergunta,
            ),
        )
        // Print 11023: a brevidade sozinha nao
        // invalida uma resposta sem vencedor;
        // o gate de reputacao rejeita apenas
        // quem escolhe um lado sem pedido.
        val print11023 =
            "**Naruto** marcou gerações com " +
                "sua jornada de superação e " +
                "universo ninja detalhado, " +
                "enquanto **Dragon Ball Z** se " +
                "consolidou como referência " +
                "global de batalhas e " +
                "personagens icônicos."
        assertTrue(
            ReiKiloClient
                .comparacaoReputacaoCurtaDemais(
                    pergunta, print11023,
                ),
        )
        // So prompt (2026-12-30): curta
        // demais nao descarta mais; gate
        // so verdade/faceta/vazamento.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                print11023, pergunta,
            ),
        )
        assertFalse(
            ReiKiloClient
                .comparacaoReputacaoCurtaDemais(
                    pergunta, equilibrada,
                ),
        )
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient
                    .RespostaTransporteTeste(
                        code = 200,
                        texto = equilibrada,
                    )
            } else {
                ReiKiloClient
                    .RespostaTransporteTeste(
                        code = 200,
                        texto = print11023,
                    )
            }
        }
        val parciais11023 =
            ConcurrentLinkedQueue<String>()
        val resposta11023 = runBlocking {
            ReiKiloClient.askStreaming(
                pergunta,
                onPartial = {
                    parciais11023.add(it)
                },
            )
        }
        assertEquals(print11023, resposta11023)
        assertFalse(
            parciais11023.any {
                it.contains("referência global")
            },
        )
        ReiKiloClient.limparCooldowns()
        val respostaAsk11023 = runBlocking {
            ReiKiloClient.ask(pergunta)
        }
        assertEquals(print11023, respostaAsk11023)
        ReiKiloClient.limparCooldowns()
        // Qual assistir primeiro: pode
        // escolher lado.
        assertFalse(
            ReiKiloClient
                .comparacaoReputacaoEscolheuLado(
                    "entre Naruto e Dragon " +
                        "Ball Z, qual assistir " +
                        "primeiro pela reputação?",
                    "Eu indico Naruto primeiro, " +
                        "pela jornada dos " +
                        "personagens.",
                ),
        )
        // Criterio objetivo com dado: pode
        // declarar o maior.
        assertFalse(
            ReiKiloClient
                .comparacaoReputacaoEscolheuLado(
                    "entre Naruto e Dragon " +
                        "Ball Z, qual tem a maior " +
                        "nota e melhor reputação?",
                    "Dragon Ball Z tem a melhor " +
                        "reputação no card, com " +
                        "nota maior que Naruto.",
                ),
        )
        // Streaming: quem escolheu lado nao
        // vence nem aparece; equilibrada
        // do proximo modelo ganha.
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient
                    .RespostaTransporteTeste(
                        code = 200,
                        texto = equilibrada,
                    )
            } else {
                ReiKiloClient
                    .RespostaTransporteTeste(
                        code = 200,
                        texto = print10971,
                    )
            }
        }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                pergunta,
                onPartial = { parciais.add(it) },
            )
        }
        assertEquals(equilibrada, resposta)
        assertFalse(
            parciais.any {
                it.contains("eu indico Naruto")
            },
        )
    }

    // B8/QA B3: cooldown max(atual, novo), curto
    // em 400/404/vazio/erro, cancelado nao
    // registra e 402/429 nunca furados. Grupo 1:
    // 402 pausa o modelo por 30min e o provedor
    // so por 3min (um 402 nao prova cota do
    // provedor inteiro acabada; nunca pagar);
    // 429/403 seguem so no modelo.
    @Test
    fun cooldownMaxProvedorECurto() {
        ReiKiloClient.limparCooldowns()
        val agora = 2_000_000L
        val c = ReiKiloClient.candidatosParaCorrida(
            retry = false, ovhIndice = 0,
        )
        // 402 longo nao encurta com 429 depois.
        ReiKiloClient.registrarCooldown(
            c[0], ReiKiloClient.TipoFalha.HTTP_402, agora,
        )
        ReiKiloClient.registrarCooldown(
            c[0], ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                c[0], agora + 61_000L,
            ),
        )
        // 402 pausa SO o modelo que falhou por
        // 30min; irmao do mesmo provedor segue
        // livre na corrida.
        val outroKilo = c.first {
            it.provedor == "Kilo" && it != c[0]
        }
        assertFalse(
            ReiKiloClient.emCooldown(outroKilo, agora + 1),
        )
        assertFalse(
            ReiKiloClient.emCooldown(
                outroKilo, agora + 2 * 60_000L,
            ),
        )
        assertFalse(
            ReiKiloClient.emCooldown(
                outroKilo, agora + 4 * 60_000L,
            ),
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                c[0], agora + 29 * 60_000L,
            ),
        )
        assertFalse(
            ReiKiloClient.emCooldown(c[1], agora + 1),
        )
        assertFalse(
            ReiKiloClient.emCooldown(c[2], agora + 1),
        )
        // OVH 429 fica no modelo, nao no provedor.
        ReiKiloClient.limparCooldowns()
        ReiKiloClient.registrarCooldown(
            c[2], ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        val outroOvh = ReiKiloClient.Candidato(
            "OVHcloud", ReiKiloClient.ENDPOINT_OVH,
            ReiKiloClient.OVH_MODELS[1], 0L,
        )
        assertFalse(
            ReiKiloClient.emCooldown(outroOvh, agora + 1),
        )
        // Curto: 400/404/vazio/erro no corpo.
        for (tipo in listOf(
            ReiKiloClient.TipoFalha.HTTP_400_404,
            ReiKiloClient.TipoFalha.VAZIO,
            ReiKiloClient.TipoFalha.ERRO_CORPO,
            ReiKiloClient.TipoFalha.TIMEOUT,
        )) {
            assertTrue(
                "cooldown $tipo",
                ReiKiloClient.duracaoCooldownMs(
                    tipo,
                ) != null,
            )
        }
        assertNull(
            ReiKiloClient.duracaoCooldownMs(
                ReiKiloClient.TipoFalha.CANCELADO,
            ),
        )
        // Todos em 429: vazio, nunca furar.
        ReiKiloClient.limparCooldowns()
        c.forEach {
            ReiKiloClient.registrarCooldown(
                it, ReiKiloClient.TipoFalha.HTTP_429, agora,
            )
        }
        assertTrue(
            ReiKiloClient.candidatosDisponiveis(
                c, agora + 1,
            ).isEmpty(),
        )
        ReiKiloClient.limparCooldowns()
    }

    @Test
    fun reservaSoCabeNoOrcamento() {
        val c = ReiKiloClient.candidatosParaCorrida(
            retry = false, ovhIndice = 0,
        )
        assertEquals(15, c.size)
        // Reserva nao e descartada, mas o
        // escalonamento nao encolhe: lancar
        // os 12 em poucos segundos queimava
        // a cota dos turnos seguintes.
        val cabem = ReiKiloClient
            .candidatosQueCabem(c, budgetMs = 2_000L)
        assertEquals(15, cabem.size)
        assertEquals(
            c.map { it.delayMs },
            cabem.map { it.delayMs },
        )
        assertTrue(
            ReiKiloClient.candidatosQueCabem(
                c, budgetMs = 0L,
            ).isEmpty(),
        )
    }

    // B1/B7: decisao de encerramento da corrida.
    @Test
    fun decisaoEncerrarCorridaBloqueantes() {
        val inicio = 100_000L
        // Print 10961: sem vencedor no
        // deadline do primeiro token, mas
        // com modelo vivo, a corrida
        // continua (matar aqui gerava
        // "não consegui responder").
        assertNull(
            ReiKiloClient.decisaoEncerrarCorrida(
                agoraMs = inicio + 16_000L,
                inicioMs = inicio,
                budgetMs = 28_000L,
                temVencedor = false,
                ultimoProgressoMs = inicio,
                fins = 5, total = 9, iniciados = 9,
                proximoDelayMs = 6_000L,
                primeiroTokenDeadlineMs = 16_000L,
            ),
        )
        // Uma pausa de 4s após o primeiro trecho não pode
        // interromper um modelo que ainda pode continuar.
        assertNull(
            ReiKiloClient.decisaoEncerrarCorrida(
                agoraMs = inicio + 7_000L,
                inicioMs = inicio,
                budgetMs = 28_000L,
                temVencedor = true,
                ultimoProgressoMs = inicio + 3_000L,
                fins = 1, total = 9, iniciados = 3,
                proximoDelayMs = null,
                primeiroTokenDeadlineMs = 16_000L,
            ),
        )
        // Vencedor realmente parado encerra sem esperar 28s.
        assertEquals(
            "vencedor travou",
            ReiKiloClient.decisaoEncerrarCorrida(
                agoraMs = inicio + 10_000L,
                inicioMs = inicio,
                budgetMs = 28_000L,
                temVencedor = true,
                ultimoProgressoMs = inicio + 3_000L,
                fins = 1, total = 9, iniciados = 3,
                proximoDelayMs = null,
                primeiroTokenDeadlineMs = 16_000L,
            ),
        )
        // Reserva ainda por largar tambem
        // nao e descartada pelo deadline
        // do primeiro token.
        assertNull(
            ReiKiloClient.decisaoEncerrarCorrida(
                agoraMs = inicio + 26_000L,
                inicioMs = inicio,
                budgetMs = 28_000L,
                temVencedor = false,
                ultimoProgressoMs = inicio,
                fins = 3, total = 12, iniciados = 3,
                proximoDelayMs = 14_000L,
                primeiroTokenDeadlineMs = 16_000L,
            ),
        )
        // Progresso recente continua.
        assertNull(
            ReiKiloClient.decisaoEncerrarCorrida(
                agoraMs = inicio + 5_000L,
                inicioMs = inicio,
                budgetMs = 28_000L,
                temVencedor = true,
                ultimoProgressoMs = inicio + 4_500L,
                fins = 1, total = 9, iniciados = 3,
                proximoDelayMs = null,
                primeiroTokenDeadlineMs = 16_000L,
            ),
        )
    }

    // B9: parcial lixo/think/ingles nao vence;
    // sanitize nao corta meio de frase.
    @Test
    fun parcialValidoESanitizeFraseCompleta() {
        assertFalse(ReiKiloClient.parcialValido(null))
        assertFalse(ReiKiloClient.parcialValido("   "))
        assertFalse(
            ReiKiloClient.parcialValido(
                "<think>pensando na resposta",
            ),
        )
        assertFalse(
            ReiKiloClient.parcialValido(
                "I am sorry but I cannot help you " +
                    "with that request and there is " +
                    "nothing that you can do for this",
            ),
        )
        assertTrue(
            ReiKiloClient.parcialValido(
                "Your Lie in April emociona muito",
            ),
        )
        val truncado = ReiKiloClient.sanitize(
            "Your Lie in April emociona porque " +
                "junta romance e musica. E depois " +
                "ele comeca a falar de outra coisa " +
                "sem terminar a frase no meio do",
            truncado = true,
        )
        assertEquals(
            "Your Lie in April emociona porque " +
                "junta romance e musica.",
            truncado,
        )
        assertEquals(
            "Resposta limpa.",
            ReiKiloClient.sanitize(
                "<think>raciocinio</think>" +
                    "Resposta limpa.",
            ),
        )
    }

    // B10: erro no corpo 200/SSE, content so String.
    @Test
    fun erroCorpoEContentSoString() {
        val erro = ReiKiloClient.parseContentDetalhado(
            """{"error":{"code":429,"message":"limite"}}""",
        )
        assertNull(erro.texto)
        assertTrue(erro.motivo.contains("429"))
        val array = ReiKiloClient.parseContentDetalhado(
            """{"choices":[{"message":{"content":["oi"]}}]}""",
        )
        assertNull(array.texto)
        assertTrue(array.motivo.contains("não textual"))
        val length = ReiKiloClient.parseContentDetalhado(
            """{"choices":[{"finish_reason":"length","message":{"content":"Frase cortada no meio da explicacao longa"}}]}""",
        )
        assertFalse(length.completo)
        assertTrue(
            ReiKiloClient.parseSseErro(
                "data: {\"error\":{\"message\":\"boom\"}}",
            )?.contains("erro no stream") == true,
        )
        assertNull(
            ReiKiloClient.parseSseDelta(
                "data: {\"choices\":[{\"delta\":" +
                    "{\"content\":[\"oi\"]}}]}",
            ),
        )
    }

    // B9: promptCurto preserva fonte/extras/so-fonte
    // e sistema curto guarda identidade/fontes.
    @Test
    fun promptCurtoPreservaFonteESistemaCurto() {
        val longo = "Pergunta atual: recomenda romance " +
            "so pelo kitsu, o que indica?\n" +
            "Resultado da ferramenta: " +
            "x".repeat(2000) + "\n" +
            "Pesquisa paralela no AniList achou: " +
            "Obra Extra. Extra paralelo: nao " +
            "substitui os cards do Kitsu pedidos.\n" +
            "Fonte: Consulta ao Kitsu\n" +
            "- 1. Anime do Kitsu (2020), 12 episodios"
        val curto = ReiKiloClient.promptCurto(longo)
        assertTrue(curto.contains("so pelo kitsu"))
        assertTrue(curto.contains("Pesquisa paralela"))
        assertTrue(curto.contains("Fonte: Consulta"))
        assertTrue(curto.contains("Anime do Kitsu"))
        val sistema = ReiKiloClient.SYSTEM_PROMPT_CURTO
        assertTrue(sistema.contains("equipe do ReiAnix"))
        assertTrue(sistema.contains("não é streaming"))
        assertTrue(
            sistema.contains("AniList e Kitsu são complementares"),
        )
        assertTrue(
            sistema.contains(
                "fonte exclusiva pedida",
            ),
        )
        assertTrue(sistema.contains("respeitada sem fallback"))
        val principal = ReiKiloClient.SYSTEM_PROMPT
        assertTrue(
            principal.contains("AniList e Kitsu") &&
                principal.contains("fontes complementares"),
        )
        assertTrue(
            principal.contains(
                "fonte exclusiva pedida", true,
            ),
        )
        assertFalse(
            principal.contains("pesquisados em paralelo"),
        )
        assertTrue(sistema.contains("Wikipedia"))
    }


    @Test
    fun sanitizeVazamentoMetaDuplicacaoEAsterisco() {
        // Vazamento meta em ingles sai, fala fica.
        assertEquals(
            "Horimiya é bom e leve.",
            ReiKiloClient.sanitize(
                "Horimiya é bom e leve. " +
                    "Ensure no markdown. No extra text.",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Ensure no markdown, no extra text",
            ),
        )
        // Aspas + mesma resposta duplicada.
        assertEquals(
            "Horimiya é bom. Vale a pena.",
            ReiKiloClient.sanitize(
                "\"Horimiya é bom. Vale a pena.\" " +
                    "Horimiya é bom. Vale a pena.",
            ),
        )
        // Markdown livre fica (tela renderiza).
        assertEquals(
            "Eu indico **Horimiya**.\n" +
                "- leve\n- romance",
            ReiKiloClient.sanitize(
                "Eu indico **Horimiya**.\n" +
                    "- leve\n- romance",
            ),
        )
    }

    @Test
    fun sanitizeTiraReternirERespeitaTetoParcial() {
        assertEquals(
            "Horimiya é bom.",
            ReiKiloClient.sanitize(
                "Horimiya é bom. " +
                    "[[retenir:segredo]]",
            ),
        )
        val longo = "Frase um bem completa aqui. " +
            "Frase dois tambem completa. " +
            "Frase tres que passa do teto."
        val cortado = ReiKiloClient.sanitize(
            longo, teto = 40,
        )
        assertTrue(
            "teto parcial: $cortado",
            cortado.orEmpty().length <= 40,
        )
    }

    @Test
    fun warmupThrottle() {
        assertTrue(
            ReiKiloClient.deveAquecer(100_000L, 0L),
        )
        assertFalse(
            ReiKiloClient.deveAquecer(100_000L, 90_000L),
        )
        assertTrue(
            ReiKiloClient.deveAquecer(160_000L, 100_000L),
        )
    }

    // Rodada 3 (Rei/QA): parcial ingles curto nao
    // vence, reserva revalida, sanitize truncado
    // sem frase completa, cooldown estruturado
    // 302/403/5xx/rede, reserva tardia rebaseada
    // e promptCurto com so-fonte no fim.
    @Test
    fun rodada3ParcialReservaCooldownPrompt() {
        // Ingles curto nao vence parcial nem final.
        assertFalse(
            ReiKiloClient.parcialValido(
                "I recommend this anime for you",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Frieren is a great anime to watch",
            ),
        )
        assertTrue(
            ReiKiloClient.parcialValido(
                "Eu recomendo Frieren para voce",
            ),
        )
        // Titulo solto sem sinal nao vence curto.
        assertFalse(
            ReiKiloClient.parcialValido(
                "Frieren Beyond Journey",
            ),
        )
        // Reserva em ingles nao sai.
        assertNull(
            ReiKiloClient.reservaParcialValida(
                "I recommend this anime for you " +
                    "because it is very good and " +
                    "the story is great to watch.",
            ),
        )
        // Reserva pt cortada na frase completa.
        assertEquals(
            "Eu recomendo Frieren porque emociona " +
                "muito e a historia e linda.",
            ReiKiloClient.reservaParcialValida(
                "Eu recomendo Frieren porque " +
                    "emociona muito e a historia " +
                    "e linda. E depois ele comeca " +
                    "a falar sem terminar no meio",
            ),
        )
        // Sem frase completa: null, nao meio frase.
        assertNull(
            ReiKiloClient.sanitize(
                "Eu recomendo Frieren porque ele " +
                    "emociona muito e continua " +
                    "falando sem fechar a frase",
                truncado = true,
            ),
        )
        assertNull(
            ReiKiloClient.reservaParcialValida(
                "Eu recomendo Frieren porque ele " +
                    "emociona muito e continua " +
                    "falando sem fechar a frase",
            ),
        )
        // Cooldown estruturado por codigo.
        assertEquals(
            ReiKiloClient.TipoFalha.HTTP_3XX,
            ReiKiloClient.tipoHttp(302),
        )
        assertEquals(
            ReiKiloClient.TipoFalha.HTTP_403,
            ReiKiloClient.tipoHttp(403),
        )
        assertEquals(
            ReiKiloClient.TipoFalha.HTTP_5XX,
            ReiKiloClient.tipoHttp(503),
        )
        for (tipo in listOf(
            ReiKiloClient.TipoFalha.HTTP_3XX,
            ReiKiloClient.TipoFalha.HTTP_403,
            ReiKiloClient.TipoFalha.HTTP_5XX,
            ReiKiloClient.TipoFalha.REDE,
        )) {
            assertTrue(
                "cooldown $tipo",
                ReiKiloClient.duracaoCooldownMs(
                    tipo,
                ) != null,
            )
        }
        // Erro SSE com codigo 429 vira tipo 429;
        // mensagem com 429 sem codigo nao.
        assertEquals(
            ReiKiloClient.TipoFalha.HTTP_429,
            ReiKiloClient.parseSseErroTipo(
                "data: {\"error\":{\"code\":429," +
                    "\"message\":\"limite\"}}",
            ),
        )
        assertEquals(
            ReiKiloClient.TipoFalha.ERRO_CORPO,
            ReiKiloClient.parseSseErroTipo(
                "data: {\"error\":{\"message\":" +
                    "\"erro 429 no texto\"}}",
            ),
        )
        // Reserva tardia: frente em cooldown nao
        // atrasa; primeiro livre em 0, escalonado.
        ReiKiloClient.limparCooldowns()
        val agora = 3_000_000L
        val c = ReiKiloClient.candidatosParaCorrida(
            retry = false, ovhIndice = 0,
        )
        ReiKiloClient.registrarCooldown(
            c[0], ReiKiloClient.TipoFalha.HTTP_429,
            agora,
        )
        ReiKiloClient.registrarCooldown(
            c[1], ReiKiloClient.TipoFalha.HTTP_429,
            agora,
        )
        val livres = ReiKiloClient
            .candidatosDisponiveis(c, agora + 1)
        assertTrue(livres.isNotEmpty())
        assertEquals(0L, livres.first().delayMs)
        assertTrue(
            "escalonado: ${livres.map { it.delayMs }}",
            livres.zipWithNext().all {
                it.second.delayMs >= it.first.delayMs
            },
        )
        ReiKiloClient.limparCooldowns()
        // PromptCurto: so-fonte no fim de pergunta
        // longa sobrevive; cards todos presentes.
        val longo = "Pergunta atual: " +
            "quero um romance bem emocionante " +
            "x".repeat(900) +
            " e no fim so pelo kitsu\n" +
            "Resultado da ferramenta: " +
            "y".repeat(1500) + "\n" +
            (1..8).joinToString("\n") {
                "- $it. Anime Numero $it (2020), " +
                    "12 episodios, nota 8,5, " +
                    "generos Romance/Drama, " +
                    "detalhe " + "z".repeat(120)
            }
        val curto = ReiKiloClient.promptCurto(longo)
        assertTrue(
            "teto promptCurto: ${curto.length}",
            curto.length <= 8000,
        )
        assertTrue(curto.contains("so pelo kitsu"))
        for (i in 1..8) {
            assertTrue(
                "card $i no promptCurto",
                curto.contains("Anime Numero $i"),
            )
        }
    }
    @Test
    fun promptPreservaContinuidadeSemCumprimentoRepetido() {
        val regra = "retome exatamente o assunto em andamento"
        assertTrue(ReiKiloClient.SYSTEM_PROMPT.contains(regra))
        // Prompt unico: curto e o mesmo sistema.
        assertEquals(
            ReiKiloClient.SYSTEM_PROMPT,
            ReiKiloClient.SYSTEM_PROMPT_CURTO,
        )
        assertTrue(
            ReiKiloClient.SYSTEM_PROMPT.length in 1600..3100,
        )
        // instrucaoCurta e so o delta do turno.
        assertEquals(
            "",
            ReiRespostaCurta.instrucaoCurta("sim"),
        )
        assertTrue(
            ReiRespostaCurta.instrucaoCurta(
                "recomenda romance sem violencia",
            ).contains("sem violencia"),
        )
    }

    @Test
    fun factualEsfriaEOpiniaoNao() {
        val factual = JSONObject(
            ReiKiloClient.buildRequestJson(
                "modelo",
                "Pergunta atual: quantos episodios " +
                    "tem Frieren?",
            ),
        )
        assertEquals(
            0.65, factual.getDouble("temperature"), 0.001,
        )
        assertEquals(
            0.92, factual.getDouble("top_p"), 0.001,
        )
        assertEquals(
            450,
            ReiKiloClient.tetoTokensCorrida(
                "quantos episodios tem Frieren?",
            ),
        )
        // Opiniao citando nota nao vira factual.
        val opiniao = JSONObject(
            ReiKiloClient.buildRequestJson(
                "modelo",
                "qual sua opiniao, Frieren e bom? " +
                    "a nota dele e alta?",
            ),
        )
        assertEquals(
            0.8, opiniao.getDouble("temperature"), 0.001,
        )
        assertEquals(
            0.9, opiniao.getDouble("top_p"), 0.001,
        )
        assertEquals(
            650,
            ReiKiloClient.tetoTokensCorrida(
                "qual sua opiniao, Frieren e bom?",
            ),
        )
    }

    @Test
    fun promptCurtoPreservaContextoFocoRestricaoNumeradas() {
        val longo = "Contexto da conversa:\n" +
            "Pessoa: quero romance leve\n" +
            "Rei: eu indico Horimiya, um anime leve\n" +
            "Aquele/esse anime e Horimiya.\n" +
            "Restricao: sem spoiler\n" +
            "Pergunta atual: perguntas numeradas\n" +
            "1. quantos episodios tem Horimiya?\n" +
            "2. qual o estudio dele?\n" +
            "Dados de ferramenta: " +
            "x".repeat(9000) + "\n" +
            "- 1. Horimiya (2021), 13 episodios"
        val curto = ReiKiloClient.promptCurto(longo)
        assertTrue(
            "teto promptCurto: ${curto.length}",
            curto.length <= 8000,
        )
        assertTrue(curto.contains("Contexto da conversa:"))
        assertTrue(curto.contains("Horimiya."))
        assertTrue(curto.contains("sem spoiler"))
        assertTrue(curto.contains("1. quantos episodios"))
        assertTrue(curto.contains("2. qual o estudio"))
        assertTrue(curto.contains("trecho omitido"))
    }

    @Test
    fun buildRequestJsonNaoCortaRestricaoNemCardDoFim() {
        val pergunta = "Pergunta atual: indica um romance?\n" +
            "Dados de ferramenta: " +
            "x".repeat(15000) + "\n" +
            "Restricao: sem violencia\n" +
            "- 1. Card Final (2024), 12 episodios"
        val json = JSONObject(
            ReiKiloClient.buildRequestJson(
                "modelo", pergunta,
            ),
        )
        val conteudo = json.getJSONArray("messages")
            .getJSONObject(1).getString("content")
        assertTrue(conteudo.length <= 12000)
        assertTrue(conteudo.contains("sem violencia"))
        assertTrue(conteudo.contains("Card Final"))
        assertTrue(conteudo.contains("trecho omitido"))
    }

    // Retry-After: parser puro (segundos/data
    // HTTP, clamp 5s..15min) e pausa do modelo
    // 429/403; sem header mantem 60s e header
    // curto nunca encurta os 30min do modelo
    // em 402 (provedor descansa so 3min).
    @Test
    fun retryAfterParserECooldown() {
        val agora = 1_700_000_000_000L
        assertNull(ReiKiloClient.parseRetryAfterMs(null, agora))
        assertNull(ReiKiloClient.parseRetryAfterMs("  ", agora))
        assertNull(
            ReiKiloClient.parseRetryAfterMs("logo", agora),
        )
        assertEquals(
            120_000L,
            ReiKiloClient.parseRetryAfterMs("120", agora),
        )
        assertEquals(
            5_000L,
            ReiKiloClient.parseRetryAfterMs("1", agora),
        )
        assertEquals(
            900_000L,
            ReiKiloClient.parseRetryAfterMs("99999", agora),
        )
        val formato = SimpleDateFormat(
            "EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US,
        ).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }
        assertEquals(
            120_000L,
            ReiKiloClient.parseRetryAfterMs(
                formato.format(Date(agora + 120_000L)),
                agora,
            ),
        )
        assertEquals(
            5_000L,
            ReiKiloClient.parseRetryAfterMs(
                formato.format(Date(agora - 60_000L)),
                agora,
            ),
        )
        val c = ReiKiloClient.candidatosParaCorrida(
            retry = false, ovhIndice = 0,
        )
        // 429 com Retry-After 120: pausado aos 61s
        // (onde o padrao ja liberava), livre aos
        // 121s, e so naquele modelo.
        ReiKiloClient.registrarCooldown(
            c[0], ReiKiloClient.TipoFalha.HTTP_429,
            agora, retryAfterMs = 120_000L,
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                c[0], agora + 61_000L,
            ),
        )
        assertFalse(
            ReiKiloClient.emCooldown(
                c[0], agora + 121_000L,
            ),
        )
        val outroKilo = c.first {
            it.provedor == "Kilo" && it != c[0]
        }
        assertFalse(
            ReiKiloClient.emCooldown(outroKilo, agora + 1),
        )
        // Sem header: padrao de 60s continua.
        ReiKiloClient.limparCooldowns()
        ReiKiloClient.registrarCooldown(
            c[0], ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                c[0], agora + 59_000L,
            ),
        )
        assertFalse(
            ReiKiloClient.emCooldown(
                c[0], agora + 61_000L,
            ),
        )
        // 403 respeita Retry-After igual ao 429.
        ReiKiloClient.limparCooldowns()
        ReiKiloClient.registrarCooldown(
            c[0], ReiKiloClient.TipoFalha.HTTP_403,
            agora, retryAfterMs = 120_000L,
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                c[0], agora + 61_000L,
            ),
        )
        // 402 ignora Retry-After curto: os 30min
        // do modelo mandam.
        ReiKiloClient.limparCooldowns()
        ReiKiloClient.registrarCooldown(
            c[0], ReiKiloClient.TipoFalha.HTTP_402,
            agora, retryAfterMs = 5_000L,
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                c[0], agora + 121_000L,
            ),
        )
    }

    // Provedor falso, todos 429 com Retry-After
    // 120: turno falha honesto, nenhum modelo
    // pausado e repetido no retry (contagem de
    // chamadas sem duplicata) e a pausa segue o
    // header, nao os 60s padrao.
    @Test
    fun falsoTodos429NaoRepetePausado() {
        val chamadas =
            ConcurrentLinkedQueue<ReiKiloClient.Candidato>()
        ReiKiloClient.transporteTeste = { candidato, _ ->
            chamadas.add(candidato)
            ReiKiloClient.RespostaTransporteTeste(
                code = 429, retryAfter = "120",
            )
        }
        val resposta = runBlocking {
            ReiKiloClient.ask("o que e isekai?")
        }
        assertNull(resposta)
        assertTrue(chamadas.isNotEmpty())
        val chaves = chamadas.map {
            it.provedor + "|" + it.model
        }
        assertEquals(
            "modelo pausado repetido: $chaves",
            chaves.size, chaves.distinct().size,
        )
        assertEquals(
            setOf("Kilo", "BlockRun", "OVHcloud", "Cloudflare"),
            chamadas.map { it.provedor }.toSet(),
        )
        assertEquals(15, chamadas.size)
        val agora = System.currentTimeMillis()
        assertTrue(
            ReiKiloClient.emCooldown(
                chamadas.first(), agora + 61_000L,
            ),
        )
        assertFalse(
            ReiKiloClient.emCooldown(
                chamadas.first(), agora + 121_000L,
            ),
        )
    }

    // Provedor falso, todos 402: os tres
    // provedores sao chamados na primeira
    // corrida, o retry imediato nao chama
    // ninguem de novo (pausa curta de 3min do
    // provedor ainda vigente) e nenhum candidato
    // fica disponivel logo depois.
    @Test
    fun falsoTodos402RetryNaoMartela() {
        val chamadas =
            ConcurrentLinkedQueue<ReiKiloClient.Candidato>()
        ReiKiloClient.transporteTeste = { candidato, _ ->
            chamadas.add(candidato)
            ReiKiloClient.RespostaTransporteTeste(
                code = 402,
            )
        }
        val resposta = runBlocking {
            ReiKiloClient.ask("o que e isekai?")
        }
        assertNull(resposta)
        assertEquals(
            setOf("Kilo", "BlockRun", "OVHcloud", "Cloudflare"),
            chamadas.map { it.provedor }.toSet(),
        )
        // So os 6 que cabem na primeira corrida;
        // retry vazio = sem martelar o 402.
        assertEquals(15, chamadas.size)
        val chaves = chamadas.map {
            it.provedor + "|" + it.model
        }
        assertEquals(chaves.size, chaves.distinct().size)
        assertTrue(
            ReiKiloClient.candidatosDisponiveis(
                ReiKiloClient.candidatosParaCorrida(
                    retry = true, ovhIndice = 0,
                ),
            ).isEmpty(),
        )
    }

    // Mistura no streaming: Kilo 402 (modelo
    // 30min, provedor 3min), BlockRun 429 (so o
    // modelo) e OVHcloud responde e vence.
    @Test
    fun falsoMistura402429SucessoVence() {
        val chamadas =
            ConcurrentLinkedQueue<ReiKiloClient.Candidato>()
        ReiKiloClient.transporteTeste = { candidato, _ ->
            chamadas.add(candidato)
            when (candidato.provedor) {
                ReiKiloClient.PROVEDOR_KILO ->
                    ReiKiloClient.RespostaTransporteTeste(
                        code = 402,
                    )
                ReiKiloClient.PROVEDOR_BLOCKRUN ->
                    ReiKiloClient.RespostaTransporteTeste(
                        code = 429, retryAfter = "120",
                    )
                else -> {
                    // Segura o vencedor um instante
                    // pra frente falhar antes dele.
                    Thread.sleep(50L)
                    ReiKiloClient.RespostaTransporteTeste(
                        code = 200,
                        texto = "Horimiya é um romance " +
                            "leve e bonito, vale " +
                            "muito assistir.",
                    )
                }
            }
        }
        val parciais = ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "indica um romance leve?",
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "resposta: $resposta",
            resposta?.contains("Horimiya") == true,
        )
        assertTrue(
            chamadas.any {
                it.provedor == ReiKiloClient.PROVEDOR_KILO
            },
        )
        assertTrue(
            chamadas.any {
                it.provedor ==
                    ReiKiloClient.PROVEDOR_BLOCKRUN
            },
        )
        assertTrue(
            chamadas.any {
                it.provedor == ReiKiloClient.PROVEDOR_OVH
            },
        )
        assertTrue(
            chamadas.count {
                it.provedor ==
                    ReiKiloClient.PROVEDOR_KILO
            } > 1,
        )
        // BlockRun: 429 e so do modelo chamado.
        // Deterministico: registra 429 num modelo
        // e a reserva minimax continua livre.
        val agoraMistura = System.currentTimeMillis()
        val blockChamado = ReiKiloClient.Candidato(
            ReiKiloClient.PROVEDOR_BLOCKRUN,
            ReiKiloClient.ENDPOINT_BLOCKRUN,
            ReiKiloClient.BLOCKRUN_MODELS[0], 0L,
        )
        val blockReserva = ReiKiloClient.Candidato(
            ReiKiloClient.PROVEDOR_BLOCKRUN,
            ReiKiloClient.ENDPOINT_BLOCKRUN,
            ReiKiloClient.BLOCKRUN_MODELS[3], 0L,
        )
        ReiKiloClient.limparCooldowns()
        ReiKiloClient.registrarCooldown(
            blockChamado,
            ReiKiloClient.TipoFalha.HTTP_429,
            agoraMistura,
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                blockChamado, agoraMistura + 1,
            ),
        )
        assertFalse(
            ReiKiloClient.emCooldown(
                blockReserva, agoraMistura + 1,
            ),
        )
    }

    // Grupo 1 (provedores): slot OVH nao esconde
    // OVH livre, furo curto olha todos os
    // candidatos e temCandidatoLivre enxerga a
    // whitelist inteira.
    @Test
    fun ovhSorteadoPausadoOutroLivreEntra() {
        val agora = System.currentTimeMillis()
        fun ovh(modelo: String) =
            ReiKiloClient.Candidato(
                ReiKiloClient.PROVEDOR_OVH,
                ReiKiloClient.ENDPOINT_OVH, modelo, 0L,
            )
        // Sorteado (indice 0) em 429: entra o
        // proximo livre da rotacao, no mesmo slot,
        // com a mesma lista de 9 e os mesmos
        // delays de largada.
        ReiKiloClient.registrarCooldown(
            ovh(ReiKiloClient.OVH_MODELS[0]),
            ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        val c = ReiKiloClient.candidatosParaCorrida(
            retry = false, ovhIndice = 0,
        )
        assertEquals(15, c.size)
        assertEquals(
            ReiKiloClient.OVH_MODELS[1], c[2].model,
        )
        assertEquals(
            listOf(
                0L, 0L, 0L, 1_200L, 2_400L, 3_600L,
                4_800L, 6_000L, 7_200L, 8_400L,
                9_600L, 10_800L, 12_000L,
                13_200L, 14_400L,
            ),
            c.map { it.delayMs },
        )
        // Rotacao circular a partir do sorteado:
        // 0, 1 e 2 pausados, sorteado = 2, entra
        // o 3; no retry vale a mesma regra.
        ReiKiloClient.registrarCooldown(
            ovh(ReiKiloClient.OVH_MODELS[1]),
            ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        ReiKiloClient.registrarCooldown(
            ovh(ReiKiloClient.OVH_MODELS[2]),
            ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        assertEquals(
            ReiKiloClient.OVH_MODELS[3],
            ReiKiloClient.candidatosParaCorrida(
                retry = true, ovhIndice = 2,
            )[2].model,
        )
        // Todos os 4 pausados: mantem o sorteado
        // (quem decide e o cooldown, nao some o
        // slot da lista).
        ReiKiloClient.registrarCooldown(
            ovh(ReiKiloClient.OVH_MODELS[3]),
            ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        assertEquals(
            ReiKiloClient.OVH_MODELS[2],
            ReiKiloClient.candidatosParaCorrida(
                retry = false, ovhIndice = 2,
            )[2].model,
        )
    }

    @Test
    fun primeiroFalhaSegundoResponde() {
        val chamadas =
            ConcurrentLinkedQueue<ReiKiloClient.Candidato>()
        ReiKiloClient.transporteTeste = { candidato, _ ->
            chamadas.add(candidato)
            if (candidato.model ==
                "poolside/laguna-xs-2.1"
            ) {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "É bom, sim: é leve, " +
                        "bonito e direto ao ponto.",
                )
            } else {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 500,
                )
            }
        }
        val resposta = runBlocking {
            ReiKiloClient.ask("Horimiya é bom?")
        }
        assertTrue(
            resposta?.startsWith("É bom, sim") == true,
        )
        assertTrue(chamadas.any {
            it.model == "liquid/lfm-3-1.7b:free"
        })
        assertTrue(chamadas.any {
            it.model == "poolside/laguna-xs-2.1"
        })
    }

    @Test
    fun variosFalhamProximoModeloGanha() {
        val chamadas =
            ConcurrentLinkedQueue<ReiKiloClient.Candidato>()
        ReiKiloClient.transporteTeste = { candidato, _ ->
            chamadas.add(candidato)
            if ("reasoning" in candidato.model) {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "Vale a pena, sim: " +
                        "é curto, leve e fecha bem.",
                )
            } else {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 429, retryAfter = "120",
                )
            }
        }
        val resposta = runBlocking {
            ReiKiloClient.ask("Horimiya vale a pena?")
        }
        assertTrue(
            resposta?.startsWith(
                "Vale a pena, sim",
            ) == true,
        )
        assertTrue(chamadas.any {
            "reasoning" in it.model
        })
        assertTrue(chamadas.size > 3)
    }

    @Test
    fun furoCurtoETemCandidatoLivre() {
        val agora = 3_000_000L
        fun kilo(modelo: String) =
            ReiKiloClient.Candidato(
                ReiKiloClient.PROVEDOR_KILO,
                ReiKiloClient.ENDPOINT_KILO, modelo, 0L,
            )
        // Furo curto: quem libera mais cedo esta
        // em 429 (60s registrados 50s atras), mas
        // outro candidato so tem timeout. O furo
        // tenta o curto em vez de declarar vazio.
        val limite = kilo(ReiKiloClient.MODELS[0])
        val curto = kilo(ReiKiloClient.MODELS[1])
        ReiKiloClient.registrarCooldown(
            limite, ReiKiloClient.TipoFalha.HTTP_429,
            agora - 50_000L,
        )
        ReiKiloClient.registrarCooldown(
            curto, ReiKiloClient.TipoFalha.TIMEOUT,
            agora,
        )
        val furado = ReiKiloClient
            .candidatosDisponiveis(
                listOf(limite, curto), agora + 1,
            )
        assertEquals(
            listOf(curto.model),
            furado.map { it.model },
        )
        assertEquals(0L, furado[0].delayMs)
        // temCandidatoLivre: whitelist inteira.
        ReiKiloClient.limparCooldowns()
        assertTrue(
            ReiKiloClient.temCandidatoLivre(agora),
        )
        val todos = ReiKiloClient.MODELS.map {
            kilo(it)
        } + ReiKiloClient.BLOCKRUN_MODELS.map {
            ReiKiloClient.Candidato(
                ReiKiloClient.PROVEDOR_BLOCKRUN,
                ReiKiloClient.ENDPOINT_BLOCKRUN,
                it, 0L,
            )
        } + ReiKiloClient.OVH_MODELS.map {
            ReiKiloClient.Candidato(
                ReiKiloClient.PROVEDOR_OVH,
                ReiKiloClient.ENDPOINT_OVH, it, 0L,
            )
        } + ReiKiloClient.CLOUDFLARE_MODELS.map {
            ReiKiloClient.Candidato(
                ReiKiloClient.PROVEDOR_CLOUDFLARE,
                ReiKiloClient.ENDPOINT_CLOUDFLARE, it, 0L,
            )
        }
        // 14 dos 15 em 429: ainda resta Gemma 4
        // livre, portanto a whitelist deve retornar true.
        todos.dropLast(1).forEach {
            ReiKiloClient.registrarCooldown(
                it, ReiKiloClient.TipoFalha.HTTP_429,
                agora,
            )
        }
        assertTrue(
            ReiKiloClient.temCandidatoLivre(agora + 1),
        )
        // O ultimo tambem em 429: false.
        ReiKiloClient.registrarCooldown(
            todos.last(),
            ReiKiloClient.TipoFalha.HTTP_429, agora,
        )
        assertFalse(
            ReiKiloClient.temCandidatoLivre(agora + 1),
        )
        // O ultimo so com cooldown curto: o furo
        // alcanca, entao true.
        ReiKiloClient.limparCooldowns()
        todos.dropLast(1).forEach {
            ReiKiloClient.registrarCooldown(
                it, ReiKiloClient.TipoFalha.HTTP_429,
                agora,
            )
        }
        ReiKiloClient.registrarCooldown(
            todos.last(),
            ReiKiloClient.TipoFalha.TIMEOUT, agora,
        )
        assertTrue(
            ReiKiloClient.temCandidatoLivre(agora + 1),
        )
        // 402 em um modelo de cada provedor legado:
        // Cloudflare continua disponivel como reserva;
        // o modelo 402 segue pausado por 30 minutos.
        ReiKiloClient.limparCooldowns()
        ReiKiloClient.registrarCooldown(
            kilo(ReiKiloClient.MODELS[0]),
            ReiKiloClient.TipoFalha.HTTP_402, agora,
        )
        ReiKiloClient.registrarCooldown(
            ReiKiloClient.Candidato(
                ReiKiloClient.PROVEDOR_BLOCKRUN,
                ReiKiloClient.ENDPOINT_BLOCKRUN,
                ReiKiloClient.BLOCKRUN_MODELS[0], 0L,
            ),
            ReiKiloClient.TipoFalha.HTTP_402, agora,
        )
        ReiKiloClient.registrarCooldown(
            ReiKiloClient.Candidato(
                ReiKiloClient.PROVEDOR_OVH,
                ReiKiloClient.ENDPOINT_OVH,
                ReiKiloClient.OVH_MODELS[0], 0L,
            ),
            ReiKiloClient.TipoFalha.HTTP_402, agora,
        )
        assertTrue(
            ReiKiloClient.temCandidatoLivre(agora + 1),
        )
        val aposPausaCurta = agora +
            180_001L
        assertTrue(
            ReiKiloClient.temCandidatoLivre(
                aposPausaCurta,
            ),
        )
        assertFalse(
            ReiKiloClient.emCooldown(
                kilo(ReiKiloClient.MODELS[1]),
                aposPausaCurta,
            ),
        )
        assertTrue(
            ReiKiloClient.emCooldown(
                kilo(ReiKiloClient.MODELS[0]),
                agora + 29 * 60_000L,
            ),
        )
    }

    @Test
    fun vazamentoParcialPrintIdiomas10971() {
        val pergunta = "o ReiAnix tem tradução " +
            "pra quantos idiomas no total?"
        val vazado = "ção. Use \"É 30 idiomas.\" " +
            "Good. É 30 idiomas. A tradução " +
            "está disponível em 30 idiomas " +
            "diferentes no aplicativo."
        assertTrue(ReiKiloClient.vazamentoMeta(vazado))
        assertFalse(
            ReiKiloClient.parcialValido(
                "ção. Use \"É 30 idiomas.\" Good.",
                pergunta,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                ReiKiloClient.sanitize(vazado),
                pergunta,
            ),
        )
        assertNull(
            ReiKiloClient.reservaParcialValida(
                vazado, pergunta = pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "É 30 idiomas no aplicativo.",
                pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Use \"good morning\" para " +
                    "cumprimentar de manhã.",
            ),
        )
    }

    // Print 10971 (2 vazamentos): Witch
    // terminando "We need 2 sentences?" e
    // papeis de parede com planejamento
    // inteiro em ingles. Descarta inteiro,
    // nunca limpa rascunho, proximo modelo
    // limpo ganha e parcial vazado nao
    // aparece.
    @Test
    fun vazamentoPlanejamentoPrint10971() {
        val witch = "É bom, sim. Ele combina " +
            "um clima acolhedor e encantador " +
            "com uma história de crescimento " +
            "e magia que agrada quem curte " +
            "slice of life e fantasia leve, " +
            "especialmente se você gosta de " +
            "atmosferas fofas e personagens " +
            "carismáticos. We need 2 " +
            "sentences?"
        val papeis = ": first phrase " +
            "verdict: \"Não sei.\" Then " +
            "justification: mention that the " +
            "app oferece temas claros e " +
            "escuros, mas não há confirmação " +
            "sobre a gratuidade dos papéis " +
            "de parede. Keep it to 2–3 " +
            "sentences. Must be one " +
            "paragraph only. No extra. Must " +
            "be friendly, warm, patient."
        val perguntaPapeis = "os papéis de " +
            "parede no ReiAnix são todos " +
            "grátis?"
        assertTrue(ReiKiloClient.vazamentoMeta(witch))
        assertTrue(
            ReiKiloClient.vazamentoMeta(
                papeis, perguntaPapeis,
            ),
        )
        assertFalse(
            ReiKiloClient.parcialValido(witch),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                ReiKiloClient.sanitize(witch),
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                ReiKiloClient.sanitize(papeis),
                perguntaPapeis,
            ),
        )
        assertNull(
            ReiKiloClient.reservaParcialValida(
                papeis, pergunta = perguntaPapeis,
            ),
        )
        assertNull(
            ReiKiloClient.parseContent(
                "{\"choices\":[{\"message\":" +
                    "{\"content\":\"" +
                    papeis.replace("\"", "\\\"") +
                    "\"}}]}",
                perguntaPapeis,
            ),
        )
        // Limpo segue valido: titulo em
        // ingles, ensinar traducao e fala
        // certa dos papeis.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "**The Apothecary Diaries** é " +
                    "bom, sim: mistura mistério " +
                    "e humor.",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Use \"good morning\" para " +
                    "cumprimentar de manhã.",
                "como se diz bom dia em inglês?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "São grátis, sim: o ReiAnix " +
                    "não tem compras.",
                perguntaPapeis,
            ),
        )
        // Corrida: vazado perde, limpo do
        // proximo modelo ganha sem vazar
        // parcial.
        ReiKiloClient.transporteTeste = { candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200,
                    texto = "São grátis, sim: o " +
                        "ReiAnix não tem compras.",
                )
            } else {
                ReiKiloClient.RespostaTransporteTeste(
                    code = 200, texto = papeis,
                )
            }
        }
        val parciais = ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                perguntaPapeis,
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "resposta: $resposta",
            resposta?.startsWith("São grátis") ==
                true,
        )
        assertFalse(
            parciais.any {
                "first phrase" in it ||
                    "Keep it" in it
            },
        )
    }

    @Test
    fun identidadeSomenteFraseExataPrint10971() {
        val pergunta = "quem é você quem criou voce?"
        val exata = "Eu sou o Rei, o mascote e " +
            "assistente virtual do ReiAnix, " +
            "fui criado pela equipe do " +
            "ReiAnix para ajudar você com " +
            "tudo o que precisar por aqui."
        val continuou = exata + " Sinto que fui " +
            "feito pra ser seu companheiro " +
            "paciente e acolhedor, porque meus " +
            "papéis incluem recomendar animes, " +
            "consultar a biblioteca e guiar " +
            "suas escolhas, sem correr para " +
            "telas externas. É isso mesmo, " +
            "Rei – sempre pronto quando você " +
            "pedir."
        assertTrue(
            ReiKiloClient.textoFinalValido(
                exata, pergunta,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                continuou, pergunta,
            ),
        )
    }

    @Test
    fun longaSoQuandoPedirExplicar() {
        val longa = "Frase um com bastante " +
            "conteudo pra encher a resposta " +
            "sem necessidade nenhuma aqui. " +
            "Frase dois continua enrolando " +
            "com mais detalhe que ninguem " +
            "pediu nesta conversa agora. " +
            "Frase tres segue no mesmo ritmo " +
            "longo e cansativo pra leitura. " +
            "Frase quatro fecha o textao sem " +
            "ter sido pedida por ninguem. " +
            "Frase cinco ainda insiste em " +
            "continuar falando sem parar."
        assertTrue(
            ReiKiloClient.respostaLongaDemais(
                "Horimiya é bom?", longa,
            ),
        )
        assertFalse(
            ReiKiloClient.respostaLongaDemais(
                "explica detalhado Horimiya",
                longa,
            ),
        )
    }

    // Rei, print 11043 x 10971 perfeita:
    // opiniao virou 3 frases de sinopse
    // sem veredito; padrao e veredito
    // direto + frase media + card.
    @Test
    fun padraoCurtoDireto10971Print11043() {
        val witch11043 = "Witch Hat Atelier é " +
            "um anime encantador que mistura " +
            "magia e aventura de maneira " +
            "criativa. A história segue Coco, " +
            "uma jovem que descobre seu " +
            "talento para a magia e se junta " +
            "a um atelier de chapéus mágicos, " +
            "explorando um mundo repleto de " +
            "mistérios e desafios. Com sua " +
            "arte detalhada e narrativa " +
            "envolvente, o anime consegue " +
            "cativar tanto os fãs de fantasia " +
            "quanto os de slices of life."
        assertTrue(
            ReiKiloClient.opiniaoSemVeredito(
                "Witch Hat Atelier é bom",
                witch11043,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                witch11043,
                "Witch Hat Atelier é bom",
            ),
        )
        val horimiya11043 = "Horimiya é um " +
            "anime que apresenta uma " +
            "abordagem muito interessante ao " +
            "gênero de romance, mostrando " +
            "como as relações entre os " +
            "personagens se desenvolvem de " +
            "maneira natural e autêntica. A " +
            "história segue a vida de Hori e " +
            "Miyamura, dois estudantes do " +
            "ensino médio que, apesar de suas " +
            "aparências iniciais, têm " +
            "personalidades e vidas mais " +
            "complexas do que aparentam, o " +
            "que torna o anime muito " +
            "atraente para os fãs de " +
            "histórias de relacionamento e " +
            "desenvolvimento de personagens."
        assertTrue(
            ReiKiloClient.respostaLongaDemais(
                "e horimiya?", horimiya11043,
            ),
        )
        val perfeita10971 = "É bom, sim. " +
            "Witch Hat Atelier traz um clima " +
            "delicado de magia e descoberta, " +
            "com traços detalhados e foco no " +
            "aprendizado da protagonista, o " +
            "que agrada quem gosta de " +
            "fantasia mais calma e criativa."
        assertTrue(
            ReiKiloClient.textoFinalValido(
                perfeita10971,
                "Witch Hat Atelier é bom " +
                    "mesmo ou é ruim?",
            ),
        )
        // Factual com instrucao do turno
        // colada: "vale a pena" da
        // instrucao nao vira pedido de
        // opiniao nem exige veredito.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Horimiya tem 13 episódios.",
                "Pergunta atual: quantos " +
                    "episódios tem Horimiya?\n\n" +
                    "Responda direto como Rei. " +
                    "Opiniao: veredito direto; " +
                    "vale a pena so se " +
                    "perguntarem isso.",
            ),
        )
        // Sinopse pedida pode ter 3 frases.
        assertFalse(
            ReiKiloClient.respostaLongaDemais(
                "me conta a sinopse de Horimiya",
                horimiya11043,
            ),
        )
        // Papeis gratis: so o fato, sem
        // info desnecessaria nem plataforma.
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Sim, todos os papéis de " +
                    "parede, avatares e itens " +
                    "exclusivos do ReiAnix são " +
                    "gratuitos. Não há coleção " +
                    "temática de anime nem itens " +
                    "pagos na plataforma.",
                "todos os papéis de parede e " +
                    "avatares no ReiAnix são " +
                    "grátis?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "São grátis, sim: papéis de " +
                    "parede, avatares e itens " +
                    "exclusivos do ReiAnix são " +
                    "todos gratuitos.",
                "todos os papéis de parede e " +
                    "avatares no ReiAnix são " +
                    "grátis?",
            ),
        )
    }

    // Rei, print 10971 x Nyx: pediu 4 de
    // comedia romantica, texto explicou 3
    // em 3 frases longas ("esses tres") e
    // cards viraram 4 com intruso. Nyx:
    // 2 frases curtas, 4 cards, sem
    // explicar um por um.
    @Test
    fun recomendacaoQuantidadeCurtaPrint10971() {
        val pergunta = "me recomenda 4 animes " +
            "de comédia romântica que eu " +
            "possa gostar"
        val print10971 = "Que tal " +
            "**Kaguya-sama: Love is War**, " +
            "**DAN DA DAN** e " +
            "**My Dress-Up Darling**? Eu " +
            "sugiro esses três porque eles " +
            "misturam comédia romântica com " +
            "personagens cativantes e " +
            "situações engraçadas, perfeitos " +
            "se você gostou do clima leve " +
            "de Horimiya. Kaguya-sama traz " +
            "uma disputa psicológica " +
            "divertida entre dois " +
            "estudantes inteligentes, DAN " +
            "DA DAN une ação, comédia e " +
            "romance com muita energia, e " +
            "My Dress-Up Darling foca em um " +
            "romance delicado entre um " +
            "garoto que faz bonecas e uma " +
            "garota apaixonada por cosplay, " +
            "ambos com animação colorida e " +
            "momentos adoráveis."
        assertTrue(
            ReiKiloClient
                .recomendacaoForaDoPedido(
                    pergunta, print10971,
                ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                print10971, pergunta,
            ),
        )
        // Curta 4/4 tipo Nyx: aceita.
        val boa = "Separei quatro comédias " +
            "românticas leves e divertidas " +
            "pra você: **Kaguya-sama: " +
            "Love is War**, **Horimiya**, " +
            "**Toradora!** e **My " +
            "Dress-Up Darling**. Todas " +
            "misturam romance fofo e humor " +
            "sem pesar, perfeitas pra " +
            "maratonar sem compromisso."
        assertFalse(
            ReiKiloClient
                .recomendacaoForaDoPedido(
                    pergunta, boa,
                ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                boa, pergunta,
            ),
        )
        // Sem quantidade: 2 a 3 curto vale.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Que tal **Horimiya**, " +
                    "**Toradora!** e " +
                    "**Kaguya-sama: Love is " +
                    "War**? São comédias " +
                    "românticas leves, com " +
                    "personagens cativantes e " +
                    "humor sem pesar.",
                "me recomenda comédia " +
                    "romântica",
            ),
        )
        // Explicacao pedida: longa vale.
        assertFalse(
            ReiKiloClient
                .recomendacaoForaDoPedido(
                    "explica detalhado por " +
                        "que esses 4 de " +
                        "comédia romântica " +
                        "valem a pena",
                    print10971,
                ),
        )
        // Corrida: fora do pedido nao vence
        // nem aparece; curta do proximo
        // modelo ganha, streaming e ask.
        ReiKiloClient.transporteTeste = {
                candidato, _ ->
            if (candidato.provedor ==
                ReiKiloClient.PROVEDOR_OVH
            ) {
                Thread.sleep(50L)
                ReiKiloClient
                    .RespostaTransporteTeste(
                        code = 200, texto = boa,
                    )
            } else {
                ReiKiloClient
                    .RespostaTransporteTeste(
                        code = 200,
                        texto = print10971,
                    )
            }
        }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                pergunta,
                onPartial = { parciais.add(it) },
            )
        }
        assertEquals(boa, resposta)
        assertFalse(
            parciais.any {
                it.contains("esses três")
            },
        )
        ReiKiloClient.limparCooldowns()
        val respostaAsk = runBlocking {
            ReiKiloClient.ask(pergunta)
        }
        assertEquals(boa, respostaAsk)
    }

    @Test
    fun fichaPrecisaSemIndicarAnime() {
        assertFalse(
            ReiKiloClient.perguntaSobreReiAnix(
                "você pode me indicar um anime?",
            ),
        )
        assertTrue(
            ReiKiloClient.perguntaSobreReiAnix(
                "o ReiAnix tem quantos idiomas?",
            ),
        )
    }

    @Test
    fun papeisAvataresGratisPrint10971() {
        val pergunta = "sobre os papéis de " +
            "parede avatares e outros itens " +
            "exclusivos do ReiAnix são todos " +
            "grátis?"
        assertTrue(
            ReiKiloClient.FICHA_REI_REIANIX
                .contains("todos gratuitos"),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Não tenho confirmação sobre " +
                    "isso e não posso afirmar " +
                    "se são todos gratuitos.",
                pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "São grátis, sim. O ReiAnix " +
                    "não tem compras, então " +
                    "papéis de parede, avatares " +
                    "e itens exclusivos são " +
                    "todos gratuitos.",
                pergunta,
            ),
        )
    }

    @Test
    fun correcaoGratisAceitaPrint10971() {
        val pergunta = "mais se não tem compras " +
            "então são gratuitos?"
        assertTrue(
            ReiKiloClient.SYSTEM_PROMPT.contains(
                "aceite na hora com desculpa leve",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Não tenho confirmação e não " +
                    "posso afirmar se são todos " +
                    "gratuitos.",
                pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Foi mal, você tem razão: são " +
                    "gratuitos, sim, porque o " +
                    "ReiAnix não tem compras.",
                pergunta,
            ),
        )
    }

    @Test
    fun papeisSemDetalheInventadoPrint10971() {
        // Sequencia Witch -> Horimiya -> papeis:
        // acertou gratis, inventou colecao
        // inspirada em anime do contexto.
        val pergunta = "os papéis de parede " +
            "no ReiAnix são todos grátis?"
        assertTrue(
            ReiKiloClient.FICHA_REI_REIANIX
                .contains(
                    "só afirme que são " +
                        "gratuitos",
                ),
        )
        assertFalse(
            ReiKiloClient.FICHA_REI_REIANIX
                .contains("coleção temática"),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Sim, os papéis de parede no " +
                    "ReiAnix são gratuitos — " +
                    "o app oferece uma coleção " +
                    "de wallpapers inspirados " +
                    "em animes populares, como " +
                    "Horimiya, para você " +
                    "personalizar a tela do " +
                    "seu dispositivo sem custo " +
                    "adicional.",
                pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "São grátis, sim. O ReiAnix " +
                    "não tem compras, então " +
                    "os papéis de parede são " +
                    "todos gratuitos.",
                pergunta,
            ),
        )
        // Negacao verdadeira passa.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "São grátis, sim. Os papéis " +
                    "de parede não são " +
                    "inspirados em animes.",
                pergunta,
            ),
        )
    }

    // Print 11043 + sabe-tudo 2026-12-29:
    // agora a troca por cards EXISTE, entao
    // prometer e verdade e negar descarta;
    // "avatar fofinho" (item do app) nao
    // vira personagem do Horimiya.
    @Test
    fun trocaAvatarFofinhoPrint11043() {
        val perguntaTroca = "você consegue " +
            "mudar um papel de parede pra " +
            "mim ou avatar?"
        assertTrue(
            ReiKiloClient.FICHA_REI_REIANIX
                .contains(
                    "trocar wallpaper, avatar e " +
                        "moldura por cards",
                ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Posso sim, mas preciso que " +
                    "você me diga qual papel " +
                    "de parede ou avatar " +
                    "específico você quer " +
                    "trocar no seu app " +
                    "ReiAnix! É só me " +
                    "informar o nome ou a " +
                    "descrição do novo item " +
                    "que quiser, e eu faço " +
                    "a troca por você.",
                perguntaTroca,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Não consigo trocar papel " +
                    "de parede nem avatar " +
                    "por você. A troca você " +
                    "faz no seu perfil, " +
                    "escolhendo o item que " +
                    "quiser.",
                perguntaTroca,
            ),
        )
        assertTrue(
            ReiKiloClient.perguntaSobreReiAnix(
                "avatar fofinho",
            ),
        )
        assertFalse(
            ReiKiloClient.perguntaSobreReiAnix(
                "Avatar é bom?",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Claro! Horimiya tem uns " +
                    "avatares super fofinhos " +
                    "no ReiAnix, tipo o de " +
                    "Hori com o cabelo liso " +
                    "ou o do Miyamura com " +
                    "aquele sorriso tímido. " +
                    "Se quiser, posso te " +
                    "ajudar a encontrar um " +
                    "específico ou até " +
                    "sugerir personalizar o " +
                    "seu com base nos " +
                    "personagens!",
                "avatar fofinho",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "O avatar fofinho é um " +
                    "item do ReiAnix e é " +
                    "grátis. Quer que eu " +
                    "troque pra ele?",
                "avatar fofinho",
            ),
        )
        // Negacao verdadeira passa.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "São grátis, sim. Os " +
                    "avatares não são de " +
                    "personagens de anime.",
                "os avatares no ReiAnix " +
                    "são grátis?",
            ),
        )
    }

    // Print 10971, mesmo APK acertando e
    // errando conforme o modelo vencedor:
    // papéis grátis respondido com "não
    // sei se todos... não menciona...
    // entre em contato com o suporte do
    // ReiAnix". Fuga da ficha descarta e
    // o próximo modelo responde o fato.
    @Test
    fun fugaDaFichaSuportePrint10971() {
        val pergunta = "os papéis de parede " +
            "são todos grátis no ReiAnix?"
        val fuga = "Não sei se todos os " +
            "papéis de parede são grátis no " +
            "ReiAnix, pois o app destaca o " +
            "suporte a 30 idiomas e recursos " +
            "de player, mas não menciona " +
            "explicitamente a disponibilidade " +
            "ou custo dos wallpapers. Se " +
            "quiser confirmar, consulte a " +
            "seção de temas ou entre em " +
            "contato com o suporte do ReiAnix."
        assertTrue(
            ReiKiloClient.fugaDaFicha(
                pergunta, fuga,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                fuga, pergunta,
            ),
        )
        assertFalse(
            ReiKiloClient.parcialValido(
                "Não sei se todos os papéis " +
                    "de parede são grátis no " +
                    "ReiAnix.",
                pergunta,
            ),
        )
        // Negar existencia de fato da
        // ficha tambem descarta (print
        // 10971): papeis existem e sao
        // gratis.
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Não, não tem papel de " +
                    "parede no ReiAnix. O app " +
                    "é um player e biblioteca " +
                    "local para organizar e " +
                    "reproduzir vídeos de anime " +
                    "que já estão no seu " +
                    "aparelho, sem loja ou " +
                    "catálogo de imagens para " +
                    "download.",
                pergunta,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Não, o ReiAnix não tem " +
                    "tradução para outros " +
                    "idiomas.",
                "o ReiAnix tem suporte a " +
                    "quantos idiomas?",
            ),
        )
        // Idiomas: fuga igual descarta.
        assertFalse(
            ReiKiloClient.textoFinalValido(
                "Não sei quantos idiomas o " +
                    "ReiAnix tem, verifique " +
                    "nas configurações.",
                "o ReiAnix tem suporte a " +
                    "quantos idiomas?",
            ),
        )
        // Fato afirmado e negação
        // verdadeira passam.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "São grátis, sim. O ReiAnix " +
                    "não tem compras, então os " +
                    "papéis de parede são todos " +
                    "gratuitos.",
                pergunta,
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Não são pagos: papéis de " +
                    "parede e avatares são " +
                    "todos gratuitos.",
                pergunta,
            ),
        )
        // Fora da ficha, "não sei"
        // honesto continua válido.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Não sei se o ReiAnix tem " +
                    "modo offline, isso eu não " +
                    "tenho confirmado por aqui.",
                "o ReiAnix tem modo offline?",
            ),
        )
        // Corrida: quem foge da ficha não
        // vence nem aparece; próximo limpo
        // entrega o fato.
        ReiKiloClient.transporteTeste =
            { candidato, _ ->
                if (candidato.provedor ==
                    ReiKiloClient.PROVEDOR_OVH
                ) {
                    Thread.sleep(50L)
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = "São grátis, " +
                                "sim. O ReiAnix " +
                                "não tem compras, " +
                                "então os papéis " +
                                "de parede são " +
                                "todos gratuitos.",
                        )
                } else {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200, texto = fuga,
                        )
                }
            }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                pergunta,
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "resposta: $resposta",
            resposta?.startsWith(
                "São grátis, sim",
            ) == true,
        )
        assertFalse(
            parciais.any {
                "suporte do ReiAnix" in it ||
                    "Não sei" in it
            },
        )
    }

    // Rei 2026-12-29: parcial exibido
    // sumia e virava "nao consegui".
    // Vencedor contamina depois do parcial
    // limpo, retry esgota nao tentados e o
    // proximo modelo entrega resposta real.
    @Test
    fun parcialExibidoNaoSomeProximoModeloGanha() {
        val parcialLimpo =
            "É bom, sim. Romance leve e direto, com um casal que cresce junto."
        val vazado = parcialLimpo +
            " We need 2 sentences?"
        val chamadasRetry =
            java.util.concurrent.atomic
                .AtomicInteger(0)
        ReiKiloClient.transporteTeste =
            { _, stream ->
                if (stream) {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = vazado,
                            parciais = listOf(
                                parcialLimpo,
                            ),
                        )
                } else if (
                    chamadasRetry
                        .incrementAndGet() <= 12
                ) {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 500,
                        )
                } else {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = "É bom, sim. " +
                                "Romance leve, " +
                                "direto e com " +
                                "personagens " +
                                "carismáticos.",
                        )
                }
            }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "Horimiya é bom?",
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "parcial exibido: $parciais",
            parciais.contains(parcialLimpo),
        )
        assertFalse(
            parciais.any {
                "We need" in it
            },
        )
        assertTrue(
            "resposta: $resposta",
            resposta?.contains(
                "carismáticos",
            ) == true,
        )
    }

    // Video 10971: "e horimiya?" apos
    // Witch, planejamento em ingles na
    // tela e depois "nao consegui
    // responder". Rascunho nunca aparece,
    // candidato morre e o proximo modelo
    // responde limpo na mesma pergunta.
    @Test
    fun vazamentoVideoHorimiyaProximoModeloGanha() {
        val video = "Wait need to keep " +
            "paragraph, no line breaks. " +
            "So: ‘É bom, sim, Horimiya é " +
            "um romance escolar leve e " +
            "doce.’ That's one sentence. " +
            "Need second sentence " +
            "justification: the chemistry " +
            "is natural. That's maybe " +
            "enough."
        assertTrue(
            ReiKiloClient.vazamentoMeta(
                video, "e horimiya?",
            ),
        )
        assertFalse(
            ReiKiloClient.parcialValido(
                video, "e horimiya?",
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                video, "e horimiya?",
            ),
        )
        // Variacoes de planejamento, nao
        // so a frase do video.
        listOf(
            "Hmm, should start with the " +
                "verdict. É bom, sim.",
            "Ok, need a closing sentence " +
                "now. Romance leve e doce.",
            "So: \"É ótimo.\" That is " +
                "the first sentence.",
            "Draft the answer first. " +
                "Horimiya é leve e doce.",
            "É bom, sim. Keep it in one " +
                "paragraph please.",
        ).forEach { rascunho ->
            assertTrue(
                rascunho,
                ReiKiloClient.vazamentoMeta(
                    rascunho, "Horimiya é bom?",
                ),
            )
        }
        // Limpo segue valido.
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "**The Apothecary Diaries** " +
                    "é ótimo: mistura mistério " +
                    "e humor com calma.",
                "The Apothecary Diaries é bom?",
            ),
        )
        assertTrue(
            ReiKiloClient.textoFinalValido(
                "Use \"good morning\" para " +
                    "cumprimentar de manhã.",
                "como se diz bom dia em inglês?",
            ),
        )
        ReiKiloClient.transporteTeste =
            { _, stream ->
                if (stream) {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = video,
                            parciais = listOf(video),
                        )
                } else {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = "É ótimo, sim. " +
                                "Horimiya é um " +
                                "romance escolar " +
                                "leve e doce, com " +
                                "química natural " +
                                "entre os " +
                                "protagonistas.",
                        )
                }
            }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "Horimiya é bom?",
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "resposta: $resposta",
            resposta?.startsWith("É ótimo") ==
                true,
        )
        assertFalse(
            parciais.any {
                "Wait" in it ||
                    "sentence" in it ||
                    "line breaks" in it
            },
        )
    }

    // Print 10971: papeis/avatares gratis
    // caiu em "pesquisa principal
    // demorou... parei no limite... nao
    // consegui confirmar... tentar de
    // novo para verificar". Fato da
    // ficha: descarta e o proximo
    // responde "Sao gratis, sim".
    @Test
    fun fichaSemDesculpaPesquisaLimitePrint10971() {
        val pergunta = "os papéis de parede " +
            "e avatares do ReiAnix são " +
            "grátis?"
        val print = "A pesquisa principal " +
            "demorou demais e eu parei ela " +
            "no limite para não travar, " +
            "então não consegui confirmar " +
            "isso agora. Se você quiser, " +
            "posso tentar de novo para " +
            "verificar se os papéis de " +
            "parede e avatares do ReiAnix " +
            "são gratuitos."
        assertTrue(
            ReiKiloClient.perguntaDaFicha(
                pergunta,
            ),
        )
        assertFalse(
            ReiKiloClient.textoFinalValido(
                print, pergunta,
            ),
        )
        ReiKiloClient.transporteTeste =
            { _, stream ->
                if (stream) {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = print,
                            parciais = listOf(print),
                        )
                } else {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = "São grátis, " +
                                "sim: papéis de " +
                                "parede e avatares " +
                                "do ReiAnix não " +
                                "têm custo, porque " +
                                "o app não tem " +
                                "compras.",
                        )
                }
            }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                pergunta,
                onPartial = { parciais.add(it) },
            )
        }
        assertTrue(
            "resposta: $resposta",
            resposta?.startsWith("São grátis") ==
                true,
        )
        assertFalse(
            parciais.any {
                "pesquisa principal" in it ||
                    "limite" in it
            },
        )
    }

    // Falha total real depois do parcial:
    // parcial limpo ja exibido nao some,
    // sem ressuscitar vazado.
    @Test
    fun parcialExibidoFalhaTotalNaoSome() {
        val parcialLimpo =
            "É bom, sim. Romance leve e direto, com um casal que cresce junto."
        ReiKiloClient.transporteTeste =
            { _, stream ->
                if (stream) {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 200,
                            texto = parcialLimpo +
                                " We need 2 " +
                                "sentences?",
                            parciais = listOf(
                                parcialLimpo,
                            ),
                        )
                } else {
                    ReiKiloClient
                        .RespostaTransporteTeste(
                            code = 500,
                        )
                }
            }
        val parciais =
            ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                "Horimiya é bom?",
                onPartial = { parciais.add(it) },
            )
        }
        assertEquals(parcialLimpo, resposta)
    }

    @Test
    fun parcialStreamingNaoMostraCaudaDeFraseInterrompida() {
        ReiKiloClient.limparCooldowns()
        val pergunta =
            "Black Clover Season 2 oque o pessoal anda falando na comunidade?"
        val primeiraFrase =
            "O pessoal está comentando bastante a continuação e elogiando os episódios recentes."
        val parcialCortado = primeiraFrase +
            " Também estão discutindo a evolução de Asta e Yuno, " +
            "que ficam mais fortes e confiantes em suas habilidades m"
        val respostaCompleta = primeiraFrase +
            " Também estão discutindo a evolução de Asta e Yuno, " +
            "que ficam mais fortes e confiantes em suas habilidades mágicas."

        ReiKiloClient.transporteTeste = { _, _ ->
            ReiKiloClient.RespostaTransporteTeste(
                code = 200,
                texto = respostaCompleta,
                parciais = listOf(primeiraFrase, parcialCortado),
            )
        }
        val exibidos = ConcurrentLinkedQueue<String>()
        val resposta = runBlocking {
            ReiKiloClient.askStreaming(
                pergunta,
                onPartial = { exibidos.add(it) },
            )
        }

        assertEquals(respostaCompleta, resposta)
        assertTrue(ReiKiloClient.respostaCortada(parcialCortado))
        assertFalse(ReiKiloClient.parcialValido(parcialCortado, pergunta))
        assertTrue(
            "a frase completa deve aparecer: $exibidos",
            exibidos.any { it == primeiraFrase },
        )
        assertFalse(
            "fragmento de palavra não pode aparecer: $exibidos",
            exibidos.any { it.endsWith("habilidades m") },
        )
    }

    @Test
    fun respostasNaoExibemBastidoresDeFerramenta() {
        assertTrue(
            ReiKiloClient.vazamentoMeta(
                "A ferramenta encontrou algumas opções que podem ser úteis.",
                "me recomenda animes de comedia",
            ),
        )
        assertTrue(
            ReiKiloClient.vazamentoMeta(
                "A busca da ferramenta retornou quatro resultados.",
                "me recomenda quatro animes",
            ),
        )
        assertFalse(
            ReiKiloClient.vazamentoMeta(
                "Separei quatro comédias para você conhecer.",
                "me recomenda quatro animes",
            ),
        )
    }

    @Test
    fun textoDaRecomendacaoPrecisaBaterComTodosOsCards() {
        val cards = listOf(
            AiAnimeCard(0, "Black Clover"),
            AiAnimeCard(0, "Assassination Classroom"),
            AiAnimeCard(0, "Naruto: Shippuden"),
            AiAnimeCard(0, "Welcome to Demon School! Iruma-kun"),
        )
        val correto =
            "Separei **Black Clover**, **Assassination Classroom**, " +
                "**Naruto: Shippuden** e **Welcome to Demon School! Iruma-kun**."
        assertTrue(
            ReiKiloClient.recomendacaoCardsConferemComTexto(
                correto, cards,
            ),
        )
        val divergente =
            "Separei **Black Clover**, **Assassination Classroom**, " +
                "**Welcome to Demon School! Iruma-kun** e " +
                "**The Devil is a Part-Timer!**."
        assertFalse(
            ReiKiloClient.recomendacaoCardsConferemComTexto(
                divergente, cards,
            ),
        )
        assertFalse(
            ReiKiloClient.recomendacaoCardsConferemComTexto(
                "**Black Clover** e **Naruto: Shippuden**.", cards,
            ),
        )
    }

    @Test
    fun printsComunidadeNaoVoltam() {
        val q = "Black Clover Season 2 oque o pessoal anda falando na comunidade?"
        assertEquals(false, ReiKiloClient.textoFinalValido(
            "Opa, pessoal! Não consigo pegar os comentários mais recentes agora, pelo que eu lembro a galera curte.", q))
        assertEquals(false, ReiKiloClient.textoFinalValido(
            ". So Black Clover should be bold. The question: teste. So we answer: teste.", q))
        assertEquals(false, ReiKiloClient.textoFinalValido(
            "A comunidade está movimentada hoje: o OriOnz fechou Toradora inteirinho, o Powamur está ajeit", q))
        assertEquals(true, ReiKiloClient.textoFinalValido(
            "O pessoal está comentando bastante a continuação e elogiando os episódios recentes. Dá uma olhada nos tópicos!", q))
    }
}
