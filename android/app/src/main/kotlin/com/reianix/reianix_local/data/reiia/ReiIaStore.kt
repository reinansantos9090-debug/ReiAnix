package com.reianix.reianix_local.data.reiia

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class ReiIaSettings(
    val personality: ReiIaPersonality = ReiIaPersonality.AMIGAVEL,
    // Memória sempre ativada (decisão do Reinan): sem switch.
    val memoryEnabled: Boolean = true,
    val transparencySeen: Boolean = false,
)

data class ReiConversation(
    val id: String = UUID.randomUUID().toString(),
    val messages: List<ReiIaMessage> = emptyList(),
    val context: ReiConversationContext = ReiConversationContext(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class ReiIaState(
    val messages: List<ReiIaMessage> = emptyList(),
    val memories: List<String> = emptyList(),
    val settings: ReiIaSettings = ReiIaSettings(),
    val context: ReiConversationContext = ReiConversationContext(),
    /** Conversas anteriores (histórico) + ativa; messages/context = ativa. */
    val conversations: List<ReiConversation> = emptyList(),
    val activeConversationId: String = "",
)

/**
 * Persistência própria da assistente: arquivo JSON atômico em filesDir, fora
 * do schema v29 (juiz §5.2). Conversas com teto e poda (nova conversa,
 * histórico, apagar conversa). Memória sempre ativada; fato só entra com
 * confirmação do usuário (Guardar/Não guardar).
 */
class ReiIaStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "reiia/rei_ia_state_v1.json")
    private val mutex = sharedMutex


    suspend fun load(): ReiIaState = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (!file.isFile) return@withLock ReiIaState()
                // Teto de seguranca contra arquivo
                // corrompido/inflado: quarentena
                // recuperavel, nunca truncar/apagar.
                if (file.length() > MAX_STATE_BYTES) {
                    quarantine(file)
                    return@withLock ReiIaState()
                }
                val root = JSONObject(file.readText())
                val convArray0 = root.optJSONArray("conversations")
                // Com conversas, raiz duplicada nao
                // parseia de novo (ativa vem de la).
                val messages = if (
                    convArray0 == null || convArray0.length() == 0
                ) {
                    parseMessages(root.optJSONArray("messages"))
                } else {
                    emptyList()
                }
                val memories = mutableListOf<String>()
                val memoryArray = root.optJSONArray("memories") ?: JSONArray()
                for (i in 0 until minOf(
                    memoryArray.length(), MAX_MEMORIES,
                )) {
                    memoryArray.optString(i).take(200)
                        .takeIf { it.isNotBlank() }
                        ?.let { memories += it }
                }
                val settingsJson = root.optJSONObject("settings") ?: JSONObject()
                val legacyContext = parseContext(root.optJSONObject("context"))
                val conversations = mutableListOf<ReiConversation>()
                val convArray = convArray0 ?: JSONArray()
                // Teto durante o parse: ultimas 50,
                // garantindo a ativa mesmo se antiga.
                val activeRaw = root.optString(
                    "activeConversationId",
                )
                val indices = (maxOf(
                    0, convArray.length() - MAX_CONVERSATIONS,
                ) until convArray.length()).toMutableSet()
                for (i in 0 until convArray.length()) {
                    if (convArray.optJSONObject(i)
                            ?.optString("id") == activeRaw
                    ) {
                        indices += i
                    }
                }
                for (i in indices.sorted()) {
                    val conv = convArray.optJSONObject(i) ?: continue
                    conversations += ReiConversation(
                        id = conv.optString("id").ifBlank { UUID.randomUUID().toString() },
                        messages = parseMessages(conv.optJSONArray("messages")),
                        context = parseContext(conv.optJSONObject("context")),
                        updatedAtMs = conv.optLong("updatedAt", 0L),
                    )
                }
                // Migração: arquivo antigo (conversa única) vira conversa ativa.
                if (conversations.isEmpty()) {
                    conversations += ReiConversation(
                        messages = messages.takeLast(MAX_MESSAGES),
                        context = legacyContext,
                    )
                }
                val seenConv = mutableSetOf<String>()
                val deduped = conversations.map { c ->
                    if (seenConv.add(c.id)) c
                    else c.copy(
                        id = UUID.randomUUID().toString(),
                    )
                }
                conversations.clear()
                conversations.addAll(deduped)
                val activeId = activeRaw
                    .takeIf { id -> conversations.any { it.id == id } }
                    ?: conversations.last().id
                val active = conversations.first { it.id == activeId }
                ReiIaState(
                    messages = active.messages.takeLast(MAX_MESSAGES),
                    memories = memories.take(MAX_MEMORIES),
                    settings = ReiIaSettings(
                        personality = ReiIaPersonality.fromId(settingsJson.optString("personality")),
                        memoryEnabled = true,
                        transparencySeen = settingsJson.optBoolean("transparencySeen", false),
                    ),
                    context = active.context,
                    conversations = (
                        conversations.filter {
                            it.id != activeId
                        }.takeLast(MAX_CONVERSATIONS - 1) +
                            active
                        ),
                    activeConversationId = activeId,
                )
            }.getOrElse {
                // Ilegivel: quarentena unica antes de
                // qualquer save sobrescrever em silencio.
                runCatching { quarantine(file) }
                ReiIaState()
            }
        }
    }

    private fun quarantine(f: File) {
        if (!f.isFile) return
        val bak = File(
            f.parentFile,
            f.name + ".bak-" + System.currentTimeMillis(),
        )
        if (!f.renameTo(bak)) f.copyTo(bak)
    }

    suspend fun save(state: ReiIaState) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val root = JSONObject()
                    root.put("context", contextJson(state.context))
                    // Ativa so em conversations: raiz
                    // duplicada inflava arquivo e parse.
                    root.put("messages", JSONArray())
                    // Conversas (histórico + ativa sincronizada com messages).
                    val activeId = state.activeConversationId.ifBlank { UUID.randomUUID().toString() }
                    val synced = state.conversations
                        .filter { it.id != activeId }
                        .plus(
                            ReiConversation(
                                id = activeId,
                                messages = state.messages.takeLast(MAX_MESSAGES),
                                context = state.context,
                                updatedAtMs = System.currentTimeMillis(),
                            ),
                        )
                        .takeLast(MAX_CONVERSATIONS)
                    val convArray = JSONArray()
                    synced.forEach { conv ->
                        convArray.put(
                            JSONObject()
                                .put("id", conv.id)
                                .put("updatedAt", conv.updatedAtMs)
                                .put("context", contextJson(conv.context))
                                .put("messages", messagesJson(conv.messages)),
                        )
                    }
                    root.put("conversations", convArray)
                    root.put("activeConversationId", activeId)
                    root.put("memories", JSONArray(state.memories.take(MAX_MEMORIES).map { it.take(200) }))
                    root.put(
                        "settings",
                        JSONObject()
                            .put("personality", state.settings.personality.id)
                            .put("memoryEnabled", true)
                            .put("transparencySeen", state.settings.transparencySeen),
                    )
                    file.parentFile?.mkdirs()
                    val json = root.toString()
                    val temp = File(file.parentFile, file.name + ".tmp")
                    temp.writeText(json)
                    if (!temp.renameTo(file)) {
                        file.writeText(json)
                        temp.delete()
                    }
                }
            }
        }
    }

    /** Apagar tudo da Rei IA: histórico + memória + consentimentos, de verdade. */
    suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    file.delete()
                    File(file.parentFile, file.name + ".tmp").delete()
                    // Apagar tudo apaga quarentenas tambem.
                    file.parentFile?.listFiles()
                        ?.filter { it.name.startsWith(file.name + ".bak") }
                        ?.forEach { it.delete() }
                }
            }
        }
    }

    private fun parseLinkBoxes(array: JSONArray?): List<ReiLinkBox> {
        if (array == null) return emptyList()
        val out = mutableListOf<ReiLinkBox>()
        for (i in 0 until minOf(array.length(), 8)) {
            val o = array.optJSONObject(i) ?: continue
            val url = o.optString("u")
            // So URL publica AniList volta do historico.
            if (!url.startsWith("https://anilist.co/")) continue
            out += ReiLinkBox(o.optString("t"), o.optString("s").ifBlank { null }, url)
        }
        return out
    }

    private fun parseMessages(array: JSONArray?): List<ReiIaMessage> {
        if (array == null) return emptyList()
        val messages = mutableListOf<ReiIaMessage>()
        for (i in maxOf(0, array.length() - MAX_MESSAGES)
            until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            messages += ReiIaMessage(
                id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                fromUser = item.optBoolean("fromUser"),
                text = item.optString("text").take(4000),
                sourceLabel = item.optString("source").ifBlank { null },
                originLabel = item.optString("origin").ifBlank { null },
                cards = parseCards(item.optJSONArray("cards")),
                chips = parseStrings(item.optJSONArray("chips")),
                linkBoxes = parseLinkBoxes(item.optJSONArray("linkBoxes")),
                createdAtMs = item.optLong("at", 0L),
                memoryProposal = item.optString("memoryProposal").ifBlank { null },
            )
        }
        // IDs duplicados no historico derrubam a
        // LazyColumn (key repetida): desduplica na
        // leitura, preservando ordem e conteudo.
        val seen = mutableSetOf<String>()
        return messages.takeLast(MAX_MESSAGES).map { m ->
            if (seen.add(m.id)) m
            else m.copy(
                id = UUID.randomUUID().toString(),
            ).also { seen.add(it.id) }
        }
    }

    private fun messagesJson(list: List<ReiIaMessage>): JSONArray {
        val array = JSONArray()
        list.takeLast(MAX_MESSAGES).forEach { message ->
            val item = JSONObject()
                .put("id", message.id)
                .put("fromUser", message.fromUser)
                .put("text", message.text.take(4000))
                .put("source", message.sourceLabel ?: "")
                .put("origin", message.originLabel ?: "")
                .put("at", message.createdAtMs)
                .put("memoryProposal", message.memoryProposal?.take(200) ?: "")
                .put("chips", JSONArray(message.chips.take(6).map { it.take(120) }))
                .put("linkBoxes", JSONArray(message.linkBoxes.take(8).map { JSONObject().put("t", it.title.take(160)).put("s", it.subtitle?.take(80) ?: "").put("u", it.url.take(200)) }))
            val cards = JSONArray()
            message.cards.take(REI_MAX_CARDS).forEach { card ->
                cards.put(
                    JSONObject()
                        .put("animeId", card.animeId)
                        .put("title", card.title)
                        .put("detail", card.detail ?: "")
                        .put("favorite", card.favorite)
                        .put("year", card.year ?: 0)
                        .put("genres", JSONArray(card.genres.take(6)))
                        .put("scoreLabel", card.scoreLabel ?: "")
                        .put("progress", card.progressFraction?.toDouble() ?: -1.0)
                        .put("coverPath", card.coverPath ?: "")
                        .put("aniListId", card.aniListId ?: 0)
                        .put("coverUrl", card.coverUrl ?: ""),
                )
            }
            item.put("cards", cards)
            array.put(item)
        }
        return array
    }

    private fun contextJson(c: ReiConversationContext): JSONObject = JSONObject()
        .put("intent", c.intent ?: "").put("source", c.source ?: "")
        .put("genre", c.genre ?: "").put("seedTitle", c.seedTitle?.take(80) ?: "")
        .put("shortOnly", c.shortOnly).put("longOnly", c.longOnly)
        .put("trending", c.trending)
        .put("preferredQuantity", c.preferredQuantity ?: 0)
        .put("lastQuantity", c.lastQuantity ?: 0)
        .put("pendingQuantity", c.pendingQuantity ?: 0)
        .put("shownAniListIds", JSONArray(c.shownAniListIds.takeLast(64)))
        .put("shownLocalIds", JSONArray(c.shownLocalIds.takeLast(64)))
        .put("avoidGenres", JSONArray(c.avoidGenres.take(8)))
        .put("communityKind", c.communityKind ?: "")
        .put("communityTitle", c.communityTitle?.take(80) ?: "")
        .put("communityAniListId", c.communityAniListId ?: 0)
        .put("communityEpisode", c.communityEpisode ?: 0)
        .put("communityShown", c.communityShown.coerceIn(0, 40))
        .put("communityGeneral", c.communityGeneral)
        .put("pendingSlot", c.pendingSlot ?: "")
        .put("lastAttemptedTitle", c.lastAttemptedTitle?.take(80) ?: "")
        .put("fallbackStreak", c.fallbackStreak.coerceIn(0, 9))
        .put("pendingRequest", c.pendingRequest?.take(1000) ?: "")
        // pAW: store slot request — template/
        // expandido sobrevive fechar/reabrir
        // junto do pendingSlot e do resto.
        .put("pendingSlotRequest",
            c.pendingSlotRequest?.take(1000) ?: "")
        // pAX: store oferta/suspensa/pares — sim
        // tipado, desvio e "mais" de pares
        // sobrevivem fechar/reabrir.
        .put("pendingOffer", c.pendingOffer?.take(80) ?: "")
        .put("pendingOfferQty", c.pendingOfferQty ?: 0)
        .put("suspendedRequest",
            c.suspendedRequest?.take(1000) ?: "")
        .put("lastPairs", c.lastPairs?.take(300) ?: "")
        .put("listStack", c.listStack?.take(2000) ?: "")
        .put("pendingListChoice",
            c.pendingListChoice?.take(40) ?: "")
        .put("excludeShownNext", c.excludeShownNext)
        .put("language", c.language ?: "")
        // pAQ: store foco — foco/candidatos
        // sobrevivem fechar/reabrir (Bug3).
        .put("focusAnimeId", c.focusAnimeId ?: 0)
        .put("focusTitle", c.focusTitle?.take(80) ?: "")
        .put("pendingCandidates", cardsJson(c.pendingCandidates))

    private fun parseContext(json: JSONObject?): ReiConversationContext {
        if (json == null) return ReiConversationContext()
        fun qty(key: String) = json.optInt(key, 0).takeIf { it in 1..REI_MAX_CARDS }
        val genres = setOf("Action","Adventure","Comedy","Drama","Fantasy","Horror","Music","Mystery","Psychological","Romance","Sci-Fi","Slice of Life","Sports","Supernatural","Thriller")
        return ReiConversationContext(
            intent = json.optString("intent").takeIf { it in setOf("limit","recommend","community") },
            source = json.optString("source").takeIf { it in setOf("anilist","library") },
            genre = json.optString("genre").takeIf { it in genres },
            seedTitle = json.optString("seedTitle").take(80).ifBlank { null },
            shortOnly = json.optBoolean("shortOnly"),
            longOnly = json.optBoolean("longOnly"),
            trending = json.optBoolean("trending"),
            preferredQuantity = qty("preferredQuantity"),
            lastQuantity = qty("lastQuantity"),
            pendingQuantity = qty("pendingQuantity"),
            shownAniListIds = parseStrings(json.optJSONArray("shownAniListIds")).mapNotNull { it.toIntOrNull() }.takeLast(64),
            shownLocalIds = parseStrings(json.optJSONArray("shownLocalIds")).mapNotNull { it.toLongOrNull() }.takeLast(64),
            avoidGenres = parseStrings(json.optJSONArray("avoidGenres")).filter { it in genres }.take(8),
            communityKind = json.optString("communityKind")
                .takeIf { it in setOf("nota", "review", "forum", "feed", "episodio", "geral", "comentarios") },
            communityTitle = json.optString("communityTitle").take(80).ifBlank { null },
            communityAniListId = json.optInt("communityAniListId", 0).takeIf { it > 0 },
            communityEpisode = json.optInt("communityEpisode", 0).takeIf { it in 1..5000 },
            communityShown = json.optInt("communityShown", 0).coerceIn(0, 40),
            communityGeneral = json.optBoolean("communityGeneral"),
            pendingSlot = json.optString("pendingSlot")
                .takeIf { it in setOf("communityTitle", "title", "genre", "episode", "titleOrGenre") },
            lastAttemptedTitle = json.optString("lastAttemptedTitle").take(80).ifBlank { null },
            fallbackStreak = json.optInt("fallbackStreak", 0).coerceIn(0, 9),
            pendingRequest = json.optString("pendingRequest").take(1000)
                .ifBlank { null }?.takeUnless { looksSensitive(it) },
            pendingSlotRequest =
                json.optString("pendingSlotRequest").take(1000)
                    .ifBlank { null }
                    ?.takeUnless { looksSensitive(it) },
            pendingOffer = json.optString("pendingOffer")
                .take(80).ifBlank { null }?.takeIf {
                    it == "complete" || it == "retry" ||
                        it.startsWith("community:")
                },
            pendingOfferQty = qty("pendingOfferQty"),
            suspendedRequest =
                json.optString("suspendedRequest").take(1000)
                    .ifBlank { null }
                    ?.takeUnless { looksSensitive(it) },
            lastPairs = json.optString("lastPairs").take(300)
                .ifBlank { null }
                ?.takeUnless { looksSensitive(it) },
            listStack = json.optString("listStack")
                .take(2000).ifBlank { null }
                ?.takeUnless { looksSensitive(it) },
            pendingListChoice = json
                .optString("pendingListChoice")
                .takeIf {
                    Regex("^[a-z]+\\|[0-7]$")
                        .matches(it)
                },
            excludeShownNext = json.optBoolean("excludeShownNext"),
            language = json.optString("language").takeIf { it in setOf("pt", "en") },
            // pAQ: parse foco — reabrir restaura
            // alvo/candidatos (Bug3).
            focusAnimeId = json.optLong("focusAnimeId", 0).takeIf { it > 0 },
            focusTitle = json.optString("focusTitle").take(80).ifBlank { null },
            pendingCandidates = parseCards(
                json.optJSONArray("pendingCandidates"),
            ).take(REI_MAX_CARDS),
        )
    }

    // pAQ: cardsJson — candidatos pendentes
    // no mesmo formato dos cards da conversa.
    private fun cardsJson(cards: List<AiAnimeCard>): JSONArray {
        val array = JSONArray()
        cards.take(REI_MAX_CARDS).forEach { card ->
            array.put(
                JSONObject()
                    .put("animeId", card.animeId)
                    .put("title", card.title)
                    .put("detail", card.detail ?: "")
                    .put("favorite", card.favorite)
                    .put("year", card.year ?: 0)
                    .put("genres", JSONArray(card.genres.take(6)))
                    .put("scoreLabel", card.scoreLabel ?: "")
                    .put("progress", card.progressFraction?.toDouble() ?: -1.0)
                    .put("coverPath", card.coverPath ?: "")
                    .put("aniListId", card.aniListId ?: 0)
                    .put("coverUrl", card.coverUrl ?: ""),
            )
        }
        return array
    }

    private fun parseCards(array: JSONArray?): List<AiAnimeCard> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until minOf(
                array.length(), REI_MAX_CARDS,
            )) {
                val item = array.optJSONObject(i) ?: continue
                add(
                    AiAnimeCard(
                        animeId = item.optLong("animeId"),
                        title = item.optString("title").take(160),
                        year = item.optInt("year", 0).takeIf { it > 0 },
                        genres = parseStrings(item.optJSONArray("genres")).take(6),
                        scoreLabel = item.optString("scoreLabel").take(40).ifBlank { null },
                        detail = item.optString("detail").take(500).ifBlank { null },
                        progressFraction = item.optDouble("progress", -1.0)
                            .takeIf { it >= 0.0 }?.toFloat(),
                        favorite = item.optBoolean("favorite"),
                        coverPath = item.optString("coverPath").take(500).ifBlank { null },
                        aniListId = item.optInt("aniListId", 0).takeIf { it > 0 },
                        coverUrl = item.optString("coverUrl").take(500).ifBlank { null },
                    ),
                )
            }
        }
    }

    private fun parseStrings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until minOf(array.length(), 64)) {
                array.optString(i).take(200)
                    .takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }

    companion object {
        // Um lock pro arquivo inteiro: duas telas do
        // Rei nao gravam o mesmo tmp ao mesmo tempo.
        private val sharedMutex = Mutex()
        const val MAX_MESSAGES = 200
        const val MAX_CONVERSATIONS = 50
        const val MAX_MEMORIES = 50
        // Acima do maximo legitimo dos tetos; so
        // arquivo corrompido/inflado bate aqui.
        const val MAX_STATE_BYTES = 96L * 1024 * 1024

        /** Filtro de dado sensível em código: nunca guardar segredo/documento. */
        fun looksSensitive(text: String): Boolean {
            val normalized = AiLibraryGateway.normalize(text)
            if (Regex("""\b(sk|ghp|github_pat|xox[baprs])[-_a-z0-9]{8,}""").containsMatchIn(text.lowercase())) return true
            if (Regex("""\b\d{3}\.?\d{3}\.?\d{3}-?\d{2}\b""").containsMatchIn(text)) return true
            if (Regex("""\b\d{4}[\s-]?\d{4}[\s-]?\d{4}[\s-]?\d{4}\b""").containsMatchIn(text)) return true
            return listOf("senha", "password", "token", "chave de api", "cartao de credito", "cpf")
                .any { it in normalized }
        }
    }
}
