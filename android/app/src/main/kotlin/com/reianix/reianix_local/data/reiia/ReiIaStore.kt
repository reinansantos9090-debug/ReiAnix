package com.reianix.reianix_local.data.reiia

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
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
    /**
     * true = so resumo em memoria (titulo+previa); o inteiro
     * fica no disco, volta em loadConversation ao abrir e o
     * save copia o trecho do disco sem apagar nada.
     */
    val truncated: Boolean = false,
    val messageCount: Int = 0,
) {
    val effectiveMessageCount: Int
        get() = maxOf(messageCount, messages.size)
}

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
    private val appContext = context.applicationContext
    private val file = File(context.applicationContext.filesDir, "reiia/rei_ia_state_v1.json")
    private val mutex = sharedMutex


    /**
     * Abertura leve (regressao A15 2026-12-24): parse em
     * streaming com JsonReader, podando DURANTE o parse.
     * Nunca readText+JSONObject do arquivo inteiro, nunca
     * retem as 50 conversas x 200 mensagens: so a ativa vem
     * inteira (ultimas 200); as outras viram resumo
     * titulo+previa e o inteiro fica no disco.
     */
    suspend fun load(): ReiIaState = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                loadLocked()
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                // Arquivo preservado em quarentena (rename,
                // sem copia) e o Rei abre vazio em vez de
                // fechar o app em loop.
                runCatching { quarantine(file) }
                ReiIaState()
            } catch (e: Exception) {
                runCatching { quarantine(file) }
                ReiIaState()
            }
        }
    }

    /** Conversa inteira do disco, so ao abrir do historico. */
    suspend fun loadConversation(
        id: String,
    ): ReiConversation? = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                if (!file.isFile) return@withLock null
                var found: ReiConversation? = null
                streamRoot { reader, name ->
                    if (name == "conversations") {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val parsed = parseConversation(
                                reader, id,
                            )
                            if (parsed.id == id) {
                                found = parsed.full()
                            }
                        }
                        reader.endArray()
                        true
                    } else {
                        false
                    }
                }
                found
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
        }
    }

    private class ParsedConversation(
        val id: String,
        val updatedAtMs: Long,
        val context: ReiConversationContext,
        val messages: List<ReiIaMessage>,
        val count: Int,
        val firstUser: ReiIaMessage?,
        val last: ReiIaMessage?,
    ) {
        fun full(): ReiConversation = ReiConversation(
            id = id,
            messages = messages,
            context = context,
            updatedAtMs = updatedAtMs,
            truncated = false,
            messageCount = count,
        )

        fun summary(): ReiConversation = ReiConversation(
            id = id,
            messages = ReiIaHistoryWindow.summaryMessages(
                firstUser, last,
            ),
            context = ReiConversationContext(),
            updatedAtMs = updatedAtMs,
            truncated = true,
            messageCount = count,
        )
    }

    /** Percorre campos da raiz; handler true = consumiu. */
    private fun streamRoot(
        handler: (JsonReader, String) -> Boolean,
    ) {
        FileInputStream(file).use { input ->
            val reader = JsonReader(
                InputStreamReader(input, Charsets.UTF_8),
            )
            reader.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                if (!handler(reader, name)) {
                    reader.skipValue()
                }
            }
            reader.endObject()
        }
    }

    private fun loadLocked(): ReiIaState {
        if (!file.isFile) return ReiIaState()
        if (file.length() > MAX_STATE_BYTES) {
            quarantine(file)
            return ReiIaState()
        }
        // Passada 1 (streaming): ativa, memorias, settings.
        var activeRaw = ""
        val memories = mutableListOf<String>()
        var personality = ReiIaPersonality.AMIGAVEL
        var transparencySeen = false
        streamRoot { reader, name ->
            when (name) {
                "activeConversationId" -> {
                    activeRaw = nextStringOrSkip(reader)
                    true
                }
                "memories" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        val value = nextStringOrSkip(reader)
                            .take(200)
                        if (value.isNotBlank() &&
                            memories.size < MAX_MEMORIES
                        ) {
                            memories += value
                        }
                    }
                    reader.endArray()
                    true
                }
                "settings" -> {
                    val json = readValue(reader)
                        as? JSONObject
                    personality = ReiIaPersonality.fromId(
                        json?.optString("personality"),
                    )
                    transparencySeen = json?.optBoolean(
                        "transparencySeen", false,
                    ) ?: false
                    true
                }
                else -> false
            }
        }
        // Passada 2: ativa inteira, resto resumo podado
        // durante o parse (deque de 1 conversa por vez).
        var active: ReiConversation? = null
        val summaries = ArrayDeque<ReiConversation>()
        var legacyMessages: List<ReiIaMessage> = emptyList()
        var legacyContext = ReiConversationContext()
        var sawConversations = false
        streamRoot { reader, name ->
            when (name) {
                "conversations" -> {
                    reader.beginArray()
                    while (reader.hasNext()) {
                        sawConversations = true
                        val parsed = parseConversation(
                            reader, activeRaw,
                        )
                        if (parsed.id == activeRaw &&
                            activeRaw.isNotBlank()
                        ) {
                            active = parsed.full()
                        } else {
                            summaries.addLast(
                                parsed.summary(),
                            )
                            while (summaries.size >
                                MAX_CONVERSATIONS - 1
                            ) {
                                summaries.removeFirst()
                            }
                        }
                    }
                    reader.endArray()
                    true
                }
                "messages" -> {
                    // Raiz legada (conversa unica antiga);
                    // arquivo novo grava [] aqui, sem duplicar.
                    legacyMessages = parseMessagesStream(
                        reader,
                    ).first
                    true
                }
                "context" -> {
                    legacyContext = parseContext(
                        readValue(reader) as? JSONObject,
                    )
                    true
                }
                else -> false
            }
        }
        if (!sawConversations) {
            val migrated = ReiConversation(
                messages = legacyMessages
                    .takeLast(MAX_MESSAGES),
                context = legacyContext,
                messageCount = legacyMessages.size,
            )
            return ReiIaState(
                messages = migrated.messages,
                memories = memories,
                settings = ReiIaSettings(
                    personality = personality,
                    memoryEnabled = true,
                    transparencySeen = transparencySeen,
                ),
                context = legacyContext,
                conversations = listOf(migrated),
                activeConversationId = migrated.id,
            )
        }
        var activeConv = active
        if (activeConv == null) {
            // activeId invalido/ausente: ultima vira ativa,
            // buscando o inteiro dela no disco.
            val lastSummary = summaries.removeLastOrNull()
            activeConv = lastSummary?.let { summary ->
                loadConversationLocked(summary.id)
                    ?: summary.copy(truncated = false)
            } ?: ReiConversation()
        }
        val seen = mutableSetOf(activeConv.id)
        val keptSummaries = summaries.filter {
            seen.add(it.id)
        }.takeLast(MAX_CONVERSATIONS - 1)
        return ReiIaState(
            messages = activeConv.messages
                .takeLast(MAX_MESSAGES),
            memories = memories.take(MAX_MEMORIES),
            settings = ReiIaSettings(
                personality = personality,
                memoryEnabled = true,
                transparencySeen = transparencySeen,
            ),
            context = activeConv.context,
            conversations = keptSummaries + activeConv,
            activeConversationId = activeConv.id,
        )
    }

    private fun loadConversationLocked(
        id: String,
    ): ReiConversation? {
        var found: ReiConversation? = null
        streamRoot { reader, name ->
            if (name == "conversations") {
                reader.beginArray()
                while (reader.hasNext()) {
                    val parsed = parseConversation(
                        reader, id,
                    )
                    if (parsed.id == id) {
                        found = parsed.full()
                    }
                }
                reader.endArray()
                true
            } else {
                false
            }
        }
        return found
    }

    private fun nextStringOrSkip(
        reader: JsonReader,
    ): String = if (reader.peek() == JsonToken.STRING) {
        reader.nextString()
    } else {
        reader.skipValue()
        ""
    }

    /**
     * Uma conversa em streaming. Se o id vem antes das
     * mensagens e nao e a desejada, as mensagens sao puladas
     * (so contagem + titulo/previa via campos baratos nao:
     * skipValue inteiro). Se mensagens vem antes do id, o
     * deque de ultimas 200 e transitorio de 1 conversa e o
     * chamador descarta se for resumo.
     */
    private fun parseConversation(
        reader: JsonReader,
        wantedId: String,
    ): ParsedConversation {
        var id = ""
        var updatedAt = 0L
        var context = ReiConversationContext()
        var messages: List<ReiIaMessage> = emptyList()
        var count = 0
        var firstUser: ReiIaMessage? = null
        var last: ReiIaMessage? = null
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = nextStringOrSkip(reader)
                "updatedAt" -> {
                    updatedAt = if (
                        reader.peek() == JsonToken.NUMBER
                    ) {
                        reader.nextLong()
                    } else {
                        reader.skipValue()
                        0L
                    }
                }
                "context" -> {
                    val json = readValue(reader)
                        as? JSONObject
                    if (id.isBlank() || id == wantedId) {
                        context = parseContext(json)
                    }
                }
                "messages" -> {
                    val summaryOnly = id.isNotBlank() &&
                        id != wantedId
                    if (summaryOnly) {
                        val summary = parseMessagesSummary(
                            reader,
                        )
                        count = summary.count
                        firstUser = summary.firstUser
                        last = summary.last
                    } else {
                        val parsed = parseMessagesStream(
                            reader,
                        )
                        messages = parsed.first
                        count = parsed.second
                        firstUser = messages.firstOrNull {
                            it.fromUser
                        }
                        last = messages.lastOrNull()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        return ParsedConversation(
            id = id.ifBlank {
                UUID.randomUUID().toString()
            },
            updatedAtMs = updatedAt,
            context = context,
            messages = messages,
            count = count,
            firstUser = firstUser,
            last = last,
        )
    }

    private class MessagesSummary(
        val count: Int,
        val firstUser: ReiIaMessage?,
        val last: ReiIaMessage?,
    )

    /**
     * Resumo sem reter cards/caixinhas: le 1 mensagem por vez
     * (subarvore pequena, strings com teto) e guarda so
     * titulo/previa cortados.
     */
    private fun parseMessagesSummary(
        reader: JsonReader,
    ): MessagesSummary {
        var count = 0
        var firstUser: ReiIaMessage? = null
        var last: ReiIaMessage? = null
        reader.beginArray()
        while (reader.hasNext()) {
            val item = readValue(reader) as? JSONObject
            count++
            if (item == null) continue
            val light = ReiIaMessage(
                id = item.optString("id")
                    .ifBlank { "resumo-$count" },
                fromUser = item.optBoolean("fromUser"),
                text = item.optString("text").take(200),
                createdAtMs = item.optLong("at", 0L),
            )
            if (firstUser == null && light.fromUser) {
                firstUser = light
            }
            last = light
        }
        reader.endArray()
        return MessagesSummary(count, firstUser, last)
    }

    /**
     * Mensagens inteiras com poda durante o parse: deque so
     * das ultimas [MAX_MESSAGES], IDs duplicados ganham id
     * novo (key repetida derrubava a LazyColumn).
     * Retorna lista + total visto.
     */
    private fun parseMessagesStream(
        reader: JsonReader,
    ): Pair<List<ReiIaMessage>, Int> {
        val deque = ArrayDeque<ReiIaMessage>()
        var count = 0
        reader.beginArray()
        while (reader.hasNext()) {
            val item = readValue(reader) as? JSONObject
            count++
            if (item == null) continue
            deque.addLast(parseMessage(item))
            while (deque.size > MAX_MESSAGES) {
                deque.removeFirst()
            }
        }
        reader.endArray()
        val seen = mutableSetOf<String>()
        val deduped = deque.map { message ->
            if (seen.add(message.id)) {
                message
            } else {
                message.copy(
                    id = UUID.randomUUID().toString(),
                ).also { seen.add(it.id) }
            }
        }
        return deduped to count
    }

    private fun parseMessage(
        item: JSONObject,
    ): ReiIaMessage = ReiIaHistoryWindow.capMessage(
        ReiIaMessage(
            id = item.optString("id")
                .ifBlank { UUID.randomUUID().toString() },
            fromUser = item.optBoolean("fromUser"),
            text = item.optString("text"),
            sourceLabel = item.optString("source")
                .take(80).ifBlank { null },
            originLabel = item.optString("origin")
                .take(80).ifBlank { null },
            cards = parseCards(item.optJSONArray("cards")),
            chips = parseStrings(item.optJSONArray("chips")),
            linkBoxes = parseLinkBoxes(
                item.optJSONArray("linkBoxes"),
            ),
            createdAtMs = item.optLong("at", 0L),
            memoryProposal = item
                .optString("memoryProposal")
                .ifBlank { null },
            personalizacaoCards = run {
                val arr = item.optJSONArray(
                    "personalizacaoCards",
                )
                if (arr == null) {
                    emptyList()
                } else {
                    (0 until minOf(arr.length(), 6))
                        .mapNotNull { i ->
                            val o = arr
                                .optJSONObject(i)
                                ?: return@mapNotNull null
                            ReiSabeTudo
                                .CardPersonalizacao(
                                    tipo = o.optString(
                                        "tipo",
                                    ),
                                    id = o.optString("id"),
                                    nome = o.optString(
                                        "nome",
                                    ),
                                    imagem = o.optString(
                                        "imagem",
                                    ),
                                ).takeIf {
                                    it.tipo.isNotBlank() &&
                                        it.id.isNotBlank()
                                }
                        }
                }
            },
        ),
    )

    /**
     * Subarvore pequena (1 mensagem/contexto/settings) com
     * tetos: string ate MAX_TEXT (24000), array ate [arrayCap], objeto
     * ate 64 chaves, profundidade ate 12. Nunca o arquivo.
     */
    private fun readValue(
        reader: JsonReader,
        depth: Int = 0,
        arrayCap: Int = 128,
    ): Any? {
        if (depth > 12) {
            reader.skipValue()
            return null
        }
        return when (reader.peek()) {
            JsonToken.BEGIN_OBJECT -> {
                val obj = JSONObject()
                reader.beginObject()
                var keys = 0
                while (reader.hasNext()) {
                    val name = reader.nextName()
                    if (keys < 64) {
                        obj.put(
                            name,
                            readValue(
                                reader, depth + 1,
                                arrayCap,
                            ) ?: JSONObject.NULL,
                        )
                        keys++
                    } else {
                        reader.skipValue()
                    }
                }
                reader.endObject()
                obj
            }
            JsonToken.BEGIN_ARRAY -> {
                val array = JSONArray()
                reader.beginArray()
                var items = 0
                while (reader.hasNext()) {
                    if (items < arrayCap) {
                        array.put(
                            readValue(
                                reader, depth + 1,
                                arrayCap,
                            ) ?: JSONObject.NULL,
                        )
                        items++
                    } else {
                        reader.skipValue()
                    }
                }
                reader.endArray()
                array
            }
            JsonToken.STRING -> reader.nextString()
                .take(ReiIaHistoryWindow.MAX_TEXT)
            JsonToken.NUMBER -> {
                val raw = reader.nextString()
                raw.toLongOrNull()
                    ?: raw.toDoubleOrNull()
                    ?: 0L
            }
            JsonToken.BOOLEAN -> reader.nextBoolean()
            JsonToken.NULL -> {
                reader.nextNull()
                JSONObject.NULL
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    private fun writeValue(
        writer: JsonWriter,
        value: Any?,
    ) {
        when (value) {
            null, JSONObject.NULL -> writer.nullValue()
            is JSONObject -> {
                writer.beginObject()
                val keys = value.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    writer.name(key)
                    writeValue(writer, value.opt(key))
                }
                writer.endObject()
            }
            is JSONArray -> {
                writer.beginArray()
                for (i in 0 until value.length()) {
                    writeValue(writer, value.opt(i))
                }
                writer.endArray()
            }
            is String -> writer.value(value)
            is Boolean -> writer.value(value)
            is Number -> writer.value(value)
            else -> writer.value(value.toString())
        }
    }

    private fun quarantine(f: File) {
        if (!f.isFile) return
        val bak = File(
            f.parentFile,
            f.name + ".bak-" + System.currentTimeMillis(),
        )
        // So rename: copiar arquivo inflado pode estourar.
        f.renameTo(bak)
    }

    /**
     * Save em streaming: escreve o temp campo a campo.
     * Conversa resumida (truncated) e copiada do arquivo
     * atual trecho a trecho (1 conversa por vez), entao
     * abrir leve nunca apaga historico ao salvar. Raiz
     * messages fica [] (sem duplicar a ativa).
     */
    suspend fun save(state: ReiIaState) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    saveLocked(state)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Falha de save nao derruba a conversa.
                } catch (e: OutOfMemoryError) {
                    // Idem: arquivo anterior fica intacto.
                }
            }
        }
        // Snapshot estruturado no DataStore (Serialization
        // + JTokkit), sem mudar o arquivo principal.
        runCatching {
            ReiIntelligenceLibraries.saveSnapshot(
                appContext,
                ReiIntelligenceLibraries.snapshot(
                    state.memories,
                ),
            )
        }
    }

    private fun saveLocked(state: ReiIaState) {
        val activeId = state.activeConversationId
            .ifBlank { UUID.randomUUID().toString() }
        val synced = state.conversations
            .filter { it.id != activeId }
            .plus(
                ReiConversation(
                    id = activeId,
                    messages = state.messages
                        .takeLast(MAX_MESSAGES),
                    context = state.context,
                    updatedAtMs = System.currentTimeMillis(),
                    truncated = false,
                    messageCount = state.messages.size,
                ),
            )
            .takeLast(MAX_CONVERSATIONS)
        val truncatedIds = synced
            .filter { it.truncated }
            .map { it.id }
            .toHashSet()
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        val writtenTruncated = mutableSetOf<String>()
        FileOutputStream(temp).use { output ->
            val writer = JsonWriter(
                OutputStreamWriter(output, Charsets.UTF_8),
            )
            writer.beginObject()
            writer.name("context")
            writeValue(writer, contextJson(state.context))
            writer.name("messages")
            writer.beginArray()
            writer.endArray()
            writer.name("conversations")
            writer.beginArray()
            // Resumidas primeiro, copiadas do disco; inteiras
            // (incl. ativa) depois. Ordem nao muda historico
            // (ordenado por updatedAt) nem a ativa (por id).
            if (truncatedIds.isNotEmpty() && file.isFile) {
                streamRoot { reader, name ->
                    if (name == "conversations") {
                        reader.beginArray()
                        while (reader.hasNext()) {
                            val conv = readValue(
                                reader,
                                arrayCap = 1000,
                            ) as? JSONObject
                            val convId = conv
                                ?.optString("id")
                            if (conv != null &&
                                convId in truncatedIds &&
                                writtenTruncated
                                    .add(convId!!)
                            ) {
                                writeValue(writer, conv)
                            }
                        }
                        reader.endArray()
                        true
                    } else {
                        false
                    }
                }
            }
            synced.forEach { conv ->
                if (conv.truncated &&
                    conv.id in writtenTruncated
                ) {
                    return@forEach
                }
                writer.beginObject()
                writer.name("id").value(conv.id)
                writer.name("updatedAt")
                    .value(conv.updatedAtMs)
                writer.name("context")
                writeValue(writer, contextJson(conv.context))
                writer.name("messages")
                writeValue(
                    writer, messagesJson(conv.messages),
                )
                writer.endObject()
            }
            writer.endArray()
            writer.name("activeConversationId")
                .value(activeId)
            writer.name("memories")
            writeValue(
                writer,
                JSONArray(
                    state.memories.take(MAX_MEMORIES)
                        .map { it.take(200) },
                ),
            )
            writer.name("settings")
            writeValue(
                writer,
                JSONObject()
                    .put(
                        "personality",
                        state.settings.personality.id,
                    )
                    .put("memoryEnabled", true)
                    .put(
                        "transparencySeen",
                        state.settings.transparencySeen,
                    ),
            )
            writer.endObject()
            writer.flush()
        }
        if (!temp.renameTo(file)) {
            FileInputStream(temp).use { input ->
                FileOutputStream(file).use { output ->
                    input.copyTo(output)
                }
            }
            temp.delete()
        }
    }

    /** Apagar tudo da Rei IA: histórico + memória + consentimentos, de verdade. */
    suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                file.delete()
                File(file.parentFile, file.name + ".tmp").delete()
                // Apagar tudo apaga quarentenas tambem.
                file.parentFile?.listFiles()
                    ?.filter { it.name.startsWith(file.name + ".bak") }
                    ?.forEach { it.delete() }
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
            // Teto de titulo/subtitulo na leitura tambem:
            // historico antigo pode ter caixinha gigante.
            out += ReiLinkBox(
                title = o.optString("t"),
                subtitle = o.optString("s").ifBlank { null },
                url = url,
                // Campos da aba interna (frente 5/10); JSON antigo
                // sem eles infere kind/id da URL no cap abaixo.
                kind = runCatching {
                    ReiLinkKind.valueOf(o.optString("k"))
                }.getOrDefault(ReiLinkKind.EXTERNAL),
                itemId = o.optInt("i").takeIf { it > 0 },
                mediaId = o.optInt("m").takeIf { it > 0 },
                mediaTitle = o.optString("mt").ifBlank { null },
                coverUrl = o.optString("c").ifBlank { null },
                scoreLabel = o.optString("sc").ifBlank { null },
            )
        }
        return ReiIaHistoryWindow.capLinkBoxes(out)
    }

    private fun messagesJson(list: List<ReiIaMessage>): JSONArray {
        val array = JSONArray()
        list.takeLast(MAX_MESSAGES).forEach { message ->
            val item = JSONObject()
                .put("id", message.id)
                .put("fromUser", message.fromUser)
                .put("text", message.text.take(ReiIaHistoryWindow.MAX_TEXT))
                .put("source", message.sourceLabel ?: "")
                .put("origin", message.originLabel ?: "")
                .put("at", message.createdAtMs)
                .put("memoryProposal", message.memoryProposal?.take(200) ?: "")
                .put("chips", JSONArray(message.chips.take(6).map { it.take(120) }))
                .put("linkBoxes", JSONArray(ReiIaHistoryWindow.capLinkBoxes(message.linkBoxes).map { box ->
                    JSONObject()
                        .put("t", box.title)
                        .put("s", box.subtitle ?: "")
                        .put("u", box.url)
                        .put("k", box.kind.name)
                        .put("i", box.itemId ?: 0)
                        .put("m", box.mediaId ?: 0)
                        .put("mt", box.mediaTitle ?: "")
                        .put("c", box.coverUrl ?: "")
                        .put("sc", box.scoreLabel ?: "")
                }))
            val cards = JSONArray()
            message.cards.take(REI_MAX_CARDS).forEach { card ->
                cards.put(
                    JSONObject()
                        .put("animeId", card.animeId)
                        .put("title", card.title.take(160))
                        .put("detail", card.detail?.take(500) ?: "")
                        .put("favorite", card.favorite)
                        .put("year", card.year ?: 0)
                        .put("genres", JSONArray(card.genres.take(6)))
                        .put("scoreLabel", card.scoreLabel ?: "")
                        .put("progress", card.progressFraction?.toDouble() ?: -1.0)
                        .put("coverPath", card.coverPath ?: "")
                        .put("aniListId", card.aniListId ?: 0)
                        .put("coverUrl", card.coverUrl ?: "")
                        .put("coverUrls", JSONArray(card.coverUrls.take(3).map { it.take(500) }))
                        .put("episodes", card.episodes ?: 0)
                )
            }
            item.put("cards", cards)
            item.put(
                "personalizacaoCards",
                JSONArray(
                    message.personalizacaoCards
                        .take(6).map { card ->
                            JSONObject()
                                .put("tipo", card.tipo)
                                .put("id", card.id)
                                .put("nome", card.nome)
                                .put(
                                    "imagem",
                                    card.imagem,
                                )
                        },
                ),
            )
            array.put(item)
        }
        return array
    }

    private fun contextJson(c: ReiConversationContext): JSONObject = JSONObject()
        .put("intent", c.intent ?: "").put("source", c.source ?: "")
        .put("genre", c.genre ?: "").put("seedTitle", c.seedTitle?.take(80) ?: "")
        .put("shortOnly", c.shortOnly).put("longOnly", c.longOnly)
        .put("trending", c.trending)
        .put("poucoConhecido", c.poucoConhecido)
        .put("preferredQuantity", c.preferredQuantity ?: 0)
        .put("lastQuantity", c.lastQuantity ?: 0)
        .put("pendingQuantity", c.pendingQuantity ?: 0)
        .put("shownAniListIds", JSONArray(c.shownAniListIds.takeLast(64)))
        .put("shownLocalIds", JSONArray(c.shownLocalIds.takeLast(64)))
        .put("shownTitles", JSONArray(
            c.shownTitles.takeLast(32).map { it.take(80) },
        ))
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
        .put(
            "personalizacaoTipo",
            c.personalizacaoTipo ?: "",
        )
        .put(
            "personalizacaoMostrados",
            JSONArray(
                c.personalizacaoMostrados
                    .takeLast(40),
            ),
        )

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
            poucoConhecido = json.optBoolean("poucoConhecido"),
            preferredQuantity = qty("preferredQuantity"),
            lastQuantity = qty("lastQuantity"),
            pendingQuantity = qty("pendingQuantity"),
            shownAniListIds = parseStrings(json.optJSONArray("shownAniListIds")).mapNotNull { it.toIntOrNull() }.takeLast(64),
            shownLocalIds = parseStrings(json.optJSONArray("shownLocalIds")).mapNotNull { it.toLongOrNull() }.takeLast(64),
            shownTitles = parseStrings(json.optJSONArray("shownTitles"))
                .map { it.take(80).trim() }
                .filter { it.isNotBlank() }
                .distinct().takeLast(32),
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
            personalizacaoTipo = json
                .optString("personalizacaoTipo")
                .ifBlank { null },
            personalizacaoMostrados = parseStrings(
                json.optJSONArray(
                    "personalizacaoMostrados",
                ),
            ).takeLast(40),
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
                    .put("title", card.title.take(160))
                    .put("detail", card.detail?.take(500) ?: "")
                    .put("favorite", card.favorite)
                    .put("year", card.year ?: 0)
                    .put("genres", JSONArray(card.genres.take(6)))
                    .put("scoreLabel", card.scoreLabel ?: "")
                    .put("progress", card.progressFraction?.toDouble() ?: -1.0)
                    .put("coverPath", card.coverPath ?: "")
                    .put("aniListId", card.aniListId ?: 0)
                    .put("coverUrl", card.coverUrl ?: "")
                    .put("coverUrls", JSONArray(card.coverUrls.take(3).map { it.take(500) }))
                    .put("episodes", card.episodes ?: 0)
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
                        // Historico antigo sem o campo: lista vazia, UI usa coverUrl.
                        coverUrls = parseStrings(item.optJSONArray("coverUrls"), maxLen = 500).take(3),
                        episodes = item.optInt("episodes", 0).takeIf { it > 0 },
                    ),
                )
            }
        }
    }

    private fun parseStrings(array: JSONArray?, maxLen: Int = 200): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until minOf(array.length(), 64)) {
                array.optString(i).take(maxLen)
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

