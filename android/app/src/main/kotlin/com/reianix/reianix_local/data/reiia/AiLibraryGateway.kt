package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.data.anilist.AniListAnime
import com.reianix.reianix_local.data.anilist.AniListDiscoverSort
import com.reianix.reianix_local.data.anilist.AniListError
import com.reianix.reianix_local.data.anilist.AniListResult
import com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
import com.reianix.reianix_local.data.artwork.reiCardCoverChain
import com.reianix.reianix_local.data.artwork.validReiAnixArtworkHttpUrl
import com.reianix.reianix_local.data.catalog.ReiAnixCatalogResult
import com.reianix.reianix_local.data.catalog.ReiAnixKitsuCatalogProvider
import com.reianix.reianix_local.data.sqlite.ReiAnixAnimeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixEpisodeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixLibraryQueryResult
import com.reianix.reianix_local.ui.model.ReiAnixContinueWatchingUiModel
import com.reianix.reianix_local.ui.model.ReiAnixLibraryPresentationUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt


/**
 * Community endpoints belong to the base AniList media entry. A
 * season/part suffix is a discussion filter, not part of the media
 * identity used to resolve the AniList ID.
 */
/**
 * Shared recommendation contract. The gateway applies these limits in the
 * AniList query; the Brain repeats the same checks against the metadata carried
 * by every card so a model response or fallback cannot bypass them.
 */
internal const val REI_RECOMMENDATION_POUCO_CONHECIDO_PISO = 1
internal const val REI_RECOMMENDATION_POUCO_CONHECIDO_TETO = 10_000

/**
 * A title is not a hidden discovery when a linked anime in its franchise is
 * popular. Null means the provider did not verify relations and must fail closed.
 */
internal fun relatedAnimeFitsLowPopularityBand(
    relatedAnimeMaxPopularity: Int?,
    popularityCeiling: Int,
): Boolean = relatedAnimeMaxPopularity != null &&
    relatedAnimeMaxPopularity < popularityCeiling

internal fun hasExplicitRecommendationOriginConstraint(
    question: String,
): Boolean {
    val q = Normalizer.normalize(
        question.lowercase(Locale.ROOT),
        Normalizer.Form.NFD,
    ).replace("\\p{M}+".toRegex(), "")
    return Regex(
        """\b(donghua|aeni|japones\w*|japao|japanese|chines\w*|china|chinese|corean\w*|coreia|korean|korea|de qualquer pais|qualquer pais|qualquer origem|qualquer nacionalidade)\b""",
    ).containsMatchIn(q)
}

internal fun countryOfOriginForRecommendation(question: String): String? {
    val q = Normalizer.normalize(
        question.lowercase(Locale.ROOT),
        Normalizer.Form.NFD,
    ).replace("\\p{M}+".toRegex(), "")
    return when {
        Regex("""\b(qualquer pais|todos os paises|qualquer origem|qualquer nacionalidade|independente do pais|tanto faz o pais|de qualquer pais)\b""")
            .containsMatchIn(q) -> null
        Regex("""\b(donghua|china|chinese|chinese anime|chinese animation|anime chines\w*|animes chines\w*|animacao chines\w*|animacoes chines\w*)\b""")
            .containsMatchIn(q) -> "CN"
        Regex("""\b(aeni|coreia|korea|korean|korean anime|korean animation|anime corean\w*|animes corean\w*|animacao corean\w*|animacoes corean\w*)\b""")
            .containsMatchIn(q) -> "KR"
        else -> "JP"
    }
}

internal fun isReiRecommendationRequest(question: String): Boolean {
    val q = Normalizer.normalize(
        question.lowercase(Locale.ROOT),
        Normalizer.Form.NFD,
    ).replace("\\p{M}+".toRegex(), "")
    // Asking where/how to watch an anime is not a request for new titles.
    if (Regex("""\\b(onde|em que|qual plataforma|qual site)\\b.{0,45}\\b(recomend\\w*|indic\\w*)\\b.{0,35}\\bassistir\\b""")
            .containsMatchIn(q)
    ) return false
    return Regex("""\b(recomend\w*|indic\w*|suger\w*|recommend\w*|suggest\w*)\b""")
        .containsMatchIn(q) ||
        Regex("""\b(quero|queria) (?:um|uma|algo|alguns|algumas) (?:anime|animes|recomendacao|sugestao)\b""")
            .containsMatchIn(q) ||
        Regex("""\b(algo (?:pra|para) assistir|manda (?:um )?anime|anime de|animes de|separ\w*|manda|mostra|passa)\b""")
            .containsMatchIn(q)
}

internal fun recommendationCardFitsLowPopularityBand(
    popularity: Int?,
    relatedAnimeMaxPopularity: Int?,
): Boolean = popularity != null &&
    popularity in REI_RECOMMENDATION_POUCO_CONHECIDO_PISO until
        REI_RECOMMENDATION_POUCO_CONHECIDO_TETO &&
    relatedAnimeFitsLowPopularityBand(
        relatedAnimeMaxPopularity,
        REI_RECOMMENDATION_POUCO_CONHECIDO_TETO,
    )

internal fun recommendationCardHasRequiredOrigin(
    countryOfOrigin: String?,
    requiredCountry: String?,
): Boolean = requiredCountry == null ||
    countryOfOrigin.equals(requiredCountry, ignoreCase = true)

internal fun recommendationCardHasRequiredFormat(
    format: String?,
    movieOnly: Boolean,
    noMovies: Boolean,
): Boolean {
    val normalized = format?.uppercase(Locale.ROOT)
    if (movieOnly) return normalized == "MOVIE"
    if (noMovies) return normalized != null && normalized != "MOVIE"
    return true
}

