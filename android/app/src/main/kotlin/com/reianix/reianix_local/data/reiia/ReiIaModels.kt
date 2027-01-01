package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.data.artwork.validReiAnixArtworkHttpUrl
import java.io.File
import kotlin.coroutines.cancellation.CancellationException

/*
 * Rei IA no ReiAnix — fase 1 (conversa + explicação + consulta somente leitura).
 * Proveniência: identidade, 4 personalidades e cérebro local seletivo portados
 * conceitualmente da Rei IA (repo Rei IA, head d186a49, js/espaco.js e js/app.js).
 * É um fork consciente em Kotlin: não há sincronia automática entre os projetos.
 * Divergências intencionais: sem voz, sem imagem/vídeo, sem ferramentas web,
 * sem memória automática, cards informativos não clicáveis, zero ação.
 */

/** Tom apenas: muda o jeito de falar, nunca fato, número ou regra. */
const val REI_MAX_CARDS = 8
const val REI_DEFAULT_CARDS = 3

/** Contexto da conversa (só neste aparelho): última intenção/fonte/gênero/
 * semente/quantidade e cards já mostrados, para continuações ("mais",
 * "no AniList", "e da biblioteca?") sem repetir nem perder o assunto. */
data class ReiConversationContext(
    val intent: String? = null,
    val source: String? = null,
    val genre: String? = null,
    val seedTitle: String? = null,
    val shortOnly: Boolean = false,
    val longOnly: Boolean = false,
    val trending: Boolean = false,
    /** Preserva pedidos por títulos menos conhecidos nas continuações. */
    val poucoConhecido: Boolean = false,
    val preferredQuantity: Int? = null,
    val lastQuantity: Int? = null,
    val pendingQuantity: Int? = null,
    val shownAniListIds: List<Int> = emptyList(),
    val shownLocalIds: List<Long> = emptyList(),
    /** Titulos ja mostrados em recomendacao
     * (caminho direto nao tem id antes do
     * enrich): pedido repetido varia o
     * conjunto em vez de repetir os mesmos. */
    val shownTitles: List<String> = emptyList(),
    val excludeShownNext: Boolean = false,
    val avoidGenres: List<String> = emptyList(),
    /** Comunidade AniList: subtipo (nota/review/forum/feed/episodio),
     * anime em foco e quantos itens já mostrados, para "e as reviews?",
     * "mais" e "e o episodio 6?" agirem sem perguntar de volta. */
    val communityKind: String? = null,
    val communityTitle: String? = null,
    val communityAniListId: Int? = null,
    val communityEpisode: Int? = null,
    val communityShown: Int = 0,
    val communityGeneral: Boolean = false,
    /** Pergunta pendente do Rei (inteligência máxima): o que ele pediu e
     * espera na próxima fala curta — "communityTitle", "title", "genre",
     * "episode" ou "titleOrGenre". Resposta curta preenche o slot e age,
     * nunca cai no genérico (print 2026-12-22: "me fala um anime" →
     * "dragon ball berus"). */
    val pendingSlot: String? = null,
    /** Último título tentado numa busca que não achou, para repetir/
     * corrigir mudar de estratégia em vez de repetir o genérico. */
    val lastAttemptedTitle: String? = null,
    /** Quantas vezes seguidas caiu no último recurso; nunca repetir a
     * mesma resposta genérica. */
    val fallbackStreak: Int = 0,
    /** Pedido completo que falhou por pausa/offline/erro e o Rei mandou
     * repetir ("tenta de novo"): guardado para reexecutar ELE, nunca
     * pesquisar a frase "tenta de novo" como título (print 2026-12-22
     * 15:38). Limpo ao executar com sucesso ou trocar de assunto. */
    val pendingRequest: String? = null,
    /** pAW: pedido do slot em campo separado — template
     * canonico com placeholder __titulo__ aguardando o
     * nome (pendingSlot=communityTitle) ou pedido ja
     * expandido que falhou por pausa aguardando "tenta
     * de novo". Separado de pendingRequest porque o
     * resto misto 4+4 pode coexistir: "mais" traz o
     * resto, "tenta de novo" reexecuta este pedido,
     * nenhum sobrescreve o outro. */
    val pendingSlotRequest: String? = null,
    /** pAX: oferta tipada — o que o "sim"/"nao"
     * seguinte consome, sem inferir do texto:
     * "complete" (pendingOfferQty = restante),
     * "community:nota,reviews" (kinds oferecidos
     * do foco), "retry" (parte que falhou). */
    val pendingOffer: String? = null,
    val pendingOfferQty: Int? = null,
    /** pAX: pendencia suspensa — desvio de assunto
     * nao apaga o pedido que falhou/aguardava nome;
     * "tenta de novo"/"voltando" retoma ele, so
     * cancelamento explicito apaga. */
    val suspendedRequest: String? = null,
    /** pAX: pares da ultima recomendacao em pedido
     * canonico ("recomenda 3 de romance de fora e
     * 3 de acao de fora"): "mais"/"sim" repete a
     * estrutura inteira, nao 1 genero + soma. */
    val lastPairs: String? = null,
    /** pAY: pilha de listas rotuladas (ate 4 levas,
     * itens com rotulo/id/titulo) — ordinal de lista
     * antiga resolve nela apos desvio (T6/A12). */
    val listStack: String? = null,
    /** pBA juiz5': re-pergunta de lista ambigua
     * aguardando chip ("romance|1" = rotulo|ordinal):
     * "a antiga"/"a mais recente" resolve nela. */
    val pendingListChoice: String? = null,
    /** Idioma do usuário na conversa ("pt"/"en") para a comunidade. */
    val language: String? = null,
    /** pAQ: foco persistido contexto —
     * fechar/reabrir nao perde o alvo de
     * follow-up nem candidatos pendentes
     * (advogado Bug3). */
    val focusAnimeId: Long? = null,
    val focusTitle: String? = null,
    val pendingCandidates: List<AiAnimeCard> =
        emptyList(),
    /** frente2 titulo: pilha de focos mortos por titulo novo (<=4,
     * distintos), p/ "volta pro outro" resolver sem ressuscitar o
     * contexto velho como resposta do pedido atual. */
    val previousFocusTitles: List<String> = emptyList(),
    /** Fluxo de personalizacao em aberto
     * (wallpaper/avatar/moldura) e cards ja
     * mostrados, para "tem mais" nao repetir. */
    val personalizacaoTipo: String? = null,
    val personalizacaoMostrados: List<String> =
        emptyList(),
)

