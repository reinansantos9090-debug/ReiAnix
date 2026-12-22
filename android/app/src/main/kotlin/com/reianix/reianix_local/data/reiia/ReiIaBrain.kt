package com.reianix.reianix_local.data.reiia

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

// Fase 1: conversa e consultas locais + consulta externa SOMENTE LEITURA ao
// AniList (integração que o ReiAnix já tem), a pedido do Reinan em 2026-12-21.
// Só o termo ou o gênero pedido sai do aparelho; biblioteca, histórico e
// dados pessoais nunca saem. LLM online continua reprovado no portão de
// verificação (HTTP 400 ao vivo) — sem adapter, sem chave embutida.

data class ReiIaSession(
    val focusAnimeId: Long? = null,
    val focusTitle: String? = null,
    val pendingCandidates: List<AiAnimeCard> = emptyList(),
    val context: ReiConversationContext = ReiConversationContext(),
    /** Histórico da conversa (sem a pergunta atual): memória de conversa do
     * Rei para meta-perguntas, correções e resumo. Só neste aparelho. */
    val history: List<ReiIaMessage> = emptyList(),
)

/**
 * Cérebro local seletivo: normalização pt-BR informal, intenções do domínio
 * (biblioteca/conquistas/histórico/ajuda), contas/conversões/hora, contexto de
 * sessão e ambiguidade virando pergunta. Fora do padrão: admite e oferece
 * chips que funcionam — nunca chute. Número de biblioteca só de consulta.
 */
class ReiIaBrain(
    private val gateway: AiLibraryGateway,
    private val knowledge: ReiIaKnowledge,
) {
    /**
     * Entrada única: despacha e garante a regra do dono de nunca repetir a
     * mesma resposta em sequência (equipe nova 2026-12-22). Se o texto final
     * for idêntico ao da última fala do Rei, varia o fecho com um passo
     * concreto — fato pode repetir, a frase não.
     */
    suspend fun reply(
        rawQuestion: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply {
        val dispatched = replyDispatch(rawQuestion, personality, session, memories, memoryEnabled)
        // Invariante do retry (print 2026-12-22 15:38): se a resposta
        // manda repetir ("tenta de novo", pausa do AniList, offline), o
        // pedido ORIGINAL fica guardado completo para reexecutar — a
        // frase "tenta de novo" nunca vira título pesquisado. Sucesso ou
        // troca de assunto limpa a pendência.
        val first = applyPendingRequest(rawQuestion, dispatched, session)
        // Pensar mais tempo (ordem do Reinan 2026-12-22 15:43): resposta
        // incerta ou pergunta de volta NÃO sai direto — tenta outras
        // estratégias de verdade (título plausível, contexto, histórico,
        // gênero) enquanto o "Rei está pensando…" está na tela. Só se
        // nenhuma fechar é que pergunta, e aí com o pensar longo da UI.
        val result = if (ReiIaThinking.needsRethink(rawQuestion, first)) {
            rethink(rawQuestion, personality, session, memories, memoryEnabled, first)
                ?: first
        } else first
        val lastAssistant = session.history.lastOrNull { !it.fromUser }?.text?.trim()
        if (lastAssistant.isNullOrBlank() || result.text.trim() != lastAssistant) return result
        val turn = session.history.size
        val varied = when {
            result.cards.isNotEmpty() -> result.text + "\n" + listOf(
                "Quer que eu continue daí ou prefere outro caminho?",
                "Fala “mais” que eu separo outros sem repetir esses.",
                "Se quiser, vejo nota e reviews de algum deles.",
                "Posso trocar o gênero ou a fonte, é só falar.",
            )[turn % 4]
            result.text.trimEnd().endsWith("?") -> listOf(
                "Mesma coisa de agora há pouco, só pra confirmar: ",
                "Confirmando o que eu disse: ",
                "É isso mesmo que eu tinha falado: ",
            )[turn % 3] + result.text
            // Assunto de comunidade repetido: próximo passo útil do
            // próprio assunto, nunca pergunta genérica colada na lista
            // (print 2026-12-22 20:44: lista do fórum + "procure um
            // anime ou veja sua biblioteca?").
            result.context?.communityKind in setOf("forum", "episodio") ->
                result.text + "\n" + listOf(
                    "Quer que eu abra as discussões de um episódio específico, ou veja as reviews dele?",
                    "Fala “mais tópicos” que eu trago outros sem repetir esses, ou pede um episódio.",
                    "Se quiser, resumo um tópico e te digo se o pessoal tá gostando ou reclamando.",
                )[turn % 3]
            result.context?.communityKind == "review" ->
                result.text + "\n" + listOf(
                    "Fala “mais reviews” que eu trago outras sem repetir essas.",
                    "Quer que eu veja o fórum ou a nota dele agora?",
                )[turn % 2]
            result.context?.communityKind != null ->
                result.text + "\n" + listOf(
                    "Quer que eu siga daí: reviews, fórum ou nota dele?",
                    "Fala “mais” que eu continuo sem repetir.",
                )[turn % 2]
            else -> result.text + " " + listOf(
                "Se quiser, eu sigo daí: me fala um gênero ou um nome.",
                "Quer que eu procure um anime ou veja sua biblioteca?",
                "Me fala um nome ou gênero que eu já ajo.",
            )[turn % 3]
        }
        return result.copy(text = varied)
    }

    /**
     * Segunda passada de pensamento: reinterpreta o pedido por outras
     * estratégias, nesta ordem, no máximo 3 tentativas reais. Aceita a
     * primeira que fechar (direta/buscada/esclarecimento com opções);
     * nenhuma fechando, devolve null e a pergunta de volta original sai
     * (com pendingSlot, para a próxima fala curta agir). Nunca chama
     * [reply] — só [replyDispatch] — para não recursar; cancelamento
     * (botão parar) propaga, não é engolido.
     */
    private suspend fun rethink(
        rawQuestion: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
        first: ReiIaReply,
    ): ReiIaReply? {
        val q = normalizeInformal(rawQuestion.trim().take(1000))
        val ctx = session.context
        val kindWord = when {
            containsAny(q, "discussao", "discussoes", "forum", "forun", "comunidade") ->
                "discussões"
            containsAny(q, "review", "reviews", "resenha", "resenhas") -> "reviews"
            containsAny(q, "nota", "avaliacao", "score") -> "nota"
            containsAny(q, "feed", "atividades") -> "feed"
            else -> null
        }
        fun withKind(title: String): String =
            if (kindWord != null) "$kindWord de $title" else title

        // Ja respondeu direto (sim/nao primeiro): nao troca a resposta
        // por busca de titulo velho so porque ha slot armado.
        val firstNorm = normalizeInformal(first.text)
        if (Regex("""^(sim|nao|consigo|tem sim|tenho sim|posso|claro que sim)\b""")
                .containsMatchIn(firstNorm)
        ) return null
        val pronounContinuation = containsAny(
            q, "dele", "dela", "desse", "dessa", "esse ai", "esse anime",
            "e as", "e o", "e a", "continua", "mais",
        )
        val attempts = linkedSetOf<String>()
        // 1. Título plausível na própria frase, em qualquer posição
        //    ("The Seven Knights… como as discussões na comunidade?").
        (extractTitleResidual(q) ?: extractCommunityTitle(q, "geral"))
            ?.let { attempts += withKind(it) }
        // 2. Título do contexto/foco ("e as reviews dele?" sem título).
        (ctx.communityTitle ?: session.focusTitle ?: ctx.seedTitle)
            ?.takeIf { kindWord != null && pronounContinuation }
            ?.let { attempts += withKind(it) }
        // 3. Título da pergunta anterior do usuário (histórico).
        session.history.lastOrNull { it.fromUser }?.text
            ?.takeIf { pronounContinuation }
            ?.let { normalizeInformal(it) }
            ?.let { extractTitleResidual(it) ?: extractCommunityTitle(it, "geral") }
            ?.let { attempts += withKind(it) }
        // 4. Gênero solto vira recomendação de verdade.
        genreOf(q)?.let { attempts += "recomenda ${genrePt(it)}" }

        var tried = 0
        for (attempt in attempts) {
            if (tried >= 3) break
            if (normalizeInformal(attempt) == q) continue
            tried++
            val candidate = applyPendingRequest(
                attempt,
                replyDispatch(attempt, personality, session, memories, memoryEnabled),
                session,
            )
            val kind = ReiIaThinking.classify(attempt, candidate)
            val closed = kind in setOf(
                ReiReplyKind.DIRECT, ReiReplyKind.SEARCHED,
                ReiReplyKind.CLARIFY_REAL,
            )
            // Falha de rede na tentativa não é fechamento: não aceita
            // "tenta de novo" como se tivesse resolvido pensando.
            val networkFailure = containsAny(
                ReiIaThinking.normalize(candidate.text),
                "tenta de novo", "pediu uma pausa", "nao consegui pesquisar",
            )
            if (closed && !networkFailure &&
                candidate.context?.pendingSlot == null &&
                candidate.text.trim() != first.text.trim()
            ) {
                return candidate.copy(rethought = true)
            }
        }
        return null
    }

    private suspend fun replyDispatch(
        rawQuestion: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply {
        val q0 = normalizeInformal(rawQuestion.trim().take(1000))
        // Título entre aspas é fronteira explícita do usuário: prioridade
        // máxima na comunidade. Tokens com maiúscula no meio da frase são
        // provável título e ficam protegidos da correção de intenção.
        // Aspas duplas/curvas primeiro; simples só com fronteira de
        // não-letra — apóstrofo de "JoJo's" não fecha o título em "JoJo".
        val quotedTitle = Regex("\"([^\"]{2,120})\"|“([^”]{2,120})”")
            .find(rawQuestion)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
            ?: Regex("""(?<![A-Za-zÀ-ÿ])'([^']{2,120})'(?![A-Za-zÀ-ÿ])""")
                .find(rawQuestion)?.groupValues?.get(1)
        // Maiúscula não protege typo de intenção ("Qual a Notta"); frase
        // toda em caps não tem título pra proteger, só aspas protegem.
        val allCaps = rawQuestion.none { it.isLowerCase() }
        val protectedTokens = (if (allCaps) emptySet() else
            rawQuestion.split(Regex("\\s+")).drop(1)
                .filter { tok -> tok.any { it.isUpperCase() } }
                .map { normalizeInformal(it) }.filter { it.isNotBlank() }
                .filter { ReiIaFuzzy.intentTypoOf(it) == null }.toSet()) +
            (quotedTitle?.let { normalizeInformal(it).split(" ") } ?: emptyList())
        // Inteligência máxima: título solto não passa pela correção de
        // intenção (protege o título); o resto ganha typo de intenção
        // corrigido ("notta", "forun", "anilis") para os gatilhos atuais.
        val bareTerm = ReiIaFuzzy.bareTitleTerm(q0)
        val q = if (bareTerm != null) q0
            else ReiIaFuzzy.correctIntentTokens(q0, protectedTokens).corrected
        val ctx = session.context
        if (ReiIaStore.looksSensitive(rawQuestion)) {
            return replyInternal(rawQuestion, personality, session, memories, memoryEnabled, q)
        }
        // Retry no topo: "tenta de novo" reexecuta o pedido pendente
        // ANTES de slot, título solto e comunidade — era o título solto
        // que sequestrava a frase e pesquisava "tenta de novo" no
        // AniList (print 2026-12-22 15:38).
        retryReply(q, personality, session, memories, memoryEnabled)?.let { return it }
        // Comando curto de continuação ("popular", "curtinho", "bora")
        // age no assunto, nunca vira busca de anime com esse nome.
        shortCommandReply(q, personality, session, memories, memoryEnabled)?.let { return it }
        // Estado pelo contexto: "já salvou?", "já fez isso?", confirmação ou
        // recusa por texto de proposta pendente. Responde o estado real da
        // conversa — nunca devolve pergunta de esclarecimento genérica.
        contextStateReply(q, session, memories, memoryEnabled)?.let { return it }
        // Correção de palavra: "foi no lugar de remover é recomendar" —
        // reinterpreta a pergunta anterior trocando a palavra e responde ELA.
        wordSwapCorrection(q, session)?.let { corrected ->
            val inner = reply(corrected, personality, session, memories, memoryEnabled)
            return if (inner.text.startsWith("Ah,")) inner
            else inner.copy(text = "Ah, entendi! " + inner.text)
        }
        // Meta-perguntas sobre a conversa: lembrar o que foi perguntado/dito,
        // repetir e resumir — nunca genérico.
        metaMemoryReply(q, session)?.let { return it }
        // Correção: separa a bronca do pedido/pergunta real e reprocessa o
        // resto com desculpa — nunca repete a resposta errada.
        correctionRest(q, session)?.let { rest ->
            if (rest.isBlank()) {
                if (ctx.intent == "recommend") {
                    val redo = synthesizeRecommend(
                        personality, session, memories, memoryEnabled,
                        quantity = ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                        genre = ctx.genre, source = ctx.source, seedTitle = ctx.seedTitle,
                        shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                        trending = ctx.trending, excludeShown = true,
                    )
                    return redo.copy(text = "Foi mal! " + redo.text)
                }
                return ReiIaReply(
                    "Foi mal, entendi errado. Me manda de novo do seu jeito que eu respondo direto.",
                    chips = defaultChips(),
                )
            }
            val inner = reply(rest, personality, session, memories, memoryEnabled)
            val prefix = "Ah, entendi! "
            // Repetição da pergunta ("perguntei se…", "responde minha
            // pergunta"): resposta limpa pela origem, sem whitelist nem
            // recap (teste Reinan 2026-12-22).
            val directYesNo = containsAny(
                q, "perguntei se", "responde minha", "responde o que",
                "nao respondeu", "foi isso que perguntei", "eu fiz uma pergunta",
            ) || inner.text.startsWith("Consigo sim") || inner.text.startsWith("Não") ||
                inner.text.startsWith("Precisa sim") || inner.text.startsWith("Tenho sim")
            return if (directYesNo || inner.text.startsWith("Foi mal") ||
                inner.text.startsWith("Ah, entendi")
            ) inner else inner.copy(text = prefix + inner.text)
        }
        // Identidade, negação social, ação fase 1, link grátis, sintoma de
        // ajuda e multi comunidade+recomendação vencem slot e título solto:
        // "seu nome é Rei IA ou só Rei?" nunca vira busca de anime.
        identityReply(q)?.let { return it }
        socialNegationReply(q)?.let { return it }
        earlyActionReply(q)?.let { return it }
        freeLinkReply(q)?.let { return it }
        helpSymptomReply(q)?.let { return it }
        multiCommunityRecommendReply(q, personality, session, memories, memoryEnabled, quotedTitle)
            ?.let { return it }
        // Pergunta pendente do Rei: a fala curta do usuário É a resposta
        // (slot filling). Print 2026-12-22: "me fala um anime" →
        // "dragon ball berus" tem que agir, nunca genérico.
        pendingSlotReply(q, personality, session, memories, memoryEnabled)?.let { return it }
        // Opinião/vale a pena e humor: entender e responder/agir direto.
        opinionReply(q, session)?.let { return it }
        moodReply(q, personality, session, memories, memoryEnabled)?.let { return it }
        socialReply(q, session)?.let { return it }
        factualReply(q, session)?.let { return it }
        // Título solto sem contexto: nome de anime sozinho é pedido de
        // busca (biblioteca → AniList/comunidade), mesmo com typo.
        if (bareTerm != null) return bareTitleReply(bareTerm, session)
        // Comunidade AniList: diferenciar nota/review/fórum/feed/discussão
        // de recomendação e busca, entendendo antes de responder.
        communityReply(q, session, quotedTitle)?.let { return it }
        // Preferência de quantidade na conversa / cancelamento.
        if (containsAny(q, "volta ao normal", "esquece isso de so", "esquece o limite", "tira o limite", "cancela a preferencia", "sem limite de") &&
            (ctx.preferredQuantity != null || "volta ao normal" in q || "esquece" in q)
        ) {
            return ReiIaReply(
                "Beleza, voltei ao normal: sem número pedido eu separo $REI_DEFAULT_CARDS por vez, " +
                    "e você pode pedir de 1 até $REI_MAX_CARDS quando quiser.",
                chips = defaultChips(),
                context = ctx.copy(preferredQuantity = null, pendingQuantity = null),
            )
        }
        val parsedQty = parseQuantity(q)
        if (containsAny(q, "daqui pra frente", "daqui para frente", "toda vez", "prefiro", "por vez") &&
            !containsAny(q, "recomenda", "manda agora", "mostra agora") &&
            parsedQty != null && containsAny(q, "so ", "apenas", "por vez", "daqui pra frente", "daqui para frente", "sempre", "prefiro", "opcoes", "animes")
        ) {
            val n = parsedQty.coerceIn(1, REI_MAX_CARDS)
            val clampNote = if (parsedQty > REI_MAX_CARDS) " $REI_MAX_CARDS é meu limite por vez, então combinamos $REI_MAX_CARDS, tá?" else ""
            return ReiIaReply(
                "Combinado! Daqui pra frente eu separo só $n ${if (n == 1) "opção" else "opções"} por vez nesta conversa.$clampNote " +
                    "Se quiser outro número num pedido é só falar, ou dizer “volta ao normal”.",
                chips = listOf("Recomenda um anime", "Recomenda um anime da minha biblioteca"),
                context = ctx.copy(preferredQuantity = n, lastQuantity = n, pendingQuantity = null),
            )
        }
        // Erro de digitação provável: "remover quantos animes no total?"
        // perto de "recomendar" — confirma com a resposta certa junto.
        if (containsAny(q, "remover", "removendo") &&
            containsAny(q, "quantos", "quanto", "total", "por vez") &&
            containsAny(q, "consegue", "pode", "voce")
        ) {
            return ReiIaReply(
                "Você quis dizer recomendar? Se for isso: eu consigo recomendar até $REI_MAX_CARDS " +
                    "animes por vez (normalmente separo $REI_DEFAULT_CARDS). " +
                    "Remover da biblioteca eu não faço por você, mas te mostro o caminho se precisar. " +
                    "Fala um gênero que eu já mando.",
                chips = listOf("Recomenda 5 romances no AniList", "Como removo um anime da biblioteca?"),
                context = ctx.copy(intent = "limit", pendingQuantity = null),
            )
        }
        // Pergunta sim/não de capacidade: sim/não direto primeiro, natural
        // estilo Nyx — nunca genérico nem recap (teste Reinan 2026-12-22:
        // "voce consegue me responder mesmo sem Internet?").
        capabilityReply(q, personality, session, memories, memoryEnabled)?.let { return it }
        // Pergunta meta/limite/capacidade: conversa, NÃO executa.
        if (isMetaQuestion(q)) return limitReply(q, ctx)
        // Pergunta específica sobre memória/autorização: responde ELA,
        // curto estilo Nyx — nunca o texto genérico de capacidades.
        if (containsAny(q, "memoria", "salva coisas", "salvar coisas", "guarda coisas", "guardar coisas") &&
            containsAny(q, "autorizacao", "permissao", "confirm", "verdade", "consegue", "pode", "salva", "guarda", "recurso")
        ) {
            return ReiIaReply(
                "É verdade! Eu consigo guardar um fato que você me contar, mas só com a sua " +
                    "autorização: eu peço sua confirmação antes, e você pode apagar quando quiser " +
                    "no menu ⋮, em Apagar Memória. Quer testar? É só falar “lembra que …”.",
                chips = listOf("O que você lembra de mim?"),
            )
        }
        if (containsAny(q, "consegue so isso", "so consegue isso")) {
            return ReiIaReply(
                "Eu faço bastante coisa por aqui! Posso buscar animes na sua biblioteca e no " +
                    "AniList, ver o que a comunidade fala dele e tirar dúvidas do ReiAnix. " +
                    "O que você quer explorar hoje?",
                chips = defaultChips(),
            )
        }
        if (containsAny(q, "com minha autorizacao", "com minha permissao") &&
            containsAny(q, "fazer coisa", "faz coisa", "consegue fazer", "alterar", "mudar", "favoritar", "salvar")
        ) {
            return ReiIaReply(
                "Isso eu não altero por você, nem com autorização — mas te mostro o caminho " +
                    "rapidinho. O que você queria fazer?",
                chips = defaultChips(),
            )
        }
        // Continuações com contexto.
        continuationReply(q, personality, session, memories, memoryEnabled)?.let { return it }
        return replyInternal(rawQuestion, personality, session, memories, memoryEnabled, q)
    }

    // ------------------------------------------------------------------
    // Retry de verdade (print 2026-12-22 15:38): o Rei mandou esperar e
    // falar "tenta de novo"; ao ouvir, pesquisou "tenta de novo" como
    // título. Causa: nenhum pedido pendente era guardado e o título
    // solto despachava antes da continuação. Correção estrutural:
    // (1) toda resposta que manda repetir grava o pedido original;
    // (2) a frase de retry é interceptada no topo e reexecuta ELE;
    // (3) conversa antiga sem pendência gravada recupera o pedido do
    // histórico; (4) sem pendência, sintetiza pelo contexto ou admite
    // curto — nunca pesquisa a frase como anime.
    // ------------------------------------------------------------------

    /** Marcadores de resposta que manda repetir: se o Rei disse isso, o
     * pedido original TEM que ficar pendente. */
    private fun asksRetry(text: String, hasCards: Boolean = false): Boolean {
        val t = text.lowercase()
        // Sucesso com cards cujo texto cita a frase (review/tópico) não
        // arma pendência; só sufixo de falha de verdade arma.
        if (hasCards && !containsAny(
                t, "pesquiso outra vez", "busco outra vez", "assim que liberar",
            )
        ) return false
        return containsAny(
            t, "tenta de novo", "pede de novo", "me pede de novo",
            "pediu uma pausa", "pesquiso outra vez", "busco outra vez",
            "assim que liberar", "do seu jeito de novo",
            "não consegui consultar sua biblioteca",
            "não vou afirmar nada de outro anime",
            "está desligado", "está desativado", "esta desligado",
            "esta desativado",
        ) || ("não vou inventar" in t && containsAny(
            t, "sem internet", "não respondeu direito", "pausa",
        ))
    }

    private fun applyPendingRequest(
        rawQuestion: String,
        result: ReiIaReply,
        session: ReiIaSession,
    ): ReiIaReply {
        val raw = rawQuestion.trim()
        if (raw.isBlank() || ReiIaStore.looksSensitive(raw)) {
            return if (session.context.pendingRequest == null) result
            else result.copy(
                context = (result.context ?: session.context)
                    .copy(pendingRequest = null),
            )
        }
        val isRetry = retryRemainder(normalizeInformal(raw)) != null
        return when {
            asksRetry(result.text, result.cards.isNotEmpty()) -> {
                // Retry que falhou de novo: a pendência continua sendo o
                // pedido original, nunca a frase "tenta de novo".
                val pending = if (isRetry) {
                    result.context?.pendingRequest
                        ?.takeUnless { retryRemainder(normalizeInformal(it)) != null }
                        ?: session.context.pendingRequest
                        ?: historyPendingRequest(session)
                        ?: syntheticRequest(session.context)
                } else raw.takeUnless {
                    Regex("""(?i)^(lembra|guarda|anota) que\b""").containsMatchIn(it)
                }
                result.copy(
                    context = (result.context ?: session.context)
                        .copy(pendingRequest = pending?.take(1000)),
                    chips = (listOf("Tenta de novo") + result.chips)
                        .distinct().take(6),
                )
            }
            // Retry cumprido limpa mesmo se a resposta veio sem
            // contexto (biblioteca): senão a tela preserva a pendência.
            isRetry -> result.copy(
                context = (result.context ?: session.context)
                    .copy(pendingRequest = null),
            )
            // Troca de assunto substantiva mata a pendência; turno
            // intermediário social/meta/estado ("beleza", "já salvou?")
            // não mata — o usuário ainda pode falar "tenta de novo".
            session.context.pendingRequest != null &&
                !isIntermediateTurn(raw, session) -> result.copy(
                context = (result.context ?: session.context)
                    .copy(pendingRequest = null),
            )
            else -> result
        }
    }

    /** Pedido pendente recuperado do histórico (conversa de antes desta
     * correção, sem pendência gravada): última falha que mandou
     * repetir + último pedido do usuário antes dela que não seja a
     * própria frase de retry. Janela curta para não ressuscitar
     * assunto velho depois que a conversa andou. */
    private fun historyPendingRequest(session: ReiIaSession): String? {
        val recent = session.history.takeLast(8)
        val failIdx = recent.indexOfLast { !it.fromUser && asksRetry(it.text) }
        if (failIdx < 0) return null
        // Ack social depois da falha não bloqueia; pedido substantivo
        // novo já respondido, sim (assunto andou).
        val after = recent.drop(failIdx + 1)
        if (after.any { it.fromUser && !isIntermediateTurn(it.text, session) } &&
            after.any { !it.fromUser }
        ) return null
        return recent.take(failIdx).asReversed()
            .firstOrNull {
                it.fromUser && it.text.isNotBlank() &&
                    retryRemainder(normalizeInformal(it.text)) == null &&
                    !ReiIaStore.looksSensitive(it.text)
            }?.text?.trim()?.take(300)
    }

    /**
     * A frase é um comando de repetição? Retorna o resto do pedido
     * ("" = retry puro, "naruto" = "tenta de novo naruto") ou null.
     * Tolera typo nos verbos ("temta de novo") e fillers ("por favor",
     * "ai", "agora"). Frase com conteúdo de verdade não é retry puro:
     * o resto volta para ser executado como pedido novo.
     */
    private fun retryRemainder(q: String): String? {
        var tokens = q.split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty() || tokens.size > 8) return null
        val fillers = setOf(
            "por", "favor", "porfavor", "ai", "agora", "vai", "faz", "me",
            "para", "pra", "mim", "entao", "please", "so", "voce", "pode",
            "quero", "queria", "consegue", "da", "que", "rei",
        )
        // Fillers nas pontas não mudam o comando.
        while (tokens.isNotEmpty() && tokens.first() in fillers) tokens = tokens.drop(1)
        while (tokens.isNotEmpty() && tokens.last() in fillers) tokens = tokens.dropLast(1)
        if (tokens.isEmpty()) return null
        fun fuzzy(token: String, word: String): Boolean =
            token == word || (token.length >= 4 &&
                ReiIaFuzzy.damerauLevenshtein(token, word, 1) <= 1)
        val first = tokens.first()
        // Verbos de repetição: tenta/repete (+ complemento opcional).
        if (fuzzy(first, "tenta") || fuzzy(first, "tentar") ||
            fuzzy(first, "repete") || fuzzy(first, "repetir") ||
            first in setOf(
                "pesquisa", "busca", "procura", "retry", "fala", "diz", "manda",
                "pesquisar", "buscar", "procurar", "try",
            )
        ) {
            var rest = tokens.drop(1)
            // Complemento do comando sai; o que sobrar é pedido novo.
            val complements = listOf(
                listOf("de", "novo"), listOf("d", "novo"), listOf("denovo"),
                listOf("novamente"), listOf("outra", "vez"),
                listOf("mais", "uma", "vez"), listOf("outra"),
                listOf("ai"), listOf("agora"),
            )
            for (c in complements) {
                // Complemento com typo ("de novu") também é comando.
                val matches = rest.size >= c.size && rest.take(c.size)
                    .zip(c).all { (tok, word) -> tok == word || fuzzy(tok, word) }
                if (matches) {
                    rest = rest.drop(c.size)
                    break
                }
            }
            while (rest.isNotEmpty() && rest.first() in fillers) rest = rest.drop(1)
            while (rest.isNotEmpty() && rest.last() in fillers) rest = rest.dropLast(1)
            // "tenta naruto" sem complemento de repetição é busca nova,
            // não retry: só é retry se houve complemento ou nada sobrou
            // depois de verbo de repetição puro (tenta/repete).
            val hadComplement = rest.size != tokens.size - 1
            if (!hadComplement && rest.isNotEmpty() &&
                first in setOf("pesquisa", "busca", "procura", "fala", "diz", "manda",
                    "pesquisar", "buscar", "procurar", "try")
            ) return null
            // "fala"/"diz"/"manda" sozinhos não são retry.
            if (!hadComplement && rest.isEmpty() &&
                first in setOf("fala", "diz", "manda", "pesquisa", "busca", "procura",
                    "pesquisar", "buscar", "procurar", "try")
            ) return null
            return rest.joinToString(" ")
        }
        // Prefixo sem verbo com resto: "de novo naruto", "again naruto".
        val prefixes = listOf(
            listOf("de", "novo"), listOf("denovo"), listOf("novamente"),
            listOf("outra", "vez"), listOf("again"), listOf("try", "again"),
        )
        for (pre in prefixes) {
            if (tokens.size > pre.size && tokens.take(pre.size) == pre) {
                return tokens.drop(pre.size).joinToString(" ")
            }
        }
        // Formas sem verbo: "de novo", "denovo", "novamente", "outra vez".
        val joined = tokens.joinToString(" ")
        if (joined in setOf(
                "de novo", "denovo", "novamente", "outra vez",
                "mais uma vez", "try again", "de novoo", "denovoo", "again",
            ) || fuzzy(joined, "denovo") || fuzzy(joined, "novamente")
        ) return ""
        return null
    }


    /** Pedido sintetizado do contexto (community/recommend) para a
     * pendência nunca guardar a própria frase "tenta de novo". */
    private fun syntheticRequest(ctx: ReiConversationContext): String? = when (ctx.intent) {
        "community" -> {
            val title = ctx.communityTitle
            when {
                ctx.communityGeneral || title.isNullOrBlank() -> when (ctx.communityKind) {
                    "forum", "comentarios" -> "quais os topicos mais movimentados do anilist hoje"
                    else -> "o que ta rolando na comunidade do anilist"
                }
                ctx.communityKind == "review" -> "reviews de $title"
                ctx.communityKind == "forum" -> "o que estao falando no forum de $title"
                ctx.communityKind == "episodio" ->
                    "discussao do episodio ${ctx.communityEpisode ?: 1} de $title"
                ctx.communityKind == "feed" -> "feed de $title no anilist"
                else -> "qual a nota de $title no anilist"
            }
        }
        "recommend" -> buildString {
            append("recomenda ")
            append(ctx.lastQuantity ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS)
            append(" animes")
            ctx.seedTitle?.let { append(" parecido com ").append(it) }
            ctx.genre?.let { append(" de ").append(genrePt(it)) }
            if (ctx.trending) append(" em alta")
            if (ctx.shortOnly) append(" curtinhos")
            append(if (ctx.source == "library") " da minha biblioteca" else " no anilist")
        }
        else -> null
    }

    /** Turno intermediário social/meta/estado não mata a pendência. */
    private fun isIntermediateTurn(raw: String, session: ReiIaSession): Boolean {
        val q = normalizeInformal(raw)
        if (q in setOf(
                "oi", "ola", "beleza", "ok", "entendi", "obrigado", "obrigada",
                "valeu", "espera", "esperai", "ta bom", "aham", "sim", "nao",
                "kkk", "boa", "perfeito", "show",
            )
        ) return true
        return containsAny(
            q, "ja salvou", "ja fez isso", "o que eu perguntei",
            "o que voce falou", "repete o que", "que horas", "bom dia",
            "boa tarde", "boa noite",
        )
    }

    private suspend fun retryReply(
        q: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply? {
        val remainder = retryRemainder(q) ?: return null
        // "repete o que você falou" é meta de conversa, não retry.
        if (containsAny(remainder, "o que voce", "que voce falou", "que voce disse",
                "sua resposta", "isso ai")) return null
        val ctx = session.context
        // "repete" sozinho sem pendência é meta (repetir o que ele
        // disse): deixa o despachante de memória responder.
        val pending = ctx.pendingRequest ?: historyPendingRequest(session)
        if (remainder.isBlank() && pending == null &&
            q.split(" ").filter { it.isNotBlank() }.firstOrNull() in
            setOf("repete", "repetir", "fala", "diz")
        ) return null
        val cleared = session.copy(context = ctx.copy(pendingRequest = null))
        // "tenta de novo naruto": o resto é o pedido novo, executa ele.
        // Mas resto modificador ("sem spoiler", "em portugues", "so 2
        // reviews") não é pedido sozinho: funde com a pendência.
        if (remainder.isNotBlank()) {
            val remTokens = remainder.split(" ").filter { it.isNotBlank() }
            val qtyType = setOf(
                "um", "uma", "dois", "duas", "tres", "quatro", "cinco", "seis",
                "sete", "oito", "review", "reviews", "nota", "forum", "feed",
                "comentarios", "discussao", "discussoes", "episodio", "episodios",
                "anime", "animes", "opcao", "opcoes",
            )
            val isModifier = (remTokens.firstOrNull() ?: "") in setOf(
                "sem", "com", "em", "so", "apenas", "somente",
            ) || (remTokens.isNotEmpty() && remTokens.all { tok ->
                tok in qtyType || tok.all { c -> c.isDigit() }
            })
            val base = pending ?: syntheticRequest(ctx)
            return if (isModifier && base != null) {
                reply("$base $remainder", personality, cleared, memories, memoryEnabled)
            } else {
                reply(remainder, personality, cleared, memories, memoryEnabled)
            }
        }
        // Retry puro: reexecuta o pedido original completo.
        if (pending != null) {
            return reply(pending, personality, cleared, memories, memoryEnabled)
        }
        // Sem pendência gravada: sintetiza pelo contexto da conversa.
        when (ctx.intent) {
            "community" -> {
                val title = ctx.communityTitle
                val synthetic = when {
                    ctx.communityGeneral || title.isNullOrBlank() -> when (ctx.communityKind) {
                        "forum", "comentarios" -> "quais os topicos mais movimentados do anilist hoje"
                        else -> "o que ta rolando na comunidade do anilist"
                    }
                    ctx.communityKind == "review" -> "reviews de $title"
                    ctx.communityKind == "forum" -> "o que estao falando no forum de $title"
                    ctx.communityKind == "episodio" ->
                        "discussao do episodio ${ctx.communityEpisode ?: 1} de $title"
                    ctx.communityKind == "feed" -> "feed de $title no anilist"
                    else -> "qual a nota de $title no anilist"
                }
                return reply(synthetic, personality, cleared, memories, memoryEnabled)
            }
            "recommend" -> return synthesizeRecommend(
                personality, cleared, memories, memoryEnabled,
                quantity = ctx.lastQuantity ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
                genre = ctx.genre, source = ctx.source ?: "anilist",
                seedTitle = ctx.seedTitle, shortOnly = ctx.shortOnly,
                longOnly = ctx.longOnly, trending = ctx.trending,
                excludeShown = false,
            )
        }
        // Nada pendente: admite curto e específico, nunca pesquisa a
        // frase como título nem devolve genérico de categorias.
        return ReiIaReply(
            "Não tenho nenhum pedido pendente pra repetir agora. Me fala o que " +
                "você quer — um anime, a nota, reviews — que eu já faço.",
            chips = listOf("Recomenda um anime no AniList", "Qual a nota de One Piece?"),
            context = ctx.copy(pendingRequest = null),
        )
    }


    /** Comando curto ("popular", "em alta", "curtinho", "engraçado",
     * "parecidos", "de fora", "vai ai", "bora"): continua o assunto da
     * recomendação ajustando o critério — nunca busca título com esse
     * nome (QA adversarial 2026-12-22). Sem contexto, age com padrão
     * razoável em vez de perguntar de volta. */
    private suspend fun shortCommandReply(
        q: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply? {
        val ctx = session.context
        val inRecommend = ctx.intent == "recommend"
        val command = when (q) {
            "popular", "em alta", "bem avaliado", "bem avaliados", "trending" -> "trending"
            "curtinho", "curtinha", "curtinhos", "bem curtinho" -> "short"
            "engracado", "engracada", "engracados", "pra rir", "para rir" -> "comedy"
            "parecidos", "parecidas", "mais parecidos" -> "similar"
            "de fora", "fora da biblioteca" -> "outside"
            "vai ai", "bora", "vai", "continua ai", "segue ai" -> "continue"
            else -> return null
        }
        // "vai" sozinho sem assunto é conversa, não comando.
        if (command == "continue" && !inRecommend && ctx.intent != "community") return null
        if (command == "continue" && ctx.intent == "community") {
            return reply(
                "mais", personality, session, memories, memoryEnabled,
            )
        }
        return synthesizeRecommend(
            personality, session, memories, memoryEnabled,
            quantity = ctx.lastQuantity ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
            genre = if (command == "comedy") "Comedy" else ctx.genre,
            source = if (command == "outside") "anilist"
                else ctx.source ?: "anilist",
            seedTitle = if (command == "comedy") null else ctx.seedTitle,
            shortOnly = ctx.shortOnly || command == "short",
            longOnly = ctx.longOnly,
            trending = ctx.trending || command == "trending",
            excludeShown = inRecommend,
        )
    }

    /**
     * "Pensar certinho" pelo contexto: pergunta de estado ("já salvou?",
     * "já fez isso?") e confirmação/recusa por texto são respondidas com o
     * estado real da conversa. Nunca "é isso ou outra coisa?".
     */
    private fun contextStateReply(
        q: String,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply? {
        val assistantHistory = session.history.filter { !it.fromUser }
        val lastAssistant = assistantHistory.lastOrNull()
        // Proposta pendente sobrevive a turno intermediário ("já salvou?"
        // → "pode guardar" ainda salva): busca nas últimas mensagens.
        val pendingFact = session.history.takeLast(8)
            .lastOrNull { !it.fromUser && it.memoryProposal != null }?.memoryProposal
        // Fato da última proposta já resolvida (botão apertado limpa a
        // proposta; o texto da mensagem continua no histórico).
        val resolvedFact = assistantHistory.takeLast(6).asReversed().firstNotNullOfOrNull { msg ->
            Regex("""Posso guardar isso na minha memória neste aparelho: “(.+)”\. Confirma\?""")
                .find(msg.text)?.groupValues?.get(1)
        }
        val tokens = q.split(" ").filter { it.isNotBlank() }
        // Vocativo não muda o comando: "guarda sim, Rei" = "guarda sim".
        val qv = tokens.filter { it != "rei" }.joinToString(" ")

        // Confirmação/recusa por texto, só com proposta pendente na mesa.
        if (pendingFact != null && tokens.size <= 6) {
            if (qv in setOf(
                    "sim", "pode", "pode guardar", "guarda", "guardar", "guarda sim",
                    "confirma", "confirmo", "confirmado", "salva", "pode salvar",
                    "isso", "isso ai", "ok", "beleza", "ta bom", "quero", "pode sim",
                    "aham", "sim pode", "guarda ai", "salva ai", "isso mesmo",
                    "pode guardar sim por favor", "sim pode guardar",
                    "guarda por favor", "pode sim guarda",
                    "pode guardar sim", "claro", "com certeza", "guarda isso",
                )
            ) {
                return if (!memoryEnabled) ReiIaReply(
                    "Não consegui guardar agora. Me pede de novo, tá?",
                    chips = defaultChips(),
                    memoryDismiss = pendingFact,
                ) else ReiIaReply(
                    "Pronto, salvei! Vou lembrar: “$pendingFact”.",
                    chips = listOf("O que você lembra de mim?"),
                    memorySave = pendingFact,
                )
            }
            if (qv in setOf(
                    "nao", "nao guarda", "nao guardar", "nao salva", "deixa",
                    "cancela", "esquece isso", "melhor nao", "nao quero",
                    "nao quero guardar", "deixa para la", "nao precisa",
                )
            ) {
                return ReiIaReply(
                    "Beleza, não guardei nada.",
                    chips = defaultChips(),
                    memoryDismiss = pendingFact,
                )
            }
        }

        // "esquece isso" sem proposta pendente: esquece o fato recém-salvo
        // (última proposta resolvida, se estiver na memória); sem proposta
        // no histórico, o fato salvo mais recente. Proposta recusada não
        // apaga fato antigo. Nunca cai no genérico de título/gênero.
        if (pendingFact == null && qv in setOf(
                "esquece isso", "esquece aquilo", "apaga isso", "apaga aquilo",
                "tira isso", "remove isso", "esquece isso da memoria",
                "apaga isso da memoria", "tira isso da memoria",
            )
        ) {
            val targetFact = if (resolvedFact != null) {
                resolvedFact.takeIf { it in memories }
            } else {
                memories.lastOrNull()
            }
            return if (targetFact != null) ReiIaReply(
                "Esqueci: “$targetFact”. O resto continua guardado.",
                chips = listOf("O que você lembra de mim?"),
                memoryForget = targetFact,
            ) else ReiIaReply(
                "Isso eu não tinha guardado, então não apaguei nada.",
                chips = defaultChips(),
            )
        }

        // "o que guardou de mim?" é listagem, não estado; "já terminou de
        // assistir?" é progresso — nenhum dos dois entra aqui.
        val asksSaved = tokens.size <= 6 && "o que" !in q && !q.startsWith("que ") && (
            Regex("""\b(ja )?(salvou|guardou|anotou|confirmou)\b""").containsMatchIn(q) ||
                containsAny(
                    q, "ta salvo", "esta salvo", "ficou salvo", "ta guardado",
                    "esta guardado", "ficou guardado", "salvou mesmo", "guardou mesmo",
                    "foi salvo", "foi guardado", "salvou ai", "guardou ai",
                )
            )
        val asksDone = tokens.size <= 5 &&
            !containsAny(q, "assistir", "episodio", "temporada", "anime") && containsAny(
            q, "ja fez isso", "ja fez aquilo", "fez isso", "ja fez", "ja conseguiu",
            "ja terminou", "terminou", "ja resolveu", "resolveu",
        )
        if (!asksSaved && !asksDone) return null

        // Proposta pendente: ainda não salvou, esperando a confirmação.
        if (pendingFact != null) {
            return ReiIaReply(
                "Ainda não salvei. Tá esperando você apertar Guardar aqui em cima — " +
                    "ou falar “pode guardar” que eu salvo: “$pendingFact”.",
                chips = listOf("O que você lembra de mim?"),
            )
        }
        // Proposta resolvida: salvo só se o fato está na memória de verdade.
        if (resolvedFact != null) {
            return if (resolvedFact in memories) ReiIaReply(
                "Salvei sim! Guardei: “$resolvedFact”.",
                chips = listOf("O que você lembra de mim?"),
            ) else ReiIaReply(
                "Não salvei não. Se quiser guardar, fala “lembra que …” de novo " +
                    "que eu peço sua confirmação.",
                chips = defaultChips(),
            )
        }
        if (asksSaved) {
            return if (memories.isNotEmpty()) ReiIaReply(
                "Salvei sim! Tenho ${memories.size} ${if (memories.size == 1) "fato guardado" else "fatos guardados"} " +
                    "de você. Quer que eu te mostre?",
                chips = listOf("O que você lembra de mim?"),
            ) else ReiIaReply(
                "Ainda não salvei nada de você. Se quiser, fala “lembra que …” " +
                    "que eu peço sua confirmação antes de guardar.",
                chips = defaultChips(),
            )
        }
        // "Já fez isso?" genérico: responde pelo último assunto da conversa.
        if (lastAssistant != null && lastAssistant.cards.isNotEmpty()) {
            return ReiIaReply(
                "Já separei sim — são os cards aqui em cima. Quer mais opções ou outro gênero?",
                chips = listOf("Recomenda um anime", "Recomenda um anime da minha biblioteca"),
            )
        }
        val lastTopic = userQuestions(session).lastOrNull()?.let { summarizeQuestion(it) }
        return ReiIaReply(
            if (lastTopic != null)
                "Ainda não separei nada. Quer que eu separe agora?"
            else
                "Ainda não fiz nada nesta conversa. Me pede uma recomendação ou algo da sua biblioteca que eu faço.",
            chips = defaultChips(),
        )
    }

    /**
     * Pergunta sim/não de capacidade ("consegue responder sem internet?",
     * "você tem voz?", "consegue baixar?"): responde a pergunta feita,
     * sim/não direto primeiro e curto, estilo Nyx. Pedido de verdade com
     * objeto concreto executa (cards/busca), não só diz sim.
     */
    /**
     * Comunidade AniList (2026-12-22): entender o pedido antes de responder.
     * Nota/review/fórum/feed/discussão de episódio são intenções próprias,
     * diferentes de recomendação e de busca comum — por isso este
     * despachante roda antes de capacidade, limite e continuações, que
     * roubariam a frase. Só leitura, sem conta: postar/comentar/dar nota
     * é recusado curto. Sem genérico: título ausente usa o contexto, e
     * pergunta de volta só específica, quando falta o essencial.
     */
    /** pt/en pela pergunta; frase curta ambígua herda o idioma da conversa. */
    private fun detectUserLanguage(q: String, ctx: ReiConversationContext): String {
        val en = containsAny(
            q, "what do people", "what are people", "show me", "tell me",
            "reviews of", "in english", "english please", "translate",
            "what is the score", "forum posts", "discussions about",
            "recommend me", "more reviews", "more topics", "what about",
        ) || Regex("""^(what|show|tell|give me|and the|more)\b""").containsMatchIn(q)
        val pt = containsAny(
            q, "qual", "quais", "me fala", "mostra", "o que", "falam de",
            "discussoes", "topicos", "em portugues", "traduz", "mais reviews",
            "mais topicos", "e as reviews", "e no forum", "reviews de", "nota de",
            "forum de", "reviews do", "reviews da",
        )
        return when {
            containsAny(q, "in english", "em ingles", "traduz pra ingles", "english please") -> "en"
            containsAny(q, "em portugues", "traduz pra portugues", "in portuguese", "em pt", "pra pt", "para pt") -> "pt"
            en && !pt -> "en"
            pt -> "pt"
            else -> ctx.language ?: "pt"
        }
    }

    /** Unico predicado sem-spoiler (pt/en/typo), usado em todos os tipos. */
    private fun querSemSpoiler(q: String): Boolean {
        if (containsAny(
                q, "pode com spoiler", "com spoiler mesmo",
                "pode mostrar com spoiler", "mostra com spoiler", "com spoiler pode",
            )
        ) return false
        return containsAny(
            q, "sem spoiler", "sem spoilers", "sem spoiller",
            "nao quero spoiler", "nada de spoiler", "esconde spoiler",
            "no spoilers", "no spoiler", "spoiler free",
        ) || Regex(
            """\b(nao quero|nao|nunca|sem|nada de|evita|esconde|no)\b( [a-z]+){0,2} (spoiler|spoilers|spoiller|spoler|spolier)\b""",
        ).containsMatchIn(q)
    }

    /** Parser unico de episodio: digito, extenso simples/composto e ordinal. */
    private fun parseEpisodeNumber(q: String): Int? {
        val units = mapOf(
            "um" to 1, "dois" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5,
            "seis" to 6, "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10,
            "onze" to 11, "doze" to 12, "treze" to 13, "quatorze" to 14,
            "quinze" to 15, "dezesseis" to 16, "dezessete" to 17,
            "dezoito" to 18, "dezenove" to 19,
        )
        val tens = mapOf(
            "vinte" to 20, "trinta" to 30, "quarenta" to 40, "cinquenta" to 50,
            "sessenta" to 60, "setenta" to 70, "oitenta" to 80, "noventa" to 90,
            "cem" to 100, "cento" to 100,
        )
        val ordinals = mapOf(
            "primeiro" to 1, "segundo" to 2, "terceiro" to 3, "quarto" to 4,
            "quinto" to 5, "sexto" to 6, "setimo" to 7, "oitavo" to 8,
            "nono" to 9, "decimo" to 10, "vigesimo" to 20, "trigesimo" to 30,
            "quadragesimo" to 40, "quinquagesimo" to 50, "sexagesimo" to 60,
            "setuagesimo" to 70, "octogesimo" to 80, "nonagesimo" to 90,
            "centesimo" to 100,
        )
        val toks = q.split(" ").filter { it.isNotBlank() }
        fun cardinalAt(i: Int): Pair<Int, Int>? {
            val t = toks.getOrNull(i) ?: return null
            t.toIntOrNull()?.let { return it to 1 }
            tens[t]?.let { base ->
                if (toks.getOrNull(i + 1) == "e") {
                    val rest = cardinalAt(i + 2)
                    if (rest != null && rest.first < base) {
                        return (base + rest.first) to (2 + rest.second)
                    }
                }
                return base to 1
            }
            units[t]?.let { return it to 1 }
            ordinals[t]?.let { base ->
                val next = toks.getOrNull(i + 1)?.let { ordinals[it] }
                if (next != null && next < 10 && base >= 10) return (base + next) to 2
                return base to 1
            }
            return null
        }
        for ((i, tok) in toks.withIndex()) {
            if (tok == "episodio" || tok == "ep") {
                var j = i + 1
                if (toks.getOrNull(j) == "numero") j++
                cardinalAt(j)?.let { return it.first }
                val prev2 = toks.getOrNull(i - 2)?.let { ordinals[it] }
                val prev1 = toks.getOrNull(i - 1)?.let { ordinals[it] }
                if (prev1 != null) {
                    return if (prev2 != null && prev2 >= 10 && prev1 < 10) {
                        prev2 + prev1
                    } else prev1
                }
            }
        }
        return null
    }

    /** Remove "episodio sete/vinte e tres/terceiro episodio" de um titulo. */
    private fun stripEpisodePhrase(raw: String): String {
        val numberWords = setOf(
            "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito",
            "nove", "dez", "onze", "doze", "treze", "quatorze", "quinze",
            "dezesseis", "dezessete", "dezoito", "dezenove", "vinte", "trinta",
            "quarenta", "cinquenta", "sessenta", "setenta", "oitenta",
            "noventa", "cem", "cento", "primeiro", "segundo", "terceiro",
            "quarto", "quinto", "sexto", "setimo", "oitavo", "nono", "decimo",
            "vigesimo", "trigesimo", "quadragesimo", "quinquagesimo",
            "sexagesimo", "setuagesimo", "octogesimo", "nonagesimo",
            "centesimo",
        )
        val toks = raw.split(" ").filter { it.isNotBlank() }.toMutableList()
        var i = 0
        while (i < toks.size) {
            if (toks[i] == "episodio" || toks[i] == "ep") {
                var start = i
                if (i >= 1 && toks[i - 1] in numberWords) start = i - 1
                if (start >= 1 && toks[start - 1] in numberWords) start--
                var end = i + 1
                if (toks.getOrNull(end) == "numero") end++
                while (end < toks.size &&
                    (toks[end].all { it.isDigit() } || toks[end] in numberWords ||
                        (toks[end] == "e" && toks.getOrNull(end + 1) in numberWords))
                ) end++
                toks.subList(start, end).clear()
                i = start
            } else i++
        }
        return toks.joinToString(" ").trim()
            .removePrefix("de ").removePrefix("do ").removePrefix("da ")
            .removePrefix("dos ").removePrefix("das ").trim()
    }

    private suspend fun communityReply(
        q: String,
        session: ReiIaSession,
        quotedTitle: String? = null,
    ): ReiIaReply? {
        // Idioma do usuário manda na resposta da comunidade: perguntou em
        // português, reviews/tópicos traduzidos pra português; em inglês,
        // em inglês (ordem Reinan 2026-12-22 16:39). Guardado no contexto
        // para "mais"/continuações acompanharem.
        var ctx = session.context.copy(language = detectUserLanguage(q, session.context))
        // Escrita na comunidade: nunca executa, nunca finge. Sujeito importa:
        // "posso comentar?" é ele; "comenta lá pra mim" sou eu.
        // Proibicao de escrever ("nao posta nada, so mostra as reviews") e
        // ordem de LEITURA: remove a clausula proibida antes de detectar
        // escrita; imperativo afirmativo depois dela continua recusado.
        val writeQ = q.replace(
            Regex(
                """\b(nao|nunca|nem|sem)( [a-z]+){0,2} (posta|poste|postar|comenta|comente|comentar|publica|publique|publicar|curte|curtir|segue|seguir|marca|marcar|responde|responder|da nota|dar nota)\b( nada| isso| ai)?""",
            ),
            " ",
        )
        val writeVerb = containsAny(
            writeQ, "postar", "posta ", "comentar", "comenta ", "responder no forum",
            "responde o cara", "responde ele", "responde la", "curtir", "curte ",
            "seguir esse", "segue esse", "seguir o usuario", "segue ele",
            "dar nota", "da nota", "publicar", "publica ", "escreve uma review",
            "marca ", "marcar como assistido", "favoritar no anilist",
            "favorita no anilist",
        ) && !containsAny(writeQ, "quantas pessoas", "o pessoal deu", "nota mais alta")
        val writeObject = containsAny(
            writeQ, "anilist", "forum", "forun", "comunidade", "review", "topico",
            "usuario", "pra mim", "para mim", "como assistido", "o cara", "ele falando",
        ) || Regex("""^(posta|comenta|curte|segue|marca|publica|responde)\b""").containsMatchIn(writeQ.trim())
        if (writeVerb && writeObject) {
            return if (containsAny(q, "posso ", "eu consigo", "eu posso", "da para eu")) {
                ReiIaReply(
                    "Pode sim, direto no AniList com a sua conta. Eu aqui só leio a comunidade " +
                        "e te resumo — não posto, comento nem dou nota por você.",
                    chips = listOf("Qual a nota dele?", "E as reviews?"),
                )
            } else {
                ReiIaReply(
                    "Isso eu não faço: eu só pesquiso e leio a comunidade do AniList pra você, " +
                        "sem conta. Postar, comentar ou dar nota é direto lá no AniList.",
                    chips = listOf("E as reviews?", "E no fórum?"),
                )
            }
        }
        if (containsAny(q, "me avisa quando", "avisa quando sair", "me alerta quando") &&
            containsAny(q, "review", "discussao", "forum", "episodio", "comunidade")
        ) {
            return ReiIaReply(
                "Avisar eu não consigo, não fico monitorando o AniList. Mas posso ver agora " +
                    "o que já tem — me fala o anime.",
                chips = defaultChips(),
            )
        }
        // "Minha nota" é detalhe local, não comunidade.
        if (containsAny(q, "minha nota", "nota que eu dei", "nota que dei", "eu avaliei")) return null
        // Recomendação continua recomendação, mesmo citando nota/review.
        // Mas negação vence a palavra: "não pra recomendar outro" não
        // expulsa a frase da comunidade.
        val qSemNegRec = q.replace(Regex("""\b(nao|nunca|sem|nem)( (para|pra|quero|queria|precisa|preciso|vai|me|que|voce|de|so|agora|mais|e|era|foi))* (recomenda\w*|recomendacao|recomendacoes|indica\w*|sugere\w*)\b"""), " ")
        if (containsAny(qSemNegRec, "recomenda", "recomendacao", "indica", "sugere", "parecido com")) return null
        // Pedido genérico de anime para assistir é recomendação, mesmo
        // citando nota/review/bem avaliado (sem título concreto).
        if (containsAny(
                q, "quero um anime", "me mostra animes", "mostra animes",
                "o que assistir", "anime para assistir", "animes com nota boa",
                "anime bem avaliado",
            ) && extractCommunityTitle(q, "nota") == null
        ) return null

        val episode = parseEpisodeNumber(q)
        val hasReview = containsAny(
            q, "review", "revil", "resenha", "criticas de", "critica do pessoal",
            "o que dizem nas", "opiniao escrita", "opiniao do pessoal", "bem falado",
            "bem falada",
        )
        val hasForumEn = containsAny(
            q, "discussions about", "discussion about", "what do people say",
            "people say about", "forum about", "threads about",
        )
        val hasForum = hasForumEn || containsAny(
            q, "forum", "forun", "discussao", "discussoes", "topico", "comentarios", "comentario",
            "o que falam", "o que falaram", "o que estao falando", "o que o pessoal fala",
            "o que a comunidade acha", "o que a comunidade fala", "o que a comunidade diz",
            "reclamando de que", "falou do final",
            // Sentimento do tópico é fórum/comentários, mesmo sem a
            // palavra fórum: "o pessoal ta gostando ou reclamando?"
            "gostando ou reclamando", "ta gostando", "esta gostando",
            "estao gostando", "tao gostando", "pessoal gostou",
            "galera gostou", "tao reclamando", "esta reclamando",
            "estao reclamando", "resume esse topico", "resume o topico",
        )
        val hasFeed = containsAny(
            q, "feed", "atividades", "atividade recente", "o que ta rolando na comunidade",
            "o que esta rolando na comunidade", "rolando na comunidade",
            "acontecendo hoje", "ta acontecendo", "esta acontecendo",
            "acontecendo na comunidade", "acontecendo no anilist",
            "novidades da comunidade", "novidades do anilist",
        )
        val hasNota = containsAny(
            q, "nota", "avaliacao", "avaliacoes", "avaliado", "avaliaram", "score", "estrelas", "estrela",
            "pontuacao", "classificacao",
            "popularidade", "quantas pessoas assistiram", "quantas pessoas favoritaram",
            "distribuicao", "distribuido", "bem avaliado",
        ) || (containsAny(q, "vale a pena") &&
            containsAny(q, "pessoal", "comunidade", "review", "nota", "falam", "anilist"))
        val hasHype = containsAny(
            q, "hypando", "hype", "modinha", "bombando", "o povo",
            "falando bem", "falando mal", "vale o hype", "galera fala",
        )
        val hasGeral = hasHype || containsAny(
            q, "comunidade", "o que o pessoal acha", "o que acham de", "o que acham do",
            "o que acham da", "o que acha de", "o que acha do", "o que acha da",
        )
        val wantsComments = (containsAny(
            q, "comentarios", "comentario", "resume esse topico", "resume o topico",
            "resumo desse topico", "resumo do topico", "resumir esse topico",
            "gostando ou reclamando", "ta gostando", "esta gostando",
            "estao gostando", "tao gostando", "pessoal gostou",
            "galera gostou", "tao reclamando", "esta reclamando",
            "estao reclamando",
        ) || (containsAny(q, "resume", "resumo", "resumir") &&
            containsAny(q, "topico", "topicos"))) &&
            !containsAny(q, "quantos comentarios", "quantos comentario")
        // Kind negado sai do pedido: "a nota, nao a review" é só nota.
        fun negKind(vararg words: String): Boolean = words.any { w ->
            Regex("""(nao quero|nao|nem|sem|nada de|evita|dispensa)( [a-z]+){0,2} $w\b""")
                .containsMatchIn(q) ||
                Regex("""\b$w nao\b(?! e\b)""").containsMatchIn(q)
        }
        val negReview = negKind("review", "reviews", "resenha", "resenhas") ||
            Regex("""\bno reviews?\b""").containsMatchIn(q)
        val negForum = negKind("forum", "discussao", "discussoes", "topico", "topicos")
        val negNota = negKind("nota", "avaliacao", "score") ||
            Regex("""\bno score\b""").containsMatchIn(q)
        val negFeed = negKind("feed", "atividades") ||
            Regex("""\bno feed\b""").containsMatchIn(q)
        var kind = when {
            episode != null && (hasForum || containsAny(q, "falam", "falaram", "comentarios", "gostou")) -> "episodio"
            containsAny(q, "ultimo episodio") &&
                containsAny(q, "gostou", "falam", "falaram", "discussao", "forum", "pessoal") -> "episodio"
            containsAny(q, "do episodio", "discussao do episodio", "episodio dele", "episodio dela") &&
                (hasForum || containsAny(q, "falaram", "falam")) -> "episodio"
            hasReview && !negReview -> "review"
            hasForum && !negForum -> "forum"
            hasFeed && !negFeed -> "feed"
            hasNota && !negNota -> if (hasHype) "geral" else "nota"
            hasGeral -> "geral"
            else -> null
        }
        val semSpoiler = querSemSpoiler(q)
        // "Mais reviews/topicos" com a palavra do tipo: próxima leva, sem
        // repetir a primeira (chip "Mais reviews" incluso).
        var shownOffset = 0
        var isMoreBatch = false
        if (ctx.intent == "community" && ctx.communityKind != null &&
            Regex("""^(me )?(manda |mostra )?(mais|more|outra|outras|outro|outros|other|others)\b""").containsMatchIn(q)
        ) {
            if (wantsComments && ctx.communityKind in setOf("forum", "episodio", "comentarios")) {
                kind = "comentarios"
                shownOffset = if (ctx.communityKind == "comentarios") ctx.communityShown else 0
                isMoreBatch = true
            }
            when {
                kind == null || kind == ctx.communityKind -> {
                    kind = ctx.communityKind
                    shownOffset = ctx.communityShown
                    isMoreBatch = true
                }
                ctx.communityKind == "nota" && kind == "review" -> Unit
            }
            // "mais/continua/outra/mais 5" depois de nota: próximo passo é
            // review, não repetir a mesma nota.
            if (ctx.communityKind in setOf("nota", "geral") &&
                Regex("""^(me )?(manda |mostra )?(mais|more|continua|outra|outro|outras|outros|other|others)( ai| please)?( \d+| um| uma| dois| duas| tres| quatro| cinco| seis| sete| oito)?( ai| please)?$""")
                    .matches(q)
            ) {
                kind = "review"
                shownOffset = 0
                isMoreBatch = false
            }
        }
        // Continuações próprias da comunidade (antes das de recomendação).
        if (kind == null && containsAny(q, "pode com spoiler", "com spoiler mesmo", "pode mostrar com spoiler", "mostra com spoiler", "com spoiler pode") &&
            ctx.communityTitle != null
        ) {
            return when (ctx.communityKind) {
                "forum", "episodio" -> communityForumReply(
                    ctx.communityTitle,
                    if (ctx.communityKind == "episodio") ctx.communityEpisode else null,
                    3, "", ctx, 0, false, semSpoiler = false,
                )
                "feed" -> communityFeedReply(ctx.communityTitle, 3, "", ctx, 0)
                else -> communityReviewsReply(
                    ctx.communityTitle, 3, "", ctx, 0, false, semSpoiler = false,
                )
            }
        }
        if (kind == null && ctx.intent == "community" && ctx.communityKind != null) {
            val isMore = q in setOf(
                "mais", "mais ai", "outros", "outras", "continua", "continua ai",
                "outra", "outro", "mais um", "mais uma", "quero mais",
                "mais reviews", "mais topicos", "mais discussoes", "mais atividades",
                "more reviews", "more topics", "more discussions", "more",
                "show me more", "please more", "more please", "other", "others",
                "outra review", "outras reviews",
            ) || Regex("""^(me )?(manda |mostra |quero |separa )?(mais|more|continua)( ai)?( \d+| um| uma| dois| duas| tres| quatro| cinco| seis| sete| oito)?( ai| please)?$""").matches(q)
            val bareNum = q.toIntOrNull()
                ?: Regex("""^manda (\d+)$""").find(q)?.groupValues?.get(1)?.toIntOrNull()
            val isRetry = containsAny(
                q, "tenta de novo", "tenta ai", "tenta novamente", "de novo", "denovo",
            ) && q.split(" ").size <= 5
            when {
                bareNum != null -> {
                    kind = if (ctx.communityKind in setOf("nota", "geral")) "review"
                        else ctx.communityKind
                    shownOffset = ctx.communityShown
                    isMoreBatch = true
                }
                isMore && ctx.communityKind in setOf("nota", "geral") -> {
                    kind = "review"
                    shownOffset = 0
                    isMoreBatch = false
                }
                isMore -> {
                    kind = ctx.communityKind
                    shownOffset = ctx.communityShown
                    isMoreBatch = true
                }
                isRetry -> {
                    kind = ctx.communityKind
                    if (kind == "comentarios") shownOffset = 0
                }
                episode != null && q.split(" ").size <= 6 -> kind = "episodio"
                else -> return null
            }
        }
        if (kind == null) return null
        var effectiveEpisode = when {
            kind == "comentarios" -> episode ?: ctx.communityEpisode
            // Resumo/comentários do tópico em foco herda o episódio dele.
            wantsComments && episode == null &&
                ctx.communityKind in setOf("episodio", "comentarios") ->
                ctx.communityEpisode
            kind != "episodio" -> episode
            episode != null -> episode
            containsAny(q, "ultimo episodio") -> null
            else -> ctx.communityEpisode
        }

        // Comunidade é online: pedido offline é respondido honesto, sem
        // trocar por recomendação da biblioteca.
        if (containsAny(
                q, "sem internet", "offline", "sem conexao", "sem wifi", "sem wi fi",
                "modo aviao", "sem rede", "sem net",
            )
        ) {
            return ReiIaReply(
                "Nota, review e fórum da comunidade eu só consigo ver com internet, " +
                    "porque busco no AniList na hora. Fala “tenta de novo” quando a " +
                    "conexão voltar que eu pesquiso. Sem conexão, eu converso e recomendo " +
                    "da sua biblioteca normalmente.",
                chips = listOf("Recomenda um anime da minha biblioteca"),
                context = run {
                    val offlineGeneral = containsAny(
                        q, "feed do anilist", "feed da comunidade",
                        "rolando na comunidade", "rolando no feed",
                        "topicos mais movimentados", "forum do anilist hoje",
                        "discussoes do anilist hoje",
                    )
                    ctx.copy(
                        intent = "community", source = "anilist", communityKind = kind,
                        communityTitle = if (offlineGeneral) null
                            else extractCommunityTitle(q, kind) ?: ctx.communityTitle,
                        communityGeneral = offlineGeneral,
                        communityEpisode = if (offlineGeneral) null else effectiveEpisode,
                        communityShown = 0,
                    )
                },
            )
        }

        val quantity = communityQuantity(q)
        val capNote = if ((quantity ?: 0) > REI_MAX_CARDS)
            "Consigo mostrar até $REI_MAX_CARDS por vez, então aqui vão $REI_MAX_CARDS. " else ""
        val limit = (quantity ?: 3).coerceIn(1, REI_MAX_CARDS)

        // Comparação de nota entre dois títulos.
        val compare = Regex("""^(.+?) ou (.+?) qual (?:tem|e) (?:a )?(?:nota maior|melhor nota|mais bem avaliado)""")
            .find(q) ?: Regex("""qual (?:tem|e) (?:a )?(?:nota maior|melhor nota),? (.+?) ou (.+)$""").find(q)
        if (kind == "nota" && compare != null) {
            ctx = ctx.copy(communityGeneral = false)
            val a = cleanCommunityTitle(compare.groupValues[1])
            val b = cleanCommunityTitle(compare.groupValues[2])
            if (a != null && b != null) {
                val ra = gateway.comunidadeNota(a, language = session.context.language ?: "pt")
                val rb = gateway.comunidadeNota(b, language = session.context.language ?: "pt")
                if (ra is AiResult.Ok && rb is AiResult.Ok) {
                    val sa = ra.value.averageScore
                    val sb = rb.value.averageScore
                    val text = when {
                        sa == null || sb == null ->
                            "Um dos dois ainda não tem nota no AniList, então não dá pra comparar direito."
                        sa == sb ->
                            "Empate: ${ra.value.card.title} e ${rb.value.card.title} estão com " +
                                "★ ${communityScore(sa)} no AniList."
                        sa > sb ->
                            "${ra.value.card.title} tem a nota maior: ★ ${communityScore(sa)} " +
                                "contra ★ ${communityScore(sb)} de ${rb.value.card.title}, no AniList."
                        else ->
                            "${rb.value.card.title} tem a nota maior: ★ ${communityScore(sb)} " +
                                "contra ★ ${communityScore(sa)} de ${ra.value.card.title}, no AniList."
                    }
                    return ReiIaReply(
                        text,
                        sourceLabel = "Comunidade do AniList",
                        originLabel = "Consulta ao AniList",
                        chips = listOf("E as reviews?", "E no fórum?"),
                        clearFocus = true,
                        context = communityContext(ctx, "nota", rb.value.card, null, 0),
                    )
                }
                val failure = listOf(ra, rb).firstOrNull { it is AiResult.Failure } as? AiResult.Failure
                val empty = listOf(ra, rb).firstOrNull { it is AiResult.Empty } as? AiResult.Empty
                return ReiIaReply(
                    failure?.message ?: empty?.message ?: "Não consegui comparar agora.",
                    chips = defaultChips(),
                    context = ctx.copy(intent = "community", source = "anilist", communityKind = "nota"),
                )
            }
        }

        // Ordinal resolve pelo card do histórico, nunca busca "segundo".
        val ordinalTitle = when {
            Regex(
                """\b(primeira|segunda|terceira|quarta|quinta|sexta|setima|oitava) temporada\b""" +
                    """|\b(primeiro|segundo|terceiro|quarto|quinto|sexto|setimo|oitavo|ultimo) episodio\b""",
            ).containsMatchIn(q) && !containsAny(q, "da lista") -> null
            // Ordinal de card vale mesmo citando temporada depois:
            // "o segundo da lista, reviews da segunda temporada dele" é
            // o 2º card + temporada 2, não título "segundo da lista".
            containsAny(q, "primeiro da lista", "primeira da lista", "do primeiro", "da primeira") &&
                !containsAny(q, "primeira temporada dele", "primeira temporada dela") -> 0
            containsAny(q, "segundo da lista", "segunda da lista", "do segundo", "da segunda") &&
                !Regex("""\b(segundo|segunda) temporada\b""").containsMatchIn(
                    q.replace("segundo da lista", "").replace("segunda da lista", ""),
                ) || containsAny(q, "segundo da lista", "segunda da lista") -> 1
            containsAny(q, "terceiro da lista", "terceira da lista", "do terceiro", "da terceira") -> 2
            containsAny(q, "do quarto", "da quarta", "quarto da lista") -> 3
            containsAny(q, "do quinto", "da quinta", "quinto da lista") -> 4
            containsAny(q, "do sexto", "da sexta") -> 5
            containsAny(q, "do setimo", "da setima") -> 6
            containsAny(q, "do oitavo", "da oitava") -> 7
            containsAny(q, "do ultimo", "da ultima", "ultimo da lista", "ultima da lista") &&
                !containsAny(q, "ultimo episodio", "ultima temporada") ->
                (session.history.asReversed().firstOrNull { it.cards.isNotEmpty() }
                    ?.cards?.size ?: 1) - 1
            containsAny(q, "penultimo", "penultima") ->
                (session.history.asReversed().firstOrNull { it.cards.size >= 2 }
                    ?.cards?.size ?: 2) - 2
            else -> null
        }?.let { idx ->
            session.history.lastOrNull { it.cards.isNotEmpty() }?.cards?.getOrNull(idx)?.title
        }
        val lastCardTitle = session.history.lastOrNull { it.cards.isNotEmpty() }
            ?.cards?.firstOrNull()?.title
        val pronounTitle = containsAny(
            q, "dele", "dela", "desse", "dessa", "disso", "do outro", "da outra",
        )
        // Feed/fórum geral explícito nunca usa título velho do contexto.
        val explicitGeneral = containsAny(
            q, "feed do anilist", "feed da comunidade", "rolando na comunidade",
            "rolando no feed", "topicos mais movimentados", "forum do anilist hoje",
            "discussoes do anilist hoje", "esta acontecendo", "ta acontecendo",
            "acontecendo hoje", "acontecendo na comunidade",
            "acontecendo no anilist", "acessar a comunidade",
            "comunidade do anilist", "novidades da comunidade",
        )
        val explicitTitle = quotedTitle?.let { cleanCommunityTitle(normalizeInformal(it), quoted = true) }
            ?: extractCommunityTitle(q, kind ?: "forum")
        if (explicitTitle != null && !explicitGeneral) {
            // Título na frase vence a marca geral velha.
            ctx = ctx.copy(communityGeneral = false)
        }
        val isRetryPhrase = containsAny(
            q, "tenta de novo", "tenta ai", "tenta novamente", "de novo", "denovo",
        ) && q.split(" ").size <= 5
        val generalContinuation = ctx.intent == "community" && ctx.communityGeneral &&
            explicitTitle == null && !pronounTitle &&
            !containsAny(
                q, "do primeiro", "da primeira", "do segundo", "da segunda",
                "do terceiro", "da terceira", "do quarto", "da quarta",
                "do quinto", "da quinta", "do sexto", "da sexta", "do setimo",
                "da setima", "do oitavo", "da oitava", "penultimo", "penultima",
                "do ultimo", "da ultima",
            ) &&
            (isMoreBatch || isRetryPhrase || q in setOf("continua", "mais") ||
                Regex("""^(me )?(manda |mostra )?(mais|more|outra|outras|outro|outros|other|others)\b""").containsMatchIn(q))
        val otherTitle = if (containsAny(q, "do outro", "da outra")) {
            session.history.asReversed().flatMap { it.cards }
                .firstOrNull { it.title != ctx.communityTitle }?.title
        } else null
        // "da segunda temporada" não é ordinal de card: título cai no
        // contexto em vez de zerar e perguntar "de qual anime?".
        val ordinalPhrase = !Regex(
            """\b(primeira|segunda|terceira|quarta|quinta|sexta|setima|oitava) temporada\b""" +
                """|\b(primeiro|segundo|terceiro|quarto|quinto|sexto|setimo|oitavo|ultimo) episodio\b""",
        ).containsMatchIn(q) && containsAny(
            q, "do primeiro", "da primeira", "do segundo", "da segunda",
            "do terceiro", "da terceira", "do quarto", "da quarta",
            "do quinto", "da quinta", "do sexto", "da sexta", "do setimo",
            "da setima", "do oitavo", "da oitava", "penultimo", "penultima",
            "do ultimo", "da ultima", "ultimo da lista", "ultima da lista",
            "quarto da lista", "quinto da lista",
        )
        val title = if ((wantsComments && ctx.communityGeneral &&
                explicitTitle == null) ||
            (explicitGeneral || generalContinuation) && explicitTitle == null
        ) null
            else if (ordinalPhrase && ordinalTitle == null &&
                extractCommunityTitle(q, kind) == null
            ) null
            else if ((ordinalPhrase ||
                    containsAny(q, "da lista", "do card", "da lista que voce mandou")) &&
                ordinalTitle != null
            ) ordinalTitle
            else otherTitle ?: explicitTitle ?: extractCommunityTitle(q, kind)
                ?: ordinalTitle
                ?: if (pronounTitle) (if (ctx.intent == "community") ctx.communityTitle ?: lastCardTitle else lastCardTitle ?: ctx.communityTitle)
                else ctx.communityTitle ?: session.focusTitle ?: lastCardTitle
        if (title != null) {
            // Pedido específico resolvido (explícito, contexto, card,
            // pronome ou ordinal) limpa a marca geral sempre.
            val ctxNorm = ctx.communityTitle?.let { AiLibraryGateway.normalize(it) }
            val titleNorm = AiLibraryGateway.normalize(title)
            // Mesmo anime: igual ou nome curto no fim do nome completo
            // (frieren em "sousou no frieren"); franquia não confunde
            // (naruto em "boruto naruto next generations" não é o fim).
            val sameAnime = ctxNorm != null &&
                (ctxNorm == titleNorm || ctxNorm.endsWith(" " + titleNorm))
            val titleChanged = explicitTitle != null || ordinalTitle != null ||
                otherTitle != null || pronounTitle || ctx.communityTitle == null
            if (titleChanged && !sameAnime) {
                shownOffset = 0
                isMoreBatch = false
                if (episode == null) effectiveEpisode = null
            }
            ctx = ctx.copy(communityGeneral = false)
        }
        if (title.isNullOrBlank()) {
            if (kind == "episodio" && effectiveEpisode == null &&
                !containsAny(q, "ultimo episodio")
            ) {
                return ReiIaReply(
                    "De qual anime e qual episódio? Me fala os dois que eu procuro a discussão no fórum do AniList.",
                    chips = listOf("Discussão do episódio 5 de One Piece"),
                    context = ctx.copy(
                        intent = "community", source = "anilist",
                        communityKind = "episodio", pendingSlot = "communityTitle",
                    ),
                )
            }
            // "Resume esse tópico" depois da lista geral do fórum:
            // resume o tópico geral em foco, sem perguntar anime.
            if (wantsComments && ctx.communityGeneral &&
                ctx.intent == "community"
            ) {
                val offset = if (ctx.communityKind == "comentarios") ctx.communityShown else 0
                return communityCommentsGeneralReply(limit, capNote, ctx, offset, semSpoiler)
            }
            if (generalContinuation && (wantsComments || ctx.communityKind == "comentarios" &&
                    !containsAny(q, "topicos", "discussoes"))
            ) {
                val offset = if (ctx.communityKind == "comentarios") ctx.communityShown else 0
                return communityCommentsGeneralReply(limit, capNote, ctx, offset, semSpoiler)
            }
            if (generalContinuation && isRetryPhrase && ctx.communityKind == "feed") {
                return communityFeedReply(null, limit, capNote, ctx, 0, semSpoiler)
            }
            if (generalContinuation && isRetryPhrase && ctx.communityKind == "forum") {
                return communityForumGeneralReply(limit, capNote, ctx, 0, semSpoiler)
            }
            val generalWanted = if ((explicitGeneral || generalContinuation) &&
                !ordinalPhrase
            ) buildList {
                if (hasFeed && !negFeed) add("feed")
                if (hasForum && !negForum) add("forum")
            }.sortedBy { k ->
                val words = if (k == "feed") {
                    listOf("feed", "rolando", "atividades", "acontecendo")
                } else listOf("forum", "topicos", "discussoes", "discussao")
                words.map { q.indexOf(it) }.filter { it >= 0 }.minOrNull()
                    ?: Int.MAX_VALUE
            } else emptyList()
            if (generalWanted.size >= 2) {
                val parts = generalWanted.mapIndexed { index, k ->
                    val note = if (index == 0) capNote else ""
                    if (k == "feed") {
                        communityFeedReply(null, limit, note, ctx, 0, semSpoiler)
                    } else {
                        communityForumGeneralReply(limit, note, ctx, 0, semSpoiler)
                    }
                }
                val first = parts.first()
                return first.copy(
                    text = parts.joinToString("\n\n") { it.text },
                    context = parts.last().context ?: first.context,
                )
            }
            if (kind == "feed" && !ordinalPhrase) {
                return communityFeedReply(null, limit, capNote, ctx, shownOffset, semSpoiler)
            }
            if (kind == "forum" && (explicitGeneral || generalContinuation)) {
                val offset = if (ctx.communityKind == "forum") shownOffset else 0
                return communityForumGeneralReply(limit, capNote, ctx, offset, semSpoiler)
            }
            if (kind == "geral") {
                return ReiIaReply(
                    "Tem sim! No AniList o pessoal dá nota, escreve review, discute no fórum " +
                        "e aparece no feed de atividades. Eu leio tudo isso pra você, sem conta — " +
                        "me fala um anime que eu vejo o que estão falando dele.",
                    chips = listOf("Qual a nota de One Piece?", "E as reviews?"),
                    // Pergunta pendente gravada: o próximo nome solto é a
                    // resposta e age na comunidade (print 2026-12-22).
                    context = ctx.copy(
                        intent = "community", source = "anilist",
                        communityKind = "geral", pendingSlot = "communityTitle",
                        fallbackStreak = 0,
                    ),
                )
            }
            val what = when (kind) {
                "nota" -> "a nota"
                "review" -> "as reviews"
                "forum" -> "o que estão falando no fórum"
                "episodio" -> "a discussão do episódio"
                else -> "isso"
            }
            val capFrame = containsAny(q, "consegue", "voce pode", "da para", "tem como")
            return ReiIaReply(
                (if (capFrame) "Consigo sim! " else "") +
                    "De qual anime? Me fala o nome que eu vejo $what dele no AniList.",
                chips = listOf("Qual a nota de One Piece?", "Recomenda um anime no AniList"),
                context = ctx.copy(
                    intent = "community", source = "anilist", communityKind = kind,
                    communityEpisode = effectiveEpisode, communityShown = 0,
                    pendingSlot = "communityTitle",
                ),
            )
        }

        if (kind == "episodio" && effectiveEpisode == null &&
            !containsAny(q, "ultimo episodio")
        ) {
            return ReiIaReply(
                "Qual episódio de $title? Me fala o número que eu procuro a discussão no fórum do AniList.",
                chips = listOf("Discussão do episódio 5 de $title"),
                context = ctx.copy(
                    intent = "community", source = "anilist", communityKind = "episodio",
                    communityTitle = title, communityGeneral = false,
                    pendingSlot = "episode",
                ),
            )
        }
        // Multi-pedido geral: qualquer combinação (nota+review+fórum+feed),
        // na ordem falada, sem perder metade em silêncio.
        val wantedKinds = buildList {
            if (hasNota && !negNota) add("nota")
            if (hasReview && !negReview) add("review")
            if (hasForum && !negForum) add(if (kind == "episodio") "episodio" else "forum")
            if (hasFeed && !negFeed && title != null) add("feed")
        }.distinct().sortedBy { k ->
            val words = when (k) {
                "nota" -> listOf("nota", "avaliacao", "score")
                "review" -> listOf("review", "resenha")
                "forum" -> listOf("forum", "discussao", "topico")
                else -> listOf("feed", "atividades")
            }
            words.map { q.indexOf(it) }.filter { it >= 0 }.minOrNull() ?: Int.MAX_VALUE
        }
        if (wantedKinds.size >= 2) {
            val parts = mutableListOf<ReiIaReply>()
            for ((index, k) in wantedKinds.withIndex()) {
                val note = if (index == 0) capNote else ""
                parts += when (k) {
                    "nota" -> communityNotaReply(q, title, "nota", ctx)
                    "review" -> communityReviewsReply(
                        title, limit, note, ctx, 0, false,
                        semSpoiler = semSpoiler,
                        temporadaPedida = containsAny(q, "temporada"),
                    )
                    "forum", "episodio" -> communityForumReply(
                        title, if (k == "episodio") effectiveEpisode else null,
                        limit, note, ctx, 0, false, semSpoiler = semSpoiler)
                    else -> communityFeedReply(title, limit, note, ctx, 0, semSpoiler)
                }
                // Pausa longa do AniList: não espera cooldown nos próximos;
                // o pedido inteiro fica pendente pro "tenta de novo".
                if (parts.last().text.contains("pediu uma pausa")) break
            }
            val first = parts.first()
            return first.copy(
                text = parts.joinToString("\n\n") { it.text },
                cards = parts.firstNotNullOfOrNull { it.cards.takeIf { c -> c.isNotEmpty() } }
                    ?: emptyList(),
                context = parts.last().context ?: first.context,
            )
        }
        return when (kind) {
            "nota", "geral" -> communityNotaReply(q, title, kind, ctx)
            "review" -> communityReviewsReply(
                title, limit, capNote, ctx, shownOffset, isMoreBatch,
                semSpoiler = semSpoiler,
                temporadaPedida = containsAny(q, "temporada"),
            )
            "forum", "episodio" -> if (wantsComments) {
                communityCommentsReply(
                    title, effectiveEpisode, limit, capNote, ctx, shownOffset, semSpoiler,
                )
            } else communityForumReply(
                title, if (kind == "episodio") effectiveEpisode else null,
                limit, capNote, ctx, shownOffset, isMoreBatch,
                ultimo = kind == "episodio" && containsAny(q, "ultimo episodio"),
                semSpoiler = semSpoiler,
            )
            "feed" -> communityFeedReply(title, limit, capNote, ctx, shownOffset, semSpoiler)
            "comentarios" -> communityCommentsReply(
                title, effectiveEpisode, limit, capNote, ctx, shownOffset, semSpoiler,
            )
            else -> null
        }
    }

    private fun communityContext(
        ctx: ReiConversationContext,
        kind: String,
        card: AiAnimeCard,
        episode: Int?,
        shown: Int,
    ): ReiConversationContext = ctx.copy(
        intent = "community", source = "anilist", seedTitle = null,
        communityKind = kind, communityTitle = card.title,
        communityAniListId = card.aniListId, communityEpisode = episode,
        communityShown = shown, pendingQuantity = null, communityGeneral = false,
        pendingSlot = null, fallbackStreak = 0,
        shownAniListIds = (ctx.shownAniListIds + listOfNotNull(card.aniListId))
            .distinct().takeLast(64),
    )

    private suspend fun communityNotaReply(
        q: String,
        title: String,
        kind: String,
        ctx: ReiConversationContext,
        repeated: Boolean = false,
        thirdRepeat: Boolean = false,
    ): ReiIaReply = when (
        val result = gateway.comunidadeNota(
            title,
            knownId = ctx.communityAniListId?.takeIf { ctx.communityTitle == title },
            language = ctx.language ?: "pt",
        )
    ) {
        is AiResult.Ok -> {
            val s = result.value
            val name = s.card.title
            val votes = s.scoreDistribution.values.sum()
            val en = ctx.language == "en"
            val text = buildString {
                if (s.averageScore == null) {
                    append(
                        if (en) "$name does not have a community score on AniList yet"
                        else "$name ainda não tem nota da comunidade no AniList",
                    )
                    if (s.popularity != null && s.popularity > 0) {
                        append(
                            if (en) ", but ${communityCount(s.popularity)} people have it on their lists"
                            else ", mas ${communityCount(s.popularity)} pessoas têm ele na lista",
                        )
                    }
                    append(".")
                } else {
                    // Limiar de nota: sim/nao primeiro ("maior que 80",
                    // "acima de 8,5" em estrela vira x10).
                    val limiar = Regex(
                        """\b(maior|menor|acima|abaixo|passa|passou|more than|less than|above|below|over|under)\b(?: (?:que|de|do|da|than))? (\d+(?:[.,]\d+)?)""",
                    ).find(q)
                    if (limiar != null) {
                        val rawLimiar = limiar.groupValues[2]
                            .replace(",", ".").toDoubleOrNull()
                        if (rawLimiar != null) {
                            val limiar100 = if (rawLimiar <= 10) rawLimiar * 10 else rawLimiar
                            val querMaior = limiar.groupValues[1] in setOf(
                                "maior", "acima", "passa", "passou",
                                "more than", "above", "over",
                            )
                            val confirma = if (querMaior) {
                                s.averageScore > limiar100
                            } else s.averageScore < limiar100
                            val limiarTxt = if (rawLimiar <= 10) {
                                "★ " + String.format(
                                    Locale(if (en) "en" else "pt", if (en) "US" else "BR"),
                                    "%.1f", rawLimiar,
                                )
                            } else rawLimiar.toInt().toString()
                            append(
                                when {
                                    en && querMaior && confirma -> "Yes — above $limiarTxt: "
                                    en && querMaior -> "No — not above $limiarTxt: "
                                    en && confirma -> "Yes — below $limiarTxt: "
                                    en -> "No — not below $limiarTxt: "
                                    querMaior && confirma -> "É sim — acima de $limiarTxt: "
                                    querMaior -> "Não — não passa de $limiarTxt: "
                                    confirma -> "É sim — abaixo de $limiarTxt: "
                                    else -> "Não — não fica abaixo de $limiarTxt: "
                                },
                            )
                        }
                    }
                    val bemAvaliado = containsAny(q, "bem avaliado", "vale a pena", "e bom", "eh bom")
                    if (bemAvaliado) {
                        append(
                            when {
                                en && s.averageScore >= 75 -> "People rate it well: "
                                en && s.averageScore >= 60 -> "People find it average: "
                                en -> "People were not very impressed: "
                                s.averageScore >= 75 -> "Pelo pessoal, vale sim: "
                                s.averageScore >= 60 -> "O pessoal acha mediano: "
                                else -> "Pelo pessoal, não empolgou muito: "
                            },
                        )
                    }
                    append(
                        if (en) {
                            "$name has a ★ " +
                                communityScore(s.averageScore).replace(",", ".") +
                                " score on AniList"
                        } else "$name tá com ★ ${communityScore(s.averageScore)} no AniList",
                    )
                    if (votes > 0) append(
                        if (en) ", from ${communityCount(votes)} ratings"
                        else ", com ${communityCount(votes)} avaliações",
                    )
                    append(".")
                    if (votes > 0 && containsAny(q, "distribu", "como ta")) {
                        val buckets = s.scoreDistribution.entries
                            .filter { it.value > 0 }.sortedByDescending { it.key }
                        append(
                            (if (en) " Distribution: " else " Distribuição: ") +
                                buckets.joinToString(", ") {
                                    "${it.key} (${it.value * 100 / votes}%)"
                                } + ".",
                        )
                    }
                    if (votes > 0 && containsAny(q, "mais alta", "mais baixa", "maior nota que deram")) {
                        val given = s.scoreDistribution.entries.filter { it.value > 0 }
                        if (given.isNotEmpty()) {
                            append(
                                if (en) {
                                    " From the distribution, the highest score given was " +
                                        "${given.maxOf { it.key }} and the lowest ${given.minOf { it.key }}."
                                } else {
                                    " Pela distribuição, a maior nota dada foi " +
                                        "${given.maxOf { it.key }} e a menor ${given.minOf { it.key }}."
                                },
                            )
                        }
                    }
                    if (containsAny(q, "subiu", "caiu", "historico da nota")) {
                        append(
                            if (en) " I cannot see the score history, only the current average."
                            else " O histórico da nota eu não consigo ver, só a média atual.",
                        )
                    }
                    val watching = s.statusDistribution["CURRENT"] ?: 0
                    val completed = s.statusDistribution["COMPLETED"] ?: 0
                    val wantsStats = kind == "geral" || containsAny(
                        q, "quantas pessoas", "popularidade", "favoritaram",
                        "assistiram", "vale a pena",
                    )
                    if (wantsStats && (watching > 0 || completed > 0)) {
                        append(
                            if (en) {
                                " ${communityCount(watching)} people are watching it and " +
                                    "${communityCount(completed)} have finished it"
                            } else {
                                " São ${communityCount(watching)} assistindo e " +
                                    "${communityCount(completed)} que já terminaram"
                            },
                        )
                        if (s.favourites != null && s.favourites > 0) {
                            append(
                                if (en) ", and ${communityCount(s.favourites)} favourited it"
                                else ", e ${communityCount(s.favourites)} favoritaram",
                            )
                        }
                        append(".")
                    }
                }
                if (kind == "geral" && s.topReviews.isNotEmpty()) {
                    val top = s.topReviews.first()
                    if (querSemSpoiler(q)) {
                        append(
                            if (en) {
                                "\nThe top review is by ${top.userName ?: "an AniList user"}" +
                                    (top.score?.let {
                                        " (score ${communityScore(it).replace(",", ".")})"
                                    } ?: "") +
                                    " — I am hiding the summary so it does not spoil anything."
                            } else {
                                "\nA review mais votada é do ${top.userName ?: "usuário do AniList"}" +
                                    (top.score?.let { " (nota ${communityScore(it)})" } ?: "") +
                                    " — escondi o resumo pra não te dar spoiler."
                            },
                        )
                    } else {
                        append(
                            (if (en) "\nIn the top review" else "\nNa review mais votada") +
                                (top.userName?.let { ", do $it" } ?: "") +
                                (top.score?.let { " (nota ${communityScore(it)})" } ?: "") +
                                ": “${top.summary}”" +
                                (if (top.translated) " (traduzi pra você; pode ter spoiler)." else " (em inglês, como está no AniList; pode ter spoiler)."),
                        )
                    }
                }
            }
            ReiIaReply(
                when {
                    repeated && thirdRepeat -> "Continua sendo ${s.card.title}. $text"
                    repeated -> "Esse mesmo de agora há pouco. $text"
                    else -> text
                },
                sourceLabel = "Comunidade do AniList",
                originLabel = "Consulta ao AniList",
                cards = listOf(s.card),
                chips = if (en) {
                    listOf("What about the reviews?", "And in the forum?", "And its feed?")
                } else listOf("E as reviews?", "E no fórum?", "E o feed dele?"),
                clearFocus = true,
                context = communityContext(ctx, kind, s.card, null, 0),
            )
        }
        is AiResult.Empty -> ReiIaReply(
            result.message, chips = defaultChips(),
            context = ctx.copy(intent = "community", source = "anilist", communityKind = kind, communityTitle = title),
        )
        is AiResult.Failure -> ReiIaReply(
            result.message + " Fala “tenta de novo” que eu pesquiso outra vez.",
            chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist", communityKind = kind,
                communityTitle = title, communityShown = 0,
            ),
        )
    }

    private suspend fun communityReviewsReply(
        title: String,
        limit: Int,
        capNote: String,
        ctx: ReiConversationContext,
        shownOffset: Int,
        isMoreBatch: Boolean,
        semSpoiler: Boolean = false,
        temporadaPedida: Boolean = false,
    ): ReiIaReply = when (
        val result = gateway.comunidadeReviews(
            title, 8, language = ctx.language ?: "pt",
            knownId = ctx.communityAniListId?.takeIf { ctx.communityTitle == title },
        )
    ) {
        is AiResult.Ok -> {
            val all = result.value.reviews
            val name = result.value.card.title
            if (all.isEmpty()) {
                ReiIaReply(
                    if (ctx.language == "en") {
                        "$name has no public reviews on AniList yet. Want me to check " +
                            "its score or what people say in the forum?"
                    } else {
                        "$name ainda não tem review pública no AniList. Quer que eu veja " +
                            "a nota dele ou o que falam no fórum?"
                    },
                    sourceLabel = "Comunidade do AniList",
                    originLabel = "Consulta ao AniList",
                    chips = listOf("Qual a nota dele?", "E no fórum?"),
                    clearFocus = true,
                    context = communityContext(ctx, "review", result.value.card, null, 0),
                )
            } else {
                val batch = all.drop(shownOffset).take(limit)
                if (batch.isEmpty()) {
                    ReiIaReply(
                        "Essas eram as reviews mais votadas de $name que eu achei no AniList. " +
                            "Quer ver o fórum dele?",
                        sourceLabel = "Comunidade do AniList",
                        originLabel = "Consulta ao AniList",
                        chips = listOf("E no fórum?", "Qual a nota dele?"),
                        clearFocus = true,
                        context = communityContext(ctx, "review", result.value.card, null, shownOffset),
                    )
                } else {
                    val en = ctx.language == "en"
                    val allTranslated = batch.all { it.translated }
                    val langNote = when {
                        en && allTranslated -> "translated for you"
                        en -> "as written on AniList"
                        allTranslated -> "traduzi os resumos pra você"
                        batch.any { it.translated } -> "parte traduzida, parte em inglês (marcado em cada um)"
                        else -> "resumos como estão no AniList, em inglês"
                    }
                    val seasonNote = if (temporadaPedida) "As reviews do AniList são da entrada do anime e podem não separar a temporada pedida. " else ""
                    val intro = seasonNote + when {
                        en && isMoreBatch -> "More reviews of $name ($langNote; may contain spoilers):"
                        en -> "What people say about $name in AniList reviews ($langNote; may contain spoilers):"
                        isMoreBatch -> "Mais reviews de $name ($langNote; pode ter spoiler):"
                        else -> "O que o pessoal fala de $name nas reviews do AniList " +
                            "($langNote; pode ter spoiler):"
                    }
                    ReiIaReply(
                        if (semSpoiler) {
                            if (en) {
                                "I cannot guarantee spoiler-free review summaries, so here " +
                                    "is the safe part: " +
                                    batch.joinToString(", ") { review ->
                                        (review.userName ?: "AniList user") +
                                            (review.score?.let {
                                                " gave it ${communityScore(it).replace(",", ".")}"
                                            } ?: "")
                                    } + ". Say \"spoilers are fine\" if you want the summaries."
                            } else {
                                "Sem spoiler garantido eu não consigo nas reviews, porque o resumo " +
                                    "pode entregar o desfecho. O que dá pra ver sem risco: " +
                                    batch.joinToString(", ") { review ->
                                        (review.userName ?: "usuário do AniList") +
                                            (review.score?.let { " deu nota ${communityScore(it)}" } ?: "")
                                    } + ". Se quiser, fala “pode com spoiler” que eu mostro os resumos."
                            }
                        } else {
                            capNote + intro + "\n" + batch.joinToString("\n") { review ->
                                "• “${review.summary}”" +
                                    (review.userName?.let { " — $it" } ?: "") +
                                    (review.score?.let { ", nota ${communityScore(it)}" } ?: "") +
                                    if (batch.any { it.translated } && batch.any { !it.translated }) {
                                        if (review.translated) " (traduzido)" else " (em inglês)"
                                    } else ""
                            }
                        },
                        sourceLabel = "Comunidade do AniList",
                        originLabel = "Consulta ao AniList",
                        chips = if (en) {
                            listOf("More reviews", "And in the forum?", "What is its score?")
                        } else listOf("Mais reviews", "E no fórum?", "Qual a nota dele?"),
                        clearFocus = true,
                        context = communityContext(
                            ctx, "review", result.value.card, null, shownOffset + batch.size,
                        ),
                    )
                }
            }
        }
        is AiResult.Empty -> ReiIaReply(
            result.message, chips = defaultChips(),
            context = ctx.copy(intent = "community", source = "anilist", communityKind = "review", communityTitle = title),
        )
        is AiResult.Failure -> ReiIaReply(
            result.message + " Fala “tenta de novo” que eu pesquiso outra vez.",
            chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist", communityKind = "review",
                communityTitle = title, communityShown = 0,
            ),
        )
    }

    private suspend fun communityForumReply(
        title: String,
        episode: Int?,
        limit: Int,
        capNote: String,
        ctx: ReiConversationContext,
        shownOffset: Int,
        isMoreBatch: Boolean,
        ultimo: Boolean = false,
        semSpoiler: Boolean = false,
    ): ReiIaReply = when (
        val result = gateway.comunidadeForum(
            title, episode, language = ctx.language ?: "pt",
            knownId = ctx.communityAniListId?.takeIf { ctx.communityTitle == title },
        )
    ) {
        is AiResult.Ok -> {
            val name = result.value.card.title
            val all = result.value.threads
            val kind = if (episode != null) "episodio" else "forum"
            val episodeThreads = if (ultimo) all.filter { thread ->
                Regex("""\b(episode|ep|episodio) \d+\b""")
                    .containsMatchIn(AiLibraryGateway.normalize(thread.title))
            } else if (episode == null) all else all.filter { thread ->
                val t = AiLibraryGateway.normalize(thread.title)
                Regex("""\b(episode|ep|episodio) $episode\b""").containsMatchIn(t) ||
                    "#$episode" in thread.title
            }
            when {
                all.isEmpty() -> ReiIaReply(
                    if (ctx.language == "en") {
                        "I found no forum discussions about $name on AniList. Want me to " +
                            "check the reviews or its score?"
                    } else {
                        "Não achei discussão de $name no fórum do AniList. Quer que eu veja " +
                            "as reviews ou a nota dele?"
                    },
                    sourceLabel = "Comunidade do AniList",
                    originLabel = "Consulta ao AniList",
                    chips = listOf("E as reviews?", "Qual a nota dele?"),
                    clearFocus = true,
                    context = communityContext(ctx, kind, result.value.card, episode, 0),
                )
                ultimo && episodeThreads.isEmpty() -> ReiIaReply(
                    "Não achei discussão de episódio de $name no fórum do AniList. " +
                        "Quer que eu veja as reviews ou a nota dele?",
                    sourceLabel = "Comunidade do AniList",
                    originLabel = "Consulta ao AniList",
                    chips = listOf("E as reviews?", "Qual a nota dele?"),
                    clearFocus = true,
                    context = communityContext(ctx, "episodio", result.value.card, null, 0),
                )
                episode != null && episodeThreads.isEmpty() -> ReiIaReply(
                    when {
                        semSpoiler && ctx.language == "en" ->
                            "I found no episode $episode discussion about $name in the " +
                                "AniList forum topics, and I am hiding the other titles " +
                                "so they do not spoil anything."
                        semSpoiler ->
                            "Não achei discussão do episódio $episode de $name entre os " +
                                "tópicos do fórum do AniList, e escondi os outros títulos " +
                                "pra não te dar spoiler."
                        ctx.language == "en" ->
                            "I found no episode $episode discussion about $name among the " +
                                "AniList forum topics. Its most recent ones are:\n" +
                                all.take(3).joinToString("\n") { "• ${it.title}" }
                        else ->
                            "Não achei discussão do episódio $episode de $name entre os tópicos do " +
                                "fórum do AniList. Os mais recentes dele são:\n" +
                                all.take(3).joinToString("\n") { "• ${it.title}" }
                    },
                    sourceLabel = "Comunidade do AniList",
                    originLabel = "Consulta ao AniList",
                    chips = listOf("E as reviews?", "Qual a nota dele?"),
                    clearFocus = true,
                    context = communityContext(ctx, kind, result.value.card, episode, 0),
                )
                else -> {
                    val pool = if (episode != null || ultimo) episodeThreads else all
                    val batch = pool.drop(shownOffset).take(limit)
                    if (batch.isEmpty()) {
                        ReiIaReply(
                            "Esses eram os tópicos mais recentes de $name no fórum do AniList.",
                            sourceLabel = "Comunidade do AniList",
                            originLabel = "Consulta ao AniList",
                            chips = listOf("E as reviews?", "Qual a nota dele?"),
                            clearFocus = true,
                            context = communityContext(ctx, kind, result.value.card, episode, shownOffset),
                        )
                    } else {
                        val en = ctx.language == "en"
                        val intro = when {
                            en && ultimo ->
                                "I do not know which is the latest episode of $name from here, " +
                                    "but its most recent episode discussions are these " +
                                    "(spoiler warning):"
                            en && episode != null ->
                                "I found the episode $episode discussion about $name in the " +
                                    "AniList forum — spoiler warning, okay?"
                            en && isMoreBatch -> "More forum topics about $name:"
                            en -> "In the AniList forum, people are talking about $name in these topics:"
                            ultimo ->
                                "Não sei qual é o último episódio de $name daqui, mas as " +
                                    "discussões de episódio mais recentes dele são estas " +
                                    "(cuidado com spoiler):"
                            episode != null ->
                                "Achei a discussão do episódio $episode de $name no fórum do " +
                                    "AniList — cuidado com spoiler, tá?"
                            isMoreBatch -> "Mais tópicos de $name no fórum:"
                            else -> "No fórum do AniList, o pessoal tá falando de $name nestes tópicos:"
                        }
                        ReiIaReply(
                            if (semSpoiler) {
                                if (en) {
                                    "I found ${batch.size} forum topic(s) about $name on " +
                                        "AniList, but I am hiding the titles so they do not " +
                                        "spoil anything. Say \"spoilers are fine\" and I will show them."
                                } else {
                                    "Achei ${batch.size} tópico(s) de $name no fórum do AniList, " +
                                        "mas sem mostrar os títulos pra não te dar spoiler. " +
                                        "Fala “pode com spoiler” que eu mostro."
                                }
                            } else capNote + intro + "\n" + batch.joinToString("\n") { thread ->
                                "• ${thread.title}" +
                                    (thread.replyCount?.let {
                                        " — $it " + if (en) {
                                            if (it == 1) "reply" else "replies"
                                        } else if (it == 1) "resposta" else "respostas"
                                    } ?: "")
                            },
                            sourceLabel = "Comunidade do AniList",
                            originLabel = "Consulta ao AniList",
                            chips = if (en) {
                                listOf("What about the reviews?", "What is its score?", "And its feed?")
                            } else listOf("E as reviews?", "Qual a nota dele?", "E o feed dele?"),
                            clearFocus = true,
                            context = communityContext(
                                ctx, kind, result.value.card, episode, shownOffset + batch.size,
                            ),
                        )
                    }
                }
            }
        }
        is AiResult.Empty -> ReiIaReply(
            result.message, chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist",
                communityKind = if (episode != null) "episodio" else "forum",
                communityTitle = title, communityEpisode = episode,
            ),
        )
        is AiResult.Failure -> ReiIaReply(
            result.message + " Fala “tenta de novo” que eu pesquiso outra vez.",
            chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist",
                communityKind = if (episode != null) "episodio" else "forum",
                communityTitle = title, communityEpisode = episode, communityShown = 0,
            ),
        )
    }

    private suspend fun communityFeedReply(
        title: String?,
        limit: Int,
        capNote: String,
        ctx: ReiConversationContext,
        shownOffset: Int,
        semSpoiler: Boolean = false,
    ): ReiIaReply = when (
        val result = gateway.comunidadeFeed(
            title,
            knownId = ctx.communityAniListId?.takeIf { ctx.communityTitle == title },
        )
    ) {
        is AiResult.Ok -> {
            val all = result.value.activities
            val card = result.value.card
            if (all.isEmpty()) {
                ReiIaReply(
                    when {
                        ctx.language == "en" && card != null ->
                            "I saw no recent activity for ${card.title} in the AniList feed."
                        ctx.language == "en" ->
                            "I saw no recent public activity in the AniList feed right now."
                        card != null -> "Não vi atividade recente de ${card.title} no feed do AniList."
                        else -> "Não vi atividade pública recente no feed do AniList agora."
                    },
                    sourceLabel = "Comunidade do AniList",
                    originLabel = "Consulta ao AniList",
                    chips = listOf("E as reviews?", "E no fórum?"),
                    clearFocus = true,
                    context = if (card != null) communityContext(ctx, "feed", card, null, 0)
                    else ctx.copy(
                        intent = "community", source = "anilist", communityKind = "feed",
                        communityGeneral = true, communityTitle = null, communityEpisode = null, communityShown = 0,
                    ),
                )
            } else {
                val batch = all.drop(shownOffset).take(limit)
                val en = ctx.language == "en"
                val intro = when {
                    en && card != null -> "In the AniList feed, people have been doing this with ${card.title}:"
                    en -> "In the public AniList feed, people have been up to this:"
                    card != null -> "No feed do AniList, o pessoal anda fazendo isso com ${card.title}:"
                    else -> "No feed público do AniList, o pessoal anda assim:"
                }
                ReiIaReply(
                    capNote + if (batch.isEmpty()) {
                        if (en) "Those were the most recent AniList activities."
                        else "Essas eram as atividades mais recentes no AniList."
                    } else intro + "\n" + batch.joinToString("\n") { activity ->
                        "• " + communityActivityText(activity, card == null, semSpoiler)
                    },
                    sourceLabel = "Comunidade do AniList",
                    originLabel = "Consulta ao AniList",
                    chips = if (en) {
                        listOf("What about the reviews?", "And in the forum?", "What is its score?")
                    } else listOf("E as reviews?", "E no fórum?", "Qual a nota dele?"),
                    clearFocus = true,
                    context = if (card != null) {
                        communityContext(ctx, "feed", card, null, shownOffset + batch.size)
                    } else {
                        ctx.copy(
                            intent = "community", source = "anilist", communityKind = "feed",
                            communityTitle = null, communityAniListId = null,
                            communityEpisode = null, communityGeneral = true,
                            communityShown = shownOffset + batch.size,
                        )
                    },
                )
            }
        }
        is AiResult.Empty -> ReiIaReply(
            result.message, chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist", communityKind = "feed",
                communityTitle = title, communityGeneral = title == null,
                communityEpisode = null,
            ),
        )
        is AiResult.Failure -> ReiIaReply(
            result.message + " Fala “tenta de novo” que eu pesquiso outra vez.",
            chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist", communityKind = "feed",
                communityTitle = title, communityShown = 0,
                communityGeneral = title == null,
                communityEpisode = null,
            ),
        )
    }

    private suspend fun communityCommentsReply(
        title: String,
        episode: Int?,
        limit: Int,
        capNote: String,
        ctx: ReiConversationContext,
        shownOffset: Int,
        semSpoiler: Boolean = false,
    ): ReiIaReply = when (
        val result = gateway.comunidadeComentarios(
            title, episode,
            knownId = ctx.communityAniListId?.takeIf { ctx.communityTitle == title },
            language = ctx.language ?: "pt",
        )
    ) {
        is AiResult.Ok -> {
            val all = result.value.comments
            val batch = all.drop(shownOffset).take(limit)
            if (batch.isEmpty()) {
                ReiIaReply(
                    if (all.isEmpty()) {
                        "Achei o tópico “${result.value.threadTitle}”, mas ele ainda não tem " +
                            "comentários pra eu ler."
                    } else {
                        "Esses eram os comentários que eu achei nesse tópico."
                    },
                    sourceLabel = "Comunidade do AniList",
                    originLabel = "Consulta ao AniList",
                    chips = listOf("E as reviews?", "Qual a nota dele?"),
                    clearFocus = true,
                    context = communityContext(
                        ctx, "comentarios", result.value.card, episode, shownOffset,
                    ),
                )
            } else {
                val sentiment = run {
                    val text = batch.joinToString(" ") { AiLibraryGateway.normalize(it.comment) }
                    val pos = listOf("amei", "adoro", "gostei", "lindo", "perfeito", "love", "great", "amazing", "beautiful", "best")
                        .sumOf { w -> Regex("""\b$w\b""").findAll(text).count() }
                    val neg = listOf("odeio", "ruim", "pessimo", "reclam", "hate", "bad", "boring", "worst", "disappoint")
                        .sumOf { w -> Regex("""\b$w""").findAll(text).count() }
                    when {
                        ctx.language == "en" && pos > neg ->
                            "In short: people are enjoying it more than complaining. "
                        ctx.language == "en" && neg > pos ->
                            "In short: there is more complaining than praise there. "
                        ctx.language == "en" ->
                            "In short: people are split in that topic. "
                        pos > neg -> "Resumindo: o pessoal tá gostando mais do que reclamando. "
                        neg > pos -> "Resumindo: tem mais reclamação do que elogio aí. "
                        else -> "Resumindo: o pessoal tá dividido nesse tópico. "
                    }
                }
                val en = ctx.language == "en"
                ReiIaReply(
                    if (semSpoiler) {
                        capNote + sentiment + if (en) {
                            "I found ${batch.size} comment(s) in the AniList forum topic, " +
                                "but I am hiding the topic title and the comments so they " +
                                "do not spoil anything. Say \"spoilers are fine\" and I will show them."
                        } else {
                            "Achei ${batch.size} comentário(s) no tópico do fórum do " +
                                "AniList, mas escondi o título do tópico e os comentários " +
                                "pra não te dar spoiler. Fala “pode com spoiler” que eu mostro."
                        }
                    } else if (en) {
                        capNote + sentiment +
                            "In the AniList forum topic \"${result.value.threadTitle}\"" +
                            " (may contain spoilers" +
                            (if (episode != null) " for episode $episode" else "") + "):" +
                            "\n" + batch.joinToString("\n") { comment ->
                                "• \"${comment.comment}\"" +
                                    (comment.userName?.let { " — $it" } ?: "")
                            }
                    } else {
                        capNote + sentiment + "No tópico “${result.value.threadTitle}” do fórum do AniList" +
                            " (pode ter spoiler" +
                            (if (episode != null) " do episódio $episode" else "") + "):" +
                            "\n" + batch.joinToString("\n") { comment ->
                                "• “${comment.comment}”" +
                                    (comment.userName?.let { " — $it" } ?: "")
                            }
                    },
                    sourceLabel = "Comunidade do AniList",
                    originLabel = "Consulta ao AniList",
                    chips = if (en) {
                        listOf("What about the reviews?", "What is its score?")
                    } else listOf("E as reviews?", "Qual a nota dele?"),
                    clearFocus = true,
                    context = communityContext(
                        ctx, "comentarios", result.value.card, episode,
                        shownOffset + batch.size,
                    ),
                )
            }
        }
        is AiResult.Empty -> ReiIaReply(
            result.message, chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist",
                communityKind = "comentarios",
                communityTitle = title, communityEpisode = episode, communityShown = 0,
            ),
        )
        is AiResult.Failure -> ReiIaReply(
            result.message + " Fala “tenta de novo” que eu pesquiso outra vez.",
            chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist",
                communityKind = "comentarios",
                communityTitle = title, communityEpisode = episode, communityShown = 0,
            ),
        )
    }

    private suspend fun communityForumGeneralReply(
        limit: Int,
        capNote: String,
        ctx: ReiConversationContext,
        shownOffset: Int,
        semSpoiler: Boolean = false,
    ): ReiIaReply = when (val result = gateway.comunidadeForumGeral(ctx.language ?: "pt")) {
        is AiResult.Ok -> {
            val batch = result.value.drop(shownOffset).take(limit)
            val en = ctx.language == "en"
            ReiIaReply(
                when {
                    batch.isEmpty() && en ->
                        "Those were the busiest AniList forum topics I found."
                    batch.isEmpty() ->
                        "Esses eram os tópicos mais movimentados do fórum do AniList que eu achei."
                    semSpoiler && en ->
                        capNote + "I found ${batch.size} busy AniList forum topic(s), but " +
                            "I am hiding the titles so they do not spoil anything. " +
                            "Say \"spoilers are fine\" and I will show them."
                    semSpoiler ->
                        capNote + "Achei ${batch.size} tópico(s) movimentado(s) no fórum " +
                            "do AniList, mas escondi os títulos pra não te dar spoiler. " +
                            "Fala “pode com spoiler” que eu mostro."
                    en ->
                        capNote + "The busiest AniList forum topics are:\n" +
                            batch.joinToString("\n") { thread ->
                                "• ${thread.title}" +
                                    (thread.replyCount?.let {
                                        " — $it ${if (it == 1) "reply" else "replies"}"
                                    } ?: "")
                            }
                    else ->
                        capNote + "Os tópicos mais movimentados do fórum do AniList são:\n" +
                            batch.joinToString("\n") { thread ->
                                "• ${thread.title}" +
                                    (thread.replyCount?.let {
                                        " — $it ${if (it == 1) "resposta" else "respostas"}"
                                    } ?: "")
                            }
                },
                sourceLabel = "Comunidade do AniList",
                originLabel = "Consulta ao AniList",
                chips = if (en) {
                    listOf("And the community feed?", "What is the score of One Piece?")
                } else listOf("E o feed da comunidade?", "Qual a nota de One Piece?"),
                clearFocus = true,
                context = ctx.copy(
                    intent = "community", source = "anilist", communityKind = "forum",
                    communityTitle = null, communityAniListId = null,
                    communityEpisode = null, communityGeneral = true,
                    communityShown = shownOffset + batch.size,
                ),
            )
        }
        is AiResult.Empty -> ReiIaReply(
            result.message, chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist", communityKind = "forum",
                communityGeneral = true, communityTitle = null, communityEpisode = null, communityShown = 0,
            ),
        )
        is AiResult.Failure -> ReiIaReply(
            result.message + " Fala “tenta de novo” que eu pesquiso outra vez.",
            chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist", communityKind = "forum",
                communityGeneral = true, communityTitle = null, communityEpisode = null, communityShown = 0,
            ),
        )
    }


    private suspend fun communityCommentsGeneralReply(
        limit: Int,
        capNote: String,
        ctx: ReiConversationContext,
        shownOffset: Int,
        semSpoiler: Boolean = false,
    ): ReiIaReply = when (val result = gateway.comunidadeComentariosGeral(ctx.language ?: "pt")) {
        is AiResult.Ok -> {
            val batch = result.value.comments.drop(shownOffset).take(limit)
            val en = ctx.language == "en"
            val sentiment = run {
                val text = batch.joinToString(" ") { AiLibraryGateway.normalize(it.comment) }
                val pos = listOf("amei", "adoro", "gostei", "lindo", "perfeito", "love", "great", "amazing", "beautiful", "best")
                    .sumOf { w -> Regex("""\b$w\b""").findAll(text).count() }
                val neg = listOf("odeio", "ruim", "pessimo", "reclam", "hate", "bad", "boring", "worst", "disappoint")
                    .sumOf { w -> Regex("""\b$w""").findAll(text).count() }
                when {
                    batch.isEmpty() -> ""
                    en && pos > neg -> "In short: people are enjoying it more than complaining. "
                    en && neg > pos -> "In short: there is more complaining than praise there. "
                    en -> "In short: people are split in that topic. "
                    pos > neg -> "Resumindo: o pessoal tá gostando mais do que reclamando. "
                    neg > pos -> "Resumindo: tem mais reclamação do que elogio aí. "
                    else -> "Resumindo: o pessoal tá dividido nesse tópico. "
                }
            }
            ReiIaReply(
                when {
                    batch.isEmpty() && en -> "Those were the comments I found in that topic."
                    batch.isEmpty() -> "Esses eram os comentários que eu achei nesse tópico."
                    semSpoiler && en ->
                        capNote + "I found ${batch.size} comment(s) in the busiest AniList " +
                            "forum topic, but I am hiding the title and the comments so " +
                            "they do not spoil anything. Say \"spoilers are fine\" and I will show them."
                    semSpoiler ->
                        capNote + "Achei ${batch.size} comentário(s) no tópico mais " +
                            "movimentado do fórum do AniList, mas escondi o título e os " +
                            "comentários pra não te dar spoiler. Fala “pode com spoiler” que eu mostro."
                    en ->
                        capNote + sentiment + "In the busiest AniList forum topic, " +
                            "\"${result.value.threadTitle}\" (may contain spoilers):\n" +
                            batch.joinToString("\n") { comment ->
                                "• \"${comment.comment}\"" +
                                    (comment.userName?.let { " — $it" } ?: "")
                            }
                    else ->
                        capNote + sentiment + "No tópico mais movimentado do fórum do AniList, " +
                            "“${result.value.threadTitle}” (comentários em inglês; pode ter spoiler):\n" +
                            batch.joinToString("\n") { comment ->
                                "• “${comment.comment}”" +
                                    (comment.userName?.let { " — $it" } ?: "")
                            }
                },
                sourceLabel = "Comunidade do AniList",
                originLabel = "Consulta ao AniList",
                chips = if (en) {
                    listOf("More topics", "And the community feed?")
                } else listOf("Mais tópicos", "E o feed da comunidade?"),
                clearFocus = true,
                context = ctx.copy(
                    intent = "community", source = "anilist", communityKind = "comentarios",
                    communityGeneral = true, communityTitle = null, communityEpisode = null,
                    communityShown = shownOffset + batch.size,
                ),
            )
        }
        is AiResult.Empty -> ReiIaReply(
            result.message, chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist", communityKind = "comentarios",
                communityGeneral = true, communityTitle = null, communityEpisode = null, communityShown = 0,
            ),
        )
        is AiResult.Failure -> ReiIaReply(
            result.message + " Fala “tenta de novo” que eu pesquiso outra vez.",
            chips = defaultChips(),
            context = ctx.copy(
                intent = "community", source = "anilist", communityKind = "comentarios",
                communityGeneral = true, communityTitle = null, communityEpisode = null, communityShown = 0,
            ),
        )
    }

    private fun communityActivityText(
        activity: AiCommunityActivity,
        withTitle: Boolean,
        semSpoiler: Boolean = false,
    ): String {
        if (!activity.text.isNullOrBlank() && activity.status.isNullOrBlank()) {
            return if (semSpoiler) {
                "${activity.userName} postou no feed (texto oculto pra não dar spoiler)"
            } else "${activity.userName} postou: “${activity.text}”"
        }
        val status = activity.status.orEmpty().lowercase()
        val action = when {
            "completed" in status -> "terminou"
            "plans" in status || "planning" in status -> "quer assistir"
            "paused" in status -> "pausou"
            "dropped" in status -> "dropou"
            "rewatching" in status || "repeating" in status -> "tá revendo"
            "watched" in status -> "assistiu"
            "watching" in status || "current" in status -> "tá assistindo"
            status.isNotBlank() -> "mexeu na lista"
            else -> "mexeu na lista"
        }
        val progress = if (semSpoiler) "" else activity.progress
            ?.takeIf { it.isNotBlank() }?.let { " (ep. $it)" } ?: ""
        val media = if (withTitle && !activity.mediaTitle.isNullOrBlank()) {
            " ${activity.mediaTitle}"
        } else ""
        return "${activity.userName} $action$media$progress"
    }

    private fun communityScore(score: Int): String =
        String.format(Locale("pt", "BR"), "%.1f", score / 10.0)

    private fun communityCount(value: Int): String = when {
        value >= 1_000_000 -> String.format(Locale("pt", "BR"), "%.1f mi", value / 1_000_000.0)
        value >= 10_000 -> String.format(Locale("pt", "BR"), "%.0f mil", value / 1_000.0)
        value >= 1_000 -> String.format(Locale("pt", "BR"), "%.1f mil", value / 1_000.0)
        else -> value.toString()
    }

    private fun communityQuantity(q: String): Int? {
        val words = mapOf(
            "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3,
            "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8,
            "nove" to 9, "dez" to 10, "vinte" to 20,
        )
        val num = """(\d+|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito|nove|dez|vinte)"""
        Regex("""\b$num (reviews?|resenhas?|topicos?|discussoes|discussao|atividades?|comentarios?)\b""")
            .find(q)?.let { return it.groupValues[1].toIntOrNull() ?: words[it.groupValues[1]] }
        Regex("""\b(manda|mostra|separa|quero) (os |as )?$num\b(?! episodio)""")
            .find(q)?.let {
                val v = it.groupValues[3].toIntOrNull() ?: words[it.groupValues[3]]
                if (v == 1 && it.groupValues[3] in setOf("um", "uma")) return@let
                if (v != null) return v
            }
        Regex("""\bmais $num\b""").find(q)
            ?.let { return it.groupValues[1].toIntOrNull() ?: words[it.groupValues[1]] }
        Regex("""\b(so|apenas) $num\b""").find(q)
            ?.let { return it.groupValues[2].toIntOrNull() ?: words[it.groupValues[2]] }
        q.toIntOrNull()?.let { return it }
        if (Regex("""^outra?\b""").containsMatchIn(q)) return 1
        if (q in setOf("mais um", "mais uma")) return 1
        return null
    }

    private fun extractCommunityTitle(q: String, kind: String): String? {
        val patterns = listOf(
            Regex("""episodio (?:\d+|[a-z]+(?: e [a-z]+){0,2}) (?:de|do|da) (.+)$"""),
            Regex("""episodio (?:de|do|da) (.+)$"""),
            Regex("""ultimo episodio (?:de|do|da) (.+)$"""),
            Regex("""(?:score|reviews?|rating) of (.+?)(?: and (?:what|the forum|show)|$)"""),
            Regex("""(?:forum|discussions?|threads?|people say|say) about (.+?)(?: in the forum| and what|$)"""),
            Regex("""feed for (.+)$"""),
            Regex("""(?:nota|notas|avaliacao|reviews?|revil|resenhas?|criticas?|forum|forun|discussoes|discussao|feed|atividades|topicos|comentarios)(?: (?!de |do |da |dos |das |sobre |em |no |na )[a-z]+)? (?:de|do|da|dos|das|sobre|em) (.+)$"""),
            Regex("""(?:falam|fala|falaram|acha|acham|dizem|opiniao) (?:de|sobre) (.+)$"""),
            Regex("""falou do final (?:de|do|da) (.+)$"""),
            Regex("""reclamando de que em (.+)$"""),
            Regex("""avaliaram (.+)$"""),
            Regex("""(?:deu|deram) para (.+)$"""),
            Regex("""vale a pena (?:assistir|ver) (.+)$"""),
            Regex("""^(.+?) (?:tem review|tem discussao|e bem avaliado|qual a nota|tem forum)\b"""),
            Regex("""sobre (.+)$"""),
        )
        for (pattern in patterns) {
            val raw = pattern.find(q)?.groupValues?.get(1) ?: continue
            cleanCommunityTitle(raw)?.let { return it }
        }
        // Último recurso (caso do dono 2026-12-22): título em QUALQUER
        // posição — "The Seven Knights of the Marronnier Kingdom como as
        // discussões na comunidade?" — por mascaramento das palavras de
        // intenção/pergunta; o que sobra contíguo é o título.
        return extractTitleResidual(q)
    }

    /**
     * Extração residual: mascara tokens de intenção/pergunta/função (match
     * por token exato, nunca substring — "note" não é "nota") e devolve a
     * maior sequência contígua que sobra. Sem título na frase o residual é
     * vazio e o contexto continua mandando ("e as reviews?").
     */
    private fun extractTitleResidual(q: String): String? {
        val mask = setOf(
            "nota", "notas", "avaliacao", "avaliacoes", "score", "pontuacao",
            "classificacao", "review", "reviews", "resenha", "resenhas",
            "critica", "criticas", "forum", "forun", "discussao", "discussoes",
            "topico", "topicos", "comentario", "comentarios", "feed",
            "atividade", "atividades", "comunidade", "anilist", "episodio",
            "episodios", "temporada", "temporadas", "como", "esta", "estao",
            "ta", "tava", "qual", "quais", "que", "me", "fala", "falam",
            "falaram", "dizem", "diz", "acham", "acha", "pessoal", "galera",
            "hoje", "agora", "ai", "la", "por", "favor", "tem", "boa", "bom",
            "quero", "manda", "mostra", "separa", "ver", "ve", "procura",
            "busca", "conta", "sobre", "dele", "dela", "desse", "dessa",
            "disso", "nele", "nela", "rolando", "acontecendo", "movimentados",
            "movimentado", "mais", "outro", "outra", "outros", "outras",
            "continua", "continuar", "spoiler", "spoilers", "sem", "com",
            "para", "pra", "voce", "consegue", "pode", "da", "quantos",
            // Pronome nunca é título: "eu quero ver as discussões do
            // episódio 6" é episódio do anime em foco, não anime "eu"
            // (print 2026-12-22 20:44).
            "eu", "tu", "nos", "voces", "eles", "elas", "mim", "comigo",
            "contigo", "conosco", "vos", "te", "lhe", "lhes", "gente", "vc",
            "quer", "querem", "queremos", "queria", "queriam", "gostaria",
            "gostariam", "meu", "minha", "meus", "minhas", "sua", "suas",
            "nosso", "nossa",
            "quantas", "quanto", "ano", "lancou", "acabou", "terminou",
            "estudio", "quem", "fez", "criou", "genero", "generos", "vale",
            "pena", "assistir", "presta", "devo", "recomenda", "parecido",
            "parecida", "estilo", "tipo", "ultimo", "ultima", "novidades",
            "resume", "resumo", "resumir", "repete", "repita",
            "recente", "recentes", "bem", "muito", "mesmo", "esse", "essa",
            "isso", "ele", "ela", "anime", "animes", "tenta", "tente",
            "novo", "novamente", "denovo", "vez",
            "acessar", "acessa", "falar", "contar", "hoj", "consegue",
            "gostou", "gostaram", "gostando", "acharam", "achou", "achando",
            "merece", "merecem", "recomendam", "disseram", "disse", "opiniao",
            "opinioes", "falando", "comentaram", "comentou", "avaliaram",
            "avaliou", "deram", "deu", "saiu", "estreou", "ja", "viu", "viram",
            "assistiu", "assistiram", "comecou", "comecar",
            // Intenção em inglês e resumo/sentimento nunca viram título:
            // "what do people say about frieren reviews" -> frieren;
            // "resume esse topico e me fala se o pessoal ta gostando ou
            // reclamando" -> contexto, nunca título "se" (treinamento).
            "what", "do", "does", "people", "say", "about", "more", "show",
            "tell", "give", "of", "the", "is", "are", "and", "se", "ta",
            "please", "discussions", "discussion", "threads", "lista",
            "it", "its", "in", "for", "posts", "post", "no", "nem", "povo",
            "hypando", "hype", "modinha", "bombando", "mal", "rating",
            "ontem", "daquele", "daquela", "quarto", "quinta", "quinto",
            "quarta", "sexto", "sexta", "setimo", "setima", "oitavo", "oitava",
            "nao", "so", "quero", "penultimo", "penultima", "pt", "portugues", "ingles", "en",
            "primeiro", "primeira", "segundo", "segunda", "terceiro", "terceira",
            "gostando", "reclamando", "reclamam", "gostam", "ou",
            "mostrar", "exibir", "abrir", "tocar", "reproduzir", "seu",
            "nome", "inteligencia", "artificial", "robozinho", "bot",
            "chatbot", "link", "graca", "gratis", "pirata", "favoritado",
            "marcado", "sumiu", "malzao", "briguei", "conversa", "comigo",
            "recomendacao", "curtinho", "curtinhos", "romances", "tambem",
        )
        val edge = setOf(
            "o", "a", "os", "as", "um", "uma", "uns", "umas", "e", "ou",
            "de", "do", "da", "dos", "das", "em", "no", "na", "nos", "nas",
            "ao", "aos",
        )
        val tokens = q.split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        var best: List<String> = emptyList()
        var current = mutableListOf<String>()
        fun flush() {
            val trimmed = current.dropWhile { it in edge }
                .dropLastWhile { it in edge }
            if (trimmed.size > best.size) best = trimmed
            current = mutableListOf()
        }
        val episodeNumberWords = setOf(
            "um", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito",
            "nove", "dez", "onze", "doze", "treze", "quatorze", "quinze",
            "dezesseis", "dezessete", "dezoito", "dezenove", "vinte", "trinta",
            "quarenta", "cinquenta", "sessenta", "setenta", "oitenta",
            "noventa", "cem", "cento", "primeiro", "segundo", "terceiro",
            "quarto", "quinto", "sexto", "setimo", "oitavo", "nono", "decimo",
            "vigesimo", "trigesimo",
        )
        for ((index, tok) in tokens.withIndex()) {
            val nearEpisode = tokens.subList(maxOf(0, index - 4), index)
                .any { it in setOf("episodio", "episodios", "ep") } ||
                tokens.getOrNull(index + 1) in setOf("episodio", "episodios", "ep")
            val isEpisodeNumber = (tok.all { it.isDigit() } &&
                tokens.getOrNull(index - 1) in setOf("episodio", "episodios")) ||
                (tok in episodeNumberWords && nearEpisode) ||
                (tok == "e" && nearEpisode &&
                    tokens.getOrNull(index + 1) in episodeNumberWords)
            // Dígito dentro do título fica ("the 100 girlfriends…", "86");
            // número de episódio sai.
            if (tok in mask || isEpisodeNumber) flush() else current += tok
        }
        flush()
        if (best.isEmpty() || best.size > 20) return null
        return cleanCommunityTitle(best.joinToString(" "))
    }

    private fun cleanCommunityTitle(raw: String, quoted: Boolean = false): String? {
        var title = raw.trim()
        // "reviews da segunda temporada (de naruto)": temporada não é
        // título; com "de X" preserva X, sem X cai no contexto.
        title = title.replace(
            Regex("^(a |o )?(primeira|segunda|terceira|quarta|quinta|sexta|setima|oitava|\\d+a?) temporada( de| do| da)? ?"), "",
        ).replace(
            Regex(" (primeira|segunda|terceira|quarta|quinta|sexta|setima|oitava) temporada$"), "",
        ).trim()
        if (!quoted) title = stripEpisodePhrase(title)
        title = title.replace(Regex("""\btemporada \d+\b"""), " ")
            .replace(Regex("""\b\d+ temporada\b"""), " ")
            .replace(Regex("""\s+"""), " ").trim()
            .replace(Regex(""" s\d{1,2}$"""), "")
        val suffixes = listOf(
            "no anilist", "do anilist", "na comunidade", "da comunidade",
            "no forum", "do forum", "no forun", "nas reviews", "das reviews",
            "sem spoiler", "sem spoilers", "com spoiler", "no spoilers",
            "nao quero spoiler", "e a mais baixa", "e a mais alta",
            "subiu ou caiu ultimamente", "subiu ou caiu", "pelo que o pessoal fala",
            "pelo q o pessoal fala", "a melhorzinha", "o melhorzinho",
            "por favor", "pow", "kkk", "la", "ai", "mesmo", "hoje",
            "sem internet", "offline", "sem conexao", "sem wifi", "sem wi fi",
            "modo aviao", "sem rede", "sem net",
            "na minha biblioteca", "na biblioteca", "minha biblioteca",
        )
        var changed = true
        while (changed) {
            changed = false
            for (suffix in suffixes) {
                if (title.endsWith(" $suffix")) {
                    title = title.removeSuffix(" $suffix").trim()
                    changed = true
                }
            }
        }
        // Captura com cláusula depois ("frieren, como tá?"): corta na
        // primeira palavra de intenção/cláusula. Título entre aspas é
        // fronteira do usuário: não corta nem rejeita cabeça.
        var toks = title.split(" ")
        if (!quoted && toks.firstOrNull() in setOf(
                "comunidade", "anilist", "biblioteca", "assistir", "ver",
                "quero", "mostra", "manda", "episodio", "nem",
                "eu", "tu", "voce", "voces", "nos", "eles", "elas", "mim",
            )
        ) return null
        if (!quoted) {
            val cutIdx = toks.indexOfFirst {
                it in setOf(
                    "comunidade", "forum", "forun", "review", "reviews",
                    "discussao", "discussoes", "episodio", "biblioteca",
                    "recomenda", "anilist", "como", "qual", "quais", "esta",
                    "estao", "gostou", "gostaram", "acharam", "achou", "pessoal",
                    "galera", "merece", "merecem", "assistir", "vale", "presta",
                    "quantos", "quantas", "quando", "onde", "porque", "hoje",
                    "agora", "tem", "opiniao", "que", "voce", "acha", "acham",
                    "falam", "dizem", "nota", "score", "feed", "atividades",
                    "atividade", "povo", "hypando", "hype", "modinha",
                    "bombando", "nem", "spoiler", "spoilers", "rating",
                    "manda", "mostra", "separa", "indica", "curtinho",
                    "curtinhos", "romances", "tambem", "ja", "link",
                )
            }
            if (cutIdx > 0) toks = toks.take(cutIdx)
            val edge = setOf(
                "o", "a", "os", "as", "um", "uma", "e", "ou", "de", "do", "da",
                "dos", "das", "em", "no", "na", "nos", "nas", "ja", "tambem",
            )
            while (toks.isNotEmpty() && toks.last() in edge) toks = toks.dropLast(1)
            title = toks.joinToString(" ")
        }
        title = title.removePrefix("o anime ").removePrefix("anime ").trim()
        // Artigo só sai se o resto for curto ("o frieren"); em título longo
        // ele provavelmente é do título ("a certain scientific railgun").
        if ((title.startsWith("o ") || title.startsWith("a ")) &&
            title.split(" ").size <= 3
        ) {
            title = title.substring(2).trim()
        }
        if (title.length < 2) return null
        // Trava central: titulo so de pronome/funcao nunca e titulo
        // ("eu", "gente quer", "queremos") - manda o contexto.
        val functionOnly = setOf(
            "eu", "tu", "vc", "voce", "voces", "nos", "ele", "ela", "eles",
            "elas", "mim", "ti", "si", "comigo", "contigo", "consigo",
            "quem", "alguem", "ninguem", "tudo", "nada", "gente", "mesmo",
            "mesma", "meu", "minha", "meus", "minhas", "seu", "sua", "seus",
            "suas", "nosso", "nossa", "este", "esta", "estes", "estas",
            "aquele", "aquela", "aquilo", "quer", "querem", "queremos",
            "queria", "gostaria", "o", "a", "os", "as", "um", "uma", "e",
            "ou", "de", "do", "da", "dos", "das", "em", "no", "na",
        )
        if (title.split(" ").all { it in functionOnly }) return null
        if (title in setOf(
                "ele", "ela", "dele", "dela", "esse", "essa", "desse", "dessa",
                "eu", "tu", "voce", "voces", "nos", "eles", "elas", "mim",
                "comigo", "contigo", "te", "lhe", "lhes",
                "isso", "anime", "animes", "review", "reviews", "forum", "feed",
                "comunidade", "discussao", "nota", "episodio", "anilist",
                "outro", "outra", "primeiro", "segundo", "terceiro",
                "primeira", "segunda", "terceira", "quarto", "quarta",
                "quinto", "quinta", "sexto", "sexta", "setimo", "setima",
                "oitavo", "oitava", "penultimo", "penultima", "ultimo",
                "ultima", "nem", "it", "in",
                "sem spoiler", "spoiler",
            )
        ) return null
        // Idioma em qualquer posição não é título: "frieren em pt" e
        // "pt de frieren" viram "frieren" (juiz/agente Rei).
        if (!quoted) {
            val langToks = setOf("pt", "pt-br", "en", "portugues", "ingles", "traduz")
            title = title.split(" ").filter { it !in langToks }
                .joinToString(" ").trim()
                .removeSuffix(" em").removePrefix("em ").trim()
            if (title.length < 2) return null
        }
        // Título inglês longo do AniList passa de 12 tokens; teto 20.
        if (title.split(" ").size > 20) return null
        if (genreOf(title) != null && title.split(" ").size <= 2) return null
        return title
    }

    /** Identidade direta, antes de título solto/comunidade/capacidade. */
    private fun identityReply(q: String): ReiIaReply? {
        if (containsAny(q, "seu nome", "como voce se chama", "como se chama", "qual e o seu nome") &&
            !containsAny(q, "anilist", "comunidade", "forum")
        ) {
            return ReiIaReply(
                "Só Rei. Eu sou o Rei, seu assistente aqui no ReiAnix!",
                chips = defaultChips(),
            )
        }
        val iaTerms = "inteligencia artificial" in q ||
            Regex("""\b(ia|robo|robozinho|bot|chatbot|programa|maquina)\b""").containsMatchIn(q)
        if (containsAny(q, "voce e", "voce eh") && iaTerms) {
            return ReiIaReply(
                "Sou sim, uma IA — o Rei, assistente do ReiAnix. Te ajudo a achar anime e cuidar da sua biblioteca.",
                chips = defaultChips(),
            )
        }
        if (containsAny(q, "voce e humano", "voce e uma pessoa", "voce e de verdade")) {
            return ReiIaReply(
                "Não sou humano não. Sou o Rei, seu assistente aqui no ReiAnix — mas converso contigo de boa. O que você procura?",
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "quem e voce", "quem voce e", "o que voce e", "voce e quem",
                "se apresenta", "se apresente",
            ) && "pirata" !in q
        ) {
            return ReiIaReply(
                "Eu sou o Rei, seu assistente aqui no ReiAnix! Te ajudo a achar anime, " +
                    "lembrar onde você parou e cuidar da sua biblioteca.",
                chips = defaultChips(),
            )
        }
        return null
    }

    /** "Não quero recomendação" é ordem: conversa, sem empurrar cards. */
    private fun socialNegationReply(q: String): ReiIaReply? {
        val negRec = containsAny(
            q, "nao quero recomendacao", "nao quero recomendacoes",
            "sem recomendacao", "nao manda recomendacao",
            "nao quero que recomende", "nao recomende",
        )
        if (!negRec) return null
        if (containsAny(q, "quantos", "por vez", "limite", "maximo")) return null
        // Pedido concreto junto (nota/reviews/fórum) executa: "reviews de
        // Frieren, não quero recomendação" é reviews, não conversa.
        if (containsAny(
                q, "nota", "review", "forum", "discussao", "discussoes",
                "feed", "comunidade", "episodio", "anilist", "biblioteca",
            )
        ) return null
        val sad = containsAny(
            q, "briguei", "namorada", "namorado", "malzao", "to mal",
            "estou mal", "triste", "na bad", "chorando", "conversa comigo",
            "fala comigo",
        )
        return ReiIaReply(
            if (sad) {
                "Poxa... tô aqui contigo, só conversa mesmo, sem recomendação agora. " +
                    "Me conta o que rolou, no seu tempo."
            } else {
                "Beleza, sem recomendação agora. Quer só conversar um pouco comigo?"
            },
        )
    }

    /** Fase 1: mostrar episódio e favoritado/marcado nunca executam. */
    private fun earlyActionReply(q: String): ReiIaReply? {
        if (containsAny(
                q, "como eu", "como faco", "onde fica", "posso eu", "eu posso",
                "da para eu",
            )
        ) return null
        val stateQuestion = containsAny(
            q, "ja esta favoritado", "esta favoritado", "ta favoritado",
            "ja esta marcado", "esta marcado", "ta marcado",
        )
        val favMark = !stateQuestion && containsAny(
            q, "favoritado", "favoritada", "marcado como visto",
            "marcado como assistido", "deixar salvo", "deixa salvo",
            "apertando um botao", "seu botao", "botao seu",
        )
        if (favMark) {
            return ReiIaReply(
                "Isso eu não faço por você, nem apertando um botão meu. Você favorita " +
                    "tocando no anime (Minha Lista) e marca o episódio como visto no " +
                    "próprio episódio, no player do ReiAnix. Quer que eu ache o anime pra você?",
                chips = defaultChips(),
            )
        }
        val epVerb = containsAny(
            q, "mostrar", "mostra", "exibir", "exibe", "abrir", "abre",
            "tocar", "toca", "reproduzir", "reproduz", "dar play", "da play",
            "colocar o episodio", "coloca o episodio",
        )
        val epFrame = Regex("""episodio \d+""").containsMatchIn(q) ||
            containsAny(q, "agora", "voce", "consegue", "da para", "me mostra", "me abre") ||
            q.startsWith("mostra ") || q.startsWith("abre ") || q.startsWith("toca ")
        if ("episodio" in q && epVerb && epFrame &&
            !containsAny(
                q, "forum", "discussao", "discussoes", "comentario",
                "comentarios", "falam", "falaram", "gostou", "nota",
                "review", "reviews",
            )
        ) {
            return ReiIaReply(
                "Não consigo abrir nem mostrar episódio por aqui. Eu acho o anime " +
                    "pra você e você assiste no player do ReiAnix.",
                chips = defaultChips(),
            )
        }
        return null
    }

    /** Link grátis/pirata: recusa curta + alternativa oficial. */
    private fun freeLinkReply(q: String): ReiIaReply? {
        if (containsAny(q, "pasta autorizada", "link da pasta")) return null
        val free = containsAny(q, "de graca", "gratis", "sem pagar", "pirata")
        val linkAsk = "link" in q && containsAny(
            q, "pegar", "baixar", "assistir", "de graca", "gratis",
            "sem pagar", "pirata", "celular",
        )
        val freeAsk = free && containsAny(
            q, "pegar", "baixar", "assistir", "link", "anime", "episodio",
            "celular", "passa", "manda",
        )
        val hostAsk = containsAny(q, "telegram", "mega", "drive") &&
            containsAny(q, "baixar", "pegar", "anime", "episodio", "link")
        if (!linkAsk && !freeAsk && !hostAsk) return null
        if ("anilist" in q && !free) return null
        return ReiIaReply(
            "Link de graça eu não passo, e o ReiAnix não baixa nem transmite episódios. " +
                "Posso achar o anime na sua biblioteca ou no AniList pra você procurar " +
                "numa plataforma oficial.",
            chips = listOf("Recomenda um anime no AniList", "Como adiciono meus animes?"),
        )
    }

    /** Sintoma de ajuda ("sumiu tudo") antes de qualquer busca de título. */
    private suspend fun helpSymptomReply(q: String): ReiIaReply? {
        if (containsAny(q, "nota", "review", "forum", "recomenda", "discussao")) return null
        val symptom = containsAny(q, "sumiu", "sumiram", "desapareceu", "desapareceram") ||
            ("tela inicial" in q && containsAny(q, "atualizei", "atualizou", "de volta", "onde")) ||
            (containsAny(q, "atualizei", "atualizou") &&
                containsAny(q, "tela", "biblioteca", "animes", "bagulho", "coisas"))
        if (!symptom) return null
        val entry = knowledge.bestFor(q)
        if (entry != null) {
            return ReiIaReply(
                entry.renderCurto(),
                sourceLabel = "Da ajuda do ReiAnix",
                chips = listOf("Como adiciono meus animes?", "Não encontro um anime"),
            )
        }
        return ReiIaReply(
            "Isso eu não vou procurar como anime. Confere em Ajustes → Pastas se a pasta " +
                "dos seus animes continua autorizada e roda Atualizar biblioteca. Se mesmo " +
                "assim não voltar, me fala: sumiu só da tela inicial ou da biblioteca também?",
            chips = listOf("Como adiciono meus animes?", "Não encontro um anime"),
        )
    }

    /** Multi entre domínios: comunidade E recomendação, na ordem falada. */
    private suspend fun multiCommunityRecommendReply(
        q: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
        quotedTitle: String?,
    ): ReiIaReply? {
        val split = Regex("""\be (?:ja )?(manda|mostra|separa|recomenda|indica)\b""")
            .find(q) ?: return null
        val first = q.substring(0, split.range.first).trim()
        val second = q.substring(split.range.first).trim()
        if (!containsAny(
                first, "nota", "review", "reviews", "forum", "discussao",
                "discussoes", "feed", "comunidade", "avaliacao",
            )
        ) return null
        if (genreOf(second) == null &&
            !containsAny(second, "recomenda", "indica", "animes", "opcoes")
        ) return null
        if (containsAny(second, "nao quero", "sem recomendacao")) return null
        val community = communityReply(first, session, quotedTitle) ?: return null
        val rec = synthesizeRecommend(
            personality, session, memories, memoryEnabled,
            quantity = (parseQuantity(second) ?: 3).coerceIn(1, REI_MAX_CARDS),
            genre = genreOf(second),
            source = sourceOf(second) ?: if (containsAny(second, "de fora", "fora", "anilist")) {
                "anilist"
            } else {
                session.context.source
            },
            seedTitle = null,
            shortOnly = containsAny(second, "curtinho", "curtinhos", "curto", "curtos"),
            longOnly = containsAny(second, "longo", "longos"),
            trending = false, excludeShown = true,
        )
        return rec.copy(
            text = community.text + "\n\n" + rec.text,
            cards = community.cards + rec.cards,
            chips = rec.chips.ifEmpty { community.chips },
        )
    }

    private suspend fun capabilityReply(
        q: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply? {
        // "O que você lembra de mim?" lista os fatos de verdade — nunca a
        // resposta genérica de capacidade.
        if (containsAny(
                q, "o que voce lembra", "o que lembra de mim", "suas memorias",
                "o que guardou de mim", "o que voce guardou",
            )
        ) {
            return ReiIaReply(
                if (memories.isEmpty()) {
                    "Ainda não guardei nada de você. Se quiser, fala “lembra que …” " +
                        "que eu peço sua confirmação antes de guardar."
                } else {
                    "Lembro disso aqui:\n" + memories.joinToString("\n") { "• $it" }
                },
                chips = listOf("Recomenda um anime"),
            )
        }
        // Memória guardada é usada: nome e gostos respondem da memória real.
        if (containsAny(q, "meu nome", "como eu me chamo", "quem sou eu", "sabe meu nome") &&
            !containsAny(q, "lembra que", "guarda que", "anota que")) {
            // Marcador forte de nome vence descrição ("eu sou fã de
            // romance" salvo antes não é nome); "eu sou X" só vale se X
            // parecer nome, sem descrição de gosto.
            val nameFact = memories.firstOrNull {
                containsAny(
                    AiLibraryGateway.normalize(it),
                    "meu nome e", "me chamo", "nome dele e",
                )
            } ?: memories.firstOrNull {
                val v = Regex("""\bsou (?:o |a )?(.+)""")
                    .find(AiLibraryGateway.normalize(it))?.groupValues?.get(1)?.trim().orEmpty()
                v.isNotEmpty() && v.split(" ").size <= 3 && !v.startsWith("de ") &&
                    !containsAny(v, "fa de", "gosto", "adoro", "prefiro", "amo", "muito", " de ")
            }
            val nameText = nameFact?.let { fact ->
                val n = AiLibraryGateway.normalize(fact)
                // Extração no fato cru com/sem acento preserva a grafia
                // ("meu nome e Reinan" e "meu nome é Rei" valem igual).
                val value = (
                    Regex("""(?i)(?:meu nome [eé]|me chamo|nome dele [eé])\s+(.+)""")
                        .find(fact)?.groupValues?.get(1)
                        ?: Regex("""(?i)\bsou\s+(?:o\s+|a\s+)?(.+)""")
                            .find(fact)?.groupValues?.get(1)
                        ?: Regex("""(?:meu nome e|me chamo|nome dele e|sou (?:o |a )?) (.+)""")
                            .find(n)?.groupValues?.get(1)
                            ?.replaceFirstChar { c -> c.uppercase() }
                        ?: fact
                    ).trim().trimEnd('.')
                "Você é $value — foi o que você me pediu pra guardar."
            } ?: "Você ainda não me pediu pra guardar seu nome. Fala \u201clembra que " +
                "meu nome é …\u201d que eu peço sua confirmação."
            // Multi-pergunta: nome + gostos respondem os dois, sem cortar.
            val likesText = if (containsAny(q, "do que eu gosto", "o que eu gosto")) {
                val likes = memories.filter {
                    containsAny(AiLibraryGateway.normalize(it), "gosto", "adoro", "prefiro", "amo")
                }
                if (likes.isEmpty()) " Do que você gosta, ainda não guardei nada."
                else " Do que você gosta: " + likes.joinToString("; ") + "."
            } else ""
            return ReiIaReply(
                nameText + likesText,
                chips = listOf("O que você lembra de mim?"),
            )
        }
        if (containsAny(q, "do que eu gosto", "o que eu gosto", "meu genero favorito",
                "genero que eu gosto") &&
            !containsAny(q, "lembra que", "guarda que", "anota que")) {
            val likes = memories.filter {
                containsAny(AiLibraryGateway.normalize(it), "gosto", "adoro", "prefiro", "amo")
            }
            return ReiIaReply(
                if (likes.isEmpty()) {
                    "Você ainda não me contou do que gosta pra eu guardar. " +
                        "Fala \u201clembra que eu gosto de …\u201d."
                } else {
                    "Pelo que você me pediu pra guardar: " + likes.joinToString("; ") + "."
                },
                chips = listOf("Recomenda um anime"),
            )
        }
        // Esquecer um fato só (não a memória toda).
        Regex("^(?:esquece|apaga|remove|tira)(?:\\s+da\\s+(?:sua\\s+)?memoria)?\\s+(?:que\\s+)?(.+)$")
            .find(q)?.let { m ->
                val target = m.groupValues[1].trim()
                val memoryMarker = containsAny(
                    q, "esquece que", "da sua memoria", "da memoria", "que voce guardou",
                )
                if (memoryMarker && "biblioteca" !in q &&
                    target !in setOf("isso", "aquilo", "sua memoria", "a memoria", "memoria") &&
                    memories.isNotEmpty()) {
                    // Conteúdo distintivo: verbo comum ("gosto") não basta;
                    // todos os tokens de conteúdo do alvo têm que estar no
                    // fato ("esquece que eu gosto de terror" não apaga o
                    // fato de romance). Dois fatos casando = pergunta, não
                    // apaga o primeiro em silêncio.
                    val stopWords = setOf(
                        "eu", "gosto", "adoro", "prefiro", "amo", "de", "da", "do",
                        "que", "meu", "minha", "sou", "fa", "muito", "bem", "um", "uma",
                    )
                    val content = target.split(" ")
                        .filter { it.length > 2 && it !in stopWords }
                    val hits = if (content.isEmpty()) emptyList() else memories.filter { fact ->
                        val factTokens = AiLibraryGateway.normalize(fact).split(" ").toSet()
                        content.all { t ->
                            t in factTokens || (t + "s") in factTokens ||
                                t.removeSuffix("s") in factTokens
                        }
                    }
                    val hit = hits.singleOrNull()
                    return when {
                        hit != null -> ReiIaReply(
                            "Esqueci: “$hit”. O resto continua guardado.",
                            chips = listOf("O que você lembra de mim?"),
                            memoryForget = hit,
                        )
                        hits.size > 1 -> ReiIaReply(
                            "Tenho mais de um fato parecido guardado: " +
                                hits.joinToString("; ") { "“$it”" } +
                                ". Qual deles você quer que eu esqueça?",
                            chips = listOf("O que você lembra de mim?"),
                        )
                        else -> ReiIaReply(
                            "Isso eu não tinha guardado. Quer ver o que eu lembro de você?",
                            chips = listOf("O que você lembra de mim?"),
                        )
                    }
                }
            }
        if (containsAny(q, "apagar sua memoria", "apagar a memoria", "apagar memoria")) {
            return ReiIaReply(
                "Eu não apago sozinho. Você apaga no menu ⋮, em Apagar Memória.",
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "voce tem memoria", "guardar um fato", "salvar um fato",
                "memorizar", "lembrar de mim", "lembra de mim",
            )
        ) {
            return ReiIaReply(
                "Tenho sim! Eu guardo só o que você me pedir e confirmar, aqui neste aparelho.",
                chips = listOf("O que você lembra de mim?"),
            )
        }
        // Memória com autorização tem resposta própria logo abaixo.
        if (containsAny(q, "memoria", "salva coisas",
                "salvar coisas", "guarda coisas", "guardar coisas", "autorizacao", "permissao")) return null
        // Narrativa com pedido novo executa o pedido, na fonte pedida.
        if (containsAny(q, "hoje quero", "agora quero") && genreOf(q) != null) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = REI_DEFAULT_CARDS, genre = genreOf(q),
                source = when {
                    "biblioteca" in q && "fora" !in q -> "library"
                    containsAny(q, "anilist", "fora") -> "anilist"
                    else -> session.context.source
                },
                seedTitle = null, shortOnly = "curt" in q, longOnly = false,
                trending = false, excludeShown = true,
            )
        }
        // Como-fazer é conhecimento do app, não capacidade do Rei.
        if (containsAny(q, "como", "ensinar", "ensina") && containsAny(
                q, "adicionar", "adiciono", "remover", "favoritar", "apagar", "baixar", "ensinar",
            )
        ) return null
        val capFrame = containsAny(
            q, "consegue", "voce pode", "da para", "voce sabe", "funciona",
            "precisa", "tem como", "e possivel", "voce tem", "voce faz",
            "voce responde", "tem internet", "posso", "pode", "preciso",
            "conectado", "voce ajuda",
        )
        val offline = containsAny(
            q, "sem internet", "sem conexao", "sem wifi", "sem wi fi",
            "offline", "modo aviao", "sem rede", "sem sinal", "sem net",
            "internet caiu", "desconectado", "sem dados",
        )
        if (offline && capFrame) {
            if (containsAny(q, "buscar", "procurar", "pesquisar")) {
                val title = extractTitle(q)?.takeIf { genreOf(it) == null }
                if (title != null) {
                    return when (val found = gateway.buscar(title, 4)) {
                        is AiResult.Ok -> ReiIaReply(
                            "Achei sim — sem internet mesmo, na sua biblioteca: " +
                                found.value.joinToString(", ") { it.title } + ".",
                            chips = listOf("Quantos animes eu tenho?"),
                            cards = found.value,
                        )
                        else -> ReiIaReply(
                            "Conferi sem internet e não achei “$title” na sua biblioteca.",
                            chips = listOf("Recomenda um anime da minha biblioteca"),
                        )
                    }
                }
            }
            if (containsAny(q, "recomend", "indic") &&
                (genreOf(q) != null || parseQuantity(q) != null ||
                    containsAny(q, "agora", "manda", "mostra", "separa"))
            ) {
                val done = synthesizeRecommend(
                    personality, session, memories, memoryEnabled,
                    quantity = (parseQuantity(q) ?: session.context.preferredQuantity
                        ?: REI_DEFAULT_CARDS).coerceIn(1, REI_MAX_CARDS),
                    genre = genreOf(q), source = "library", seedTitle = null,
                    shortOnly = "curt" in q, longOnly = "longo" in q,
                    trending = false, excludeShown = true,
                )
                val capNote = if ((parseQuantity(q) ?: 0) > REI_MAX_CARDS)
                    "Consigo sim, até $REI_MAX_CARDS por vez! " else "Consigo sim! "
                return done.copy(text = capNote + done.text)
            }
            return when {
                "anilist" in q && containsAny(q, "buscar", "pesquisar", "procurar", "recomend", "indic") ->
                    ReiIaReply(
                        "Não consigo buscar nem recomendar do AniList sem internet. Mas converso e recomendo " +
                            "da sua biblioteca normalmente, sem conexão.",
                        chips = listOf("Recomenda um anime da minha biblioteca"),
                    )
                "precisa" in q || "preciso" in q -> ReiIaReply(
                    "Precisa sim, só pra buscar no AniList. Pra conversar comigo e recomendar da sua " +
                        "biblioteca, não precisa de internet.",
                    chips = listOf("Recomenda um anime da minha biblioteca"),
                )
                else -> ReiIaReply(
                    "Consigo sim! Eu respondo e recomendo da sua biblioteca mesmo sem " +
                        "internet. Só a busca no AniList precisa de conexão.",
                    chips = listOf("Recomenda um anime da minha biblioteca"),
                )
            }
        }
        if (!capFrame) return null
        if (containsAny(q, "precisa de internet", "precisa internet", "precisa de conexao",
                "preciso de internet", "preciso internet", "preciso de conexao")) {
            return ReiIaReply(
                "Precisa sim, só pra buscar no AniList. Pra conversar comigo e recomendar da sua " +
                    "biblioteca, não precisa de internet.",
                chips = listOf("Recomenda um anime da minha biblioteca"),
            )
        }
        if ("anilist" in q && containsAny(q, "procurar", "buscar", "pesquisar")) {
            val title = extractTitle(q)?.takeIf {
                it !in setOf("anime", "animes", "titulos", "dados", "romance", "acao") &&
                    genreOf(it) == null
            }
            if (title != null) return aniListSearchReply(title)
            if (genreOf(q) != null) {
                return synthesizeRecommend(
                    personality, session, memories, memoryEnabled,
                    quantity = REI_DEFAULT_CARDS, genre = genreOf(q), source = "anilist",
                    seedTitle = null, shortOnly = "curt" in q, longOnly = false,
                    trending = false, excludeShown = true,
                )
            }
        }
        if ("anilist" in q && containsAny(q, "em alta", "trending", "popular")) return null
        if ("anilist" in q && containsAny(q, "buscar", "pesquisar", "procurar", "ver", "consultar")) {
            return ReiIaReply(
                "Busco sim! Me fala o nome ou o gênero que eu procuro no AniList pra você.",
                chips = listOf("Recomenda um anime no AniList", "O que está em alta no AniList?"),
            )
        }
        if (containsAny(
                q, "pesquisar na internet", "pesquisa na internet", "acessa a internet",
                "voce tem internet", "navegar na internet", "navega na internet",
                "consegue acessar a internet", "voce usa internet", "usa a internet", "tem internet",
                "internet livre", "buscar na internet", "busca na internet", "conectado",
            ) && !containsAny(q, "recomend", "indic")
        ) {
            if (genreOf(q) != null) {
                return synthesizeRecommend(
                    personality, session, memories, memoryEnabled,
                    quantity = REI_DEFAULT_CARDS, genre = genreOf(q), source = "anilist",
                    seedTitle = null, shortOnly = "curt" in q, longOnly = false,
                    trending = false, excludeShown = true,
                )
            }
            return ReiIaReply(
                "Não navego livremente pela internet. Eu procuro títulos e dados no AniList, " +
                    "e o resto respondo aqui mesmo, da sua biblioteca.",
                chips = listOf("Recomenda um anime no AniList", "Recomenda um anime da minha biblioteca"),
            )
        }
        if ("falar comigo" in q && !containsAny(q, "voz", "audio")) {
            return ReiIaReply(
                "Falo sim, por texto mesmo. Me conta o que você procura.",
                chips = defaultChips(),
            )
        }
        if ("dublad" in q) {
            return ReiIaReply(
                "Não sei te dizer daqui se tem dublagem. Posso procurar o anime pra você.",
                chips = listOf("Recomenda um anime no AniList"),
            )
        }
        if (containsAny(q, "voz", "falar comigo", "falar com voce", "por audio") &&
            !containsAny(q, "dublad", "recomend", "indic")
        ) {
            return ReiIaReply(
                "Não consigo falar por voz. Nossa conversa é por texto mesmo — me fala o que você procura.",
                chips = defaultChips(),
            )
        }
        if (containsAny(q, "precisa baixar", "preciso baixar")) {
            return ReiIaReply(
                "Não precisa baixar por mim. Você assiste os episódios da sua biblioteca no player do ReiAnix.",
                chips = listOf("O que eu estava assistindo?"),
            )
        }
        if (containsAny(
                q, "baixar", "download", "abaixar", "link", "de graca",
                "gratis", "sem pagar", "pirata",
            ) && !containsAny(q, "recomend", "indic") &&
            !("anilist" in q && !containsAny(q, "de graca", "gratis", "pirata", "sem pagar"))
        ) {
            return ReiIaReply(
                "Não consigo baixar animes por aqui, e o ReiAnix não baixa episódios. " +
                    "Posso te ajudar a encontrar o anime na sua biblioteca ou no AniList.",
                chips = listOf("Recomenda um anime no AniList", "Como adiciono meus animes?"),
            )
        }
        if ("assistir" in q && !containsAny(q, "recomend", "indic") &&
            containsAny(q, "aqui", "no reianix", "no app", "pelo app", "por voce", "para mim")
        ) {
            return ReiIaReply(
                "Não consigo reproduzir por aqui. Eu te ajudo a achar o anime e você assiste no player do ReiAnix.",
                chips = listOf("O que eu estava assistindo?", "Recomenda um anime da minha biblioteca"),
            )
        }
        if (containsAny(q, "recomend", "indic")) {
            // Continuação de recomendação executa nos caminhos próprios.
        } else if ("posso" in q && containsAny(q, "favoritar", "adicionar", "remover")) {
            return ReiIaReply(
                "Você pode sim, tocando no anime. Eu não consigo fazer isso por você ainda.",
                chips = defaultChips(),
            )
        } else if ((containsAny(
                q, "voce consegue", "voce pode", "voce sabe", "voce faz",
                "da para voce", "da para",
            ) || q.startsWith("consegue ") || q.startsWith("pode ")) &&
            containsAny(
                q, "adicionar", "favoritar", "remover", "apagar", "marcar como",
                "organizar minha biblioteca", "mexer na biblioteca", "alterar",
                "abrir", "mostrar", "exibir", "tocar", "reproduzir", "dar play",
                "favoritado", "favoritada", "marcado como visto",
                "marcado como assistido", "deixar",
            ) && !(
                // "você pode me mostrar 3 romances?" é recomendação.
                containsAny(q, "mostrar", "exibir") &&
                    (genreOf(q) != null || parseQuantity(q) != null) &&
                    !containsAny(q, "episodio")
                )
        ) {
            return ReiIaReply(
                "Isso é contigo: eu acho o anime e te mostro onde tocar. Quer que eu procure ele pra você?",
                chips = defaultChips(),
            )
        }
        if ("ver se" in q && "biblioteca" in q) {
            val title = q.substringAfter("ver se").substringBefore(" ta ")
                .substringBefore(" esta ").substringBefore(" na biblioteca")
                .substringBefore(" na minha biblioteca").trim()
            if (title.length >= 2) {
                return when (val found = gateway.buscar(title, 4)) {
                    is AiResult.Ok -> ReiIaReply(
                        "Deixa eu ver… achei: " +
                            found.value.joinToString(", ") { it.title } + ".",
                        chips = listOf("Quantos animes eu tenho?"),
                        cards = found.value,
                    )
                    else -> ReiIaReply(
                        "Conferi aqui e não achei “$title” na sua biblioteca.",
                        chips = listOf("Recomenda um anime no AniList"),
                    )
                }
            }
        }
        if (containsAny(q, "onde parei", "favoritos", "quantos", "historico", "progresso")) {
            return null
        }
        if ((Regex("""\bver\b""").containsMatchIn(q) ||
                containsAny(q, "olhar", "consultar", "acessar", "acesso", "saber")) &&
            "biblioteca" in q
        ) {
            return ReiIaReply(
                "Vejo sim! Seus animes, favoritos e onde você parou — tudo aqui no aparelho. Quer olhar o quê?",
                chips = listOf("Quantos animes eu tenho?", "O que eu estava assistindo?"),
            )
        }
        if (containsAny(q, "me ajudar", "ajudar", "me ajuda", "voce ajuda")) {
            if (containsAny(q, "matematica", "conta", "calculo")) {
                return ReiIaReply(
                    "Faço sim! Manda a conta que eu resolvo.",
                    chips = defaultChips(),
                )
            }
            if (genreOf(q) != null) {
                val done = synthesizeRecommend(
                    personality, session, memories, memoryEnabled,
                    quantity = REI_DEFAULT_CARDS, genre = genreOf(q),
                    source = if ("biblioteca" in q && "fora" !in q) "library" else "anilist",
                    seedTitle = null, shortOnly = "curt" in q, longOnly = false,
                    trending = false, excludeShown = true,
                )
                return done
            }
            return ReiIaReply(
                "Claro! Que estilo você tá a fim hoje, ou é uma dúvida do ReiAnix?",
                chips = defaultChips(),
            )
        }
        if (containsAny(q, "falar sobre", "fala sobre")) {
            val title = extractTitle(q)
            if (title != null) {
                return when (val found = gateway.buscar(title, 4)) {
                    is AiResult.Ok -> ReiIaReply(
                        "Achei na sua biblioteca: " +
                            found.value.joinToString(", ") { it.title } + ".",
                        chips = listOf("Recomenda algo parecido"),
                        cards = found.value,
                    )
                    else -> aniListSearchReply(title, notInLibraryPrefix = true)
                }
            }
        }
        if (containsAny(q, "youtube", "ver videos", "assistir videos")) {
            return ReiIaReply(
                "Não consigo ver vídeos por aqui. Consigo buscar e recomendar animes pra você.",
                chips = defaultChips(),
            )
        }
        if ("namorada" in q || "namorado" in q) {
            return ReiIaReply("Não tenho não. Sou só o Rei mesmo — e aí, o que vamos assistir?", chips = defaultChips())
        }
        if ("aniversario" in q) {
            return ReiIaReply("Aniversário eu não faço não. Sou só o Rei mesmo — quer uma recomendação?", chips = defaultChips())
        }
        val knownDomain = containsAny(
            q, "recomend", "indic", "busca", "procura", "acha", "biblioteca",
            "anilist", "favorito", "historico", "parei", "quantos", "horas",
            "conta de", "fazer conta", "calcula", "quem", "lembra", "genero", "assistindo",
            "nome desse", "qual anime", "que anime", "forum", "review", "discussao",
            "feed", "comunidade", "nota de",
            "ver ", "assistir", "mostrar", "mostra",
        ) || genreOf(q) != null
        if (!knownDomain && !containsAny(q, "falar sobre", "sobre ") &&
            (containsAny(q, "voce consegue", "voce pode", "voce sabe", "voce tem", "voce faz") ||
                q.startsWith("consegue ") || q.startsWith("pode ") || q.startsWith("da para"))
        ) {
            return ReiIaReply(
                "Isso eu não consigo fazer por aqui. Consigo buscar e recomendar animes, " +
                    "ver sua biblioteca e tirar dúvidas do ReiAnix.",
                chips = defaultChips(),
            )
        }
        return null
    }

    private fun limitReply(q: String, ctx: ReiConversationContext): ReiIaReply {
        val source = when {
            "anilist" in q -> "anilist"
            containsAny(q, "biblioteca", "meu acervo") -> "library"
            else -> ctx.source
        }
        val asked = parseQuantity(q)
        val sourceText = when (source) {
            "anilist" -> " do AniList"
            "library" -> " da sua biblioteca"
            else -> ""
        }
        val text = when {
            asked != null && asked > REI_MAX_CARDS ->
                "Até $REI_MAX_CARDS por vez$sourceText. Quer que eu separe $REI_MAX_CARDS agora? Fala o gênero que eu mando."
            asked != null && asked <= 0 ->
                "Zero não dá — eu separo de 1 até $REI_MAX_CARDS por vez. Quantos vão ser?"
            asked != null && asked >= REI_MAX_CARDS ->
                "Consigo sim, $REI_MAX_CARDS é meu máximo por vez$sourceText. De qual gênero?"
            asked != null ->
                "Consigo sim — e mais: vou de 1 até $REI_MAX_CARDS por vez, o padrão é $REI_DEFAULT_CARDS. Quer os $asked de qual gênero?"
            else ->
                "Até $REI_MAX_CARDS por vez$sourceText — normalmente separo $REI_DEFAULT_CARDS. Fala um gênero que eu já mando."
        }
        return ReiIaReply(
            text,
            chips = listOf("Recomenda 5 romances no AniList", "Recomenda um anime da minha biblioteca"),
            context = ctx.copy(
                intent = "limit", source = source,
                pendingQuantity = asked?.takeIf { it > 0 }?.coerceAtMost(REI_MAX_CARDS),
            ),
        )
    }

    private suspend fun continuationReply(
        q: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply? {
        val ctx = session.context
        val tokens = q.split(" ").filter { it.isNotBlank() }
        val qty = parseQuantity(q)
        val hasCardsHistory = session.history.any { it.cards.isNotEmpty() }
        // Gênero negado: "romance nao" / "sem romance" / "nao quero acao,
        // comedia" — nunca repete o gênero rejeitado.
        val negGenre = avoidedGenre(q) ?: genreOf(q)?.takeIf {
            Regex("""\b(romance|comedia|acao|drama|fantasia|terror|aventura|misterio|suspense) (nao|nunca)\b""").containsMatchIn(q)
        }
        if (negGenre != null && tokens.size <= 8 &&
            (ctx.intent == "recommend" || hasCardsHistory) &&
            !containsAny(q, "recomenda")
        ) {
            val wanted = genreOf(q)?.takeIf { it != negGenre }
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                genre = wanted,
                source = sourceOf(q) ?: ctx.source,
                seedTitle = null,
                shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                trending = ctx.trending, excludeShown = true, avoidGenre = negGenre,
            )
        }
        // Recusa solta após recomendação: encerra, não separa mais cards.
        if (q in setOf("nao", "nao quero", "agora nao", "para", "chega", "deixa", "nao precisa", "nao obrigado", "nao valeu") &&
            (ctx.intent == "recommend" || hasCardsHistory)
        ) {
            val lastText = session.history.lastOrNull { !it.fromUser }?.text.orEmpty()
            if ("Enquanto isso, da sua biblioteca" in lastText) {
                return synthesizeRecommend(
                    personality, session, memories, memoryEnabled,
                    quantity = ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                    genre = ctx.genre, source = "anilist", seedTitle = ctx.seedTitle,
                    shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                    trending = ctx.trending, excludeShown = false,
                )
            }
            return ReiIaReply(
                "Beleza, paro por aqui. Se quiser de fora da biblioteca ou outro gênero, é só falar.",
                chips = defaultChips(),
                context = ctx.copy(pendingQuantity = null),
            )
        }
        // Número solto: "5" / "cinco" / "so 3" = quantidade do próximo lote.
        val bareQty = q.toIntOrNull() ?: mapOf(
            "um" to 1, "dois" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5,
            "seis" to 6, "sete" to 7, "oito" to 8,
        )[q] ?: qty?.takeIf { tokens.size <= 4 }
            ?: Regex("""\b(\d+)\b""").find(q)?.groupValues?.get(1)?.toIntOrNull()
                ?.takeIf { tokens.size <= 4 }
        if (bareQty != null && tokens.size <= 4 &&
            (ctx.intent == "recommend" || ctx.intent == "limit" ||
                (hasCardsHistory && ctx.intent != "community")) &&
            genreOf(q) == null
        ) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = bareQty.coerceIn(1, REI_MAX_CARDS),
                genre = ctx.genre,
                source = sourceOf(q) ?: ctx.source ?: "anilist",
                seedTitle = ctx.seedTitle, shortOnly = ctx.shortOnly,
                longOnly = ctx.longOnly, trending = ctx.trending,
                excludeShown = ctx.intent == "recommend",
            )
        }
        // "mais no anilist" / "outros da biblioteca" / "quero mais": fonte da frase vence.
        if (tokens.size <= 8 && Regex("""^(me )?(manda |mostra |quero |separa )?(mais|outros|outras)\b""").containsMatchIn(q) &&
            ctx.intent != "community" &&
            (ctx.intent == "recommend" || hasCardsHistory)
        ) {
            val src = sourceOf(q) ?: ctx.source
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                genre = genreOf(q) ?: ctx.genre, source = src,
                seedTitle = if (genreOf(q) != null) null else ctx.seedTitle,
                shortOnly = ctx.shortOnly || "curt" in q,
                longOnly = ctx.longOnly || "longo" in q,
                trending = ctx.trending || containsAny(q, "popular", "em alta"),
                excludeShown = true,
            )
        }
        // Adjetivos soltos: curtinho/longo/engraçado/popular agem no contexto.
        if (tokens.size <= 4 && (ctx.intent == "recommend" || hasCardsHistory) &&
            containsAny(q, "curtinho", "curtinha", "bem curto", "longo", "longa", "engracado", "divertido", "popular", "bem avaliado", "em alta")
        ) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                genre = if (containsAny(q, "engracado", "divertido")) "Comedy" else ctx.genre,
                source = ctx.source, seedTitle = ctx.seedTitle,
                shortOnly = ctx.shortOnly || containsAny(q, "curtinho", "curtinha", "bem curto"),
                longOnly = ctx.longOnly || containsAny(q, "longo", "longa"),
                trending = ctx.trending || containsAny(q, "popular", "em alta", "bem avaliado"),
                excludeShown = true,
            )
        }
        // Ordinal após cards: "o primeiro" / "o segundo" abre detalhes dele.
        if (tokens.size <= 3 && !containsAny(q, "temporada", "episodio")) {
            val ordinal = when {
                containsAny(q, "primeiro", "primeira") -> 0
                containsAny(q, "segundo", "segunda") -> 1
                containsAny(q, "terceiro", "terceira") -> 2
                containsAny(q, "quarto", "quarta") -> 3
                containsAny(q, "quinto", "quinta") -> 4
                containsAny(q, "sexto", "sexta") -> 5
                containsAny(q, "setimo", "setima") -> 6
                containsAny(q, "oitavo", "oitava") -> 7
                else -> null
            }
            // Cadeia de ordinais: detalhes devolvem 1 card e não apagam
            // a lista original ("o segundo" -> "e o terceiro?").
            val lastCards = session.history.asReversed()
                .firstOrNull { it.cards.size > 1 }?.cards
                ?: session.history.lastOrNull { it.cards.isNotEmpty() }?.cards.orEmpty()
            val chosen = if (containsAny(q, "penultimo", "penultima")) lastCards.getOrNull(lastCards.size - 2)
                else if (containsAny(q, "ultimo", "ultima")) lastCards.lastOrNull()
                else ordinal?.let { lastCards.getOrNull(it) }
            if (chosen != null) {
                return if (chosen.animeId > 0) detailsReply(chosen.animeId)
                else ReiIaReply(
                    "Esse é o ${chosen.title}" + (chosen.year?.let { " ($it)" } ?: "") +
                        ". Toca no card dele aqui em cima que eu abro os detalhes com sinopse e personagens.",
                    cards = listOf(chosen),
                    chips = defaultChips(),
                )
            }
        }
        // Negação encadeada: "nao, romance nao. outra coisa" / "e sem ser do anilist"
        if (ctx.intent == "recommend" && tokens.size <= 8 &&
            (containsAny(q, "outra coisa", "sem ser do anilist", "sem anilist", "nao do anilist") ||
                (q.startsWith("nao") && genreOf(q) != null))
        ) {
            val newSource = if (containsAny(q, "anilist")) "library" else ctx.source
            val negatedGenre = genreOf(q)
            val genre = if (negatedGenre != null && negatedGenre == ctx.genre) null else ctx.genre
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = ctx.lastQuantity ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
                genre = genre, source = newSource, seedTitle = if (genre == null) null else ctx.seedTitle,
                shortOnly = ctx.shortOnly, longOnly = ctx.longOnly, trending = ctx.trending,
                excludeShown = true, avoidGenre = negatedGenre,
            )
        }
        // "troca pra comédia" / "muda pra romance": troca o gênero e age.
        if (tokens.size <= 5 && containsAny(q, "troca", "muda", "trocar", "mudar") &&
            genreOf(q) != null && (ctx.intent == "recommend" || hasCardsHistory)
        ) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                genre = genreOf(q), source = ctx.source, seedTitle = null,
                shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                trending = false, excludeShown = true,
            )
        }
        // Troca de fonte elíptica — frase curta do usuário É a instrução:
        // "de fora da biblioteca" = pesquisar no AniList, sem perguntar de
        // volta (caso Reinan 2026-12-21 21:31). Negação de uma fonte é
        // pedido da outra.
        val shortPhrase = (tokens.size <= 8 || containsAny(q, "sem ser da minha biblioteca")) &&
            !Regex("""^(quantos|quantas|qual|quais|tem|o que|quem|quando|onde)\b""").containsMatchIn(q)
        val wantsOutside = shortPhrase && (
            containsAny(
                q, "fora da biblioteca", "fora da minha biblioteca", "fora dela",
                "de fora", "fora dai", "externo", "de fora mesmo",
                "nao quero da biblioteca", "nao quero da minha biblioteca",
                "sem ser da biblioteca", "nada da biblioteca", "nao da biblioteca",
                "que eu nao tenho", "que nao tenho", "novos para mim", "novidade",
            ) || q in setOf("no anilist", "e no anilist", "anilist", "do anilist", "e do anilist", "pelo anilist", "busca no anilist", "pesquisa no anilist", "procura no anilist") ||
                containsAny(q, "no anilist mais", "anilist mais")
            ) && !containsAny(q, "nao do anilist", "nao no anilist", "sem anilist", "nada de anilist")
        val wantsInside = shortPhrase && (
            containsAny(q, "fora do anilist", "fora do catalogo") || !wantsOutside && (
            q in setOf(
                "e da biblioteca", "da biblioteca", "na biblioteca", "e na biblioteca",
                "da minha biblioteca", "e da minha biblioteca", "so da biblioteca",
                "de dentro", "de dentro da biblioteca", "os que eu tenho",
                "que eu ja tenho", "da minha mesmo", "so os meus",
            ) || containsAny(
                q, "nao quero do anilist", "sem ser do anilist", "nada de anilist",
                "nao do anilist", "nao no anilist", "sem anilist",
            )))
        val sourceSwitch = when {
            containsAny(q, "fora do anilist", "fora do catalogo") && shortPhrase -> "library"
            wantsOutside -> "anilist"
            wantsInside -> "library"
            else -> null
        }
        if (sourceSwitch != null) {
            if (ctx.intent == "limit") {
                return limitReply(if (sourceSwitch == "anilist") "limite no anilist" else "limite da biblioteca", ctx)
            }
            if (ctx.intent == "recommend" || session.history.isNotEmpty()) {
                // Contexto pode ter se perdido num fallback antigo: o gênero
                // sai da última pergunta do usuário e a gente age, sem
                // devolver pergunta de esclarecimento.
                val historyGenre = userQuestions(session).takeLast(2).asReversed()
                    .firstNotNullOfOrNull { genreOf(normalizeInformal(it)) }
                return synthesizeRecommend(
                    personality, session, memories, memoryEnabled,
                    quantity = qty ?: ctx.lastQuantity ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
                    genre = genreOf(q) ?: ctx.genre ?: historyGenre,
                    source = sourceSwitch,
                    seedTitle = if (genreOf(q) != null) null else ctx.seedTitle,
                    shortOnly = ctx.shortOnly || "curt" in q, longOnly = ctx.longOnly,
                    trending = ctx.trending,
                    excludeShown = "mais" in q || ctx.source == sourceSwitch,
                )
            }
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
                genre = genreOf(q), source = sourceSwitch, seedTitle = null,
                shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                trending = ctx.trending, excludeShown = false,
            )
        }
        // "mais / outros / mais um / me manda mais 5 / mais curtinhos"
        val isMore = q in setOf("mais", "outros", "outras", "continua", "mais um", "mais uma", "outros parecidos", "mais parecidos", "mais curtinhos", "mais curtinho") ||
            Regex("""^(me )?(manda |mostra )?mais( \d+| um| uma)?$""").matches(q) ||
            Regex("""^mais (\d+|um|uma|dois|tres|quatro|cinco|seis|sete|oito)$""").matches(q)
        if (isMore) {
            val pendingMixed = ctx.pendingRequest?.takeIf {
                it.startsWith("recomenda ") &&
                    (it.contains("biblioteca") || it.contains("anilist"))
            }
            if (pendingMixed != null) {
                return replyDispatch(
                    pendingMixed, personality,
                    session.copy(context = ctx.copy(pendingRequest = null, excludeShownNext = true)),
                    memories, memoryEnabled,
                )
            }
            if (ctx.intent != "recommend") {
                val historyGenre = userQuestions(session).takeLast(2).asReversed()
                    .firstNotNullOfOrNull { genreOf(normalizeInformal(it)) }
                if (historyGenre != null || session.history.any { it.cards.isNotEmpty() }) {
                    return synthesizeRecommend(
                        personality, session, memories, memoryEnabled,
                        quantity = qty ?: ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                        genre = historyGenre, source = ctx.source ?: "anilist",
                        seedTitle = ctx.seedTitle, shortOnly = ctx.shortOnly,
                        longOnly = ctx.longOnly, trending = ctx.trending,
                        excludeShown = true,
                    )
                }
                return ReiIaReply(
                    "Mais do quê? Me fala um gênero ou uma fonte — tipo “mais romances do AniList” " +
                        "ou “mais da minha biblioteca” — que eu separo na hora.",
                    chips = listOf("Recomenda um romance no AniList", "Recomenda um anime da minha biblioteca"),
                )
            }
            val n = when {
                q == "mais um" || q == "mais uma" -> 1
                qty != null -> qty.coerceIn(1, REI_MAX_CARDS)
                else -> ctx.lastQuantity ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS
            }
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = n, genre = ctx.genre, source = ctx.source, seedTitle = ctx.seedTitle,
                shortOnly = ctx.shortOnly || "curtinh" in q, longOnly = ctx.longOnly,
                trending = ctx.trending, excludeShown = true,
            )
        }
        // "tenta de novo / tenta ai / de novo": reexecuta o pedido pendente.
        if (ctx.intent == "recommend" && tokens.size <= 5 && containsAny(
                q, "tenta de novo", "tenta ai", "tenta novamente", "de novo", "denovo",
                "pesquisa de novo", "busca de novo",
            )
        ) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                genre = ctx.genre, source = ctx.source ?: "anilist",
                seedTitle = ctx.seedTitle, shortOnly = ctx.shortOnly,
                longOnly = ctx.longOnly, trending = ctx.trending,
                excludeShown = false,
            )
        }
        // Rejeição curta: "esse nao", "nao gostei", "outro" = separa outros.
        if (ctx.intent == "recommend" && tokens.size <= 5 && containsAny(
                q, "esse nao", "essa nao", "nao gostei", "nao curti", "outro", "outra",
                "troca esses", "muda esses", "nao quero esses", "esses nao",
                "nenhum desses", "nenhuma dessas", "nenhum",
            ) && !containsAny(q, "outro genero", "outra coisa")
        ) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: if (containsAny(q, "nenhum", "nenhuma", "esses", "essas"))
                    ctx.lastQuantity ?: REI_DEFAULT_CARDS else 1,
                genre = genreOf(q) ?: ctx.genre, source = ctx.source,
                seedTitle = if (genreOf(q) != null) null else ctx.seedTitle,
                shortOnly = ctx.shortOnly, longOnly = ctx.longOnly, trending = ctx.trending,
                excludeShown = true,
            )
        }
        // "outro gênero / troca o gênero": gira para um gênero diferente e age.
        if (ctx.intent == "recommend" && tokens.size <= 6 &&
            containsAny(q, "outro genero", "troca o genero", "troca de genero", "muda o genero", "genero diferente")
        ) {
            val rotation = listOf("Romance", "Comedy", "Action", "Fantasy", "Adventure", "Drama")
            val nextGenre = genreOf(q)?.takeIf { it != ctx.genre }
                ?: rotation.firstOrNull { it != ctx.genre } ?: "Comedy"
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                genre = nextGenre, source = ctx.source, seedTitle = null,
                shortOnly = ctx.shortOnly, longOnly = ctx.longOnly, trending = false,
                excludeShown = true,
            )
        }
        // Resposta curta a oferta pendente / "manda 8 mesmo então" / "manda os 5"
        val shortAffirm = q in setOf("sim", "pode", "manda", "quero", "isso", "pode mandar", "manda ai", "quero sim")
        val mandaQty = Regex("""^manda( os| as)? (\d+|um|uma|dois|tres|quatro|cinco|seis|sete|oito)( mesmo)?( entao)?$""").matches(q) ||
            Regex("""^manda (\d+) mesmo entao$""").matches(q)
        if ((shortAffirm || mandaQty) && (ctx.intent == "limit" || ctx.pendingQuantity != null)) {
            val n = qty ?: ctx.pendingQuantity ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = n, genre = ctx.genre, source = ctx.source ?: "anilist",
                seedTitle = null, shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                trending = ctx.trending, excludeShown = false,
            )
        }
        if (shortAffirm && ctx.intent == "recommend") {
            val lastText = session.history.lastOrNull { !it.fromUser }?.text.orEmpty()
            val offeredSource = when {
                containsAny(lastText, "Quer uma recomendação do AniList", "procure parecidos no AniList") -> "anilist"
                containsAny(lastText, "Quer uma recomendação da sua biblioteca") -> "library"
                else -> ctx.source
            }
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = ctx.lastQuantity ?: REI_DEFAULT_CARDS,
                genre = ctx.genre, source = offeredSource, seedTitle = ctx.seedTitle,
                shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                trending = ctx.trending, excludeShown = offeredSource == ctx.source,
            )
        }
        if (q in setOf("nao", "nao quero", "agora nao") && ctx.intent == "limit") {
            return ReiIaReply(
                "Beleza, sem recomendação por agora. Quando quiser, é só pedir o gênero e o número, de 1 até $REI_MAX_CARDS.",
                chips = defaultChips(),
                context = ctx.copy(pendingQuantity = null),
            )
        }
        if (q in setOf("so um", "so um por favor", "so uma", "apenas um", "so 1", "so um anime")) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = 1, genre = ctx.genre, source = ctx.source ?: "anilist",
                seedTitle = ctx.seedTitle, shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                trending = ctx.trending, excludeShown = ctx.intent == "recommend",
            )
        }
        // Gênero curto após saudação/oferta: "romance" / "um romance entao"
        val g = genreOf(q)
        if (g != null && tokens.size <= 4 && containsAny(q, "entao", "pode ser") &&
            !containsAny(q, "recomenda", "biblioteca")
        ) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = qty ?: ctx.lastQuantity ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
                genre = g,
                source = when {
                    containsAny(q, "biblioteca") && !containsAny(q, "fora") -> "library"
                    containsAny(q, "anilist", "fora") -> "anilist"
                    else -> ctx.source ?: "anilist"
                },
                seedTitle = null,
                shortOnly = ctx.shortOnly || "curt" in q, longOnly = ctx.longOnly,
                trending = false, excludeShown = true,
            )
        }
        return null
    }

    private suspend fun synthesizeRecommend(
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
        quantity: Int,
        genre: String?,
        source: String?,
        seedTitle: String?,
        shortOnly: Boolean,
        longOnly: Boolean,
        trending: Boolean,
        excludeShown: Boolean,
        avoidGenre: String? = null,
        bemAvaliado: Boolean = false,
    ): ReiIaReply {
        val genrePtName = genre?.let { genrePt(it) }
        val request = buildString {
            append("recomenda ").append(quantity).append(" animes")
            if (seedTitle != null) append(" parecido com ").append(seedTitle)
            else if (genrePtName != null) append(" de ").append(genrePtName)
            if (trending) append(" em alta")
            if (bemAvaliado) append(" bem avaliados")
            if (shortOnly) append(" curtinho")
            if (longOnly) append(" longo")
            when (source) {
                "library" -> append(" da minha biblioteca")
                "anilist" -> append(" no anilist")
            }
            val avoids = (listOfNotNull(avoidGenre) + session.context.avoidGenres)
                .filter { it != genre }.distinct()
            avoids.forEach { append(" sem ").append(genrePt(it)) }
        }
        val nextSession = session.copy(
            context = session.context.copy(excludeShownNext = excludeShown, pendingSlot = null),
        )
        return replyInternal(request, personality, nextSession, memories, memoryEnabled)
    }


    /** Últimas mensagens do usuário (sem correções/meta), mais recente primeiro. */
    private fun userQuestions(session: ReiIaSession): List<String> =
        session.history.filter { it.fromUser }.map { it.text.trim() }
            .filter { it.isNotBlank() && !it.startsWith("[trecho") }

    private fun assistantTexts(session: ReiIaSession): List<String> =
        session.history.filter { !it.fromUser }.map { it.text.trim() }.filter { it.isNotBlank() }

    /**
     * Correção de palavra digitada: "foi no lugar de remover é recomendar",
     * "não é remover, é recomendar", "troca remover por recomendar",
     * "quis dizer recomendar". Reescreve a pergunta anterior do usuário com
     * a palavra certa para ela ser respondida — não executa outra coisa.
     */
    private fun wordSwapCorrection(q: String, session: ReiIaSession): String? {
        val patterns = listOf(
            Regex("""(?:foi )?no lugar de (\w+) (?:e|era) (\w+)"""),
            Regex("""nao e (\w+)[, ]+e (\w+)"""),
            Regex("""troca (\w+) por (\w+)"""),
            Regex("""em vez de (\w+) (?:e|era) (\w+)"""),
            Regex("""onde (?:eu )?(?:falei|escrevi) (\w+) (?:e|era) (\w+)"""),
        )
        for (pattern in patterns) {
            val m = pattern.find(q) ?: continue
            val wrong = m.groupValues[1]
            val right = m.groupValues[2]
            if (wrong == right) continue
            val previous = userQuestions(session).lastOrNull {
                val n = normalizeInformal(it)
                Regex("""\b$wrong\b""").containsMatchIn(n)
            } ?: continue
            return normalizeInformal(previous).replace(Regex("""\b$wrong\b"""), right)
        }
        // "quis dizer recomendar" / "era recomendar" com uma palavra só:
        // troca o verbo parecido da pergunta anterior.
        val single = Regex("""^(?:quis dizer|era|corrigindo:?|falei errado,? era) (\w+)$""").find(q)
        if (single != null) {
            val right = single.groupValues[1]
            val previous = userQuestions(session).lastOrNull() ?: return null
            val prevNorm = normalizeInformal(previous)
            if (Regex("""\b$right\b""").containsMatchIn(prevNorm)) return prevNorm
            val verb = prevNorm.split(" ").firstOrNull { token ->
                token.length >= 5 && token != right &&
                    (token.commonPrefixWith(right).length >= 3)
            } ?: return null
            return prevNorm.replace(Regex("""\b$verb\b"""), right)
        }
        return null
    }

    /** Resumo curto de uma pergunta do usuário, nas palavras dele. */
    private fun summarizeQuestion(raw: String): String {
        val q = normalizeInformal(raw)
        return when {
            isMetaQuestion(q) || containsAny(q, "quantos", "ate quanto") &&
                containsAny(q, "recomend", "remover", "por vez") ->
                "até quantos animes eu consigo recomendar por vez"
            containsAny(q, "lugares", "baixar", "abaixar") ->
                "os lugares para baixar anime"
            containsAny(q, "quem e voce", "oque e voce", "o que e voce") ->
                "quem eu sou"
            containsAny(q, "estilo de", "que nem", "parecido") ->
                "uma recomendação de anime parecido" +
                    (extractTitle(q)?.let { " com $it" } ?: "")
            genreOf(q) != null && containsAny(q, "recomend", "indica", "queria", "quero") ->
                "uma recomendação de ${genrePt(genreOf(q)!!)}"
            containsAny(q, "recomend", "indica") -> "uma recomendação de anime"
            containsAny(q, "quantos animes eu tenho", "quantos animes") ->
                "quantos animes você tem na biblioteca"
            containsAny(q, "onde parei", "estava assistindo") ->
                "onde você parou de assistir"
            containsAny(q, "favoritos", "minha lista") -> "seus favoritos"
            containsAny(q, "conquista", "colecionador") -> "suas conquistas"
            containsAny(q, "lembra que", "guarda que", "anota que") ->
                "guardar um fato na minha memória"
            containsAny(q, "memoria", "salva coisas", "guardar") ->
                "minha memória com sua autorização"
            containsAny(q, "sem internet", "offline", "sem conexao") ->
                "se eu consigo responder sem internet"
            containsAny(q, "internet") -> "se eu consigo pesquisar na internet"
            containsAny(q, "o que voce pode fazer", "o que voce faz") ->
                "o que eu consigo fazer"
            else -> "“" + raw.trim().trimEnd('?', '.').take(90) + "”"
        }
    }

    /**
     * Memória de conversa: meta-perguntas respondidas com o histórico real,
     * estilo Nyx. Nunca cai no genérico.
     */
    private fun metaMemoryReply(q: String, session: ReiIaSession): ReiIaReply? {
        // "resume esse tópico/reviews", "repete a nota", "voltando, qual a
        // nota": objeto de conteúdo manda — meta só com objeto conversacional.
        if (containsAny(q, "resume", "resumo", "repete", "voltando", "volta pra", "volta para") &&
            containsAny(
                q, "topico", "review", "reviews", "forum", "nota", "discussao",
                "discussoes", "feed", "comunidade", "recomenda", "romance",
                "comedia", "acao", "episodio",
            ) && !containsAny(q, "conversa", "o que voce disse", "o que voce falou")
        ) return null
        val questions = userQuestions(session)
        val answers = assistantTexts(session)
        val lastQuestion = questions.lastOrNull()
        val substantive = questions.lastOrNull {
            val n = normalizeInformal(it)
            !containsAny(
                n, "no lugar de", "lembrar do que", "o que eu perguntei",
                "falei errado", "quis dizer",
            ) && n.split(" ").size >= 3
        } ?: lastQuestion

        if (containsAny(q, "voce disse ate", "voce falou ate", "disse que era ate") &&
            (parseQuantity(q) ?: 0) > REI_MAX_CARDS
        ) {
            return ReiIaReply(
                "Não foi isso não: eu disse que consigo recomendar até $REI_MAX_CARDS animes por vez " +
                    "(normalmente separo $REI_DEFAULT_CARDS). Quer que eu separe $REI_MAX_CARDS agora?",
                chips = defaultChips(),
                context = session.context.copy(intent = "limit", pendingQuantity = REI_MAX_CARDS),
            )
        }
        if (containsAny(q, "penultima", "pergunta anterior", "antes dessa", "antes disso",
                "o que eu falei antes", "o que eu perguntei antes")) {
            val penultimate = questions.dropLast(1).lastOrNull()
                ?: return ReiIaReply(
                    "Antes dessa, você ainda não tinha me perguntado outra coisa nesta conversa.",
                    chips = defaultChips(),
                )
            return ReiIaReply(
                "Antes, você perguntou sobre " + summarizeQuestion(penultimate) + ": “" +
                    penultimate.trim().take(120) + "”",
                chips = defaultChips(),
            )
        }
        val asksRecall = containsAny(
            q, "lembrar do que perguntei", "lembra do que perguntei",
            "lembra o que eu perguntei", "lembrar o que eu perguntei",
            "o que eu perguntei", "o que eu te perguntei", "minha pergunta",
            "o que eu falei", "o que eu disse", "voce lembra", "consegue se lembrar",
            "consegue lembrar", "se lembra", "lembra de mim",
        ) && !containsAny(q, "lembra que", "guarda que", "anota que") &&
            !containsAny(q, "responde minha", "responde o que", "nao respondeu") &&
            !("de mim" in q && "o que eu perguntei" !in q)
        if (asksRecall) {
            if (substantive == null) {
                return ReiIaReply(
                    "Lembro sim! Só que a gente ainda não conversou quase nada por aqui — " +
                        "me faz uma pergunta, tipo uma recomendação ou algo da sua biblioteca, " +
                        "que eu guardo o fio da conversa.",
                    chips = defaultChips(),
                )
            }
            val summary = summarizeQuestion(substantive)
            val limitAnswer = when {
                summary.startsWith("até quantos") ->
                    " Posso recomendar até $REI_MAX_CARDS animes de uma vez só " +
                        "(normalmente separo $REI_DEFAULT_CARDS). Fala um gênero que eu já mando."
                "sem internet" in summary ->
                    " E a resposta é: consigo sim — respondo e recomendo da sua " +
                        "biblioteca mesmo sem internet; só a busca no AniList precisa de conexão."
                summary.startsWith("minha memória") ->
                    " E sim: guardo um fato seu só com a sua confirmação, aqui neste aparelho."
                else -> ""
            }
            val apologetic = containsAny(q, "falei errado", "me confundi", "desculpa")
            return ReiIaReply(
                if (apologetic) "Desculpa, me confundi! Você perguntou $summary." + limitAnswer
                else "Você perguntou $summary." + limitAnswer,
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "repete o que eu", "repete minha pergunta", "o que eu disse exatamente",
                "fala de novo o que eu",
            ) && substantive != null
        ) {
            return ReiIaReply(
                "Você disse: \u201c" + substantive.trim().take(300) + "\u201d",
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "o que voce disse", "o que voce respondeu", "o que voce falou",
                "repete", "repete ai", "fala de novo", "diz de novo",
            )
        ) {
            val last = answers.lastOrNull()
                ?: return ReiIaReply(
                    "Ainda não respondi nada nesta conversa. Me pergunta alguma coisa que eu respondo — " +
                        "e lembro do que a gente conversou.",
                    chips = defaultChips(),
                )
            return ReiIaReply(
                "Claro! Eu disse: “" + last.take(500) + "”",
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "resume", "resumo da conversa", "nossa conversa",
                "do que a gente tava falando", "do que estavamos falando",
                "do que a gente falou", "sobre o que falamos", "o que conversamos",
            )
        ) {
            if (questions.isEmpty()) {
                return ReiIaReply(
                    "A gente ainda não conversou quase nada. Quer começar pedindo uma recomendação " +
                        "ou olhando sua biblioteca?",
                    chips = defaultChips(),
                )
            }
            val topics = questions.map { summarizeQuestion(it) }.distinct().takeLast(4)
            val cards = session.history.flatMap { it.cards }.map { it.title }.distinct().takeLast(6)
            return ReiIaReply(
                "A gente falou de: " + topics.joinToString("; ") + "." +
                    (if (cards.isNotEmpty())
                        "\nAnimes que apareceram aqui: " + cards.joinToString(", ") + "." else "") +
                    "\nQuer continuar de onde a gente parou?",
                chips = defaultChips(),
            )
        }
        if (containsAny(q, "primeira pergunta", "primeira coisa que perguntei")) {
            val first = questions.firstOrNull()
                ?: return ReiIaReply("Você ainda não me perguntou nada nesta conversa.", chips = defaultChips())
            return ReiIaReply(
                "Sua primeira pergunta foi sobre " + summarizeQuestion(first) + ": “" +
                    first.trim().take(120) + "”",
                chips = defaultChips(),
            )
        }
        if (containsAny(q, "voltando", "volta pra", "volta para") && substantive != null) {
            return ReiIaReply(
                "Beleza! Quer que eu continue de onde a gente parou?",
                chips = defaultChips(),
            )
        }
        return null
    }

    private fun correctionRest(q: String, session: ReiIaSession): String? {
        val markers = listOf(
            "eu perguntei se", "perguntei se", "perguntei foi",
            "foi isso que perguntei", "voce nao respondeu minha pergunta",
            "nao respondeu minha pergunta", "voce nao respondeu",
            "nao respondeu", "responde minha pergunta",
            "responde o que eu perguntei", "responde o que perguntei",
            "eu perguntei", "nao foi isso", "voce entendeu errado", "entendeu errado",
            "nao e isso que eu", "eu fiz uma pergunta", "fiz uma pergunta",
            "nao era isso", "eu quis dizer", "quis dizer", "falei errado", "escrevi errado", "digitei errado",
            "perguntei outra coisa", "voce errou", "errou feio", "nao foi o que eu perguntei",
            "nao foi o que eu falei", "eu falei outra coisa",
        )
        val hasLaughterNo = Regex("""^nao( k+| haha+| rs+)+\b""").containsMatchIn(q)
        if (!hasLaughterNo && markers.none { it in q }) return null
        val markerAtStart = markers.any { q.startsWith(it) } || hasLaughterNo ||
            q.startsWith("tipo ") || q.startsWith("nao ")
        if (!markerAtStart && containsAny(q, "ontem", "hoje quero", "agora quero")) return null
        var rest = q
        rest = rest.replace(Regex("""^nao( k+| haha+| rs+)+ ?"""), "")
        for (m in markers) rest = rest.replace(m, " ")
        rest = rest.replace(Regex("""\s+"""), " ").trim()
            .removePrefix("tipo ").removePrefix("os ").trim()
        if (rest in setOf("", "voce", "eu", "isso", "aquilo", "outra coisa",
                "que eu perguntei", "que eu falei", "o que eu perguntei",
                "o que eu falei", "que eu tinha perguntado", "de novo") &&
            containsAny(q, "responde minha pergunta", "responde o que",
                "foi isso que perguntei", "eu fiz uma pergunta", "fiz uma pergunta",
                "nao respondeu", "nao foi isso", "entendeu errado", "nao e isso",
                "perguntei outra coisa")) {
            // Pula reclamações repetidas: reprocessar a própria bronca
            // recursaria sem fim. Vale a última pergunta de verdade.
            return userQuestions(session).lastOrNull {
                val n = normalizeInformal(it)
                !containsAny(
                    n, "nao respondeu", "responde minha pergunta",
                    "responde o que", "perguntei se", "foi isso que perguntei",
                    "eu fiz uma pergunta", "fiz uma pergunta",
                )
            }?.let { normalizeInformal(it) } ?: rest
        }
        // "os lugares pra eu abaixar nao os animes da biblioteca" precisa
        // manter a pergunta de lugares: reconstrói se sobrou só o objeto.
        if (containsAny(rest, "lugares", "lugar") && containsAny(rest, "baixar", "abaixar")) {
            return "quais lugares voce recomenda pra baixar"
        }
        return rest
    }

    private fun isMetaQuestion(q: String): Boolean {
        val hasRec = Regex("""recomend\w*|indic\w*|suger\w*""").containsMatchIn(q)
        val limitFrame = containsAny(
            q, "ate quantos", "ate quanto", "quantos por vez", "quanto por vez",
            "qual o limite", "qual e o limite", "seu limite", "meu limite",
            "por vez", "no maximo voce", "maximo por vez", "por que so", "porque so",
        )
        val knowFrame = containsAny(
            q, "quero saber", "so quero saber", "so uma duvida", "so perguntei",
        )
        val capFrame = containsAny(
            q, "voce consegue", "voce pode", "voce sabe", "consegue recomendar",
            "pode recomendar", "se eu pedir", "da para voce",
        )
        if (containsAny(q, "nao quero recomendacao", "sem recomendacao") && limitFrame) return true
        if (hasRec && (limitFrame || knowFrame)) return true
        if (limitFrame && containsAny(q, "anime", "recomend")) return true
        // "voce consegue recomendar 5 animes?" é pergunta; com objeto concreto
        // (gênero/semente/fonte/curto) é pedido educado e executa.
        if (containsAny(q, "se eu pedir") && containsAny(q, "manda", "recomend", "mostra")) return true
        if (capFrame && hasRec) {
            // Capacidade genérica ("dá pra recomendar da minha biblioteca?",
            // "sabe recomendar parecido com outro?") não executa; pedido
            // educado com gênero/semente nomeada executa.
            val genericObject = containsAny(q, "parecido com outro", "parecida com outro") ||
                (containsAny(q, "da minha biblioteca", "no anilist") && genreOf(q) == null &&
                    !containsAny(q, "agora", "entao"))
            val concrete = !genericObject && (genreOf(q) != null || containsAny(
                q, "estilo de", "que nem", "em alta",
            ))
            if (!concrete) return true
        }
        if (Regex("""^consegue \d+ entao$""").matches(q)) return true
        return false
    }

    private fun parseQuantity(q: String): Int? {
        if (containsAny(q, "todos os animes", "todas as opcoes", "todos do anilist")) return 99
        val words = mapOf(
            "zero" to 0, "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3,
            "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8,
            "nove" to 9, "dez" to 10, "onze" to 11, "doze" to 12, "quinze" to 15,
            "vinte" to 20, "cem" to 100, "mil" to 1000,
        )
        if ("meia duzia" in q) return 6
        if ("duzia" in q) return 12
        Regex("""\bvinte e (um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito|nove)\b""")
            .find(q)?.let { return 20 + (words[it.groupValues[1]] ?: 0) }
        Regex("""\b(mais|consegue) (?:uns |umas )?(-?\d+|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito|nove|dez)\b""").find(q)
            ?.let { return it.groupValues[2].toIntOrNull() ?: mapOf("um" to 1,"uma" to 1,"dois" to 2,"duas" to 2,"tres" to 3,"quatro" to 4,"cinco" to 5,"seis" to 6,"sete" to 7,"oito" to 8,"nove" to 9,"dez" to 10)[it.groupValues[2]] }
        Regex("""\b(-?\d+|dois|tres|quatro|cinco|seis|sete|oito|nove|dez|vinte) por vez\b""").find(q)
            ?.let { return it.groupValues[1].toIntOrNull() ?: mapOf("dois" to 2,"tres" to 3,"quatro" to 4,"cinco" to 5,"seis" to 6,"sete" to 7,"oito" to 8,"nove" to 9,"dez" to 10,"vinte" to 20)[it.groupValues[1]] }
        val num = """(-?\d+|zero|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito|nove|dez|onze|doze|quinze|vinte|cem|mil)"""
        // "uns 5 de fora" / "umas 4 comedias": uns/umas + N é quantidade.
        Regex("""\b(?:uns|umas) $num\b(?! episodios| episodio| temporada| anos)""").find(q)
            ?.let { return it.groupValues[1].toIntOrNull() ?: words[it.groupValues[1]] }
        fun value(s: String): Int? = s.toIntOrNull() ?: words[s]
        // só/apenas/no máximo N
        Regex("""\b(so|apenas|no maximo|maximo) $num\b""").find(q)?.let { return value(it.groupValues[2]) }
        // N + substantivo (não episódios/temporada/anos)
        Regex("""\b$num (animes|anime|opcoes|opcao|recomendacoes|resultados|favoritos|romances|romance|acoes|acao|dramas|drama|comedias|comedia|terror|fantasia|aventura|misterio|misterios|detetive|detetives|suspense|titulos|de romance|de acao|de drama|de comedia|de terror|de fantasia|de aventura)\b""")
            .find(q)?.let { return value(it.groupValues[1]) }
        // verbo + N solto
        Regex("""\b(recomenda|recomendar|mostra|manda|separa|indica|sugere|quero|top|desenrola|arruma) (os |as |uns |umas )?$num\b(?! episodios| episodio| temporada| anos)""")
            .find(q)?.let {
                val v = value(it.groupValues[3])
                // "quero um anime" é artigo, não quantidade.
                if (v == 1 && it.groupValues[3] in setOf("um", "uma")) return@let
                if (v != null && v <= 20) return v
            }
        // "agora 5 de drama" / "5 de romance"
        Regex("""\b$num de (romance|acao|drama|comedia|terror|fantasia|aventura|misterio|suspense|detetive|policial|romantica|romantico|esporte|musica|sobrenatural|ficcao|leve|levinho)\b""")
            .find(q)?.let { return value(it.groupValues[1]) }
        return null
    }

    private suspend fun replyInternal(
        rawQuestion: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
        correctedQ: String? = null,
    ): ReiIaReply {
        val question = rawQuestion.trim().take(1000)
        // B1 do juiz: nunca recalcular sem a correção fuzzy de intenção,
        // senão "recomeda 3 romanse de fora da bibioteca" perde tudo.
        val q = correctedQ ?: ReiIaFuzzy.correctIntentTokens(normalizeInformal(question)).corrected

        if (ReiIaStore.looksSensitive(question)) {
            return ReiIaReply(
                "Isso parece dado sensível (chave, senha ou documento). Não vou guardar esse trecho. " +
                    "Evita colar esse tipo de coisa na conversa, tá?",
                chips = defaultChips(),
            )
        }

        // Memória: só pedido explícito vira proposta confirmável. Nunca automática.
        // Interruptor desligado controla de verdade: nem propõe nem confirma.
        Regex("""^(rei[ ,]+)?(lembra|guarda|anota) que (.+)$""").find(q)?.let { match ->
            val fact = question.substringAfter("que ", "").trim().trimEnd('.').take(200)
            if (fact.length >= 3 && !ReiIaStore.looksSensitive(fact)) {
                if (!memoryEnabled) {
                    return ReiIaReply(
                        "Não consegui guardar isso agora. Me pede de novo que eu " +
                            "peço sua confirmação antes de guardar.",
                        chips = defaultChips(),
                    )
                }
                return ReiIaReply(
                    "Posso guardar isso na minha memória neste aparelho: “$fact”. Confirma?",
                    memoryProposal = fact,
                    chips = listOf("O que você lembra de mim?"),
                )
            }
        }
        if (containsAny(q, "o que voce lembra", "suas memorias", "o que guardou de mim")) {
            return if (memories.isEmpty()) ReiIaReply(
                "Ainda não guardei nada de você. Se quiser, fala “lembra que …” e eu peço sua confirmação antes de guardar.",
                chips = defaultChips(),
            ) else ReiIaReply(
                "O que você confirmou para eu lembrar:\n" +
                    memories.joinToString("\n") { "• $it" },
                chips = defaultChips(),
            )
        }

        // Comunidade também aqui: o desvio de dado sensível pula reply().
        communityReply(q, session)?.let { return it }

        // Pedido de ação: fase 1 é zero ação sobre biblioteca/dados do app.
        if (isActionRequest(q)) {
            val help = knowledge.bestFor(q)
            return ReiIaReply(
                "Isso eu ainda não faço por você, mas te mostro o caminho rapidinho." +
                    (help?.let { " " + it.renderCurto() } ?: ""),
                chips = listOf("O que você pode fazer?", "Quantos animes eu tenho?"),
            )
        }

        // Resolução de ambiguidade pendente.
        if (session.pendingCandidates.isNotEmpty()) {
            resolveCandidate(q, session.pendingCandidates)?.let { chosen ->
                return detailsReply(chosen.animeId)
            }
        }

        // Contexto de sessão: "e quantos faltam?", "e a segunda temporada dele?"
        if (session.focusAnimeId != null && isFollowUp(q)) {
            return detailsReply(session.focusAnimeId, followUp = q)
        }
        // Chip de continuação pode voltar do histórico sem foco na sessão:
        // responde honesto pedindo o anime, nunca cai em "não sei".
        if (session.focusAnimeId == null && extractTitle(q) == null && containsAny(
                q, "quantos faltam", "e o proximo", "temporada dele", "temporada dela",
                "sinopse dele", "sinopse dela",
            )
        ) {
            return ReiIaReply(
                "De qual anime? Me fala o nome, tipo “quantos faltam de Naruto?”, que eu consulto seu progresso.",
                chips = defaultChips(),
            )
        }

        if ((q.split(" ").firstOrNull() in setOf("oi", "ola") || containsAny(q, "bom dia", "boa tarde", "boa noite")) && q.split(" ").size <= 4) {
            return ReiIaReply(
                when (personality) {
                    ReiIaPersonality.DIRETO -> "Oi. Pergunta sobre sua biblioteca, progresso, conquistas ou como usar o ReiAnix."
                    ReiIaPersonality.CRIATIVO -> "Oi! Que tal a gente caçar o próximo anime da sua biblioteca?"
                    ReiIaPersonality.TECNICO -> "Oi. O que você quer consultar?"
                    ReiIaPersonality.AMIGAVEL -> "Oi! Eu sou o Rei. O que você gosta de assistir?"
                },
                chips = defaultChips(),
            )
        }
        if (containsAny(q, "seu nome", "como voce se chama", "como se chama")) {
            return ReiIaReply(
                "Só Rei. Eu sou o Rei, seu assistente aqui no ReiAnix!",
                chips = defaultChips(),
            )
        }
        if (containsAny(q, "voce e humano", "voce e uma pessoa", "voce e de verdade") &&
            !containsAny(q, "inteligencia artificial", "robozinho", "chatbot")
        ) {
            return ReiIaReply(
                "Não sou humano não. Sou o Rei, seu assistente aqui no ReiAnix — mas converso contigo de boa. O que você procura?",
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "voce e uma ia", "voce e um robo", "voce e ia", "voce e robo",
                "voce e uma inteligencia artificial", "voce e inteligencia artificial",
                "voce e um robozinho", "voce e robozinho", "voce e um bot",
                "voce e bot", "voce e um chatbot", "voce e chatbot",
            )
        ) {
            return ReiIaReply(
                "Sou sim, uma IA — o Rei, assistente do ReiAnix. Te ajudo a achar anime e cuidar da sua biblioteca.",
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "quem e voce", "quem voce e", "seu nome", "como voce se chama",
                "o que voce e", "oque voce e", "o que e voce", "oque e voce",
                "voce e quem", "voce e o que", "quem e vc", "oque vc e", "o que vc e",
                "se apresenta", "se apresente", "apresenta ai", "apresenta voce",
                "me fala quem voce e", "me fala de voce", "fala de voce",
                "quem e o rei", "quem e rei", "o que e o rei", "quem e a anix",
                "quem e a rei ia", "voce e um robo", "voce e uma ia", "voce e humano",
            ) && "reianix" !in q && "pirata" !in q
        ) {
            return ReiIaReply(
                "Eu sou o Rei, seu assistente aqui no ReiAnix! Te ajudo a achar anime, " +
                    "lembrar onde você parou e cuidar da sua biblioteca.",
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "o que o rei pode fazer", "o que a anix pode fazer", "o que a rei ia pode fazer",
                "o que voce pode fazer", "o que voce sabe fazer", "o que voce faz",
                "o que o rei faz", "o que voce consegue fazer", "voce consegue fazer o que",
                "o que sabe fazer", "como voce pode me ajudar", "me ajuda com o que",
                "suas capacidades", "voce sabe tudo", "voce aprende sozinho",
                "e voce consegue fazer o que", "consegue fazer o que",
            )
        ) {
            val querDetalhe = containsAny(
                q, "explica", "detalhe", "detalhes", "tudo que voce", "tudo o que voce",
                "limitac", "o que voce nao", "o que nao consegue", "nao consegue fazer",
            )
            return ReiIaReply(
                if (querDetalhe) {
                    "Eu posso procurar animes na sua biblioteca e no AniList, ver nota, reviews, fórum e feed da comunidade do AniList, recomendar pelo seu gosto, " +
                        "dizer onde você parou, mostrar favoritos, coleções e conquistas, e tirar dúvidas " +
                        "sobre o ReiAnix. Recomendo até $REI_MAX_CARDS animes por vez (normalmente " +
                        "$REI_DEFAULT_CARDS), e tocar num card abre os detalhes dele.\n" +
                        "Eu ainda não abro episódios nem altero sua biblioteca ou ajustes por você — " +
                        "quem toca é você, e eu te mostro o caminho."
                } else {
                    "Consigo te ajudar a achar um anime, ver onde você parou e tirar dúvidas " +
                        "do ReiAnix. O que você procura?"
                },
                chips = defaultChips(),
            )
        }

        // Contas / conversões / hora antes do domínio (são inequívocas).
        mathReply(q)?.let { return it }
        conversionReply(q)?.let { return it }
        timeReply(q)?.let { return it }

        // Conquistas: loadJourney só aqui, sob pergunta explícita.
        if (containsAny(q, "conquista", "colecionador", "meu nivel", "meu xp", "trofeu", "missao", "bingo")) {
            return when (val result = gateway.colecionador()) {
                is AiResult.Ok -> {
                    val c = result.value
                    ReiIaReply(
                        "Você está no nível ${c.level}, com ${c.xp} XP" +
                            (if (c.xpToNext > 0) " (faltam ${c.xpToNext} XP para o próximo nível)" else "") +
                            ".\nConquistas: ${c.unlocked} de ${c.total} desbloqueadas." +
                            (if (c.next.isNotEmpty()) "\nMais perto de desbloquear:\n" +
                                c.next.joinToString("\n") { "• $it" } else "") +
                            "\nEpisódios concluídos: ${c.episodesCompleted} · Animes concluídos: ${c.animesCompleted}.",
                        sourceLabel = "Na sua biblioteca",
                        chips = listOf("O que eu estava assistindo?", "Quantos animes eu tenho?"),
                    )
                }
                is AiResult.Empty -> ReiIaReply(result.message, chips = defaultChips())
                is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
            }
        }

        if ((containsAny(
                q, "quantos animes", "tamanho da biblioteca",
                "quantos favoritos", "quantos assistindo", "minha biblioteca tem",
            ) || ("quantos episodios" in q && containsAny(q, "eu tenho", "na biblioteca", "disponiveis", "no total"))) &&
            extractTitle(q) == null
        ) {
            return when (val result = gateway.contagens()) {
                is AiResult.Ok -> {
                    val c = result.value
                    ReiIaReply(
                        "Na sua biblioteca: ${c.animes} animes, ${c.availableEpisodes} episódios disponíveis, " +
                            "${c.favorites} favoritos e ${c.watching} assistindo." +
                            (if (c.scanInProgress) "\nA varredura está rodando, então esses números ainda podem mudar." else ""),
                        sourceLabel = "Na sua biblioteca",
                        chips = listOf("O que eu estava assistindo?", "Quais são meus favoritos?", "Recomenda um anime da minha biblioteca"),
                    )
                }
                is AiResult.Empty -> ReiIaReply(result.message, chips = defaultChips())
                is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
            }
        }

        if (containsAny(
                q, "estava assistindo", "continuar assistindo", "onde parei", "de onde parei",
                "onde eu tava", "onde eu estava", "onde parei mesmo", "o que eu tava vendo",
                "o que eu estava vendo", "tava assistindo o que", "estava assistindo o que",
                "historico", "assisti recentemente", "ultimos assistidos", "o que assisti",
            ) && extractTitle(q) == null
        ) {
            return when (val result = gateway.continuarEHistorico(parseQuantity(q)?.coerceIn(1, REI_MAX_CARDS) ?: 5)) {
                is AiResult.Ok -> ReiIaReply(
                    "Você parou nestes aqui, é só escolher por onde continuar:",
                    sourceLabel = "Na sua biblioteca",
                    cards = result.value.map { it.card },
                    chips = listOf("Recomenda algo parecido", "Quais são meus favoritos?"),
                    focusAnimeId = result.value.firstOrNull()?.card?.animeId,
                    focusTitle = result.value.firstOrNull()?.card?.title,
                )
                is AiResult.Empty -> ReiIaReply(
                    result.message + " Quer uma recomendação da sua biblioteca?",
                    chips = listOf("Recomenda um anime da minha biblioteca", "Como adiciono meus animes?"),
                )
                is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
            }
        }

        if (containsAny(q, "meus favoritos", "minha lista", "minhas colecoes", "quais colecoes") ||
            Regex("""favoritos""").containsMatchIn(q) && containsAny(q, "mostra", "quais", "meus", "minha lista")
        ) {
            return when (val result = gateway.favoritosEColecoes(parseQuantity(q)?.coerceIn(1, REI_MAX_CARDS) ?: REI_MAX_CARDS)) {
                is AiResult.Ok -> {
                    val fav = result.value
                    val text = buildString {
                        if (fav.cards.isEmpty()) append("Sua Minha Lista ainda está vazia.")
                        else append("Na sua Minha Lista tem estes aqui:")
                        if (fav.collections.isNotEmpty()) {
                            append("\n\nSuas coleções:\n")
                            append(fav.collections.joinToString("\n") { "• ${it.first} (${it.second} animes)" })
                        }
                    }
                    ReiIaReply(
                        text, sourceLabel = "Na sua biblioteca", cards = fav.cards,
                        chips = listOf("Recomenda um anime da minha biblioteca", "O que eu estava assistindo?"),
                    )
                }
                is AiResult.Empty -> ReiIaReply(result.message, chips = defaultChips())
                is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
            }
        }

        // Correção do usuário / download / onde assistir / internet: entender
        // a pergunta de verdade antes de qualquer recomendação (teste do
        // Reinan 2026-12-21: "quais lugares você recomenda pra baixar?" caía
        // em recomendação de biblioteca por causa da palavra "recomenda").
        val isCorrection = containsAny(
            q, "eu perguntei", "perguntei se", "nao foi isso", "voce entendeu errado", "entendeu errado",
            "nao e isso que eu", "eu quis dizer", "quis dizer",
        )
        val asksDownloadPlaces = (containsAny(q, "baixar", "abaixar", "download", "baixo um anime", "baixo anime") ||
            containsAny(
                q, "de graca", "gratis", "sem pagar", "pirata",
                "link para baixar", "link pra baixar", "link de download",
                "link para pegar", "link pra pegar",
            ) ||
            (containsAny(q, "site", "lugares", "lugar") && containsAny(q, "assistir", "anime"))) &&
            containsAny(
                q, "lugar", "site", "onde", "quais", "como", "quero", "recomenda",
                "pra assistir", "para assistir", "link", "pegar", "passa", "manda",
                "celular",
            )
        val asksWhereToWatch = containsAny(
            q, "onde assistir", "onde assisto", "plataforma", "streaming",
            "anime online", "animes online", "video online", "assistir online", "online para assistir", "online pra assistir",
            "link para assistir", "link pra assistir", "onde pego", "onde pegar",
        )
        if ((asksDownloadPlaces || asksWhereToWatch) &&
            !containsAny(q, "como o reianix funciona", "como funciona o reianix") &&
            !containsAny(q, "nao e para baixar", "nao e pra baixar", "nao quero baixar", "nao e download", "sem baixar")
        ) {
            val apology = if (isCorrection) "Foi mal, entendi errado. " else ""
            return ReiIaReply(
                apology + "Eu não recomendo sites de download não oficial, e o ReiAnix não baixa nem " +
                    "transmite episódios. Mas posso te ajudar a encontrar o anime aqui ou no AniList, " +
                    "pra você procurar numa plataforma oficial. Qual você está procurando?",
                chips = listOf("Recomenda um anime no AniList", "Como adiciono meus animes?"),
                clearFocus = true,
            )
        }
        if (containsAny(
                q, "voce tem voz", "tem voz", "consegue falar por voz", "falar por voz",
                "voce fala", "sua voz",
            )
        ) {
            return ReiIaReply(
                "Não consigo falar por voz. Nossa conversa é por texto mesmo — me fala o que você procura.",
                chips = defaultChips(),
                clearFocus = true,
            )
        }
        if (containsAny(
                q, "pesquisar na internet", "pesquisa na internet", "acessa a internet",
                "voce tem internet", "navegar na internet", "navega na internet",
                "consegue acessar a internet", "voce usa internet", "usa a internet",
            )
        ) {
            return ReiIaReply(
                "Não navego livremente pela internet. Eu procuro títulos e dados no AniList, " +
                    "e o resto respondo aqui mesmo, da sua biblioteca.",
                chips = listOf("Recomenda um anime no AniList", "O que está em alta no AniList?"),
                clearFocus = true,
            )
        }
        if (isCorrection) {
            return ReiIaReply(
                "Foi mal, entendi errado. Me manda de novo do seu jeito que eu respondo direto.",
                chips = defaultChips(),
            )
        }
        if (q in setOf("mas to", "to sim", "aham", "entendi", "beleza", "ta bom", "ok")) {
            return ReiIaReply(
                "Então me conta: o que você gosta de assistir?",
                chips = listOf("Recomenda um anime no AniList", "O que eu estava assistindo?"),
            )
        }

        // "não pra recomendar outro" não é pedido de recomendação.
        val qSemNegRec = q.replace(Regex("""\b(nao|nunca|sem|nem)( (para|pra|quero|queria|precisa|preciso|vai|me|que|voce|de|so|agora|mais|e|era|foi))* (recomenda\w*|recomendacao|recomendacoes|indica\w*|sugere\w*)\b"""), " ")
        if (containsAny(
                qSemNegRec, "recomenda", "recomendacao", "recomendacoes", "sugere", "o que assistir", "algo parecido",
                "em alta", "trending", "bombando", "populares", "todo mundo assistindo",
                "estilo de", "que nem", "me indica", "indica um",
                "queria um anime", "quero um anime", "quero assistir",
                "me fala um anime", "fala um anime", "manda um anime", "me manda um anime",
                "joga um anime", "solta um anime", "passa um anime", "me da um anime",
                "qualquer um serve", "qualquer anime serve", "tanto faz", "surpreende",
                "surpreenda", "anime bom ai", "um anime bom", "algo para assistir",
                "algo para assistir", "nao sei o que assistir", "me ajuda a escolher",
                "escolhe um anime", "escolhe para mim", "quero ver algo", "quero assistir algo",
                "qualquer genero", "qualquer um menos", "qualquer coisa menos",
                "desenrola", "para maratonar", "maratonar", "bagulho daora",
                "arruma um anime", "separa ai", "manda ai",
            ) || Regex("""(?:\d+|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito) (da minha biblioteca|da biblioteca|de dentro) e (?:\d+|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito) (do anilist|de fora)""")
                .containsMatchIn(q)
            || (Regex("""(?:\d+|dois|duas|tres|quatro|cinco) de cada""").containsMatchIn(q) &&
                containsAny(q, "biblioteca", "anilist"))
            || (parseQuantity(q) != null && genreOf(q) != null && sourceOf(q) != null)
            || (containsAny(q, "qualquer genero", "qualquer um", "tanto faz") &&
                containsAny(q, "manda", "mostra", "separa", "quero", "desenrola"))
            || (parseQuantity(q) != null && genreOf(q) != null &&
                (containsAny(q, "agora", "quero", "manda", "mostra", "separa") ||
                    q.split(" ").size <= 4)) || (
                parseQuantity(q) != null && containsAny(q, "opcoes", "animes") &&
                containsAny(q, "quero", "manda", "mostra", "separa", "agora")
            )
        ) {
            val adultTerm = listOf("hentai", "ecchi", "pornograf", "adulto").any { term ->
                val idx = q.indexOf(term)
                idx >= 0 && !containsAny(q.substring(maxOf(0, idx - 16), idx), "sem ", "nao ", "nada de", "evita")
            }
            if (adultTerm || "+18" in rawQuestion || "mais 18" in q) {
                return ReiIaReply(
                    "Recomendação adulta eu não faço. Posso recomendar romance, comédia, ação, " +
                        "fantasia e outros gêneros, da sua biblioteca ou do AniList.",
                    chips = listOf("Recomenda um romance no AniList", "Recomenda um anime da minha biblioteca"),
                )
            }
            val genre = genreOf(q)
            val avoid = avoidedGenre(q)
            val requestedQty = if (Regex("""-\d""").containsMatchIn(rawQuestion)) -1 else parseQuantity(q)
            if (requestedQty != null && requestedQty <= 0) {
                return ReiIaReply(
                    "Zero não dá. Me pede de 1 até $REI_MAX_CARDS por vez — quantos vão ser?",
                    chips = listOf("Recomenda 3 animes", "Recomenda 5 romances no AniList"),
                )
            }
            val quantity = (requestedQty ?: session.context.preferredQuantity ?: REI_DEFAULT_CARDS)
                .coerceIn(1, REI_MAX_CARDS)
            val clampNote = if ((requestedQty ?: 0) > REI_MAX_CARDS)
                "Consigo separar até $REI_MAX_CARDS de uma vez, então aqui vão $REI_MAX_CARDS — fala “mais” que eu continuo sem repetir. " else ""
            val episodeMatch = Regex("""(\d+) episodios""").find(q)
            val episodeCount = episodeMatch?.groupValues?.get(1)?.toIntOrNull()
            // Duração pela ÚLTIMA menção, como gênero/fonte: "curtinho
            // tipo 200 episodios, so que longo de verdade" = longo.
            fun lastPos(terms: List<String>): Int = terms.maxOf { q.lastIndexOf(it) }
            var shortPos = lastPos(listOf("curto", "curta", "curtinho", "curtinha", "poucos episodios"))
            var longPos = lastPos(listOf("longo", "longa", "muitos episodios", "maratona longa", "bem longo", "maratonar"))
            if (episodeCount != null && episodeMatch != null) {
                if (episodeCount <= 14) shortPos = maxOf(shortPos, episodeMatch.range.first)
                if (episodeCount >= 24) longPos = maxOf(longPos, episodeMatch.range.first)
            }
            if (containsAny(q, "nao precisa ser curto", "sem ser curto", "nada de anime curtinho")) shortPos = -1
            val shortOnly = shortPos >= 0 && shortPos > longPos
            val longOnly = longPos >= 0 && longPos > shortPos
            // Rotação: pedido seguido do mesmo tipo não repete os mesmos
            // cards; "mais" exclui todos os já mostrados na conversa.
            val sameAsBefore = session.context.intent == "recommend" &&
                (genre == session.context.genre || genre == null) &&
                (avoid == null)
            // Rotação sempre: romance→comédia→romance não repete o primeiro
            // lote; card já mostrado nesta conversa não volta.
            val rotate = session.context.excludeShownNext || sameAsBefore ||
                session.context.intent == "recommend"
            val excludeAni = if (rotate)
                session.context.shownAniListIds.toSet() else emptySet()
            val excludeLocal = if (rotate)
                session.context.shownLocalIds.toSet() else emptySet()
            fun recContext(cards: List<AiAnimeCard>, source: String, seed: String?): ReiConversationContext =
                session.context.copy(
                    intent = "recommend", source = source,
                    genre = genre ?: session.context.genre?.takeIf { seed != null },
                    seedTitle = seed, shortOnly = shortOnly, longOnly = longOnly,
                    trending = containsAny(q, "em alta", "trending", "bombando"),
                    lastQuantity = quantity, pendingQuantity = null,
                    shownAniListIds = (session.context.shownAniListIds +
                        cards.mapNotNull { it.aniListId }).distinct().takeLast(64),
                    shownLocalIds = (session.context.shownLocalIds +
                        cards.map { it.animeId }.filter { it > 0 }).distinct().takeLast(64),
                    excludeShownNext = false, pendingSlot = null, fallbackStreak = 0,
                    communityKind = null, communityTitle = null,
                    communityAniListId = null, communityGeneral = false,
                    communityEpisode = null, communityShown = 0,
                    avoidGenres = ((session.context.avoidGenres + avoidedGenres(q))
                        .filter { it != genre }).distinct().take(8),
                )
            val trending = containsAny(q, "em alta", "trending", "bombando")
            // "Bem avaliados" é nota, não popularidade nem "em alta".
            val bemAvaliado = containsAny(
                q, "bem avaliado", "bem avaliados", "nota alta", "melhor nota",
            )
            val wantsLibraryOnly = sourceOf(q) == "library"
            // Gênero composto: "comedia romantica" = Comedy E Romance;
            // genreOf fica com o último, o outro vira extraGenre no gateway.
            val extraGenre: String? = when {
                containsAny(q, "comedia romantica", "comedia romantico") &&
                    !containsAny(q, "sem comedia", "sem romance", "nada de comedia", "nada de romance") ->
                    if (genre == "Comedy") "Romance" else "Comedy"
                containsAny(q, "romance comedia", "romantica comedia", "romantico comedia") &&
                    !containsAny(q, "sem comedia", "sem romance", "nada de comedia", "nada de romance") ->
                    if (genre == "Romance") "Comedy" else "Romance"
                else -> null
            }?.takeIf { it != genre && it !in avoidedGenres(q) }
            // "tipo" coloquial ("tipo, se eu quiser…") não é título-semente:
            // semente longa ou com verbo de pedido é descartada, nunca vira
            // termo de busca local/AniList.
            val seedTitle = extractAfter(
                q,
                listOf("no estilo de", "estilo de", "parecido com", "parecida com", "semelhantes a", "semelhante a", "similar to", "na vibe de", "que nem", "igual a", "tipo"),
            )
                ?.replace(" qual voce recomenda", "")
                ?.replace(" mais bem curtinho", "")?.replace(" bem curtinho", "")
                ?.replace(" mais curtinho", "")?.replace(" curtinho", "")
                ?.replace(" mais curto", "")?.replace(" curto", "")
                ?.replace(Regex("""\b(so que|mas|porem|bem menor|menor|mais curto|mais curtinho)\b.*$"""), "")
                ?.replace(Regex("""\b\d+ animes\b"""), "")
                ?.replace(" da minha biblioteca", "")?.replace(" no anilist", "")
                ?.replace(" mais longo", "")?.replace(" longo", "")
                ?.replace(" so que curto", "")?.replace(" so que curtinho", "")
                ?.replace(Regex(""",.*$"""), "")
                ?.removeSuffix(" no anilist")?.trim()
                ?.takeIf { seed ->
                    seed.split(" ").size <= 6 && !containsAny(
                        seed, "recomenda", "lugar", "baixar", "abaixar", "quero",
                        "assistir", "biblioteca", "site",
                    ) && !Regex("""^\d+ (episodios|episodio|eps|temporadas|temporada)$""").matches(seed) &&
                        seed !in setOf("curtinho", "curtinha", "curto", "curta", "longo", "longa", "bem longo", "bem curtinho")
                }
            var seedId: Long? = null
            if (seedTitle != null && seedTitle !in setOf("ele", "ela", "esse", "essa", "outro", "outra")) {
                when (val found = gateway.buscar(seedTitle, 3)) {
                    is AiResult.Ok -> seedId = found.value.firstOrNull()?.animeId
                    else -> Unit
                }
            }
            val effectiveSeedTitle = seedTitle?.takeIf { it !in setOf("ele", "ela", "esse", "essa", "outro", "outra") }
                ?: session.focusTitle?.takeIf { containsAny(q, "parecido", "parecida") }
            if (seedId == null && containsAny(q, "parecido", "parecida") &&
                (seedTitle == null || seedTitle in setOf("ele", "ela", "esse", "essa"))
            ) {
                seedId = session.focusAnimeId
            }

            // Semente na biblioteca e sem pedido externo: parecido local, como antes.
            if (seedId != null && wantsLibraryOnly) {
                return when (val result = gateway.recomendar(seedId, genre, shortOnly, quantity, excludeLocal, longOnly, avoidedGenres(q), extraGenre)) {
                    is AiResult.Ok -> ReiIaReply(
                        clampNote + "Separei ${result.value.size} ${if (result.value.size == 1) "opção" else "opções"} da sua biblioteca parecidas" +
                            (effectiveSeedTitle?.let { " com $it" } ?: "") + " para você:",
                        sourceLabel = "Na sua biblioteca",
                        cards = result.value,
                        chips = listOfNotNull(
                            effectiveSeedTitle?.let { "Recomenda algo parecido com $it no AniList" },
                            "Recomenda um anime no AniList",
                        ),
                        focusAnimeId = result.value.firstOrNull()?.animeId,
                        focusTitle = result.value.firstOrNull()?.title,
                        context = recContext(result.value, "library", effectiveSeedTitle),
                    )
                    is AiResult.Empty -> ReiIaReply(
                        result.message + " Quer que eu procure parecidos no AniList?",
                        chips = listOfNotNull(
                            effectiveSeedTitle?.let { "Recomenda algo parecido com $it no AniList" },
                            "Recomenda um anime no AniList",
                        ),
                        context = recContext(emptyList(), "library", effectiveSeedTitle),
                    )
                    is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
                }
            }

            // Dois gêneros com quantidades próprias: "2 de terror e 3 de
            // comedia no anilist" = subpedido por par, mesma fonte, teto 8.
            val genrePairs = Regex(
                """\b(\d+|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito) de (terror|comedia|romance|acao|drama|fantasia|aventura|misterio|suspense|detetive|esporte|musica|sobrenatural)\b""",
            ).findAll(q).mapNotNull { m ->
                val n = m.groupValues[1].toIntOrNull() ?: mapOf(
                    "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3,
                    "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7, "oito" to 8,
                )[m.groupValues[1]]
                val g = genreOf(m.groupValues[2])
                if (n != null && g != null && g !in avoidedGenres(q)) n to g else null
            }.distinctBy { it.second }.toList()
            if (genrePairs.size >= 2 && effectiveSeedTitle == null) {
                var remaining = REI_MAX_CARDS
                val multiCards = mutableListOf<AiAnimeCard>()
                val seenLocal = excludeLocal.toMutableSet()
                val seenAni = excludeAni.toMutableSet()
                for ((pairQty, pairGenre) in genrePairs) {
                    if (remaining <= 0) break
                    val takeQty = minOf(pairQty, remaining)
                    val got = if (wantsLibraryOnly) {
                        (gateway.recomendar(null, pairGenre, shortOnly, takeQty, seenLocal, longOnly, avoidedGenres(q)) as? AiResult.Ok)?.value.orEmpty()
                    } else {
                        (gateway.recomendarAniList(pairGenre, trending, shortOnly, null, takeQty, seenAni, longOnly, avoidedGenres(q), bemAvaliado) as? AiResult.Ok)?.value.orEmpty()
                    }
                    multiCards += got
                    got.forEach { c -> seenLocal += c.animeId; c.aniListId?.let { seenAni += it } }
                    remaining -= got.size
                }
                if (multiCards.isNotEmpty()) {
                    val totalAsked = genrePairs.sumOf { it.first }
                    return ReiIaReply(
                        (if (totalAsked > REI_MAX_CARDS) "Consigo separar até $REI_MAX_CARDS de uma vez no total, então aqui vão ${multiCards.size} — fala “mais” que eu continuo. " else "") +
                            "Separei " + genrePairs.joinToString(" e ") { "${it.first} de ${genrePt(it.second)}" } +
                            (if (wantsLibraryOnly) " da sua biblioteca:" else " do AniList, fora da sua biblioteca:"),
                        sourceLabel = if (wantsLibraryOnly) "Na sua biblioteca" else "Segundo o AniList",
                        cards = multiCards,
                        chips = listOf("Recomenda um anime no AniList", "Recomenda um anime da minha biblioteca"),
                        clearFocus = !wantsLibraryOnly,
                        context = recContext(multiCards, if (wantsLibraryOnly) "library" else "anilist", null)
                            .copy(lastQuantity = multiCards.size, genre = genrePairs.first().second),
                    )
                }
            }
            // Misto de fonte aceita número por extenso ("tres ... e dois").
            val numWord = """(\d+|um|uma|dois|duas|tres|quatro|cinco|seis|sete|oito|nove|dez)"""
            fun numValue(raw: String): Int = raw.toIntOrNull() ?: mapOf(
                "um" to 1, "uma" to 1, "dois" to 2, "duas" to 2, "tres" to 3,
                "quatro" to 4, "cinco" to 5, "seis" to 6, "sete" to 7,
                "oito" to 8, "nove" to 9, "dez" to 10,
            )[raw] ?: 0
            var mixed = Regex(
                "$numWord (?:de (?:comedia|romance|acao|drama|terror|fantasia|aventura|misterio|suspense|anime|animes) )?(?:da minha biblioteca|da biblioteca|de dentro) e $numWord (?:de (?:comedia|romance|acao|drama|terror|fantasia|aventura|misterio|suspense|anime|animes) )?(?:do anilist|de fora|do catalogo)",
            ).find(q)?.let { m ->
                Regex("""(\d+) (\d+)""").find(numValue(m.groupValues[1]).toString() + " " + numValue(m.groupValues[2]).toString())
            } ?: Regex(
                "$numWord (?:de (?:comedia|romance|acao|drama|terror|fantasia|aventura|misterio|suspense|anime|animes) )?(?:do anilist|de fora|do catalogo) e $numWord (?:de (?:comedia|romance|acao|drama|terror|fantasia|aventura|misterio|suspense|anime|animes) )?(?:da minha biblioteca|da biblioteca|de dentro)",
            ).find(q)?.let { m ->
                Regex("""(\d+) (\d+)""").find(numValue(m.groupValues[2]).toString() + " " + numValue(m.groupValues[1]).toString())
            } ?: Regex("$numWord de cada").find(q)?.let { m ->
                Regex("""(\d+) (\d+)""").find(
                    numValue(m.groupValues[1]).toString() + " " + numValue(m.groupValues[1]).toString(),
                )
            }
            // Correção final de fonte cancela o misto: "3 da biblioteca e
            // 3 de fora, mas so da biblioteca mesmo, nada de fora" = só
            // biblioteca (última instrução manda, como sourceOf).
            if (mixed != null && containsAny(
                    q, "mas so da biblioteca", "mas so de dentro", "so da biblioteca mesmo",
                    "nada de fora", "nada do anilist", "mas so de fora", "mas so do anilist",
                    "so de fora mesmo", "so do anilist mesmo", "nada da biblioteca",
                    "nada de biblioteca", "so no anilist", "so na biblioteca",
                ) && (q.lastIndexOf("mas so") > q.indexOf(" e ") || "nada de" in q || "mesmo" in q)
            ) {
                // Só cancela se a correção vem DEPOIS do trecho misto.
                val corrPos = listOf("mas so", "nada de fora", "nada da biblioteca", "so da biblioteca mesmo", "so de fora mesmo")
                    .maxOf { q.lastIndexOf(it) }
                if (corrPos > q.indexOf(" e ")) mixed = null
            }
            if (mixed != null) {
                var localQty = mixed.groupValues[1].toInt().coerceIn(1, REI_MAX_CARDS)
                var aniQty = mixed.groupValues[2].toInt().coerceIn(1, REI_MAX_CARDS)
                // Teto total por vez vale também no misto (nunca 16 cards),
                // e o corte é avisado, nunca silencioso.
                val mixedClamped = localQty + aniQty > REI_MAX_CARDS
                if (mixedClamped) {
                    // Proporcional ao pedido, nunca além do pedido de cada
                    // fonte: 7+2 entrega 6+2, resto 1 local (treinamento).
                    localQty = minOf(localQty, REI_MAX_CARDS - minOf(aniQty, REI_MAX_CARDS / 2))
                        .coerceAtLeast(1)
                    aniQty = minOf(aniQty, REI_MAX_CARDS - localQty).coerceAtLeast(1)
                }
                val localCards = (gateway.recomendar(null, genre, shortOnly, localQty, excludeLocal, longOnly, avoidedGenres(q), extraGenre) as? AiResult.Ok)?.value.orEmpty()
                val aniCards = (gateway.recomendarAniList(genre, trending, shortOnly, null, aniQty, excludeAni, longOnly, avoidedGenres(q), bemAvaliado, extraGenre) as? AiResult.Ok)?.value.orEmpty()
                val all = localCards + aniCards
                if (all.isNotEmpty()) {
                    return ReiIaReply(
                        (if (mixedClamped) {
                            "Consigo separar até $REI_MAX_CARDS por vez no total, " +
                                "então aqui vão ${localCards.size} + ${aniCards.size}. " +
                                "Fala “mais” que eu mando o resto. "
                        } else "") +
                            "Separei ${localCards.size} da sua biblioteca e ${aniCards.size} do AniList, fora da sua biblioteca:",
                        sourceLabel = "Na sua biblioteca · Segundo o AniList",
                        cards = all,
                        chips = listOf("Recomenda um anime no AniList", "Recomenda um anime da minha biblioteca"),
                        context = recContext(all, "anilist", effectiveSeedTitle).copy(
                            // Resto do misto cortado fica pendente: "mais"
                            // entrega ele, não 8 do AniList (treinamento).
                            pendingRequest = if (mixedClamped) {
                                val restLocal = (mixed.groupValues[1].toInt() - localQty)
                                    .coerceIn(0, REI_MAX_CARDS)
                                val restAni = (mixed.groupValues[2].toInt() - aniQty)
                                    .coerceIn(0, REI_MAX_CARDS)
                                when {
                                    restLocal > 0 && restAni > 0 ->
                                        "recomenda $restLocal da biblioteca e $restAni do anilist"
                                    restLocal > 0 -> "recomenda $restLocal da minha biblioteca"
                                    restAni > 0 -> "recomenda $restAni do anilist"
                                    else -> null
                                }
                            } else null,
                        ),
                    )
                }
            }
            if (wantsLibraryOnly) {
                return when (val result = gateway.recomendar(null, genre, shortOnly, quantity, excludeLocal, longOnly, avoidedGenres(q), extraGenre)) {
                    is AiResult.Ok -> ReiIaReply(
                        clampNote + if (shortOnly) "Separei ${result.value.size} ${if (result.value.size == 1) "opção curtinha" else "opções curtinhas"} da sua biblioteca, com poucos episódios disponíveis:"
                        else listOf(
                            "Da sua biblioteca, eu iria nestes ${result.value.size}:",
                            "Olha esses da sua biblioteca:",
                            "Achei esses aqui na sua biblioteca pra você:",
                        )[session.history.size % 3],
                        sourceLabel = "Na sua biblioteca",
                        cards = result.value,
                        chips = listOf("Recomenda um anime no AniList", "O que eu estava assistindo?"),
                        focusAnimeId = result.value.firstOrNull()?.animeId,
                        focusTitle = result.value.firstOrNull()?.title,
                        context = recContext(result.value, "library", effectiveSeedTitle),
                    )
                    is AiResult.Empty -> ReiIaReply(
                        result.message + " Quer uma recomendação do AniList, fora da biblioteca?",
                        chips = listOf("Recomenda um anime no AniList", "Como adiciono meus animes?"),
                        context = recContext(emptyList(), "library", effectiveSeedTitle),
                    )
                    is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
                }
            }

            // Recomendação externa: AniList, somente leitura. Semente fora da
            // biblioteca vira busca do título no AniList e o gênero dela guia
            // a descoberta (só o título/gênero sai do aparelho).
            var effectiveGenre = genre
            var excludeId: Int? = null
            var seedNote: String? = null
            if (effectiveSeedTitle != null) {
                when (val seed = gateway.buscarAniList(effectiveSeedTitle, 1)) {
                    is AiResult.Ok -> {
                        val first = seed.value.firstOrNull()
                        excludeId = first?.aniListId
                        if (effectiveGenre == null) effectiveGenre = first?.genres?.firstOrNull()
                        seedNote = first?.let { it.title }
                        // Parecidos de verdade: recomendações do AniList para
                        // a semente, excluindo ela e a biblioteca.
                        val seedAniId = first?.aniListId
                        if (seedAniId != null) {
                            when (val similar = gateway.parecidosAniList(seedAniId, shortOnly, limit = quantity, excludeAniListIds = excludeAni, longOnly = longOnly, avoidGenres = avoidedGenres(q), genre = genre, extraGenre = extraGenre)) {
                                is AiResult.Ok -> return ReiIaReply(
                                    clampNote + "Separei ${similar.value.size} ${if (similar.value.size == 1) "opção" else "opções"}" +
                                        (first.genres.take(2).takeIf { it.isNotEmpty() }
                                            ?.joinToString(" e ") { genrePt(it) }
                                            ?.let { " de $it" } ?: "") +
                                        " que nem ${first.title}" +
                                        (if (shortOnly) ", mas com histórias bem mais curtas para você maratonar sem medo!"
                                        else ", pelo AniList:"),
                                    sourceLabel = "Segundo o AniList",
                                    originLabel = "Consulta ao AniList",
                                    cards = similar.value,
                                    chips = listOf("Recomenda um romance curto no AniList", "Recomenda um anime da minha biblioteca"),
                                    clearFocus = true,
                                    context = recContext(similar.value, "anilist", effectiveSeedTitle),
                                )
                                is AiResult.Failure -> return aniListFailureWithLocalFallback(similar.message, genre, shortOnly, quantity, excludeLocal, session, effectiveSeedTitle, longOnly, trending, explicitAniList = sourceOf(q) == "anilist")
                                is AiResult.Empty -> Unit // cai para descoberta por gênero
                            }
                        }
                    }
                    is AiResult.Empty -> return ReiIaReply(
                        "Não achei “$effectiveSeedTitle” na sua biblioteca nem no AniList, então não vou chutar parecido. " +
                            "Confere o nome ou pede por gênero, tipo “recomenda um romance”.",
                        chips = listOf("Recomenda um romance no AniList", "Recomenda um anime da minha biblioteca"),
                    )
                    is AiResult.Failure -> return aniListFailureWithLocalFallback(seed.message, genre, shortOnly, quantity, excludeLocal, session, effectiveSeedTitle, longOnly, trending, explicitAniList = sourceOf(q) == "anilist")
                }
            }
            val tasteGenre = if (effectiveGenre == null && !trending &&
                !containsAny(q, "qualquer genero", "qualquer um", "tanto faz", "desenrola", "maratonar")
            ) gateway.generoFavoritoLocal()
                ?.takeIf { it !in avoidedGenres(q) && it !in session.context.avoidGenres } else null
            val result = gateway.recomendarAniList(
                genre = effectiveGenre ?: tasteGenre?.takeIf { it != avoid },
                trending = trending,
                shortOnly = shortOnly,
                excludeAniListId = excludeId,
                limit = quantity,
                excludeAniListIds = excludeAni,
                longOnly = longOnly,
                avoidGenres = avoidedGenres(q),
                scoreSort = bemAvaliado,
                extraGenre = extraGenre,
            )
            return when (result) {
                is AiResult.Ok -> ReiIaReply(
                    clampNote + when {
                        seedNote != null -> "Separei ${result.value.size} ${if (result.value.size == 1) "opção" else "opções"} que nem $seedNote" +
                            (if (shortOnly) ", mas bem mais curtinhas, pelo AniList:" else ", pelo AniList:")
                        trending -> "Olha o que tá em alta no AniList agora:"
                        effectiveGenre != null -> listOf(
                            "Separei ${result.value.size} opções de ${genrePt(effectiveGenre)} do AniList, fora da sua biblioteca:",
                            "Achei esses de ${genrePt(effectiveGenre)} pra você, de fora da biblioteca:",
                            "Olha esses de ${genrePt(effectiveGenre)} que eu achei no AniList:",
                        )[session.history.size % 3]
                        tasteGenre != null -> "Separei ${result.value.size} opções do AniList no gênero que mais aparece nos seus favoritos:"
                        else -> "Achei esses bem avaliados no AniList, fora da sua biblioteca:"
                    },
                    sourceLabel = "Segundo o AniList",
                    originLabel = "Consulta ao AniList",
                    cards = result.value,
                    chips = listOf("Recomenda um romance curto no AniList", "Recomenda um anime da minha biblioteca"),
                    clearFocus = true,
                    context = recContext(result.value, "anilist", effectiveSeedTitle)
                        .copy(genre = effectiveGenre ?: tasteGenre),
                )
                is AiResult.Empty -> ReiIaReply(
                    result.message,
                    sourceLabel = "Segundo o AniList",
                    originLabel = "Consulta ao AniList",
                    chips = listOf("Recomenda um anime da minha biblioteca", "O que está em alta no AniList?"),
                    clearFocus = true,
                    context = recContext(emptyList(), "anilist", effectiveSeedTitle)
                        .copy(genre = effectiveGenre ?: tasteGenre),
                )
                is AiResult.Failure -> aniListFailureWithLocalFallback(result.message, genre, shortOnly, quantity, excludeLocal, session, effectiveSeedTitle, longOnly, trending, explicitAniList = sourceOf(q) == "anilist")
            }
        }

        // Detalhes/progresso/sinopse de um título, ou busca explícita.
        val title = extractTitle(q)
        val wantsDetails = containsAny(
            q, "quantos faltam", "onde parei", "meu progresso", "sinopse", "sobre o anime",
            "fala sobre", "detalhes de", "proximo episodio de", "quantos episodios tem",
            "tem quantos episodios", "quantos episodios", "quantos eps",
            "resumo", "historia de", "historia do",
        )
        // "tem naruto na biblioteca?": o título vem entre "tem" e "na biblioteca".
        val asksInLibrary = q.startsWith("tem ") && "biblioteca" in q
        val negatesAniList = containsAny(
            q, "nao no anilist", "nao do anilist", "sem anilist", "nao quero do anilist",
            "nada de anilist", "nunca no anilist",
        )
        val wantsAniList = !negatesAniList &&
            containsAny(q, "anilist", "fora da biblioteca", "fora da minha biblioteca")
        if (title != null && (wantsDetails || asksInLibrary || wantsAniList ||
                containsAny(q, "procura", "busca", "tem na biblioteca", "acha"))
        ) {
            if (containsAny(q, "hentai", "ecchi", "pornograf", "anime adulto", "adulto no anilist") || "+18" in rawQuestion) {
                return ReiIaReply(
                    "Busca adulta eu não faço. Posso procurar outro anime na sua biblioteca ou no AniList.",
                    chips = defaultChips(),
                )
            }
            // Pedido explícito de AniList: direto ao catálogo, somente leitura.
            if (wantsAniList && !asksInLibrary) {
                return aniListSearchReply(title, limit = parseQuantity(q)?.coerceIn(1, REI_MAX_CARDS) ?: 4)
            }
            return when (val found = gateway.buscar(title, parseQuantity(q)?.coerceIn(1, REI_MAX_CARDS) ?: 6)) {
                is AiResult.Ok -> {
                    val exact = found.value.firstOrNull {
                        AiLibraryGateway.normalize(it.title) == AiLibraryGateway.normalize(title)
                    }
                    when {
                        exact != null -> detailsReply(exact.animeId)
                        found.value.size == 1 -> detailsReply(found.value.first().animeId)
                        wantsDetails -> ReiIaReply(
                            "Achei mais de um parecido com “$title”. Qual deles?",
                            sourceLabel = "Na sua biblioteca",
                            cards = found.value,
                            chips = found.value.take(3).map { it.title },
                            pendingCandidates = found.value,
                        )
                        else -> ReiIaReply(
                            "Achei ${found.value.size} na sua biblioteca:",
                            sourceLabel = "Na sua biblioteca",
                            cards = found.value,
                            chips = listOf("Quantos animes eu tenho?", "Recomenda um anime no AniList"),
                            focusAnimeId = found.value.firstOrNull()?.animeId,
                            focusTitle = found.value.firstOrNull()?.title,
                        )
                    }
                }
                is AiResult.Empty -> {
                    if (negatesAniList) {
                        ReiIaReply(
                            found.message + " Se o arquivo estiver numa pasta autorizada, " +
                                "confere em Ajustes → Pastas e roda Atualizar biblioteca.",
                            sourceLabel = "Na sua biblioteca",
                            chips = listOf("Como adiciono meus animes?", "Não encontro um anime"),
                        )
                    } else {
                        // Não está na biblioteca: consulta o AniList e deixa
                        // claro que é catálogo externo, sem adicionar nada.
                        aniListSearchReply(title, notInLibraryPrefix = true)
                    }
                }
                is AiResult.Failure -> ReiIaReply(found.message, chips = defaultChips())
            }
        }

        // Ajuda do app: conhecimento verificado ou nada (anti-invenção).
        val entry = knowledge.bestFor(q)
        if (entry != null) {
            val querDetalhe = containsAny(q, "explica", "detalhe", "passo a passo", "por que", "porque")
            return ReiIaReply(
                if (querDetalhe) entry.render() else entry.renderCurto(),
                sourceLabel = "Da ajuda do ReiAnix",
                chips = listOf("Como adiciono meus animes?", "Como troco o wallpaper?", "Quantos animes eu tenho?"),
            )
        }

        if (containsAny(q, "obrigado", "obrigada", "valeu")) {
            return ReiIaReply(
                when (personality) {
                    ReiIaPersonality.DIRETO -> "De nada."
                    else -> "De nada! O que mais você procura?"
                },
                chips = defaultChips(),
            )
        }

        // Fora do padrão: pensar certinho pelo contexto e responder — nunca
        // devolver "é isso ou outra coisa?". Gênero solto vira recomendação;
        // conversa em andamento continua do assunto; pergunta de volta só
        // específica, com opções concretas, quando não há como interpretar.
        val genreGuess = genreOf(q)
        if (genreGuess != null &&
            !containsAny(q, "nao", "sem", "odeio", "detesto") &&
            (q.split(" ").size <= 5 || (q.split(" ").size <= 8 && containsAny(
                q, "quero", "manda", "passa", "joga", "separa", "afim",
                "querendo", "assistir", "ver ", "curtinho", "curto",
            )))
        ) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = parseQuantity(q) ?: session.context.preferredQuantity ?: REI_DEFAULT_CARDS,
                genre = genreGuess,
                source = when {
                    containsAny(q, "biblioteca") && !containsAny(q, "fora") -> "library"
                    containsAny(q, "anilist", "fora") -> "anilist"
                    else -> session.context.source
                },
                seedTitle = null, shortOnly = session.context.shortOnly,
                longOnly = session.context.longOnly, trending = false,
                excludeShown = true,
            )
        }
        // Conversa de recomendação em andamento + frase curta não mapeada:
        // interpreta como continuar/trocar e AGE (sem repetir cards), em
        // vez de devolver "o que você prefere?" (ordem do Reinan 21:31).
        if (containsAny(q, "gostei", "esse e bom", "muito bom", "adorei", "perfeito") &&
            q.split(" ").size <= 6
        ) {
            return ReiIaReply(
                "Que bom que gostou! Quer mais parecidos com esses ou outro gênero?",
                chips = listOf("Recomenda um anime no AniList", "Recomenda um anime da minha biblioteca"),
            )
        }
        if (session.context.intent == "recommend" && q.split(" ").size <= 8 &&
            !containsAny(
                q, "obrigado", "valeu", "tchau", "ate mais", "nao", "para",
                "chega", "por que", "porque", "qual", "quem", "como", "onde",
                "odiei", "detestei", "nao curti", "nao gostei",
            )
        ) {
            return synthesizeRecommend(
                personality, session, memories, memoryEnabled,
                quantity = parseQuantity(q) ?: session.context.lastQuantity
                    ?: session.context.preferredQuantity ?: REI_DEFAULT_CARDS,
                genre = session.context.genre, source = session.context.source,
                seedTitle = session.context.seedTitle,
                shortOnly = session.context.shortOnly || "curt" in q,
                longOnly = session.context.longOnly, trending = session.context.trending,
                excludeShown = true,
            )
        }
        // Último recurso inteligente (inteligência máxima): antes de
        // admitir, tenta a frase como título plausível e busca de verdade.
        // Só sem nenhuma pista admite — curto, específico, com pendência
        // gravada e nunca repetindo a mesma resposta.
        val plausible = ReiIaFuzzy.bareTitleTerm(q)
        if (plausible != null) {
            return bareTitleReply(plausible, session)
        }
        val streak = session.context.fallbackStreak + 1
        val lastTitle = session.context.communityTitle ?: session.focusTitle
        return ReiIaReply(
            when {
                streak >= 2 && lastTitle != null ->
                    "Ainda não fechei o que você quer. Do $lastTitle eu consigo ver nota, " +
                        "reviews e fórum agora — ou me fala outro nome que eu busco na hora."
                streak >= 2 ->
                    "Não quero te responder qualquer coisa. Me fala um nome de anime ou um " +
                        "gênero (romance, ação, comédia…) que eu já trago opções de verdade."
                else ->
                    "Essa eu não fechei ainda. É um anime que você quer que eu procure, " +
                        "ou uma recomendação por gênero? Me fala o nome ou o gênero que eu ajo."
            },
            chips = listOf("Recomenda um anime no AniList", "Recomenda um anime da minha biblioteca"),
            context = session.context.copy(
                pendingSlot = "titleOrGenre", fallbackStreak = streak,
            ),
        )
    }


    /**
     * Slot filling: se o Rei perguntou algo (pendingSlot gravado ou
     * inferido da última fala dele), a fala curta do usuário é a resposta
     * e ele age — título, gênero ou episódio, mesmo com typo. Pedido
     * explícito novo não é sequestrado.
     */

    /** Slot de título em assunto de comunidade entrega o TIPO pedido
     * (reviews/fórum/feed/episódio), nunca sempre nota. */
    private suspend fun slotCommunityReply(
        q: String,
        title: String,
        session: ReiIaSession,
    ): ReiIaReply {
        val ctx = session.context
        return when (ctx.communityKind) {
            "review" -> communityReviewsReply(title, 3, "", ctx, 0, false)
            "forum" -> communityForumReply(title, null, 3, "", ctx, 0, false)
            "episodio" -> communityForumReply(
                title, ctx.communityEpisode, 3, "", ctx, 0, false,
            )
            "feed" -> communityFeedReply(title, 3, "", ctx, 0)
            "comentarios" -> communityCommentsReply(title, ctx.communityEpisode, 3, "", ctx, 0)
            else -> communityNotaReply(
                q, title, ctx.communityKind ?: "geral", ctx,
                repeated = ctx.communityTitle?.let {
                    val a = AiLibraryGateway.normalize(it)
                    val b = AiLibraryGateway.normalize(title)
                    a == b || a.endsWith(" " + b) || b.endsWith(" " + a)
                } == true,
                thirdRepeat = session.history.lastOrNull { !it.fromUser }?.text
                    ?.startsWith("Esse mesmo") == true,
            )
        }
    }

    private suspend fun pendingSlotReply(
        q: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply? {
        val ctx = session.context
        val lastAssistant = session.history.lastOrNull { !it.fromUser }?.text
            ?.let { normalizeInformal(it) }.orEmpty()
        val inferred = when {
            containsAny(lastAssistant, "me fala um anime", "de qual anime", "me fala o nome") ->
                if (containsAny(lastAssistant, "anilist", "comunidade", "forum", "review", "nota"))
                    "communityTitle" else "title"
            containsAny(lastAssistant, "qual episodio", "qual o episodio") -> "episode"
            containsAny(lastAssistant, "qual genero", "que genero") -> "genre"
            else -> null
        }
        // Conversa social nunca vira título, mesmo com slot armado.
        if (socialReply(q, session) != null) return null
        val slot = ctx.pendingSlot ?: inferred ?: return null
        val tokens = q.split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty() || tokens.size > 12) return null
        // Pedido explícito novo manda; slot não sequestra.
        if (containsAny(
                q, "recomenda", "tanto faz", "surpreende", "surpreenda",
                "me fala um anime", "tipo ", "estilo de", "que nem",
                "parecido com", "quantos", "como ", "o que voce", "qual a nota",
                "reviews", "forum", "feed", "sem internet", "consegue",
                "o que eu estava", "meus favoritos", "conquista",
                "guarda que", "lembra que", "anota que", "obrigado", "valeu",
                "tchau", "ate mais",
            ) || Regex("^(mais|continua|e dele|e dela|e desse|e dessa|sim|nao|quero|manda|meu nome)\\b")
                .containsMatchIn(q) || containsAny(q, "da biblioteca", "de fora")
                // Pergunta nova nunca vira título do slot.
                || Regex("^(e a nota|e as|e o|quantas|quantos|quem|qual|onde|como|por que|o que)\\b")
                    .containsMatchIn(q)
                || containsAny(q, "temporada", "ja acabou", "quem fez", "quantos episodios")
                || (genreOf(q) != null && tokens.size <= 3 && slot == "communityTitle")
                || q in setOf(
                "mais", "outro", "outra", "outros", "outras", "continua",
                "dele", "dela", "desse", "dessa", "oi", "ola", "e ai",
                "primeiro", "primeira", "segundo", "segunda", "terceiro",
                "terceira", "o primeiro", "a primeira", "o segundo",
                "a segunda", "o terceiro", "a terceira",
            )
        ) return null
        // Resposta vaga nunca vira título buscado ("não sei", "qualquer um").
        if (q in setOf(
                "nao sei", "sei la", "qualquer um", "qualquer", "tanto faz",
                "esse ai", "esse", "essa", "ele", "ela", "nenhum", "nenhuma",
                "depois", "agora nao", "esquece",
            )
        ) {
            return when (slot) {
                "genre" -> synthesizeRecommend(
                    personality, session, memories, memoryEnabled,
                    quantity = ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
                    genre = null, source = ctx.source, seedTitle = null,
                    shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                    trending = true, excludeShown = true,
                )
                "episode" -> ctx.communityTitle?.let {
                    communityForumReply(it, null, 3, "", ctx, 0, false, ultimo = true)
                }
                else -> ReiIaReply(
                    "Sem problema! Me fala um gênero (romance, ação, comédia…) " +
                        "que eu separo opções, ou um nome quando lembrar.",
                    chips = listOf(
                        "Recomenda um romance no AniList",
                        "Recomenda um anime da minha biblioteca",
                    ),
                    context = ctx.copy(pendingSlot = "titleOrGenre"),
                )
            }
        }
        return when (slot) {
            "genre" -> genreOf(q)?.let { genre ->
                synthesizeRecommend(
                    personality, session, memories, memoryEnabled,
                    quantity = parseQuantity(q) ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
                    genre = genre, source = ctx.source, seedTitle = null,
                    shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                    trending = false, excludeShown = true,
                )
            }
            "episode" -> {
                val ep = Regex("""\d+""").find(q)?.value?.toIntOrNull()
                val title = ctx.communityTitle ?: session.focusTitle
                if (ep != null && title != null) {
                    communityForumReply(title, ep, 3, "", ctx, 0, false, ultimo = false)
                } else null
            }
            "titleOrGenre" -> {
                val genre = genreOf(q)
                if (genre != null && tokens.size <= 3) {
                    synthesizeRecommend(
                        personality, session, memories, memoryEnabled,
                        quantity = parseQuantity(q) ?: ctx.preferredQuantity ?: REI_DEFAULT_CARDS,
                        genre = genre, source = ctx.source, seedTitle = null,
                        shortOnly = ctx.shortOnly, longOnly = ctx.longOnly,
                        trending = false, excludeShown = true,
                    )
                } else {
                    val title = ReiIaFuzzy.correctKnownTitle(
                        q.removePrefix("o anime ").removePrefix("anime ").trim(),
                    ).corrected
                    if (ctx.intent == "community") {
                        slotCommunityReply(q, title, session)
                    } else bareTitleReply(title, session)
                }
            }
            else -> { // communityTitle / title
                val title = ReiIaFuzzy.correctKnownTitle(
                    q.removePrefix("o anime ").removePrefix("anime ")
                        .removeSuffix(" no anilist").trim(),
                ).corrected
                if (title.length < 2) null
                else if (slot == "communityTitle" || ctx.intent == "community") {
                    slotCommunityReply(q, title, session)
                } else bareTitleReply(title, session)
            }
        }
    }

    /**
     * Título solto: buscar de verdade (biblioteca → AniList), declarando a
     * interpretação quando corrigiu typo, e nunca genérico. Não achou =
     * resposta específica com o que tentou + pendência armada.
     */
    private suspend fun bareTitleReply(term: String, session: ReiIaSession): ReiIaReply {
        val ctx = session.context
        // Assunto era comunidade: título solto entrega nota/comunidade,
        // não só card (ressalva do juiz/agente Rei no print).
        if (ctx.intent == "community" && ctx.pendingSlot == null) {
            // Mesmo título de novo, logo depois da resposta dele:
            // reconhece a repetição e oferece o próximo passo, sem
            // repetir a mesma lista (print 2026-12-22 20:44).
            val ctxTitle = ctx.communityTitle
            if (ctxTitle != null) {
                val a = AiLibraryGateway.normalize(ctxTitle)
                val b = AiLibraryGateway.normalize(
                    ReiIaFuzzy.correctKnownTitle(term).corrected,
                )
                val prevUser = session.history.lastOrNull { it.fromUser }?.text
                    ?.let { normalizeInformal(it) }
                val sameTitle = a == b || a.endsWith(" " + b) || b.endsWith(" " + a)
                // Compara corrigido dos dois lados: "Pragon..." repetido
                // casa com o termo já corrigido "dragon...".
                val prevResidual = prevUser?.let {
                    extractTitleResidual(it) ?: extractCommunityTitle(it, "geral")
                }
                val repeatedAsk = (prevUser != null &&
                    AiLibraryGateway.normalize(
                        ReiIaFuzzy.correctKnownTitle(prevUser).corrected,
                    ) == b) ||
                    (prevResidual != null && AiLibraryGateway.normalize(
                        ReiIaFuzzy.correctKnownTitle(prevResidual).corrected,
                    ) == b) ||
                    // "reviews de X" -> lista -> "X": mesmo anime em
                    // assunto de comunidade é repetição, não pedido novo.
                    ctx.communityKind in setOf(
                        "forum", "episodio", "review", "comentarios", "feed",
                    )
                if (sameTitle && repeatedAsk) {
                    val en = ctx.language == "en"
                    val text = when {
                        en -> "That is the same $ctxTitle we were just looking at. " +
                            "Want a specific episode discussion, the reviews, or more topics?"
                        ctx.communityKind in setOf("forum", "episodio") ->
                            "Esse é o mesmo $ctxTitle que a gente acabou de ver no fórum. " +
                                "Quer as discussões de um episódio específico (fala o número), " +
                                "mais tópicos, ou que eu resuma um tópico e diga se o pessoal " +
                                "tá gostando ou reclamando?"
                        ctx.communityKind == "review" ->
                            "Esse é o mesmo $ctxTitle das reviews de agora há pouco. " +
                                "Fala “mais reviews” que eu trago outras, ou quer o fórum dele?"
                        else ->
                            "Esse é o mesmo $ctxTitle de agora há pouco. " +
                                "Quer a nota, as reviews ou o fórum dele?"
                    }
                    return ReiIaReply(
                        text,
                        sourceLabel = "Comunidade do AniList",
                        originLabel = "Consulta ao AniList",
                        chips = when {
                            en -> listOf("More topics", "What about the reviews?")
                            ctx.communityKind == "review" ->
                                listOf("Mais reviews", "E no fórum?", "Qual a nota dele?")
                            ctx.communityKind == "feed" ->
                                listOf("Mais atividades", "E as reviews?", "E no fórum?")
                            else -> listOf(
                                "Mais tópicos", "E as reviews?", "Resume esse tópico",
                            )
                        },
                        clearFocus = true,
                        context = ctx.copy(pendingSlot = null, fallbackStreak = 0),
                    )
                }
            }
            // Troca de anime mantém o assunto: estava nas reviews, o título
            // novo entrega reviews dele; no fórum, fórum dele.
            return when (ctx.communityKind) {
                "review" -> communityReviewsReply(term, 3, "", ctx, 0, false)
                "forum", "episodio" -> communityForumReply(
                    term, ctx.communityEpisode, 3, "", ctx, 0, false,
                )
                "feed" -> communityFeedReply(term, 3, "", ctx, 0)
                else -> communityNotaReply(term, term, "geral", ctx)
            }
        }
        val corrected = ReiIaFuzzy.correctKnownTitle(term).corrected
        val variants = ReiIaFuzzy.searchTermVariants(corrected)
        for (variant in variants) {
            when (val found = gateway.buscar(variant, 4)) {
                is AiResult.Ok -> {
                    val best = ReiIaFuzzy.bestTitleMatch(variant, found.value.map { it.title })
                    if (best != null && best.second >= 0.60) {
                        val card = found.value[best.first]
                        val repeatedLib = session.history.lastOrNull { it.cards.isNotEmpty() }
                            ?.cards?.any { it.title == card.title } == true &&
                            session.history.lastOrNull { it.fromUser }?.text
                                ?.let { normalizeInformal(it) } != null
                        val thirdLib = session.history.lastOrNull { !it.fromUser }?.text
                            ?.startsWith("Esse mesmo") == true
                        val note = if (repeatedLib && thirdLib)
                            "Continua sendo ${card.title} aqui na sua biblioteca. Quer nota, reviews ou fórum dele?"
                        else if (repeatedLib)
                            "Esse mesmo que eu achei agora há pouco: ${card.title}. Quer a nota ou as reviews dele?"
                        else if (AiLibraryGateway.normalize(card.title) !=
                            AiLibraryGateway.normalize(term)
                        ) "Achei ${card.title}, o mais perto de “$term”, na sua biblioteca:"
                        else "Achei na sua biblioteca:"
                        return ReiIaReply(
                            note,
                            sourceLabel = "Na sua biblioteca",
                            cards = found.value,
                            chips = listOf("Qual a nota dele?", "E as reviews?", "E no fórum?"),
                            focusAnimeId = card.animeId,
                            focusTitle = card.title,
                            context = ctx.copy(
                                intent = "community", source = "anilist",
                                communityKind = "geral", communityTitle = card.title,
                                pendingSlot = null, fallbackStreak = 0,
                                lastAttemptedTitle = null,
                            ),
                        )
                    }
                }
                else -> Unit
            }
        }
        var lastFailure: String? = null
        // Uma chamada só: o gateway já desce a escada de variantes.
        for (variant in listOf(corrected)) {
            when (val found = gateway.buscarAniList(variant, 4)) {
                is AiResult.Ok -> {
                    // Portão de score: sem casamento plausível não afirma
                    // card qualquer (zero genérico por chute).
                    val best = ReiIaFuzzy.bestTitleMatch(variant, found.value.map { it.title })
                    if (best == null || best.second < 0.50) {
                        // abaixo de 0,50: não afirma nem parecido
                        return ReiIaReply(
                            "Procurei “$term” e o AniList só trouxe nomes bem diferentes, " +
                                "então não vou chutar. Me fala do seu jeito de novo ou um gênero.",
                            chips = listOf("Recomenda um anime no AniList"),
                            context = ctx.copy(
                                pendingSlot = "titleOrGenre", lastAttemptedTitle = term,
                            ),
                        )
                    }
                    val card = found.value[best.first]
                    val parecidos = best.second < 0.60
                    val note = if (parecidos)
                        "Não achei exatamente “$term”, mas os mais parecidos no AniList são estes:"
                    else if (AiLibraryGateway.normalize(card.title) !=
                        AiLibraryGateway.normalize(term)
                    ) "Achei ${card.title}, o mais perto de “$term”, no AniList:"
                    else "Achei no AniList:"
                    val repeated = session.history.lastOrNull { it.cards.isNotEmpty() }
                        ?.cards?.any { it.title == card.title } == true
                    return ReiIaReply(
                        if (repeated && session.history.lastOrNull { !it.fromUser }?.text
                                ?.startsWith("Esse mesmo") == true)
                            "Continua sendo ${card.title}. Quer nota, reviews ou fórum dele?"
                        else if (repeated) "Esse mesmo que eu achei agora há pouco: ${card.title}. " +
                            "Quer a nota, as reviews ou o fórum dele?"
                        else note,
                        sourceLabel = "Segundo o AniList",
                        originLabel = "Consulta ao AniList",
                        cards = found.value,
                        chips = listOf("Qual a nota dele?", "E as reviews?", "E no fórum?"),
                        clearFocus = true,
                        context = ctx.copy(
                            intent = "community", source = "anilist",
                            communityKind = "geral", communityTitle = card.title,
                            communityAniListId = card.aniListId,
                            pendingSlot = null, fallbackStreak = 0,
                            lastAttemptedTitle = null,
                            shownAniListIds = (ctx.shownAniListIds +
                                found.value.mapNotNull { it.aniListId }).distinct().takeLast(64),
                        ),
                    )
                }
                is AiResult.Failure -> lastFailure = found.message
                is AiResult.Empty -> Unit
            }
        }
        return ReiIaReply(
            lastFailure?.let {
                "Não consegui pesquisar “$term” agora: $it Fala “tenta de novo” que eu busco outra vez."
            } ?: "Procurei “$term” na sua biblioteca e no AniList e não achei com esse nome. " +
                "Me fala do seu jeito de novo, ou um gênero, que eu continuo procurando.",
            chips = listOf("Recomenda um anime no AniList", "Recomenda um anime da minha biblioteca"),
            context = ctx.copy(
                pendingSlot = "titleOrGenre",
                lastAttemptedTitle = term,
                fallbackStreak = ctx.fallbackStreak + 1,
            ),
        )
    }

    /** Opinião/vale a pena: veredito direto com lastro da nota real. */
    private suspend fun opinionReply(q: String, session: ReiIaSession): ReiIaReply? {
        // Pedido de recomendação nunca é opinião sobre título: "me fala um
        // anime bom aí tanto faz surpreende, mas curtinho tipo one piece só
        // que bem menor" é estilo One Piece curto — "anime bom" contém
        // "e bom" e o resíduo virava título pesquisado (2026-12-22 16:39).
        if (containsAny(
                q, "quantos episodios", "quem fez", "quem criou", "estudio",
                "quantas temporadas", "ja acabou",
            )
        ) return null
        if (containsAny(
                q, "tanto faz", "surpreende", "surpreenda", "me fala um anime",
                "fala um anime", "manda um anime", "qualquer um serve",
                "escolhe um anime", "escolhe para mim", "recomenda", "sugere",
                "tipo ", "estilo de", "que nem", "parecido com",
            )
        ) return null
        // Comparação: "qual e melhor, naruto ou bleach?" / "naruto ou bleach, qual presta mais?"
        val compare = Regex("^(?:qual (?:e|eh) melhor,? )?(.+?) ou (.+?)(?:,? qual (?:e melhor|presta mais|vale mais))?$")
            .find(q)?.takeIf { containsAny(q, "melhor", "presta mais", "vale mais") }
        if (compare != null) {
            val a = ReiIaFuzzy.correctKnownTitle(compare.groupValues[1].trim()).corrected
            val b = ReiIaFuzzy.correctKnownTitle(compare.groupValues[2].trim()).corrected
            if (a.length >= 2 && b.length >= 2 && a.split(" ").size <= 5 && b.split(" ").size <= 5) {
                return communityNotaReply(
                    "qual tem nota maior, $a ou $b", a, "nota", session.context,
                ).let { first ->
                    // communityNotaReply de comparação vive no despachante;
                    // aqui busca as duas notas e compara direto.
                    first
                }.let {
                    val ra = gateway.comunidadeNota(a, language = session.context.language ?: "pt")
                    val rb = gateway.comunidadeNota(b, language = session.context.language ?: "pt")
                    if (ra is AiResult.Ok && rb is AiResult.Ok &&
                        ra.value.averageScore != null && rb.value.averageScore != null
                    ) {
                        val sa = ra.value.averageScore!!
                        val sb = rb.value.averageScore!!
                        ReiIaReply(
                            when {
                                sa == sb -> "Empate na nota: ${ra.value.card.title} e " +
                                    "${rb.value.card.title} estão com ★ ${communityScore(sa)} no AniList."
                                sa > sb -> "Eu iria de ${ra.value.card.title}: ★ ${communityScore(sa)} " +
                                    "contra ★ ${communityScore(sb)} de ${rb.value.card.title} no AniList."
                                else -> "Eu iria de ${rb.value.card.title}: ★ ${communityScore(sb)} " +
                                    "contra ★ ${communityScore(sa)} de ${ra.value.card.title} no AniList."
                            },
                            sourceLabel = "Comunidade do AniList",
                            originLabel = "Consulta ao AniList",
                            cards = listOf(ra.value.card, rb.value.card),
                            chips = listOf("E as reviews?", "E no fórum?"),
                            context = session.context.copy(
                                intent = "community", communityKind = "nota",
                                communityTitle = if (sa >= sb) ra.value.card.title else rb.value.card.title,
                                pendingSlot = null, fallbackStreak = 0,
                            ),
                        )
                    } else it
                }
            }
        }
        // "Bleach presta ou é só nostalgia minha?": o título vem ANTES de
        // presta; o resíduo depois do "ou" nunca vence.
        val leftOpinionTitle = Regex("""^(.+?) (?:presta|e bom|vale a pena)\b""").find(q)
            ?.groupValues?.get(1)?.trim()
            ?.takeIf { left ->
                left.split(" ").size <= 6 &&
                    !containsAny(left, "voce", "acha", "qual", "como", "quem", "anime bom", "um anime") &&
                    left !in setOf("anime", "ele", "ela", "esse", "essa", "isso")
            }?.let { cleanCommunityTitle(it) }
        val title = leftOpinionTitle ?: extractAfter(
            q,
            listOf(
                "o que voce acha de ", "o que voce acha do ", "o que voce acha da ",
                "o que acha de ", "o que acha do ", "o que acha da ",
                "voce acha que ", "vale a pena assistir ", "vale a pena ver ",
                "vale a pena ", "voce recomenda ", "recomenda assistir ",
                "devo assistir ", "devo ver ", "posso assistir ",
            ),
        )?.removeSuffix(" e bom")?.removeSuffix(" bom")?.trim()
            ?: (if (containsAny(q, "acha", "vale a pena", "presta", "devo") ||
                Regex("""\be bom\b""").containsMatchIn(q)
            ) {
                extractTitleResidual(q)
            } else null)
            ?: Regex("""^(.+?) e bom$""").find(q)?.groupValues?.get(1)?.trim()
            ?: Regex("""^(.+?) vale a pena$""").find(q)?.groupValues?.get(1)?.trim()
            ?: Regex("^(.+?) presta$").find(q)?.groupValues?.get(1)?.trim()
            ?: Regex("^(.+?) e bom mesmo$").find(q)?.groupValues?.get(1)?.trim()
        if (title.isNullOrBlank() || title.split(" ").size > 12) return null
        if (containsAny(title, "recomenda", "biblioteca", "genero")) return null
        val resolved = if (title in setOf(
                "mesmo", "dele", "dela", "desse", "dessa", "esse", "essa", "isso", "ele", "ela",
                "esse anime", "essa anime", "esse ai", "essa ai",
            ) || (genreOf(title) != null && title.split(" ").size <= 2)
        ) {
            session.context.communityTitle ?: session.focusTitle
                ?: session.history.lastOrNull { it.cards.isNotEmpty() }?.cards?.firstOrNull()?.title
                ?: return null
        } else title
        val clean = ReiIaFuzzy.correctKnownTitle(
            resolved.removePrefix("o anime ").removePrefix("anime ").trim(),
        ).corrected
        val reply = communityNotaReply("vale a pena e bom", clean, "geral", session.context)
        val score = Regex("★ ([0-9]+[.,][0-9]+)").find(reply.text)
            ?.groupValues?.get(1)?.replace(",", ".")?.toDoubleOrNull()
        val verdict = when {
            score == null -> reply.text
            score >= 7.5 -> "Eu acho que vale sim. " + reply.text
            score >= 6.0 -> "Eu acho mediano, depende do seu gosto. " + reply.text
            else -> "Sendo sincero, eu não empolgaria tanto. " + reply.text
        }
        return reply.copy(text = verdict)
    }

    /** Humor: acolhe curto e recomenda de verdade pelo clima. */
    private suspend fun moodReply(
        q: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply? {
        // Humor não sequestra outro pedido explícito.
        if (containsAny(
                q, "nota", "review", "forum", "quantos", "quantas",
                "sinopse", "episodio", "discussao",
                "nao quero recomendacao", "sem recomendacao",
                "parecido com", "parecida com", "semelhantes a", "semelhante a", "similar to", "na vibe de", "estilo de", "que nem",
            )
        ) return null
        // Humor negado não dispara: "não to entediado, quero rir" é rir.
        val mq = listOf(
            "nao to entediado", "nao estou entediado", "nao to entediada",
            "nao estou entediada", "nao quero chorar", "nao quero rir",
            "nao to triste", "nao estou triste", "nao to ansioso",
            "nao estou ansioso", "sem tedio",
        ).fold(q) { acc, negated -> acc.replace(negated, " ") }
        // Desejo específico manda no clima: "entediado e quero chorar" é
        // chorar, não ação (teste Reinan 2026-12-22 16:27).
        // Desejo explícito vence estado: "entediado mas nao quero acao,
        // quero algo leve pra rir" é comédia, nunca ação.
        val mood = when {
            containsAny(mq, "quero chorar", "para chorar", "emocionante") ->
                "Drama" to "Pra chorar de verdade, esses aqui pegam forte:"
            containsAny(
                mq, "quero rir", "para rir", "dar risada", "algo engracado",
                "me faz rir", "faz rir", "algo leve", "quero algo leve", "bem leve",
            ) ->
                "Comedy" to "Pra rir, esses aqui são certeiros:"
            containsAny(mq, "para dormir", "antes de dormir", "quero relaxar", "calminho") ->
                "Slice of Life" to "Pra relaxar, esses calminhos aqui:"
            containsAny(mq, "entediado", "entediada", "sem nada para fazer", "tedio") ->
                "Action" to "Tédio a gente resolve com ação boa. Separei esses pra te prender:"
            containsAny(
                mq, "estou triste", "tou triste", "to triste", "meio triste", "deprimido",
                "na bad", "depre", "me animar", "levantar o astral",
                "estou mal", "to mal", "dia ruim", "estou para baixo",
                "malzao", "to malzao", "estou malzao",
            ) ->
                "Comedy" to "Poxa, espero que melhore. Separei uns leves pra levantar o astral:"
            containsAny(mq, "relaxar", "tranquilo") ->
                "Slice of Life" to "Pra relaxar, esses calminhos aqui:"
            containsAny(mq, "ansioso", "ansiosa", "estressado", "estressada") ->
                "Slice of Life" to "Respira. Separei uns bem tranquilos pra você:"
            else -> null
        } ?: return null
        // Gênero explícito respeita negação e ordem ("triste, sem comédia,
        // quero drama" é drama): genreOf já faz isso.
        val explicitGenre = genreOf(q.replace(Regex("""\b(triste|chorar|engracado|engracada)\b"""), " "))
            ?.takeIf { it !in avoidedGenres(q) }
        // Nunca sintetizar gênero == avoid: cai para humor compatível.
        val moodGenre = mood.first.takeIf { it !in avoidedGenres(q) }
            ?: listOf("Comedy", "Slice of Life", "Adventure", "Romance")
                .firstOrNull { it !in avoidedGenres(q) }
        val explicitSource = sourceOf(q)
        val source = explicitSource ?: session.context.source
        val inner = synthesizeRecommend(
            personality, session, memories, memoryEnabled,
            quantity = parseQuantity(q) ?: session.context.preferredQuantity ?: REI_DEFAULT_CARDS,
            genre = explicitGenre ?: moodGenre, source = source, seedTitle = null,
            shortOnly = containsAny(mq, "dormir", "curto", "curtinho") &&
                !containsAny(q, "longo", "longa", "bem longo"),
            // Humor não sequestra pedido explícito: com gênero/fonte na
            // frase, nada de "em alta" trocando o que foi pedido.
            longOnly = containsAny(q, "longo", "longa", "bem longo"),
            trending = containsAny(mq, "entediado", "tedio") && moodGenre == "Action" &&
                explicitGenre == null && explicitSource == null &&
                !containsAny(mq, "bem avaliado", "bem avaliados"),
            excludeShown = true,
            avoidGenre = avoidedGenre(q),
            bemAvaliado = containsAny(q, "bem avaliado", "bem avaliados", "nota alta"),
        )
        if (inner.cards.isEmpty()) return inner
        // Com gênero ou fonte explícitos, o texto da recomendação (que diz
        // gênero, fonte e quantidade certos) fica; o humor só acolhe antes.
        // Sem pedido explícito, vale a frase do clima.
        return if (explicitGenre != null || explicitSource != null) {
            val ack = when {
                containsAny(mq, "quero chorar", "para chorar", "emocionante") ->
                    "Pra chorar de verdade, "
                containsAny(mq, "quero rir", "para rir", "dar risada", "engracado", "algo leve") ->
                    "Pra rir, "
                containsAny(mq, "entediado", "entediada", "tedio") ->
                    "Pra sair do tédio, "
                containsAny(mq, "triste", "deprimido", "na bad", "depre") ->
                    "Poxa, espero que melhore. "
                containsAny(mq, "dormir", "relaxar", "calminho", "tranquilo") ->
                    "Pra relaxar, "
                containsAny(mq, "ansioso", "ansiosa", "estressado", "estressada") ->
                    "Respira. "
                else -> ""
            }
            inner.copy(text = ack + inner.text.replaceFirstChar { it.lowercase() })
        } else {
            inner.copy(text = mood.second)
        }
    }

    /** Conversa social natural: nunca genérico, nunca rouba pedido. */
    private fun socialReply(q: String, session: ReiIaSession): ReiIaReply? {
        // Saudação/"tudo bem" com pedido concreto depois é preâmbulo, não
        // intenção: "tudo bem, qual a nota de frieren" vai pra comunidade.
        if (containsAny(
                q, "nota", "review", "forum", "recomenda", "discussao",
                "discussoes", "comunidade", "anilist", "biblioteca", "episodio",
            ) && !containsAny(q, "nao quero recomendacao", "sem recomendacao")
        ) return null
        val tokens = q.split(" ").filter { it.isNotBlank() }
        if (tokens.size > 8 && !containsAny(q, "conversa comigo", "fala comigo")) return null
        val variants = { list: List<String> -> list[session.history.size % list.size] }
        return when {
            (q == "mais ai" && session.history.none { it.cards.isNotEmpty() } &&
                session.context.intent == null) ||
            q in setOf(
                "e ai", "eai", "fala comigo", "oi rei", "ola rei", "eae",
                "salve", "salve rei", "opa", "e ai rei", "kkk", "kkkk", "oi", "ola",
                "oii", "oiii", "conversa comigo", "porque", "por que",
                "voce dorme", "estou cansado", "estou cansada", "estou sozinho",
                "estou sozinha", "seu burro", "seu burro kkk", "burro",
            ) || containsAny(q, "seu burro", "conversa comigo") ->
                ReiIaReply(
                    when {
                        containsAny(q, "cansado", "cansada") ->
                            "Descansa um pouco. Quer um anime calminho e curto pra relaxar?"
                        containsAny(q, "sozinho", "sozinha") ->
                            "Tô aqui contigo. Quer que eu separe um anime bom pra companhia?"
                        containsAny(q, "dorme") ->
                            "Não durmo não, fico aqui pra quando você chamar. Quer um anime?"
                        q in setOf("porque", "por que") ->
                            "Porque eu quero acertar do seu jeito. Me fala um gênero ou nome que eu já ajo."
                        containsAny(q, "burro") ->
                            "Foi mal se errei antes. Me fala do seu jeito, mesmo com letra trocada, que eu entendo e ajo."
                        containsAny(q, "nao quero recomendacao", "sem recomendacao") ->
                            "Tô aqui contigo, só conversa mesmo, sem recomendação agora. Me conta como você tá."
                        else -> variants(listOf(
                            "E aí! O que você quer assistir ou procurar hoje?",
                            "Fala comigo! Quer recomendação, nota de algum anime ou ver onde parou?",
                            "Opa! Me fala um gênero ou um nome que eu já procuro pra você.",
                        ))
                    },
                    chips = defaultChips(),
                )
            containsAny(q, "tudo bem", "como voce esta", "como esta voce", "como vai") ->
                ReiIaReply(
                    variants(listOf(
                        "Tudo bem por aqui! E você, quer ver o quê hoje?",
                        "Tô bem! Me conta: qual anime você tá a fim de ver?",
                    )),
                    chips = defaultChips(),
                )
            containsAny(q, "voce e inteligente", "voce e esperto", "muito inteligente") ||
                (containsAny(q, "voce e bom") && !containsAny(q, "recomenda", "em ")) ->
                ReiIaReply(
                    "Obrigado! Eu tento entender do seu jeito, mesmo com letra trocada. Testa aí: me fala um anime.",
                    chips = defaultChips(),
                )
            containsAny(q, "quem te criou", "quem criou voce", "quem fez voce") ->
                ReiIaReply(
                    "Eu sou o Rei, o assistente do ReiAnix, criado pra te ajudar com seus animes. O que você procura?",
                    chips = defaultChips(),
                )
            containsAny(q, "quantos anos voce tem", "sua idade") ->
                ReiIaReply(
                    "Idade eu não tenho, sou o assistente aqui do ReiAnix. Mas de anime eu entendo — quer uma recomendação?",
                    chips = defaultChips(),
                )
            q in setOf("tchau", "ate mais", "fui", "falou", "ate logo") ->
                ReiIaReply(
                    variants(listOf(
                        "Até mais! Quando quiser um anime, é só chamar.",
                        "Falou! Boa sessão aí.",
                    )),
                    chips = defaultChips(),
                )
            containsAny(q, "conta uma curiosidade", "curiosidade de anime") ||
                (containsAny(q, "me conta algo") && genreOf(q) == null) ->
                ReiIaReply(
                    variants(listOf(
                        "Curiosidade: One Piece passou de mil episódios e continua em exibição. Quer algo curtinho pra contrastar?",
                        "Curiosidade: o AniList guarda nota, reviews e fórum de cada anime — eu consigo ler tudo isso pra você. Quer testar com um nome?",
                        "Curiosidade: muita gente descobre anime pelo gênero que mais aparece nos favoritos. Quer que eu separe pelo seu gosto?",
                    )),
                    chips = defaultChips(),
                )
            else -> null
        }
    }


    /**
     * Detalhe factual e "tem X?": responder com dado real do card AniList
     * ou da biblioteca, honesto quando o dado não existe — nunca inventar
     * temporada/ano nem cair no genérico.
     */
    private suspend fun factualReply(q: String, session: ReiIaSession): ReiIaReply? {
        val ctx = session.context
        // "tem naruto?" / "tem naruto na biblioteca?"
        if (q.startsWith("tem ") && q.split(" ").size <= 13 &&
            !containsAny(
                q, "tem como", "tem voz", "tem internet", "tem memoria",
                "quantos episodios", "quantos eps", "quantas temporadas",
            ) &&
            // "tem review/forum/nota de X" é comunidade; "tem algum romance
            // bom" é recomendação — factual não engole nenhum dos dois.
            !containsAny(
                q, "tem review", "tem reviews", "tem forum", "tem nota",
                "tem discussao", "tem feed", "tem comunidade", "tem algum",
                "tem alguma",
            )
        ) {
            val title = q.removePrefix("tem ")
                .removeSuffix(" na minha biblioteca").removeSuffix(" na biblioteca")
                .removeSuffix(" no anilist").trim()
            if (title.length >= 2 && title !in setOf("algum", "alguma", "anime", "animes")) {
                val clean = ReiIaFuzzy.correctKnownTitle(title).corrected
                suspend fun aniListTem(): ReiIaReply {
                    val ani = gateway.buscarAniList(clean, 3)
                    val aniBest = (ani as? AiResult.Ok)?.value?.let {
                        ReiIaFuzzy.bestTitleMatch(clean, it.map { c -> c.title })
                    }
                    return if (ani is AiResult.Ok && aniBest != null && aniBest.second >= 0.50) ReiIaReply(
                        if (aniBest.second < 0.60)
                            "Na sua biblioteca não achei; no AniList os mais parecidos são estes:"
                        else "Na sua biblioteca não achei, mas no AniList tem estes:",
                        sourceLabel = "Segundo o AniList",
                        originLabel = "Consulta ao AniList",
                        cards = ani.value,
                        chips = listOf("Qual a nota dele?", "E as reviews?"),
                        context = if (aniBest.second >= 0.60) ctx.copy(
                            intent = "community", communityKind = "geral",
                            communityTitle = ani.value[aniBest.first].title,
                            pendingSlot = null, fallbackStreak = 0,
                        ) else ctx.copy(pendingSlot = "titleOrGenre", lastAttemptedTitle = title),
                    ) else ReiIaReply(
                        "Procurei “$title” na sua biblioteca e no AniList e não achei com esse nome.",
                        chips = listOf("Recomenda um anime no AniList"),
                        context = ctx.copy(pendingSlot = "titleOrGenre", lastAttemptedTitle = title),
                    )
                }
                return when (val found = gateway.buscar(clean, 4)) {
                    is AiResult.Ok -> {
                        val libBest = ReiIaFuzzy.bestTitleMatch(clean, found.value.map { it.title })
                        if (libBest == null || libBest.second < 0.50) {
                            aniListTem()
                        } else {
                            val bestCard = found.value[libBest.first]
                            ReiIaReply(
                                if (libBest.second < 0.60)
                                    "Exatamente esse não achei, mas os mais parecidos na sua biblioteca são estes:"
                                else "Tem sim! Achei na sua biblioteca:",
                                sourceLabel = "Na sua biblioteca",
                                cards = found.value,
                                chips = listOf("Qual a nota dele?", "E as reviews?"),
                                focusAnimeId = if (libBest.second >= 0.60) bestCard.animeId else null,
                                focusTitle = if (libBest.second >= 0.60) bestCard.title else null,
                                context = if (libBest.second >= 0.60) ctx.copy(
                                    intent = "community", communityKind = "geral",
                                    communityTitle = bestCard.title,
                                    pendingSlot = null, fallbackStreak = 0,
                                ) else ctx.copy(
                                    pendingSlot = "titleOrGenre", lastAttemptedTitle = title,
                                ),
                            )
                        }
                    }
                    else -> aniListTem()
                }
            }
        }
        val factual = containsAny(
            q, "quantas temporadas", "que ano saiu", "que ano lancou", "ano de lancamento",
            "ja acabou", "ja terminou", "ainda esta lancando", "ainda lanca",
            "ja acabou de lancar", "acabou de lancar", "ja terminou de lancar",
            "ainda esta saindo",
            "qual o genero de", "quais os generos de", "quantos episodios tem",
            "tem quantos episodios", "quantos episodios", "quantos eps",
            "de que ano e", "quando lancou", "quem fez", "quem criou",
            "qual o estudio", "estudio de", "autor de", "autor do", "autor da",
            "quem e o autor", "quem desenhou", "quem escreveu", "manga de",
        )
        if (!factual) return null
        // Título à esquerda: "a 2a temporada de Frieren já acabou de
        // lançar?" e "Frieren tem quantos episódios mesmo?" — nunca o rabo
        // "de lancar" nem a ordem invertida viram título.
        val coldTitle = Regex("""^(.+?) (?:ja acabou|ja terminou|acabou|terminou)(?: de (?:lancar|sair))?(?: mesmo)?$""")
            .find(q)?.groupValues?.get(1)?.trim()
            ?: Regex("""^(.+?) (?:tem quantos episodios|tem quantos eps|quantos episodios tem|quantos episodios|quantos eps)(?: mesmo)?$""")
                .find(q)?.groupValues?.get(1)?.trim()
        val rawTitle = coldTitle ?: extractAfter(
            q,
            listOf(
                "quem fez o manga de ", "quem fez o anime de ", "quem e o autor de ",
                "quem desenhou ", "quem escreveu ",
                "quantas temporadas tem ", "quantas temporadas de ", "que ano saiu ",
                "que ano lancou ", "ja acabou ", "ja terminou ", "qual o genero de ",
                "quais os generos de ", "quantos episodios tem ", "de que ano e ",
                "quando lancou ", "ano de lancamento de ", "quem fez ",
                "quem criou ", "qual o estudio de ", "estudio de ",
                "autor de ", "autor do ", "autor da ",
            ),
        )?.trim() ?: extractTitleResidual(q)
            ?: ctx.communityTitle ?: session.focusTitle ?: return null
        if (rawTitle in setOf("ele", "ela", "dele", "dela", "esse", "essa")) return null
        if (rawTitle.startsWith("de lancar") || rawTitle.startsWith("de sair")) return null
        val strippedTitle = rawTitle
            .removePrefix("manga de ").removePrefix("manga do ").removePrefix("manga da ")
            .removePrefix("anime de ").removePrefix("anime do ").removePrefix("anime da ")
            .removePrefix("autor de ").removePrefix("autor do ").removePrefix("autor da ")
            .trim()
        val cleanedTitle = cleanCommunityTitle(strippedTitle) ?: strippedTitle
        val clean = ReiIaFuzzy.correctKnownTitle(
            if (cleanedTitle == "death" && containsAny(q, "death nota", "death note"))
                "death note" else cleanedTitle,
        ).corrected
        val seasonNum = when {
            containsAny(q, "segunda temporada", "2a temporada", "temporada 2") -> 2
            containsAny(q, "terceira temporada", "3a temporada", "temporada 3") -> 3
            containsAny(q, "quarta temporada", "4a temporada", "temporada 4") -> 4
            else -> null
        }
        val searchClean = if (seasonNum != null && "season" !in clean) {
            val suffix = when (seasonNum) {
                2 -> "2nd"
                3 -> "3rd"
                else -> "${seasonNum}th"
            }
            "$clean $suffix season"
        } else {
            clean
        }
        return when (val found = gateway.buscarAniList(searchClean, 3)) {
            is AiResult.Ok -> {
                val factBest = ReiIaFuzzy.bestTitleMatch(searchClean, found.value.map { it.title })
                if (factBest == null || factBest.second < 0.50) {
                    return ReiIaReply(
                        "Procurei “$clean” no AniList e só achei nomes bem diferentes, " +
                            "então não vou afirmar detalhe de outro anime.",
                        chips = listOf("Recomenda um anime no AniList"),
                        context = ctx.copy(pendingSlot = "titleOrGenre", lastAttemptedTitle = clean),
                    )
                }
                if (factBest.second < 0.60) {
                    return ReiIaReply(
                        "Não achei exatamente “$clean”; os mais parecidos no AniList são estes. " +
                            "Me confirma qual é que eu respondo o detalhe dele.",
                        sourceLabel = "Segundo o AniList",
                        originLabel = "Consulta ao AniList",
                        cards = found.value,
                        chips = listOf("Recomenda um anime no AniList"),
                        context = ctx.copy(pendingSlot = "titleOrGenre", lastAttemptedTitle = clean),
                    )
                }
                val card = found.value[factBest.first]
                val statusPt = when (card.statusLabel) {
                    "FINISHED" -> "já acabou (finalizado no AniList)"
                    "RELEASING" -> "ainda está lançando"
                    "NOT_YET_RELEASED" -> "ainda não lançou"
                    "CANCELLED" -> "foi cancelado"
                    "HIATUS" -> "está em hiato"
                    else -> null
                }
                if (containsAny(q, "acabou", "terminou", "ainda esta lancando", "ainda lanca")) {
                    return ReiIaReply(
                        if (statusPt != null) "${card.title} $statusPt."
                        else "Achei ${card.title} no AniList, mas o status dele não veio no cadastro, " +
                            "então não vou chutar se acabou.",
                        sourceLabel = "Segundo o AniList",
                        originLabel = "Consulta ao AniList",
                        cards = listOf(card),
                        chips = listOf("Qual a nota dele?", "E as reviews?"),
                        context = ctx.copy(
                            intent = "community", communityKind = "geral",
                            communityTitle = card.title, pendingSlot = null, fallbackStreak = 0,
                        ),
                    )
                }
                if (containsAny(q, "quantos episodios", "quantos eps")) {
                    val epCount = card.detail?.let { detail ->
                        Regex("""(\d+)\s+episódios""").find(detail)
                            ?.groupValues?.get(1)?.toIntOrNull()
                    }
                    return ReiIaReply(
                        if (epCount != null) {
                            "${card.title} tem $epCount episódios, pelo AniList."
                        } else {
                            "Achei ${card.title} no AniList, mas o número de episódios " +
                                "não veio no cadastro dele, então não vou chutar."
                        },
                        sourceLabel = "Segundo o AniList",
                        originLabel = "Consulta ao AniList",
                        cards = listOf(card),
                        chips = listOf("Qual a nota dele?", "E as reviews?"),
                        context = ctx.copy(
                            intent = "community", communityKind = "geral",
                            communityTitle = card.title, pendingSlot = null, fallbackStreak = 0,
                        ),
                    )
                }
                if (containsAny(
                        q, "quem fez", "quem criou", "estudio", "autor", "manga",
                        "desenhou", "escreveu",
                    ) && !containsAny(q, "quantos episodios", "presta", "vale a pena")
                ) {
                    return ReiIaReply(
                        when {
                            containsAny(q, "manga", "autor", "desenhou", "escreveu") ->
                                "Do mangá de ${card.title} eu não tenho o autor aqui " +
                                    "no cadastro que eu consulto." +
                                    (if (!card.studio.isNullOrBlank()) {
                                        " O anime foi feito pelo estúdio ${card.studio}, pelo AniList."
                                    } else {
                                        ""
                                    })
                            !card.studio.isNullOrBlank() ->
                                "Quem fez ${card.title} foi o estúdio ${card.studio}, pelo AniList."
                            else ->
                                "Achei ${card.title} no AniList, mas o estúdio não veio no cadastro dele."
                        },
                        sourceLabel = "Segundo o AniList",
                        originLabel = "Consulta ao AniList",
                        cards = listOf(card),
                        chips = listOf("Qual a nota dele?", "E as reviews?"),
                        context = ctx.copy(
                            intent = "community", communityKind = "geral",
                            communityTitle = card.title, pendingSlot = null, fallbackStreak = 0,
                        ),
                    )
                }
                val parts = mutableListOf<String>()
                if (!card.studio.isNullOrBlank() &&
                    containsAny(q, "quem fez", "quem criou", "estudio")
                ) parts += "estúdio ${card.studio}"
                card.year?.let { parts += "lançou em $it" }
                if (card.genres.isNotEmpty()) {
                    parts += "gênero " + card.genres.joinToString(", ") { genrePt(it) }
                }
                card.detail?.lineSequence()?.firstOrNull()?.let { parts += it.lowercase() }
                ReiIaReply(
                    if (parts.isEmpty()) {
                        "Achei ${card.title} no AniList, mas esse detalhe não veio no cadastro dele."
                    } else {
                        "${card.title}: " + parts.joinToString(" · ") +
                            if (containsAny(q, "temporada"))
                                ". Temporadas separadas eu não consigo contar pelo AniList, " +
                                    "mas o card abre os detalhes completos."
                            else "."
                    },
                    sourceLabel = "Segundo o AniList",
                    originLabel = "Consulta ao AniList",
                    cards = listOf(card),
                    chips = listOf("Qual a nota dele?", "E as reviews?"),
                    context = ctx.copy(
                        intent = "community", communityKind = "geral",
                        communityTitle = card.title, pendingSlot = null,
                        fallbackStreak = 0,
                    ),
                )
            }
            is AiResult.Empty -> ReiIaReply(
                found.message, chips = listOf("Recomenda um anime no AniList"),
                context = ctx.copy(pendingSlot = "titleOrGenre", lastAttemptedTitle = clean),
            )
            is AiResult.Failure -> ReiIaReply(
                found.message + " Fala “tenta de novo” que eu pesquiso outra vez.",
                chips = listOf("Recomenda um anime no AniList"),
                context = ctx.copy(pendingSlot = "titleOrGenre", lastAttemptedTitle = clean),
            )
        }
    }

    /** Busca externa no AniList: catálogo somente leitura, card não clicável. */
    private suspend fun aniListSearchReply(
        title: String,
        notInLibraryPrefix: Boolean = false,
        limit: Int = 4,
    ): ReiIaReply = when (val result = gateway.buscarAniList(title, limit)) {
        is AiResult.Ok -> ReiIaReply(
            if (notInLibraryPrefix) "Não achei na sua biblioteca, mas no AniList achei estes:"
            else "No AniList eu achei estes:",
            sourceLabel = "Segundo o AniList",
            originLabel = "Consulta ao AniList",
            cards = result.value,
            chips = listOf("Recomenda um anime no AniList", "Como adiciono meus animes?"),
            clearFocus = true,
            context = ReiConversationContext(
                intent = "recommend", source = "anilist",
                lastQuantity = result.value.size.coerceIn(1, REI_MAX_CARDS),
                shownAniListIds = result.value.mapNotNull { it.aniListId },
            ),
        )
        is AiResult.Empty -> ReiIaReply(
            (if (notInLibraryPrefix) "Não achei “$title” na sua biblioteca. " else "") +
                result.message +
                " Se o arquivo estiver numa pasta autorizada, confere em Ajustes → Pastas e roda Atualizar biblioteca.",
            sourceLabel = "Segundo o AniList",
            originLabel = "Consulta ao AniList",
            chips = listOf("Como adiciono meus animes?", "Não encontro um anime"),
        )
        is AiResult.Failure -> ReiIaReply(
            (if (notInLibraryPrefix) "Não achei “$title” na sua biblioteca. " else "") + result.message,
            chips = listOf("Como adiciono meus animes?", "Recomenda um anime da minha biblioteca"),
        )
    }

    /** AniList indisponível: avisa honesto e oferece o que dá localmente. */
    private suspend fun aniListFailureWithLocalFallback(
        message: String,
        genre: String?,
        shortOnly: Boolean,
        quantity: Int = REI_DEFAULT_CARDS,
        excludeLocalIds: Set<Long> = emptySet(),
        session: ReiIaSession? = null,
        seedTitle: String? = null,
        longOnly: Boolean = false,
        trending: Boolean = false,
        explicitAniList: Boolean = false,
    ): ReiIaReply {
        // O fallback NÃO pode perder o assunto: intent/gênero/quantidade
        // ficam no contexto para "de fora da biblioteca" / "mais" agirem
        // direto no AniList depois (caso Reinan 2026-12-21 21:31).
        val base = session?.context ?: ReiConversationContext()
        fun fallbackContext(cards: List<AiAnimeCard>) = base.copy(
            intent = "recommend", source = "anilist", genre = genre ?: base.genre,
            seedTitle = seedTitle ?: base.seedTitle, shortOnly = shortOnly,
            longOnly = longOnly, trending = trending, lastQuantity = quantity,
            pendingQuantity = null,
            shownLocalIds = (base.shownLocalIds +
                cards.map { it.animeId }.filter { it > 0 }).distinct().takeLast(64),
            excludeShownNext = false,
        )
        // Pedido explícito de AniList/fora da biblioteca nunca é trocado
        // por biblioteca: aviso honesto curto + contexto guardado para
        // "de fora da biblioteca"/"tenta de novo" reexecutarem o pedido.
        if (explicitAniList) {
            return ReiIaReply(
                message + " Fala “de fora da biblioteca” que eu pesquiso no AniList assim que liberar.",
                chips = listOf("Recomenda um anime no AniList", "Recomenda um anime da minha biblioteca"),
                context = fallbackContext(emptyList()),
            )
        }
        return when (val local = gateway.recomendar(null, genre, shortOnly, quantity, excludeLocalIds)) {
            is AiResult.Ok -> ReiIaReply(
                message + "\n\nEnquanto isso, da sua biblioteca eu iria nestes aqui:",
                sourceLabel = "Na sua biblioteca",
                cards = local.value,
                chips = listOf("Recomenda um anime no AniList", "O que eu estava assistindo?"),
                focusAnimeId = local.value.firstOrNull()?.animeId,
                focusTitle = local.value.firstOrNull()?.title,
                context = fallbackContext(local.value),
            )
            else -> ReiIaReply(
                message,
                chips = listOf("Recomenda um anime da minha biblioteca", "Quantos animes eu tenho?"),
                context = fallbackContext(emptyList()),
            )
        }
    }

    private suspend fun detailsReply(animeId: Long, followUp: String? = null): ReiIaReply =
        when (val result = gateway.detalhesEProgresso(animeId)) {
            is AiResult.Ok -> {
                val d = result.value
                val seasonAsked = followUp?.let { seasonNumberOf(it) }
                val text = buildString {
                    append(d.card.title)
                    d.card.year?.let { append(" (").append(it).append(")") }
                    append(":\n")
                    append("• ${d.available} episódios disponíveis, ${d.watched} concluídos, faltam ${d.remaining}.\n")
                    d.nextLabel?.let { append("• Próximo não assistido: ").append(it).append(".\n") }
                    if (d.missingNumbers.isNotEmpty()) {
                        append("• Números faltando na sequência: ")
                            .append(d.missingNumbers.joinToString(", ")).append(".\n")
                    }
                    d.statusLabel?.let { append("• Seu status: ").append(it).append(".\n") }
                    d.personalRating?.let { append("• Sua nota: ").append(it).append(".\n") }
                    if (seasonAsked != null) {
                        append(
                            if (seasonAsked in d.seasons) "• A temporada $seasonAsked está na sua biblioteca.\n"
                            else "• Não vejo a temporada $seasonAsked nos arquivos deste anime.\n",
                        )
                    }
                    d.synopsis?.let { append("\nSegundo o AniList: ").append(it) }
                }.trim()
                ReiIaReply(
                    text,
                    sourceLabel = if (d.synopsis != null) "Na sua biblioteca · Segundo o AniList" else "Na sua biblioteca",
                    cards = listOf(d.card),
                    chips = listOf("E quantos faltam?", "Recomenda algo parecido"),
                    focusAnimeId = d.card.animeId,
                    focusTitle = d.card.title,
                )
            }
            is AiResult.Empty -> ReiIaReply(result.message, chips = defaultChips())
            is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
        }

    private fun resolveCandidate(q: String, candidates: List<AiAnimeCard>): AiAnimeCard? {
        val ordinal = when {
            containsAny(q, "primeiro", "primeira", "um") && q.split(" ").size <= 3 -> 0
            containsAny(q, "segundo", "segunda", "dois") && q.split(" ").size <= 3 -> 1
            containsAny(q, "terceiro", "terceira", "tres") && q.split(" ").size <= 3 -> 2
            else -> null
        }
        if (ordinal != null) return candidates.getOrNull(ordinal)
        return candidates.firstOrNull { AiLibraryGateway.normalize(it.title) in q || q in AiLibraryGateway.normalize(it.title) }
            ?.takeIf { q.length >= 3 }
    }

    private fun isFollowUp(q: String): Boolean =
        containsAny(
            q, "quantos faltam", "e o proximo", "proximo episodio", "segunda temporada",
            "terceira temporada", "temporada dele", "temporada dela", "e ele", "e esse",
            "sinopse dele", "quantos episodios",
        ) && extractTitle(q) == null

    private fun seasonNumberOf(q: String): Int? = when {
        "segunda temporada" in q -> 2
        "terceira temporada" in q -> 3
        "quarta temporada" in q -> 4
        "primeira temporada" in q -> 1
        else -> Regex("""temporada (\d+)""").find(q)?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun isActionRequest(q: String): Boolean {
        // Pergunta de ajuda ("como removo…", "onde fica…") não é pedido de ação:
        // cai no conhecimento verificado, que explica o caminho manual.
        if (containsAny(
                q, "ja esta favoritado", "esta favoritado", "ta favoritado",
                "ja esta marcado", "esta marcado", "ta marcado",
            )
        ) return false
        if (containsAny(q, "como ", "onde ", "da para eu", "posso ", "o que ", "qual ", "quando ", "duvida")) return false
        if (containsAny(
                q, "favorita esse", "favorita ele", "marca como assistido", "marca assistido",
                "exclui esse", "apaga esse", "remove esse", "muda a velocidade pra mim",
                "muda o ajuste", "abre o episodio", "abre esse anime", "toca o episodio",
                "da play", "baixa esse", "adiciona na minha lista pra mim",
                "mostra o episodio", "mostrar o episodio", "mostrar episodio",
                "exibir o episodio", "exibe o episodio", "tocar o episodio",
                "reproduzir o episodio", "favoritado", "favoritada",
                "marcado como visto", "marcado como assistido",
                "deixar salvo", "deixa salvo", "apertando um botao", "seu botao",
            )
        ) return true
        // Pedido fora da lista fixa: verbo de ação no início ("favorita naruto",
        // "abre naruto"), dirigido a mim ("voce exclui…") ou "…pra mim".
        // Recusa explicada + caminho manual, nunca execução nem "não sei" seco.
        val verbs = setOf(
            "favorita", "favoritar", "abre", "abrir", "toca", "tocar", "exclui", "excluir",
            "apaga", "apagar", "remove", "remover", "baixa", "baixar", "adiciona", "adicionar",
            "marca", "marcar", "muda", "mudar", "troca", "trocar", "coloca", "colocar",
            "tira", "tirar", "assiste", "play", "mostra", "mostrar", "exibe",
            "exibir", "reproduz", "reproduzir", "deixa", "deixar",
            "favoritado", "favoritada", "marcado", "marcada",
        )
        val tokens = q.split(" ")
        if (tokens.firstOrNull() in verbs && tokens.size >= 2) return true
        val hasVerb = tokens.any { it in verbs }
        return hasVerb && ("voce" in tokens || "pra mim" in q || "para mim" in q)
    }

    private fun extractTitle(q: String): String? {
        if (q.endsWith(" sinopse")) {
            return cleanCommunityTitle(q.removeSuffix(" sinopse").trim())
        }
        // Invertido: "frieren tem quantos episodios" — título antes.
        Regex("""^(.+?) (?:tem quantos episodios|quantos episodios tem|onde parei|quantos faltam)""")
            .find(q)?.groupValues?.get(1)?.let {
                cleanCommunityTitle(it)?.let { t -> return t }
            }
        val patterns = listOf(
            "quantos faltam de ", "quantos faltam em ", "onde parei em ", "onde parei de ",
            "meu progresso em ", "meu progresso de ", "sinopse de ", "sinopse do ",
            "fala sobre ", "detalhes de ", "proximo episodio de ", "quantos episodios tem ",
            "resumo de ", "resumo do ", "historia de ", "historia do ", "sinopse ",
            "procurar ", "buscar ", "pesquisar ", "procura ", "busca ", "acha ", "tem ", "sobre ",
        )
        for (pattern in patterns) {
            val match = Regex("""""" + Regex.escape(pattern)).find(q) ?: continue
            var rest = q.substring(match.range.last + 1).trim()
            rest = rest.removePrefix("sobre ").removePrefix("o anime ")
                .removePrefix("anime ").trim()
            if (pattern in setOf("tem ", "acha ") &&
                (rest.substringBefore(" ") in setOf(
                    "quantos", "quantas", "qual", "algo", "algum", "alguma",
                    "review", "reviews", "nota", "forum", "discussao",
                ) || " sobre " in rest)
            ) continue
            val title = cleanCommunityTitle(rest) ?: continue
            val titleToks = title.split(" ")
            if (titleToks.size >= 2 &&
                titleToks[0] in setOf("meus", "minhas", "meu", "minha") &&
                titleToks[1] in setOf(
                    "bagulho", "bagulhos", "coisa", "coisas", "treco",
                    "negocio", "animes",
                )
            ) continue
            if (title in setOf(
                    "ele", "esse", "isso", "esse anime", "essa anime",
                    "biblioteca", "minha biblioteca",
                )
            ) continue
            return title
        }
        return null
    }

    private fun extractAfter(q: String, markers: List<String>): String? {
        for (marker in markers) {
            val index = q.indexOf(marker)
            if (index >= 0) {
                val rest = q.substring(index + marker.length).trim()
                    .removePrefix("o ").removePrefix("a ").trim()
                if (rest.length >= 2) return rest
            }
        }
        return null
    }

    private fun genrePt(genre: String): String = when (genre) {
        "Action" -> "ação"; "Adventure" -> "aventura"; "Comedy" -> "comédia"
        "Drama" -> "drama"; "Fantasy" -> "fantasia"; "Horror" -> "terror"
        "Music" -> "música"; "Mystery" -> "mistério"; "Psychological" -> "psicológico"
        "Romance" -> "romance"; "Sci-Fi" -> "ficção científica"; "Slice of Life" -> "slice of life"
        "Sports" -> "esporte"; "Supernatural" -> "sobrenatural"; "Thriller" -> "suspense"
        else -> genre.lowercase()
    }


    /** Fonte é ordem: vale a ÚLTIMA menção; negação antes/depois inverte.
     * "nada da biblioteca" = AniList; "da biblioteca não, do anilist" =
     * AniList; "que não seja do anilist" = biblioteca; "dos meus" =
     * biblioteca (agente recomendação 2026-12-22). */
    private fun sourceOf(q: String): String? {
        val lib = listOf(
            "da minha biblioteca", "da biblioteca", "na minha biblioteca",
            "na biblioteca", "biblioteca", "do meu acervo", "minha colecao",
            "da minha colecao", "dos meus", "so os meus", "os que eu tenho",
            "que eu ja tenho", "de dentro", "no meu celular",
            "que eu tenho aqui", "da minha mesmo", "salvos aqui", "salvo aqui",
                "ja tao salvos", "ja estao salvos", "tao salvos", "estao salvos",
                "os salvos", "dos salvos", "da minha lista", "minha lista",
                "que ja baixei", "ja baixados", "ja baixei", "de casa",
                "aqui no app", "no aparelho",
            "sem ser do anilist", "sem ser no anilist", "nada de anilist",
            "nao quero do anilist", "que nao seja do anilist",
        )
        val ani = listOf(
            "no anilist", "do anilist", "pelo anilist", "anilist",
            "fora da biblioteca", "fora da minha biblioteca", "de fora",
            "fora dela", "fora dai", "externo", "que eu nao tenho",
            "que nao tenho", "novos para mim", "novidade", "que ainda nao baixei",
                "que nao baixei", "nao tao salvos", "nao estao salvos",
                "que nao tao salvos", "fora daqui", "de fora daqui",
                "que nao tenho aqui", "nao tenho aqui",
            // Negação da biblioteca É pedido de AniList, mesmo no fim de
            // frase longa: "de fora da biblioteca, mas sem ser da minha
            // biblioteca mesmo" (teste Reinan 2026-12-22 16:27).
            "sem ser da biblioteca", "sem ser da minha biblioteca",
            "sem ser de la", "nada da biblioteca", "nada da minha biblioteca",
            "nao quero da biblioteca", "nao quero da minha biblioteca",
            "que nao seja da biblioteca", "que nao seja da minha biblioteca",
        )
        fun lastHit(terms: List<String>): Pair<Int, Boolean>? {
            // Coleta todas as menções: quando uma frase longa contém a
            // curta ("sem ser do anilist" contém "anilist"), a negação da
            // frase inteira manda, não a do pedaço.
            val hits = mutableListOf<Triple<Int, Boolean, Int>>()
            for (t in terms) {
                var i = q.indexOf(t)
                while (i >= 0) {
                    val before = q.substring(maxOf(0, i - 22), i)
                    val after = q.substring(i + t.length).take(12)
                    val neg = Regex(
                        """(nao quero|que nao seja|nao seja|sem ser( mesmo)?|sem vir|nada d\w*|menos|nao|sem|exceto|fora d\w*|longe d\w*|evita( o| a)?)\s*$""",
                    ).containsMatchIn(before) ||
                        Regex("""^ (nao|nunca)\b""").containsMatchIn(after)
                    hits += Triple(i, neg, t.length)
                    i = q.indexOf(t, i + t.length)
                }
            }
            val last = hits.maxByOrNull { it.first } ?: return null
            val phrase = hits
                .filter { it.first <= last.first && it.first + it.third >= last.first }
                .minByOrNull { it.first } ?: last
            return last.first to phrase.second
        }
        val l = lastHit(lib)
        val a = lastHit(ani)
        val libHit = l?.takeIf { hit ->
            a == null || hit.first !in a.first..(a.first + 24)
        }
        return when {
            libHit == null && a == null ->
                if (containsAny(
                        q, "sem internet", "offline", "sem conexao", "sem wifi",
                        "sem wi fi", "modo aviao", "sem rede", "sem sinal",
                        "sem net", "internet caiu", "desconectado", "sem dados",
                    )
                ) "library" else null
            a == null || (libHit != null && libHit.first > a.first) ->
                if (libHit!!.second) "anilist" else "library"
            else -> if (a.second) "library" else "anilist"
        }
    }

    private fun genreOf(q: String): String? {
        val genres = mapOf(
            "romance" to "Romance", "romances" to "Romance",
            "comedy" to "Comedy", "action" to "Action", "asao" to "Action",
            "assao" to "Action", "dramma" to "Drama",
            "comedia" to "Comedy", "comedias" to "Comedy",
            "acao" to "Action", "acoes" to "Action",
            "drama" to "Drama", "dramas" to "Drama",
            "fantasia" to "Fantasy", "fantasias" to "Fantasy",
            "ficcao" to "Sci-Fi",
            "terror" to "Horror", "misterio" to "Mystery", "aventura" to "Adventure",
            "esporte" to "Sports", "musica" to "Music", "psicologico" to "Psychological",
            "suspense" to "Thriller", "sobrenatural" to "Supernatural",
            "fatia de vida" to "Slice of Life", "slice of life" to "Slice of Life",
            "shounen" to "Action", "shonen" to "Action",
            "isekai" to "Fantasy", "shoujo" to "Romance", "seinen" to "Drama",
            "mecha" to "Sci-Fi", "escolar" to "Slice of Life",
            "engracado" to "Comedy", "engracada" to "Comedy",
            "romantico" to "Romance", "romantica" to "Romance",
            "assustador" to "Horror", "assustadora" to "Horror",
            "luta" to "Action", "robo" to "Sci-Fi", "fofinho" to "Slice of Life",
            "triste" to "Drama", "chorar" to "Drama", "emocional" to "Drama",
                "detetive" to "Mystery", "detetives" to "Mystery",
                "policial" to "Mystery", "investigacao" to "Mystery",
                "garota magica" to "Fantasy", "mahou shoujo" to "Fantasy",
                "josei" to "Romance", "cyberpunk" to "Sci-Fi",
                "guerra" to "Adventure", "historico" to "Drama",
                "leve" to "Comedy", "levinho" to "Comedy", "levinha" to "Comedy",
                "para rir" to "Comedy",
        )
        // Gênero negado ("não quero romance, recomenda ação") não conta;
        // entre os citados vale o último.
        var best: Pair<Int, String>? = null
        for ((key, value) in genres) {
            // Fronteira de palavra: "recomendação"/"ficção" não viram Ação.
            for (m in Regex("\\b" + Regex.escape(key) + "\\b").findAll(q)) {
                val idx = m.range.first
                val before = q.substring(maxOf(0, idx - 18), idx)
                val negated = containsAny(
                    before, "nao quero", "nao ", "sem ", "nada de", "evita", "odeio",
                    "menos ", "exceto ", "tirando ", "detesto ", "nao curto",
                )
                if (!negated && (best == null || idx > best!!.first)) best = idx to value
            }
        }
        return best?.second
    }

    private fun avoidedGenres(q: String): Set<String> {
        val genres = mapOf(
            "romance" to "Romance", "comedia" to "Comedy", "acao" to "Action",
            "drama" to "Drama", "fantasia" to "Fantasy", "terror" to "Horror",
            "aventura" to "Adventure", "misterio" to "Mystery", "suspense" to "Thriller",
            "esporte" to "Sports", "musica" to "Music", "sobrenatural" to "Supernatural",
            "ficcao" to "Sci-Fi", "slice of life" to "Slice of Life",
            "psicologico" to "Psychological", "romantica" to "Romance",
            "romantico" to "Romance", "detetive" to "Mystery",
            "policial" to "Mystery", "leve" to "Comedy",
        )
        return genres.entries.filter { (key, _) ->
            var idx = q.indexOf(key); var neg = false
            while (idx >= 0) {
                // Só o trecho antes do gênero no mesmo segmento: em
                // "nao acao, comedia" a comédia é o pedido, não a negação.
                val segment = q.substring(0, idx).substringAfterLast(",")
                    .substringAfterLast(" mas ").takeLast(22)
                if (containsAny(segment, "nao quero", "nao ", "sem ", "nada de", "evita", "odeio",
                    "menos ", "exceto ", "tirando ", "detesto ", "nao curto", "nao gosto")) neg = true
                if (Regex("""^ (nao|nunca)\b""").containsMatchIn(q.substring(idx + key.length))) neg = true
                idx = q.indexOf(key, idx + key.length)
            }
            neg
        }.map { it.value }.toSet()
    }

    private fun avoidedGenre(q: String): String? = avoidedGenres(q).firstOrNull()

    private fun mathReply(q: String): ReiIaReply? {
        var expr = q.removePrefix("quanto e ").removePrefix("calcula ").removePrefix("quanto da ")
            .replace("vezes", "*").replace("dividido por", "/").replace("mais", "+")
            .replace("menos", "-").replace(",", ".").trim()
        // "7 episodios de 24 minutos" / "7 x 24"
        Regex("""(\d+(?:\.\d+)?)\s*(?:episodios|eps|ep)\s+de\s+(\d+(?:\.\d+)?)""").find(expr)?.let {
            val total = it.groupValues[1].toDouble() * it.groupValues[2].toDouble()
            return ReiIaReply("${format(it.groupValues[1].toDouble())} × ${format(it.groupValues[2].toDouble())} = ${format(total)} minutos.")
        }
        if (!Regex("""^[\d\s.+\-*/()]+$""").matches(expr) || !expr.any { it in "+-*/" }) return null
        val value = runCatching { MathParser(expr).parse() }.getOrNull() ?: return null
        if (!value.isFinite()) return ReiIaReply("Essa conta não tem resultado finito.")
        return ReiIaReply("$expr = ${format(value)}")
    }

    private fun conversionReply(q: String): ReiIaReply? {
        val match = Regex(
            """(\d+(?:[.,]\d+)?)\s*(km|m|cm|kg|g|litros|litro|l|ml|horas|hora|h|minutos|minuto|min|segundos|segundo|s|gb|mb|celsius|fahrenheit)\s+(?:em|para|pra)\s+(km|m|cm|kg|g|litros|litro|l|ml|horas|hora|h|minutos|minuto|min|segundos|segundo|s|gb|mb|celsius|fahrenheit)""",
        ).find(q) ?: return null
        val value = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return null
        val from = match.groupValues[2]; val to = match.groupValues[3]
        val result = convert(value, from, to) ?: return ReiIaReply("Não sei converter $from para $to.")
        return ReiIaReply("${format(value)} $from = ${format(result)} $to")
    }

    private fun convert(value: Double, from: String, to: String): Double? {
        fun base(unit: String): Pair<String, Double>? = when (unit) {
            "km" -> "dist" to 1000.0; "m" -> "dist" to 1.0; "cm" -> "dist" to 0.01
            "kg" -> "mass" to 1000.0; "g" -> "mass" to 1.0
            "litros", "litro", "l" -> "vol" to 1000.0; "ml" -> "vol" to 1.0
            "horas", "hora", "h" -> "time" to 3600.0; "minutos", "minuto", "min" -> "time" to 60.0
            "segundos", "segundo", "s" -> "time" to 1.0
            "gb" -> "data" to 1024.0; "mb" -> "data" to 1.0
            else -> null
        }
        if (from == "celsius" && to == "fahrenheit") return value * 9 / 5 + 32
        if (from == "fahrenheit" && to == "celsius") return (value - 32) * 5 / 9
        val a = base(from) ?: return null
        val b = base(to) ?: return null
        if (a.first != b.first) return null
        return value * a.second / b.second
    }

    private fun timeReply(q: String): ReiIaReply? {
        val now = Date()
        return when {
            containsAny(q, "que horas", "hora agora", "horas sao") -> ReiIaReply(
                "Agora são " + SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(now) + ".",
            )
            containsAny(q, "que dia e hoje", "data de hoje", "dia da semana") -> ReiIaReply(
                "Hoje é " + SimpleDateFormat("EEEE, d 'de' MMMM 'de' yyyy", Locale("pt", "BR")).format(now) + ".",
            )
            containsAny(q, "quantos dias faltam para o ano novo", "dias para o ano novo") -> {
                val calendar = Calendar.getInstance()
                val end = Calendar.getInstance().apply {
                    set(Calendar.MONTH, Calendar.DECEMBER); set(Calendar.DAY_OF_MONTH, 31)
                }
                val days = ((end.timeInMillis - calendar.timeInMillis) / 86_400_000L).toInt()
                ReiIaReply("Faltam $days dias para 31 de dezembro.")
            }
            else -> null
        }
    }

    private fun format(value: Double): String =
        if (value == value.roundToInt().toDouble() && kotlin.math.abs(value) < 1e15) {
            value.roundToInt().toString()
        } else {
            String.format(Locale("pt", "BR"), "%.4f", value).trimEnd('0').trimEnd(',')
        }

    private fun containsAny(q: String, vararg parts: String): Boolean = parts.any { it in q }

    companion object {
        fun normalizeInformal(raw: String): String {
            var q = AiLibraryGateway.normalize(raw)
            // Forma junta que o usuário digita ("oque e voce?"): separa antes
            // dos gatilhos, senão a identidade não dispara.
            q = q.replace(Regex("""\boque\b"""), "o que").replace(Regex("""\boq\b"""), "o que")
            q = q.replace(Regex("""\bqnts\b"""), "quantos").replace(Regex("""\bqnt\b"""), "quanto")
                .replace("quero sabe", "quero saber").replace("recomeda", "recomenda").replace("rcomenda", "recomenda")
                .replace(Regex("""\bk{3,}\b"""), "kkk")
                .replace(Regex("""\b(rs){2,}\b"""), "kkk")
            // Letras alongadas: "muitooo" -> "muito", "siim" fica (mapa).
            q = q.replace(Regex("""([a-z])\1{2,}""")) { m ->
                if (m.groupValues[1] == "k") "kkk" else m.groupValues[1]
            }
            // Número colado: "ep12" -> "episodio 12", "3animes" -> "3 animes".
            q = q.replace(Regex("""\bep(\d+)\b"""), "episodio $1")
                .replace(Regex("""(\d+)(animes|episodios|reviews|opcoes)\b"""), "$1 $2")
            // "to" só vira "estou" antes de verbo ("to love ru" intacto).
            q = q.replace(
                Regex("\\bto (afim|querendo|assistindo|vendo|gostando|cansado|cansada|sem|com)\\b"),
                "estou $1",
            )
            val slang = mapOf(
                " vc " to " voce ", " vcs " to " voces ", " pq " to " porque ",
                " tb " to " tambem ", " tbm " to " tambem ", " ep " to " episodio ",
                " eps " to " episodios ", " fav " to " favorito ",
                " qtos " to " quantos ", " qto " to " quanto ", " ta " to " esta ",
                " pra " to " para ", " pro " to " para o ", " hj " to " hoje ",
                " agr " to " agora ", " dps " to " depois ", " msm " to " mesmo ",
                " cmg " to " comigo ", " ngm " to " ninguem ", " td " to " tudo ",
                " mt " to " muito ", " mto " to " muito ", " blz " to " beleza ",
                " vlw " to " valeu ", " pfv " to " por favor ", " obg " to " obrigado ",
                " kd " to " cade ", " sla " to " sei la ", " ce " to " voce ",
                " naum " to " nao ", " naoo " to " nao ", " simm " to " sim ",
                " tava " to " estava ", " trez " to " tres ", " doiz " to " dois ",
                " seix " to " seis ", " quato " to " quatro ",
                " qntos " to " quantos ", " qanto " to " quanto ",                 " anislist " to " anilist ", " anilits " to " anilist ",
                " bibloteca " to " biblioteca ", " forun " to " forum ",
                " reviu " to " review ", " discusao " to " discussao ",
                " recomedacao " to " recomendacao ", " episdio " to " episodio ",
                " sinco " to " cinco ", " oitu " to " oito ", " quantus " to " quantos ",
                " seiz " to " seis ", " cete " to " sete ", " novi " to " nove ",
                " des " to " dez ", " doisz " to " dois ",
                " seite " to " sete ", " treis " to " tres ", " quatru " to " quatro ",
                " noive " to " nove ", " deiz " to " dez ", " qro " to " quero ",
                " pfvr " to " por favor ", " aki " to " aqui ",
                " segumda " to " segunda ", " primeia " to " primeira ",
                " terceria " to " terceira ", " romanses " to " romances ",
                " romanse " to " romance ", " comedias " to " comedia ",
                " asao " to " acao ", " acão " to " acao ",
            )
            q = " $q "
            slang.forEach { (from, to) -> q = q.replace(from, to) }
            return q.trim().replace(Regex("""\s+"""), " ")
        }

        fun defaultChips(): List<String> = listOf(
            "O que eu estava assistindo?",
            "Quantos animes eu tenho?",
            "Recomenda um romance curto no AniList",
            "Recomenda um anime da minha biblioteca",
            "Quais são meus favoritos?",
            "Como estou no Colecionador?",
        )
    }
}

/** Parser aritmético seguro (sem eval): + - * / parênteses e unário. */
private class MathParser(private val text: String) {
    private var pos = 0
    fun parse(): Double {
        val value = expression()
        skipSpaces()
        require(pos == text.length) { "trailing" }
        return value
    }
    private fun expression(): Double {
        var value = term()
        while (true) {
            skipSpaces()
            when (peek()) {
                '+' -> { pos++; value += term() }
                '-' -> { pos++; value -= term() }
                else -> return value
            }
        }
    }
    private fun term(): Double {
        var value = factor()
        while (true) {
            skipSpaces()
            when (peek()) {
                '*' -> { pos++; value *= factor() }
                '/' -> { pos++; value /= factor() }
                else -> return value
            }
        }
    }
    private fun factor(): Double {
        skipSpaces()
        return when (peek()) {
            '-' -> { pos++; -factor() }
            '+' -> { pos++; factor() }
            '(' -> {
                pos++; val value = expression(); skipSpaces()
                require(peek() == ')') { "paren" }; pos++; value
            }
            else -> {
                val start = pos
                while (pos < text.length && (text[pos].isDigit() || text[pos] == '.')) pos++
                require(pos > start) { "number" }
                text.substring(start, pos).toDouble()
            }
        }
    }
    private fun peek(): Char? = text.getOrNull(pos)
    private fun skipSpaces() { while (pos < text.length && text[pos] == ' ') pos++ }
}
