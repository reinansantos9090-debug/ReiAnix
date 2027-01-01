package com.reianix.reianix_local.data.anilist

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.job
import com.reianix.reianix_local.data.contract.arrayOrNull
import com.reianix.reianix_local.data.contract.intOrNull
import com.reianix.reianix_local.data.contract.objectOrNull
import com.reianix.reianix_local.data.contract.stringOrNull
import com.reianix.reianix_local.data.artwork.validReiAnixArtworkHttpUrl
import com.reianix.reianix_local.data.artwork.resolveAniListCoverCandidates
import com.reianix.reianix_local.data.artwork.ReiAnixAniListCoverCandidate
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Native, typed AniList GraphQL client.
 *
 * This is an API adapter, not a catalog or persistence authority. Local media
 * identities and playback state are deliberately absent from remote DTOs.
 * Callers must merge successful responses into the existing LibraryStore/SQLite
 * metadata contract rather than replacing local records.
 */
class ReiAnixAniListClient(
    private val transport: AniListTransport = HttpUrlConnectionAniListTransport(),
    private val minimumRequestIntervalMs: Long = DEFAULT_MINIMUM_REQUEST_INTERVAL_MS,
) {
    init {
        require(minimumRequestIntervalMs >= 0L) { "Request interval cannot be negative." }
    }

    private val requestMutex = Mutex()
    private var lastRequestAtMs = 0L
    // Pausa pedida pelo AniList vale pro app inteiro: durante ela,
    // nenhuma parte faz HTTP novo (senao o castigo do IP estica).
    @Volatile private var cooldownUntilMs = 0L
    // Limite aprendido dos headers X-RateLimit-* da ultima resposta:
    // AniList degradado anuncia 30/min (normal 90/min). Intervalo
    // efetivo = max(configurado, 60s/limite) — nunca dispara acima
    // do teto que o proprio AniList declarou.
    @Volatile private var learnedIntervalMs = 0L

    suspend fun searchAnime(term: String, limit: Int = 10): AniListResult<List<AniListAnime>> {
        val query = term.trim()
        if (query.isEmpty()) return AniListResult.Success(emptyList())
        require(limit in 1..50) { "AniList result limit must be between 1 and 50." }
        val gql = """
            query SearchAnime(${'$'}search: String, ${'$'}page: Int, ${'$'}perPage: Int) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                media(search: ${'$'}search, type: ANIME, isAdult: false, sort: SEARCH_MATCH) {
                  $MEDIA_FIELDS
                }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject()
            .put("search", query)
            .put("page", 1)
            .put("perPage", limit)) { data ->
            val page = data.objectOrNull("Page")
                ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("Missing Page object"))
            val media = page.arrayOrNull("media")
                ?: return@execute AniListResult.Failure(
                    AniListError.InvalidResponse("Missing media array in AniList search response"),
                )
            val results = ArrayList<AniListAnime>(media.length())
            for (i in 0 until media.length()) {
                val item = media.optJSONObject(i)
                    ?: return@execute AniListResult.Failure(
                        AniListError.InvalidResponse("Invalid anime item in AniList search response"),
                    )
                if (item.optBoolean("isAdult", false)) continue
                val anime = parseAnime(item)
                    ?: return@execute AniListResult.Failure(
                        AniListError.InvalidResponse("Anime item is missing a valid AniList ID"),
                    )
                results += anime
            }
            AniListResult.Success(results)
        }
    }

    /**
     * Read-only discovery for recommendations (Rei IA): public catalogue only,
     * adult titles excluded in the query and again while parsing. Sort is a
     * closed enum and the genre travels as a GraphQL variable, never as
     * interpolated text. A null variable makes AniList ignore that argument.
     */
    suspend fun discoverAnime(
        genre: String? = null,
        sort: AniListDiscoverSort = AniListDiscoverSort.POPULARITY_DESC,
        limit: Int = 10,
        maxEpisodes: Int? = null,
        // seq15: faixa de popularidade ("pouco conhecido") como
        // variavel GraphQL, nunca texto do usuario interpolado.
        popularityLesser: Int? = null,
        popularityGreater: Int? = null,
        // seq42: mecha/isekai/escolar/demografia sao TAG do
        // AniList, nao genero — sem tag_in, "mecha" virava
        // Sci-Fi generico (Dr.STONE/My Hero). Lista fechada
        // do cerebro, variavel GraphQL, nunca texto cru.
        tags: List<String> = emptyList(),
        avoidTags: List<String> = emptyList(),
        // Print 10779: generos todos, formato excluido
        // e pagina entram na consulta (docs AniList:
        // genre_in/format_not_in/episodes_lesser), nao
        // so no pos-filtro do pool popular.
        extraGenres: List<String> = emptyList(),
        excludedFormats: List<String> = emptyList(),
        page: Int = 1,
        // Grupo 3 D: genero evitado filtra
        // na consulta (genre_not_in), nao so
        // no pos-filtro do pool.
        avoidGenres: List<String> = emptyList(),
        // Fetch related anime popularity only for explicit low-popularity searches.
        // Normal discovery keeps its existing payload and response cost.
        includeFranchisePopularity: Boolean = false,
        countryOfOrigin: String? = null,
    ): AniListResult<List<AniListAnime>> {
        require(limit in 1..50) { "AniList result limit must be between 1 and 50." }
        require(page in 1..20) { "AniList page out of range." }
        require(maxEpisodes == null || maxEpisodes in 1..500) { "Episode cap out of range." }
        require(popularityLesser == null || popularityLesser > 0) { "Popularity cap out of range." }
        require(popularityGreater == null || popularityGreater >= 0) { "Popularity floor out of range." }
        require(countryOfOrigin == null || countryOfOrigin.matches(Regex("[A-Z]{2}"))) {
            "Country of origin must be a two-letter ISO code."
        }
        val franchiseRelationsField = if (includeFranchisePopularity) {
            """
                relations {
                  edges {
                    relationType(version: 2)
                    node {
                      id isAdult type format popularity
                      relations {
                        edges {
                          relationType(version: 2)
                          node { id isAdult type format popularity }
                        }
                      }
                    }
                  }
                }
            """.trimIndent()
        } else ""
        val gql = """
            query DiscoverAnime(${'$'}page: Int, ${'$'}perPage: Int, ${'$'}genres: [String], ${'$'}avoidGenres: [String], ${'$'}sort: [MediaSort], ${'$'}episodesLesser: Int, ${'$'}popularityLesser: Int, ${'$'}popularityGreater: Int, ${'$'}tags: [String], ${'$'}avoidTags: [String], ${'$'}excludedFormats: [MediaFormat], ${'$'}countryOfOrigin: CountryCode) {
              Page(page: ${'$'}page, perPage: ${'$'}perPage) {
                media(type: ANIME, isAdult: false, countryOfOrigin: ${'$'}countryOfOrigin, format_not_in: ${'$'}excludedFormats,
                      status_not: NOT_YET_RELEASED,
                      genre_in: ${'$'}genres, genre_not_in: ${'$'}avoidGenres, tag_in: ${'$'}tags,
                      tag_not_in: ${'$'}avoidTags,
                      episodes_lesser: ${'$'}episodesLesser,
                      popularity_lesser: ${'$'}popularityLesser,
                      popularity_greater: ${'$'}popularityGreater, sort: ${'$'}sort) {
                  $MEDIA_FIELDS
                  $franchiseRelationsField
                }
              }
            }
        """.trimIndent()
        val variables = JSONObject()
            .put("page", page)
            .put("perPage", limit)
            .put("sort", JSONArray(listOf(sort.name)))
        countryOfOrigin?.let { variables.put("countryOfOrigin", it) }
        val allGenres = (listOfNotNull(genre?.trim()?.takeIf { it.isNotEmpty() }) +
            extraGenres.map { it.trim() }.filter { it.isNotEmpty() }).distinct()
        if (allGenres.isNotEmpty()) {
            variables.put("genres", JSONArray(allGenres))
        }
        val formats = (listOf("MUSIC") + excludedFormats.map {
            it.trim().uppercase()
        }).distinct()
        variables.put("excludedFormats", JSONArray(formats))
        maxEpisodes?.let { variables.put("episodesLesser", it + 1) }
        popularityLesser?.let { variables.put("popularityLesser", it) }
        popularityGreater?.let { variables.put("popularityGreater", it) }
        tags.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }
            ?.let { variables.put("tags", JSONArray(it)) }
        avoidTags.filter { it.isNotBlank() }.takeIf { it.isNotEmpty() }
            ?.let { variables.put("avoidTags", JSONArray(it)) }
        avoidGenres.map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct().takeIf { it.isNotEmpty() }
            ?.let {
                variables.put(
                    "avoidGenres", JSONArray(it),
                )
            }
        return execute(gql, variables) { data ->
            val media = data.objectOrNull("Page")?.arrayOrNull("media")
                ?: return@execute AniListResult.Failure(
                    AniListError.InvalidResponse("Missing media array in AniList discovery response"),
                )
            val results = ArrayList<AniListAnime>(media.length())
            for (i in 0 until media.length()) {
                val item = media.optJSONObject(i)
                    ?: return@execute AniListResult.Failure(
                        AniListError.InvalidResponse("Invalid anime item in AniList discovery response"),
                    )
                if (item.optBoolean("isAdult", false)) continue
                val anime = parseAnime(item)
                    ?: return@execute AniListResult.Failure(
                        AniListError.InvalidResponse("Anime item is missing a valid AniList ID"),
                    )
                results += anime
            }
            AniListResult.Success(results)
        }
    }

    /**
     * Read-only AniList community recommendations for one seed anime
     * (Rei IA "parecido com X"): ordered by recommendation rating, adult
     * titles filtered while parsing. Only the seed id leaves the device.
     */
    suspend fun recommendedAnime(seedId: Int, limit: Int = 20): AniListResult<List<AniListAnime>> {
        require(seedId > 0) { "AniList seed ID must be positive." }
        require(limit in 1..50) { "AniList result limit must be between 1 and 50." }
        val gql = """
            query RecommendedAnime(${'$'}id: Int, ${'$'}perPage: Int) {
              Media(id: ${'$'}id, type: ANIME, isAdult: false) {
                recommendations(sort: RATING_DESC, perPage: ${'$'}perPage) {
                  nodes { rating mediaRecommendation { $MEDIA_FIELDS } }
                }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject().put("id", seedId).put("perPage", limit)) { data ->
            val nodes = data.objectOrNull("Media")
                ?.objectOrNull("recommendations")?.arrayOrNull("nodes")
                ?: return@execute AniListResult.Success(emptyList())
            val results = ArrayList<AniListAnime>(nodes.length())
            for (i in 0 until nodes.length()) {
                val item = nodes.optJSONObject(i)?.objectOrNull("mediaRecommendation") ?: continue
                if (item.optBoolean("isAdult", false)) continue
                parseAnime(item)?.let { results += it }
            }
            AniListResult.Success(results)
        }
    }

    /**
     * Comunidade AniList, somente leitura e sem conta (pedido do Reinan
     * 2026-12-22): nota/estatísticas do anime + reviews mais votadas numa
     * consulta só. Nenhuma mutation, nenhum dado do usuário sai daqui —
     * só o id público do anime.
     */
    suspend fun communityStats(id: Int): AniListResult<AniListCommunityStats> {
        require(id > 0) { "AniList ID must be positive." }
        val gql = """
            query CommunityStats(${'$'}id: Int) {
              Media(id: ${'$'}id, type: ANIME, isAdult: false) {
                id averageScore meanScore popularity favourites
                stats {
                  scoreDistribution { score amount }
                  statusDistribution { status amount }
                }
                reviews(sort: [RATING_DESC], page: 1, perPage: 3) {
                  nodes { id summary score rating ratingAmount user { name } }
                }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject().put("id", id)) { data ->
            val media = data.objectOrNull("Media")
                ?: return@execute AniListResult.Success(
                    AniListCommunityStats(id, null, null, null, null, emptyMap(), emptyMap(), emptyList()),
                )
            val stats = media.objectOrNull("stats")
            val scoreDist = linkedMapOf<Int, Int>()
            stats?.arrayOrNull("scoreDistribution")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val score = item.intOrNull("score") ?: continue
                    val amount = item.intOrNull("amount") ?: continue
                    if (score in 0..100 && amount >= 0) scoreDist[score] = amount
                }
            }
            val statusDist = linkedMapOf<String, Int>()
            stats?.arrayOrNull("statusDistribution")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val status = item.stringOrNull("status")?.takeIf { it.isNotBlank() } ?: continue
                    val amount = item.intOrNull("amount") ?: continue
                    if (amount >= 0) statusDist[status] = amount
                }
            }
            AniListResult.Success(
                AniListCommunityStats(
                    mediaId = media.intOrNull("id")?.takeIf { it > 0 } ?: id,
                    averageScore = media.intOrNull("averageScore")?.takeIf { it in 1..100 },
                    meanScore = media.intOrNull("meanScore")?.takeIf { it in 1..100 },
                    popularity = media.intOrNull("popularity")?.takeIf { it >= 0 },
                    favourites = media.intOrNull("favourites")?.takeIf { it >= 0 },
                    scoreDistribution = scoreDist,
                    statusDistribution = statusDist,
                    topReviews = parseReviews(
                        media.objectOrNull("reviews")?.arrayOrNull("nodes"),
                    ),
                ),
            )
        }
    }

    /** Reviews públicas do anime, mais votadas primeiro. Somente leitura. */
    suspend fun communityReviews(id: Int, limit: Int = 8): AniListResult<List<AniListCommunityReview>> {
        require(id > 0) { "AniList ID must be positive." }
        require(limit in 1..20) { "AniList result limit must be between 1 and 20." }
        val gql = """
            query CommunityReviews(${'$'}mediaId: Int, ${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                reviews(mediaId: ${'$'}mediaId, sort: [RATING_DESC]) {
                  id summary score rating ratingAmount user { name }
                }
              }
            }
        """.trimIndent()
        return execute(
            gql,
            JSONObject().put("mediaId", id).put("perPage", limit),
        ) { data ->
            AniListResult.Success(
                parseReviews(data.objectOrNull("Page")?.arrayOrNull("reviews")),
            )
        }
    }

    /**
     * Discussões do fórum ligadas ao anime, mais ativas primeiro. Com
     * episódio, busca textual "Episode N" (não há campo estruturado) e o
     * filtro fino do título é feito por quem chama. Somente leitura.
     */
    suspend fun communityThreads(
        id: Int,
        episode: Int? = null,
        limit: Int = 15,
    ): AniListResult<List<AniListCommunityThread>> {
        require(id > 0) { "AniList ID must be positive." }
        require(limit in 1..25) { "AniList result limit must be between 1 and 25." }
        require(episode == null || episode in 1..5000) { "Episode out of range." }
        val gql = """
            query CommunityThreads(${'$'}mediaId: Int, ${'$'}perPage: Int, ${'$'}search: String, ${'$'}sort: [ThreadSort]) {
              Page(page: 1, perPage: ${'$'}perPage) {
                threads(mediaCategoryId: ${'$'}mediaId, search: ${'$'}search, sort: ${'$'}sort) {
                  id title replyCount viewCount likeCount user { name }
                  categories { name }
                }
              }
            }
        """.trimIndent()
        val variables = JSONObject().put("mediaId", id).put("perPage", limit)
            .put("sort", JSONArray(listOf(if (episode != null) "SEARCH_MATCH" else "REPLIED_AT_DESC")))
        episode?.let { variables.put("search", "Episode $it") }
        return execute(gql, variables) { data ->
            val arr = data.objectOrNull("Page")?.arrayOrNull("threads")
            val threads = buildList {
                if (arr != null) for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val title = item.stringOrNull("title")?.takeIf { it.isNotBlank() } ?: continue
                    val categories = item.arrayOrNull("categories")
                    add(
                        AniListCommunityThread(
                            id = item.intOrNull("id")?.takeIf { it > 0 },
                            title = title.take(200),
                            replyCount = item.intOrNull("replyCount")?.takeIf { it >= 0 },
                            viewCount = item.intOrNull("viewCount")?.takeIf { it >= 0 },
                            userName = item.objectOrNull("user")?.stringOrNull("name")
                                ?.takeIf { it.isNotBlank() },
                            categories = buildList {
                                if (categories != null) for (j in 0 until categories.length()) {
                                    categories.optJSONObject(j)?.stringOrNull("name")
                                        ?.takeIf { it.isNotBlank() }?.let(::add)
                                }
                            },
                        ),
                    )
                }
            }
            AniListResult.Success(threads)
        }
    }

    /**
     * Feed público de atividades: do anime (id) ou geral (id nulo). Só
     * atividade de lista e texto público — mensagem entre usuários fica
     * fora de propósito. Somente leitura, sem conta.
     */
    suspend fun communityActivities(
        id: Int? = null,
        limit: Int = 8,
    ): AniListResult<List<AniListCommunityActivity>> {
        require(id == null || id > 0) { "AniList ID must be positive." }
        require(limit in 1..20) { "AniList result limit must be between 1 and 20." }
        val gql = if (id != null) """
            query CommunityActivities(${'$'}mediaId: Int, ${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                activities(mediaId: ${'$'}mediaId, type: MEDIA_LIST, sort: [ID_DESC]) {
                  ... on ListActivity {
                    id status progress user { name }
                    media { title { romaji english } }
                  }
                }
              }
            }
        """.trimIndent() else """
            query CommunityFeed(${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                activities(type_in: [MEDIA_LIST, TEXT], sort: [ID_DESC]) {
                  ... on ListActivity {
                    id status progress user { name }
                    media { title { romaji english } }
                  }
                  ... on TextActivity {
                    id text(asHtml: false) user { name }
                  }
                }
              }
            }
        """.trimIndent()
        val variables = JSONObject().put("perPage", limit)
        id?.let { variables.put("mediaId", it) }
        return execute(gql, variables) { data ->
            val arr = data.objectOrNull("Page")?.arrayOrNull("activities")
            val activities = buildList {
                if (arr != null) for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val userName = item.objectOrNull("user")?.stringOrNull("name")
                        ?.takeIf { it.isNotBlank() } ?: continue
                    val mediaTitle = item.objectOrNull("media")?.objectOrNull("title")
                    add(
                        AniListCommunityActivity(
                            userName = userName.take(60),
                            status = item.stringOrNull("status")?.takeIf { it.isNotBlank() },
                            progress = item.stringOrNull("progress")?.takeIf { it.isNotBlank() },
                            mediaTitle = (mediaTitle?.stringOrNull("english")
                                ?: mediaTitle?.stringOrNull("romaji"))
                                ?.takeIf { it.isNotBlank() }?.take(120),
                            text = item.stringOrNull("text")?.takeIf { it.isNotBlank() }?.take(300),
                            id = item.intOrNull("id")?.takeIf { it > 0 },
                        ),
                    )
                }
            }
            AniListResult.Success(activities)
        }
    }


    /** Fórum geral do AniList: tópicos mais movimentados. Somente leitura. */
    suspend fun communityForumGeneral(limit: Int = 8): AniListResult<List<AniListCommunityThread>> {
        require(limit in 1..25) { "AniList result limit must be between 1 and 25." }
        val gql = """
            query CommunityForumGeneral(${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                threads(sort: [REPLY_COUNT_DESC]) {
                  id title replyCount viewCount likeCount user { name }
                  categories { name }
                }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject().put("perPage", limit)) { data ->
            AniListResult.Success(parseThreads(data.objectOrNull("Page")?.arrayOrNull("threads")))
        }
    }

    /** Comentários públicos de um tópico do fórum. Somente leitura. */
    suspend fun communityThreadComments(
        threadId: Int,
        limit: Int = 8,
    ): AniListResult<List<AniListCommunityComment>> {
        require(threadId > 0) { "Thread ID must be positive." }
        require(limit in 1..20) { "AniList result limit must be between 1 and 20." }
        val gql = """
            query CommunityThreadComments(${'$'}threadId: Int, ${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                threadComments(threadId: ${'$'}threadId) {
                  comment(asHtml: false) likeCount user { name }
                }
              }
            }
        """.trimIndent()
        return execute(
            gql,
            JSONObject().put("threadId", threadId).put("perPage", limit),
        ) { data ->
            val arr = data.objectOrNull("Page")?.arrayOrNull("threadComments")
            AniListResult.Success(buildList {
                if (arr != null) for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val comment = item.stringOrNull("comment")?.takeIf { it.isNotBlank() } ?: continue
                    add(
                        AniListCommunityComment(
                            comment = comment.take(500),
                            likeCount = item.intOrNull("likeCount")?.takeIf { it >= 0 },
                            userName = item.objectOrNull("user")?.stringOrNull("name")
                                ?.takeIf { it.isNotBlank() },
                        ),
                    )
                }
            })
        }
    }

    /**
     * Detalhe de um topico do forum por id (aba interna, frente
     * 5/10): corpo com teto no parse, somente leitura, sem conta.
     * Topico inexistente/adulto => Success(null), nunca dado inventado.
     */
    suspend fun communityThread(
        threadId: Int,
    ): AniListResult<AniListCommunityThreadDetail?> {
        require(threadId > 0) { "Thread ID must be positive." }
        val gql = """
            query CommunityThread(${'$'}id: Int) {
              Thread(id: ${'$'}id) {
                id title body replyCount viewCount
                user { name } categories { name }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject().put("id", threadId)) { data ->
            val item = data.objectOrNull("Thread")
                ?: return@execute AniListResult.Success(null)
            val title = item.stringOrNull("title")
                ?.takeIf { it.isNotBlank() }
                ?: return@execute AniListResult.Success(null)
            val categories = item.arrayOrNull("categories")
            AniListResult.Success(
                AniListCommunityThreadDetail(
                    id = item.intOrNull("id")?.takeIf { it > 0 }
                        ?: threadId,
                    title = title.take(200),
                    body = item.stringOrNull("body")
                        ?.take(6000).orEmpty(),
                    replyCount = item.intOrNull("replyCount")
                        ?.takeIf { it >= 0 },
                    viewCount = item.intOrNull("viewCount")
                        ?.takeIf { it >= 0 },
                    userName = item.objectOrNull("user")
                        ?.stringOrNull("name")
                        ?.takeIf { it.isNotBlank() },
                    categories = buildList {
                        if (categories != null) {
                            for (j in 0 until categories.length()) {
                                categories.optJSONObject(j)
                                    ?.stringOrNull("name")
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let(::add)
                            }
                        }
                    },
                ),
            )
        }
    }

    /** Detalhe de uma review por id (aba interna). Somente leitura. */
    suspend fun communityReview(
        reviewId: Int,
    ): AniListResult<AniListCommunityReviewDetail?> {
        require(reviewId > 0) { "Review ID must be positive." }
        val gql = """
            query CommunityReview(${'$'}id: Int) {
              Review(id: ${'$'}id) {
                id summary body score rating ratingAmount
                mediaId user { name }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject().put("id", reviewId)) { data ->
            val item = data.objectOrNull("Review")
                ?: return@execute AniListResult.Success(null)
            val summary = item.stringOrNull("summary")
                ?.takeIf { it.isNotBlank() }
                ?: return@execute AniListResult.Success(null)
            AniListResult.Success(
                AniListCommunityReviewDetail(
                    id = item.intOrNull("id")?.takeIf { it > 0 }
                        ?: reviewId,
                    summary = summary.take(400),
                    body = item.stringOrNull("body")
                        ?.take(6000).orEmpty(),
                    score = item.intOrNull("score")
                        ?.takeIf { it in 0..100 },
                    rating = item.intOrNull("rating"),
                    ratingAmount = item.intOrNull("ratingAmount")
                        ?.takeIf { it >= 0 },
                    userName = item.objectOrNull("user")
                        ?.stringOrNull("name")
                        ?.takeIf { it.isNotBlank() },
                    mediaId = item.intOrNull("mediaId")
                        ?.takeIf { it > 0 },
                ),
            )
        }
    }

    private fun parseThreads(arr: JSONArray?): List<AniListCommunityThread> = buildList {
        if (arr != null) for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val title = item.stringOrNull("title")?.takeIf { it.isNotBlank() } ?: continue
            val categories = item.arrayOrNull("categories")
            add(
                AniListCommunityThread(
                    id = item.intOrNull("id")?.takeIf { it > 0 },
                    title = title.take(200),
                    replyCount = item.intOrNull("replyCount")?.takeIf { it >= 0 },
                    viewCount = item.intOrNull("viewCount")?.takeIf { it >= 0 },
                    userName = item.objectOrNull("user")?.stringOrNull("name")
                        ?.takeIf { it.isNotBlank() },
                    categories = buildList {
                        if (categories != null) for (j in 0 until categories.length()) {
                            categories.optJSONObject(j)?.stringOrNull("name")
                                ?.takeIf { it.isNotBlank() }?.let(::add)
                        }
                    },
                ),
            )
        }
    }

    private fun parseReviews(arr: JSONArray?): List<AniListCommunityReview> = buildList {
        if (arr != null) for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val summary = item.stringOrNull("summary")?.takeIf { it.isNotBlank() } ?: continue
            add(
                AniListCommunityReview(
                    id = item.intOrNull("id")?.takeIf { it > 0 },
                    summary = summary.take(400),
                    score = item.intOrNull("score")?.takeIf { it in 0..100 },
                    rating = item.intOrNull("rating"),
                    ratingAmount = item.intOrNull("ratingAmount")?.takeIf { it >= 0 },
                    userName = item.objectOrNull("user")?.stringOrNull("name")
                        ?.takeIf { it.isNotBlank() },
                ),
            )
        }
    }

    /** Explicit repair only: query a bounded set of aliases in one HTTP request.
     * The ordinary search API and its rate limiting remain unchanged. */
    suspend fun searchAnimeAliases(terms: List<String>, limit: Int = 20): AniListResult<List<AniListAnime>> {
        val searches = terms.map(String::trim).filter(String::isNotBlank).distinct().take(8)
        if (searches.isEmpty()) return AniListResult.Success(emptyList())
        require(limit in 1..20)
        val variables = JSONObject()
        val declarations = searches.indices.joinToString(", ") { i -> "$" + "term" + i + ": String!" }
        val fields = searches.mapIndexed { i, term ->
            variables.put("term$i", term)
            "alias$i: Page(page: 1, perPage: $limit) { media(search: " +
                "$" + "term" + i + ", type: ANIME, isAdult: false, format_not: MUSIC, sort: SEARCH_MATCH) { $MEDIA_FIELDS $REPAIR_RELATIONS } }"
        }.joinToString("\n")
        return execute("query RepairAnime($declarations) { $fields }", variables) { data ->
            val results = linkedMapOf<Int, AniListAnime>()
            for (i in searches.indices) {
                val media = data.objectOrNull("alias$i")?.arrayOrNull("media")
                    ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("Missing alias search response"))
                for (j in 0 until media.length()) {
                    val item = media.optJSONObject(j)
                    if (item?.optBoolean("isAdult", false) == true) continue
                    val anime = item?.let(::parseAnime)
                        ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("Invalid alias search item"))
                    results.putIfAbsent(anime.id, anime)
                }
            }
            AniListResult.Success(results.values.toList())
        }
    }

    /** Bounded follow-up for a numbered edition absent from the alias results. */
    suspend fun lookupRepairRelatedAnime(ids: List<Int>): AniListResult<List<AniListAnime>> {
        val selected = ids.filter { it > 0 }.distinct().take(8)
        if (selected.isEmpty()) return AniListResult.Success(emptyList())
        val query = """
            query RepairRelatedAnime(${'$'}ids: [Int]) {
                Page(page: 1, perPage: 8) {
                    media(id_in: ${'$'}ids, type: ANIME, isAdult: false, format_not: MUSIC) {
                        $MEDIA_FIELDS $REPAIR_RELATIONS
                    }
                }
            }
        """.trimIndent()
        return execute(query, JSONObject().put("ids", JSONArray(selected))) { data ->
            val media = data.objectOrNull("Page")?.arrayOrNull("media")
                ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("Missing related anime response"))
            val results = mutableListOf<AniListAnime>()
            for (i in 0 until media.length()) {
                val item = media.optJSONObject(i)
                    ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("Invalid related anime"))
                if (item.optBoolean("isAdult", false)) continue
                val anime = parseAnime(item)
                    ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("Invalid related anime ID"))
                if (anime.id in selected) results += anime
            }
            AniListResult.Success(results.distinctBy { it.id })
        }
    }

    /** Public metadata only for completed local AniList IDs. */
    internal suspend fun getCollectorCatalogFacts(ids: List<Int>): AniListResult<Map<Int, com.reianix.reianix_local.data.collector.CollectorCatalogFact>> {
        require(ids.size in 1..50 && ids.all { it > 0 })
        val gql = """
            query CollectorFacts(${'$'}ids: [Int], ${'$'}limit: Int) {
              Page(page: 1, perPage: ${'$'}limit) {
                media(id_in: ${'$'}ids, type: ANIME, isAdult: false) {
                  id popularity status averageScore episodes
                  relations { edges { relationType(version: 2) node { id type format } } }
                }
              }
            }
        """.trimIndent()
        val requested = ids.toSet()
        return execute(gql, JSONObject().put("ids", JSONArray(ids)).put("limit", requested.size)) { data ->
            val media = data.objectOrNull("Page")?.arrayOrNull("media")
                ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("Missing collector metadata"))
            val facts = buildMap<Int, com.reianix.reianix_local.data.collector.CollectorCatalogFact> {
                for (index in 0 until media.length()) {
                    val item = media.optJSONObject(index) ?: continue
                    val id = item.intOrNull("id") ?: continue
                    if (id !in requested) continue
                    val related = item.objectOrNull("relations")?.arrayOrNull("edges")?.let { array ->
                        buildSet<Int> {
                            for (j in 0 until array.length()) {
                                val edge = array.optJSONObject(j) ?: continue
                                if (edge.stringOrNull("relationType") !in setOf("PREQUEL", "SEQUEL")) continue
                                val node = edge.objectOrNull("node") ?: continue
                                if (node.stringOrNull("type") != "ANIME" || node.stringOrNull("format") == "MUSIC") continue
                                node.intOrNull("id")?.takeIf { it > 0 && it != id }?.let { add(it) }
                            }
                        }
                    }
                    put(id, com.reianix.reianix_local.data.collector.CollectorCatalogFact(
                        popularity = item.intOrNull("popularity")?.takeIf { it > 0 },
                        status = item.stringOrNull("status"), related = related,
                        averageScore = item.intOrNull("averageScore")?.takeIf { it in 1..100 },
                        episodes = item.intOrNull("episodes")?.takeIf { it > 0 },
                    ))
                }
            }
            AniListResult.Success(facts)
        }
    }

    /** Query only public ranking counters for already identified local titles. */
    internal suspend fun getHomeRanks(ids: List<Int>): AniListResult<Map<Int, AniListHomeRank>> {
        require(ids.size in 1..50 && ids.all { it > 0 })
        val gql = """
            query HomeRanks(${'$'}ids: [Int], ${'$'}limit: Int) {
              Page(page: 1, perPage: ${'$'}limit) {
                media(id_in: ${'$'}ids, type: ANIME, isAdult: false) { id popularity trending }
              }
            }
        """.trimIndent()
        val requested = ids.toSet()
        return execute(gql, JSONObject().put("ids", JSONArray(ids)).put("limit", requested.size)) { data ->
            val media = data.objectOrNull("Page")?.arrayOrNull("media")
                ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("Missing home ranks"))
            val ranks = buildMap<Int, AniListHomeRank> {
                for (index in 0 until media.length()) {
                    val item = media.optJSONObject(index) ?: continue
                    val id = item.intOrNull("id") ?: continue
                    if (id !in requested) continue
                    put(id, AniListHomeRank(
                        popularity = item.intOrNull("popularity")?.takeIf { it >= 0 },
                        trending = item.intOrNull("trending")?.takeIf { it >= 0 },
                    ))
                }
            }
            AniListResult.Success(ranks)
        }
    }

    suspend fun getAnime(id: Int): AniListResult<AniListAnime?> {
        if (id <= 0) return AniListResult.Failure(AniListError.InvalidRequest("AniList ID must be positive"))
        val gql = """
            query AnimeById(${'$'}id: Int) {
              Media(id: ${'$'}id, type: ANIME, isAdult: false) { $MEDIA_FIELDS }
            }
        """.trimIndent()
        return execute(gql, JSONObject().put("id", id)) { data ->
            if (!data.has("Media")) {
                return@execute AniListResult.Failure(
                    AniListError.InvalidResponse("Missing Media field in AniList detail response"),
                )
            }
            if (data.isNull("Media")) return@execute AniListResult.Success(null)
            val media = data.objectOrNull("Media")
                ?: return@execute AniListResult.Failure(
                    AniListError.InvalidResponse("Invalid Media object in AniList detail response"),
                )
            if (media.optBoolean("isAdult", false)) return@execute AniListResult.Success(null)
            val anime = parseAnime(media)
                ?: return@execute AniListResult.Failure(
                    AniListError.InvalidResponse("AniList detail is missing a valid media ID"),
                )
            AniListResult.Success(anime)
        }
    }


    /** Characters are requested only when the user opens the character section. */
    suspend fun getCharacters(id: Int, limit: Int = 18): AniListResult<List<ReiAnixAnimeCharacter>> {
        if (id <= 0 || limit !in 1..25) {
            return AniListResult.Failure(AniListError.InvalidRequest("Invalid character request"))
        }
        val gql = """
            query AnimeCharacters(${'$'}id: Int, ${'$'}limit: Int) {
              Media(id: ${'$'}id, type: ANIME, isAdult: false) {
                isAdult
                characters(perPage: ${'$'}limit, sort: [ROLE, FAVOURITES_DESC]) {
                  edges { role node { id name { full } image { large medium } } }
                }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject().put("id", id).put("limit", limit)) { data ->
            val media = data.optJSONObject("Media")
                ?: return@execute AniListResult.Success(emptyList())
            if (media.optBoolean("isAdult", false)) return@execute AniListResult.Success(emptyList())
            val edges = media.optJSONObject("characters")?.optJSONArray("edges")
                ?: return@execute AniListResult.Success(emptyList())
            val result = buildList {
                for (i in 0 until edges.length()) {
                    val edge = edges.optJSONObject(i) ?: continue
                    val character = edge.optJSONObject("node") ?: continue
                    val characterId = character.optInt("id").takeIf { it > 0 } ?: continue
                    val name = character.optJSONObject("name")?.optString("full")
                        ?.takeIf { it.isNotBlank() } ?: continue
                    val role = when (edge.optString("role")) {
                        "MAIN" -> "Principal"
                        "SUPPORTING" -> "Secundário"
                        else -> "Figurante"
                    }
                    // AniList nem sempre gera a variante medium do personagem;
                    // sem o large como reserva a foto some e fica só o nome.
                    val image = character.optJSONObject("image")
                    val mediumUrl = validReiAnixArtworkHttpUrl(image?.stringOrNull("medium"))
                    val largeUrl = validReiAnixArtworkHttpUrl(image?.stringOrNull("large"))
                    add(ReiAnixAnimeCharacter(
                        characterId, name, role,
                        imageUrl = mediumUrl ?: largeUrl,
                        largeImageUrl = largeUrl?.takeIf { it != mediumUrl },
                    ))
                }
            }
            AniListResult.Success(result)
        }
    }

    /**
     * Pacote C Frente A: personagem -> anime (somente leitura).
     * Character.search no AniList; so o nome digitado sai do
     * aparelho. Adulto fora na query (isAdult nas midias e
     * filtro no parse); quem ranqueia nome/papel/popularidade
     * e ReiPacoteCSlotsParser.rankCharacterMedia.
     */
    suspend fun searchCharacterAnime(
        name: String,
        limit: Int = 5,
    ): AniListResult<List<ReiAnixCharacterAnimeHit>> {
        val query = name.trim().take(80)
        if (query.isEmpty() || limit !in 1..10) {
            return AniListResult.Failure(
                AniListError.InvalidRequest(
                    "Invalid character search request",
                ),
            )
        }
        val gql = """
            query CharacterAnime(${'$'}search: String, ${'$'}perPage: Int) {
              Page(page: 1, perPage: ${'$'}perPage) {
                characters(search: ${'$'}search, sort: FAVOURITES_DESC) {
                  id
                  name { full alternative }
                  media(perPage: 10, sort: POPULARITY_DESC, type: ANIME) {
                    edges {
                      characterRole
                      node { $MEDIA_FIELDS }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        return execute(
            gql,
            JSONObject().put("search", query).put("perPage", limit),
        ) { data ->
            val characters = data.objectOrNull("Page")
                ?.arrayOrNull("characters")
                ?: return@execute AniListResult.Failure(
                    AniListError.InvalidResponse(
                        "Missing characters array in AniList response",
                    ),
                )
            val hits = ArrayList<ReiAnixCharacterAnimeHit>()
            for (i in 0 until characters.length()) {
                val character = characters.optJSONObject(i)
                    ?: continue
                val nameObj = character.optJSONObject("name")
                val full = nameObj?.optString("full")
                    ?.takeIf { it.isNotBlank() } ?: continue
                val aliases = buildList {
                    val alt = nameObj?.optJSONArray("alternative")
                    if (alt != null) {
                        for (j in 0 until alt.length()) {
                            alt.optString(j)
                                .takeIf { it.isNotBlank() }
                                ?.let { add(it) }
                        }
                    }
                }
                val edges = character.optJSONObject("media")
                    ?.optJSONArray("edges") ?: continue
                for (j in 0 until edges.length()) {
                    val edge = edges.optJSONObject(j) ?: continue
                    val node = edge.optJSONObject("node")
                        ?: continue
                    if (node.optBoolean("isAdult", false)) continue
                    val anime = parseAnime(node) ?: continue
                    hits += ReiAnixCharacterAnimeHit(
                        characterName = full,
                        characterAliases = aliases,
                        role = edge.optString("characterRole")
                            .takeIf { it.isNotBlank() },
                        anime = anime,
                    )
                }
            }
            AniListResult.Success(hits)
        }
    }

    /** Optional cast metadata, requested only when a character preview is opened. */
    suspend fun getCharacterVoiceCast(id: Int, limit: Int = 18): AniListResult<Map<Int, ReiAnixCharacterVoiceCast>> {
        if (id <= 0 || limit !in 1..25) {
            return AniListResult.Failure(AniListError.InvalidRequest("Invalid character cast request"))
        }
        val gql = """
            query CharacterVoiceCast(${'$'}id: Int, ${'$'}limit: Int) {
              Media(id: ${'$'}id, type: ANIME, isAdult: false) {
                isAdult
                characters(perPage: ${'$'}limit, sort: [ROLE, FAVOURITES_DESC]) {
                  edges {
                    node { id image { large } }
                    voiceActorRoles(language: null) {
                      voiceActor { id name { full } image { large medium } languageV2 }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject().put("id", id).put("limit", limit)) { data ->
            val media = data.optJSONObject("Media")
                ?: return@execute AniListResult.Success(emptyMap())
            if (media.optBoolean("isAdult", false)) return@execute AniListResult.Success(emptyMap())
            val edges = media.optJSONObject("characters")?.optJSONArray("edges")
                ?: return@execute AniListResult.Success(emptyMap())
            val cast = buildMap<Int, ReiAnixCharacterVoiceCast> {
                for (i in 0 until edges.length()) {
                    val edge = edges.optJSONObject(i) ?: continue
                    val node = edge.optJSONObject("node") ?: continue
                    val characterId = node.optInt("id").takeIf { it > 0 } ?: continue
                    val roles = edge.optJSONArray("voiceActorRoles")
                    val actors = buildList<ReiAnixVoiceActor> {
                        for (j in 0 until (roles?.length() ?: 0)) {
                            val actor = roles?.optJSONObject(j)?.optJSONObject("voiceActor") ?: continue
                            val actorId = actor.optInt("id").takeIf { it > 0 } ?: continue
                            val name = actor.optJSONObject("name")?.stringOrNull("full")
                                ?.takeIf { it.isNotBlank() } ?: continue
                            val language = actor.stringOrNull("languageV2")?.trim()?.takeIf { it.isNotEmpty() }
                            val actorImage = actor.optJSONObject("image")
                            val actorMedium = validReiAnixArtworkHttpUrl(actorImage?.stringOrNull("medium"))
                            val actorLarge = validReiAnixArtworkHttpUrl(actorImage?.stringOrNull("large"))
                            add(ReiAnixVoiceActor(actorId, name, language,
                                imageUrl = actorMedium ?: actorLarge,
                                largeImageUrl = actorLarge?.takeIf { it != actorMedium }))
                        }
                    }.distinctBy { it.id }.sortedBy {
                        when (it.language?.lowercase(Locale.ROOT)) {
                            "portuguese", "brazilian portuguese", "portuguese (brazil)" -> 0
                            "japanese" -> 1
                            else -> 2
                        }
                    }
                    put(characterId, ReiAnixCharacterVoiceCast(
                        validReiAnixArtworkHttpUrl(node.optJSONObject("image")?.stringOrNull("large")), actors,
                    ))
                }
            }
            AniListResult.Success(cast)
        }
    }

    /** Bounded batch lookup of recent airings for the opt-in release notifier only. */
    suspend fun getRecentAirings(
        ids: List<Int>, fromEpoch: Int, toEpoch: Int, page: Int = 1,
    ): AniListResult<ReiAnixAiringPage> {
        if (ids.isEmpty() || ids.size > 100 || ids.any { it <= 0 } ||
            fromEpoch < 0 || toEpoch < fromEpoch || page !in 1..4
        ) return AniListResult.Failure(AniListError.InvalidRequest("Invalid airing request"))
        val gql = """
            query ReiAnixRecentAirings(${'$'}ids: [Int], ${'$'}from: Int, ${'$'}to: Int, ${'$'}page: Int) {
              Page(page: ${'$'}page, perPage: 50) {
                pageInfo { hasNextPage }
                airingSchedules(
                  mediaId_in: ${'$'}ids,
                  airingAt_greater: ${'$'}from,
                  airingAt_lesser: ${'$'}to,
                  sort: TIME_DESC
                ) {
                  id mediaId episode airingAt
                  media {
                    isAdult
                    siteUrl
                    externalLinks { site url type }
                    streamingEpisodes { site url }
                  }
                }
              }
            }
        """.trimIndent()
        return execute(gql, JSONObject()
            .put("ids", JSONArray(ids))
            .put("from", fromEpoch)
            .put("to", toEpoch)
            .put("page", page)) { data ->
            val container = data.optJSONObject("Page")
                ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("No Page"))
            val array = container.optJSONArray("airingSchedules")
                ?: return@execute AniListResult.Failure(AniListError.InvalidResponse("No airings"))
            val results = buildList {
                for (i in 0 until array.length()) {
                    val entry = array.optJSONObject(i) ?: continue
                    val mediaId = entry.optInt("mediaId")
                    val episode = entry.optInt("episode")
                    val airedAt = entry.optInt("airingAt")
                    if (mediaId !in ids || episode <= 0 || airedAt !in fromEpoch..toEpoch) continue
                    val media = entry.optJSONObject("media")
                    if (media?.optBoolean("isAdult", false) == true) continue
                    val links = buildList {
                        listOf("streamingEpisodes", "externalLinks").forEach { key ->
                            val raw = media?.optJSONArray(key)
                            if (raw != null) for (index in 0 until raw.length()) {
                                val item = raw.optJSONObject(index) ?: continue
                                val site = item.optString("site")
                                val url = item.optString("url")
                                if (site.isNotBlank() && url.isNotBlank()) {
                                    add(ReiAnixOfficialLink(site, url))
                                }
                            }
                        }
                    }.distinctBy { it.url }
                    add(ReiAnixAiringRecord(mediaId, episode, airedAt, links))
                }
            }
            AniListResult.Success(ReiAnixAiringPage(
                results,
                container.optJSONObject("pageInfo")?.optBoolean("hasNextPage") == true,
            ))
        }
    }

    private suspend fun <T> execute(
        query: String,
        variables: JSONObject,
        decode: (JSONObject) -> AniListResult<T>,
    ): AniListResult<T> {
        val response = try {
            requestMutex.withLock {
                val cooldownWait = cooldownUntilMs - System.currentTimeMillis()
                if (cooldownWait > 0L) {
                    return AniListResult.Failure(
                        AniListError.RateLimited((cooldownWait + 999L) / 1000L),
                    )
                }
                val now = System.currentTimeMillis()
                val wait = (lastRequestAtMs + maxOf(minimumRequestIntervalMs, learnedIntervalMs) - now).coerceAtLeast(0L)
                if (wait > 0L) delay(wait)
                lastRequestAtMs = System.currentTimeMillis()
                // Keep the lock through the HTTP call so concurrent callers cannot
                // start together after sharing the same rate-limit delay.
                withContext(Dispatchers.IO) {
                    transport.post(ENDPOINT, JSONObject()
                        .put("query", query)
                        .put("variables", variables))
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: IOException) {
            return AniListResult.Failure(AniListError.Network(error.message ?: "Network request failed"))
        } catch (error: Exception) {
            return AniListResult.Failure(AniListError.InvalidResponse(error.message ?: "Request failed"))
        }

        // Aprende o teto declarado (30/min degradado, 90/min normal)
        // e, se a janela esgotou, pausa ate o reset anunciado.
        response.rateLimitPerMinute?.takeIf { it > 0 }?.let { limit ->
            learnedIntervalMs = (60_000L + limit - 1) / limit
        }
        if (response.rateLimitRemaining == 0) {
            response.rateLimitResetEpochSeconds?.let { reset ->
                val until = reset * 1000L
                if (until > cooldownUntilMs) cooldownUntilMs = until
            }
        }
        if (response.statusCode == 429) {
            // 429 sem Retry-After nao e passe livre pra repetir na
            // hora: pausa padrao de 60s (janela do AniList) e o
            // numero vai pro usuario/gateway esperar sozinho.
            val pauseSeconds = response.retryAfterSeconds?.takeIf { it > 0 } ?: 60L
            cooldownUntilMs = maxOf(
                cooldownUntilMs,
                System.currentTimeMillis() + pauseSeconds * 1000L,
            )
            return AniListResult.Failure(AniListError.RateLimited(pauseSeconds))
        }
        if (response.statusCode !in 200..299) {
            return AniListResult.Failure(AniListError.Http(response.statusCode))
        }
        val root = try {
            JSONObject(response.body)
        } catch (_: JSONException) {
            return AniListResult.Failure(AniListError.InvalidResponse("Malformed JSON response"))
        }
        val errors = try {
            root.arrayOrNull("errors")
        } catch (_: Exception) {
            return AniListResult.Failure(AniListError.InvalidResponse("Malformed GraphQL errors array"))
        }
        if (errors != null && errors.length() > 0) {
            val messages = try {
                buildList<String> {
                    for (index in 0 until errors.length()) {
                        val errorObject = errors.optJSONObject(index)
                            ?: error("Malformed GraphQL error item at index=$index")
                        val message = errorObject.stringOrNull("message").orEmpty().trim()
                        if (message.isNotBlank()) add(message.take(160))
                    }
                }
            } catch (_: Exception) {
                return AniListResult.Failure(AniListError.InvalidResponse("Malformed GraphQL error payload"))
            }
            return AniListResult.Failure(AniListError.GraphQl(messages.ifEmpty { listOf("GraphQL request failed") }))
        }
        val data = try {
            root.objectOrNull("data")
        } catch (_: Exception) {
            return AniListResult.Failure(AniListError.InvalidResponse("Invalid data object"))
        } ?: return AniListResult.Failure(AniListError.InvalidResponse("Missing data object"))
        return try {
            decode(data)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            AniListResult.Failure(AniListError.InvalidResponse("Unexpected AniList response shape"))
        }
    }

    private fun parseAnime(media: JSONObject): AniListAnime? {
        val id = media.intOrNull("id")?.takeIf { it > 0 } ?: return null
        val relatedAnimeMaxPopularity = media.objectOrNull("relations")
            ?.arrayOrNull("edges")
            ?.let { edges ->
                buildList {
                    for (index in 0 until edges.length()) {
                        val edge = edges.optJSONObject(index) ?: continue
                        val relation = edge.objectOrNull("node") ?: continue
                        val relationType = edge.stringOrNull("relationType")
                            ?: continue
                        if (relation.optBoolean("isAdult", false)) continue
                        if (relationType in DISCOVERY_FRANCHISE_RELATIONS &&
                            relation.stringOrNull("type") == "ANIME"
                        ) {
                            relation.intOrNull("popularity")
                                ?.takeIf { it > 0 }
                                ?.let(::add)
                        }
                        // Film -> source manga/light novel -> anime adaptation.
                        if (relationType in DISCOVERY_INTERMEDIATE_RELATIONS &&
                            relation.stringOrNull("type") != "ANIME"
                        ) {
                            val nestedEdges = relation.objectOrNull("relations")
                                ?.arrayOrNull("edges")
                                ?: continue
                            for (nestedIndex in 0 until nestedEdges.length()) {
                                val nestedEdge = nestedEdges.optJSONObject(nestedIndex)
                                    ?: continue
                                if (nestedEdge.stringOrNull("relationType")
                                        !in DISCOVERY_FRANCHISE_RELATIONS
                                ) continue
                                val nestedAnime = nestedEdge.objectOrNull("node")
                                    ?: continue
                                if (nestedAnime.stringOrNull("type") != "ANIME" ||
                                    nestedAnime.optBoolean("isAdult", false)
                                ) continue
                                nestedAnime.intOrNull("popularity")
                                    ?.takeIf { it > 0 }
                                    ?.let(::add)
                            }
                        }
                    }
                }.maxOrNull() ?: 0
            }
        val title = media.objectOrNull("title")
        val cover = media.objectOrNull("coverImage")
        val studioObject = media.objectOrNull("studios")
        val studios = studioObject?.arrayOrNull("nodes")
        val studioNames = buildList {
            if (studios != null) for (index in 0 until studios.length()) {
                val studio = studios.optJSONObject(index)
                    ?: error("Malformed AniList studio at index=$index")
                studio.stringOrNull("name")?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }

        val synonyms = media.arrayOrNull("synonyms")
        val genresArray = media.arrayOrNull("genres")
        val aliases = buildList {
            synonyms?.stringValues("synonyms")?.forEach(::add)
            listOfNotNull(
                title?.stringOrNull("romaji"),
                title?.stringOrNull("english"),
                title?.stringOrNull("native"),
            ).mapNotNull { it.nonBlankOrNull() }.forEach(::add)
        }.distinctBy { it.lowercase(Locale.ROOT) }
        val genres = genresArray?.stringValues("genres").orEmpty()

        val episodes = media.nonNegativeIntOrNull("episodes")
        val averageScore = media.intOrNull("averageScore")?.also {
            require(it in 0..100) { "AniList averageScore must be between 0 and 100." }
        }
        val duration = media.nonNegativeIntOrNull("duration")
        val seasonYear = media.intOrNull("seasonYear")?.also {
            require(it >= 0) { "AniList seasonYear must be non-negative." }
        }?.takeIf { it > 0 }

        return AniListAnime(
            id = id,
            titleRomaji = title?.stringOrNull("romaji").nonBlankOrNull(),
            titleEnglish = title?.stringOrNull("english").nonBlankOrNull(),
            titleNative = title?.stringOrNull("native").nonBlankOrNull(),
            synonyms = aliases,
            description = media.stringOrNull("description").nonBlankOrNull(),
            format = media.stringOrNull("format").nonBlankOrNull(),
            episodes = episodes,
            status = media.stringOrNull("status").nonBlankOrNull(),
            averageScore = averageScore,
            // seq15: popularidade p/ faixa/ordem crescente.
            popularity = media.intOrNull("popularity")?.takeIf { it >= 0 },
            countryOfOrigin = media.stringOrNull("countryOfOrigin")
                ?.takeIf { it.matches(Regex("[A-Z]{2}")) },
            durationMinutes = duration,
            season = media.stringOrNull("season").nonBlankOrNull(),
            seasonYear = seasonYear,
            genres = genres,
            coverLargeUrl = validReiAnixArtworkHttpUrl(cover?.stringOrNull("large").nonBlankOrNull()),
            coverExtraLargeUrl = validReiAnixArtworkHttpUrl(cover?.stringOrNull("extraLarge").nonBlankOrNull()),
            // Mesmo critério das capas: banner cleartext/inválido não pode
            // ocupar o lugar de uma variante utilizável nos detalhes.
            bannerUrl = validReiAnixArtworkHttpUrl(media.stringOrNull("bannerImage").nonBlankOrNull()),
            studios = studioNames,
            relatedAnimeMaxPopularity = relatedAnimeMaxPopularity,
            repairRelations = media.objectOrNull("relations")?.arrayOrNull("edges")?.let { edges ->
                buildList {
                    for (i in 0 until edges.length()) {
                        val edge = edges.optJSONObject(i) ?: continue
                        val node = edge.objectOrNull("node") ?: continue
                        val relatedId = node.intOrNull("id")?.takeIf { it > 0 } ?: continue
                        val kind = edge.stringOrNull("relationType") ?: continue
                        if (kind !in setOf("PREQUEL", "SEQUEL") || node.optBoolean("isAdult", false)) continue
                        val titles = node.objectOrNull("title")
                        add(AniListRepairRelation(relatedId, kind, node.stringOrNull("format"),
                            listOfNotNull(titles?.stringOrNull("romaji"), titles?.stringOrNull("english"), titles?.stringOrNull("native"))))
                    }
                }
            },
        )
    }

    private fun JSONObject.nonNegativeIntOrNull(key: String): Int? =
        intOrNull(key)?.also { require(it >= 0) { "AniList field '$key' must be non-negative." } }

    private fun JSONArray.stringValues(field: String): List<String> =
        buildList {
            for (index in 0 until length()) {
                val value = opt(index) as? String
                    ?: error("Malformed AniList field '$field[$index]': expected text.")
                if (value.isNotBlank()) add(value)
            }
        }

    private fun String?.nonBlankOrNull(): String? =
        this?.takeIf { it.isNotBlank() && it != "null" }

    companion object {
        const val ENDPOINT = "https://graphql.anilist.co"
        const val DEFAULT_MINIMUM_REQUEST_INTERVAL_MS = 700L
        private val DISCOVERY_FRANCHISE_RELATIONS = setOf(
            "ADAPTATION", "PREQUEL", "SEQUEL", "PARENT",
            "SIDE_STORY", "SUMMARY", "ALTERNATIVE", "SPIN_OFF",
            "COMPILATION", "OTHER",
        )
        private val DISCOVERY_INTERMEDIATE_RELATIONS = setOf(
            "SOURCE",
        )
        private const val REPAIR_RELATIONS = """
            relations { edges { relationType(version: 2) node { id isAdult format title { romaji english native } } } }
        """
        private const val MEDIA_FIELDS = """
            id isAdult title { romaji english native } synonyms countryOfOrigin
            description(asHtml: false) format episodes duration status averageScore popularity season seasonYear
            genres coverImage { large extraLarge } bannerImage
            studios(isMain: true) { nodes { name } }
        """
    }
}

data class ReiAnixAnimeCharacter(
    val id: Int,
    val name: String,
    val role: String,
    val imageUrl: String?,
    /** Variante large, tentada quando a medium falha ao carregar. */
    val largeImageUrl: String? = null,
)

/** Pacote C Frente A: um anime onde o personagem aparece. */
data class ReiAnixCharacterAnimeHit(
    val characterName: String,
    val characterAliases: List<String> = emptyList(),
    /** MAIN / SUPPORTING / BACKGROUND (cru do AniList). */
    val role: String? = null,
    val anime: AniListAnime,
)

data class ReiAnixVoiceActor(
    val id: Int,
    val name: String,
    val language: String?,
    val imageUrl: String?,
    /** Variante large, tentada quando a medium falha ao carregar. */
    val largeImageUrl: String? = null,
)

data class ReiAnixCharacterVoiceCast(
    val largeImageUrl: String?,
    val actors: List<ReiAnixVoiceActor>,
)

data class ReiAnixOfficialLink(val site: String, val url: String)
data class ReiAnixAiringRecord(
    val mediaId: Int,
    val episode: Int,
    val airedAt: Int,
    val officialLinks: List<ReiAnixOfficialLink>,
)
data class ReiAnixAiringPage(
    val items: List<ReiAnixAiringRecord>,
    val hasNextPage: Boolean,
)

data class AniListRepairRelation(val id: Int, val kind: String, val format: String?, val titles: List<String>)

data class AniListAnime(
    val id: Int,
    val titleRomaji: String?,
    val titleEnglish: String?,
    val titleNative: String?,
    val synonyms: List<String>,
    val description: String?,
    val format: String?,
    val episodes: Int?,
    val status: String?,
    val averageScore: Int?,
    val durationMinutes: Int?,
    val season: String?,
    val seasonYear: Int?,
    val genres: List<String>,
    val coverLargeUrl: String?,
    val coverExtraLargeUrl: String?,
    val bannerUrl: String?,
    val studios: List<String>,
    // seq15: usuarios com o titulo na lista (AniList); null = sem dado.
    val popularity: Int? = null,
    // Null means relations were not requested; an empty list is a known result.
    val repairRelations: List<AniListRepairRelation>? = null,
    // Maximum popularity among directly related anime franchise entries.
    // Null means the lightweight discovery query did not request this data.
    val relatedAnimeMaxPopularity: Int? = null,
    val countryOfOrigin: String? = null,
) {
    /** Secure, de-duplicated variants ordered by preferred image quality. */
    internal val coverCandidates: List<ReiAnixAniListCoverCandidate>
        get() = resolveAniListCoverCandidates(coverExtraLargeUrl, coverLargeUrl)

    val preferredTitle: String
        get() = titleEnglish ?: titleRomaji ?: titleNative ?: synonyms.firstOrNull().orEmpty()
}


/** Comunidade AniList (somente leitura, sem conta): DTOs públicos. */
data class AniListCommunityReview(
    val summary: String,
    val score: Int?,
    val rating: Int?,
    val ratingAmount: Int?,
    val userName: String?,
    val id: Int? = null,
)

/** Detalhe por id pra aba interna (corpo ja com teto no parse). */
data class AniListCommunityThreadDetail(
    val id: Int,
    val title: String,
    val body: String,
    val replyCount: Int?,
    val viewCount: Int?,
    val userName: String?,
    val categories: List<String>,
)

data class AniListCommunityReviewDetail(
    val id: Int,
    val summary: String,
    val body: String,
    val score: Int?,
    val rating: Int?,
    val ratingAmount: Int?,
    val userName: String?,
    val mediaId: Int?,
)

data class AniListCommunityThread(
    val id: Int?,
    val title: String,
    val replyCount: Int?,
    val viewCount: Int?,
    val userName: String?,
    val categories: List<String>,
)

data class AniListCommunityComment(
    val comment: String,
    val likeCount: Int?,
    val userName: String?,
)

data class AniListCommunityActivity(
    val userName: String,
    val status: String?,
    val progress: String?,
    val mediaTitle: String?,
    val text: String?,
    val id: Int? = null,
)

data class AniListCommunityStats(
    val mediaId: Int,
    val averageScore: Int?,
    val meanScore: Int?,
    val popularity: Int?,
    val favourites: Int?,
    val scoreDistribution: Map<Int, Int>,
    val statusDistribution: Map<String, Int>,
    val topReviews: List<AniListCommunityReview>,
)

/** Closed sort set for discovery; user text never becomes a sort value. */
enum class AniListDiscoverSort { POPULARITY_DESC, SCORE_DESC, TRENDING_DESC }

sealed interface AniListResult<out T> {
    data class Success<T>(val value: T) : AniListResult<T>
    data class Failure(val error: AniListError) : AniListResult<Nothing>
}

sealed interface AniListError {
    data class Network(val message: String) : AniListError
    data class Http(val statusCode: Int) : AniListError
    data class RateLimited(val retryAfterSeconds: Long?) : AniListError
    data class GraphQl(val messages: List<String>) : AniListError
    data class InvalidRequest(val message: String) : AniListError
    data class InvalidResponse(val message: String) : AniListError
}

data class AniListHttpResponse(
    val statusCode: Int,
    val body: String,
    val retryAfterSeconds: Long? = null,
    val rateLimitPerMinute: Int? = null,
    val rateLimitRemaining: Int? = null,
    val rateLimitResetEpochSeconds: Long? = null,
)

fun interface AniListTransport {
    suspend fun post(endpoint: String, body: JSONObject): AniListHttpResponse
}

/** Blocking platform transport isolated on Dispatchers.IO by the client. */
class HttpUrlConnectionAniListTransport(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 12_000,
) : AniListTransport {
    init {
        require(connectTimeoutMs > 0 && readTimeoutMs > 0)
    }

    override suspend fun post(endpoint: String, body: JSONObject): AniListHttpResponse =
        withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val activeConnection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    instanceFollowRedirects = false
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    doOutput = true
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("User-Agent", "ReiAnix-Android")
                }
                connection = activeConnection
                coroutineContext.job.invokeOnCompletion { cause ->
                    if (cause is CancellationException) activeConnection.disconnect()
                }
                activeConnection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = activeConnection.responseCode
                val stream = if (code in 200..299) activeConnection.inputStream else activeConnection.errorStream
                val responseBody = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                val retryAfterHeader = activeConnection.getHeaderField("Retry-After")
                val retryAfter = retryAfterHeader?.toLongOrNull()
                    ?: retryAfterHeader?.let { header ->
                        runCatching {
                            val at = java.time.ZonedDateTime.parse(
                                header,
                                java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME,
                            ).toInstant().toEpochMilli()
                            ((at - System.currentTimeMillis()) / 1000L)
                                .coerceAtLeast(0L)
                        }.getOrNull()
                    }
                AniListHttpResponse(
                    code, responseBody, retryAfter,
                    rateLimitPerMinute = activeConnection
                        .getHeaderField("X-RateLimit-Limit")?.toIntOrNull(),
                    rateLimitRemaining = activeConnection
                        .getHeaderField("X-RateLimit-Remaining")?.toIntOrNull(),
                    rateLimitResetEpochSeconds = activeConnection
                        .getHeaderField("X-RateLimit-Reset")?.toLongOrNull(),
                )
            } finally {
                connection?.disconnect()
            }
        }
}
