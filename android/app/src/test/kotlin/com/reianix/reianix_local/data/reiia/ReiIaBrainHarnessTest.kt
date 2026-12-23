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
import org.robolectric.shadows.ShadowLog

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
        // pAW: pausa AniList por kind (familia slot).
        var pauseNota = false
        var pauseReviews = false
        // QA-AF: pausa contavel por kind, texto real.
        val pauseCommunity = mutableMapOf<String, Int>()
        fun pausar(kind: String, vezes: Int = 1) {
            pauseCommunity[kind] =
                (pauseCommunity[kind] ?: 0) + vezes
        }
        fun pausaSe(kind: String): Boolean {
            val n = pauseCommunity[kind] ?: 0
            if (n <= 0) return false
            pauseCommunity[kind] = n - 1
            calls += "pausa:$kind"
            return true
        }
        val pausaTexto = "O AniList pediu uma pausa " +
            "de uns 30s. Espera um pouquinho e pede " +
            "de novo."
        // pAW: comentario cru do print (ingles +
        // markup, flag translated errada).
        var commentText = "comentario harness"
        var commentTranslated = true
        // pAX B1: resumo/topico/feed crus com flag
        // translated errada (cache do print).
        var reviewSummary = "Review boa do harness"
        var reviewTranslated = true
        var threadTitle = "Topico harness"
        var threadTranslated = true
        var activityText = "atividade"
        var activityTranslated = true
        // pAQ: fake pools — metade curta e
        // colisao distinct configuraveis.
        var shortLocal = false
        var local = (1..12).map {
            AiAnimeCard(it.toLong(), "Obra Local $it", 2020,
                listOf("Romance"), "8.$it")
        }
        var ani = (1..12).map { // pAQ: fake ani var
            AiAnimeCard(0, "Obra Externa $it", 2021,
                listOf("Romance"), "8.$it", aniListId = 100 + it)
        }
        fun cardAni(title: String) =
            AiAnimeCard(0, title, aniListId = 555)
        fun review() = AiCommunityReview(
            reviewSummary, 90, "harness",
            reviewTranslated)
        fun stats(title: String) = AiCommunityStats(
            cardAni(title), 87, 85, 1234, 56,
            mapOf(90 to 10), mapOf("COMPLETED" to 10),
            listOf(review()))

    override suspend fun contagens(): AiResult<AiCounts> = run { calls += "contagens"; AiResult.Ok(AiCounts(12, 100, 3, 2, false)) }

    override suspend fun continuarEHistorico(limit: Int): AiResult<List<AiContinueItem>> = run { calls += "continuar"; AiResult.Ok(local.take(limit).map { AiContinueItem(it, "T1 E1") }) }

    override suspend fun buscar(term: String, limit: Int): AiResult<List<AiAnimeCard>> = run { calls += "buscar:$term"; AiResult.Ok(local.filter { it.title.contains(term, true) }.ifEmpty { local }.take(limit)) }

    override suspend fun detalhesEProgresso(animeId: Long): AiResult<AiDetails> = run { calls += "detalhes:$animeId"; val c = local.firstOrNull { it.animeId == animeId } ?: local.first(); AiResult.Ok(AiDetails(card = c, synopsis = "Sinopse harness", statusLabel = null, personalRating = "8.7", available = 12, watched = 3, remaining = 9, nextLabel = "T1 E4", missingNumbers = emptyList(), seasons = listOf(1))) } // pAR: fecha o run de detalhesEProgresso; antes a chave caia no comentario pAQ e os overrides seguintes viravam locais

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
    ): AiResult<List<AiAnimeCard>> = run { calls += "recomendarLocal:$limit"; val pool = if (shortLocal) local.take(2) else local; AiResult.Ok(pool.filter { it.animeId !in excludeLocalIds }.take(limit)) } // pAQ: fake metade curta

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
    ): AiResult<AiCommunityStats> = run { calls += "nota:$title"; if (throwNota) throw IllegalStateException("harness nota"); if (pauseNota || pausaSe("nota")) AiResult.Failure(pausaTexto) else AiResult.Ok(stats(title)) }

    override suspend fun comunidadeReviews(
        title: String,
        limit: Int,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityReviews> = run { calls += "reviews:$title"; if (pauseReviews || pausaSe("reviews")) AiResult.Failure(pausaTexto) else AiResult.Ok(AiCommunityReviews(cardAni(title), listOf(review()))) }

    override suspend fun comunidadeForum(
        title: String,
        episode: Int?,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityThreads> = run { calls += "forum:$title"; if (pausaSe("forum")) AiResult.Failure(pausaTexto) else AiResult.Ok(AiCommunityThreads(cardAni(title), listOf(AiCommunityThread(1, threadTitle, 3, "harness", threadTranslated)))) }

    override suspend fun comunidadeFeed(
        title: String?,
        knownId: Int?,
        language: String,
    ): AiResult<AiCommunityFeed> = run { calls += "feed:$title"; if (pausaSe("feed")) AiResult.Failure(pausaTexto) else AiResult.Ok(AiCommunityFeed(title?.let { cardAni(it) }, listOf(AiCommunityActivity("harness", "viu", "ep 1", title, activityText, activityTranslated)))) }

    override suspend fun comunidadeForumGeral(language: String): AiResult<List<AiCommunityThread>> = run { calls += "forumGeral"; AiResult.Ok(listOf(AiCommunityThread(1, threadTitle, 3, "harness", threadTranslated))) }

    override suspend fun comunidadeComentarios(
        title: String,
        episode: Int?,
        knownId: Int?,
        language: String,
        topicIndex: Int,
    ): AiResult<AiCommunityComments> = run { calls += "comentarios:$title"; if (pausaSe("comentarios")) AiResult.Failure(pausaTexto) else AiResult.Ok(AiCommunityComments(cardAni(title), "Topico harness", listOf(AiCommunityComment(commentText, "harness", commentTranslated)))) }

    override suspend fun comunidadeComentariosGeral(
        language: String,
        topicIndex: Int,
    ): AiResult<AiCommunityComments> = run { calls += "comentariosGeral"; AiResult.Ok(AiCommunityComments(cardAni("Geral"), "Topico harness", listOf(AiCommunityComment(commentText, "harness", commentTranslated)))) }

    override suspend fun generoFavoritoLocal(): String? = run { calls += "generoFavorito"; "Romance" }

    }

    // pAT: logs ReiIa do ultimo ask() p/ mensagem
    // do assertSemTravei (stdout invisivel no CI).
    private var ultimosLogsReiIa: List<String> =
        emptyList()

    private fun brain(gw: FakeGateway) = ReiIaBrain(
        gw, ReiIaKnowledge(RuntimeEnvironment.getApplication()))

    private fun ask(
        gw: FakeGateway, q: String,
        session: ReiIaSession = ReiIaSession(),
    ): ReiIaReply {
        // pAS: diagnostico — log da borda (tag ReiIa) nao
        // aparecia no CI; ShadowLog + streak + calls
        // imprimem a excecao capturada de cada turno.
        val logsAntes = ShadowLog
            .getLogsForTag("ReiIa").orEmpty().size
        val r = runBlocking {
            brain(gw).reply(q, ReiIaPersonality.AMIGAVEL,
                session, emptyList(), true)
        }
        val logs = ShadowLog.getLogsForTag("ReiIa")
            .orEmpty().drop(logsAntes)
        // pAT: diagnostico na mensagem — classe+msg+
        // topo da stack do throwable de cada log ReiIa
        // do turno, p/ assertSemTravei revelar a causa
        // no log do CI (println nao aparece la).
        ultimosLogsReiIa = logs.map { item ->
            val t = item.throwable
            "${item.type} ${item.msg} throwable=" +
                if (t == null) "null" else
                    t.javaClass.name + ": " +
                        (t.message ?: "") + " @ " +
                        t.stackTrace.take(6)
                            .joinToString(" <- ") { f ->
                                f.className
                                    .substringAfterLast('.') +
                                    "." + f.methodName +
                                    ":" + f.lineNumber
                            }
        }
        if (logs.isNotEmpty() ||
            r.text.startsWith("Travei")
        ) {
            println("HARNESS DIAG q=[$q] -> " +
                "[${r.text.take(120)}] streak=" +
                "${r.context?.fallbackStreak} " +
                "pendente=${r.context?.pendingRequest} " +
                "calls=${gw.calls}")
            logs.forEach {
                println("HARNESS LOG ReiIa " +
                    "${it.type} ${it.msg} " +
                    "throwable=${it.throwable}")
            }
        }
        return r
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

    // QA-AF helpers (adaptados ao contrato pAW:
    // pendencia expandida em pendingSlotRequest,
    // pendingRequest = resto misto).
    private fun loteRamparts(
        gw: FakeGateway,
    ): ReiIaSession {
        gw.local = listOf(
            AiAnimeCard(1, "Obra Local 1", 2020,
                listOf("Romance"), "8.1"),
            AiAnimeCard(2, "The Ramparts of Ice", 2021,
                listOf("Romance"), "8.2"),
            AiAnimeCard(3, "Obra Local 3", 2020,
                listOf("Romance"), "8.3"),
            AiAnimeCard(4, "Obra Local 4", 2020,
                listOf("Romance"), "8.4"),
        )
        return ReiIaSession(history = listOf(
            ReiIaMessage("u1", true,
                "recomenda 4 da biblioteca"),
            ReiIaMessage("r1", false, "Separei estes:",
                cards = gw.local),
        ))
    }

    private fun assertSemGenerico(r: ReiIaReply) {
        for (g in listOf("não entendi", "nao entendi",
            "posso ajudar", "como posso ajudar",
            "me conta um pouco mais", "nesta fase")) {
            assertFalse("generico [$g]: ${r.text}",
                r.text.contains(g, true))
        }
    }

    private fun assertNuncaBuscouFrase(gw: FakeGateway) {
        assertFalse("buscou frase: ${gw.calls}",
            gw.calls.any {
                it.contains("tenta de novo") ||
                    it == "nota:sim" ||
                    it == "reviews:sim" ||
                    it.contains("buscarAniList:sim") ||
                    it.contains("segundo da lista") ||
                    it.contains("segunda temporada")
            })
    }

    // pAQ: capacidade invariante — copy do
    // pAP nao tem "consigo": invariante e
    // sem Travei + cita biblioteca/AniList +
    // saida concreta (nota/reviews/genero).
    private fun assertCapacidade(r: ReiIaReply) {
        assertTrue("capacidade biblioteca: ${r.text}",
            r.text.contains("biblioteca", true))
        assertTrue("capacidade AniList: ${r.text}",
            r.text.contains("AniList", true))
        assertTrue("capacidade saida: ${r.text}",
            r.text.contains("nota", true) ||
            r.text.contains("reviews", true) ||
            r.text.contains("gênero", true))
    }

    private fun assertSemTravei(q: String, r: ReiIaReply) {
        assertTrue("texto vazio: $q", r.text.isNotBlank())
        assertFalse("Travei: $q -> ${r.text} " +
            "streak=${r.context?.fallbackStreak} " +
            "pendente=${r.context?.pendingRequest} " +
            "logsReiIa=" + ultimosLogsReiIa
                .joinToString(" | ").take(3000),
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
        assertCapacidade(limpo)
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
        assertCapacidade(sujo)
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
        assertEquals("nota:obra local 2", notas.single()) // pAQ: titulo normalizado
        assertEquals("reviews:obra local 2", reviews.single())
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
            communityTitle = "Obra Local 2",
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
        assertEquals("Obra Local 2",
            loaded.context.communityTitle)
        // Lote reaberto resolve o ordinal no card certo.
        val gw2 = FakeGateway()
        val r = ask(gw2, "o segundo da lista qual a nota dele",
            ReiIaSession(context = loaded.context,
                history = loaded.messages))
        assertSemTravei("ordinal pos-reabrir", r)
        assertTrue("calls ${gw2.calls}",
            gw2.calls.contains("nota:obra local 2"))
        println("HARNESS fechar-reabrir PASS")
    }

    // pAQ: cadeia completa — sessao evolui
    // turno a turno igual a tela (historico
    // + contexto + foco), nunca sessao fresca
    // por frase (advogado Bug2).
    private fun turn(
        gw: FakeGateway, q: String,
        session: ReiIaSession,
    ): Pair<ReiIaReply, ReiIaSession> {
        val r = ask(gw, q, session)
        assertSemTravei(q, r)
        val focusId = if (r.clearFocus) null
            else r.focusAnimeId ?: session.focusAnimeId
        val focusTitle = if (r.clearFocus) null
            else r.focusTitle ?: session.focusTitle
        val next = ReiIaSession(
            focusAnimeId = focusId,
            focusTitle = focusTitle,
            pendingCandidates = r.pendingCandidates,
            context = (r.context ?: session.context)
                .copy(
                    focusAnimeId = focusId,
                    focusTitle = focusTitle,
                    pendingCandidates =
                        r.pendingCandidates,
                ),
            history = session.history + listOf(
                ReiIaMessage(
                    "u${session.history.size}",
                    true, q),
                ReiIaMessage(
                    "r${session.history.size}",
                    false, r.text, cards = r.cards),
            ),
        )
        return r to next
    }

    @Test
    fun `cadeia 8 mais 8 nota reviews capacidade mais misto`() {
        val gw = FakeGateway()
        var session = ReiIaSession()
        val (r1, s1) = turn(gw,
            "recomenda 8 da biblioteca e 8 do anilist",
            session); session = s1
        assertEquals(8, r1.cards.size)
        assertEquals(4, r1.cards.count { it.animeId > 0 })
        assertEquals(4,
            r1.cards.count { it.aniListId != null })
        assertTrue("resto 4+4 ${r1.context}",
            r1.context?.pendingRequest
                ?.contains("4") == true)
        gw.calls.clear()
        val (r2, s2) = turn(gw, "mais", session)
        session = s2
        assertEquals(8, r2.cards.size)
        assertTrue("mais fontes ${gw.calls}",
            gw.calls.any {
                it.startsWith("recomendarLocal") } &&
            gw.calls.any {
                it.startsWith("recomendarAniList") })
        assertTrue("mais sem repetir",
            r2.cards.map { it.title }.intersect(
                r1.cards.map { it.title }.toSet())
                .isEmpty())
        val resto = r2.context?.pendingRequest
        assertTrue("resto vivo apos mais: $resto",
            resto != null)
        gw.calls.clear()
        val (r3, s3) = turn(gw,
            "qual a nota do segundo da lista", session)
        session = s3
        assertEquals(
            listOf("nota:${r2.cards[1].title.lowercase()}"),
            gw.calls.filter { it.startsWith("nota:") })
        assertEquals("nota nao mata resto",
            resto, r3.context?.pendingRequest)
        gw.calls.clear()
        val (r4, s4) = turn(gw,
            "reviews do terceiro da lista", session)
        session = s4
        assertEquals(
            listOf("reviews:${r2.cards[2].title.lowercase()}"),
            gw.calls.filter {
                it.startsWith("reviews:") })
        assertEquals("reviews nao mata resto",
            resto, r4.context?.pendingRequest)
        val (r5, s5) = turn(gw,
            "rei, o que voce consegue fazer?", session)
        session = s5
        assertCapacidade(r5)
        assertEquals("capacidade nao mata resto",
            resto, r5.context?.pendingRequest)
        gw.calls.clear()
        val (r6, _) = turn(gw, "mais", session)
        assertTrue("mais final fontes ${gw.calls}",
            gw.calls.any {
                it.startsWith("recomendarLocal") } &&
            gw.calls.any {
                it.startsWith("recomendarAniList") })
        assertEquals(4, r6.cards.count { it.animeId > 0 })
        assertEquals(4,
            r6.cards.count { it.aniListId != null })
        val vistos = (r1.cards + r2.cards)
            .map { it.title }.toSet()
        assertTrue("mais final sem repetir ${r6.cards}",
            r6.cards.none { it.title in vistos })
        println("HARNESS cadeia-8-8-nota-reviews-cap-mais PASS")
    }

    @Test
    fun `ordinal sem da lista resolve lote nao anterior`() {
        val gw = FakeGateway()
        var session = loteSession(gw)
        val (_, s1) = turn(gw,
            "qual a nota do segundo da lista", session)
        session = s1
        gw.calls.clear()
        val (_, s2) = turn(gw,
            "reviews do terceiro", session)
        session = s2
        assertEquals(listOf("reviews:obra local 3"),
            gw.calls.filter {
                it.startsWith("reviews:") })
        gw.calls.clear()
        turn(gw, "nota do segundo", session)
        assertEquals(listOf("nota:obra local 2"),
            gw.calls.filter { it.startsWith("nota:") })
        println("HARNESS ordinal-sem-da-lista PASS")
    }

    @Test
    fun `cardcaptor nota e reviews titulo aceito`() {
        val gw = FakeGateway()
        val r = ask(gw,
            "nota e reviews de cardcaptor sakura",
            loteSession(gw))
        assertSemTravei("cardcaptor", r)
        assertTrue("calls ${gw.calls}",
            gw.calls.contains(
                "nota:cardcaptor sakura") &&
            gw.calls.contains(
                "reviews:cardcaptor sakura"))
        assertFalse(gw.calls.any {
            it == "nota:card" || it == "reviews:card" })
        println("HARNESS cardcaptor PASS")
    }

    @Test
    fun `metade curta declara e resto so da outra fonte`() {
        val gw = FakeGateway().apply {
            shortLocal = true }
        val r = ask(gw,
            "recomenda 8 da biblioteca e 8 do anilist")
        assertSemTravei("metade curta", r)
        assertEquals(2, r.cards.count { it.animeId > 0 })
        assertEquals(4,
            r.cards.count { it.aniListId != null })
        assertTrue("declara curta: ${r.text}",
            r.text.contains("só achei 2", true))
        val pend = r.context?.pendingRequest.orEmpty()
        assertTrue("resto so AniList: $pend",
            pend.contains("anilist", true) &&
            !pend.contains("biblioteca", true))
        println("HARNESS metade-curta PASS")
    }

    @Test
    fun `distinct colisao id local e anilist nao some card`() {
        val gw = FakeGateway()
        gw.local = listOf(
            AiAnimeCard(5, "Mesmo Titulo", 2020,
                listOf("Romance"), "8.5"),
            AiAnimeCard(6, "Local Seis", 2020,
                listOf("Romance"), "8.6"),
            AiAnimeCard(7, "Local Sete", 2020,
                listOf("Romance"), "8.7"),
            AiAnimeCard(8, "Local Oito", 2020,
                listOf("Romance"), "8.8"),
        )
        gw.ani = listOf(
            AiAnimeCard(0, "Mesmo Titulo", 2021,
                listOf("Romance"), "8.5", aniListId = 5),
            AiAnimeCard(0, "Ani Seis", 2021,
                listOf("Romance"), "8.6", aniListId = 6),
            AiAnimeCard(0, "Ani Sete", 2021,
                listOf("Romance"), "8.7", aniListId = 7),
            AiAnimeCard(0, "Ani Oito", 2021,
                listOf("Romance"), "8.8", aniListId = 8),
        )
        val r = ask(gw,
            "recomenda 4 da biblioteca e 4 do anilist")
        assertSemTravei("distinct colisao", r)
        assertEquals("cards ${r.cards.map { it.title }}",
            8, r.cards.size)
        assertEquals(2,
            r.cards.count { it.title == "Mesmo Titulo" })
        println("HARNESS distinct-colisao PASS")
    }

    @Test
    fun `fechar reabrir resto misto e foco vivos`() {
        val context = RuntimeEnvironment.getApplication()
        val gw = FakeGateway()
        val ctx = ReiConversationContext(
            intent = "recommend",
            pendingRequest =
                "recomenda 4 da biblioteca e 4 do anilist",
            focusAnimeId = 2,
            focusTitle = "Obra Local 2",
            pendingCandidates = gw.local.take(2))
        val state = ReiIaState(
            messages = listOf(
                ReiIaMessage("u1", true,
                    "recomenda 8 da biblioteca e 8 do anilist"),
                ReiIaMessage("r1", false, "Separei:",
                    cards = gw.local.take(4) +
                        gw.ani.take(4))),
            context = ctx)
        runBlocking {
            ReiIaStore(context).clearAll()
            ReiIaStore(context).save(state)
        }
        val loaded = runBlocking {
            ReiIaStore(context).load() }
        assertEquals(ctx.pendingRequest,
            loaded.context.pendingRequest)
        assertEquals("Obra Local 2",
            loaded.context.focusTitle)
        assertEquals(2L, loaded.context.focusAnimeId)
        assertEquals(gw.local.take(2).map { it.title },
            loaded.context.pendingCandidates
                .map { it.title })
        val gw2 = FakeGateway()
        var session = ReiIaSession(
            context = loaded.context,
            focusAnimeId = loaded.context.focusAnimeId,
            focusTitle = loaded.context.focusTitle,
            pendingCandidates =
                loaded.context.pendingCandidates,
            history = loaded.messages)
        val (rMais, sMais) = turn(gw2, "mais", session)
        session = sMais
        assertTrue("mais reaberto fontes ${gw2.calls}",
            gw2.calls.any {
                it.startsWith("recomendarLocal") } &&
            gw2.calls.any {
                it.startsWith("recomendarAniList") })
        gw2.calls.clear()
        turn(gw2, "qual a nota do segundo da lista",
            session)
        assertEquals(
            listOf("nota:${rMais.cards[1].title.lowercase()}"),
            gw2.calls.filter { it.startsWith("nota:") })
        println("HARNESS fechar-reabrir-resto-foco PASS")
    }

    // pAW: familia ordinal sem lista — slot +
    // template, titulo executa nota+reviews da
    // temporada, resto misto coexiste, pausa
    // parcial/total so repete a metade falha,
    // sim compativel, roundtrip Store do slot.
    @Test
    fun `ordinal sem lista arma slot e titulo executa inteiro`() {
        val gw = FakeGateway()
        var session = ReiIaSession()
        val (r1, s1) = turn(gw,
            "o segundo da lista, qual a nota dele e as " +
                "reviews da segunda temporada?",
            session); session = s1
        assertEquals("communityTitle",
            r1.context?.pendingSlot)
        val template = r1.context?.pendingSlotRequest
            .orEmpty()
        assertTrue("template $template",
            template.contains("__titulo__") &&
                template.contains("nota") &&
                template.contains("reviews") &&
                template.contains("segunda temporada"))
        gw.calls.clear()
        val (r2, _) = turn(gw, "naruto", session)
        assertTrue("calls ${gw.calls}",
            gw.calls.contains("nota:naruto") &&
                gw.calls.contains("reviews:naruto"))
        assertFalse("titulo nao vira geral ${gw.calls}",
            gw.calls.any {
                it.startsWith("buscarAniList:naruto") ||
                    it.startsWith("buscar:naruto")
            })
        assertEquals(null,
            r2.context?.pendingSlotRequest)
        println("HARNESS ordinal-sem-lista-slot PASS")
    }

    @Test
    fun `slot coexiste resto misto e mais traz resto`() {
        val gw = FakeGateway()
        val resto =
            "recomenda 4 da biblioteca e 4 do anilist"
        var session = ReiIaSession(
            context = ReiConversationContext(
                intent = "recommend",
                pendingRequest = resto,
            ),
        )
        val (r1, s1) = turn(gw,
            "nota e reviews do segundo da lista",
            session); session = s1
        assertEquals("resto intacto ao armar slot",
            resto, r1.context?.pendingRequest)
        assertTrue("template ${r1.context}",
            r1.context?.pendingSlotRequest
                ?.contains("__titulo__") == true)
        gw.calls.clear()
        val (r2, s2) = turn(gw, "naruto", session)
        session = s2
        assertTrue("calls ${gw.calls}",
            gw.calls.contains("nota:naruto") &&
                gw.calls.contains("reviews:naruto"))
        assertEquals("resto intacto apos titulo",
            resto, r2.context?.pendingRequest)
        gw.calls.clear()
        val (r3, _) = turn(gw, "mais", session)
        assertTrue("mais fontes ${gw.calls}",
            gw.calls.any {
                it.startsWith("recomendarLocal") } &&
                gw.calls.any {
                    it.startsWith("recomendarAniList") })
        assertEquals(4, r3.cards.count { it.animeId > 0 })
        assertEquals(4,
            r3.cards.count { it.aniListId != null })
        println("HARNESS slot-resto-coexiste PASS")
    }

    @Test
    fun `pausa parcial retry so metade falha`() {
        val gw = FakeGateway().apply {
            pauseReviews = true }
        var session = loteSession(gw,
            ReiConversationContext(
                intent = "recommend",
                pendingRequest =
                    "recomenda 4 da biblioteca e 4 do anilist",
            ))
        val (r1, s1) = turn(gw,
            "o segundo da lista, qual a nota dele e as " +
                "reviews da segunda temporada?",
            session); session = s1
        assertTrue("nota entregue ${gw.calls}",
            gw.calls.contains("nota:obra local 2"))
        val pend = r1.context?.pendingSlotRequest
            .orEmpty()
        assertTrue("pendente so reviews: $pend",
            pend.contains("reviews") &&
                pend.contains("segunda temporada") &&
                !pend.contains("nota"))
        assertEquals("resto intacto na pausa",
            "recomenda 4 da biblioteca e 4 do anilist",
            r1.context?.pendingRequest)
        gw.pauseReviews = false
        gw.calls.clear()
        val (r2, _) = turn(gw, "tenta de novo", session)
        assertEquals("retry so reviews ${gw.calls}",
            listOf("reviews:obra local 2"),
            gw.calls.filter {
                it.startsWith("reviews:") ||
                    it.startsWith("nota:")
            })
        assertEquals(null,
            r2.context?.pendingSlotRequest)
        assertEquals("resto vivo apos retry",
            "recomenda 4 da biblioteca e 4 do anilist",
            r2.context?.pendingRequest)
        println("HARNESS pausa-parcial-retry PASS")
    }

    @Test
    fun `pausa total slot sim executa expandido`() {
        val gw = FakeGateway().apply {
            pauseNota = true; pauseReviews = true }
        var session = ReiIaSession()
        val (_, s1) = turn(gw,
            "nota e reviews do segundo da lista",
            session); session = s1
        val (rSim, sSim) = turn(gw, "sim", session)
        session = sSim
        assertTrue("sim re-pergunta nome: ${rSim.text}",
            rSim.text.contains("nome", true))
        assertTrue("slot vivo apos sim",
            rSim.context?.pendingSlotRequest
                ?.contains("__titulo__") == true)
        val (r2, s2) = turn(gw, "naruto", session)
        session = s2
        val pend = r2.context?.pendingSlotRequest
            .orEmpty()
        assertTrue("expandido pendente: $pend",
            pend.contains("nota") &&
                pend.contains("reviews") &&
                pend.contains("naruto") &&
                !pend.contains("__titulo__"))
        assertFalse("pendente nao e titulo pelado",
            r2.context?.pendingRequest == "naruto")
        gw.pauseNota = false; gw.pauseReviews = false
        gw.calls.clear()
        val (r3, _) = turn(gw, "sim", session)
        assertTrue("sim executa expandido ${gw.calls}",
            gw.calls.contains("nota:naruto") &&
                gw.calls.contains("reviews:naruto"))
        assertEquals(null,
            r3.context?.pendingSlotRequest)
        println("HARNESS pausa-total-sim PASS")
    }

    @Test
    fun `fechar reabrir slot template e resto`() {
        val context = RuntimeEnvironment.getApplication()
        val ctx = ReiConversationContext(
            intent = "community", source = "anilist",
            pendingSlot = "communityTitle",
            pendingSlotRequest =
                "qual a nota de __titulo__ e as " +
                    "reviews da segunda temporada " +
                    "de __titulo__",
            pendingRequest =
                "recomenda 4 da biblioteca e 4 do anilist")
        val state = ReiIaState(
            messages = listOf(
                ReiIaMessage("u1", true,
                    "nota e reviews do segundo da lista"),
                ReiIaMessage("r1", false,
                    "Me fala o nome dele.")),
            context = ctx)
        runBlocking {
            ReiIaStore(context).clearAll()
            ReiIaStore(context).save(state)
        }
        val loaded = runBlocking {
            ReiIaStore(context).load() }
        assertEquals("communityTitle",
            loaded.context.pendingSlot)
        assertEquals(ctx.pendingSlotRequest,
            loaded.context.pendingSlotRequest)
        assertEquals(ctx.pendingRequest,
            loaded.context.pendingRequest)
        val gw = FakeGateway()
        val (r, _) = turn(gw, "naruto",
            ReiIaSession(context = loaded.context,
                history = loaded.messages))
        assertTrue("calls ${gw.calls}",
            gw.calls.contains("nota:naruto") &&
                gw.calls.contains("reviews:naruto"))
        assertEquals(ctx.pendingRequest,
            r.context?.pendingRequest)
        println("HARNESS fechar-reabrir-slot PASS")
    }

    @Test
    fun `resumo topico ingles rotulado sem markup`() {
        val gw = FakeGateway().apply {
            commentText = "man the ending song is so " +
                "good img320(https://example.com/a.png) " +
                "it's the awkward smile for me " +
                "![capa](https://example.com/b.png) " +
                "img800(https://example.com/c.png"
            commentTranslated = true
        }
        val session = ReiIaSession(
            context = ReiConversationContext(
                intent = "community",
                source = "anilist",
                communityKind = "forum",
                communityTitle = "Naruto",
                language = "pt",
            ),
            history = listOf(
                ReiIaMessage("u1", true,
                    "topicos do forum de naruto"),
                ReiIaMessage("r1", false,
                    "Topicos do forum de Naruto:")),
        )
        val r = ask(gw, "resume esse topico", session)
        assertSemTravei("resume topico", r)
        assertFalse("markup vazou: ${r.text}",
            r.text.contains("img320") ||
                r.text.contains("img800") ||
                r.text.contains("example.com"))
        assertTrue("ingles rotulado: ${r.text}",
            r.text.contains("(em inglês)"))
        assertTrue("aviso cabecalho: ${r.text}",
            r.text.contains("Não consegui traduzir"))
        assertFalse("md/truncado vazou: ${r.text}",
            r.text.contains("![") ||
                r.text.contains("img800"))
        println("HARNESS resumo-topico-idioma PASS")
    }

    // QA-AF A: cadeia print 10:41. Adaptacao pAW:
    // pendencia = expandido em pendingSlotRequest
    // (nota+reviews+temporada+titulo), nao o pedido
    // cru em pendingRequest (slot do resto misto).
    @Test
    fun `A print 1041 pausa retry sim`() {
        val gw = FakeGateway()
        var session = loteRamparts(gw)
        gw.pausar("nota")
        val (r1, s1) = turn(gw,
            "o segundo da lista, qual a nota dele " +
                "e as reviews da segunda temporada?",
            session); session = s1
        assertSemGenerico(r1)
        assertTrue("pausa: ${r1.text}",
            r1.text.contains("pediu uma pausa"))
        assertTrue("manda repetir: ${r1.text}",
            r1.text.contains("tenta de novo", true))
        assertEquals(
            listOf("nota:the ramparts of ice"),
            gw.calls.filter { it.startsWith("nota:") })
        assertTrue("reviews nao chamou na pausa",
            gw.calls.none {
                it.startsWith("reviews:") })
        val pend = r1.context?.pendingSlotRequest
            .orEmpty()
        assertTrue("expandido pendente: $pend",
            pend.contains("nota") &&
                pend.contains("reviews") &&
                pend.contains("segunda temporada") &&
                pend.contains("the ramparts of ice"))
        assertTrue("chip retry: ${r1.chips}",
            r1.chips.contains("Tenta de novo"))
        assertNuncaBuscouFrase(gw)
        gw.calls.clear()
        val (r2, s2) = turn(gw, "tenta de novo",
            session); session = s2
        assertSemGenerico(r2)
        assertEquals(
            listOf("nota:the ramparts of ice"),
            gw.calls.filter { it.startsWith("nota:") })
        assertEquals(
            listOf("reviews:the ramparts of ice"),
            gw.calls.filter {
                it.startsWith("reviews:") })
        assertTrue("declara temporada: ${r2.text}",
            r2.text.contains("temporada", true))
        assertEquals(null,
            r2.context?.pendingSlotRequest)
        assertNuncaBuscouFrase(gw)
        gw.calls.clear()
        val (r3, _) = turn(gw, "sim", session)
        assertSemGenerico(r3)
        assertTrue("sim nao reexecuta: ${gw.calls}",
            gw.calls.none {
                it.startsWith("nota:") ||
                    it.startsWith("reviews:") ||
                    it.startsWith("buscarAniList:")
            })
        assertTrue("sim nomeia assunto: ${r3.text}",
            r3.text.contains("Ramparts", true))
        assertEquals(null,
            r3.context?.pendingSlotRequest)
        println("HARNESS A-print-1041 PASS")
    }

    @Test
    fun `B sim cinco contextos`() {
        run { // B1 sim pos-pausa executa retry
            val gw = FakeGateway()
            var session = loteRamparts(gw)
            gw.pausar("nota")
            val (_, s1) = turn(gw,
                "nota e reviews do segundo da lista",
                session); session = s1
            gw.calls.clear()
            val (r, _) = turn(gw, "sim", session)
            assertSemGenerico(r)
            assertEquals(
                listOf("nota:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("nota:") })
            assertEquals(
                listOf("reviews:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
            assertEquals(null,
                r.context?.pendingSlotRequest)
            assertNuncaBuscouFrase(gw)
        }
        run { // B2 sim executa so a oferta
            val gw = FakeGateway()
            val session = ReiIaSession(
                context = ReiConversationContext(
                    intent = "community",
                    communityTitle = "Frieren",
                    communityKind = "nota"),
                history = listOf(
                    ReiIaMessage("u1", true,
                        "qual a nota de frieren"),
                    ReiIaMessage("r1", false,
                        "Frieren está com nota alta " +
                            "no AniList. Quer que eu " +
                            "veja as reviews dele?"),
                ))
            val (r, _) = turn(gw, "sim", session)
            assertSemGenerico(r)
            assertTrue("reviews frieren: ${gw.calls}",
                gw.calls.any {
                    it.startsWith("reviews:") &&
                        it.contains("frieren", true)
                })
            assertTrue("sem nota: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("nota:") })
            assertNuncaBuscouFrase(gw)
        }
        run { // B3 sim salva memoria
            val gw = FakeGateway()
            val session = ReiIaSession(history = listOf(
                ReiIaMessage("u1", true,
                    "lembra que eu gosto de romance"),
                ReiIaMessage("r1", false,
                    "Posso guardar isso na minha " +
                        "memória neste aparelho: " +
                        "“gosto de romance”. " +
                        "Confirma?",
                    memoryProposal = "gosto de romance"),
            ))
            val (r, _) = turn(gw, "sim", session)
            assertSemGenerico(r)
            assertEquals("gosto de romance",
                r.memorySave)
            assertTrue("sem comunidade: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("nota:") ||
                        it.startsWith("reviews:") ||
                        it.startsWith("buscarAniList:")
                })
        }
        run { // B4 sim do nada: ack curto, zero calls
            val gw = FakeGateway()
            val (r, _) = turn(gw, "sim", ReiIaSession())
            assertSemGenerico(r)
            assertTrue("zero calls: ${gw.calls}",
                gw.calls.isEmpty())
            assertTrue("ack curto: ${r.text}",
                r.text.length <= 160)
            assertEquals(null,
                r.context?.pendingSlotRequest)
        }
        run { // B5 sim pos-sucesso nao repete
            val gw = FakeGateway()
            var session = ReiIaSession()
            val (_, s1) = turn(gw,
                "nota e reviews de frieren", session)
            session = s1
            gw.calls.clear()
            val (r, _) = turn(gw, "sim", session)
            assertSemGenerico(r)
            assertTrue("nao repete: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("nota:") ||
                        it.startsWith("reviews:") })
            assertEquals(null,
                r.context?.pendingSlotRequest)
            assertNuncaBuscouFrase(gw)
        }
        println("HARNESS B-sim-5-contextos PASS")
    }

    @Test
    fun `C retry pausa parcial e dupla`() {
        // C1 adaptado: pausa parcial retry SO da
        // metade falha (regra do coordenador; QA
        // pedia inteiro — nao repetir entregue).
        run {
            val gw = FakeGateway()
            var session = loteRamparts(gw)
            gw.pausar("reviews")
            val (r1, s1) = turn(gw,
                "nota e reviews do segundo da lista",
                session); session = s1
            assertTrue("nota entregue: ${r1.text}",
                r1.text.contains("nota", true))
            assertTrue("pausa: ${r1.text}",
                r1.text.contains("pediu uma pausa"))
            val pend = r1.context?.pendingSlotRequest
                .orEmpty()
            assertTrue("so reviews pendente: $pend",
                pend.contains("reviews") &&
                    !pend.contains("nota"))
            gw.calls.clear()
            val (r2, _) = turn(gw, "tenta de novo",
                session)
            assertSemGenerico(r2)
            assertTrue("retry sem nota: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("nota:") })
            assertEquals(
                listOf("reviews:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
            assertEquals(null,
                r2.context?.pendingSlotRequest)
            assertNuncaBuscouFrase(gw)
        }
        run { // C2 pausa dupla
            val gw = FakeGateway()
            var session = loteRamparts(gw)
            gw.pausar("nota", 2)
            val (r1, s1) = turn(gw,
                "nota e reviews do segundo da lista",
                session); session = s1
            val pend1 = r1.context?.pendingSlotRequest
            assertTrue("expandido: $pend1",
                pend1?.contains("nota") == true &&
                    pend1.contains("reviews"))
            val (r2, s2) = turn(gw, "tenta de novo",
                session); session = s2
            assertSemGenerico(r2)
            assertTrue("pausa de novo: ${r2.text}",
                r2.text.contains("pediu uma pausa"))
            assertEquals("pendencia nao vira retry",
                pend1, r2.context?.pendingSlotRequest)
            assertTrue("chip vivo: ${r2.chips}",
                r2.chips.contains("Tenta de novo"))
            gw.calls.clear()
            val (r3, _) = turn(gw, "de novo", session)
            assertSemGenerico(r3)
            assertEquals(
                listOf("nota:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("nota:") })
            assertEquals(
                listOf("reviews:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
            assertEquals(null,
                r3.context?.pendingSlotRequest)
            assertNuncaBuscouFrase(gw)
        }
        run { // C3 escada nota->reviews (so falha)
            val gw = FakeGateway()
            var session = loteRamparts(gw)
            gw.pausar("nota"); gw.pausar("reviews")
            val (_, s1) = turn(gw,
                "nota e reviews do segundo da lista",
                session); session = s1
            val (r2, s2) = turn(gw, "tenta de novo",
                session); session = s2
            assertTrue("segunda pausa: ${r2.text}",
                r2.text.contains("pediu uma pausa"))
            val pend = r2.context?.pendingSlotRequest
                .orEmpty()
            assertTrue("so reviews: $pend",
                pend.contains("reviews") &&
                    !pend.contains("nota"))
            gw.calls.clear()
            val (r3, _) = turn(gw, "tenta ai", session)
            assertSemGenerico(r3)
            assertTrue("sem repetir nota: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("nota:") })
            assertEquals(
                listOf("reviews:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
            assertEquals(null,
                r3.context?.pendingSlotRequest)
            assertNuncaBuscouFrase(gw)
        }
        println("HARNESS C-retry-parcial-dupla PASS")
    }

    @Test
    fun `D ordinal sem lista rival fora lote temporada`() {
        run { // D1 sem lista nao inventa
            val gw = FakeGateway()
            val (r, _) = turn(gw,
                "qual a nota do segundo da lista",
                ReiIaSession())
            assertSemGenerico(r)
            assertTrue("zero busca: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("nota:") ||
                        it.startsWith("reviews:") ||
                        it.startsWith("buscarAniList:") ||
                        it.startsWith("buscar:") })
            assertTrue("nomeia problema: ${r.text}",
                r.text.contains("lista", true))
            assertNuncaBuscouFrase(gw)
        }
        run { // D2 ordinal vence foco rival
            val gw = FakeGateway()
            val base = loteRamparts(gw)
            val session = base.copy(
                focusAnimeId = 4,
                focusTitle = "Obra Local 4",
                context = base.context.copy(
                    focusAnimeId = 4,
                    focusTitle = "Obra Local 4",
                    communityTitle = "Obra Local 4",
                    communityKind = "nota"))
            val (r, _) = turn(gw,
                "nota do segundo da lista", session)
            assertSemGenerico(r)
            assertEquals(
                listOf("nota:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("nota:") })
            assertNuncaBuscouFrase(gw)
        }
        run { // D3 fora do lote declara tamanho
            val gw = FakeGateway()
            val (r, _) = turn(gw,
                "qual a nota do quinto da lista",
                loteRamparts(gw))
            assertSemGenerico(r)
            assertTrue("zero nota: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("nota:") })
            assertTrue("declara tamanho: ${r.text}",
                r.text.contains("4"))
            assertNuncaBuscouFrase(gw)
        }
        // D4 temporada fora do titulo chamado
        for (q in listOf(
            "nota e reviews da 2ª temporada de " +
                "The Ramparts of Ice",
            "the ramparts of ice season 2 nota e reviews",
            "nota e reviews de the ramparts of ice s2",
        )) {
            val gw = FakeGateway()
            val (r, _) = turn(gw, q, ReiIaSession())
            assertSemGenerico(r)
            assertEquals("$q calls=${gw.calls}",
                listOf("nota:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("nota:") })
            assertEquals("$q calls=${gw.calls}",
                listOf("reviews:the ramparts of ice"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
            assertTrue("$q temporada: ${r.text}",
                r.text.contains("temporada", true) ||
                    r.text.contains("season", true))
            assertNuncaBuscouFrase(gw)
        }
        println("HARNESS D-ordinal-temporada PASS")
    }

    @Test
    fun `E pausa nao mata resto misto 4 mais 4`() {
        val gw = FakeGateway()
        var session = ReiIaSession()
        val (r1, s1) = turn(gw,
            "recomenda 8 da biblioteca e 8 do anilist",
            session); session = s1
        assertEquals(8, r1.cards.size)
        val resto = r1.context?.pendingRequest
        assertTrue("resto armado: $resto",
            resto?.contains("4") == true)
        gw.pausar("nota")
        val alvo = r1.cards[1].title.lowercase()
        val (r2, s2) = turn(gw,
            "nota e reviews do segundo da lista",
            session); session = s2
        assertTrue("pausa: ${r2.text}",
            r2.text.contains("pediu uma pausa"))
        assertEquals(listOf("nota:$alvo"),
            gw.calls.filter { it.startsWith("nota:") })
        assertEquals("resto vivo na pausa",
            resto, r2.context?.pendingRequest)
        gw.calls.clear()
        val (r3, s3) = turn(gw, "tenta de novo",
            session); session = s3
        assertSemGenerico(r3)
        assertEquals(listOf("nota:$alvo"),
            gw.calls.filter { it.startsWith("nota:") })
        assertEquals(listOf("reviews:$alvo"),
            gw.calls.filter {
                it.startsWith("reviews:") })
        assertEquals("resto sobrevive pausa+retry",
            resto, r3.context?.pendingRequest)
        val (r4, s4) = turn(gw, "sim", session)
        session = s4
        assertEquals("sim nao mata resto",
            resto, r4.context?.pendingRequest)
        gw.calls.clear()
        val (r5, _) = turn(gw, "mais", session)
        assertSemGenerico(r5)
        assertEquals(4,
            r5.cards.count { it.animeId > 0 })
        assertEquals(4,
            r5.cards.count { it.aniListId != null })
        assertTrue("mais sem repetir",
            r5.cards.none { c ->
                r1.cards.any { it.title == c.title } })
        assertNuncaBuscouFrase(gw)
        println("HARNESS E-resto-4-4-pausa PASS")
    }

    @Test
    fun `F fechar reabrir entre pausa e retry`() {
        val app = RuntimeEnvironment.getApplication()
        run { // F1 pausa -> reabre -> retry
            val gw = FakeGateway()
            var session = loteRamparts(gw)
            gw.pausar("nota")
            val (r1, s1) = turn(gw,
                "o segundo da lista, qual a nota " +
                    "dele e as reviews da segunda " +
                    "temporada?",
                session); session = s1
            val pend = r1.context?.pendingSlotRequest
            assertTrue("expandido: $pend",
                pend?.contains("the ramparts") == true)
            runBlocking {
                ReiIaStore(app).clearAll()
                ReiIaStore(app).save(ReiIaState(
                    messages = session.history,
                    context = session.context))
            }
            val loaded = runBlocking {
                ReiIaStore(app).load() }
            assertEquals("pendencia sobrevive fechar",
                pend, loaded.context.pendingSlotRequest)
            assertEquals(
                session.history.last().cards
                    .map { it.title },
                loaded.messages.last().cards
                    .map { it.title })
            val gw2 = FakeGateway()
            val (r2, _) = turn(gw2, "tenta de novo",
                ReiIaSession(
                    context = loaded.context,
                    focusAnimeId =
                        loaded.context.focusAnimeId,
                    focusTitle =
                        loaded.context.focusTitle,
                    pendingCandidates =
                        loaded.context.pendingCandidates,
                    history = loaded.messages))
            assertSemGenerico(r2)
            assertEquals(
                listOf("nota:the ramparts of ice"),
                gw2.calls.filter {
                    it.startsWith("nota:") })
            assertEquals(
                listOf("reviews:the ramparts of ice"),
                gw2.calls.filter {
                    it.startsWith("reviews:") })
            assertEquals(null,
                r2.context?.pendingSlotRequest)
            assertNuncaBuscouFrase(gw2)
        }
        run { // F2 pausa reviews -> reabre -> sim
            // (adaptado: so a metade falha executa)
            val gw = FakeGateway()
            var session = loteRamparts(gw)
            gw.pausar("reviews")
            val (_, s1) = turn(gw,
                "nota e reviews do segundo da lista",
                session); session = s1
            runBlocking {
                ReiIaStore(app).clearAll()
                ReiIaStore(app).save(ReiIaState(
                    messages = session.history,
                    context = session.context))
            }
            val loaded = runBlocking {
                ReiIaStore(app).load() }
            val gw2 = FakeGateway()
            val (r, _) = turn(gw2, "sim", ReiIaSession(
                context = loaded.context,
                history = loaded.messages))
            assertSemGenerico(r)
            assertTrue("sem repetir nota: ${gw2.calls}",
                gw2.calls.none {
                    it.startsWith("nota:") })
            assertEquals(
                listOf("reviews:the ramparts of ice"),
                gw2.calls.filter {
                    it.startsWith("reviews:") })
            assertEquals(null,
                r.context?.pendingSlotRequest)
            assertNuncaBuscouFrase(gw2)
        }
        println("HARNESS F-fechar-reabrir-pausa PASS")
    }


    // pAX rodada 2 (treino 1044): slot composto +
    // temporadas kind, retry resto, suspensa em
    // desvio, oferta tipada, sourceOf, pares, copy.
    @Test
    fun `G slot composto nota reviews temporadas`() {
        val gw = FakeGateway()
        var session = ReiIaSession()
        val (r1, s1) = turn(gw,
            "me fala a nota, as reviews e quantas " +
                "temporadas tem", session)
        session = s1
        val template = r1.context?.pendingSlotRequest
        assertTrue("template 3 kinds: $template",
            template?.contains("__titulo__") == true &&
                template.contains("nota") &&
                template.contains("reviews") &&
                template.contains("quantas temporadas"))
        val (r2, _) = turn(gw, "jujutsu kaisen", session)
        assertSemGenerico(r2)
        assertEquals(listOf("nota:jujutsu kaisen"),
            gw.calls.filter { it.startsWith("nota:") })
        assertEquals(listOf("reviews:jujutsu kaisen"),
            gw.calls.filter { it.startsWith("reviews:") })
        assertTrue("temporadas factual: ${gw.calls}",
            gw.calls.contains(
                "buscarAniList:jujutsu kaisen"))
        assertNuncaBuscouFrase(gw)
        println("HARNESS G-slot-composto PASS")
    }

    @Test
    fun `H composto titulo qty interna temporada dedup`() {
        run {
            val gw = FakeGateway()
            val r = ask(gw,
                "me fala a nota, 2 reviews e 3 topicos " +
                    "da segunda temporada de " +
                    "jujutsu kaisen")
            assertSemTravei("composto", r)
            assertEquals(listOf("nota:jujutsu kaisen"),
                gw.calls.filter {
                    it.startsWith("nota:") })
            assertEquals(
                listOf("reviews:jujutsu kaisen"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
            assertEquals(listOf("forum:jujutsu kaisen"),
                gw.calls.filter {
                    it.startsWith("forum:") })
        }
        run { // nota+score nao executa nota 2x
            val gw = FakeGateway()
            ask(gw, "nota e score de frieren")
            assertEquals(1, gw.calls.count {
                it.startsWith("nota:") })
        }
        println("HARNESS H-composto-qty PASS")
    }

    @Test
    fun `I retry resto ai dnv pow sim so a nota`() {
        for (retry in listOf(
            "tenta ai de novo", "dnv",
            "tenta outra vez pow", "sim tenta de novo",
        )) {
            val gw = FakeGateway()
            gw.pausar("reviews")
            val (_, s1) = turn(gw,
                "nota e reviews de frieren",
                ReiIaSession())
            gw.calls.clear()
            val (r, _) = turn(gw, retry, s1)
            assertSemGenerico(r)
            assertEquals("retry [$retry]: ${gw.calls}",
                listOf("reviews:frieren"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
            assertTrue("sem titulo comando: ${gw.calls}",
                gw.calls.none {
                    it.contains(":novo") ||
                        it.contains(":pow") ||
                        it.contains(":dnv")
                })
        }
        run { // so a nota filtra, nao funde
            val gw = FakeGateway()
            gw.pausar("nota")
            val (_, s1) = turn(gw,
                "nota e reviews de frieren",
                ReiIaSession())
            gw.calls.clear()
            turn(gw, "tenta de novo mas so a nota", s1)
            assertEquals(listOf("nota:frieren"),
                gw.calls.filter {
                    it.startsWith("nota:") })
            assertTrue("sem reviews: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("reviews:") })
        }
        println("HARNESS I-retry-resto PASS")
    }

    @Test
    fun `J pendencia suspensa desvio e interjeicao`() {
        run { // desvio substantivo suspende
            val gw = FakeGateway()
            gw.pausar("reviews")
            var session = ReiIaSession()
            val (_, s1) = turn(gw,
                "nota e reviews de frieren", session)
            session = s1
            val (r2, s2) = turn(gw,
                "recomenda 2 de comedia de fora", session)
            session = s2
            assertTrue("suspensa: ${r2.context}",
                r2.context?.suspendedRequest
                    ?.contains("reviews") == true)
            gw.calls.clear()
            val (r3, _) = turn(gw, "tenta de novo",
                session)
            assertSemGenerico(r3)
            assertEquals(listOf("reviews:frieren"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
        }
        run { // mds nao mata a pendencia
            val gw = FakeGateway()
            gw.pausar("reviews")
            var session = ReiIaSession()
            val (_, s1) = turn(gw,
                "nota e reviews de frieren", session)
            session = s1
            val (_, s2) = turn(gw, "mds", session)
            session = s2
            gw.calls.clear()
            turn(gw, "tenta de novo", session)
            assertEquals(listOf("reviews:frieren"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
        }
        run { // volta trocando titulo, kinds inteiros
            val gw = FakeGateway()
            val session = ReiIaSession(
                context = ReiConversationContext(
                    intent = "community",
                    suspendedRequest =
                        "qual a nota de frieren e " +
                            "reviews de frieren e " +
                            "quantas temporadas tem frieren",
                ),
            )
            val (r, _) = turn(gw,
                "agora tenta de novo aquele de " +
                    "jujutsu kaisen", session)
            assertSemGenerico(r)
            assertEquals(listOf("nota:jujutsu kaisen"),
                gw.calls.filter {
                    it.startsWith("nota:") })
            assertEquals(
                listOf("reviews:jujutsu kaisen"),
                gw.calls.filter {
                    it.startsWith("reviews:") })
            assertTrue("sem frieren: ${gw.calls}",
                gw.calls.none { it.contains("frieren") })
        }
        println("HARNESS J-suspensa PASS")
    }

    @Test
    fun `K sim oferta tipada restante e recusa`() {
        for (affirm in listOf("sim", "bora", "pode sim")) {
            val gw = FakeGateway()
            val session = ReiIaSession(
                context = ReiConversationContext(
                    intent = "recommend",
                    source = "anilist", genre = "Romance",
                    lastQuantity = 5,
                    pendingOffer = "complete",
                    pendingOfferQty = 3,
                    shownAniListIds =
                        (101..105).toList(),
                ),
                history = listOf(
                    ReiIaMessage("r1", false,
                        "Separei 5. Quer que eu complete?",
                        cards = gw.ani.take(5)),
                ),
            )
            val (r, _) = turn(gw, affirm, session)
            assertEquals("restante [$affirm]",
                3, r.cards.size)
            assertTrue("qty 3: ${gw.calls}",
                gw.calls.contains("recomendarAniList:3"))
            assertEquals(null, r.context?.pendingOffer)
        }
        run { // oferta gerada pelo resto misto + sim
            val gw = FakeGateway()
            var session = ReiIaSession()
            val (r1, s1) = turn(gw,
                "recomenda 8 da biblioteca e 8 do anilist",
                session)
            session = s1
            assertEquals("complete",
                r1.context?.pendingOffer)
            assertEquals(8, r1.context?.pendingOfferQty)
            val (r2, _) = turn(gw, "sim", session)
            assertEquals(8, r2.cards.size)
            val titles = (r1.cards + r2.cards)
                .map { it.title }
            assertEquals("sem repetir: $titles",
                titles.size, titles.distinct().size)
        }
        run { // nem encerra so a oferta, foco fica
            val gw = FakeGateway()
            val session = ReiIaSession(
                context = ReiConversationContext(
                    intent = "community",
                    communityTitle = "frieren",
                    pendingOffer = "community:reviews",
                ),
            )
            val (r, _) = turn(gw, "nem", session)
            assertTrue("ancorado: ${r.text}",
                r.text.contains("frieren", true))
            assertTrue("sem reviews: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("reviews:") })
            assertEquals(null, r.context?.pendingOffer)
            assertEquals("frieren",
                r.context?.communityTitle)
        }
        println("HARNESS K-oferta PASS")
    }

    @Test
    fun `L sourceOf negacao conteudo nao inverte`() {
        run {
            val gw = FakeGateway()
            ask(gw, "recomenda 3 de romance de fora " +
                "da biblioteca, nada que eu ja assisti")
            assertTrue("fora: ${gw.calls}",
                gw.calls.any {
                    it.startsWith("recomendarAniList") })
            assertTrue("sem local: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("recomendarLocal") })
        }
        run {
            val gw = FakeGateway()
            ask(gw, "recomenda 3 de romance, " +
                "que eu nao tenha")
            assertTrue("fora: ${gw.calls}",
                gw.calls.any {
                    it.startsWith("recomendarAniList") })
            assertTrue("sem local: ${gw.calls}",
                gw.calls.none {
                    it.startsWith("recomendarLocal") })
        }
        run { // biblioteca + nada assisti = biblioteca
            val gw = FakeGateway()
            ask(gw, "recomenda 3 de romance da " +
                "biblioteca, nada que eu ja assisti")
            assertTrue("local: ${gw.calls}",
                gw.calls.any {
                    it.startsWith("recomendarLocal") })
        }
        println("HARNESS L-sourceOf PASS")
    }

    @Test
    fun `M mais apos pares repete estrutura`() {
        val gw = FakeGateway()
        var session = ReiIaSession()
        val (r1, s1) = turn(gw,
            "recomenda 3 de romance de fora e " +
                "3 de acao de fora", session)
        session = s1
        assertEquals(6, r1.cards.size)
        assertTrue("pares: ${r1.context?.lastPairs}",
            r1.context?.lastPairs?.contains("romance")
                == true &&
                r1.context?.lastPairs?.contains("acao")
                == true)
        gw.calls.clear()
        val (r2, _) = turn(gw, "mais", session)
        assertEquals(6, r2.cards.size)
        assertEquals("2 metades: ${gw.calls}", 2,
            gw.calls.count {
                it == "recomendarAniList:3" })
        val titles = (r1.cards + r2.cards)
            .map { it.title }
        assertEquals("sem repetir: $titles",
            titles.size, titles.distinct().size)
        println("HARNESS M-pares PASS")
    }

    @Test
    fun `N copy curta e store oferta suspensa pares`() {
        val gw = FakeGateway()
        val r = ask(gw, "quem e voce")
        assertSemTravei("quem e voce", r)
        assertTrue("identidade curta: ${r.text}",
            r.text.length <= 80 &&
                r.text.contains("Rei"))
        assertFalse("sem menu: ${r.text}",
            r.text.contains("assistente aqui"))
        val app = RuntimeEnvironment.getApplication()
        val ctx = ReiConversationContext(
            intent = "recommend",
            pendingOffer = "complete",
            pendingOfferQty = 3,
            suspendedRequest = "reviews de frieren",
            lastPairs =
                "recomenda 3 de romance de fora e " +
                    "3 de acao de fora",
        )
        runBlocking {
            ReiIaStore(app).clearAll()
            ReiIaStore(app).save(ReiIaState(
                messages = emptyList(), context = ctx))
        }
        val loaded = runBlocking {
            ReiIaStore(app).load() }
        assertEquals("complete",
            loaded.context.pendingOffer)
        assertEquals(3, loaded.context.pendingOfferQty)
        assertEquals("reviews de frieren",
            loaded.context.suspendedRequest)
        assertEquals(ctx.lastPairs,
            loaded.context.lastPairs)
        println("HARNESS N-copy-store PASS")
    }

    // pAX rodada 3: bloqueantes B1-B5 do juiz
    // (juiz-rodada1-1044) com casos executaveis.
    @Test
    fun `O juiz B1 a B5 resumo sim slot resto temporada`() {
        // B1 reviews: ingles + img320, flag errada.
        run {
            val gw = FakeGateway().apply {
                reviewSummary = "man the ending song " +
                    "img320(https://example.com/a.png) " +
                    "hits different"
                reviewTranslated = true
            }
            val r = ask(gw, "reviews de frieren")
            assertSemTravei("B1 reviews", r)
            assertFalse("markup vazou: ${r.text}",
                r.text.contains("img320") ||
                    r.text.contains("example.com"))
            assertTrue("rotulo ingles: ${r.text}",
                r.text.contains("(em inglês)"))
            assertFalse("cabecalho honesto: ${r.text}",
                r.text.contains("resumos em português"))
        }
        // B1 forum + feed: mesmo vazamento.
        run {
            val gw = FakeGateway().apply {
                threadTitle = "the ending song " +
                    "discussion " +
                    "img800(https://example.com/b.png) " +
                    "is great"
                threadTranslated = true
                activityText = "man the ending song " +
                    "img320(https://example.com/c.png) " +
                    "hits different"
                activityTranslated = true
            }
            val rf = ask(gw, "forum de frieren")
            assertSemTravei("B1 forum", rf)
            assertFalse("markup forum: ${rf.text}",
                rf.text.contains("img800") ||
                    rf.text.contains("example.com"))
            assertTrue("rotulo forum: ${rf.text}",
                rf.text.contains("(em inglês)"))
            val rd = ask(gw, "feed de frieren")
            assertSemTravei("B1 feed", rd)
            assertFalse("markup feed: ${rd.text}",
                rd.text.contains("img320") ||
                    rd.text.contains("example.com"))
            assertTrue("rotulo feed: ${rd.text}",
                rd.text.contains("(em inglês)"))
        }
        // B2 pausa kind unico: sim reexecuta so ela.
        run {
            val gw = FakeGateway()
            val session = ReiIaSession(
                context = ReiConversationContext(
                    intent = "community",
                    communityTitle = "Frieren",
                    communityKind = "nota",
                    pendingRequest =
                        "qual a nota de frieren"),
                history = listOf(
                    ReiIaMessage("u1", true,
                        "qual a nota de frieren"),
                    ReiIaMessage("r1", false,
                        "O AniList pediu uma pausa " +
                            "de uns 30s. Espera um " +
                            "pouquinho e pede de novo."),
                ))
            val (r, _) = turn(gw, "sim", session)
            assertSemGenerico(r)
            assertTrue("nota frieren: ${gw.calls}",
                gw.calls.any {
                    it.startsWith("nota:") &&
                        it.contains("frieren", true)
                })
            assertTrue("sem kinds inventados: " +
                "${gw.calls}",
                gw.calls.none {
                    it.startsWith("reviews:") ||
                        it.startsWith("forum:")
                })
            assertEquals(null,
                r.context?.pendingRequest)
            assertNuncaBuscouFrase(gw)
        }
        // B2 sem oferta explicita: sim nao inventa.
        for (ultima in listOf(
            "Me fala o nome do anime que eu vejo a " +
                "nota, as reviews e o forum dele.",
            "Quer outra coisa dele?",
        )) {
            val gw = FakeGateway()
            val session = ReiIaSession(
                context = ReiConversationContext(
                    intent = "community",
                    communityTitle = "Frieren",
                    communityKind = "nota"),
                history = listOf(
                    ReiIaMessage("u1", true,
                        "qual a nota de frieren"),
                    ReiIaMessage("r1", false, ultima),
                ))
            val (r, _) = turn(gw, "sim", session)
            assertSemGenerico(r)
            assertTrue("zero kinds [$ultima]: " +
                "${gw.calls}",
                gw.calls.none {
                    it.startsWith("nota:") ||
                        it.startsWith("reviews:") ||
                        it.startsWith("forum:")
                })
            assertEquals(null,
                r.context?.pendingSlotRequest)
        }
        // B3 ordinal da lista preenche o template.
        run {
            val gw = FakeGateway()
            val base = loteRamparts(gw)
            val session = base.copy(
                context = ReiConversationContext(
                    intent = "community",
                    pendingSlot = "communityTitle",
                    pendingSlotRequest =
                        "qual a nota de __titulo__ e " +
                            "reviews de __titulo__"),
                history = base.history + listOf(
                    ReiIaMessage("u2", true,
                        "nota e reviews do segundo"),
                    ReiIaMessage("r2", false,
                        "Qual anime da lista você " +
                            "quer? Me fala o nome."),
                ))
            val (r, _) = turn(gw,
                "o segundo da lista", session)
            assertSemGenerico(r)
            assertTrue("nota ramparts: ${gw.calls}",
                gw.calls.any {
                    it == "nota:the ramparts of ice"
                })
            assertTrue("reviews ramparts: ${gw.calls}",
                gw.calls.any {
                    it == "reviews:the ramparts of ice"
                })
            assertNuncaBuscouFrase(gw)
        }
        // B3 ordinal sem lote re-pergunta, template
        // intacto, zero chamada.
        run {
            val gw = FakeGateway()
            val template = "qual a nota de " +
                "__titulo__ e reviews de __titulo__"
            val session = ReiIaSession(
                context = ReiConversationContext(
                    intent = "community",
                    pendingSlot = "communityTitle",
                    pendingSlotRequest = template),
                history = listOf(
                    ReiIaMessage("r1", false,
                        "Qual anime da lista você " +
                            "quer? Me fala o nome."),
                ))
            val (r, _) = turn(gw,
                "terceiro da lista", session)
            assertTrue("re-pergunta: ${r.text}",
                r.text.contains("Qual deles"))
            assertEquals(template,
                r.context?.pendingSlotRequest)
            assertTrue("zero calls: ${gw.calls}",
                gw.calls.isEmpty())
        }
        // B3 titulo + temporada preenche o template
        // com a temporada nas clausulas.
        run {
            val gw = FakeGateway()
            val session = ReiIaSession(
                context = ReiConversationContext(
                    intent = "community",
                    pendingSlot = "communityTitle",
                    pendingSlotRequest =
                        "qual a nota de __titulo__ e " +
                            "reviews de __titulo__"),
                history = listOf(
                    ReiIaMessage("r1", false,
                        "Qual anime da lista você " +
                            "quer? Me fala o nome."),
                ))
            val (r, _) = turn(gw,
                "frieren segunda temporada", session)
            assertSemGenerico(r)
            assertTrue("nota frieren: ${gw.calls}",
                gw.calls.any { it == "nota:frieren" })
            assertTrue("reviews frieren: ${gw.calls}",
                gw.calls.any {
                    it == "reviews:frieren"
                })
            assertTrue("temporada na clausula: " +
                "${r.text}",
                r.text.contains("temporada pedida") ||
                    r.text.contains(
                        "temporada que você pediu"))
            assertNuncaBuscouFrase(gw)
        }
        // B4 resto misto nao e imortal: pedido novo
        // com titulo explicito troca de assunto.
        run {
            val gw = FakeGateway()
            val resto = "recomenda 4 da biblioteca " +
                "e 4 do anilist"
            val session = loteSession(gw,
                ReiConversationContext(
                    pendingRequest = resto))
            val (r, _) = turn(gw,
                "reviews do primeiro episódio " +
                    "de frieren", session)
            assertSemGenerico(r)
            assertFalse("resto imortal: ${r.context}",
                r.context?.pendingRequest == resto)
        }
        // B4 template + resto: troca substantiva
        // mata os dois (template suspenso, resto fora).
        run {
            val gw = FakeGateway()
            val resto = "recomenda 4 da biblioteca " +
                "e 4 do anilist"
            val session = loteSession(gw,
                ReiConversationContext(
                    intent = "community",
                    pendingSlot = "communityTitle",
                    pendingSlotRequest =
                        "qual a nota de __titulo__ e " +
                            "reviews de __titulo__",
                    pendingRequest = resto))
            val (r, _) = turn(gw,
                "reviews do primeiro episódio " +
                    "de frieren", session)
            assertSemGenerico(r)
            assertFalse("resto imortal: ${r.context}",
                r.context?.pendingRequest == resto)
            assertEquals(null,
                r.context?.pendingSlotRequest)
        }
        // B5 temporada nao vaza pro outro titulo e
        // nota carrega a temporada dela.
        run {
            val gw = FakeGateway()
            val r = ask(gw,
                "nota de frieren s2 e reviews " +
                    "de naruto")
            assertSemTravei("B5 vazamento", r)
            assertTrue("nota frieren: ${gw.calls}",
                gw.calls.any { it == "nota:frieren" })
            assertTrue("reviews naruto: ${gw.calls}",
                gw.calls.any {
                    it == "reviews:naruto"
                })
            assertTrue("nota com temporada: ${r.text}",
                r.text.contains(
                    "temporada que você pediu"))
            assertFalse("reviews sem temporada " +
                "herdada: ${r.text}",
                r.text.contains(
                    "reviews do AniList são da entrada"))
        }
        println("HARNESS O-juiz-B1-B5 PASS")
    }


    // pAY rodada 4: alias jjk/aot + entrada
    // temporada/parte, sem ingles, misto formatos
    // (depois/genero compartilhado), pilha de listas.
    @Test
    fun `P alias sem ingles misto formatos pilha`() {
        run { // E07 alias + s2 entrada
            val gw = FakeGateway()
            val r = ask(gw, "jjk s2 nota e review rapidin")
            assertSemGenerico(r)
            assertTrue("jjk resolve: ${gw.calls}",
                gw.calls.any {
                    it.startsWith("nota:jujutsu kaisen")
                } && gw.calls.any {
                    it.startsWith("reviews:jujutsu kaisen")
                })
            assertFalse("sem alias cru: ${gw.calls}",
                gw.calls.any { it.contains("jjk") })
        }
        run { // E09 aot final parte 2 entrada
            val gw = FakeGateway()
            val r = ask(gw,
                "aot final parte 2 o povo gostou?")
            assertSemGenerico(r)
            assertTrue("aot entrada: ${gw.calls}",
                gw.calls.any {
                    it.contains(
                        "attack on titan final season " +
                            "part 2")
                })
            assertFalse("sem aot cru: ${gw.calls}",
                gw.calls.any {
                    it.contains(":aot") ||
                        it.contains(" aot")
                })
        }
        run { // C09/E3 sem ingles nao cola cru
            val gw = FakeGateway().apply {
                reviewSummary =
                    "the ending song hits different"
                reviewTranslated = false
            }
            val r = ask(gw,
                "me resume as reviews de frieren " +
                    "sem ingles")
            assertSemGenerico(r)
            assertFalse("ingles cru: ${r.text}",
                r.text.contains("ending song", true))
            assertTrue("declara: ${r.text}",
                r.text.contains("sem inglês", true) ||
                    r.text.contains("traduzida", true))
        }
        run { // B6 misto com depois + genero na metade
            val gw = FakeGateway()
            val r = ask(gw,
                "recomenda 2 da biblioteca de drama, " +
                    "depois 2 de fora")
            assertSemGenerico(r)
            assertTrue("duas fontes: ${gw.calls}",
                gw.calls.any {
                    it.startsWith("recomendarLocal")
                } && gw.calls.any {
                    it.startsWith("recomendarAniList")
                })
            assertEquals("4 cards: ${r.text}",
                4, r.cards.size)
        }
        run { // C5 genero compartilhado no fim
            val gw = FakeGateway()
            val r = ask(gw,
                "recomenda 2 da biblioteca e 2 de " +
                    "fora, todos de drama")
            assertSemGenerico(r)
            assertTrue("duas fontes: ${gw.calls}",
                gw.calls.any {
                    it.startsWith("recomendarLocal")
                } && gw.calls.any {
                    it.startsWith("recomendarAniList")
                })
            assertEquals(4, r.cards.size)
        }
        run { // A12/T6 pilha: lista antiga apos desvio
            val gw = FakeGateway()
            var session = ReiIaSession()
            val (r1, s1) = turn(gw,
                "recomenda 3 de romance da biblioteca",
                session); session = s1
            val alvo = r1.cards[1].title
            val (r2, s2) = turn(gw,
                "recomenda 3 de comedia de fora",
                session); session = s2
            assertTrue("pilha gravada",
                !r2.context?.listStack.isNullOrBlank())
            val (r3, _) = turn(gw,
                "o segundo da lista de romance",
                session)
            assertSemGenerico(r3)
            assertEquals("segundo da antiga",
                alvo, r3.cards.single().title)
            assertTrue("nomeia: ${r3.text}",
                r3.text.contains(alvo, true))
            // Store roundtrip da pilha.
            val app = RuntimeEnvironment
                .getApplication()
            runBlocking {
                ReiIaStore(app).clearAll()
                ReiIaStore(app).save(ReiIaState(
                    messages = emptyList(),
                    context = r2.context!!))
            }
            val loaded = runBlocking {
                ReiIaStore(app).load() }
            assertEquals(r2.context?.listStack,
                loaded.context.listStack)
        }
        println("HARNESS P-rodada4 PASS")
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