enum class ReiIaPersonality(val id: String, val label: String, val tone: String) {
    AMIGAVEL("amigavel", "Amigável", "caloroso e paciente"),
    DIRETO("direto", "Direto", "direto e objetivo, no tamanho medio de sempre"),
    CRIATIVO("criativo", "Criativo", "leve, sem inventar fato"),
    TECNICO("tecnico", "Técnico", "preciso, detalhe so se pedirem");

    companion object {
        fun fromId(id: String?): ReiIaPersonality =
            entries.firstOrNull { it.id == id } ?: AMIGAVEL
    }
}

/**
 * DTO mínimo de anime para a conversa. O id local é interno, só para a UI
 * montar/revalidar o card informativo; card AniList usa aniListId separado.
 * coverPath é caminho local da capa, usado só pela UI e pelo histórico próprio
 * da Rei IA neste aparelho; nunca vai para prompt, rede ou identificador externo.
 * Card externo (AniList): animeId = 0, aniListId preenchido e coverUrl remota
 * pública do AniList. Nunca misturar id AniList com id local da biblioteca.
 */
data class AiAnimeCard(
    val animeId: Long,
    val title: String,
    val year: Int? = null,
    val genres: List<String> = emptyList(),
    val scoreLabel: String? = null,
    val detail: String? = null,
    val progressFraction: Float? = null,
    val favorite: Boolean = false,
    val coverPath: String? = null,
    val gone: Boolean = false,
    val aniListId: Int? = null,
    val coverUrl: String? = null,
    /** Status AniList (FINISHED/RELEASING/...) e estúdio, p/ factual. */
    val statusLabel: String? = null,
    val studio: String? = null,
    /** Cadeia remota completa ordenada (extraLarge, large, banner), ja
     *  validada HTTPS e sem duplicata. Vazia em card antigo/sem URL;
     *  nesse caso a UI monta a cadeia so do coverUrl legado, que
     *  continua sendo o primeiro degrau. */
    val coverUrls: List<String> = emptyList(),
    /** Total de episodios estruturado (AniList/local); null = sem dado. */
    val episodes: Int? = null,
    /** Metadados estruturados para validar recomendacoes antes da exibicao. */
    val format: String? = null,
    val countryOfOrigin: String? = null,
    val popularity: Int? = null,
    val relatedAnimeMaxPopularity: Int? = null,
)

