package com.reianix.reianix_local.data.reiia

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * pAO harness JVM executavel (ordem agente Rei 0, 2026-12-23):
 * executa ReiIaBrain.reply() Kotlin REAL com gateway falso
 * deterministico (sem rede, sem AniList real), corpus das frases
 * EXATAS dos prints do Reinan + estado (pendencia/historico/lote)
 * + fechar/reabrir (roundtrip ReiIaStore). Familias so:
 * crash 8+8, Travei repetido, segundo da lista titulo literal,
 * "oque voce consegue fazer?". Sem treinamento, sem frase nova.
 * Robolectric ja e testImplementation e isIncludeAndroidResources
 * ja esta ligado: Log/Context/assets/org.json reais na JVM.
 * Destino no repo: android/app/src/test/kotlin/com/reianix/
 * reianix_local/data/reiia/ReiIaBrainHarnessTest.kt
 * Placar: cada caso imprime HARNESS <familia> PASS; falha de
 * assercao = placar vermelho no CI, nunca "resolvido" no trace.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiIaBrainHarnessTest {

    /** Gateway falso: biblioteca/AniList deterministicos, registra
     * chamadas pra provar titulo/fonte/qty que o Brain pediu. */
    class FakeGateway : ReiIaGateway {
        val calls = mutableListOf<String>()
        var failAni = false
        var throwNota = false
        val local = (1..12).map {
            AiAnimeCard(it.toLong(), "Anime Local $it", 2020,
                listOf("Romance"), "8.$it")
        }
        val ani = (1..12).map {
            AiAnimeCard(0, "Anime AniList $it", 2021,
                listOf("Romance"), "8.$it", aniListId = 100 + it)
        }
        fun cardAni(title: String) =
            AiAnimeCard(0, title, aniListId = 555)
        fun review() = AiCommunityReview(
            "Review boa do harness", 90, "harness", true)
        fun stats(title: String) = AiCommunityStats(
            cardAni(title), 87, 85, 1234, 56,
            mapOf(90 to 10), mapOf("COMPLETED" to 10),
            listOf(review()))

    override suspend fun contagens(): AiResult<AiCounts> = run { calls += "contagens"; AiResult.Ok(AiCounts(12, 100, 3, 2, false)) }

    override suspend fun continuarEHistorico(limit: Int): AiResult<List<AiContinueItem>> = run { calls += "continuar"; AiResult.Ok(local.take(limit).map { AiContinueItem(it, "T1 E1") }) }

    override suspend fun buscar(term: String, limit: Int): AiResult<List<AiAnimeCard>> = run { calls += "buscar:$term"; AiResult.Ok(local.filter { it.title.contains(term, true) }.ifEmpty { local }.take(limit)) }

    override suspend fun detalhesEProgresso(animeId: Long): AiResult<AiDetails> = run { calls += "detalhes:$animeId"; val c = local.firstOrNull { it.animeId == animeId } ?: local.first(); AiResult.Ok(AiDetails(c, "Sinopse harness", "8.7", 12, 3, 9, "T1 E4", emptyList(), listOf(1))) }

    override suspend fun favoritosEColecoes(limit: Int): AiResult<AiFavorites> = run { calls += "favoritos"; AiResult.Ok(AiFavorites(local.take(limit), listOf("Harness" to 3))) }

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
    ): AiResult<List<AiAnimeCard>> = run { calls += "recomendarLocal:$limit"; AiResult.Ok(local.filter { it.animeId !in excludeLocalIds }.take(limit)) }

    override suspend fun colecionador(): AiResult<AiCollector> = run { calls += "colecionador"; AiResult.Ok(AiCollector(5, 100, 200, 3, 10, listOf("Proxima"), 20, 2)) }

    override suspend fun buscarAniList(
        term: String,
        limit: Int,
        language: String,
    ): AiResult<List<AiAnimeCard>> = run { calls += "buscarAniList:$term"; if (failAni) AiResult.Failure("harness anilist fora") else AiResult.Ok(ani.filter { it.title.contains(term, true) }.ifEmpty { listOf(AiAnimeCard(0, term, aniListId = 999)) }.take(limit)) }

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
    ): AiResult<List<AiAnimeCard>> = run { calls += "recomendarAniList:$limit"; if (failAni) AiResult.Failure("harness anilist fora") else AiResult.Ok(ani.filter { (it.aniListId ?: 0) !in excludeAniListIds }.take(limit)) }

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
    ): AiResult<List<AiAnimeCard>> = run { calls += "parecidos:$seedAniListId"; AiResult.Ok(ani.filter { (it.aniListId ?: 0) !in excludeAniListIds }.take(limit)) }

    override suspend fun comunidadeNota(
        title: String,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityStats> = run { calls += "nota:$title"; if (throwNota) throw IllegalStateException("harness nota"); AiResult.Ok(stats(title)) }

    override suspend fun comunidadeReviews(
        title: String,
        limit: Int,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityReviews> = run { calls += "reviews:$title"; AiResult.Ok(AiCommunityReviews(cardAni(title), listOf(review()))) }

    override suspend fun comunidadeForum(
        title: String,
        episode: Int?,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityThreads> = run { calls += "forum:$title"; AiResult.Ok(AiCommunityThreads(cardAni(title), listOf(AiCommunityThread(1, "Topico harness", 3, "harness", true)))) }

    override suspend fun comunidadeFeed(
        title: String?,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityFeed> = run { calls += "feed:$title"; AiResult.Ok(AiCommunityFeed(title?.let { cardAni(it) }, listOf(AiCommunityActivity("harness", "viu", "ep 1", title, "atividade", true)))) }

    override suspend fun comunidadeForumGeral(language: String): AiResult<List<AiCommunityThread>> = run { calls += "forumGeral"; AiResult.Ok(listOf(AiCommunityThread(1, "Topico harness", 3, "harness", true))) }

    override suspend fun comunidadeComentarios(
        title: String,
        episode: Int?,
        knownId: Int?,
        language: String,
        topicIndex: Int,
    ): AiResult<AiCommunityComments> = run { calls += "comentarios:$title"; AiResult.Ok(AiCommunityComments(cardAni(title), "Topico harness", listOf(AiCommunityComment("comentario harness", "harness", true)))) }

    override suspend fun comunidadeComentariosGeral(
        language: String,
        topicIndex: Int,
    ): AiResult<AiCommunityComments> = run { calls += "comentariosGeral"; AiResult.Ok(AiCommunityComments(cardAni("Geral"), "Topico harness", listOf(AiCommunityComment("comentario harness", "harness", true)))) }

    override suspend fun generoFavoritoLocal(): String? = run { calls += "generoFavorito"; "Romance" }

    }

    private fun brain(gw: FakeGateway) = ReiIaBrain(
        gw, ReiIaKnowledge(RuntimeEnvironment.getApplication()))

    private fun ask(
        gw: FakeGateway, q: String,
        session: ReiIaSession = ReiIaSession(),
    ): ReiIaReply = runBlocking {
        brain(gw).reply(q, ReiIaPersonality.AMIGAVEL,
            session, emptyList(), true)
    }

    private fun loteSession(
        gw: FakeGateway,
        context: ReiConversationContext =
            ReiConversationContext(),
        historyExtra: List<ReiIaMessage> = emptyList(),
    ) = ReiIaSession(
        context = context,
        history = historyExtra + listOf(
            ReiIaMessage("u1", true,
                "recomenda 8 da biblioteca"),
            ReiIaMessage("r1", false, "Separei estes:",
                cards = gw.local.take(8)),
        ),
    )

    private fun assertSemTravei(q: String, r: ReiIaReply) {
        assertTrue("texto vazio: $q", r.text.isNotBlank())
        assertFalse("Travei: $q -> ${r.text}",
            r.text.startsWith("Travei"))
        assertTrue("cards>${'$'}REI_MAX_CARDS: $q",
            r.cards.size <= REI_MAX_CARDS)
        assertFalse("nesta fase: $q",
            r.text.contains("nesta fase", true))
    }

    @Test
    fun `oque consegue limpo e com estado envenenado`() {
        val q = "oque você consegue fazer?"
        val limpo = ask(FakeGateway(), q)
        assertSemTravei(q, limpo)
        assertTrue(limpo.text.contains("consigo", true))
        // Print real: conversa viva, pendencia do crash + Travei
        // no historico. Capacidade nao herda estado envenenado
        // nem vira pendencia.
        val gw = FakeGateway()
        val sujo = ask(gw, q, loteSession(gw,
            ReiConversationContext(pendingRequest =
                "recomenda 8 da biblioteca e 8 do anilist"),
            listOf(ReiIaMessage("r0", false,
                ReiIaBrain.pAKCrashText(0)))))
        assertSemTravei(q, sujo)
        assertTrue(sujo.text.contains("consigo", true))
        assertFalse(sujo.context?.pendingRequest == q)
        println("HARNESS oque-consegue PASS")
    }

    @Test
    fun `correcao sem internet responde direto sem virar pendencia`() {
        val q = "naoo era isso, eu perguntei se voce consegue " +
            "responder sem internet, responde direto"
        val gw = FakeGateway()
        val r = ask(gw, q, loteSession(gw,
            ReiConversationContext(pendingRequest =
                "o segundo da lista, qual a nota dele"),
            listOf(ReiIaMessage("r0", false,
                ReiIaBrain.pAKCrashText(0)))))
        assertSemTravei(q, r)
        assertTrue(r.text, r.text.contains("consigo sim", true))
        assertFalse(r.context?.pendingRequest == q)
        println("HARNESS correcao-sem-internet PASS")
    }

    @Test
    fun `crash 8 mais 8 teto declarado resto pendente`() {
        for (q in listOf(
            "recomenda 8 da biblioteca e 8 do anilist",
            "recomenda 8 do anilist e 8 da biblioteca",
        )) {
            val gw = FakeGateway()
            val r = ask(gw, q)
            assertSemTravei(q, r)
            assertEquals("$q cards=${r.cards.map { it.title }}",
                REI_MAX_CARDS, r.cards.size)
            assertTrue("$q fontes ${gw.calls}",
                gw.calls.any { it.startsWith("recomendarLocal") } &&
                gw.calls.any { it.startsWith("recomendarAniList") })
            assertTrue("$q resto pendente ${r.context}",
                r.context?.pendingRequest?.contains("4") == true)
        }
        // Metade AniList falha: entrega a local, declara, sem Travei.
        val gw = FakeGateway().apply { failAni = true }
        val r = ask(gw,
            "recomenda 8 da biblioteca e 8 do anilist")
        assertSemTravei("8+8 metade falha", r)
        assertTrue(r.cards.isNotEmpty())
        assertTrue(r.cards.all { it.animeId > 0 })
        println("HARNESS crash-8-mais-8 PASS")
    }

    @Test
    fun `segundo da lista nota e reviews sem titulo literal`() {
        val q = "o segundo da lista, qual a nota dele e as " +
            "reviews da segunda temporada?"
        val gw = FakeGateway()
        val r = ask(gw, q, loteSession(gw))
        assertSemTravei(q, r)
        val notas = gw.calls.filter { it.startsWith("nota:") }
        val reviews = gw.calls.filter {
            it.startsWith("reviews:") }
        assertEquals("nota calls ${gw.calls}", 1, notas.size)
        assertEquals("reviews calls ${gw.calls}",
            1, reviews.size)
        assertEquals("nota:Anime Local 2", notas.single())
        assertEquals("reviews:Anime Local 2", reviews.single())
        assertFalse(gw.calls.any {
            it.contains("segundo da lista") ||
            it.contains("segunda temporada") })
        println("HARNESS segundo-da-lista PASS")
    }

    @Test
    fun `fallback nunca identico ao anterior`() {
        // Gateway lancando + ultimo texto do Rei = Travei (0):
        // a resposta seguinte nunca repete esse texto.
        val gw = FakeGateway().apply { throwNota = true }
        val anterior = ReiIaBrain.pAKCrashText(0)
        val r = ask(gw, "qual a nota de naruto",
            ReiIaSession(history = listOf(
                ReiIaMessage("r0", false, anterior))))
        assertTrue(r.text.isNotBlank())
        assertFalse("repetiu Travei identico",
            r.text.trim() == anterior.trim())
        println("HARNESS travei-nao-repete PASS")
    }

    @Test
    fun `fechar reabrir roundtrip store e ordinal do lote`() {
        val context = RuntimeEnvironment.getApplication()
        val gw = FakeGateway()
        val ctx = ReiConversationContext(
            intent = "recommend", source = "library",
            genre = "Romance", fallbackStreak = 2,
            pendingRequest =
                "recomenda 4 da biblioteca e 4 do anilist",
            communityTitle = "Anime Local 2",
            communityAniListId = 555)
        val state = ReiIaState(
            messages = listOf(
                ReiIaMessage("u1", true,
                    "recomenda 8 da biblioteca"),
                ReiIaMessage("r1", false, "Separei estes:",
                    cards = gw.local.take(8))),
            context = ctx)
        runBlocking {
            ReiIaStore(context).clearAll()
            ReiIaStore(context).save(state)
        }
        // Fechar/reabrir = instancia nova lendo o mesmo arquivo.
        val loaded = runBlocking { ReiIaStore(context).load() }
        assertEquals(2, loaded.messages.size)
        assertEquals(gw.local.take(8).map { it.title },
            loaded.messages.last().cards.map { it.title })
        assertEquals(ctx.pendingRequest,
            loaded.context.pendingRequest)
        assertEquals(2, loaded.context.fallbackStreak)
        assertEquals("Anime Local 2",
            loaded.context.communityTitle)
        // Lote reaberto resolve o ordinal no card certo.
        val gw2 = FakeGateway()
        val r = ask(gw2, "o segundo da lista qual a nota dele",
            ReiIaSession(context = loaded.context,
                history = loaded.messages))
        assertSemTravei("ordinal pos-reabrir", r)
        assertTrue("calls ${gw2.calls}",
            gw2.calls.contains("nota:Anime Local 2"))
        println("HARNESS fechar-reabrir PASS")
    }

    @Test
    fun `corpus prints placar`() {
        // Frases exatas dos prints + variante minima de digitacao
        // dele (sem acento/colado). Placar impresso no CI.
        val corpus = listOf(
            "recomenda 8 da biblioteca e 8 do anilist",
            "oque você consegue fazer?",
            "oque voce consegue fazer?",
            "o segundo da lista, qual a nota dele e as " +
                "reviews da segunda temporada?",
            "naoo era isso, eu perguntei se voce consegue " +
                "responder sem internet, responde direto",
            "nota e reviews do segundo da lista",
            "o segundo da lista qual a nota dele",
        )
        var pass = 0
        for (q in corpus) {
            val gw = FakeGateway()
            val r = ask(gw, q, loteSession(gw))
            assertSemTravei(q, r)
            pass++
            println("HARNESS corpus PASS [$q] -> " +
                r.text.take(80).replace("\n", " "))
        }
        println("HARNESS PLACAR $pass/${corpus.size}")
        assertEquals(corpus.size, pass)
    }
}
