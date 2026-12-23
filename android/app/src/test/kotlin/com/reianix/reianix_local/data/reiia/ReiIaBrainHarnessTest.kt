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
            "Review boa do harness", 90, "harness", true)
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