/**
 * Card preto placeholder (Reinan 2026-12-28):
 * modelo responde primeiro e o card nasce so
 * com o titulo (sem id local/AniList, sem capa
 * e sem metadado de fonte); o enrich pos-
 * publicacao resolve a identidade na corrida
 * AniList/Kitsu/Shikimori. Definicao estrita
 * de proposito: card Kitsu/forum/local com
 * fonte ou metadado nunca vira placeholder,
 * entao o resolvedor externo nao dispara
 * para ele. Ano pode vir do titulo em negrito
 * da resposta ("**Horimiya (2021)**").
 */
fun AiAnimeCard.ehPlaceholderRei(): Boolean =
    animeId == 0L && aniListId == null &&
        !gone && title.isNotBlank() &&
        coverPath.isNullOrBlank() &&
        coverUrl == null && coverUrls.isEmpty() &&
        detail.isNullOrBlank() &&
        genres.isEmpty() && scoreLabel == null &&
        statusLabel == null && episodes == null &&
        studio == null && !favorite &&
        progressFraction == null

/**
 * Placeholder ainda resolvivel (QA/Juiz
 * 2026-12-28): a etapa 1 do patch pode
 * vestir a capa (Shikimori com rating
 * nao-adulto confirmado) antes da
 * identidade chegar; capa sozinha nao
 * pode encerrar a resolucao, senao o card
 * fica com capa mas sem aniListId pra
 * sempre (nao clicavel). Mesma definicao
 * estrita do placeholder, so a capa
 * remota e permitida: card Kitsu/forum/
 * local (detail/genero/nota/id) continua
 * fora. O enrich e o patch da tela usam
 * esta definicao; [ehPlaceholderRei]
 * continua sendo o nascimento sem capa.
 */
fun AiAnimeCard.ehPlaceholderReiResolvivel():
    Boolean =
    animeId == 0L && aniListId == null &&
        !gone && title.isNotBlank() &&
        coverPath.isNullOrBlank() &&
        detail.isNullOrBlank() &&
        genres.isEmpty() && scoreLabel == null &&
        statusLabel == null && episodes == null &&
        studio == null && !favorite &&
        progressFraction == null

/**
 * Card sem identidade (Grupo 3, 2026-12-28):
 * titulo sem id local/AniList entra no
 * resolvedor mesmo com metadados do modelo
 * (detail/episodios/generos/nota/estudio),
 * que antes o deixavam card preto morto sem
 * busca por titulo. Diferente do placeholder
 * estrito, aqui metadado nao barra; barra
 * so identidade/fonte ja afirmada: id
 * local/AniList, favorito/progresso (local),
 * capa de arquivo local ou detail marcando
 * fonte ("Fonte:"/"Source:") — card Kitsu/
 * Wikipedia/forum com fonte propria nao e
 * re-resolvido por outra fonte. O gateway
 * ainda confere ReiFontes.cardPublico e os
 * gates da pergunta antes de consultar.
 */
fun AiAnimeCard.ehCardReiSemIdentidade():
    Boolean =
    animeId == 0L && aniListId == null &&
        !gone && title.isNotBlank() &&
        coverPath.isNullOrBlank() &&
        !favorite && progressFraction == null &&
        detail?.contains("Fonte:", true) != true &&
        detail?.contains("Source:", true) != true

/**
 * Funde a identidade resolvida no card do
 * modelo (Grupo 3): so o que falta entra
 * (id local/AniList, capa, ano); titulo,
 * detail, episodios, generos, nota, status
 * e estudio do modelo ficam intactos, mesmo
 * se a fonte divergir. Resolvido sem
 * identidade e sem capa nao apaga capa que
 * o card ja tinha. Adulto bloqueado (pelo
 * genero do original ou do resolvido) perde
 * toda capa, mas mantem a identidade.
 */
fun reiFundirIdentidadeCard(
    original: AiAnimeCard,
    resolvido: AiAnimeCard,
    adultoBloqueado: Boolean,
): AiAnimeCard {
    val temCapaOriginal =
        !original.coverPath.isNullOrBlank() ||
            original.coverUrl != null ||
            original.coverUrls.isNotEmpty()
    return original.copy(
        animeId = if (original.animeId > 0) {
            original.animeId
        } else {
            resolvido.animeId
        },
        year = original.year ?: resolvido.year,
        coverPath = when {
            adultoBloqueado -> null
            temCapaOriginal -> original.coverPath
            else -> resolvido.coverPath
        },
        aniListId = original.aniListId
            ?: resolvido.aniListId,
        coverUrl = when {
            adultoBloqueado -> null
            temCapaOriginal -> original.coverUrl
            else -> resolvido.coverUrl
        },
        coverUrls = when {
            adultoBloqueado -> emptyList()
            temCapaOriginal -> original.coverUrls
            else -> resolvido.coverUrls
        },
    )
}

