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
    suspend fun reply(
        rawQuestion: String,
        personality: ReiIaPersonality,
        session: ReiIaSession,
        memories: List<String>,
        memoryEnabled: Boolean,
    ): ReiIaReply {
        val question = rawQuestion.trim().take(1000)
        val q = normalizeInformal(question)

        if (ReiIaStore.looksSensitive(question)) {
            return ReiIaReply(
                "Isso parece dado sensível (chave, senha ou documento). Não vou guardar esse trecho. " +
                    "Evita colar esse tipo de coisa na conversa, tá?",
                chips = defaultChips(),
            )
        }

        // Memória: só pedido explícito vira proposta confirmável. Nunca automática.
        // Interruptor desligado controla de verdade: nem propõe nem confirma.
        Regex("""^(lembra|guarda|anota) que (.+)$""").find(q)?.let { match ->
            val fact = question.substringAfter("que ", "").trim().trimEnd('.').take(200)
            if (fact.length >= 3 && !ReiIaStore.looksSensitive(fact)) {
                if (!memoryEnabled) {
                    return ReiIaReply(
                        "Sua memória está desligada, então não vou guardar isso. " +
                            "Se quiser ligar, toca no menu ⋮ aqui em cima e ativa “Memória”; " +
                            "aí você me pede de novo e eu peço sua confirmação antes de guardar.",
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
                "O que você confirmou para eu lembrar:\n" + memories.joinToString("\n") { "• $it" } +
                    (if (!memoryEnabled) "\nA memória está desligada: não guardo nada novo até você ligar no menu ⋮." else ""),
                chips = defaultChips(),
            )
        }

        // Pedido de ação: fase 1 é zero ação sobre biblioteca/dados do app.
        if (isActionRequest(q)) {
            val help = knowledge.bestFor(q)
            return ReiIaReply(
                "Eu consigo te ajudar consultando e explicando: não altero sua biblioteca nem seus arquivos " +
                    "e não abro telas nem episódios por você." +
                    (help?.let { "\n\n" + it.render() } ?: "\nMe pergunta onde fica que eu te mostro o caminho."),
                sourceLabel = help?.let { "Da ajuda do ReiAnix" },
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
                    ReiIaPersonality.TECNICO -> "Oi. Consulto sua biblioteca local, progresso, coleções e conquistas, somente leitura."
                    ReiIaPersonality.AMIGAVEL -> "Oi! Eu sou o Rei. Posso procurar um anime pelo nome " +
                        "na sua biblioteca ou no AniList, recomendar por gênero, dizer onde você parou, " +
                        "falar das suas conquistas e explicar como usar o ReiAnix. O que você gosta de assistir?"
                },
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
            ) && "reianix" !in q
        ) {
            return ReiIaReply(
                "Eu sou o Rei, o mascote e assistente virtual do ReiAnix! Estou aqui para te ajudar " +
                    "a encontrar animes, organizar sua biblioteca, tirar dúvidas sobre o " +
                    "aplicativo e muito mais.",
                chips = defaultChips(),
            )
        }
        if (containsAny(
                q, "o que o rei pode fazer", "o que a anix pode fazer", "o que a rei ia pode fazer",
                "o que voce pode fazer", "o que voce sabe fazer", "o que voce faz",
                "o que o rei faz", "o que voce consegue fazer", "voce consegue fazer o que",
                "o que sabe fazer", "como voce pode me ajudar", "me ajuda com o que",
                "suas capacidades", "voce sabe tudo", "voce aprende sozinho",
            )
        ) {
            return ReiIaReply(
                "Eu posso te ajudar a encontrar animes na sua biblioteca e no AniList, recomendar " +
                    "pelo seu gosto, dizer onde você parou, mostrar seus favoritos e coleções, " +
                    "falar das suas conquistas, explicar como usar o ReiAnix e fazer contas e conversões.\n" +
                    "Eu ainda não consigo abrir telas nem episódios, alterar sua biblioteca ou ajustes, " +
                    "adicionar anime, baixar ou assistir online, nem falar por voz — quem toca e decide " +
                    "é você, e eu te mostro o caminho.",
                sourceLabel = "Da ajuda do ReiAnix",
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
                            "\nEpisódios concluídos: ${c.episodesCompleted} · Animes concluídos: ${c.animesCompleted}." +
                            "\nO caminho manual é Perfil → Conquistas.",
                        sourceLabel = "Na sua biblioteca",
                        chips = listOf("O que eu estava assistindo?", "Quantos animes eu tenho?"),
                    )
                }
                is AiResult.Empty -> ReiIaReply(result.message, chips = defaultChips())
                is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
            }
        }

        if (containsAny(
                q, "quantos animes", "quantos episodios", "tamanho da biblioteca",
                "quantos favoritos", "quantos assistindo", "minha biblioteca tem",
            )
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
                "historico", "assisti recentemente", "ultimos assistidos", "o que assisti",
            ) && extractTitle(q) == null
        ) {
            return when (val result = gateway.continuarEHistorico()) {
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

        if (containsAny(q, "meus favoritos", "minha lista", "minhas colecoes", "quais colecoes")) {
            return when (val result = gateway.favoritosEColecoes()) {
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
            q, "eu perguntei", "nao foi isso", "voce entendeu errado", "entendeu errado",
            "nao e isso que eu", "eu quis dizer", "quis dizer",
        )
        val asksDownloadPlaces = (containsAny(q, "baixar", "abaixar", "download", "baixo um anime", "baixo anime") ||
            (containsAny(q, "site", "lugares", "lugar") && containsAny(q, "assistir", "anime"))) &&
            containsAny(
                q, "lugar", "site", "onde", "quais", "como", "quero", "recomenda",
                "pra assistir", "para assistir",
            )
        val asksWhereToWatch = containsAny(
            q, "onde assistir", "onde assisto", "plataforma", "streaming",
            "anime online", "animes online", "video online", "assistir online", "online para assistir", "online pra assistir",
        )
        if ((asksDownloadPlaces || asksWhereToWatch) &&
            !containsAny(q, "como o reianix funciona", "como funciona o reianix")
        ) {
            val apology = if (isCorrection) "Você tem razão, desculpa — eu entendi errado. " else ""
            return ReiIaReply(
                apology + "Eu entendo que você quer praticidade pra assistir, mas não posso recomendar " +
                    "sites ou links para baixar animes de forma não oficial. O ReiAnix também não baixa " +
                    "nem transmite episódios: ele organiza os vídeos que já estão no seu aparelho.\n\n" +
                    "O que eu posso fazer é te ajudar a encontrar qualquer obra na sua biblioteca ou no " +
                    "catálogo do AniList, conferir sinopse, nota e gêneros, e te orientar a procurar nas " +
                    "plataformas oficiais de streaming. Se você já tem os arquivos no aparelho, eu te " +
                    "explico como adicionar a pasta no ReiAnix. Qual anime você está procurando?",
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
                "Eu não tenho voz: nossa conversa é por texto aqui mesmo. Mas posso te ajudar " +
                    "a encontrar animes, organizar sua biblioteca e tirar dúvidas sobre o ReiAnix.",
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
                "Eu não navego livremente pela internet, mas uso a busca interna do AniList, que já faz " +
                    "parte do ReiAnix, para procurar títulos, sinopses, notas e gêneros fora da sua " +
                    "biblioteca. Se você lembrar o nome ou o gênero de um anime que quer achar, " +
                    "me fala que eu procuro para você.",
                chips = listOf("Recomenda um anime no AniList", "O que está em alta no AniList?"),
                clearFocus = true,
            )
        }
        if (isCorrection) {
            return ReiIaReply(
                "Você tem razão, desculpa — eu entendi errado. Me fala de novo do seu jeito que eu " +
                    "respondo a pergunta certa: é sobre um anime específico, uma recomendação, seu " +
                    "progresso ou como usar alguma parte do ReiAnix?",
                chips = defaultChips(),
            )
        }
        if (q in setOf("mas to", "to sim", "aham", "entendi", "beleza", "ta bom", "ok")) {
            return ReiIaReply(
                "Então me conta: o que você gosta de assistir? Posso recomendar algo do AniList pelo " +
                    "seu gosto, ou a gente olha onde você parou na sua biblioteca.",
                chips = listOf("Recomenda um anime no AniList", "O que eu estava assistindo?"),
            )
        }

        if (containsAny(
                q, "recomenda", "recomendacao", "sugere", "o que assistir", "algo parecido",
                "em alta", "trending", "estilo de", "que nem", "me indica", "indica um",
                "queria um anime", "quero um anime",
            )
        ) {
            if (containsAny(q, "hentai", "ecchi", "adulto", "pornograf")) {
                return ReiIaReply(
                    "Recomendação adulta eu não faço. Posso recomendar romance, comédia, ação, " +
                        "fantasia e outros gêneros, da sua biblioteca ou do AniList.",
                    chips = listOf("Recomenda um romance no AniList", "Recomenda um anime da minha biblioteca"),
                )
            }
            val genre = genreOf(q)
            val shortOnly = containsAny(q, "curto", "curta", "curtinho", "curtinha", "poucos episodios")
            val trending = containsAny(q, "em alta", "trending", "bombando")
            val wantsLibraryOnly = containsAny(
                q, "da minha biblioteca", "do meu acervo", "que eu ja tenho", "que eu tenho",
                "nao do anilist", "nao no anilist", "sem anilist", "nao quero do anilist",
                "nada de anilist",
            )
            // "tipo" coloquial ("tipo, se eu quiser…") não é título-semente:
            // semente longa ou com verbo de pedido é descartada, nunca vira
            // termo de busca local/AniList.
            val seedTitle = extractAfter(
                q,
                listOf("no estilo de", "estilo de", "parecido com", "parecida com", "que nem", "igual a", "tipo"),
            )
                ?.replace(" qual voce recomenda", "")
                ?.replace(" mais bem curtinho", "")?.replace(" bem curtinho", "")
                ?.replace(" mais curtinho", "")?.replace(" curtinho", "")
                ?.replace(" mais curto", "")?.replace(" curto", "")
                ?.removeSuffix(" no anilist")?.trim()
                ?.takeIf { seed ->
                    seed.split(" ").size <= 6 && !containsAny(
                        seed, "recomenda", "lugar", "baixar", "abaixar", "quero",
                        "assistir", "biblioteca", "site",
                    )
                }
            var seedId: Long? = null
            if (seedTitle != null) {
                when (val found = gateway.buscar(seedTitle, 3)) {
                    is AiResult.Ok -> seedId = found.value.firstOrNull()?.animeId
                    else -> Unit
                }
            }
            if (seedId == null && containsAny(q, "parecido", "parecida") && seedTitle == null) {
                seedId = session.focusAnimeId
            }

            // Semente na biblioteca e sem pedido externo: parecido local, como antes.
            if (seedId != null && wantsLibraryOnly) {
                return when (val result = gateway.recomendar(seedId, genre, shortOnly)) {
                    is AiResult.Ok -> ReiIaReply(
                        "Separei ${result.value.size} opções da sua biblioteca parecidas" +
                            (seedTitle?.let { " com $it" } ?: "") + " para você:",
                        sourceLabel = "Na sua biblioteca",
                        cards = result.value,
                        chips = listOfNotNull(
                            seedTitle?.let { "Recomenda algo parecido com $it no AniList" },
                            "Recomenda um anime no AniList",
                        ),
                        focusAnimeId = result.value.firstOrNull()?.animeId,
                        focusTitle = result.value.firstOrNull()?.title,
                    )
                    is AiResult.Empty -> ReiIaReply(
                        result.message + " Quer que eu procure parecidos no AniList?",
                        chips = listOfNotNull(
                            seedTitle?.let { "Recomenda algo parecido com $it no AniList" },
                            "Recomenda um anime no AniList",
                        ),
                    )
                    is AiResult.Failure -> ReiIaReply(result.message, chips = defaultChips())
                }
            }

            if (wantsLibraryOnly) {
                return when (val result = gateway.recomendar(null, genre, shortOnly)) {
                    is AiResult.Ok -> ReiIaReply(
                        if (shortOnly) "Separei ${result.value.size} opções curtinhas da sua biblioteca, com poucos episódios disponíveis:"
                        else "Da sua biblioteca, eu iria nestes ${result.value.size}:",
                        sourceLabel = "Na sua biblioteca",
                        cards = result.value,
                        chips = listOf("Recomenda um anime no AniList", "O que eu estava assistindo?"),
                        focusAnimeId = result.value.firstOrNull()?.animeId,
                        focusTitle = result.value.firstOrNull()?.title,
                    )
                    is AiResult.Empty -> ReiIaReply(
                        result.message + " Quer uma recomendação do AniList, fora da biblioteca?",
                        chips = listOf("Recomenda um anime no AniList", "Como adiciono meus animes?"),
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
            if (seedTitle != null) {
                when (val seed = gateway.buscarAniList(seedTitle, 1)) {
                    is AiResult.Ok -> {
                        val first = seed.value.firstOrNull()
                        excludeId = first?.aniListId
                        if (effectiveGenre == null) effectiveGenre = first?.genres?.firstOrNull()
                        seedNote = first?.let { it.title }
                        // Parecidos de verdade: recomendações do AniList para
                        // a semente, excluindo ela e a biblioteca.
                        val seedAniId = first?.aniListId
                        if (seedAniId != null) {
                            when (val similar = gateway.parecidosAniList(seedAniId, shortOnly, limit = 3)) {
                                is AiResult.Ok -> return ReiIaReply(
                                    "Separei ${similar.value.size} opções" +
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
                                )
                                is AiResult.Failure -> return aniListFailureWithLocalFallback(similar.message, genre, shortOnly)
                                is AiResult.Empty -> Unit // cai para descoberta por gênero
                            }
                        }
                    }
                    is AiResult.Empty -> return ReiIaReply(
                        "Não achei “$seedTitle” na sua biblioteca nem no AniList, então não vou chutar parecido. " +
                            "Confere o nome ou pede por gênero, tipo “recomenda um romance”.",
                        chips = listOf("Recomenda um romance no AniList", "Recomenda um anime da minha biblioteca"),
                    )
                    is AiResult.Failure -> return aniListFailureWithLocalFallback(seed.message, genre, shortOnly)
                }
            }
            val tasteGenre = if (effectiveGenre == null && !trending) gateway.generoFavoritoLocal() else null
            val result = gateway.recomendarAniList(
                genre = effectiveGenre ?: tasteGenre,
                trending = trending,
                shortOnly = shortOnly,
                excludeAniListId = excludeId,
                limit = 3,
            )
            return when (result) {
                is AiResult.Ok -> ReiIaReply(
                    when {
                        seedNote != null -> "Separei ${result.value.size} opções que nem $seedNote" +
                            (if (shortOnly) ", mas bem mais curtinhas, pelo AniList:" else ", pelo AniList:")
                        trending -> "Separei ${result.value.size} opções que estão em alta no AniList agora:"
                        effectiveGenre != null -> "Separei ${result.value.size} opções de ${genrePt(effectiveGenre)} do AniList, fora da sua biblioteca:"
                        tasteGenre != null -> "Separei ${result.value.size} opções do AniList no gênero que mais aparece nos seus favoritos:"
                        else -> "Separei ${result.value.size} opções bem avaliadas do AniList, fora da sua biblioteca:"
                    },
                    sourceLabel = "Segundo o AniList",
                    originLabel = "Consulta ao AniList",
                    cards = result.value,
                    chips = listOf("Recomenda um romance curto no AniList", "Recomenda um anime da minha biblioteca"),
                    clearFocus = true,
                )
                is AiResult.Empty -> ReiIaReply(
                    result.message,
                    sourceLabel = "Segundo o AniList",
                    originLabel = "Consulta ao AniList",
                    chips = listOf("Recomenda um anime da minha biblioteca", "O que está em alta no AniList?"),
                    clearFocus = true,
                )
                is AiResult.Failure -> aniListFailureWithLocalFallback(result.message, genre, shortOnly)
            }
        }

        // Detalhes/progresso/sinopse de um título, ou busca explícita.
        val title = extractTitle(q)
        val wantsDetails = containsAny(
            q, "quantos faltam", "onde parei", "meu progresso", "sinopse", "sobre o anime",
            "fala sobre", "detalhes de", "proximo episodio de", "quantos episodios tem",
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
            if (containsAny(q, "hentai", "ecchi", "pornograf")) {
                return ReiIaReply(
                    "Busca adulta eu não faço. Posso procurar outro anime na sua biblioteca ou no AniList.",
                    chips = defaultChips(),
                )
            }
            // Pedido explícito de AniList: direto ao catálogo, somente leitura.
            if (wantsAniList && !asksInLibrary) {
                return aniListSearchReply(title)
            }
            return when (val found = gateway.buscar(title, 6)) {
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
            return ReiIaReply(
                entry.render(),
                sourceLabel = "Da ajuda do ReiAnix",
                chips = listOf("Como adiciono meus animes?", "Como troco o wallpaper?", "Quantos animes eu tenho?"),
            )
        }

        if (containsAny(q, "obrigado", "obrigada", "valeu")) {
            return ReiIaReply(
                when (personality) {
                    ReiIaPersonality.DIRETO -> "De nada."
                    else -> "De nada! Se quiser, pergunta do seu progresso ou pede uma recomendação."
                },
                chips = defaultChips(),
            )
        }

        // Fora do padrão: admite, sem inventar.
        return ReiIaReply(
            "Hmm, essa eu não entendi direito — e prefiro não chutar. Me conta um pouco mais? " +
                "Posso procurar um anime pelo nome, recomendar pelo seu gosto, dizer onde você parou " +
                "ou explicar qualquer parte do ReiAnix. Por exemplo:",
            chips = defaultChips(),
        )
    }

    /** Busca externa no AniList: catálogo somente leitura, card não clicável. */
    private suspend fun aniListSearchReply(
        title: String,
        notInLibraryPrefix: Boolean = false,
    ): ReiIaReply = when (val result = gateway.buscarAniList(title, 4)) {
        is AiResult.Ok -> ReiIaReply(
            (if (notInLibraryPrefix) "Não achei “$title” na sua biblioteca. No AniList eu achei estes:\n"
            else "No AniList eu achei estes:\n") +
                "É do catálogo do AniList: não está na sua biblioteca (salvo o que o card indicar) " +
                "e eu não adiciono nem baixo nada.",
            sourceLabel = "Segundo o AniList",
            originLabel = "Consulta ao AniList",
            cards = result.value,
            chips = listOf("Recomenda um anime no AniList", "Como adiciono meus animes?"),
            clearFocus = true,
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
    ): ReiIaReply = when (val local = gateway.recomendar(null, genre, shortOnly)) {
        is AiResult.Ok -> ReiIaReply(
            message + "\n\nEnquanto isso, da sua biblioteca eu iria nestes aqui:",
            sourceLabel = "Na sua biblioteca",
            cards = local.value,
            chips = listOf("Recomenda um anime no AniList", "O que eu estava assistindo?"),
            focusAnimeId = local.value.firstOrNull()?.animeId,
            focusTitle = local.value.firstOrNull()?.title,
        )
        else -> ReiIaReply(
            message,
            chips = listOf("Recomenda um anime da minha biblioteca", "Quantos animes eu tenho?"),
        )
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
        if (containsAny(q, "como ", "onde ", "da pra", "posso ", "o que ", "qual ", "quando ", "duvida")) return false
        if (containsAny(
                q, "favorita esse", "favorita ele", "marca como assistido", "marca assistido",
                "exclui esse", "apaga esse", "remove esse", "muda a velocidade pra mim",
                "muda o ajuste", "abre o episodio", "abre esse anime", "toca o episodio",
                "da play", "baixa esse", "adiciona na minha lista pra mim",
            )
        ) return true
        // Pedido fora da lista fixa: verbo de ação no início ("favorita naruto",
        // "abre naruto"), dirigido a mim ("voce exclui…") ou "…pra mim".
        // Recusa explicada + caminho manual, nunca execução nem "não sei" seco.
        val verbs = setOf(
            "favorita", "favoritar", "abre", "abrir", "toca", "tocar", "exclui", "excluir",
            "apaga", "apagar", "remove", "remover", "baixa", "baixar", "adiciona", "adicionar",
            "marca", "marcar", "muda", "mudar", "troca", "trocar", "coloca", "colocar",
            "tira", "tirar", "assiste", "play",
        )
        val tokens = q.split(" ")
        if (tokens.firstOrNull() in verbs && tokens.size >= 2) return true
        val hasVerb = tokens.any { it in verbs }
        return hasVerb && ("voce" in tokens || "pra mim" in q || "para mim" in q)
    }

    private fun extractTitle(q: String): String? {
        val patterns = listOf(
            "quantos faltam de ", "quantos faltam em ", "onde parei em ", "onde parei de ",
            "meu progresso em ", "meu progresso de ", "sinopse de ", "sinopse do ",
            "fala sobre ", "detalhes de ", "proximo episodio de ", "quantos episodios tem ",
            "procura ", "busca ", "acha ", "tem ", "sobre ",
        )
        for (pattern in patterns) {
            val index = q.indexOf(pattern)
            if (index >= 0) {
                var rest = q.substring(index + pattern.length).trim()
                rest = rest.removeSuffix(" na biblioteca").removeSuffix(" na minha biblioteca")
                    .removeSuffix(" no anilist").removeSuffix(" fora da biblioteca")
                    .removeSuffix(" fora da minha biblioteca")
                    .removePrefix("o anime ").removePrefix("anime ").trim()
                if (rest.length >= 2 && rest !in setOf("ele", "esse", "isso")) return rest
            }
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

    private fun genreOf(q: String): String? {
        val genres = mapOf(
            "romance" to "Romance", "comedia" to "Comedy", "acao" to "Action",
            "drama" to "Drama", "fantasia" to "Fantasy", "ficcao" to "Sci-Fi",
            "terror" to "Horror", "misterio" to "Mystery", "aventura" to "Adventure",
            "esporte" to "Sports", "musica" to "Music", "psicologico" to "Psychological",
            "suspense" to "Thriller", "sobrenatural" to "Supernatural",
            "fatia de vida" to "Slice of Life",
        )
        return genres.entries.firstOrNull { it.key in q }?.value
    }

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
            val slang = mapOf(
                " vc " to " voce ", " pq " to " porque ", " tb " to " tambem ",
                " ep " to " episodio ", " eps " to " episodios ", " fav " to " favorito ",
                " qtos " to " quantos ", " qto " to " quanto ", " ta " to " esta ",
                " pra " to " para ", " pro " to " para o ",
            )
            q = " $q "
            slang.forEach { (from, to) -> q = q.replace(from, to) }
            return q.trim()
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