internal fun tituloBaseParaComunidadeAniList(title: String): String {
    val value = title.trim()
    if (value.isBlank()) return value
    val suffixes = listOf(
        Regex(
            """\s+(?:s\d{1,2}|season\s+\d{1,2}|\d{1,2}(?:st|nd|rd|th)\s+season)$""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """\s+(?:primeira|segunda|terceira|quarta|quinta|sexta|setima|oitava|nona|decima)\s+temporada$""",
            RegexOption.IGNORE_CASE,
        ),
        Regex(
            """\s+(?:temporada\s+\d{1,2}|\d{1,2}[aª]?\s+temporada)$""",
            RegexOption.IGNORE_CASE,
        ),
    )
    val base = suffixes.fold(value) { current, pattern ->
        current.replace(pattern, "").trim()
    }
    return base.ifBlank { value }
}

// Curtinho = obra curta, nao temporada curta de franquia longa
// (print 10732: Bleach TYBW 13ep e MHA chamados de curto).
internal fun reiFranchiseKey(title: String): String {
    var t = Normalizer.normalize(title.lowercase(), Normalizer.Form.NFD)
        .replace("\\p{M}+".toRegex(), "")
        .replace("[^a-z0-9 ]".toRegex(), " ")
    t = t.replace(
        Regex("\\b(season|part|cour|final|thousand year blood war|tybw)\\b.*"),
        " ",
    ).replace(Regex("\\b(2nd|3rd|4th|5th|6th|7th|ii|iii|iv)\\b.*"), " ")
    val normalized = t.trim().replace(Regex("\\s+"), " ")
        .split(" ").take(4).joinToString(" ")
    return when {
        normalized.startsWith("naruto shippuden") -> "naruto"
        normalized == "boruto" ||
            normalized.startsWith("boruto naruto") -> "naruto"
        normalized.startsWith("boku no hero academia") ||
            normalized.startsWith("my hero academia") -> "my hero academia"
        else -> normalized
    }
}
internal fun reiIsLongFranchiseSeason(title: String): Boolean {
    val t = reiFranchiseKey(title)
    val full = Normalizer.normalize(title.lowercase(), Normalizer.Form.NFD)
        .replace("\\p{M}+".toRegex(), "")
    val longFranchises = listOf(
        "bleach", "naruto", "boruto", "one piece", "dragon ball",
        "boku no hero", "my hero academia", "black clover",
        "fairy tail", "gintama", "hunter x hunter", "jojo",
        "pokemon", "detective conan", "doraemon", "yu gi oh",
        "digimon", "inuyasha", "saint seiya", "sailor moon",
        "shingeki no kyojin", "attack on titan", "kimetsu no yaiba",
        "jujutsu kaisen", "spy x family", "mob psycho",
    )
    if (longFranchises.any { t.startsWith(it) || full.contains(it) }) return true
    // Temporada/parte posterior: total da franquia passa do curtinho.
    return Regex("\\b(2nd|3rd|4th|5th|6th|7th|season [2-9]|part [2-9]|cour [2-9]|final season)\\b")
        .containsMatchIn(full)
}

data class AiCounts(
    val animes: Int, val availableEpisodes: Int, val favorites: Int,
    val watching: Int, val scanInProgress: Boolean,
)

data class AiContinueItem(val card: AiAnimeCard, val where: String)
data class AiDetails(
    val card: AiAnimeCard, val synopsis: String?, val statusLabel: String?,
    val personalRating: String?, val available: Int, val watched: Int,
    val remaining: Int, val nextLabel: String?, val missingNumbers: List<String>,
    val seasons: List<Int>,
)
data class AiFavorites(val cards: List<AiAnimeCard>, val collections: List<Pair<String, Int>>)
data class AiCollector(
    val level: Int, val xp: Int, val xpToNext: Int,
    val unlocked: Int, val total: Int, val next: List<String>,
    val episodesCompleted: Int, val animesCompleted: Int,
)


/** Comunidade AniList (somente leitura): o que o Rei resume no chat. */
data class AiCommunityReview(val summary: String, val score: Int?, val userName: String?, val translated: Boolean = false, val id: Int? = null)

/** Detalhe por id da aba interna (frente 5/10), ja limpo/traduzido. */
data class AiCommunityThreadDetail(
    val id: Int, val title: String, val body: String,
    val replyCount: Int?, val userName: String?,
    val comments: List<AiCommunityComment>,
    val commentsUnavailable: Boolean = false,
    val translated: Boolean = false,
    // frente3 pt-BR: flag por campo — titulo pt nao some
    // porque o corpo nao traduziu, e vice-versa.
    val titleTranslated: Boolean = translated,
    val bodyTranslated: Boolean = translated,
)
data class AiCommunityReviewDetail(
    val id: Int, val summary: String, val body: String,
    val score: Int?, val userName: String?, val mediaId: Int?,
    val translated: Boolean = false,
    val summaryTranslated: Boolean = translated,
    val bodyTranslated: Boolean = translated,
)
// translated = texto já no idioma do usuário (molde local, tradução ou
// original já nesse idioma). false = original nao traduzido: em pt-BR
// ele NUNCA sai cru nem rotulado — vira resumo local/abstencao
// (frente3); o rotulo so resta no caminho en.
data class AiCommunityThread(
    val id: Int?, val title: String, val replyCount: Int?, val userName: String?,
    val translated: Boolean = false,
)
data class AiCommunityComment(
    val comment: String, val userName: String?, val translated: Boolean = false,
)
data class AiCommunityComments(
    val card: AiAnimeCard, val threadTitle: String, val comments: List<AiCommunityComment>,
    val threadTranslated: Boolean = false,
    // frente6 resumo pt-BR: id/respostas do topico p/ caixinha
    // clicavel do resumo (sem id, sem caixinha; nunca link
    // inventado). Default null mantem fakes/chamadores antigos.
    val threadId: Int? = null, val replyCount: Int? = null,
)
data class AiCommunityActivity(
    val userName: String, val status: String?, val progress: String?,
    val mediaTitle: String?, val text: String?, val textTranslated: Boolean = true,
    val id: Int? = null,
)
data class AiCommunityStats(
    val card: AiAnimeCard, val averageScore: Int?, val meanScore: Int?,
    val popularity: Int?, val favourites: Int?,
    val scoreDistribution: Map<Int, Int>, val statusDistribution: Map<String, Int>,
    val topReviews: List<AiCommunityReview>,
)
data class AiCommunityReviews(val card: AiAnimeCard, val reviews: List<AiCommunityReview>)
data class AiCommunityThreads(
    val card: AiAnimeCard,
    val threads: List<AiCommunityThread>,
    // Preserva o card já resolvido quando a consulta ao fórum falha.
    // A falha continua explícita; não é confundida com fórum vazio.
    val failureMessage: String? = null,
)
data class AiCommunityFeed(val card: AiAnimeCard?, val activities: List<AiCommunityActivity>)

/**
 * Bulk community translation is presentation-only. It must never hold the
 * AniList result hostage: each translation gets a short deadline, runs
 * concurrently, and falls back to the cleaned source text when slow.
 * Parent cancellation is still propagated to the caller.
 */
private const val COMMUNITY_TEXT_TRANSLATION_TIMEOUT_MS = 1_200L

internal suspend fun <T, R> mapCommunityWithTranslationBudget(
    values: List<T>,
    timeoutMs: Long = COMMUNITY_TEXT_TRANSLATION_TIMEOUT_MS,
    translate: suspend (T) -> R?,
    fallback: (T) -> R,
): List<R> = supervisorScope {
    require(timeoutMs > 0L)
    values.map { value ->
        async {
            val translated = try {
                withTimeoutOrNull(timeoutMs) { translate(value) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            translated ?: fallback(value)
        }
    }.awaitAll()
}


/** Personagem AniList p/ factual (frente1 protagonista seq10):
 * role ja vem pt do client ("Principal"/"Secundário"/"Figurante",
 * de MAIN/SUPPORTING/BACKGROUND, sort ROLE+FAVOURITES_DESC). */
data class AiPersonagem(val name: String, val role: String, val fonte: String = "AniList")

/** Pacote C Frente A: personagem -> anime resolvido no AniList. */
data class AiPersonagemAnime(
    val characterName: String,
    val role: String?,
    val card: AiAnimeCard,
)

/**
 * As 7 consultas internas somente leitura da fase 1 (juiz §6), mais a
 * consulta externa somente leitura ao AniList (busca/recomendação), que usa
 * o serviço AniList existente do ReiAnix e só envia o termo ou o gênero
 * pedido — biblioteca, histórico e dados pessoais nunca saem do aparelho.
 * Interface
 * interna do código local.
 * Nenhuma função de escrita é alcançável daqui; loadJourney() só é chamado
 * em colecionador(), sob pergunta explícita de conquistas/nível.
 */
// pAO: costura minima do harness JVM (ordem agente
// Rei 0) — Brain depende desta interface, gateway real
// implementa, teste injeta falso deterministico sem
// rede. Defaults moram na interface (Kotlin proibe
// repetir default no override); comportamento intacto,
// nenhuma intencao nova, nenhum treinamento.
interface ReiIaGateway {
    suspend fun contagens(): AiResult<AiCounts>

    suspend fun continuarEHistorico(limit: Int = 5): AiResult<List<AiContinueItem>>

    suspend fun buscar(term: String, limit: Int = 6): AiResult<List<AiAnimeCard>>

    suspend fun detalhesEProgresso(animeId: Long): AiResult<AiDetails>

    // seq22: sinopse pt-BR sem spoiler; null = nao traduzir/inventar.
    suspend fun sinopsePtBr(card: AiAnimeCard): String? = null

    suspend fun favoritosEColecoes(limit: Int = 8): AiResult<AiFavorites>

    suspend fun recomendar(
        seedAnimeId: Long?, genre: String?, shortOnly: Boolean, limit: Int = REI_DEFAULT_CARDS,
        excludeLocalIds: Set<Long> = emptySet(), longOnly: Boolean = false,
        avoidGenres: Set<String> = emptySet(), extraGenre: String? = null, extraGenres: List<String> = emptyList(), // pAI: gateway generos todos
        // R3-A: restrições combinadas filtradas de verdade (ano/nota/
        // duração numérica/formato); bemAvaliado ordena por nota.
        bemAvaliado: Boolean = false,
        // p17: gateway local maxScore — teto da faixa de nota.
        yearFrom: Int? = null, yearTo: Int? = null, minScore: Int? = null,
        maxScore: Int? = null,
        minEpisodes: Int? = null, maxEpisodes: Int? = null,
        movieOnly: Boolean = false,
        // pA: gw local params — mesmo contrato do AniList; status
        // local nao e filtrado aqui (cerebro declara), progresso sim.
        noMovies: Boolean = false, finishedOnly: Boolean = false,
        releasingOnly: Boolean = false, unfinishedOnly: Boolean = false,
        startedOnly: Boolean = false, // pC: gw startedOnly
    ): AiResult<List<AiAnimeCard>>

    suspend fun colecionador(): AiResult<AiCollector>

    suspend fun buscarAniList(
        term: String,
        limit: Int = 4,
        language: String = "pt",
        // AniList+Kitsu complementares: AniList
        // prioridade/card principal, fallback
        // ligado; fonte exclusiva pedida desliga.
        permitirFallbackKitsu: Boolean = true,
    ): AiResult<List<AiAnimeCard>>

    suspend fun recomendarAniList(
        genre: String?,
        trending: Boolean = false,
        shortOnly: Boolean = false,
        excludeAniListId: Int? = null,
        limit: Int = REI_DEFAULT_CARDS,
        excludeAniListIds: Set<Int> = emptySet(),
        longOnly: Boolean = false,
        avoidGenres: Set<String> = emptySet(),
        scoreSort: Boolean = false,
        extraGenre: String? = null, extraGenres: List<String> = emptyList(), // pAI: gateway generos todos
        // R3-A: ano/nota/duração/formato filtrados no resultado.
        // p17: discover maxScore — teto da faixa entra na chave.
        yearFrom: Int? = null, yearTo: Int? = null, minScore: Int? = null,
        maxScore: Int? = null,
        minEpisodes: Int? = null, maxEpisodes: Int? = null,
        movieOnly: Boolean = false,
        // pA: gw cached params
        noMovies: Boolean = false, finishedOnly: Boolean = false,
        releasingOnly: Boolean = false, unfinishedOnly: Boolean = false,
        startedOnly: Boolean = false, // pC: gw startedOnly
        // seq15: pouco conhecido = faixa de popularidade AniList.
        poucoConhecido: Boolean = false,
        // seq42: tag AniList (Mecha/Isekai/School/demografia)
        // alem do genero; avoidTags = "sem mecha" sem matar
        // o genero inteiro. Lista fechada do cerebro.
        tags: List<String> = emptyList(),
        avoidTags: List<String> = emptyList(),
        // AniList+Kitsu complementares: AniList
        // prioridade/card principal, fallback
        // ligado; fonte exclusiva pedida desliga.
        permitirFallbackKitsu: Boolean = true,
        countryOfOrigin: String? = "JP",
    ): AiResult<List<AiAnimeCard>>

    /** Fonte pedida e ordem: recomendacao direto
     * do Kitsu (discover por categoria/formato). */
    suspend fun recomendarKitsu(
        genre: String?, extraGenres: List<String>,
        limit: Int, avoidGenres: Set<String>,
        maxEpisodes: Int?, minEpisodes: Int?,
        noMovies: Boolean, movieOnly: Boolean,
        yearFrom: Int? = null, yearTo: Int? = null,
        minScore: Int? = null, maxScore: Int? = null,
        finishedOnly: Boolean = false,
        releasingOnly: Boolean = false,
        permitirFallbackAniList: Boolean = true,
    ): AiResult<List<AiAnimeCard>> =
        AiResult.Empty("Kitsu indisponivel.")

    suspend fun buscarKitsu(
        term: String, limit: Int,
        permitirFallbackAniList: Boolean = true,
    ): AiResult<List<AiAnimeCard>> =
        AiResult.Empty("Kitsu indisponivel.")

    suspend fun parecidosAniList(
        seedAniListId: Int,
        shortOnly: Boolean = false,
        limit: Int = REI_DEFAULT_CARDS,
        excludeAniListIds: Set<Int> = emptySet(),
        longOnly: Boolean = false,
        avoidGenres: Set<String> = emptySet(),
        genre: String? = null,
        extraGenre: String? = null, extraGenres: List<String> = emptyList(), // pAI: gateway generos todos
        // p17: parecidos maxScore — teto da faixa entra na chave.
        yearFrom: Int? = null, yearTo: Int? = null, minScore: Int? = null,
        maxScore: Int? = null,
        minEpisodes: Int? = null, maxEpisodes: Int? = null,
        movieOnly: Boolean = false,
        // pA: gw cached params
        noMovies: Boolean = false, finishedOnly: Boolean = false,
        releasingOnly: Boolean = false, unfinishedOnly: Boolean = false,
        startedOnly: Boolean = false, // pC: gw startedOnly
    ): AiResult<List<AiAnimeCard>>

    suspend fun comunidadeNota(
        title: String,
        knownId: Int? = null,
        language: String = "pt",
    ): AiResult<AiCommunityStats>

    suspend fun comunidadeReviews(
        title: String,
        limit: Int = 8,
        knownId: Int? = null,
        language: String = "pt",
    ): AiResult<AiCommunityReviews>

    suspend fun comunidadeForum(
        title: String,
        episode: Int? = null,
        knownId: Int? = null,
        language: String = "pt",
    ): AiResult<AiCommunityThreads>

    suspend fun comunidadeFeed(
        title: String?,
        knownId: Int? = null,
        language: String = "pt",
    ): AiResult<AiCommunityFeed>

    suspend fun comunidadeForumGeral(language: String = "pt"): AiResult<List<AiCommunityThread>>

    suspend fun comunidadeComentarios(
        title: String,
        episode: Int? = null,
        knownId: Int? = null,
        language: String = "pt",
        topicIndex: Int = 0,
    ): AiResult<AiCommunityComments>

    suspend fun comunidadeComentariosGeral(
        language: String = "pt",
        topicIndex: Int = 0,
    ): AiResult<AiCommunityComments>

    // Aba interna por id (frente 5/10). Default honesto pra nao
    // quebrar fake/harness existente; gateway real sobrescreve.
    suspend fun comunidadeTopico(
        threadId: Int,
        language: String = "pt",
    ): AiResult<AiCommunityThreadDetail> = AiResult.Failure(
        "Não consegui abrir esse tópico agora. Tenta de novo em instantes.",
    )

    suspend fun comunidadeComentariosTopico(
        threadId: Int,
        language: String = "pt",
    ): AiResult<List<AiCommunityComment>> = AiResult.Failure(
        "Não consegui carregar os comentários agora.",
    )

    suspend fun comunidadeReview(
        reviewId: Int,
        language: String = "pt",
    ): AiResult<AiCommunityReviewDetail> = AiResult.Failure(
        "Não consegui abrir essa review agora. Tenta de novo em instantes.",
    )

    suspend fun comunidadeCabecalho(
        mediaId: Int,
        language: String = "pt",
    ): AiResult<AiAnimeCard> = AiResult.Failure(
        "Não consegui carregar o anime agora. Tenta de novo em instantes.",
    )

    // Personagens por id AniList (frente1 protagonista).
    // Default honesto p/ nao quebrar fake/harness existente;
    // gateway real sobrescreve reusando o characterCache.
    suspend fun personagensAniList(
        aniListId: Int,
        limit: Int = 8,
        tituloFallback: String? = null,
        // Personagens: fallback Kitsu ligado,
        // fonte exclusiva pedida desliga.
        permitirFallbackKitsu: Boolean = true,
    ): AiResult<List<AiPersonagem>> = AiResult.Failure(
        "Não consegui consultar os personagens agora. Tenta de novo em instantes.",
    )

    // Pacote C Frente A: personagem -> anime (Character.search
    // AniList, somente leitura). Default honesto p/ fake/harness;
    // gateway real sobrescreve. So o nome digitado sai daqui.
    suspend fun buscarAnimeDoPersonagem(
        name: String,
        limit: Int = 4,
    ): AiResult<List<AiPersonagemAnime>> = AiResult.Failure(
        "Não consegui consultar esse personagem agora. Tenta de novo em instantes.",
    )

    suspend fun generoFavoritoLocal(): String?

    /** Acao real de favorito (Minha Lista):
     * executa e verifica o estado final.
     * Default honesto p/ fake/harness. */
    suspend fun executarAcaoFavorito(
        animeId: Long,
        favoritar: Boolean,
    ): AiResult<Boolean> = AiResult.Failure(
        "Nao consegui executar essa acao agora.",
    )

    /** Snapshot dos dados do usuario no app,
     * so leitura local: nunca sai do aparelho
     * nem entra em prompt de provedor. */
    suspend fun dadosUsuario(
    ): AiResult<ReiSabeTudo.DadosUsuario> =
        AiResult.Failure(
            "Nao consegui ler seus dados agora.",
        )

    /** Marca episodio existente da biblioteca
     * como assistido e verifica. Episodio que
     * nao existe nao e inventado. */
    suspend fun marcarEpisodioAssistido(
        animeId: Long,
        episodio: Int,
        temporada: Int?,
    ): AiResult<String> = AiResult.Failure(
        "Nao consegui marcar esse episodio agora.",
    )
}


/**
 * Rei online desligado/recusado (Rei 2026-12-29):
 * quem responde e o Rei local, sem aviso repetido
 * e sem nada sair do aparelho. Biblioteca,
 * favoritos, historico e recomendacao local seguem
 * no delegate; AniList/Kitsu/comunidade/personagens
 * e traducao de sinopse nem sao chamados nesse
 * modo. Ligado e consentido, delega tudo igual.
 */
class ReiIaGatewaySomenteLocal(
    private val delegate: ReiIaGateway,
    private val podeEnviar: () -> Boolean,
) : ReiIaGateway by delegate {
    private fun <T> bloqueado(): AiResult<T> =
        AiResult.Empty("Sem dados externos no aparelho.")

    override suspend fun sinopsePtBr(
        card: AiAnimeCard,
    ): String? =
        if (podeEnviar()) delegate.sinopsePtBr(card)
        else null

    override suspend fun buscarAniList(
        term: String, limit: Int, language: String,
        permitirFallbackKitsu: Boolean,
    ): AiResult<List<AiAnimeCard>> =
        if (podeEnviar()) delegate.buscarAniList(
            term, limit, language, permitirFallbackKitsu,
        ) else bloqueado()

    override suspend fun recomendarAniList(
        genre: String?, trending: Boolean,
        shortOnly: Boolean, excludeAniListId: Int?,
        limit: Int, excludeAniListIds: Set<Int>,
        longOnly: Boolean, avoidGenres: Set<String>,
        scoreSort: Boolean, extraGenre: String?,
        extraGenres: List<String>,
        yearFrom: Int?, yearTo: Int?, minScore: Int?,
        maxScore: Int?, minEpisodes: Int?,
        maxEpisodes: Int?, movieOnly: Boolean,
        noMovies: Boolean, finishedOnly: Boolean,
        releasingOnly: Boolean, unfinishedOnly: Boolean,
        startedOnly: Boolean, poucoConhecido: Boolean,
        tags: List<String>, avoidTags: List<String>,
        permitirFallbackKitsu: Boolean,
        countryOfOrigin: String?,
    ): AiResult<List<AiAnimeCard>> =
        if (podeEnviar()) delegate.recomendarAniList(
            genre, trending, shortOnly, excludeAniListId,
            limit, excludeAniListIds, longOnly,
            avoidGenres, scoreSort, extraGenre,
            extraGenres, yearFrom, yearTo,
            minScore, maxScore, minEpisodes, maxEpisodes,
            movieOnly, noMovies, finishedOnly,
            releasingOnly, unfinishedOnly, startedOnly,
            poucoConhecido, tags, avoidTags,
            permitirFallbackKitsu, countryOfOrigin,
        ) else bloqueado()

    override suspend fun recomendarKitsu(
        genre: String?, extraGenres: List<String>,
        limit: Int, avoidGenres: Set<String>,
        maxEpisodes: Int?, minEpisodes: Int?,
        noMovies: Boolean, movieOnly: Boolean,
        yearFrom: Int?, yearTo: Int?,
        minScore: Int?, maxScore: Int?,
        finishedOnly: Boolean, releasingOnly: Boolean,
        permitirFallbackAniList: Boolean,
    ): AiResult<List<AiAnimeCard>> =
        if (podeEnviar()) delegate.recomendarKitsu(
            genre, extraGenres, limit, avoidGenres,
            maxEpisodes, minEpisodes, noMovies,
            movieOnly, yearFrom, yearTo, minScore,
            maxScore, finishedOnly, releasingOnly,
            permitirFallbackAniList,
        ) else bloqueado()

    override suspend fun buscarKitsu(
        term: String, limit: Int,
        permitirFallbackAniList: Boolean,
    ): AiResult<List<AiAnimeCard>> =
        if (podeEnviar()) delegate.buscarKitsu(
            term, limit, permitirFallbackAniList,
        ) else bloqueado()

    override suspend fun parecidosAniList(
        seedAniListId: Int, shortOnly: Boolean,
        limit: Int, excludeAniListIds: Set<Int>,
        longOnly: Boolean, avoidGenres: Set<String>,
        genre: String?, extraGenre: String?,
        extraGenres: List<String>,
        yearFrom: Int?, yearTo: Int?, minScore: Int?,
        maxScore: Int?, minEpisodes: Int?,
        maxEpisodes: Int?, movieOnly: Boolean,
        noMovies: Boolean, finishedOnly: Boolean,
        releasingOnly: Boolean, unfinishedOnly: Boolean,
        startedOnly: Boolean,
    ): AiResult<List<AiAnimeCard>> =
        if (podeEnviar()) delegate.parecidosAniList(
            seedAniListId, shortOnly, limit,
            excludeAniListIds, longOnly, avoidGenres,
            genre, extraGenre, extraGenres,
            yearFrom, yearTo, minScore, maxScore,
            minEpisodes, maxEpisodes, movieOnly,
            noMovies, finishedOnly, releasingOnly,
            unfinishedOnly, startedOnly,
        ) else bloqueado()

    override suspend fun comunidadeNota(
        title: String, knownId: Int?, language: String,
    ): AiResult<AiCommunityStats> =
        if (podeEnviar()) delegate.comunidadeNota(
            title, knownId, language,
        ) else bloqueado()

    override suspend fun comunidadeReviews(
        title: String, limit: Int, knownId: Int?,
        language: String,
    ): AiResult<AiCommunityReviews> =
        if (podeEnviar()) delegate.comunidadeReviews(
            title, limit, knownId, language,
        ) else bloqueado()

    override suspend fun comunidadeForum(
        title: String, episode: Int?, knownId: Int?,
        language: String,
    ): AiResult<AiCommunityThreads> =
        if (podeEnviar()) delegate.comunidadeForum(
            title, episode, knownId, language,
        ) else bloqueado()

    override suspend fun comunidadeFeed(
        title: String?, knownId: Int?, language: String,
    ): AiResult<AiCommunityFeed> =
        if (podeEnviar()) delegate.comunidadeFeed(
            title, knownId, language,
        ) else bloqueado()

    override suspend fun comunidadeForumGeral(
        language: String,
    ): AiResult<List<AiCommunityThread>> =
        if (podeEnviar()) delegate.comunidadeForumGeral(
            language,
        ) else bloqueado()

    override suspend fun comunidadeComentarios(
        title: String, episode: Int?, knownId: Int?,
        language: String, topicIndex: Int,
    ): AiResult<AiCommunityComments> =
        if (podeEnviar()) delegate.comunidadeComentarios(
            title, episode, knownId, language, topicIndex,
        ) else bloqueado()

    override suspend fun comunidadeComentariosGeral(
        language: String, topicIndex: Int,
    ): AiResult<AiCommunityComments> =
        if (podeEnviar()) {
            delegate.comunidadeComentariosGeral(
                language, topicIndex,
            )
        } else bloqueado()

    override suspend fun comunidadeTopico(
        threadId: Int, language: String,
    ): AiResult<AiCommunityThreadDetail> =
        if (podeEnviar()) delegate.comunidadeTopico(
            threadId, language,
        ) else bloqueado()

    override suspend fun comunidadeComentariosTopico(
        threadId: Int, language: String,
    ): AiResult<List<AiCommunityComment>> =
        if (podeEnviar()) {
            delegate.comunidadeComentariosTopico(
                threadId, language,
            )
        } else bloqueado()

    override suspend fun comunidadeReview(
        reviewId: Int, language: String,
    ): AiResult<AiCommunityReviewDetail> =
        if (podeEnviar()) delegate.comunidadeReview(
            reviewId, language,
        ) else bloqueado()

    override suspend fun comunidadeCabecalho(
        mediaId: Int, language: String,
    ): AiResult<AiAnimeCard> =
        if (podeEnviar()) delegate.comunidadeCabecalho(
            mediaId, language,
        ) else bloqueado()

    override suspend fun personagensAniList(
        aniListId: Int, limit: Int,
        tituloFallback: String?,
        permitirFallbackKitsu: Boolean,
    ): AiResult<List<AiPersonagem>> =
        if (podeEnviar()) delegate.personagensAniList(
            aniListId, limit, tituloFallback,
            permitirFallbackKitsu,
        ) else bloqueado()

    override suspend fun buscarAnimeDoPersonagem(
        name: String, limit: Int,
    ): AiResult<List<AiPersonagemAnime>> =
        if (podeEnviar()) {
            delegate.buscarAnimeDoPersonagem(name, limit)
        } else bloqueado()
}

class AiLibraryGateway(
    private val deps: ReiAnixAppDependencies,
    private val presentation: () -> ReiAnixLibraryPresentationUiState,
    private val continueWatching: () -> List<ReiAnixContinueWatchingUiModel>,
    private val context: android.content.Context? = null,
) : ReiIaGateway {
    private var kitsuFalhou = false
    // 1) contagens
    override suspend fun contagens(): AiResult<AiCounts> = guard {
        val p = presentation()
        val watching = when (val r = deps.libraryQueryService.searchAnime("", watchingOnly = true, limit = 1)) {
            is ReiAnixLibraryQueryResult.Success -> r.value.totalCount
            is ReiAnixLibraryQueryResult.Empty -> 0
            else -> return@guard AiResult.Failure(UNAVAILABLE)
        }
        AiResult.Ok(AiCounts(p.animeCount, p.availableEpisodeCount, p.favoriteCount, watching, p.scanInProgress))
    }

    // 2) continuar + histórico recente
    override suspend fun continuarEHistorico(limit: Int): AiResult<List<AiContinueItem>> = guard {
        val watching = continueWatching().take(limit.coerceIn(1, 10))
        val records = watching.associate { cw -> cw.animeId to anime(cw.animeId) }
        val items = watching.map { cw ->
            val rec = records[cw.animeId]
            val blocked = rec != null &&
                ReiAnixAdultArtworkPolicy.blocked(parseGenres(rec.genresJson))
            val chain = if (blocked || rec == null) emptyList()
                else reiCardCoverChain(null, rec.coverUrl, rec.bannerUrl)
            val where = buildString {
                cw.seasonNumber?.let { append("T").append(it).append(" ") }
                cw.number?.let { append("E").append(formatNumber(it)) }
                val remaining = remainingLabel(cw.progressSeconds, cw.durationSeconds)
                if (remaining != null) append(" · faltam ").append(remaining)
            }.trim().ifBlank { "Em andamento" }
            AiContinueItem(
                AiAnimeCard(
                    animeId = cw.animeId, title = cw.animeTitle, detail = where,
                    progressFraction = fraction(cw.progressSeconds, cw.durationSeconds),
                    // Mesmo criterio do card(): arquivo decodificavel,
                    // cadeia HTTPS com banner, adulto bloqueado nos dois.
                    coverPath = listOfNotNull(cw.artwork?.localPath, rec?.coverCache)
                        .firstOrNull { !blocked && deps.artworkService.isDecodableCoverFile(it) },
                    coverUrl = chain.firstOrNull(),
                    coverUrls = chain,
                    episodes = rec?.episodesCount?.takeIf { it > 0 },
                ), where,
            )
        }
        if (items.isEmpty()) {
            // Histórico: episódios reproduzidos recentemente (sem horários crus).
            when (val r = deps.libraryQueryService.recentlyPlayed(limit.coerceIn(1, 10))) {
                is ReiAnixLibraryQueryResult.Success -> {
                    val seen = linkedMapOf<Long, AiContinueItem>()
                    for (ep in r.value) {
                        if (ep.animeId in seen) continue
                        val anime = anime(ep.animeId) ?: continue
                        val where = "T${ep.season} E${ep.number?.let(::formatNumber) ?: "?"}"
                        seen[ep.animeId] = AiContinueItem(card(anime, where, fraction(ep.progress, ep.duration)), where)
                    }
                    if (seen.isEmpty()) AiResult.Empty("Você ainda não começou nenhum anime por aqui.")
                    else AiResult.Ok(seen.values.toList())
                }
                is ReiAnixLibraryQueryResult.Empty ->
                    AiResult.Empty("Você ainda não começou nenhum anime por aqui.")
                else -> AiResult.Failure(UNAVAILABLE)
            }
        } else AiResult.Ok(items)
    }

    // 3) buscar (busca existente + tolerância a apelido/erro sobre títulos locais)
    override suspend fun buscar(term: String, limit: Int): AiResult<List<AiAnimeCard>> = guard {
        val clean = term.trim().take(140)
        if (clean.isBlank()) return@guard AiResult.Empty("Me diz um pedaço do nome que eu procuro na sua biblioteca.")
        when (val r = deps.libraryQueryService.searchAnime(clean, limit = limit.coerceIn(1, 10))) {
            is ReiAnixLibraryQueryResult.Success -> {
                val cards = r.value.animeIds.mapNotNull { anime(it) }.map { card(it) }
                if (cards.isEmpty()) fuzzy(clean, limit) else AiResult.Ok(cards)
            }
            is ReiAnixLibraryQueryResult.Empty -> fuzzy(clean, limit)
            else -> AiResult.Failure(UNAVAILABLE)
        }
    }

    // seq22: premissa pt-BR sem spoiler a partir da sinopse do card.
    override suspend fun sinopsePtBr(card: AiAnimeCard): String? {
        val raw = card.detail.orEmpty().substringAfter("Sinopse do AniList (em inglês): ", "")
            .ifBlank { card.detail.orEmpty().substringAfter("AniList synopsis (in English): ", "") }
            .ifBlank { card.detail.orEmpty().substringAfter("Sinopse do Kitsu (em inglês): ", "") }
            .ifBlank { card.detail.orEmpty().substringAfter("Kitsu synopsis (in English): ", "") }
        if (raw.isBlank()) return null
        val clean = cleanCommunityText(raw, 320)
        if (clean.isBlank()) return null
        if (communityTextInLanguage(clean, "pt")) return clean
        val translated = runCatching {
            deps.aniListIntegrationService.translateCommunityText(clean, "pt-BR")
        }.getOrNull()?.takeIf { it.isNotBlank() && it != clean } ?: return null
        val out = cleanCommunityText(translated, 320)
        return out.takeIf { communityTextInLanguage(it, "pt") }
    }

    // 4) detalhes + progresso
    override suspend fun detalhesEProgresso(animeId: Long): AiResult<AiDetails> = guard {
        val anime = anime(animeId) ?: return@guard AiResult.Empty("Esse anime não está mais na sua biblioteca.")
        val episodes = when (val r = deps.libraryQueryService.episodesForAnime(animeId)) {
            is ReiAnixLibraryQueryResult.Success -> r.value.filter { it.missing != true }
            is ReiAnixLibraryQueryResult.Empty -> emptyList()
            else -> return@guard AiResult.Failure(UNAVAILABLE)
        }
        val personal = runCatching { deps.personalAnimeService.load(animeId) }.getOrNull()
        val watched = episodes.count { isWatched(it) }
        val next = episodes.firstOrNull { !isWatched(it) }
        val present = episodes.mapNotNull { it.number?.roundToInt() }.toSet()
        val max = present.maxOrNull() ?: 0
        val missing = if (max in 2..500) (1..max).filter { it !in present }.take(12).map { it.toString() }
            else emptyList()
        AiResult.Ok(
            AiDetails(
                card = card(anime),
                synopsis = anime.description?.takeIf { it.isNotBlank() }?.take(600),
                statusLabel = personal?.status?.label,
                personalRating = personal?.ratingTenths?.let { String.format(Locale("pt", "BR"), "%.1f", it / 10.0) },
                available = episodes.size, watched = watched,
                remaining = (episodes.size - watched).coerceAtLeast(0),
                nextLabel = next?.let { "T${it.season} E${it.number?.let(::formatNumber) ?: "?"}" },
                missingNumbers = missing,
                seasons = episodes.map { it.season }.distinct().sorted(),
            ),
        )
    }

    // 5) favoritos + coleções
    override suspend fun favoritosEColecoes(limit: Int): AiResult<AiFavorites> = guard {
        val favs = when (val r = deps.personalListService.list()) {
            is com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Success -> r.value
            else -> return@guard AiResult.Failure(UNAVAILABLE)
        }
        val cards = favs.take(limit.coerceIn(1, REI_MAX_CARDS) + 4).mapNotNull { anime(it.animeId) }.take(limit.coerceIn(1, REI_MAX_CARDS))
            .map { card(it, "Na Minha Lista") }
        val collections = runCatching { deps.personalCollectionsRepository.load() }
            .getOrDefault(emptyList()).take(12).map { it.name.take(60) to it.animeIds.size }
        AiResult.Ok(AiFavorites(cards, collections))
    }

    // 6) recomendar (recommendLocal com semente e/ou gênero; só biblioteca)
    override suspend fun recomendar(
        seedAnimeId: Long?, genre: String?, shortOnly: Boolean, limit: Int,
        excludeLocalIds: Set<Long>, longOnly: Boolean,
        avoidGenres: Set<String>, extraGenre: String?, extraGenres: List<String>, // pAI: gateway generos todos
        // R3-A: restrições combinadas filtradas de verdade (ano/nota/
        // duração numérica/formato); bemAvaliado ordena por nota.
        bemAvaliado: Boolean,
        // p17: gateway local maxScore — teto da faixa de nota.
        yearFrom: Int?, yearTo: Int?, minScore: Int?,
        maxScore: Int?,
        minEpisodes: Int?, maxEpisodes: Int?,
        movieOnly: Boolean,
        // pA: gw local params — mesmo contrato do AniList; status
        // local nao e filtrado aqui (cerebro declara), progresso sim.
        noMovies: Boolean, finishedOnly: Boolean,
        releasingOnly: Boolean, unfinishedOnly: Boolean,
        startedOnly: Boolean, // pC: gw startedOnly
    ): AiResult<List<AiAnimeCard>> = guard {
        val cap = limit.coerceIn(1, REI_MAX_CARDS)
        if (seedAnimeId != null) {
            // Semente respeita TODOS os filtros pedidos (gênero composto,
            // avoid, curto/longo): lote maior e filtro antes do corte;
            // se zerar, Empty honesto nomeando o filtro (treino50-1 #9).
            val recs = runCatching { deps.personalAnimeService.recommendLocal(seedAnimeId, cap + excludeLocalIds.size + 40) }
                .getOrElse { return@guard AiResult.Failure(UNAVAILABLE) }
            var pairs = recs.filter { it.animeId !in excludeLocalIds && it.animeId != seedAnimeId }
                .mapNotNull { rec -> anime(rec.animeId)?.let { rec to it } }
                .filter { (_, rec) ->
                    (genre.isNullOrBlank() || rec.genresJson?.contains(genre, ignoreCase = true) == true) &&
                        // pAI: gw local todos — extra
                        // + extraGenres filtram juntos.
                        (listOfNotNull(extraGenre) + extraGenres).all { g -> rec.genresJson?.contains(g, ignoreCase = true) == true } &&
                        avoidGenres.none { g -> rec.genresJson?.contains(g, ignoreCase = true) == true } &&
                        // p13: semente respeita restricoes (ano/nota sem
                        // dado nao passa: nao da pra afirmar que cumpre).
                        // p17: semente maxScore — teto da faixa tambem.
                        (yearFrom == null || (rec.year ?: 0) >= yearFrom) &&
                        (yearTo == null || (rec.year ?: Int.MAX_VALUE) <= yearTo) &&
                        (minScore == null || (rec.score ?: 0) >= minScore) &&
                        (maxScore == null || (rec.score ?: Int.MAX_VALUE) <= maxScore)
                }
            if (shortOnly || longOnly || minEpisodes != null ||
                maxEpisodes != null || movieOnly || noMovies || unfinishedOnly ||
                startedOnly // pC: fetch episodios startedOnly
            ) {
                // pA: gw seed intersecta — curto/longo E faixa numerica
                // E formato E progresso valem juntos, nenhum apaga o
                // outro (treinopro2-1 #16/#27).
                pairs = pairs.map { (rec, record) ->
                    val eps = when (val r = deps.libraryQueryService.episodesForAnime(record.id)) {
                        is ReiAnixLibraryQueryResult.Success -> r.value.filter { it.missing != true }
                        else -> emptyList()
                    }
                    Triple(rec, record, eps.size to eps.count { isWatched(it) })
                }.filter {
                    val count = it.third.first
                    val watched = it.third.second
                    (!movieOnly || count == 1) &&
                        (!noMovies || count != 1) &&
                        count in (minEpisodes ?: 1)..(maxEpisodes ?: Int.MAX_VALUE) &&
                        (!longOnly || count >= 24) &&
                        (!shortOnly || count in 1..14) &&
                        // pG: gw ja terminei semente — unfinished+
                        // started juntos = progresso completo
                        // (watched>=count), nao iniciado (qa #3).
                        (if (unfinishedOnly && startedOnly) {
                            count > 0 && watched >= count
                        } else {
                            (!unfinishedOnly || count == 0 ||
                                watched < count) &&
                                (!startedOnly ||
                                    watched in 1 until count)
                        })
                }.map { it.first to it.second }
            }
            if (bemAvaliado || minScore != null) {
                pairs = pairs.sortedByDescending { it.second.score ?: 0 }
            }
            val cards = pairs.take(cap).map { (rec, record) -> card(record, rec.reason.take(90)) }
            return@guard if (cards.isEmpty()) AiResult.Empty(
                "Não achei parecidos na sua biblioteca" +
                    (genre?.let { " de $it" } ?: "") +
                    (extraGenre?.let { " e $it" } ?: "") +
                    (if (avoidGenres.isNotEmpty()) " sem ${avoidGenres.joinToString(", ")}" else "") +
                    (if (shortOnly) " curtinhos" else if (longOnly) " longos" else "") + ".",
            ) else AiResult.Ok(cards)
        }
        // pD: hasFilters local — filtros novos contam no pool.
        // pE: hasFilters completo — started/curto/longo/extra/
        // avoid tambem ampliam o pool local (juiz J3).
        val hasFilters = yearFrom != null || yearTo != null ||
            minScore != null || maxScore != null || minEpisodes != null ||
            maxEpisodes != null || movieOnly || noMovies ||
            finishedOnly || releasingOnly || unfinishedOnly ||
            startedOnly || shortOnly || longOnly ||
            !extraGenre.isNullOrBlank() || extraGenres.isNotEmpty() ||
            avoidGenres.isNotEmpty() // pAI: hasFilters local extras
        val page = when (val r = deps.libraryQueryService.searchAnime(
            "", genreKey = genre?.takeIf { it.isNotBlank() },
            limit = if (hasFilters) 200 else 60,
        )) {
            is ReiAnixLibraryQueryResult.Success -> r.value.animeIds
            is ReiAnixLibraryQueryResult.Empty -> return@guard AiResult.Empty(
                if (genre.isNullOrBlank()) "Sua biblioteca ainda está vazia para eu recomendar."
                else "Não achei $genre na sua biblioteca.",
            )
            else -> return@guard AiResult.Failure(UNAVAILABLE)
        }
        var records = page.mapNotNull { anime(it) }.filter { it.id !in excludeLocalIds }
            // pAI: gw records todos — idem semente.
            .filter { rec -> (listOfNotNull(extraGenre) + extraGenres).all { g -> rec.genresJson?.contains(g, ignoreCase = true) == true } }
            .filter { rec -> avoidGenres.none { g -> rec.genresJson?.contains(g, ignoreCase = true) == true } }
            // p13: ano/nota locais filtrados (sem dado nao passa).
            // p17: local maxScore filtro — teto da faixa de nota.
            .filter { rec ->
                (yearFrom == null || (rec.year ?: 0) >= yearFrom) &&
                    (yearTo == null || (rec.year ?: Int.MAX_VALUE) <= yearTo) &&
                    (minScore == null || (rec.score ?: 0) >= minScore) &&
                    (maxScore == null || (rec.score ?: Int.MAX_VALUE) <= maxScore)
            }
        if (shortOnly || longOnly || minEpisodes != null ||
            maxEpisodes != null || movieOnly || noMovies || unfinishedOnly ||
            startedOnly // pE: gatilho started local — parei no meio filtra sozinho (J3)
        ) {
            // "Curto" = poucos episódios disponíveis, dito assim — sem duração inventada.
            // pA: gw local intersecta — longo+max30 = 24..30, curtinho
            // +min10 = 10..14, sem filme exclui episodio unico e
            // nao-terminado exclui quem ja assistiu tudo (#16/#27).
            val withCount = records.map { rec ->
                val eps = when (val r = deps.libraryQueryService.episodesForAnime(rec.id)) {
                    is ReiAnixLibraryQueryResult.Success -> r.value.filter { it.missing != true }
                    else -> emptyList()
                }
                Triple(rec, eps.size, eps.count { isWatched(it) })
            }.filter {
                (!movieOnly || it.second == 1) &&
                    (!noMovies || it.second != 1) &&
                    it.second in (minEpisodes ?: 1)..(maxEpisodes ?: Int.MAX_VALUE) &&
                    (!longOnly || it.second >= 24) &&
                    (!shortOnly || it.second in 1..14) &&
                    // pG: gw ja terminei local — idem semente:
                    // unfinished+started = ja terminou (qa #3).
                    (if (unfinishedOnly && startedOnly) {
                        it.second > 0 && it.third >= it.second
                    } else {
                        (!unfinishedOnly || it.second == 0 ||
                            it.third < it.second) &&
                            (!startedOnly ||
                                it.third in 1 until it.second)
                    })
            }.map { it.first to it.second }.let { filtered ->
                if (bemAvaliado || minScore != null) {
                    filtered.sortedByDescending { it.first.score ?: 0 }
                } else {
                    filtered.sortedBy { if (longOnly) -it.second else it.second }
                }
            }
            records = withCount.map { it.first }
            val cards = withCount.take(cap).map { (rec, count) ->
                card(rec, "$count episódios disponíveis" + (genre?.let { " · $it" } ?: ""))
            }
            return@guard if (cards.isEmpty()) AiResult.Empty(
                "Não achei na sua biblioteca com esses filtros de duração/ano/nota. " +
                    "Quer que eu afrouxe algum deles?",
            ) else AiResult.Ok(cards)
        }
        val cards = records
            .sortedWith(
                if (bemAvaliado || minScore != null) {
                    compareByDescending<ReiAnixAnimeRecord> { it.score ?: 0 }
                        .thenBy { it.title.lowercase() }
                } else {
                    compareByDescending<ReiAnixAnimeRecord> {
                        if (!it.coverCache.isNullOrBlank() ||
                            validReiAnixArtworkHttpUrl(it.coverUrl) != null ||
                            validReiAnixArtworkHttpUrl(it.bannerUrl) != null
                        ) 1 else 0
                    }.thenByDescending { it.score ?: 0 }.thenBy { it.title.lowercase() }
                },
            )
            .take(cap).map { card(it, genre?.let { g -> "Gênero: $g" }) }
        if (cards.isEmpty()) AiResult.Empty(
            if (hasFilters) {
                "Não achei na sua biblioteca com esses filtros de ano/nota. " +
                    "Quer que eu afrouxe algum deles?"
            } else "Sua biblioteca ainda está vazia para eu recomendar.",
        ) else AiResult.Ok(cards)
    }

    // 7) colecionador — SOMENTE sob pergunta explícita (loadJourney reconcilia
    // preferências de progressão, mesmo efeito de abrir a tela do Colecionador).
    override suspend fun colecionador(): AiResult<AiCollector> = guard {
        val journey = runCatching { deps.collectorJourneyService.loadJourney() }
            .getOrElse { if (it is CancellationException) throw it; return@guard AiResult.Failure(UNAVAILABLE) }
        val next = journey.achievements.filter { !it.unlocked && it.target > 0 }
            .sortedByDescending { it.progress.toDouble() / it.target.toDouble() }
            .take(3).map { "${it.title.take(60)} (${it.progress}/${it.target})" }
        AiResult.Ok(
            AiCollector(
                journey.level, journey.xp, journey.xpToNext,
                journey.achievementsUnlocked, journey.achievementsTotal, next,
                journey.episodesCompleted, journey.animesCompleted,
            ),
        )
    }

    // 8) AniList: busca por nome fora da biblioteca (somente leitura).
    // Só o termo digitado sai do aparelho. Resultado já na biblioteca é
    // marcado como tal; nada é adicionado, baixado ou aberto.
    // Shikimori fora do caminho critico (QA B1/B4):
    // busca/recomendacao nao esperam nem ganham
    // capa dele por tras de ordem de fonte; ele so
    // entra no enrich pos-publicacao, gated pela
    // pergunta do turno (ReiFontes.shikimoriPermitido).
    override suspend fun buscarAniList(
        term: String,
        limit: Int,
        language: String,
        permitirFallbackKitsu: Boolean,
    ): AiResult<List<AiAnimeCard>> =
        cachedAniList(
            "search:" + term.trim().lowercase() + ":" + limit + ":" + language +
                if (permitirFallbackKitsu) "" else ":semKitsu",
        ) {
            buscarAniListUncached(
                term, limit, language,
                permitirFallbackKitsu,
            )
        }

    private suspend fun buscarAniListUncached(
        term: String,
        limit: Int = 4,
        language: String = "pt",
        permitirFallbackKitsu: Boolean = true,
    ): AiResult<List<AiAnimeCard>> = guard {
        val clean = ReiIaFuzzy.correctKnownTitle(term.trim().take(140)).corrected
        if (clean.isBlank()) return@guard AiResult.Empty("Me diz o nome que eu procuro no AniList.")
        val cap = limit.coerceIn(1, REI_MAX_CARDS)
        // Complemento sem esperar variantes nem
        // deadline (QA 2026-12-27): Kitsu parte
        // em paralelo com a escada de variantes
        // do AniList; AniList cheio cancela o
        // Kitsu, parcial/vazio/falho preenche as
        // vagas com ele. "So AniList" desliga.
        coroutineScope {
        val kitsuAsync = if (permitirFallbackKitsu) {
            async {
                buscarKitsuFallback(clean, cap, language)
            }
        } else {
            null
        }
        var aniCards: List<AiAnimeCard>? = null
        // Inteligência máxima: AniList não faz fuzzy — se o termo com typo
        // voltar vazio, desce a escada de variantes (corrigida, sem último
        // token, franquia) antes de desistir. Erro de rede/429 nunca vira
        // "não achei". Título limpo continua custando 1 requisição.
        var lastFailure: String? = null
        for (variant in ReiIaFuzzy.searchTermVariants(clean)) {
            when (val r = deps.aniListIntegrationService.search(variant, (cap + 4).coerceAtMost(12))) {
                is AniListResult.Success -> {
                    // seq50: card PV (format MUSIC / titulo
                    // "... PV|Trailer|Teaser") vencia a
                    // resolucao e matava nota/opiniao da obra.
                    // Fora da lista do Rei, salvo pedido
                    // explicito; se so houver PV, mantem (nunca
                    // inventa vazio).
                    val querPv = Regex(
                        """\b(pv|trailer|teaser|promo)\b""",
                    ).containsMatchIn(normalize(clean))
                    val semPv = if (querPv) r.value else r.value.filter {
                        it.format?.uppercase() != "MUSIC" &&
                            !Regex(
                                """(?i)\b(pv|trailer|teaser|promotional video)\s*$""",
                            ).containsMatchIn(it.preferredTitle.trim())
                    }
                    val candidatos = semPv.ifEmpty { r.value }
                    if (candidatos.isNotEmpty()) {
                        // AniList nao garante correspondencia unica
                        // nome->anime: pontua TODOS os nomes de cada
                        // candidato (romaji/english/native/sinonimos),
                        // nao so o titulo preferido do card — "Sousou
                        // no Frieren" casa pelo romaji mesmo com card
                        // em ingles. So re-ranqueia com casamento
                        // confiavel; sem ele mantem a ordem SEARCH_MATCH
                        // do AniList. Nunca descarta candidato por score.
                        fun scoreAlias(anime: AniListAnime): Double =
                            aliasScore(
                                clean,
                                listOfNotNull(
                                    anime.titleRomaji,
                                    anime.titleEnglish,
                                    anime.titleNative,
                                    anime.preferredTitle,
                                ),
                                anime.synonyms,
                            )
                        val scored = candidatos.map { it to scoreAlias(it) }
                        val bestScore = scored.maxOf { it.second }
                        val ordered = if (bestScore >= 0.60) {
                            scored.sortedByDescending { it.second }
                                .map { it.first }
                        } else candidatos
                        aniCards = ordered.take(cap)
                            .map { aniListCard(it, language) }
                        break
                    }
                }
                is AniListResult.Failure -> {
                    lastFailure = aniListErrorMessage(r.error)
                    break
                }
            }
        }
        val principal = aniCards.orEmpty()
        if (principal.size >= cap) {
            // Capa nos 2 sem esperar: Kitsu ja
            // pronto mescla capa de mesmo
            // titulo; nao terminou, cancela e
            // AniList segue sozinho.
            val kitsuPronto = if (
                kitsuAsync?.isCompleted == true
            ) {
                (runCatching {
                    kitsuAsync.await()
                }.getOrNull() as? AiResult.Ok)
                    ?.value.orEmpty()
            } else {
                kitsuAsync?.cancel()
                emptyList()
            }
            return@coroutineScope AiResult.Ok(
                // Sem Shikimori aqui (QA B1/B4):
                // so AniList+Kitsu ja prontos;
                // capa do Shikimori, se a pergunta
                // permitir, entra no enrich
                // pos-publicacao.
                ReiKitsuFallback.mesclarCapas(
                    principal,
                    kitsuPronto,
                ),
            )
        }
        val kitsuCards = (kitsuAsync?.await()
            as? AiResult.Ok)?.value.orEmpty()
        val completos = ReiKitsuFallback
            .completarVagas(principal, kitsuCards, cap)
        when {
            completos.isNotEmpty() ->
                AiResult.Ok(completos)
            lastFailure != null ->
                AiResult.Failure(lastFailure)
            else -> AiResult.Empty(
                "Não achei “$term” no AniList" +
                    (if (permitirFallbackKitsu && ReiKitsuToggle.ativo()) " nem no Kitsu" else "") +
                    ", mesmo procurando por nomes parecidos.",
            )
        }
        }
    }

    /** Kitsu complementar (permanente): AniList
     * parcial/vazio/falho preenche vagas, nunca
     * sobrescreve AniList, fonte no card. */
    private suspend fun buscarKitsuFallback(
        term: String,
        cap: Int,
        language: String,
    ): AiResult<List<AiAnimeCard>>? {
        if (!ReiKitsuFallback.deveConsultarKitsu(
                aniListTemResultado = false,
                toggleAtivo = ReiKitsuToggle.ativo(),
            )
        ) return null
        val r = runCatching {
            ReiAnixKitsuCatalogProvider().searchAnime(term, cap.coerceIn(1, 20))
        }.getOrNull() ?: return null
        if (r !is ReiAnixCatalogResult.Success) return null
        val cards = r.value.take(cap).map { ReiKitsuFallback.card(it, language) }
        return cards.takeIf { it.isNotEmpty() }?.let { AiResult.Ok(it) }
    }

    // 8b) AniList: personagens do anime (somente leitura).
    // Reusa characterCache/getCharacters existentes (cache 7d,
    // isAdult=false); so o id AniList ja resolvido sai daqui.
    override suspend fun personagensAniList(
        aniListId: Int,
        limit: Int,
        tituloFallback: String?,
        permitirFallbackKitsu: Boolean,
    ): AiResult<List<AiPersonagem>> = guard {
        if (aniListId <= 0) {
            return@guard if (permitirFallbackKitsu) {
                personagensKitsuFallback(tituloFallback, limit)
                    ?: AiResult.Ok(emptyList())
            } else {
                AiResult.Failure(UNAVAILABLE)
            }
        }
        when (val r = deps.characterCache.load(aniListId)) {
            is AniListResult.Success -> {
                if (r.value.isNotEmpty()) {
                    AiResult.Ok(
                        r.value.take(limit.coerceIn(1, 18))
                            .map { AiPersonagem(it.name, it.role) },
                    )
                } else if (permitirFallbackKitsu) {
                    personagensKitsuFallback(tituloFallback, limit)
                        ?: AiResult.Ok(emptyList())
                } else {
                    AiResult.Ok(emptyList())
                }
            }
            is AniListResult.Failure ->
                (if (permitirFallbackKitsu) {
                    personagensKitsuFallback(tituloFallback, limit)
                } else {
                    null
                }) ?: AiResult.Failure(aniListErrorMessage(r.error))
        }
    }

    /** Personagens via Kitsu so com pedido explicito. */
    private suspend fun personagensKitsuFallback(
        titulo: String?,
        limit: Int,
    ): AiResult<List<AiPersonagem>>? {
        if (!ReiKitsuToggle.ativo() || titulo.isNullOrBlank()) return null
        val provider = ReiAnixKitsuCatalogProvider()
        val busca = runCatching { provider.searchAnime(titulo, 4) }
            .getOrNull() as? ReiAnixCatalogResult.Success ?: return null
        val anime = busca.value
            .asSequence()
            .filter { it.ids.kitsuId != null }
            .filter {
                casamentoPlaceholder(
                    titulo, it.title,
                    anoCandidato = it.releaseYear,
                )
            }
            .maxByOrNull {
                ReiIaFuzzy.titleScore(titulo, it.title)
            } ?: return null
        val kitsuId = anime.ids.kitsuId ?: return null
        val chars = runCatching {
            provider.charactersForAnime(kitsuId, limit.coerceIn(1, 18))
        }.getOrNull() as? ReiAnixCatalogResult.Success ?: return null
        val out = chars.value.map { (name, role) ->
            AiPersonagem(
                name,
                if (role == "main") "Principal" else "Secundário",
                fonte = "Kitsu",
            )
        }
        return out.takeIf { it.isNotEmpty() }?.let { AiResult.Ok(it) }
    }


    // Pacote C Frente A: personagem -> anime. Ranqueia com a
    // camada pura (nome exato > papel MAIN > popularidade) e
    // entrega cards AniList normais (clicaveis, capa, nota).
    override suspend fun buscarAnimeDoPersonagem(
        name: String,
        limit: Int,
    ): AiResult<List<AiPersonagemAnime>> =
        cachedAniList(
            "character:" + name.trim().lowercase() + ":" + limit,
        ) {
            guard {
                val clean = name.trim().take(80)
                if (clean.isBlank()) {
                    return@guard AiResult.Empty(
                        "Me diz o nome do personagem que eu procuro.",
                    )
                }
                when (
                    val r = deps.aniListClient
                        .searchCharacterAnime(clean, 5)
                ) {
                    is AniListResult.Success -> {
                        if (r.value.isEmpty()) {
                            return@guard AiResult.Empty(
                                "Não achei personagem chamado " +
                                    "“$clean” no AniList.",
                            )
                        }
                        val byId = r.value.associateBy {
                            it.anime.id
                        }
                        val ranked =
                            ReiPacoteCSlotsParser
                                .rankCharacterMedia(
                                    clean,
                                    r.value.map { hit ->
                                        ReiCharacterMediaCandidate(
                                            characterName =
                                                hit.characterName,
                                            characterAliases =
                                                hit.characterAliases,
                                            mediaTitle = hit.anime
                                                .preferredTitle,
                                            aniListId = hit.anime.id,
                                            role = hit.role,
                                            popularity =
                                                hit.anime.popularity
                                                    ?: 0,
                                            format = hit.anime.format,
                                        )
                                    },
                                )
                        AiResult.Ok(
                            ranked
                                .take(limit.coerceIn(1, REI_MAX_CARDS))
                                .mapNotNull { cand ->
                                    val hit =
                                        byId[cand.aniListId]
                                            ?: return@mapNotNull null
                                    AiPersonagemAnime(
                                        characterName =
                                            hit.characterName,
                                        role = hit.role,
                                        card = aniListCard(hit.anime),
                                    )
                                },
                        )
                    }
                    is AniListResult.Failure ->
                        AiResult.Failure(
                            aniListErrorMessage(r.error),
                        )
                }
            }
        }

    // 9) AniList: recomendação por gênero/popularidade (somente leitura).
    // Só o gênero sai do aparelho. Quem já está na biblioteca fica de fora
    // da recomendação (conferência local, sem enviar a biblioteca).
    override suspend fun recomendarAniList(
        genre: String?,
        trending: Boolean,
        shortOnly: Boolean,
        excludeAniListId: Int?,
        limit: Int,
        excludeAniListIds: Set<Int>,
        longOnly: Boolean,
        avoidGenres: Set<String>,
        scoreSort: Boolean,
        extraGenre: String?, extraGenres: List<String>, // pAI: gateway generos todos
        // R3-A: ano/nota/duração/formato filtrados no resultado.
        // p17: discover maxScore — teto da faixa entra na chave.
        yearFrom: Int?, yearTo: Int?, minScore: Int?,
        maxScore: Int?,
        minEpisodes: Int?, maxEpisodes: Int?,
        movieOnly: Boolean,
        // pA: gw cached params
        noMovies: Boolean, finishedOnly: Boolean,
        releasingOnly: Boolean, unfinishedOnly: Boolean,
        startedOnly: Boolean, // pC: gw startedOnly
        poucoConhecido: Boolean, // seq15: faixa popularidade
        tags: List<String>, avoidTags: List<String>, // seq42
        permitirFallbackKitsu: Boolean,
        countryOfOrigin: String?,
    ): AiResult<List<AiAnimeCard>> = cachedAniList(
        "discover:$genre:$extraGenre:${extraGenres.sorted()}:$trending:$shortOnly:$longOnly:$excludeAniListId:$limit:" +
            excludeAniListIds.sorted().joinToString(",") + ":" + avoidGenres.sorted().joinToString(",") +
            ":score=$scoreSort:pouco=$poucoConhecido:y=$yearFrom-$yearTo:s=$minScore-$maxScore:" +
            "e=$minEpisodes-$maxEpisodes:movie=$movieOnly:nm=$noMovies:f=$finishedOnly:r=$releasingOnly:u=$unfinishedOnly:st=$startedOnly" +
            ":tags=${tags.sorted()}:avoidTags=${avoidTags.sorted()}" +
            ":origin=${countryOfOrigin ?: "any"}" + // country of origin is part of request identity
            if (permitirFallbackKitsu) "" else ":semKitsu",
    ) {
        recomendarAniListUncached(
            genre, trending, shortOnly, excludeAniListId, limit,
            excludeAniListIds, longOnly, avoidGenres, scoreSort, extraGenre,
            // pAIfix: extras ordem discover — extraGenres
            // na posicao da assinatura (antes de yearFrom),
            // nunca nomeado no fim deslocando os demais.
            extraGenres,
            yearFrom, yearTo, minScore, maxScore, minEpisodes, maxEpisodes, movieOnly,
            // pA: gw repassa discover
            // pE: repassa started discover (juiz J3).
            noMovies, finishedOnly, releasingOnly, unfinishedOnly,
            startedOnly, // pAIfix: discover sem duplicado
            // pAI: gw repassa extras discover.
            poucoConhecido = poucoConhecido, // seq15
            tags = tags, avoidTags = avoidTags, // seq42
            permitirFallbackKitsu = permitirFallbackKitsu,
            countryOfOrigin = countryOfOrigin,
        )
    }

    private suspend fun recomendarAniListUncached(
        genre: String?,
        trending: Boolean = false,
        shortOnly: Boolean = false,
        excludeAniListId: Int? = null,
        limit: Int = REI_DEFAULT_CARDS,
        excludeAniListIds: Set<Int> = emptySet(),
        longOnly: Boolean = false,
        avoidGenres: Set<String> = emptySet(),
        scoreSort: Boolean = false,
        extraGenre: String? = null, extraGenres: List<String> = emptyList(), // pAI: gateway generos todos
        yearFrom: Int? = null, yearTo: Int? = null, minScore: Int? = null,
        maxScore: Int? = null,
        minEpisodes: Int? = null, maxEpisodes: Int? = null,
        movieOnly: Boolean = false,
        // pA: gw anilist params
        noMovies: Boolean = false, finishedOnly: Boolean = false,
        releasingOnly: Boolean = false, unfinishedOnly: Boolean = false,
        startedOnly: Boolean = false, // pC: gw startedOnly
        poucoConhecido: Boolean = false, // seq15: faixa popularidade
        tags: List<String> = emptyList(), // seq42
        avoidTags: List<String> = emptyList(),
        permitirFallbackKitsu: Boolean = true,
        countryOfOrigin: String? = "JP",
    ): AiResult<List<AiAnimeCard>> = guard {
        val cap = limit.coerceIn(1, REI_MAX_CARDS)
        // pD: hasFilters discover — status/sem-filme ampliam o pool.
        // pE: hasFilters discover completo — started/curto/longo/
        // extra/avoid ampliam igual (juiz J3).
        val hasFilters = yearFrom != null || yearTo != null ||
            minScore != null || maxScore != null || minEpisodes != null ||
            maxEpisodes != null || movieOnly || noMovies || unfinishedOnly ||
            finishedOnly || releasingOnly || startedOnly ||
            shortOnly || longOnly || !extraGenre.isNullOrBlank() ||
            extraGenres.isNotEmpty() || avoidGenres.isNotEmpty() ||
                poucoConhecido || tags.isNotEmpty() || // seq42
                avoidTags.isNotEmpty() // seq15: faixa amplia o pool igual
            // pAI: hasFilters discover extras
        val sort = when {
            // seq15: pouco conhecido ordena por nota DENTRO da
            // faixa de popularidade, nunca POPULARITY_DESC (o
            // famoso do topo e o oposto do pedido).
            poucoConhecido -> AniListDiscoverSort.SCORE_DESC
            // "Bem avaliados"/nota mínima ordena por nota, não popularidade.
            scoreSort || minScore != null -> AniListDiscoverSort.SCORE_DESC
            trending -> AniListDiscoverSort.TRENDING_DESC
            genre.isNullOrBlank() -> AniListDiscoverSort.SCORE_DESC
            else -> AniListDiscoverSort.POPULARITY_DESC
        }
        // seq15: coleta mais candidatos da faixa p/ entregar os
        // menos conhecidos (popularidade crescente) ate a qtd.
        val collectCap = if (poucoConhecido) maxOf(cap, 24) else cap
        // p17: pool multi-sort — ano/nota/formato sao pos-filtro sobre
        // 50 do discover; combinacao apertada (filme de romance sem
        // drama, esporte longo de 2024) voltava curta/Empty do pool
        // de uma ordenacao so. Com filtro e entrega ainda curta,
        // une os pools das outras ordenacoes (dedupe por id) ate
        // encher a quantidade; sem filtro, uma chamada so, como
        // antes. Falha da primeira chamada continua Failure; falha
        // de pool extra nao apaga o que ja veio (treinopro-r4a pool).
        val sorts = listOf(
            sort,
            AniListDiscoverSort.SCORE_DESC,
            AniListDiscoverSort.POPULARITY_DESC,
            AniListDiscoverSort.TRENDING_DESC,
        ).distinct()
        // Print 10779: pool popular da pagina 1 nao
        // basta com filtro apertado. Repesquisa em
        // paginas seguintes (nota/popularidade) ate
        // encher, sempre com os mesmos filtros na
        // consulta e no pos-filtro; incompativel
        // nunca vira card de recomendacao.
        val pools = sorts.map { it to 1 } + listOf(
            AniListDiscoverSort.SCORE_DESC to 2,
            AniListDiscoverSort.POPULARITY_DESC to 2,
            AniListDiscoverSort.SCORE_DESC to 3,
            AniListDiscoverSort.POPULARITY_DESC to 3,
        )
        // Kitsu complementar em paralelo desde o
        // inicio (QA): nao espera pools/variantes
        // nem o deadline do turno; AniList cheio
        // cancela, parcial preenche as vagas.
        val kitsuScope = kotlinx.coroutines
            .CoroutineScope(
                kotlinx.coroutines.SupervisorJob() +
                    Dispatchers.IO,
            )
        val kitsuAsync = if (countryOfOrigin == null &&
            permitirFallbackKitsu &&
            ReiKitsuFallback.deveCompletarComKitsu(
                aniListQtd = 0, cap = cap,
                toggleAtivo = ReiKitsuToggle.ativo(),
                poucoConhecido = poucoConhecido,
            )
        ) {
            kitsuScope.async {
                recomendarKitsuFallback(
                    genre = genre,
                    extraGenre = extraGenre,
                    extraGenres = extraGenres,
                    cap = cap,
                    shortOnly = shortOnly,
                    longOnly = longOnly,
                    avoidGenres = avoidGenres,
                    yearFrom = yearFrom,
                    yearTo = yearTo,
                    minScore = minScore,
                    maxScore = maxScore,
                    minEpisodes = minEpisodes,
                    maxEpisodes = maxEpisodes,
                    movieOnly = movieOnly,
                    noMovies = noMovies,
                    finishedOnly = finishedOnly,
                    releasingOnly = releasingOnly,
                )
            }
        } else {
            null
        }
        val fresh = mutableListOf<Pair<Int?, AiAnimeCard>>()
        val seenIds = mutableSetOf<Int>()
        val seenFranchises = mutableSetOf<String>()
        var primeiraFalha: AniListError? = null
        // Print 10795: pools em serie somavam o minuto.
        // Primeiro pool sozinho (caso comum, 1 chamada);
        // faltando card, os pools da mesma pagina vao
        // EM PARALELO, e pagina seguinte so se ainda
        // faltar. Resultado processado na ordem dos
        // pools, igual ao desenho em serie.
        val ondas = listOf(
            pools.take(1),
            pools.drop(1).filter { it.second == 1 },
            pools.filter { it.second == 2 },
            pools.filter { it.second == 3 },
        ).filter { it.isNotEmpty() }
        var index = -1
        for (onda in ondas) {
            if (index >= 0 &&
                (!hasFilters || fresh.size >= collectCap)
            ) break
            if (primeiraFalha != null &&
                fresh.isEmpty()
            ) break
            val resultados = coroutineScope {
                onda.map { (poolSort, poolPage) ->
                    async {
                        deps.aniListIntegrationService.discover(
                genre = genre?.takeIf { it.isNotBlank() },
                sort = poolSort,
                limit = if (hasFilters) 50 else
                    (cap * 2 + 6 + excludeAniListIds.size + if (extraGenre.isNullOrBlank()) 0 else 24).coerceAtMost(50),
                maxEpisodes = maxEpisodes ?: if (shortOnly) 14 else null,
                // seq15: faixa de verdade na consulta, nao pos-filtro
                // sobre o topo famoso.
                popularityLesser = if (poucoConhecido) POUCO_CONHECIDO_TETO else null,
                popularityGreater = if (poucoConhecido) (POUCO_CONHECIDO_PISO - 1).coerceAtLeast(0) else null,
                tags = tags, avoidTags = avoidTags, // seq42
                extraGenres = (listOfNotNull(extraGenre) +
                    extraGenres).distinct(),
                excludedFormats = if (noMovies) {
                    listOf("MOVIE")
                } else emptyList(),
                page = poolPage,
                // Grupo 3 D: avoidGenres na
                // consulta (genre_not_in).
                avoidGenres = avoidGenres.toList(),
                // Titulos derivados nao sao tratados como desconhecidos
                // quando a franquia de anime relacionada e muito popular.
                includeFranchisePopularity = poucoConhecido,
                countryOfOrigin = countryOfOrigin,
                        )
                    }
                }.awaitAll()
            }
            for (r in resultados) {
                index++
                when (r) {
                is AniListResult.Success -> {
                    for (anime in r.value) {
                        if (anime.id == excludeAniListId || anime.id in excludeAniListIds) continue
                        if (!seenIds.add(anime.id)) continue
                        val franchise = reiFranchiseKey(
                            anime.preferredTitle,
                        )
                        if (franchise.isNotBlank() &&
                            !seenFranchises.add(franchise)
                        ) continue
                        if (shortOnly && reiIsLongFranchiseSeason(
                                anime.preferredTitle,
                            )
                        ) continue
                        // p13: filtro real AniList — ano/nota/duracao/formato
                        // sem dado nao passa; duracao numerica manda sobre
                        // curto/longo binario. p17: maxScore teto da faixa.
                        if (movieOnly && anime.format != "MOVIE") continue
                        // Recomendacao e pra assistir agora: nao-lancado nunca entra.
                        if (anime.status?.uppercase() == "NOT_YET_RELEASED" || (anime.seasonYear ?: 0) > 2026) continue // prints: futuro fora de recomendacao
                        // pA: gw discover filtro — sem filme/status de
                        // verdade; duracao intersecta curto/longo+faixa.
                        if (noMovies && anime.format == "MOVIE") continue
                        // pG: gw dupla negacao discover — finished+
                        // releasing juntos excluem os dois status;
                        // so nao-lancado/cancelado/pausado passa (L2).
                        if (finishedOnly && releasingOnly) {
                            if (anime.status?.uppercase() in
                                setOf("FINISHED", "RELEASING")
                            ) continue
                        } else {
                            if (finishedOnly && anime.status?.uppercase() != "FINISHED") continue
                            if (releasingOnly && anime.status?.uppercase() != "RELEASING") continue
                        }
                        if (yearFrom != null && (anime.seasonYear ?: 0) < yearFrom) continue
                        if (yearTo != null && (anime.seasonYear ?: Int.MAX_VALUE) > yearTo) continue
                        if (minScore != null && (anime.averageScore ?: 0) < minScore) continue
                        if (maxScore != null && (anime.averageScore ?: Int.MAX_VALUE) > maxScore) continue
                        run {
                            val eps = anime.episodes
                            val lo = maxOf(minEpisodes ?: 1, if (longOnly) 24 else 1)
                            val hi = minOf(maxEpisodes ?: Int.MAX_VALUE, if (shortOnly) 14 else Int.MAX_VALUE)
                            if ((minEpisodes != null || maxEpisodes != null || longOnly || shortOnly) &&
                                (eps == null || eps !in lo..hi)
                            ) continue
                        }
                        if (!genre.isNullOrBlank() && genre !in anime.genres) continue
                        if ((listOfNotNull(extraGenre) + extraGenres).any { it !in anime.genres }) continue // pAI: gw anilist todos
                        if (anime.genres.any { it in avoidGenres }) continue
                        if (countryOfOrigin != null &&
                            !recommendationCardHasRequiredOrigin(
                                anime.countryOfOrigin,
                                countryOfOrigin,
                            )
                        ) continue
                        if (poucoConhecido &&
                            !recommendationCardFitsLowPopularityBand(
                                anime.popularity,
                                anime.relatedAnimeMaxPopularity,
                            )
                        ) continue
                        if (deps.aniListIntegrationService.findLocalAnimeIdsByAniListId(anime.id).isNotEmpty()) continue
                        fresh += anime.popularity to aniListCard(anime)
                        if (fresh.size >= collectCap) break
                    }
                }
                is AniListResult.Failure ->
                    if (index == 0) primeiraFalha = r.error
                }
            }
        }
        // seq15: entrega os menos conhecidos da faixa primeiro.
        var delivered = if (poucoConhecido) {
            fresh.sortedBy { it.first ?: Int.MAX_VALUE }
                .take(cap).map { it.second }
        } else fresh.map { it.second }
        // Kitsu complementar na recomendacao:
        // AniList principal; falhou, voltou vazio
        // ou parcial, o Kitsu preenche as vagas
        // que faltam (dedupe por titulo, capa
        // AniList principal). Fonte no card.
        if (delivered.size < cap &&
            countryOfOrigin == null &&
            permitirFallbackKitsu &&
            ReiKitsuFallback.deveCompletarComKitsu(
                aniListQtd = delivered.size,
                cap = cap,
                toggleAtivo = ReiKitsuToggle.ativo(),
                poucoConhecido = poucoConhecido,
            )
        ) {
            val kitsu = kitsuAsync?.await()
                .orEmpty()
            delivered = ReiKitsuFallback
                .completarVagas(delivered, kitsu, cap)
        } else {
            // Capa AniList+Kitsu sem esperar o
            // Kitsu: so mescla se ja terminou.
            if (kitsuAsync?.isCompleted == true) {
                delivered = ReiKitsuFallback
                    .mesclarCapas(
                        delivered,
                        runCatching {
                            kitsuAsync.await()
                        }.getOrNull().orEmpty(),
                    )
            } else {
                kitsuAsync?.cancel()
            }
        }
        if (delivered.isEmpty() && primeiraFalha != null) {
            return@guard AiResult.Failure(
                aniListErrorMessage(primeiraFalha),
            )
        }
        if (delivered.isEmpty()) AiResult.Empty(
            if (poucoConhecido) {
                "O AniList respondeu, mas não achei opção pouco conhecida" +
                    (genre?.let { " de $it" } ?: "") +
                    " fora da sua biblioteca nessa faixa. Quer que eu afrouxe pra mais conhecidos?"
            } else if (hasFilters) {
                "O AniList respondeu, mas não achei nada com todos esses " +
                    "filtros juntos (ano/nota/duração/formato) fora da sua " +
                    "biblioteca. Quer que eu afrouxe algum deles?"
            } else {
                "O AniList respondeu, mas tudo que veio já está na sua biblioteca ou fora do filtro."
            },
        ) else AiResult.Ok(delivered)
    }

    /** Kitsu discover com os mesmos criterios da
     * recomendacao AniList. Categoria do Kitsu e
     * OU na API, entao o pos-filtro exige todos os
     * generos pedidos nos generos reais do card. */
    override suspend fun recomendarKitsu(
        genre: String?, extraGenres: List<String>,
        limit: Int, avoidGenres: Set<String>,
        maxEpisodes: Int?, minEpisodes: Int?,
        noMovies: Boolean, movieOnly: Boolean,
        yearFrom: Int?, yearTo: Int?,
        minScore: Int?, maxScore: Int?,
        finishedOnly: Boolean,
        releasingOnly: Boolean,
        permitirFallbackAniList: Boolean,
    ): AiResult<List<AiAnimeCard>> = guard {
        val cap = limit.coerceIn(1, REI_MAX_CARDS)
        coroutineScope {
        // Vice-versa em paralelo (QA): AniList
        // parte junto; Kitsu cheio cancela,
        // parcial/vazio/falho preenche vagas.
        // "So Kitsu" desliga o complemento.
        val aniAsync = if (permitirFallbackAniList) {
            async {
                recomendarAniList(
                    genre = genre, limit = limit,
                    avoidGenres = avoidGenres,
                    extraGenres = extraGenres,
                    yearFrom = yearFrom,
                    yearTo = yearTo,
                    minScore = minScore,
                    maxScore = maxScore,
                    minEpisodes = minEpisodes,
                    maxEpisodes = maxEpisodes,
                    movieOnly = movieOnly,
                    noMovies = noMovies,
                    finishedOnly = finishedOnly,
                    releasingOnly = releasingOnly,
                    permitirFallbackKitsu = false,
                )
            }
        } else {
            null
        }
        val cards = recomendarKitsuFallback(
            genre = genre, extraGenre = null,
            extraGenres = extraGenres,
            cap = cap,
            shortOnly = false, longOnly = false,
            avoidGenres = avoidGenres,
            yearFrom = yearFrom, yearTo = yearTo,
            minScore = minScore, maxScore = maxScore,
            minEpisodes = minEpisodes,
            maxEpisodes = maxEpisodes,
            movieOnly = movieOnly, noMovies = noMovies,
            finishedOnly = finishedOnly,
            releasingOnly = releasingOnly,
        )
        if (cards.size >= cap) {
            aniAsync?.cancel()
            AiResult.Ok(cards.take(cap))
        } else if (aniAsync != null &&
            ReiKitsuFallback
                .deveCompletarComAniList(
                    kitsuQtd = cards.size, cap = cap,
                )
        ) {
            val aniCards = (aniAsync.await()
                as? AiResult.Ok)?.value.orEmpty()
            val completos = ReiKitsuFallback
                .completarVagas(cards, aniCards, cap)
            when {
                completos.isNotEmpty() ->
                    AiResult.Ok(completos)
                kitsuFalhou -> AiResult.Failure(
                    "Nao consegui consultar o " +
                        "Kitsu agora.",
                )
                else -> AiResult.Empty(
                    "Pesquisei no Kitsu e nao " +
                        "achei anime que caiba " +
                        "nesses filtros.",
                )
            }
        } else if (kitsuFalhou) {
            AiResult.Failure(
                "Nao consegui consultar o Kitsu agora.",
            )
        } else if (cards.isNotEmpty()) {
            AiResult.Ok(cards)
        } else {
            AiResult.Empty(
                "Pesquisei no Kitsu e nao achei " +
                    "anime que caiba nesses filtros.",
            )
        }
        }
    }

    override suspend fun buscarKitsu(
        term: String, limit: Int,
        permitirFallbackAniList: Boolean,
    ): AiResult<List<AiAnimeCard>> = guard {
        val cap = limit.coerceIn(1, 8)
        coroutineScope {
        // Vice-versa em paralelo (QA): AniList
        // parte junto; Kitsu cheio cancela,
        // parcial/vazio/falho preenche vagas.
        val aniAsync = if (permitirFallbackAniList) {
            async {
                buscarAniList(
                    term, limit,
                    permitirFallbackKitsu = false,
                )
            }
        } else {
            null
        }
        val result = ReiAnixKitsuCatalogProvider()
            .searchAnime(term, cap)
        val kitsuCards = when (result) {
            is ReiAnixCatalogResult.Success ->
                result.value.map {
                    ReiKitsuFallback.card(it)
                }
            else -> emptyList()
        }
        if (kitsuCards.size >= cap) {
            aniAsync?.cancel()
            AiResult.Ok(kitsuCards.take(cap))
        } else if (aniAsync != null) {
            val aniCards = (aniAsync.await()
                as? AiResult.Ok)?.value.orEmpty()
            val completos = ReiKitsuFallback
                .completarVagas(
                    kitsuCards, aniCards, cap,
                )
            when {
                completos.isNotEmpty() ->
                    AiResult.Ok(completos)
                result is
                    ReiAnixCatalogResult.Success ->
                    AiResult.Empty(
                        "Pesquisei no Kitsu e nao " +
                            "achei esse anime la.",
                    )
                else -> AiResult.Failure(
                    "Nao consegui consultar o " +
                        "Kitsu agora.",
                )
            }
        } else if (result is
            ReiAnixCatalogResult.Success
        ) {
            if (kitsuCards.isNotEmpty()) {
                AiResult.Ok(kitsuCards)
            } else {
                AiResult.Empty(
                    "Pesquisei no Kitsu e nao " +
                        "achei esse anime la.",
                )
            }
        } else {
            AiResult.Failure(
                "Nao consegui consultar o " +
                    "Kitsu agora.",
            )
        }
        }
    }

    /** Acao real: favoritar/desfavoritar na
     * Minha Lista local, verificando o estado
     * final antes de afirmar sucesso. */
    override suspend fun executarAcaoFavorito(
        animeId: Long,
        favoritar: Boolean,
    ): AiResult<Boolean> = guard {
        if (animeId <= 0L) {
            return@guard AiResult.Failure(
                "Esse anime nao esta na sua " +
                    "biblioteca local.",
            )
        }
        val r = if (favoritar) {
            deps.personalListService.add(animeId)
        } else {
            deps.personalListService.remove(animeId)
        }
        when (r) {
            is com.reianix.reianix_local.data.sqlite
                .ReiAnixPersonalListService
                .Result.Success -> {
                val conf = deps.personalListService
                    .contains(animeId)
                val estado = (conf as? com.reianix
                    .reianix_local.data.sqlite
                    .ReiAnixPersonalListService
                    .Result.Success)?.value
                if (estado == favoritar) {
                    AiResult.Ok(estado)
                } else {
                    AiResult.Failure(
                        "Executei, mas nao consegui " +
                            "confirmar o resultado " +
                            "na Minha Lista.",
                    )
                }
            }
            else -> AiResult.Failure(
                "Nao consegui alterar a Minha " +
                    "Lista agora.",
            )
        }
    }


    override suspend fun dadosUsuario(
    ): AiResult<ReiSabeTudo.DadosUsuario> = guard {
        val ctx = context?.applicationContext
        val perfil = ctx?.let {
            com.reianix.reianix_local.data.profile
                .ReiAnixProfileStore.from(it)
                .state.value
        }
        val wallpaper = ctx?.let {
            com.reianix.reianix_local.data.profile
                .ReiAnixWallpaperStore.from(it)
                .state.value
        }
        // Recompensa equipada vence na exibicao:
        // wallpaper theme, avatar e moldura.
        val recompensa = ctx?.let {
            com.reianix.reianix_local.data.collector
                .ReiAnixCollectorRewardStore.from(it)
                .state.value
        }
        val rows = runCatching {
            deps.sqliteLibraryRepository
                .collectorSnapshot()
        }.getOrDefault(emptyList())
        val disponiveis = rows.filter {
            it.missing != true
        }
        val concluidos = disponiveis.count { row ->
            row.watched == true ||
                ((row.duration ?: 0.0) > 0.0 &&
                    (row.progress ?: 0.0) >=
                    (row.duration ?: 0.0) * 0.9)
        }
        val tempo = disponiveis.sumOf { row ->
            val dur = row.duration ?: 0.0
            val prog = row.progress ?: 0.0
            when {
                row.watched == true && dur > 0 ->
                    dur
                dur > 0 -> minOf(prog, dur)
                else -> maxOf(prog, 0.0)
            }
        }.toLong()
        val favs = when (
            val r = deps.personalListService.list()
        ) {
            is com.reianix.reianix_local.data.sqlite
                .ReiAnixPersonalListService
                .Result.Success -> r.value
            else -> emptyList()
        }
        val favoritos = favs.mapNotNull {
            anime(it.animeId)?.title
        }
        val colecoes = runCatching {
            deps.personalCollectionsRepository
                .load()
        }.getOrDefault(emptyList())
            .map { it.name to it.animeIds.size }
        val cenas = ctx?.let {
            runCatching {
                com.reianix.reianix_local.player
                    .PlayerLocalMetadataStore(it)
                    .favoriteScenes()
            }.getOrDefault(emptyList())
        }.orEmpty().map { cena ->
            listOf(
                cena.note.animeTitle,
                cena.note.episodeLabel,
            ).filter { it.isNotBlank() }
                .joinToString(" · ")
                .ifBlank { "Cena salva" }
        }
        // Acompanhamento: status salvos nas
        // preferencias, titulo real da biblioteca.
        val prefs = runCatching {
            deps.sqliteSettingsRepository
                .allPreferences()
        }.getOrDefault(emptyMap())
        val porStatus = linkedMapOf<
            String, MutableList<String>>()
        for ((chave, valor) in prefs) {
            val prefixo =
                "reianix.personal.status."
            if (!chave.startsWith(prefixo)) {
                continue
            }
            val animeId = chave
                .removePrefix(prefixo)
                .toLongOrNull() ?: continue
            val status = com.reianix.reianix_local
                .data.personal.ReiAnixWatchStatus
                .entries.firstOrNull {
                    it.name == valor
                } ?: continue
            val titulo = anime(animeId)?.title
                ?: continue
            porStatus.getOrPut(status.label) {
                mutableListOf()
            }.add(titulo)
        }
        val journey = runCatching {
            deps.collectorJourneyService
                .loadJourney()
        }.getOrNull()
        val historico = rows
            .filter { (it.lastPlayedAt ?: 0.0) > 0 }
            .sortedByDescending {
                it.lastPlayedAt ?: 0.0
            }
            .distinctBy { it.animeId }
            .take(10)
            .mapNotNull { row ->
                row.animeTitle?.takeIf {
                    it.isNotBlank()
                }
            }
        val continuar = continueWatching()
            .take(10).map { it.animeTitle }
        val p = presentation()
        val biblioteca = runCatching {
            when (
                val r = deps.libraryQueryService
                    .animePage(10, 0)
            ) {
                is ReiAnixLibraryQueryResult
                    .Success -> r.value.items
                    .map { it.title }
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
        AiResult.Ok(
            ReiSabeTudo.DadosUsuario(
                nome = perfil?.name.orEmpty(),
                bio = perfil?.bio.orEmpty(),
                avatarNome = ReiSabeTudo
                    .nomeAvatar(
                        recompensa?.avatar
                            ?.takeIf { it.isNotBlank() }
                            ?: perfil?.avatar,
                    ),
                fotoPropria = perfil?.photo != null,
                molduraNome = ReiSabeTudo
                    .nomeMoldura(
                        recompensa?.frame
                            ?.takeIf { it.isNotBlank() }
                            ?: perfil?.frame,
                    ),
                wallpaperNome = ReiSabeTudo
                    .nomeWallpaper(
                        recompensa?.theme
                            ?.takeIf { it.isNotBlank() }
                            ?: wallpaper?.presetId,
                    ),
                wallpaperAplicado =
                    !recompensa?.theme.isNullOrBlank() ||
                        wallpaper?.imageName != null,
                animes = p.animeCount,
                episodiosDisponiveis =
                    p.availableEpisodeCount,
                episodiosConcluidos = concluidos,
                tempoAssistidoSegundos = tempo,
                favoritos = favoritos,
                colecoes = colecoes,
                cenas = cenas,
                acompanhamento = porStatus,
                nivel = journey?.level ?: 0,
                xp = journey?.xp ?: 0,
                conquistasDesbloqueadas =
                    journey?.achievementsUnlocked
                        ?: 0,
                conquistasTotal =
                    journey?.achievementsTotal ?: 0,
                historico = historico,
                continuar = continuar,
                biblioteca = biblioteca,
                idiomaTag = ctx?.let {
                    runCatching {
                        com.reianix.reianix_local
                            .ui.settings
                            .ReiAnixAppLocales
                            .selected(it)
                    }.getOrNull()
                },
                reiOnlineLigado = ctx?.let {
                    ReiOnlineConsent.podeEnviar(it)
                } ?: false,
            ),
        )
    }

    override suspend fun marcarEpisodioAssistido(
        animeId: Long,
        episodio: Int,
        temporada: Int?,
    ): AiResult<String> = guard {
        if (animeId <= 0L || episodio <= 0) {
            return@guard AiResult.Failure(
                "Esse episodio nao esta na sua " +
                    "biblioteca local.",
            )
        }
        val episodios = when (
            val r = deps.libraryQueryService
                .episodesForAnime(animeId)
        ) {
            is ReiAnixLibraryQueryResult.Success ->
                r.value
            else -> return@guard AiResult.Failure(
                "Nao consegui ler os episodios " +
                    "desse anime agora.",
            )
        }
        val candidatos = episodios.filter { ep ->
            ep.missing != true &&
                ep.number?.toInt() == episodio &&
                (temporada == null ||
                    ep.season == temporada)
        }
        when {
            candidatos.isEmpty() ->
                AiResult.Failure(
                    "O episodio $episodio nao " +
                        "esta na sua biblioteca " +
                        "pra esse anime.",
                )
            candidatos.size > 1 ->
                AiResult.Failure(
                    "Esse episodio existe em mais " +
                        "de uma temporada: me fala " +
                        "a temporada que eu marco.",
                )
            else -> {
                val ep = candidatos.single()
                val progresso = deps
                    .consumptionService
                    .setWatched(ep.id, true)
                if (progresso.isCompleted) {
                    AiResult.Ok(
                        "Episodio $episodio marcado " +
                            "como assistido.",
                    )
                } else {
                    AiResult.Failure(
                        "Executei, mas nao consegui " +
                            "confirmar o episodio " +
                            "como assistido.",
                    )
                }
            }
        }
    }

    private fun genreSame(a: String, b: String): Boolean {
        fun norm(x: String) = x.lowercase()
            .replace("-", "").replace(" ", "")
            .replace("scifi", "sciencefiction")
        return norm(a) == norm(b)
    }

    private suspend fun recomendarKitsuFallback(
        genre: String?, extraGenre: String?,
        extraGenres: List<String>, cap: Int,
        shortOnly: Boolean, longOnly: Boolean,
        avoidGenres: Set<String>,
        yearFrom: Int?, yearTo: Int?,
        minScore: Int?, maxScore: Int?,
        minEpisodes: Int?, maxEpisodes: Int?,
        movieOnly: Boolean, noMovies: Boolean,
        finishedOnly: Boolean, releasingOnly: Boolean,
    ): List<AiAnimeCard> {
        val wanted = (listOfNotNull(genre, extraGenre) +
            extraGenres).map { it.trim() }
            .filter { it.isNotBlank() }.distinct()
        kitsuFalhou = false
        val provider = ReiAnixKitsuCatalogProvider()
        val out = mutableListOf<AiAnimeCard>()
        val seen = mutableSetOf<String>()
        for (offset in listOf(0, 20, 40)) {
            if (out.size >= cap) break
            val result = provider.discoverAnime(
                categories = wanted,
                // Sem filme nao vira so TV: serie
                // ONA/OVA continua valendo e o
                // pos-filtro tira filme.
                subtype = if (movieOnly) "movie" else null,
                limit = 20,
                offset = offset,
            )
            if (result !is
                ReiAnixCatalogResult.Success
            ) {
                kitsuFalhou = true
                break
            }
            val animes = result.value
            if (animes.isEmpty()) break
            for (anime in animes) {
                if (!seen.add(anime.title.lowercase())) {
                    continue
                }
                if (shortOnly && reiIsLongFranchiseSeason(
                        anime.title,
                    )
                ) continue
                if (movieOnly && anime.format != "MOVIE") {
                    continue
                }
                if (noMovies && anime.format == "MOVIE") {
                    continue
                }
                val status = anime.status?.lowercase()
                if (status in setOf(
                        "upcoming", "unreleased", "tba",
                    )
                ) continue
                if (finishedOnly && releasingOnly) {
                    if (status in setOf(
                            "finished", "current",
                        )
                    ) continue
                } else {
                    if (finishedOnly &&
                        status != "finished"
                    ) continue
                    if (releasingOnly &&
                        status != "current"
                    ) continue
                }
                if (yearFrom != null &&
                    (anime.releaseYear ?: 0) < yearFrom
                ) continue
                if (yearTo != null &&
                    (anime.releaseYear ?: Int.MAX_VALUE) > yearTo
                ) continue
                if (minScore != null &&
                    (anime.averageScore ?: 0) < minScore
                ) continue
                if (maxScore != null &&
                    (anime.averageScore ?: Int.MAX_VALUE) > maxScore
                ) continue
                val eps = anime.episodes
                val lo = maxOf(
                    minEpisodes ?: 1,
                    if (longOnly) 24 else 1,
                )
                val hi = minOf(
                    maxEpisodes ?: Int.MAX_VALUE,
                    if (shortOnly) 14 else Int.MAX_VALUE,
                )
                if ((minEpisodes != null ||
                        maxEpisodes != null ||
                        longOnly || shortOnly) &&
                    (eps == null || eps !in lo..hi)
                ) continue
                if (wanted.any { want ->
                        anime.genres.none {
                            genreSame(want, it)
                        }
                    }
                ) continue
                if (anime.genres.any { g ->
                        avoidGenres.any { genreSame(it, g) }
                    }
                ) continue
                // Fora da biblioteca de verdade.
                val naBiblioteca = runCatching {
                    deps.libraryQueryService
                        .searchAnime(anime.title, limit = 1)
                }.getOrNull() is
                    ReiAnixLibraryQueryResult.Success
                if (naBiblioteca) continue
                out += ReiKitsuFallback.card(anime)
                if (out.size >= cap) break
            }
        }
        return out
    }

    // 10) AniList: parecidos com uma semente (recomendações da comunidade
    // do AniList). Exclui a própria semente e quem já está na biblioteca;
    // "curtinho" filtra por episódios conhecidos. Somente leitura.
    override suspend fun parecidosAniList(
        seedAniListId: Int,
        shortOnly: Boolean,
        limit: Int,
        excludeAniListIds: Set<Int>,
        longOnly: Boolean,
        avoidGenres: Set<String>,
        genre: String?,
        extraGenre: String?, extraGenres: List<String>, // pAI: gateway generos todos
        // p17: parecidos maxScore — teto da faixa entra na chave.
        yearFrom: Int?, yearTo: Int?, minScore: Int?,
        maxScore: Int?,
        minEpisodes: Int?, maxEpisodes: Int?,
        movieOnly: Boolean,
        // pA: gw cached params
        noMovies: Boolean, finishedOnly: Boolean,
        releasingOnly: Boolean, unfinishedOnly: Boolean,
        startedOnly: Boolean, // pC: gw startedOnly
    ): AiResult<List<AiAnimeCard>> = cachedAniList(
        "similar:$seedAniListId:$genre:$extraGenre:${extraGenres.sorted()}:$shortOnly:$longOnly:$limit:" +
            excludeAniListIds.sorted().joinToString(",") + ":" + avoidGenres.sorted().joinToString(",") +
            ":y=$yearFrom-$yearTo:s=$minScore-$maxScore:e=$minEpisodes-$maxEpisodes:movie=$movieOnly:nm=$noMovies:f=$finishedOnly:r=$releasingOnly:u=$unfinishedOnly:st=$startedOnly", // pD: cache unfinished similar pE: cache started similar
    ) {
        parecidosAniListUncached(
            seedAniListId, shortOnly, limit, excludeAniListIds, longOnly,
            avoidGenres, genre, extraGenre, extraGenres, // pAIfix: extras ordem parecidos
            yearFrom, yearTo, minScore, maxScore,
            minEpisodes, maxEpisodes, movieOnly,
            // pA: gw repassa parecidos
            // pE: repassa started parecidos (juiz J3).
            noMovies, finishedOnly, releasingOnly, unfinishedOnly,
            startedOnly, // pAIfix: parecidos sem duplicado
            // pAI: gw repassa extras parecidos.
        )
    }

    private suspend fun parecidosAniListUncached(
        seedAniListId: Int,
        shortOnly: Boolean = false,
        limit: Int = REI_DEFAULT_CARDS,
        excludeAniListIds: Set<Int> = emptySet(),
        longOnly: Boolean = false,
        avoidGenres: Set<String> = emptySet(),
        genre: String? = null,
        extraGenre: String? = null, extraGenres: List<String> = emptyList(), // pAI: gateway generos todos
        yearFrom: Int? = null, yearTo: Int? = null, minScore: Int? = null,
        maxScore: Int? = null,
        minEpisodes: Int? = null, maxEpisodes: Int? = null,
        movieOnly: Boolean = false,
        // pA: gw anilist params
        noMovies: Boolean = false, finishedOnly: Boolean = false,
        releasingOnly: Boolean = false, unfinishedOnly: Boolean = false,
        startedOnly: Boolean = false, // pC: gw startedOnly
    ): AiResult<List<AiAnimeCard>> = guard {
        val cap = limit.coerceIn(1, REI_MAX_CARDS)
        when (val r = deps.aniListIntegrationService.recommended(seedAniListId, 40)) {
            is AniListResult.Success -> {
                val fresh = mutableListOf<AiAnimeCard>()
                val seen = mutableSetOf<Int>()
                val seenFranchises = mutableSetOf<String>()
                for (anime in r.value) {
                    if (anime.id == seedAniListId || anime.id in excludeAniListIds || !seen.add(anime.id)) continue
                    val franchise = reiFranchiseKey(
                        anime.preferredTitle,
                    )
                    if (franchise.isNotBlank() &&
                        !seenFranchises.add(franchise)
                    ) continue
                    if (shortOnly && reiIsLongFranchiseSeason(
                            anime.preferredTitle,
                        )
                    ) continue
                    if (anime.format == "MUSIC" || anime.format == "SPECIAL") continue
                    // p13: parecidos respeitam restricoes (ano/nota/
                    // duracao/formato), duracao numerica manda no binario.
                    // p17: parecidos teto faixa — maxScore sem dado fora.
                    if (movieOnly && anime.format != "MOVIE") continue
                    if (anime.status?.uppercase() == "NOT_YET_RELEASED" || (anime.seasonYear ?: 0) > 2026) continue // prints: futuro fora de recomendacao
                    // pA: gw parecidos filtro — idem discover.
                    if (noMovies && anime.format == "MOVIE") continue
                    // pG: gw dupla negacao parecidos — idem
                    // discover: exclui finalizado E em
                    // lancamento de verdade (L2).
                    if (finishedOnly && releasingOnly) {
                        if (anime.status?.uppercase() in
                            setOf("FINISHED", "RELEASING")
                        ) continue
                    } else {
                        if (finishedOnly && anime.status?.uppercase() != "FINISHED") continue
                        if (releasingOnly && anime.status?.uppercase() != "RELEASING") continue
                    }
                    if (yearFrom != null && (anime.seasonYear ?: 0) < yearFrom) continue
                    if (yearTo != null && (anime.seasonYear ?: Int.MAX_VALUE) > yearTo) continue
                    if (minScore != null && (anime.averageScore ?: 0) < minScore) continue
                    if (maxScore != null && (anime.averageScore ?: Int.MAX_VALUE) > maxScore) continue
                    run {
                        val eps = anime.episodes
                        val lo = maxOf(minEpisodes ?: 1, if (longOnly) 24 else 1)
                        val hi = minOf(maxEpisodes ?: Int.MAX_VALUE, if (shortOnly) 14 else Int.MAX_VALUE)
                        if ((minEpisodes != null || maxEpisodes != null || longOnly || shortOnly) &&
                            (eps == null || eps !in lo..hi)
                        ) continue
                    }
                    if (!genre.isNullOrBlank() && genre !in anime.genres) continue
                    if ((listOfNotNull(extraGenre) + extraGenres).any { it !in anime.genres }) continue // pAI: gw anilist todos
                    if (anime.genres.any { it in avoidGenres }) continue
                    if (deps.aniListIntegrationService.findLocalAnimeIdsByAniListId(anime.id).isNotEmpty()) continue
                    fresh += aniListCard(anime)
                    if (fresh.size >= cap) break
                }
                if (fresh.isEmpty()) AiResult.Empty(
                    "O AniList não trouxe parecidos fora da sua biblioteca" +
                        (genre?.let { " de $it" } ?: "") +
                        (if (avoidGenres.isNotEmpty()) " sem ${avoidGenres.joinToString(", ")}" else "") +
                        if (shortOnly) " e curtinhos o bastante." else ".",
                ) else AiResult.Ok(fresh)
            }
            is AniListResult.Failure -> AiResult.Failure(aniListErrorMessage(r.error))
        }
    }

    // 11) Comunidade AniList, somente leitura e sem conta (2026-12-22):
    // nota/estatísticas, reviews, fórum/discussões, feed e discussão de
    // episódio. Só o título pedido e o id público saem do aparelho; nada
    // de postar, comentar ou dar nota por aqui.
    override suspend fun comunidadeNota(
        title: String,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityStats> {
        val card = when (val found = resolveAniListCard(title, knownId, language)) {
            is AiResult.Ok -> found.value
            is AiResult.Empty -> return found
            is AiResult.Failure -> return found
        }
        val id = card.aniListId ?: return AiResult.Empty(
            if (language == "en") "I could not find “$title” on AniList."
            else "Não achei “$title” no AniList.",
        )
        return cachedAniList("community-stats:$id:$language") {
            guard {
                when (val r = deps.aniListIntegrationService.communityStats(id)) {
                    is AniListResult.Success -> AiResult.Ok(
                        AiCommunityStats(
                            card = card,
                            averageScore = r.value.averageScore,
                            meanScore = r.value.meanScore,
                            popularity = r.value.popularity,
                            favourites = r.value.favourites,
                            scoreDistribution = r.value.scoreDistribution,
                            statusDistribution = r.value.statusDistribution,
                            topReviews = translateReviews(r.value.topReviews.map { it.toAi() }, language),
                        ),
                    )
                    is AniListResult.Failure -> AiResult.Failure(aniListErrorMessage(r.error))
                }
            }
        }
    }

    override suspend fun comunidadeReviews(
        title: String,
        limit: Int,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityReviews> {
        val card = when (val found = resolveAniListCard(title, knownId, language)) {
            is AiResult.Ok -> found.value
            is AiResult.Empty -> return found
            is AiResult.Failure -> return found
        }
        val id = card.aniListId ?: return AiResult.Empty(
            if (language == "en") "I could not find “$title” on AniList."
            else "Não achei “$title” no AniList.",
        )
        val full = cachedAniList("community-reviews:$id:$language") {
            guard {
                when (val r = deps.aniListIntegrationService.communityReviews(id, 8)) {
                    is AniListResult.Success -> AiResult.Ok(
                        AiCommunityReviews(card, translateReviews(r.value.map { it.toAi() }, language)),
                    )
                    is AniListResult.Failure -> AiResult.Failure(aniListErrorMessage(r.error))
                }
            }
        }
        return when (full) {
            is AiResult.Ok -> AiResult.Ok(
                full.value.copy(reviews = full.value.reviews.take(limit.coerceIn(1, 8))),
            )
            is AiResult.Empty -> full
            is AiResult.Failure -> full
        }
    }

    override suspend fun comunidadeForum(
        title: String,
        episode: Int?,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityThreads> {
        if (episode != null && episode !in 1..5000) return AiResult.Empty(
            if (language == "en") {
                "Episode $episode does not work for me: episode numbers start at 1. " +
                    "Tell me a valid episode number and I will look for its discussion."
            } else {
                "Episódio $episode não dá: número de episódio começa no 1. " +
                    "Me fala um número válido que eu procuro a discussão dele."
            },
        )
        val card = when (val found = resolveAniListCard(title, knownId, language)) {
            is AiResult.Ok -> found.value
            is AiResult.Empty -> return found
            is AiResult.Failure -> return found
        }
        val id = card.aniListId ?: return AiResult.Empty(
            if (language == "en") "I could not find “$title” on AniList."
            else "Não achei “$title” no AniList.",
        )
        return cachedAniList("community-threads:$id:${episode ?: 0}:$language") {
            guard {
                when (val r = deps.aniListIntegrationService.communityThreads(id, episode, 15)) {
                    is AniListResult.Success -> {
                        val translatedThreads = mapCommunityWithTranslationBudget(
                            values = r.value,
                            translate = { thread ->
                                translateCommunityTitleFlagged(thread.title, language)
                            },
                            fallback = { thread ->
                                communityTitleWithoutTranslation(thread.title, language)
                            },
                        )
                        AiResult.Ok(
                            AiCommunityThreads(
                                card,
                                translatedThreads.mapIndexed { index, (threadTitle, threadTranslated) ->
                                    val thread = r.value[index]
                                    AiCommunityThread(
                                        id = thread.id,
                                        title = threadTitle,
                                        replyCount = thread.replyCount,
                                        userName = thread.userName,
                                        translated = threadTranslated,
                                    )
                                },
                            ),
                        )
                    }
                    is AniListResult.Failure -> AiResult.Ok(
                        AiCommunityThreads(
                            card = card,
                            threads = emptyList(),
                            failureMessage = aniListErrorMessage(r.error),
                        ),
                    )
                }
            }
        }
    }

    override suspend fun comunidadeFeed(
        title: String?,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityFeed> {
        val card = if (title.isNullOrBlank()) null else when (val found = resolveAniListCard(title, knownId, language)) {
            is AiResult.Ok -> found.value
            is AiResult.Empty -> return found
            is AiResult.Failure -> return found
        }
        val id = card?.aniListId
        if (title != null && id == null) return AiResult.Empty(
            if (language == "en") "I could not find “$title” on AniList."
            else "Não achei “$title” no AniList.",
        )
        return cachedAniList("community-feed:${id ?: 0}:$language") {
            guard {
                when (val r = deps.aniListIntegrationService.communityActivities(id, 8)) {
                    is AniListResult.Success -> {
                        val activities = mapCommunityWithTranslationBudget(
                            values = r.value,
                            translate = { activity ->
                                val text = activity.text?.takeIf { it.isNotBlank() }
                                val localized = text?.let {
                                    translateCommunityTitleFlagged(it, language, 160)
                                }
                                AiCommunityActivity(
                                    userName = activity.userName,
                                    status = activity.status,
                                    progress = activity.progress,
                                    mediaTitle = activity.mediaTitle,
                                    text = localized?.first,
                                    textTranslated = localized?.second ?: true,
                                    id = activity.id,
                                )
                            },
                            fallback = { activity ->
                                val clean = activity.text?.takeIf { it.isNotBlank() }
                                    ?.let { cleanCommunityText(it, 160) }
                                AiCommunityActivity(
                                    userName = activity.userName,
                                    status = activity.status,
                                    progress = activity.progress,
                                    mediaTitle = activity.mediaTitle,
                                    text = clean,
                                    textTranslated = clean?.let {
                                        communityTextInLanguage(it, language)
                                    } ?: true,
                                    id = activity.id,
                                )
                            },
                        )
                        AiResult.Ok(AiCommunityFeed(card, activities))
                    }
                    is AniListResult.Failure -> AiResult.Failure(aniListErrorMessage(r.error))
                }
            }
        }
    }


    override suspend fun comunidadeForumGeral(language: String): AiResult<List<AiCommunityThread>> =
        cachedAniList("community-forum-general:$language") {
            guard {
                when (val r = deps.aniListIntegrationService.communityForumGeneral(8)) {
                    is AniListResult.Success -> {
                        val translatedThreads = mapCommunityWithTranslationBudget(
                            values = r.value,
                            translate = { thread ->
                                translateCommunityTitleFlagged(thread.title, language)
                            },
                            fallback = { thread ->
                                communityTitleWithoutTranslation(thread.title, language)
                            },
                        )
                        AiResult.Ok(
                            translatedThreads.mapIndexed { index, (threadTitle, threadTranslated) ->
                                val thread = r.value[index]
                                AiCommunityThread(
                                    id = thread.id,
                                    title = threadTitle,
                                    replyCount = thread.replyCount,
                                    userName = thread.userName,
                                    translated = threadTranslated,
                                )
                            },
                        )
                    }
                    is AniListResult.Failure -> AiResult.Failure(aniListErrorMessage(r.error))
                }
            }
        }

    /** Comentários do tópico mais ativo (ou do episódio pedido). */
    override suspend fun comunidadeComentarios(
        title: String,
        episode: Int?,
        knownId: Int?,
        language: String,
        topicIndex: Int,
    ): AiResult<AiCommunityComments> {
        if (episode != null && episode !in 1..5000) return AiResult.Empty(
            if (language == "en") {
                "Episode $episode does not work for me: episode numbers start at 1. " +
                    "Tell me a valid episode number and I will look for its discussion."
            } else {
                "Episódio $episode não dá: número de episódio começa no 1. " +
                    "Me fala um número válido que eu procuro a discussão dele."
            },
        )
        val threads = when (val r = comunidadeForum(title, episode, knownId, language)) {
            is AiResult.Ok -> r.value
            is AiResult.Empty -> return r
            is AiResult.Failure -> return r
        }
        val pool = if (episode == null) threads.threads else threads.threads.filter { thread ->
            communityThreadMatchesEpisode(thread.title, episode)
        }
        if (episode != null && pool.isEmpty()) {
            return AiResult.Empty(
                if (language == "en") {
                    "I could not find an episode $episode discussion about " +
                        "${threads.card.title} in the AniList forum, so I will not " +
                        "show you comments from another topic."
                } else {
                    "Não achei discussão do episódio $episode de ${threads.card.title} " +
                        "no fórum do AniList, então não vou te mostrar comentário de outro tópico."
                },
            )
        }
        // Ordinal da leva exibida ("resume o segundo tópico") indexa o
        // pool de verdade; fora do pool é honesto, nunca o 1º em silêncio.
        val indexed = pool.filter { it.id != null }
        val thread = indexed.getOrNull(topicIndex.coerceAtLeast(0))
            ?: return AiResult.Empty(
                when {
                    indexed.isEmpty() && language == "en" ->
                        "I found topics about ${threads.card.title}, but with no comments to read right now."
                    indexed.isEmpty() ->
                        "Achei tópicos de ${threads.card.title}, mas sem comentários pra ler agora."
                    language == "en" ->
                        "I could not find that topic among the ones I listed about " +
                            "${threads.card.title}, so I will not summarize a different one. " +
                            "Ask me for the forum topics again and pick from the list."
                    else ->
                        "Não achei esse tópico entre os que eu listei de " +
                            "${threads.card.title}, então não vou resumir outro no lugar. " +
                            "Me pede os tópicos do fórum de novo e escolhe da lista."
                },
            )
        return cachedAniList("community-comments:${thread.id}:$language") {
            guard {
                when (val r = deps.aniListIntegrationService.communityThreadComments(thread.id!!, 8)) {
                    is AniListResult.Success -> {
                        val comments = mapCommunityWithTranslationBudget(
                            values = r.value,
                            translate = { comment ->
                                translateCommunityTitleFlagged(comment.comment, language, 220)
                            },
                            fallback = { comment ->
                                val clean = cleanCommunityText(comment.comment, 220)
                                clean to communityTextInLanguage(clean, language)
                            },
                        ).mapIndexed { index, (commentText, commentTranslated) ->
                            AiCommunityComment(
                                comment = commentText,
                                userName = r.value[index].userName,
                                translated = commentTranslated,
                            )
                        }
                        AiResult.Ok(
                            AiCommunityComments(
                                card = threads.card,
                                threadTitle = thread.title,
                                threadTranslated = thread.translated,
                                threadId = thread.id,
                                replyCount = thread.replyCount,
                                comments = comments,
                            ),
                        )
                    }
                    is AniListResult.Failure -> AiResult.Failure(aniListErrorMessage(r.error))
                }
            }
        }
    }

    /**
     * Traduz para o idioma do usuário (pt/en); sem tradução, original
     * rotulado pelo cérebro — nunca finge que traduziu. Resumo cortado
     * antes de traduzir para não queimar a cota diária à toa.
     */
    private suspend fun translateReviews(
        reviews: List<AiCommunityReview>,
        language: String = "pt",
    ): List<AiCommunityReview> = mapCommunityWithTranslationBudget(
        values = reviews,
        translate = { review ->
            val input = review.summary.take(180)
            val translated = deps.aniListIntegrationService
                .translateCommunityText(
                    input,
                    if (language == "en") "en" else "pt-BR",
                )
                ?.let { cleanCommunityText(it, 220) }
                ?.takeIf {
                    it.isNotBlank() &&
                        it != cleanCommunityText(input, 220) &&
                        communityTextInLanguage(it, language)
                }
            translated?.let { review.copy(summary = it, translated = true) }
        },
        fallback = { review ->
            review.copy(translated = communityTextInLanguage(review.summary, language))
        },
    )

    /**
     * Título de tópico/comentário no idioma do usuário. A tradução
     * automática falha às vezes e devolvia o original, misturando
     * inglês e português na mesma lista ("Episode 11 Discussion" ao
     * lado de "Discussão do episódio 8"). Por isso o padrão de
     * discussão de episódio é normalizado de forma determinística
     * ANTES e DEPOIS da tradução: o nome do anime fica intacto, só o
     * molde do título muda de idioma.
     */
    private suspend fun translateCommunityTitle(
        raw: String,
        language: String,
        max: Int = 140,
    ): String = translateCommunityTitleFlagged(raw, language, max).first

    /**
     * Igual, mas devolve se o texto final está no idioma do usuário.
     * Molde local e tradução bem-sucedida = true; original que vazou =
     * heurística de idioma (ambíguo/curto sem marca = true, pra não
     * rotular nome próprio como estrangeiro).
     */
    private suspend fun translateCommunityTitleFlagged(
        raw: String,
        language: String,
        max: Int = 140,
    ): Pair<String, Boolean> {
        val clean = cleanCommunityText(raw, max)
        if (clean.isBlank()) return clean to true
        val normalized = normalizeEpisodeThreadTitle(clean, language)
        // Molde de episódio só resolve sozinho quando o título INTEIRO é
        // o molde (nome do anime como prefixo conta): aí não queima cota
        // traduzindo o nome, que pode sair traduzido errado. Molde
        // parcial ("Why episode 11 broke me" -> "Why episódio 11 broke
        // me") NÃO é tradução: segue para o MT e, sem MT, volta o
        // original rotulado — nunca a mistura sem marca.
        if (normalized != clean && episodeTitleFullyInLanguage(normalized, language)) {
            return normalized to true
        }
        val target = if (language == "en") "en" else "pt-BR"
        val translated = try {
            withTimeoutOrNull(COMMUNITY_TEXT_TRANSLATION_TIMEOUT_MS) {
                deps.aniListIntegrationService.translateCommunityText(clean, target)
            }?.takeIf { it.isNotBlank() && it != clean }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (translated != null) {
            val out = normalizeEpisodeThreadTitle(cleanCommunityText(translated, max), language)
            // MT que devolve mistura ("Why episódio 11 broke me") é
            // descartado: original rotulado é mais honesto que mistura.
            // pAW: so a heuristica de frase aceita saida do MT;
            // episodeTitleFullyInLanguage passa por ausencia de
            // palavra forte e aceitava mistura ("man a musica
            // final hits different") sem rotulo.
            if (communityTextInLanguage(out, language)) {
                return out to true
            }
        }
        return communityTitleWithoutTranslation(clean, language, max)
    }

    private fun communityTitleWithoutTranslation(
        raw: String,
        language: String,
        max: Int = 140,
    ): Pair<String, Boolean> {
        val clean = cleanCommunityText(raw, max)
        if (clean.isBlank()) return clean to true
        val normalized = normalizeEpisodeThreadTitle(clean, language)
        val alreadyLocalized = normalized != clean &&
            episodeTitleFullyInLanguage(normalized, language)
        return if (alreadyLocalized) {
            normalized to true
        } else {
            clean to communityTextInLanguage(clean, language)
        }
    }

    /**
     * O título normalizado está inteiro no idioma do usuário? Verdadeiro
     * sem palavra estrangeira forte, ou com o molde ancorado no fim
     * ("Frieren: Discussão do episódio 11", "The Apothecary Diaries -
     * Discussão do episódio 11") e prefixo sem palavra de frase
     * estrangeira ("Best girl? - ..." não passa: é frase, não nome).
     */
    private fun episodeTitleFullyInLanguage(normalized: String, language: String): Boolean {
        val enStrong = setOf(
            "episode", "discussion", "why", "what", "how", "best", "girl",
            "ending", "broke", "me", "my", "this", "that", "is", "are",
            "was", "were", "thoughts", "anyone", "else", "really", "about",
            "after", "before", "when", "where", "who", "without", "with",
            "never", "thanks", "please", "loved", "hate", "great", "worst",
            "good", "bad", "season", "chapter", "thread", "finale", "peak",
            "notes", "cinema",
        )
        val ptStrong = setOf(
            "episodio", "discussao", "melhor", "garota", "que", "como",
            "porque", "isso", "esse", "essa", "com", "sem", "topico",
            "resenha", "amei", "odeio", "muito", "bom", "ruim", "pior",
            "temporada", "capitulo", "alguem", "sobre", "depois", "antes",
            "quando", "onde", "quem", "esta", "estao", "voce", "nao",
            "nunca", "obrigado", "gostei", "lindo", "perfeito", "finalmente",
            "demais", "obra",
        )
        val foreign = if (language == "en") ptStrong else enStrong
        val toks = normalize(normalized).split(" ").filter { it.isNotBlank() }
        if (toks.none { it in foreign }) return true
        val moldeSuffix = if (language == "en") {
            Regex("""(?i)\s*[-:|]\s*episode \d+ discussion[.!?]?$""")
        } else {
            Regex("""(?i)\s*[-:|]\s*discuss[aã]o do epis[oó]dio \d+[.!?]?$""")
        }
        val trimmed = normalized.trim()
        if (!moldeSuffix.containsMatchIn(trimmed)) return false
        val prefix = moldeSuffix.replace(trimmed, "")
        // Prefixo é nome do anime: ponte de título (the/of/and) pode,
        // palavra de frase estrangeira não.
        val sentenceWords = foreign - setOf("cinema")
        return normalize(prefix).split(" ").filter { it.isNotBlank() }
            .none { it in sentenceWords }
    }

    /**
     * Heurística leve pt/en p/ flag. Empate não é "traduzido": com
     * evidência dos dois lados é mistura/estrangeiro (rótulo), e 0x0 com
     * 2+ tokens minúsculos desconhecidos em pt também rotula ("Peak
     * cinema, no notes" sem MT não vaza sem marca). Nome próprio
     * capitalizado não é rotulado como estrangeiro, e em en o 0x0 fica
     * sem rótulo (o AniList é majoritariamente em inglês).
     */
    private fun communityTextInLanguage(text: String, language: String): Boolean {
        val toks = normalize(text).split(" ").filter { it.isNotBlank() }
        if (toks.isEmpty()) return true
        val enWords = setOf(
            "the", "episode", "discussion", "best", "girl", "ending", "what",
            "why", "how", "this", "that", "with", "without", "thread",
            "thoughts", "anyone", "else", "really", "about", "after",
            "before", "when", "where", "who", "is", "are", "was", "were",
            "you", "your", "not", "never", "thanks", "please", "season",
            "chapter", "love", "hate", "great", "worst", "good", "bad",
            "loved", "loves", "peak", "notes", "broke", "finale", "amazing",
            "beautiful", "perfect", "finally", "masterpiece", "underrated",
            "overrated", "favorite", "favourite", "character", "characters",
            "scene", "moment", "literally", "actually", "just", "very",
            "much", "more", "most", "ever", "insane", "wow", "omg", "me",
            "my",
            // pAW: vocabulario real de comentario — print
            // "man the ending song..." / "it's the awkward
            // smile..." vazava sem rotulo porque song/
            // smile/awkward/contracoes nao contavam.
            "man", "song", "smile", "awkward", "cute",
            "funny", "sad", "happy", "cry", "crying",
            "tears", "voice", "music", "opening",
            "animation", "story", "plot",
            "last", "first", "new", "look", "looks",
            "feel", "feels", "felt", "think", "thought",
            "know", "see", "seen", "watch", "watched",
            "watching", "episodes", "boy", "guy", "guys",
            "people", "everyone", "someone", "something",
            "anything", "nothing", "everything", "always",
            "still", "already", "even", "also", "too",
            "many", "better", "enjoy", "enjoyed", "hope",
            "wish", "wait", "waiting", "next", "week",
            "today", "now", "then", "here", "there",
            "these", "those", "while", "because", "but",
            "and", "of", "to", "in", "on", "for", "be",
            "been", "has", "have", "had", "do", "does",
            "did", "can", "could", "will", "would",
            "should", "he", "she", "we", "they", "his",
            "her", "our", "their", "him", "them", "am",
            "an", "at", "by", "from", "if", "or", "all",
            "any", "some", "one", "two", "other", "into",
            "over", "under", "again", "once", "only",
            "own", "same", "than", "its", "dont", "cant",
            "wont", "im", "ive", "thats", "whats", "lets",
            "didnt", "doesnt", "isnt", "wasnt", "couldnt",
            "wouldnt", "shouldnt", "havent", "hasnt",
            "aint", "gonna", "wanna", "gotta", "kinda",
            "yeah", "yep", "nah", "bro", "dude", "lol",
            "lmao", "wtf", "imo", "tbh", "ngl",
        )
        val ptWords = setOf(
            "episodio", "discussao", "melhor", "garota", "que", "como",
            "porque", "isso", "esse", "essa", "com", "sem", "topico",
            "resenha", "amei", "odeio", "muito", "bom", "ruim", "pior",
            "temporada", "capitulo", "alguem", "sobre", "depois", "antes",
            "quando", "onde", "quem", "esta", "estao", "voce", "nao",
            "nunca", "obrigado", "gostei", "lindo", "perfeito", "finalmente",
            "demais", "obra", "historia", "personagem", "personagens",
            "cena", "momento", "literalmente", "muita", "muitas", "todos",
            "todas", "foi", "era", "sao", "tem", "tinha", "achei", "acho",
            "pra", "para", "por", "uma", "uns", "umas", "dos", "das", "nas",
            "nos", "pelo", "pela", "ja", "mais", "menos", "bem", "mal",
        )
        var enHits = toks.count { it in enWords }
        var ptHits = toks.count { it in ptWords }
        if (text.any { it in "çãõáéíóúâêôà" }) ptHits += 2
        if (text.any { it in "ÇÃÕÁÉÍÓÚÂÊÔÀ" }) ptHits += 2
        if (enHits == 0 && ptHits == 0) {
            if (language == "en") return true
            // pt: título/comentário desconhecido com 2+ palavras comuns
            // (minúsculas) ganha rótulo; nome próprio capitalizado, não.
            val rawToks = text.split(Regex("""\s+""")).filter { it.isNotBlank() }
            val allProper = rawToks.all { tok ->
                tok.firstOrNull()?.isUpperCase() == true ||
                    tok.none { it.isLetter() }
            }
            return toks.size < 2 || (allProper && toks.size <= 3)
        }
        if (enHits == ptHits) return false
        return if (language == "en") enHits > ptHits else ptHits > enHits
    }

    /** Tópico casa o episódio: dígito, "#11" ou número por extenso pt/en. */
    private fun communityThreadMatchesEpisode(title: String, episode: Int): Boolean {
        if (Regex("""#\s*$episode\b""").containsMatchIn(title)) return true
        val t = normalize(title)
        if (Regex("""\b(episode|ep|episodio) $episode\b""").containsMatchIn(t)) return true
        val words = mapOf(
            1 to listOf("um", "one", "primeiro", "first"),
            2 to listOf("dois", "two", "segundo", "second"),
            3 to listOf("tres", "three", "terceiro", "third"),
            4 to listOf("quatro", "four", "quarto", "fourth"),
            5 to listOf("cinco", "five", "quinto", "fifth"),
            6 to listOf("seis", "six", "sexto", "sixth"),
            7 to listOf("sete", "seven", "setimo", "seventh"),
            8 to listOf("oito", "eight", "oitavo", "eighth"),
            9 to listOf("nove", "nine", "nono", "ninth"),
            10 to listOf("dez", "ten", "decimo", "tenth"),
            11 to listOf("onze", "eleven", "decimo primeiro", "eleventh"),
            12 to listOf("doze", "twelve", "decimo segundo", "twelfth"),
            13 to listOf("treze", "thirteen", "decimo terceiro", "thirteenth"),
            14 to listOf("quatorze", "fourteen", "decimo quarto", "fourteenth"),
            15 to listOf("quinze", "fifteen", "decimo quinto", "fifteenth"),
            16 to listOf("dezesseis", "sixteen", "decimo sexto", "sixteenth"),
            17 to listOf("dezessete", "seventeen", "decimo setimo", "seventeenth"),
            18 to listOf("dezoito", "eighteen", "decimo oitavo", "eighteenth"),
            19 to listOf("dezenove", "nineteen", "decimo nono", "nineteenth"),
            20 to listOf("vinte", "twenty", "vigesimo", "twentieth"),
        )
        // p14: extenso composto topico (R3-B ressalva #18): topico
        // intitulado "Episode Twenty Three"/"episodio vinte e tres"
        // casa o episodio 23, nao so digito/#23.
        val compound = mutableListOf<String>()
        val tensPt = mapOf(
            20 to "vinte", 30 to "trinta", 40 to "quarenta", 50 to "cinquenta",
            60 to "sessenta", 70 to "setenta", 80 to "oitenta", 90 to "noventa",
        )
        val tensEn = mapOf(
            20 to "twenty", 30 to "thirty", 40 to "forty", 50 to "fifty",
            60 to "sixty", 70 to "seventy", 80 to "eighty", 90 to "ninety",
        )
        val ordTensPt = mapOf(
            20 to "vigesimo", 30 to "trigesimo", 40 to "quadragesimo",
            50 to "quinquagesimo", 60 to "sexagesimo", 70 to "setuagesimo",
            80 to "octogesimo", 90 to "nonagesimo",
        )
        val unitPt = mapOf(
            1 to "um", 2 to "dois", 3 to "tres", 4 to "quatro", 5 to "cinco",
            6 to "seis", 7 to "sete", 8 to "oito", 9 to "nove",
        )
        val unitEn = mapOf(
            1 to "one", 2 to "two", 3 to "three", 4 to "four", 5 to "five",
            6 to "six", 7 to "seven", 8 to "eight", 9 to "nine",
        )
        val ordUnitPt = mapOf(
            1 to "primeiro", 2 to "segundo", 3 to "terceiro", 4 to "quarto",
            5 to "quinto", 6 to "sexto", 7 to "setimo", 8 to "oitavo",
            9 to "nono",
        )
        val ordUnitEn = mapOf(
            1 to "first", 2 to "second", 3 to "third", 4 to "fourth",
            5 to "fifth", 6 to "sixth", 7 to "seventh", 8 to "eighth",
            9 to "ninth",
        )
        if (episode in 21..99 && episode % 10 != 0) {
            val t10 = episode / 10 * 10
            val u = episode % 10
            compound += "${tensPt[t10]} e ${unitPt[u]}"
            compound += "${ordTensPt[t10]} ${ordUnitPt[u]}"
            compound += "${tensEn[t10]} ${unitEn[u]}"
            compound += "${tensEn[t10]} ${ordUnitEn[u]}"
        }
        if (episode in 101..120) {
            val rest = episode - 100
            val restPt = words[rest]?.firstOrNull()
            val restEn = words[rest]?.getOrNull(1)
            if (restPt != null) compound += "cento e $restPt"
            if (restEn != null) {
                compound += "one hundred $restEn"
                compound += "hundred $restEn"
            }
        }
        return (words[episode].orEmpty() + compound).any { w ->
            Regex("""\b(episode|ep|episodio) $w\b""").containsMatchIn(t)
        }
    }

    /**
     * Molde "[Spoilers] Anime - Episode 11 Discussion" <-> pt, com o
     * número também por extenso nos dois sentidos ("Episode Eleven
     * Discussion" -> "Discussão do episódio 11", nunca "Episode Eleven
     * discussão"). Só o molde muda; frase em volta continua frase e é
     * tratada por episodeTitleFullyInLanguage/MT/rótulo.
     */
    internal fun normalizeEpisodeThreadTitle(title: String, language: String): String {
        val enNumWords = mapOf(
            "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5,
            "six" to 6, "seven" to 7, "eight" to 8, "nine" to 9, "ten" to 10,
            "eleven" to 11, "twelve" to 12, "thirteen" to 13, "fourteen" to 14,
            "fifteen" to 15, "sixteen" to 16, "seventeen" to 17,
            "eighteen" to 18, "nineteen" to 19, "twenty" to 20,
            "first" to 1, "second" to 2, "third" to 3, "fourth" to 4,
            "fifth" to 5, "sixth" to 6, "seventh" to 7, "eighth" to 8,
            "ninth" to 9, "tenth" to 10, "eleventh" to 11, "twelfth" to 12,
            "thirteenth" to 13, "fourteenth" to 14, "fifteenth" to 15,
            "sixteenth" to 16, "seventeenth" to 17, "eighteenth" to 18,
            "nineteenth" to 19, "twentieth" to 20,
        )
        val ptNumWords = mapOf(
            "um" to 1, "dois" to 2, "tres" to 3, "quatro" to 4, "cinco" to 5,
            "seis" to 6, "sete" to 7, "oito" to 8, "nove" to 9, "dez" to 10,
            "onze" to 11, "doze" to 12, "treze" to 13, "quatorze" to 14,
            "catorze" to 14, "quinze" to 15, "dezesseis" to 16,
            "dezessete" to 17, "dezoito" to 18, "dezenove" to 19, "vinte" to 20,
            "primeiro" to 1, "segundo" to 2, "terceiro" to 3, "quarto" to 4,
            "quinto" to 5, "sexto" to 6, "setimo" to 7, "oitavo" to 8,
            "nono" to 9, "decimo" to 10, "vigesimo" to 20,
        )
        fun alt(words: Map<String, Int>): String =
            words.keys.sortedByDescending { it.length }.joinToString("|")
        var out = title
        if (language == "en") {
            val ptAlt = alt(ptNumWords) + "|sétimo|décimo|vigésimo|três"
            out = Regex("(?i)discuss[aã]o do epis[oó]dio\\s*(\\d+)")
                .replace(out) { "Episode ${it.groupValues[1]} Discussion" }
            out = Regex("(?i)epis[oó]dio\\s*(\\d+)\\s*-?\\s*discuss[aã]o")
                .replace(out) { "Episode ${it.groupValues[1]} Discussion" }
            out = Regex("(?i)discuss[aã]o do epis[oó]dio\\s+($ptAlt)\\b")
                .replace(out) {
                    "Episode ${ptNumWords[normalize(it.groupValues[1])]} Discussion"
                }
            out = Regex("(?i)epis[oó]dio\\s+($ptAlt)\\s*-?\\s*discuss[aã]o")
                .replace(out) {
                    "Episode ${ptNumWords[normalize(it.groupValues[1])]} Discussion"
                }
            out = Regex("(?i)\\bepis[oó]dio\\s+($ptAlt)\\b")
                .replace(out) { "episode ${ptNumWords[normalize(it.groupValues[1])]}" }
            return out
        }
        val enAlt = alt(enNumWords)
        out = Regex("(?i)episode\\s+($enAlt)\\s*-?\\s*discussion")
            .replace(out) {
                "Discussão do episódio ${enNumWords[normalize(it.groupValues[1])]}"
            }
        out = Regex("(?i)discussion\\s*(?:of|for)?\\s*episode\\s+($enAlt)\\b")
            .replace(out) {
                "Discussão do episódio ${enNumWords[normalize(it.groupValues[1])]}"
            }
        out = Regex("(?i)episode\\s*(\\d+)\\s*-?\\s*discussion")
            .replace(out) { "Discussão do episódio ${it.groupValues[1]}" }
        out = Regex("(?i)discussion\\s*(?:of|for)?\\s*episode\\s*(\\d+)")
            .replace(out) { "Discussão do episódio ${it.groupValues[1]}" }
        out = Regex("(?i)\\bepisode\\s+($enAlt)\\b")
            .replace(out) { "episódio ${enNumWords[normalize(it.groupValues[1])]}" }
        out = Regex("(?i)\\bepisode\\s*(\\d+)\\b")
            .replace(out) { "episódio ${it.groupValues[1]}" }
        out = Regex("(?i)\\bdiscussion\\b").replace(out, "discussão")
        out = Regex("(?i)\\bspoilers?\\b").replace(out) {
            if (it.value.first().isUpperCase()) "Spoiler" else "spoiler"
        }
        // seq44: prefixo repetido ([Spoiler] [Spoiler] ...)
        // colapsa num so, em qualquer caixa/plural.
        out = Regex("(?i)(\\[spoilers?\\]\\s*)+")
            .replace(out) { "[Spoiler] " }
            .trim()
        return out
    }


    /**
     * Aba interna (frente 5/10): detalhe por id pelo mesmo
     * cachedAniList do chat — cache, cooldown app-wide e esperas
     * de 429 identicos; abrir a tela na pausa nao dispara HTTP novo.
     */
    override suspend fun comunidadeTopico(
        threadId: Int,
        language: String,
    ): AiResult<AiCommunityThreadDetail> {
        if (threadId <= 0) return AiResult.Empty(
            "Esse tópico não tem um endereço válido no AniList.",
        )
        return cachedAniList("community-thread-detail:$threadId:$language") {
            guard {
                when (val r = deps.aniListIntegrationService
                    .communityThread(threadId)) {
                    is AniListResult.Failure ->
                        AiResult.Failure(aniListErrorMessage(r.error))
                    is AniListResult.Success -> {
                        val detail = r.value ?: return@guard AiResult.Empty(
                            "Não achei esse tópico no AniList — ele pode " +
                                "ter sido removido. Não vou inventar o texto.",
                        )
                        val (title, titleOk) =
                            translateCommunityTitleFlagged(
                                detail.title, language, 160,
                            )
                        val (body, bodyOk) =
                            if (detail.body.isBlank()) {
                                "" to true
                            } else {
                                translateCommunityTitleFlagged(
                                    detail.body, language, 1200,
                                )
                            }
                        val commentsResult =
                            comunidadeComentariosTopico(threadId, language)
                        AiResult.Ok(
                            AiCommunityThreadDetail(
                                id = detail.id,
                                title = title,
                                body = body,
                                replyCount = detail.replyCount,
                                userName = detail.userName,
                                comments = (commentsResult
                                    as? AiResult.Ok)?.value.orEmpty(),
                                commentsUnavailable =
                                    commentsResult !is AiResult.Ok,
                                translated = titleOk && bodyOk,
                                titleTranslated = titleOk,
                                bodyTranslated = bodyOk,
                            ),
                        )
                    }
                }
            }
        }
    }

    override suspend fun comunidadeComentariosTopico(
        threadId: Int,
        language: String,
    ): AiResult<List<AiCommunityComment>> {
        if (threadId <= 0) return AiResult.Empty(
            "Esse tópico não tem um endereço válido no AniList.",
        )
        // Mesma chave do chat: comentario ja lido nao refaz HTTP.
        return cachedAniList("community-comments:$threadId:$language") {
            guard {
                when (val r = deps.aniListIntegrationService
                    .communityThreadComments(threadId, 8)) {
                    is AniListResult.Success -> {
                        val comments = mapCommunityWithTranslationBudget(
                            values = r.value,
                            translate = { comment ->
                                translateCommunityTitleFlagged(
                                    comment.comment, language, 220,
                                )
                            },
                            fallback = { comment ->
                                val clean = cleanCommunityText(comment.comment, 220)
                                clean to communityTextInLanguage(clean, language)
                            },
                        ).mapIndexed { index, (text, translated) ->
                            AiCommunityComment(
                                text,
                                r.value[index].userName,
                                translated,
                            )
                        }
                        AiResult.Ok(comments)
                    }
                    is AniListResult.Failure ->
                        AiResult.Failure(aniListErrorMessage(r.error))
                }
            }
        }
    }

    override suspend fun comunidadeReview(
        reviewId: Int,
        language: String,
    ): AiResult<AiCommunityReviewDetail> {
        if (reviewId <= 0) return AiResult.Empty(
            "Essa review não tem um endereço válido no AniList.",
        )
        return cachedAniList("community-review-detail:$reviewId:$language") {
            guard {
                when (val r = deps.aniListIntegrationService
                    .communityReview(reviewId)) {
                    is AniListResult.Failure ->
                        AiResult.Failure(aniListErrorMessage(r.error))
                    is AniListResult.Success -> {
                        val detail = r.value ?: return@guard AiResult.Empty(
                            "Não achei essa review no AniList — ela pode " +
                                "ter sido removida. Não vou inventar o texto.",
                        )
                        val (summary, summaryOk) =
                            translateCommunityTitleFlagged(
                                detail.summary, language, 220,
                            )
                        val (body, bodyOk) =
                            if (detail.body.isBlank()) {
                                "" to true
                            } else {
                                translateCommunityTitleFlagged(
                                    detail.body, language, 1200,
                                )
                            }
                        AiResult.Ok(
                            AiCommunityReviewDetail(
                                id = detail.id,
                                summary = summary,
                                body = body,
                                score = detail.score,
                                userName = detail.userName,
                                mediaId = detail.mediaId,
                                translated = summaryOk && bodyOk,
                            summaryTranslated = summaryOk,
                            bodyTranslated = bodyOk,
                            ),
                        )
                    }
                }
            }
        }
    }

    /**
     * Cabecalho por id (titulo principal + capa + nota) reusando a
     * busca por id que ja existe pra detalhes — sem cliente novo e
     * sem re-resolver por texto (nunca cai em Especiais nao pedido).
     */
    override suspend fun comunidadeCabecalho(
        mediaId: Int,
        language: String,
    ): AiResult<AiAnimeCard> {
        if (mediaId <= 0) return AiResult.Empty(
            "Esse anime não tem um endereço válido no AniList.",
        )
        return cachedAniList("community-header:$mediaId:$language") {
            guard {
                when (val r = deps.aniListIntegrationService
                    .lookupAnimeById(mediaId)) {
                    is AniListResult.Failure ->
                        AiResult.Failure(aniListErrorMessage(r.error))
                    is AniListResult.Success -> {
                        val anime = r.value
                            ?: return@guard AiResult.Empty(
                                "Não achei esse anime no AniList agora.",
                            )
                        AiResult.Ok(aniListCard(anime, language))
                    }
                }
            }
        }
    }

    /** Comentários do tópico mais movimentado do fórum geral. */
    override suspend fun comunidadeComentariosGeral(
        language: String,
        topicIndex: Int,
    ): AiResult<AiCommunityComments> {
        val threads = when (val r = comunidadeForumGeral(language)) {
            is AiResult.Ok -> r.value
            is AiResult.Empty -> return r
            is AiResult.Failure -> return r
        }
        val indexed = threads.filter { it.id != null }
        val thread = indexed.getOrNull(topicIndex.coerceAtLeast(0))
            ?: return AiResult.Empty(
                when {
                    indexed.isEmpty() && language == "en" ->
                        "I found no busy topic in the AniList forum right now."
                    indexed.isEmpty() ->
                        "Não achei tópico movimentado no fórum do AniList agora."
                    language == "en" ->
                        "I could not find that topic among the busy ones I listed, " +
                            "so I will not summarize a different one. Ask me for " +
                            "the busiest topics again and pick from the list."
                    else ->
                        "Não achei esse tópico entre os movimentados que eu listei, " +
                            "então não vou resumir outro no lugar. Me pede os tópicos " +
                            "mais movimentados de novo e escolhe da lista."
                },
            )
        return cachedAniList("community-comments:${thread.id}:$language") {
            guard {
                when (val r = deps.aniListIntegrationService.communityThreadComments(thread.id!!, 8)) {
                    is AniListResult.Success -> {
                        val comments = mapCommunityWithTranslationBudget(
                            values = r.value,
                            translate = { comment ->
                                translateCommunityTitleFlagged(comment.comment, language, 220)
                            },
                            fallback = { comment ->
                                val clean = cleanCommunityText(comment.comment, 220)
                                clean to communityTextInLanguage(clean, language)
                            },
                        ).mapIndexed { index, (commentText, commentTranslated) ->
                            AiCommunityComment(
                                comment = commentText,
                                userName = r.value[index].userName,
                                translated = commentTranslated,
                            )
                        }
                        AiResult.Ok(
                            AiCommunityComments(
                                card = AiAnimeCard(
                                    animeId = 0,
                                    title = if (language == "en") "AniList forum" else "Fórum do AniList",
                                ),
                                threadTitle = thread.title,
                                threadTranslated = thread.translated,
                                threadId = thread.id,
                                replyCount = thread.replyCount,
                                comments = comments,
                            ),
                        )
                    }
                    is AniListResult.Failure -> AiResult.Failure(aniListErrorMessage(r.error))
                }
            }
        }
    }

    /** Card de id conhecido com capa: busca pelo id exato (nunca por
     *  titulo), com cache/cooldown do gateway. Falha de capa nunca
     *  derruba a comunidade: devolve o card pelado e quem chamou segue
     *  pelo id. Id divergente nunca vira capa de outro anime. */
    private suspend fun knownAniListCard(
        title: String,
        knownId: Int,
        language: String,
    ): AiAnimeCard {
        val bare = AiAnimeCard(animeId = 0, title = title, aniListId = knownId)
        val found = try {
            cachedAniList("anilist-card:$knownId:$language") {
                when (val r = deps.aniListIntegrationService.lookupAnimeById(knownId)) {
                    is AniListResult.Success -> {
                        val anime = r.value
                        if (anime != null && anime.id == knownId) {
                            AiResult.Ok(aniListCard(anime, language))
                        } else {
                            // Failure nao entra no cache: proxima vez tenta de novo.
                            AiResult.Failure(UNAVAILABLE)
                        }
                    }
                    is AniListResult.Failure -> AiResult.Failure(aniListErrorMessage(r.error, language))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return bare
        }
        return (found as? AiResult.Ok)?.value ?: bare
    }

    private suspend fun resolveAniListCard(
        title: String,
        knownId: Int? = null,
        language: String = "pt",
    ): AiResult<AiAnimeCard> =
        // Id guardado no contexto da conversa manda: continuação nunca
        // re-resolve por título nem cai em outro anime.
        if (knownId != null) {
            AiResult.Ok(knownAniListCard(title, knownId, language))
        } else {
        // Temporada/parte filtra os tópicos depois de localizar a obra
        // base. Buscar "Black Clover Season 2" como mídia independente
        // falha no AniList e impede a consulta ao fórum.
        val searchTitle = tituloBaseParaComunidadeAniList(title)
        // Pool maior + melhor parecido com o pedido (buscarAniList já
        // re-ranqueia): nota/review/fórum nunca saem do anime errado por
        // pegar o 1º resultado cru de um termo com typo.
        when (val found = buscarAniList(searchTitle, 4, language)) {
            is AiResult.Ok -> {
                // Limiar de semelhança: comunidade nunca sai do anime
                // errado por aceitar qualquer primeiro resultado.
                val best = ReiIaFuzzy.bestTitleMatch(
                    searchTitle, found.value.map { it.title },
                )
                if (best == null || best.second < 0.50) {
                    AiResult.Empty(
                        if (language == "en") {
                            "I searched AniList for “$title” and only found very " +
                                "different names, so I will not claim anything about another anime."
                        } else {
                            "Procurei “$title” no AniList e só achei nomes bem " +
                                "diferentes, então não vou afirmar nada de outro anime."
                        },
                    )
                } else {
                    AiResult.Ok(found.value[best.first])
                }
            }
            is AiResult.Empty -> found
            is AiResult.Failure -> found
        }
        }

    private fun com.reianix.reianix_local.data.anilist.AniListCommunityReview.toAi() =
        AiCommunityReview(
            summary = cleanCommunityText(summary, 220),
            score = score,
            userName = userName,
            id = id,
        )

    /** Texto de terceiro: limpa HTML/markdown/spoiler e corta, sem traduzir. */
    private fun cleanCommunityText(raw: String, max: Int): String {
        val text = raw
            .replace(Regex("~!.*?!~", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("~!.*", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("\\|\\|.*?\\|\\|", RegexOption.DOT_MATCHES_ALL), " ")
            .replace(Regex("\\|\\|.*", RegexOption.DOT_MATCHES_ALL), " ")
            // pAW: markup AniList — img320(url)/img800(url)/
            // youtube/webm nunca vazam crus no resumo;
            // URL solta e imgXXX pelado idem.
            .replace(
                Regex(
                    """\b(?:img|youtube|webm|video)\d*\s*\([^)]*\)""",
                    RegexOption.IGNORE_CASE,
                ),
                " ",
            )
            // pAW: imagem markdown e markup truncado sem ")"
            // (cortado pelo take do cliente) tambem nao vazam;
            // antes do img pelado, senao sobra a URL orfa.
            .replace(Regex("""!\[[^]]*]\([^)]*\)"""), " ")
            .replace(
                Regex(
                    """\b(?:img\d*|youtube|webm|video)\s*\([^)]*$""",
                    RegexOption.IGNORE_CASE,
                ),
                " ",
            )
            .replace(Regex("""\bimg\d+\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\[(.*?)]\\([^)]*\\)"), "$1")
            .replace(Regex("https?://\\S+"), " ")
            // Entidades HTML e markdown de bloco
            // (quote/titulo/lista/center/riscado).
            .replace("&quot;", "\"").replace("&#39;", "'")
            .replace("&apos;", "'").replace("&lt;", "<")
            .replace("&gt;", ">").replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("&#[0-9]+;|&#[xX][0-9a-fA-F]+;"), " ")
            .replace(Regex("&[a-zA-Z]+;"), " ")
            .replace(Regex("""(?m)^\s{0,3}(?:#{1,6}|>|[-*+]|\d+[.)])\s+"""), " ")
            .replace("~~~", " ").replace("~~", "")
            .replace("**", "").replace("__", "").replace("`", "")
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"
    }

    /**
     * Gênero que mais aparece nos favoritos, calculado só neste aparelho.
     * Serve para recomendação genérica: o que sai é só o nome do gênero.
     */
    override suspend fun generoFavoritoLocal(): String? = guard {
        val favs = when (val r = deps.personalListService.list()) {
            is com.reianix.reianix_local.data.sqlite.ReiAnixPersonalListService.Result.Success -> r.value
            else -> return@guard AiResult.Empty("")
        }
        val counts = mutableMapOf<String, Int>()
        for (fav in favs.take(40)) {
            val rec = anime(fav.animeId) ?: continue
            parseGenres(rec.genresJson).forEach { genre ->
                // Lista fechada de gêneros AniList (a mesma de genreOf no
                // cérebro): gênero fora dela — Ecchi incluso — nunca é
                // contado nem enviado ao AniList.
                val canonical = ANILIST_GENRES.firstOrNull { it.equals(genre.trim(), ignoreCase = true) }
                if (canonical != null) counts[canonical] = (counts[canonical] ?: 0) + 1
            }
        }
        val best = counts.maxByOrNull { it.value }?.key
        if (best.isNullOrBlank()) AiResult.Empty("") else AiResult.Ok(best)
    }.let { (it as? AiResult.Ok)?.value }

    private suspend fun aniListCard(
        anime: AniListAnime,
        language: String = "pt",
    ): AiAnimeCard {
        val en = language == "en"
        val inLibrary = deps.aniListIntegrationService
            .findLocalAnimeIdsByAniListId(anime.id).isNotEmpty()
        val detail = buildString {
            val parts = listOfNotNull(
                anime.episodes?.takeIf { it > 0 }?.let {
                    if (en) "$it episodes" else "$it episódios"
                },
                if (en) anime.format
                else ReiExportFixB.formatoPt(anime.format),
                when {
                    en && inLibrary -> "Already in your library"
                    en -> "Not in your library"
                    inLibrary -> "Já está na sua biblioteca"
                    else -> "Fora da sua biblioteca"
                },
            )
            append(parts.joinToString(" · "))
            cleanSynopsis(anime.description)?.let {
                // Sinopse do AniList é em inglês: em pt ela é rotulada
                // como tal; em en é só a sinopse, sem fingir tradução.
                append(
                    if (en) "\nAniList synopsis (in English): "
                    else "\nSinopse do AniList (em inglês): ",
                ).append(it)
            }
        }
        // Adulto bloqueado: cadeia inteira vazia, inclusive banner.
        val chain = if (ReiAnixAdultArtworkPolicy.blocked(anime.genres)) emptyList()
            else reiCardCoverChain(anime.coverExtraLargeUrl, anime.coverLargeUrl, anime.bannerUrl)
        return AiAnimeCard(
            animeId = 0,
            title = anime.preferredTitle.ifBlank {
                if (en) "No title on AniList" else "Sem título no AniList"
            }.take(120),
            year = anime.seasonYear,
            // Gêneros do AniList já vêm em inglês (Romance, Comedy...).
            genres = anime.genres.take(8),
            scoreLabel = anime.averageScore?.takeIf { it > 0 }?.let {
                String.format(
                    Locale(if (en) "en" else "pt", if (en) "US" else "BR"),
                    "★ %.1f", it / 10.0,
                )
            },
            detail = detail,
            coverUrl = chain.firstOrNull(),
            aniListId = anime.id,
            coverUrls = chain,
            statusLabel = if (en) {
                when (anime.status?.uppercase()) {
                    "FINISHED" -> "Finished"
                    "RELEASING" -> "Releasing"
                    "NOT_YET_RELEASED" -> "Not yet released"
                    "CANCELLED" -> "Cancelled"
                    "HIATUS" -> "On hiatus"
                    else -> anime.status
                }
            } else anime.status,
            studio = anime.studios.firstOrNull(),
            episodes = anime.episodes?.takeIf { it > 0 },
            format = anime.format,
            countryOfOrigin = anime.countryOfOrigin,
            popularity = anime.popularity,
            relatedAnimeMaxPopularity = anime.relatedAnimeMaxPopularity,
        )
    }

    /** Sinopse curta e limpa: sem HTML/markdown, sem inventar tradução. */
    private fun cleanSynopsis(raw: String?): String? {
        // pAW: mesma limpeza da comunidade (markup
        // AniList/HTML/entidades), teto da sinopse.
        val text = cleanCommunityText(raw.orEmpty(), 240)
        if (text.length < 20) return null
        return text
    }

    private fun aniListErrorMessage(error: AniListError, language: String = "pt"): String {
        val en = language == "en"
        return when (error) {
            is AniListError.Network -> if (en) {
                "I could not check AniList right now — it looks like you are offline. " +
                    "I will not make up a result; try again when your connection is back."
            } else {
                "Não consegui consultar o AniList agora — parece que você está sem internet. " +
                    "Não vou inventar resultado; tenta de novo quando a conexão voltar."
            }
            is AniListError.RateLimited -> if (en) {
                "AniList asked for a short break" +
                    (error.retryAfterSeconds?.let { " of about ${it}s" } ?: "") +
                    ". Wait a little and ask me again."
            } else {
                "O AniList pediu uma pausa" +
                    (error.retryAfterSeconds?.let { " de uns ${it}s" } ?: "") +
                    ". Espera um pouquinho e pede de novo."
            }
            is AniListError.InvalidRequest -> if (en) {
                "AniList is turned off in ReiAnix settings (Metadata and Covers → Use AniList), " +
                    "so I cannot search AniList right now."
            } else {
                "O AniList está desativado nos Ajustes do ReiAnix (Metadados e Capas → Usar AniList), " +
                    "então não consigo pesquisar no AniList agora."
            }
            else -> if (en) {
                "AniList did not answer properly right now. I will not make up a result; try again in a little while."
            } else {
                "O AniList não respondeu direito agora. Não vou inventar resultado; tenta de novo daqui a pouco."
            }
        }
    }

    /** Completa/corrige a capa de card pelado ou podre (ordinal, pilha
     *  de listas, historico antigo com http:// ou arquivo parcial) sem
     *  trocar titulo/id/detalhe. Card com degrau bom passa intacto;
     *  gone e card sem id de anime (ex.: forum) tambem. Adulto pelos
     *  generos guardados perde a arte. Nunca apaga arquivo nem limpa
     *  dados: so troca os campos de capa do DTO.
     *
     *  Paralelo por card (build 10852): um card lento nao segura a
     *  capa dos outros; ordem preservada. [permitirShikimori] so vem
     *  true do turno cuja pergunta passou no gate unico
     *  (ReiFontes.shikimoriPermitido: sem fonte exclusiva, sem
     *  Kitsu e sem Shikimori pelo nome; a ordem nao fica gravada
     *  no card); historico sem pergunta usa o padrao false e nao
     *  dispara busca nova. Card adulto bloqueado nunca ganha
     *  capa aqui, nem da fonte propria nem do Shikimori (QA B2). */
    suspend fun enrichCards(
        cards: List<AiAnimeCard>,
        language: String = "pt",
        permitirShikimori: Boolean = false,
        // Gates do resolvedor de placeholder
        // (2026-12-28): a tela deriva da
        // pergunta do turno (fonte exclusiva/
        // exclusao via ReiFontes); historico
        // sem pergunta usa o padrao ligado so
        // para placeholder, que so nasce em
        // turno sem ordem de fonte.
        permitirAniList: Boolean = true,
        permitirKitsu: Boolean = true,
    ): List<AiAnimeCard> = enrichCardsSeguro(cards) { card ->
        enrichCard(
            card, language,
            permitirShikimori,
            permitirAniList,
            permitirKitsu,
        )
    }

    private suspend fun enrichCard(
        card: AiAnimeCard,
        language: String,
        permitirShikimori: Boolean,
        permitirAniList: Boolean = true,
        permitirKitsu: Boolean = true,
    ): AiAnimeCard {
        if (card.gone) return card
        fun semCapa(c: AiAnimeCard): AiAnimeCard =
            if (c.coverPath == null && c.coverUrl == null &&
                c.coverUrls.isEmpty()
            ) c else c.copy(
                coverPath = null, coverUrl = null,
                coverUrls = emptyList(),
            )
        if (ReiAnixAdultArtworkPolicy.blocked(card.genres)) {
            return semCapa(card)
        }
        // Placeholder resolvivel ANTES do
        // atalho de capa boa (QA/Juiz item 4):
        // capa da etapa 1 sem aniListId nao
        // encerra a resolucao da identidade.
        if (card.ehPlaceholderReiResolvivel()) {
            return resolverPlaceholder(
                card, language,
                permitirAniList, permitirKitsu,
                permitirShikimori,
            )
        }
        // Grupo 3: card do modelo com titulo e
        // metadados (detail/episodios/generos)
        // mas sem id local/AniList tambem entra
        // no resolvedor por titulo, antes do
        // atalho de capa boa (capa sem id nao e
        // identidade). So id/capa/ano que faltam
        // sao fundidos; dados do modelo ficam.
        // Card com fonte propria afirmada
        // (Kitsu/AniList no detail) nao e
        // re-resolvido: segue o caminho da
        // propria fonte abaixo. Gates da
        // pergunta e regra de adulto valem
        // iguais aos do placeholder.
        if (card.ehCardReiSemIdentidade() &&
            !ReiFontes.cardPublico(card)
        ) {
            val resolvido = resolverPlaceholder(
                card, language,
                permitirAniList, permitirKitsu,
                permitirShikimori,
            )
            return reiFundirIdentidadeCard(
                card,
                resolvido,
                ReiAnixAdultArtworkPolicy
                    .blocked(resolvido.genres) ||
                    ReiAnixAdultArtworkPolicy
                        .blocked(card.genres),
            )
        }
        // Capa so do Shikimori nao encerra o
        // enrich (Grupo 3 E): identidade/
        // capa da fonte propria ainda
        // resolve; shikimori.one sozinho nao
        // e remoteOk.
        val remoteOk = (card.coverUrls + listOfNotNull(card.coverUrl))
            .mapNotNull(::validReiAnixArtworkHttpUrl)
            .any {
                !it.contains(
                    "://shikimori.one/",
                ) && !it.contains(
                    "://www.shikimori.one/",
                )
            }
        val localOk = !card.coverPath.isNullOrBlank() &&
            deps.artworkService.isDecodableCoverFile(card.coverPath)
        val localPodre = !card.coverPath.isNullOrBlank() && !localOk
        if (!localPodre && (localOk || remoteOk)) return card
        // Sem degrau bom (ou com arquivo podre na frente): busca a capa
        // fresca pela fonte do proprio card. Se a fresca tambem nao tem
        // capa, mantem a remota que havia e so tira o arquivo podre.
        val semPodre = if (localPodre) card.copy(coverPath = null) else card
        // Corrida de capas (10852): Shikimori parte junto com a fonte
        // propria, so card externo nao-local e sem fonte exclusiva no
        // turno. Escopo solto limitado pelo timeout do socket (3s) e
        // pelo cache por titulo: estourar os 900ms de espera nao
        // segura o patch nem cancela a busca, que ainda popula o
        // cache pra proxima exibicao (mesmo padrao do warmUp).
        val shikimoriAsync = if (
            permitirShikimori &&
            ReiFontes.cardExternoParaShikimori(card)
        ) {
            CoroutineScope(Dispatchers.IO).async {
                try {
                    ReiShikimoriCover
                        .capaComRating(
                            card.title, card.year,
                        )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            }
        } else {
            null
        }
        val proprio = when {
            card.animeId > 0 -> anime(card.animeId)?.let { rec ->
                val fresh = card(rec)
                // Fresh revela adulto que o card
                // guardado nao mostrava (genero
                // cortado): perde a capa que tinha,
                // nao ganha a fresca (QA B2).
                if (ReiAnixAdultArtworkPolicy
                        .blocked(fresh.genres)
                ) {
                    semCapa(card)
                } else if (fresh.coverPath != null ||
                    fresh.coverUrls.isNotEmpty()
                ) {
                    card.copy(
                        coverPath = fresh.coverPath,
                        coverUrl = fresh.coverUrl,
                        coverUrls = fresh.coverUrls,
                    )
                } else semPodre
            } ?: semPodre
            (card.aniListId ?: 0) > 0 -> {
                val fresh = knownAniListCard(card.title, card.aniListId!!, language)
                if (ReiAnixAdultArtworkPolicy
                        .blocked(fresh.genres)
                ) {
                    semCapa(card)
                } else if (fresh.coverUrls.isNotEmpty()) {
                    card.copy(
                        coverPath = if (localPodre) null else card.coverPath,
                        coverUrl = fresh.coverUrl,
                        coverUrls = fresh.coverUrls,
                    )
                } else semPodre
            }
            else -> {
                // Capa card Kitsu (juiz): card sem
                // id local/AniList (Kitsu) e sem
                // capa busca o poster pelo titulo
                // na propria fonte; achou, so os
                // campos de capa mudam.
                val ehKitsu =
                    ReiFontes.cardEhKitsu(card)
                if (!ehKitsu) {
                    semPodre
                } else {
                    // Norm + ano + ambiguidade
                    // (Grupo 3 E): titulo exato
                    // normalizado; sem ano no
                    // card e candidatos de anos
                    // diferentes, nenhum vence.
                    val candidatosKitsu =
                        buscarKitsuFallback(
                            card.title, 4, language,
                        )?.let {
                            (it as? AiResult.Ok)?.value
                        }.orEmpty().filter { cand ->
                            reiTituloCardNorm(
                                cand.title,
                            ) == reiTituloCardNorm(
                                card.title,
                            ) && (cand.coverUrls
                                .isNotEmpty() ||
                                ReiAnixAdultArtworkPolicy
                                    .blocked(
                                        cand.genres,
                                    ))
                        }
                    val fresh = when {
                        candidatosKitsu.isEmpty() ->
                            null
                        card.year != null ->
                            candidatosKitsu
                                .firstOrNull {
                                    it.year ==
                                        card.year
                                } ?: candidatosKitsu
                                .filter {
                                    it.year == null
                                }.singleOrNull()
                        candidatosKitsu
                            .mapNotNull { it.year }
                            .distinct().size > 1 ->
                            null
                        else -> candidatosKitsu.first()
                    }
                    if (fresh != null &&
                        ReiAnixAdultArtworkPolicy
                            .blocked(fresh.genres)
                    ) {
                        semCapa(card)
                    } else if (fresh != null) {
                        card.copy(
                            coverPath = null,
                            coverUrl = fresh.coverUrl,
                            coverUrls = fresh.coverUrls,
                        )
                    } else {
                        semPodre
                    }
                }
            }
        }
        // Guarda no ponto da mescla (QA B2):
        // adulto bloqueado nao ganha capa do
        // Shikimori nem mantem a que tinha.
        if (ReiAnixAdultArtworkPolicy
                .blocked(proprio.genres)
        ) {
            return semCapa(proprio)
        }
        val shikimori = shikimoriAsync?.let { busca ->
            withTimeoutOrNull(900L) { busca.await() }
        } ?: return proprio
        val atuais = (
            proprio.coverUrls +
                listOfNotNull(proprio.coverUrl)
            ).mapNotNull(::validReiAnixArtworkHttpUrl)
            .distinct()
        val shikimoriUrls = shikimori.urls
            .mapNotNull(::validReiAnixArtworkHttpUrl)
            .distinct()
        if (shikimoriUrls.isEmpty() ||
            shikimoriUrls.all { it in atuais }
        ) return proprio
        // Shikimori logo apos a primeira (fonte
        // propria manda); sem capa propria, ele
        // vira a capa do card preto. Cadeia
        // completa: original antes preview.
        val urls = (
            listOfNotNull(atuais.firstOrNull()) +
                shikimoriUrls + atuais.drop(1)
            ).distinct()
        return proprio.copy(
            coverUrl = urls.firstOrNull(),
            coverUrls = urls,
        )
    }

    /** Resolvedor do card preto: corrida
     * AniList + Kitsu + Shikimori em
     * paralelo, primeiro casamento certo
     * vence (ver [resolverPlaceholderCorrida]
     * no companion). Gate desligado nem
     * monta a perna: fonte excluida pelo
     * nome nao e consultada. */
    private suspend fun resolverPlaceholder(
        card: AiAnimeCard,
        language: String,
        permitirAniList: Boolean,
        permitirKitsu: Boolean,
        permitirShikimori: Boolean,
    ): AiAnimeCard = resolverPlaceholderCorrida(
        card,
        aniList = if (permitirAniList) {
            {
                resolverPlaceholderAniList(
                    card, language,
                )
            }
        } else {
            null
        },
        kitsu = if (permitirKitsu) {
            {
                resolverPlaceholderKitsu(
                    card, language,
                )
            }
        } else {
            null
        },
        shikimori = if (permitirShikimori) {
            {
                ReiShikimoriCover.capaComRating(
                    card.title, card.year,
                )
            }
        } else {
            null
        },
    )

    /** Perna AniList do resolvedor: busca
     * direta no servico (nao buscarAniList)
     * porque o card pronto perde os nomes
     * alternativos e o casamento Kaguya
     * (titulo ingles x card romaji) morria
     * no titulo preferido. Aqui o
     * [aliasScorePlaceholder] pontua
     * romaji/ingles/nativo com limiar
     * seguro (0,60); sinonimo sozinho nunca
     * identifica (Demon Slayer = sinonimo
     * de Onigiri nao vira identidade) e o
     * vencedor volta como card canonico
     * inteiro. Cache/cooldown iguais aos da
     * busca comum; chave inclui o ano
     * (remake/temporada nao herda o
     * casamento de outro ano). */
    private suspend fun resolverPlaceholderAniList(
        card: AiAnimeCard,
        language: String,
    ): AiAnimeCard? {
        val clean = ReiIaFuzzy
            .correctKnownTitle(
                card.title.trim().take(140),
            ).corrected
        if (clean.isBlank()) return null
        val resultado = cachedAniList(
            "placeholder:" +
                normalize(clean) + ":" +
                (card.year ?: 0) + ":" + language,
        ) {
            guard {
                when (
                    val r = deps
                        .aniListIntegrationService
                        .search(clean, 8)
                ) {
                    is AniListResult.Success -> {
                        val querPv = Regex(
                            """\b(pv|trailer|""" +
                                """teaser|promo)\b""",
                        ).containsMatchIn(
                            normalize(clean),
                        )
                        val semPv = if (querPv) {
                            r.value
                        } else {
                            r.value.filter {
                                it.format
                                    ?.uppercase() !=
                                    "MUSIC" &&
                                    !Regex(
                                        """(?i)\b(pv|""" +
                                            """trailer|""" +
                                            """teaser|""" +
                                            """promotional """ +
                                            """video)\s*$""",
                                    ).containsMatchIn(
                                        it.preferredTitle
                                            .trim(),
                                    )
                            }
                        }
                        val melhor = semPv
                            .ifEmpty { r.value }
                            .map { anime ->
                                anime to
                                    aliasScorePlaceholder(
                                    clean,
                                    listOfNotNull(
                                        anime.titleRomaji,
                                        anime
                                            .titleEnglish,
                                        anime.titleNative,
                                        anime
                                            .preferredTitle,
                                    ),
                                    anime.synonyms,
                                )
                            }
                            .filter { (anime, score) ->
                                score >= 0.60 &&
                                    (card.year == null ||
                                        anime.seasonYear ==
                                        null ||
                                        anime.seasonYear ==
                                        card.year)
                            }
                            .maxByOrNull { it.second }
                            ?.first
                        if (melhor == null) {
                            AiResult.Empty(
                                "Sem casamento " +
                                    "certo no AniList.",
                            )
                        } else {
                            AiResult.Ok(
                                aniListCard(
                                    melhor, language,
                                ),
                            )
                        }
                    }
                    is AniListResult.Failure ->
                        AiResult.Failure(
                            aniListErrorMessage(
                                r.error,
                            ),
                        )
                }
            }
        }
        return (resultado as? AiResult.Ok)?.value
    }

    /** Perna Kitsu do resolvedor: busca
     * existente sem fallback AniList (a
     * corrida ja tem a perna AniList
     * propria) e casamento por alias de
     * token, nunca o primeiro resultado no
     * escuro. */
    private suspend fun resolverPlaceholderKitsu(
        card: AiAnimeCard,
        language: String,
    ): AiAnimeCard? {
        val resultado = buscarKitsuFallback(
            card.title, 4, language,
        )
        val candidatos =
            (resultado as? AiResult.Ok)?.value
                .orEmpty()
        return escolherCandidatoPlaceholder(
            card.title, candidatos, card.year,
        )
    }

    /**
     * Card removido da biblioteca? true = removido,
     * false = existe, null = falha de leitura (preservar
     * card; indisponivel nao e removido). SQLite fora
     * da main thread.
     */
    suspend fun cardRemovido(animeId: Long): Boolean? =
        withContext(Dispatchers.IO) {
            when (deps.libraryQueryService.animeById(animeId)) {
                is ReiAnixLibraryQueryResult.Success -> false
                is ReiAnixLibraryQueryResult.NotFound -> true
                else -> null
            }
        }

    private suspend fun anime(id: Long): ReiAnixAnimeRecord? =
        when (val r = deps.libraryQueryService.animeById(id)) {
            is ReiAnixLibraryQueryResult.Success -> r.value
            else -> null
        }

    private suspend fun fuzzy(term: String, limit: Int): AiResult<List<AiAnimeCard>> {
        val needle = normalize(term)
        val scored = mutableListOf<Pair<Int, ReiAnixAnimeRecord>>()
        val todos = mutableListOf<ReiAnixAnimeRecord>()
        var offset = 0
        while (offset < 600) {
            val page = when (val r = deps.libraryQueryService.animePage(100, offset)) {
                is ReiAnixLibraryQueryResult.Success -> r.value.items
                else -> break
            }
            if (page.isEmpty()) break
            todos += page
            offset += page.size
            if (page.size < 100) break
        }
        // Experimentos (app normal): trigramas em memoria
        // trazem candidatos por substring; fuzzy pontua todos.
        val ftsIds = if (ReiExperimentosToggle.ativo()) {
            ReiFts5Busca.idsQueCasam(
                todos.associate { rec ->
                    rec.id to listOfNotNull(
                        rec.title, rec.romaji, rec.english,
                    ).map { normalize(it) }
                },
                needle,
            )
        } else {
            emptySet()
        }
        val experimentos = ReiExperimentosToggle.ativo()
        for (rec in todos) {
            val titles = listOfNotNull(rec.title, rec.romaji, rec.english)
            var best = titles.maxOfOrNull {
                val atual = titleScore(needle, normalize(it))
                // Pacote C/B: FuzzyKot so com Experimentos
                // ligado no app normal; desligado = atual puro.
                if (experimentos) {
                    ReiFuzzyExterno.combinar(
                        atual,
                        ReiFuzzyExterno.score(
                            needle, normalize(it),
                        ),
                    )
                } else {
                    atual
                }
            } ?: 0
            if (rec.id in ftsIds) best = maxOf(best, 50)
            if (best >= 45) scored += best to rec
        }
        val cards = scored.sortedByDescending { it.first }.take(limit.coerceIn(1, 10))
            .map { card(it.second) }
        return if (cards.isEmpty()) AiResult.Empty("Não achei “$term” na sua biblioteca.")
        else AiResult.Ok(cards)
    }

    private fun card(rec: ReiAnixAnimeRecord, detail: String? = null, progress: Float? = null): AiAnimeCard {
        val genres = parseGenres(rec.genresJson)
        val blocked = ReiAnixAdultArtworkPolicy.blocked(genres)
        // coverUrl gravado = degrau "large"; banner do registro e o
        // ultimo degrau. http:// gravado cai fora e o banner assume.
        val chain = if (blocked) emptyList()
            else reiCardCoverChain(null, rec.coverUrl, rec.bannerUrl)
        return AiAnimeCard(
            animeId = rec.id,
            title = rec.title.take(120),
            year = rec.year,
            genres = genres.take(3),
            scoreLabel = rec.score?.takeIf { it > 0 }?.let {
                String.format(Locale("pt", "BR"), "★ %.1f", it / 10.0)
            },
            detail = detail,
            progressFraction = progress,
            favorite = rec.favorite == true,
            // Arquivo so e capa se decodifica (parcial legado reprova e a
            // cadeia remota assume; nada e apagado). Adulto bloqueado em
            // todos os degraus.
            coverPath = rec.coverCache?.takeIf {
                !blocked && deps.artworkService.isDecodableCoverFile(it)
            },
            coverUrl = chain.firstOrNull(),
            coverUrls = chain,
            episodes = rec.episodesCount?.takeIf { it > 0 },
        )
    }

    /**
     * Cache curto em memória das consultas AniList do Rei: repetir o mesmo
     * pedido (ou "mais" com os mesmos filtros) não bate de novo na API —
     * menos rate limit (429). Só sucesso é guardado; erro nunca fica preso.
     */
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T> cachedAniList(
        key: String,
        block: suspend () -> AiResult<T>,
    ): AiResult<T> {
        // Gate antes do cache: AniList desligado nas configurações não
        // entrega nem resposta guardada.
        if (!deps.aniListIntegrationService.isAniListEnabled()) {
            return AiResult.Failure(
                "O AniList está desligado nas configurações do ReiAnix, " +
                    "então não consigo consultar a comunidade agora.",
            )
        }
        val now = System.currentTimeMillis()
        synchronized(aniListCache) {
            val hit = aniListCache[key]
            if (hit != null && now - hit.first < ANILIST_CACHE_TTL_MS) {
                return hit.second as AiResult<T>
            }
        }
        // Print 10795 (demora >1min): cooldown nao
        // segura mais o chat. Espera no maximo 5s;
        // pausa maior vira aviso honesto com o tempo
        // real que o AniList pediu e retry, nunca
        // dormir ate 90s atras do "pensando".
        var autoWaits = 0
        var autoWaitedMs = 0L
        val waitMs = aniListCooldownUntil - System.currentTimeMillis()
        if (waitMs > 0) {
            if (waitMs > 5_000L) {
                return AiResult.Failure(
                    "O AniList pediu uma pausa de uns " + (waitMs / 1000) +
                        "s. Espera um pouquinho e pede de novo.",
                )
            }
            autoWaits++
            autoWaitedMs += waitMs + 250L
            delay(waitMs + 250L)
        }
        var result = block()
        // Pausa do AniList no meio do pedido: so
        // espera sozinho se for curta (<=5s no
        // total). Maior que isso, aviso honesto com
        // o numero real e pendencia de retry.
        while (result is AiResult.Failure && "pediu uma pausa" in result.message) {
            val seconds = Regex("uns (\\d+)s").find(result.message)
                ?.groupValues?.get(1)?.toLongOrNull()
            if (seconds != null) {
                aniListCooldownUntil =
                    System.currentTimeMillis() + seconds * 1000L
            }
            val waitMs = (seconds ?: 0L) * 1000L + 500L
            if (seconds == null || seconds !in 1..5L || autoWaits >= 2 ||
                autoWaitedMs + waitMs > 5_000L
            ) break
            autoWaits++
            autoWaitedMs += waitMs
            delay(waitMs)
            result = block()
        }
        if (result is AiResult.Ok) {
            synchronized(aniListCache) {
                if (aniListCache.size > 40) aniListCache.clear()
                aniListCache[key] = now to result
            }
        }
        return result
    }

    private suspend fun <T> guard(block: suspend () -> AiResult<T>): AiResult<T> = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        AiResult.Failure(UNAVAILABLE)
    }

    companion object {
        private const val ANILIST_CACHE_TTL_MS = 10 * 60 * 1000L
        // seq15: faixa "pouco conhecido" (usuarios com o titulo na
        // lista no AniList). Piso evita obscuro sem dado; teto corta
        // o famoso. Calibrar apos teste no aparelho.
        private const val POUCO_CONHECIDO_PISO = REI_RECOMMENDATION_POUCO_CONHECIDO_PISO
        private const val POUCO_CONHECIDO_TETO = REI_RECOMMENDATION_POUCO_CONHECIDO_TETO
        private val aniListCache =
            mutableMapOf<String, Pair<Long, AiResult<*>>>()
        @Volatile private var aniListCooldownUntil: Long = 0L

        /** Gêneros AniList aceitos para consulta externa (lista fechada). */
        val ANILIST_GENRES = setOf(
            "Romance", "Comedy", "Action", "Drama", "Fantasy", "Sci-Fi", "Horror",
            "Mystery", "Adventure", "Sports", "Music", "Psychological", "Thriller",
            "Supernatural", "Slice of Life",
        )
        const val UNAVAILABLE =
            "Não consegui consultar sua biblioteca agora. Isso não quer dizer que ela esteja vazia; tenta de novo em instantes."

        fun normalize(value: String): String = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace("\\p{M}+".toRegex(), "").replace("[^a-z0-9 ]".toRegex(), " ")
            .replace("\\s+".toRegex(), " ").trim()

        fun parseGenres(raw: String?): List<String> = runCatching {
            val array = JSONArray(raw ?: "[]")
            buildList {
                for (i in 0 until array.length()) {
                    val g = array.optString(i).trim()
                    if (g.isNotBlank()) add(g.take(40))
                }
            }
        }.getOrDefault(emptyList())

        fun formatNumber(value: Double): String =
            if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
            else String.format(Locale("pt", "BR"), "%.1f", value)

        fun fraction(progress: Double?, duration: Double?): Float? {
            val d = duration?.takeIf { it > 0 } ?: return null
            val p = progress?.takeIf { it >= 0 } ?: return null
            return (p / d).toFloat().coerceIn(0f, 1f)
        }

        fun remainingLabel(progress: Double?, duration: Double?): String? {
            val d = duration?.takeIf { it > 0 } ?: return null
            val p = progress ?: return null
            val remaining = (d - p).coerceAtLeast(0.0)
            val minutes = (remaining / 60).roundToInt()
            return if (minutes >= 1) "$minutes min" else "menos de 1 min"
        }

        fun isWatched(ep: ReiAnixEpisodeRecord): Boolean {
            if (ep.watched == true) return true
            val d = ep.duration?.takeIf { it > 0 } ?: return false
            val p = ep.progress ?: return false
            return p / d >= 0.90
        }

        // Auditoria ferramentas 2026-12-25: a biblioteca tinha
        // motor fuzzy proprio mais fraco (Levenshtein puro, teto
        // fixo 1: transposicao "nrauto" e colado "dragonball"
        // davam 0). Reusa o ReiIaFuzzy (Damerau+trigrama+token)
        // como piso aditivo, sem mudar a escala/limiar 45 de
        // quem ja entrava: max(legado, fuzzy*100).
        // FrenteA treino100 (Reinan6): sinonimo exato nao
        // vence titulo principal. "Demon Slayer" e sinonimo
        // exato de Onigiri (2016) e parte do titulo ingles
        // de Kimetsu no Yaiba; pontuando sinonimo igual ao
        // titulo, o re-ranque escolhia Onigiri como semente
        // do "parecido com Demon Slayer". Sinonimo continua
        // achavel (teto 0,84, acima do piso de re-ranque
        // 0,60), mas nunca afirma sozinho acima de um
        // casamento de titulo principal.
        /**
         * Casamento placeholder x candidato
         * apertado (QA/Juiz 2026-12-28):
         * token significativo extra no
         * candidato barra (Horimiya nao e
         * Horimiya Piece, Fate Stay Night
         * nao e Unlimited Blade Works, SAO
         * nao e Alicization, Naruto nao e
         * Shippuuden), salvo alias exato
         * conhecido (Kimetsu no Yaiba =
         * Demon Slayer, inclusive como resto
         * do titulo principal composto).
         * Kaguya ingles x romaji continua
         * casando pelos dois primeiros
         * tokens significativos com o
         * candidato nao mais curto. Ano
         * conhecido divergente barra sempre.
         */
        internal fun casamentoPlaceholder(
            buscado: String,
            tituloCandidato: String,
            anoBuscado: Int? = null,
            anoCandidato: Int? = null,
        ): Boolean {
            if (anoBuscado != null &&
                anoCandidato != null &&
                anoBuscado != anoCandidato
            ) return false
            val b = normalize(buscado)
            val c = normalize(tituloCandidato)
            if (b.isBlank() || c.isBlank()) {
                return false
            }
            if (b == c) return true
            fun canonico(t: String): String =
                normalize(
                    ReiIaFuzzy.correctKnownTitle(t)
                        .corrected,
                )
            // Alias exato conhecido dos dois
            // lados (SAO = Sword Art Online,
            // Kimetsu no Yaiba = Demon Slayer).
            if (canonico(buscado) == c ||
                canonico(tituloCandidato) == b ||
                canonico(buscado) ==
                canonico(tituloCandidato)
            ) return true
            val tokensB = b.split(" ")
            val tokensC = c.split(" ")
            // Titulo composto com alias
            // conhecido no resto: "Demon
            // Slayer Kimetsu no Yaiba" e o
            // Demon Slayer; resto que nao e
            // alias do titulo menor (Piece,
            // Alicization, Unlimited Blade
            // Works) nao entra por aqui.
            fun restoAlias(
                menor: List<String>,
                maior: List<String>,
            ): Boolean {
                if (maior.size <= menor.size ||
                    maior.subList(0, menor.size) !=
                    menor
                ) return false
                val resto = maior.drop(menor.size)
                    .joinToString(" ")
                val tituloMenor =
                    menor.joinToString(" ")
                return canonico(resto) ==
                    tituloMenor ||
                    canonico(tituloMenor) == resto
            }
            if (restoAlias(tokensB, tokensC) ||
                restoAlias(tokensC, tokensB)
            ) return true
            val marcadores = setOf(
                "season", "temporada", "part",
                "parte", "cour", "final",
                "super", "gt", "kai",
                "shippuden", "shippuuden",
                "ii", "iii", "iv",
                "2nd", "3rd", "4th", "second",
                "third", "z", "movie", "filme",
                "ova", "special", "especiais",
                "remake", "brotherhood",
            )
            fun marcador(token: String): Boolean =
                token in marcadores ||
                    token.all { it.isDigit() }
            val divergentes =
                (tokensB.toSet() - tokensC.toSet()) +
                    (tokensC.toSet() -
                        tokensB.toSet())
            if (divergentes.any(::marcador)) {
                return false
            }
            val vazios = setOf(
                "the", "and", "of", "no", "na",
                "ni", "wa", "wo", "to", "de",
                "do", "da", "e", "a", "o", "is",
                "in", "on",
            )
            fun significativos(
                tokens: List<String>,
            ): List<String> = tokens.filter {
                (it.length >= 3 ||
                    it.all { ch -> ch.isDigit() }) &&
                    it !in vazios
            }
            val sigB = significativos(tokensB)
            val sigC = significativos(tokensC)
            if (sigB.isEmpty() || sigC.isEmpty()) {
                return false
            }
            val hits = sigB.count { it in sigC }
            // Todos os buscados presentes mas
            // com token significativo extra no
            // candidato = outra obra/temporada/
            // spin-off, nao a mesma.
            if (hits == sigB.size) {
                return (sigC.toSet() -
                    sigB.toSet()).isEmpty()
            }
            // Kaguya ingles x romaji: dois
            // primeiros significativos iguais
            // no inicio, metade presente e
            // candidato nao mais curto (titulo
            // buscado mais longo que o
            // candidato e obra derivada).
            if (sigB.size >= 4 &&
                sigC.size >= sigB.size &&
                hits >= 2 &&
                hits * 2 >= sigB.size &&
                sigB.take(2) == sigC.take(2)
            ) return true
            // Typo: mesmo numero de tokens
            // significativos e score alto;
            // fuzzy nunca atravessa token
            // extra de outra obra.
            if (sigB.size == sigC.size &&
                ReiIaFuzzy.titleScore(
                    buscado, tituloCandidato,
                ) >= 0.85
            ) return true
            return false
        }

        /** Melhor candidato que casa de
         * verdade; sem casamento, null (card
         * preto honesto, nunca capa errada). */
        internal fun escolherCandidatoPlaceholder(
            buscado: String,
            candidatos: List<AiAnimeCard>,
            anoBuscado: Int? = null,
        ): AiAnimeCard? {
            val casados = candidatos.filter {
                !it.gone && casamentoPlaceholder(
                    buscado, it.title,
                    anoBuscado, it.year,
                )
            }
            // Guarda de ambiguidade (Grupo 3
            // E): mesmo titulo normalizado em
            // anos diferentes e busca sem ano
            // = nenhum, nunca o primeiro.
            if (anoBuscado == null &&
                casados.groupBy {
                    reiTituloCardNorm(it.title)
                }.values.any { grupo ->
                    grupo.mapNotNull { it.year }
                        .distinct().size > 1
                }
            ) return null
            return casados.maxByOrNull {
                ReiIaFuzzy.titleScore(
                    buscado, it.title,
                ) + if (
                    normalize(it.title) ==
                    normalize(buscado)
                ) {
                    1.0
                } else {
                    0.0
                }
            }
        }

        /**
         * Enrich isolado por card (Grupo 3):
         * supervisorScope + catch por card
         * devolvendo o card original — um card
         * ruim nao derruba o enrich dos outros
         * nem a resposta ja publicada. Mesmo
         * tamanho/ordem da entrada: o patch do
         * historico casa por indice (zip).
         * Cancelamento continua cancelamento.
         */
        internal suspend fun enrichCardsSeguro(
            cards: List<AiAnimeCard>,
            enrich: suspend (AiAnimeCard) -> AiAnimeCard,
        ): List<AiAnimeCard> = supervisorScope {
            cards.map { card ->
                async {
                    try {
                        enrich(card)
                    } catch (
                        cancelled:
                        CancellationException,
                    ) {
                        throw cancelled
                    } catch (_: Exception) {
                        card
                    }
                }
            }.awaitAll()
        }

        /**
         * Corrida do resolvedor: AniList,
         * Kitsu e Shikimori partem juntos;
         * identidade certa (AniList/Kitsu)
         * que chega vence e cancela as
         * outras. Capa Shikimori (QA/Juiz
         * 2026-12-28): rating adulto nem
         * chega aqui (capaComRating barra);
         * sem rating nao-adulto confirmado
         * no JSON, a capa so veste depois
         * que a identidade confirmar obra
         * nao-adulta — sem identidade, sem
         * capa Shikimori e placeholder fica
         * preto. Com rating confirmado, a
         * graca curta veste a capa na etapa
         * 1 e a tela roda a etapa 2 da
         * identidade (placeholder com capa
         * continua resolvivel). Identidade
         * adulta volta sem capa nenhuma.
         * Perna null = gate fechado, nem
         * chamada. Teto total e o timeout
         * de 4s da tela: identidade lenta
         * sem prova de rating e esperada
         * dentro dele, nao descartada.
         */
        internal suspend fun resolverPlaceholderCorrida(
            card: AiAnimeCard,
            aniList: (suspend () -> AiAnimeCard?)?,
            kitsu: (suspend () -> AiAnimeCard?)?,
            shikimori: (suspend () ->
                ReiShikimoriCover.CapaShikimori?)?,
            gracaShikimoriMs: Long = 700L,
        ): AiAnimeCard = supervisorScope {
            fun semCapa(
                resolvido: AiAnimeCard,
            ): AiAnimeCard = resolvido.copy(
                coverPath = null,
                coverUrl = null,
                coverUrls = emptyList(),
            )
            val identidade = listOfNotNull(
                aniList, kitsu,
            ).map { perna ->
                async {
                    try {
                        perna()
                    } catch (
                        cancelled:
                        CancellationException,
                    ) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            val capaShikimori = shikimori?.let {
                perna ->
                async {
                    try {
                        perna()
                    } catch (
                        cancelled:
                        CancellationException,
                    ) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            var capa:
                ReiShikimoriCover.CapaShikimori? =
                null
            var capaLida = false
            var gracaAteMs: Long? = null
            try {
                while (true) {
                    val pronto = identidade
                        .filter { it.isCompleted }
                        .firstNotNullOfOrNull {
                            runCatching { it.await() }
                                .getOrNull()
                        }
                    val restantes = identidade
                        .filter { !it.isCompleted }
                    if (!capaLida &&
                        capaShikimori?.isCompleted ==
                        true
                    ) {
                        capaLida = true
                        capa = runCatching {
                            capaShikimori.await()
                        }.getOrNull()
                        if (capa?.ratingNaoAdultoConfirmado ==
                            true &&
                            restantes.isNotEmpty()
                        ) {
                            gracaAteMs = System
                                .currentTimeMillis() +
                                gracaShikimoriMs
                        }
                    }
                    if (pronto != null) {
                        // Adulto resolvido: sem
                        // capa propria nem
                        // Shikimori, card preto.
                        if (ReiAnixAdultArtworkPolicy
                                .blocked(pronto.genres)
                        ) {
                            return@supervisorScope semCapa(
                                pronto,
                            )
                        }
                        val capaPronta = capa
                        return@supervisorScope if (
                            capaPronta != null &&
                            pronto.coverUrl == null &&
                            pronto.coverUrls.isEmpty()
                        ) {
                            pronto.copy(
                                coverUrl =
                                    capaPronta.url,
                                coverUrls =
                                    capaPronta.urls,
                            )
                        } else {
                            pronto
                        }
                    }
                    val shikimoriPendente =
                        capaShikimori != null &&
                            !capaShikimori
                                .isCompleted
                    if (restantes.isEmpty() &&
                        !shikimoriPendente
                    ) break
                    // Etapa 1 so com rating
                    // confirmado; sem prova,
                    // espera a identidade.
                    if (capa?.ratingNaoAdultoConfirmado ==
                        true &&
                        gracaAteMs != null &&
                        System.currentTimeMillis() >=
                        gracaAteMs!!
                    ) break
                    delay(25L)
                }
                if (capa?.ratingNaoAdultoConfirmado ==
                    true
                ) {
                    card.copy(
                        coverPath = null,
                        coverUrl = capa!!.url,
                        coverUrls = capa!!.urls,
                    )
                } else {
                    // Sem identidade e sem prova
                    // de rating: nenhuma capa
                    // (nem a de etapa anterior
                    // sem confirmacao) fica.
                    semCapa(card)
                }
            } finally {
                identidade.forEach { it.cancel() }
                capaShikimori?.cancel()
            }
        }

        /**
         * Score de identidade do placeholder
         * (QA/Juiz 2026-12-28): titulo
         * principal que casa apertado
         * ([casamentoPlaceholder]) ou alias
         * exato conhecido identifica;
         * sinonimo sozinho NUNCA identifica
         * (Demon Slayer e sinonimo exato de
         * Onigiri) — so reforca quem ja
         * casou pelo titulo principal. O
         * [aliasScore] do re-ranque de busca
         * continua como estava (sinonimo
         * achavel, teto 0,84).
         */
        internal fun aliasScorePlaceholder(
            clean: String,
            mainTitles: List<String>,
            synonyms: List<String>,
        ): Double {
            var best = 0.0
            for (main in mainTitles) {
                val score = when {
                    normalize(main) ==
                        normalize(clean) -> 1.0
                    casamentoPlaceholder(
                        clean, main,
                    ) -> maxOf(
                        ReiIaFuzzy.titleScore(
                            clean, main,
                        ),
                        0.90,
                    )
                    else -> 0.0
                }
                if (score > best) best = score
            }
            if (best > 0.0) {
                val syn = synonyms.maxOfOrNull {
                    ReiIaFuzzy.titleScore(clean, it)
                }?.coerceAtMost(0.84) ?: 0.0
                best = maxOf(best, syn)
            }
            return best
        }

        internal fun aliasScore(
            clean: String,
            mainTitles: List<String>,
            synonyms: List<String>,
        ): Double {
            val main = mainTitles.maxOfOrNull {
                ReiIaFuzzy.titleScore(clean, it)
            } ?: 0.0
            val syn = synonyms.maxOfOrNull {
                ReiIaFuzzy.titleScore(clean, it)
            }?.coerceAtMost(0.84) ?: 0.0
            return maxOf(main, syn)
        }

        internal fun titleScore(needle: String, title: String): Int {
            if (needle.isBlank() || title.isBlank()) return 0
            if (title.contains(needle)) return 100
            val needleTokens = needle.split(" ").filter { it.length >= 3 }
            if (needleTokens.isEmpty()) return 0
            val titleTokens = title.split(" ")
            var hits = 0
            for (token in needleTokens) {
                if (titleTokens.any { it == token || it.startsWith(token) || levenshtein(it, token) <= 1 }) hits++
            }
            val legado = hits * 100 / needleTokens.size
            // Piso 60: abaixo disso e "quase outro" (naruto x
            // boruto = 53) e nao vira candidato da biblioteca.
            val fuzzy = (ReiIaFuzzy.titleScore(needle, title) * 100)
                .roundToInt().takeIf { it >= 60 } ?: 0
            return maxOf(legado, fuzzy)
        }

        private fun levenshtein(a: String, b: String): Int {
            if (kotlin.math.abs(a.length - b.length) > 2) return 99
            var previous = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                val current = IntArray(b.length + 1); current[0] = i
                for (j in 1..b.length) {
                    current[j] = minOf(
                        previous[j] + 1, current[j - 1] + 1,
                        previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1,
                    )
                }
                previous = current
            }
            return previous[b.length]
        }
    }
}