/**
 * Apoio isolado (Grupo 3): dedup, normalize,
 * gates, classify, sugestoes e linkBoxes sao
 * apoio, nunca donos da resposta. Se um
 * lancar, vale o fallback (cards/chips do
 * reply, texto cru, gate fechado) e a
 * resposta do modelo segue publicada.
 * Cancelamento continua cancelamento.
 */
fun <T> reiApoioSeguro(
    fallback: T,
    bloco: () -> T,
): T = try {
    bloco()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    fallback
}

/**
 * Mensagem de resgate do send (Grupo 3):
 * excecao pos-resposta (apoio da tela) nunca
 * troca a voz do modelo por erro generico.
 * Com reply.text ou parcial nao-vazio,
 * publica esse texto com os cards/chips/
 * linkBoxes que houver; null so quando o
 * modelo nao entregou nada (ai sim o erro
 * generico honesto da tela).
 */
fun reiMensagemResgate(
    id: String,
    reply: ReiIaReply?,
    parcial: String,
): ReiIaMessage? {
    val textoReply = reiApoioSeguro(
        reply?.text?.trim().orEmpty(),
    ) {
        reply?.text
            ?.replace(
                Regex("\\[\\[retenir:[^\\]]*]]"),
                "",
            )?.trim().orEmpty()
    }
    val texto = textoReply.ifBlank {
        parcial.trim()
    }
    if (texto.isBlank()) return null
    return ReiIaMessage(
        id = id,
        fromUser = false,
        text = texto.take(
            ReiIaHistoryWindow.MAX_TEXT,
        ),
        sourceLabel = reply?.sourceLabel,
        originLabel = reply?.originLabel
            ?: "Resposta local",
        cards = reply?.cards.orEmpty()
            .take(REI_MAX_CARDS),
        chips = reply?.chips.orEmpty()
            .take(ReiIaHistoryWindow.MAX_CHIPS)
            .map {
                it.take(ReiIaHistoryWindow.MAX_CHIP)
            },
        linkBoxes = reiApoioSeguro(
            reply?.linkBoxes.orEmpty(),
        ) {
            ReiIaHistoryWindow.capLinkBoxes(
                reply?.linkBoxes.orEmpty(),
            )
        },
    )
}

/**
 * Patch de card pos-publicacao (Grupo 3):
 * so o card muda, nunca o texto. Card sem
 * identidade (placeholder ou com metadados
 * do modelo) recebe o enriquecido ja
 * fundido pelo gateway (id/capa/ano, dados
 * do modelo preservados); card comum so
 * troca os campos de capa. Guarda: mesmo
 * titulo/ids do original e nao-gone, senao
 * o patch tardio nao ressuscita nem
 * sobrescreve card trocado no meio.
 */
fun reiCardPatchado(
    atual: AiAnimeCard,
    original: AiAnimeCard,
    enriched: AiAnimeCard,
): AiAnimeCard =
    if (atual.gone ||
        atual.title != original.title ||
        atual.animeId != original.animeId ||
        atual.aniListId != original.aniListId
    ) {
        atual
    } else if (original.ehCardReiSemIdentidade()) {
        enriched
    } else {
        atual.copy(
            coverPath = enriched.coverPath,
            coverUrl = enriched.coverUrl,
            coverUrls = enriched.coverUrls,
        )
    }

/** Patch so nos cards da mensagem; texto intacto. */
fun reiPatchCardsMensagem(
    message: ReiIaMessage,
    indice: Int,
    original: AiAnimeCard,
    enriched: AiAnimeCard,
): ReiIaMessage {
    val atual = message.cards.getOrNull(indice)
        ?: return message
    val novo = reiCardPatchado(
        atual, original, enriched,
    )
    if (novo == atual) return message
    return message.copy(
        cards = message.cards.mapIndexed { i, card ->
            if (i == indice) novo else card
        },
    )
}

/**
 * Titulo normalizado p/ identidade de
 * card (Grupo 3 E): minuscula sem
 * acento/pontuacao, ano final solto sai
 * ("Horimiya (2021)" = "Horimiya").
 * Temporada/parte NAO sai: obra
 * diferente continua diferente.
 */
fun reiTituloCardNorm(titulo: String): String {
    val base = java.text.Normalizer.normalize(
        titulo.lowercase(),
        java.text.Normalizer.Form.NFD,
    ).replace(Regex("\\p{Mn}+"), "")
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim().replace(Regex("\\s+"), " ")
    return base.replace(
        Regex("\\s+(19|20)\\d{2}$"), "",
    ).trim()
}

/**
 * Dedup de cards (Grupo 3 E): mesmo
 * aniListId/animeId ou mesmo titulo
 * normalizado com ano compativel funde
 * num card so, preferindo o resolvido
 * (placeholder preto + resolvido viram
 * o resolvido, capa/ano do placeholder
 * preenchem o que falta). Anos
 * diferentes NUNCA fundem; ids AniList
 * diferentes tambem nao. Ordem da
 * primeira ocorrencia preservada.
 */
fun reiDedupCards(
    cards: List<AiAnimeCard>,
): List<AiAnimeCard> {
    val resultado = mutableListOf<AiAnimeCard>()
    fun mesmoCard(
        a: AiAnimeCard, b: AiAnimeCard,
    ): Boolean {
        if (a.aniListId != null &&
            b.aniListId != null
        ) {
            return a.aniListId == b.aniListId
        }
        if (a.animeId > 0 && b.animeId > 0) {
            return a.animeId == b.animeId
        }
        if (a.year != null && b.year != null &&
            a.year != b.year
        ) return false
        val na = reiTituloCardNorm(a.title)
        return na.isNotBlank() &&
            na == reiTituloCardNorm(b.title)
    }
    fun fundir(
        a: AiAnimeCard, b: AiAnimeCard,
    ): AiAnimeCard {
        val base = when {
            a.ehPlaceholderReiResolvivel() &&
                !b.ehPlaceholderReiResolvivel() -> b
            else -> a
        }
        val outro = if (base === a) b else a
        val urls = (
            base.coverUrls +
                listOfNotNull(base.coverUrl) +
                outro.coverUrls +
                listOfNotNull(outro.coverUrl)
            ).distinct()
        return base.copy(
            animeId = if (base.animeId > 0) {
                base.animeId
            } else {
                outro.animeId
            },
            year = base.year ?: outro.year,
            genres = base.genres.ifEmpty {
                outro.genres
            },
            scoreLabel = base.scoreLabel
                ?: outro.scoreLabel,
            detail = base.detail ?: outro.detail,
            progressFraction = base.progressFraction
                ?: outro.progressFraction,
            favorite = base.favorite ||
                outro.favorite,
            coverPath = base.coverPath
                ?: outro.coverPath,
            gone = base.gone && outro.gone,
            aniListId = base.aniListId
                ?: outro.aniListId,
            coverUrl = urls.firstOrNull(),
            statusLabel = base.statusLabel
                ?: outro.statusLabel,
            studio = base.studio ?: outro.studio,
            coverUrls = urls,
            episodes = base.episodes
                ?: outro.episodes,
        )
    }
    for (card in cards) {
        val idx = resultado.indexOfFirst {
            mesmoCard(it, card)
        }
        if (idx < 0) {
            resultado += card
        } else {
            resultado[idx] =
                fundir(resultado[idx], card)
        }
    }
    return resultado
}

/** Episodios do card: campo estruturado manda; detail so p/ card antigo. */
val AiAnimeCard.episodesOrDetail: Int?
    get() = episodes?.takeIf { it > 0 } ?: detail?.let {
        Regex("""(\d+)\s+(?:epis|eps)""").find(it)
            ?.groupValues?.get(1)?.toIntOrNull()
    }?.takeIf { it > 0 }

/** Tipo da caixinha: decide o item unico da tela (frente2-topico). */
enum class ReiLinkKind { THREAD, REVIEW, ACTIVITY, FORUM, REVIEWS, EXTERNAL }

/**
 * Caixinha clicavel da comunidade: abre a tela interna do ReiAnix
 * (kind + ids + titulo principal + capa do card resolvido); [url] e
 * so o fallback "Abrir no AniList". Campos novos com default:
 * historico antigo (so titulo/subtitulo/url) abre igual e infere
 * kind/id da URL em ReiIaHistoryWindow.
 */
data class ReiLinkBox(
    val title: String,
    val subtitle: String?,
    val url: String,
    val kind: ReiLinkKind = ReiLinkKind.EXTERNAL,
    val itemId: Int? = null,
    val mediaId: Int? = null,
    val mediaTitle: String? = null,
    val coverUrl: String? = null,
    val scoreLabel: String? = null,
)

/**
 * Cadeia de modelos de capa do card, na ordem
 * exibida: arquivo local, depois as URLs
 * remotas validas (a cadeia ja vem large >
 * extraLarge > banner, com Kitsu/Shikimori
 * mesclados apos a primeira). Gone = vazia.
 * Fonte unica da tela (exibicao) e do
 * prefetch, pra cache do Coil casar.
 */
fun reiModelosCapa(card: AiAnimeCard): List<Any> {
    if (card.gone) return emptyList()
    return buildList {
        card.coverPath?.takeIf { it.isNotBlank() }
            ?.let { add(File(it)) }
        (card.coverUrls + listOfNotNull(card.coverUrl))
            .mapNotNull(::validReiAnixArtworkHttpUrl)
            .distinct()
            .forEach(::add)
    }
}

/**
 * Prefetch baixa SO o primeiro modelo de cada
 * card (build 10852): a menor capa adequada
 * (large local/remota) em vez de todas as
 * variantes competindo pela rede do A15 e
 * atrasando a primeira capa. Variante
 * seguinte so baixa se a exibicao cair nela
 * (onError da cadeia), como antes.
 */
fun reiModeloPrefetchCapa(card: AiAnimeCard): Any? =
    reiModelosCapa(card).firstOrNull()

data class ReiIaMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val sourceLabel: String? = null,
    val originLabel: String? = null,
    val cards: List<AiAnimeCard> = emptyList(),
    val chips: List<String> = emptyList(),
    val linkBoxes: List<ReiLinkBox> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis(),
    val memoryProposal: String? = null,
    /** Acao real preparada aguardando
     * confirmacao do usuario na tela. */
    val acaoPreparada: ReiAcaoPreparada? = null,
    /** Cards de wallpaper/avatar/moldura. */
    val personalizacaoCards:
        List<ReiSabeTudo.CardPersonalizacao> =
        emptyList(),
)

data class ReiIaReply(
    val text: String,
    val sourceLabel: String? = null,
    val originLabel: String = "Resposta local",
    val cards: List<AiAnimeCard> = emptyList(),
    val chips: List<String> = emptyList(),
    val linkBoxes: List<ReiLinkBox> = emptyList(),
    val memoryProposal: String? = null,
    /** Confirmação por texto ("pode guardar") de proposta pendente: fato a salvar. */
    val memorySave: String? = null,
    /** Recusa por texto ("não guarda") de proposta pendente: fato a descartar. */
    val memoryDismiss: String? = null,
    /** Esquecer um fato guardado ("esquece que eu gosto de terror"). */
    val memoryForget: String? = null,
    /** Anime em foco na sessão, para "e quantos faltam?" / "e a segunda temporada dele?" */
    val focusAnimeId: Long? = null,
    val focusTitle: String? = null,
    val pendingCandidates: List<AiAnimeCard> = emptyList(),
    /** Resposta externa limpa o foco local: follow-up não mistura os dois. */
    val clearFocus: Boolean = false,
    /** Novo contexto da conversa; null = preservar o atual. */
    val context: ReiConversationContext? = null,
    /** Resolvida na segunda passada (pensar mais, ordem 2026-12-22):
     * a UI usa piso de "pensando" mais longo para mostrar o esforço. */
    val rethought: Boolean = false,
    /** Acao real preparada (favoritar etc.):
     * so executa apos confirmacao na tela. */
    val acaoPreparada: ReiAcaoPreparada? = null,
    /** Cards de wallpaper/avatar/moldura. */
    val personalizacaoCards:
        List<ReiSabeTudo.CardPersonalizacao> =
        emptyList(),
    /** Public context passed only to the model; never rendered by the chat UI. */
    val toolContext: String? = null,
)

/** Resultado selado do gateway: banco indisponível nunca vira "biblioteca vazia". */
sealed interface AiResult<out T> {
    data class Ok<T>(val value: T) : AiResult<T>
    data class Empty(val message: String) : AiResult<Nothing>
    data class Failure(val message: String) : AiResult<Nothing>
}
