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
    val memoryEnabled: Boolean = false,
    val transparencySeen: Boolean = false,
)

data class ReiIaState(
    val messages: List<ReiIaMessage> = emptyList(),
    val memories: List<String> = emptyList(),
    val settings: ReiIaSettings = ReiIaSettings(),
)

/**
 * Persistência própria da assistente: arquivo JSON atômico em filesDir, fora
 * do schema v29 (juiz §5.2). Uma conversa contínua com teto e poda.
 * Memória desligada por padrão; fato só entra com confirmação do usuário.
 */
class ReiIaStore(context: Context) {
    private val file = File(context.applicationContext.filesDir, "reiia/rei_ia_state_v1.json")
    private val mutex = Mutex()

    suspend fun load(): ReiIaState = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching {
                if (!file.isFile) return@withLock ReiIaState()
                val root = JSONObject(file.readText())
                val messages = mutableListOf<ReiIaMessage>()
                val array = root.optJSONArray("messages") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    messages += ReiIaMessage(
                        id = item.optString("id").ifBlank { UUID.randomUUID().toString() },
                        fromUser = item.optBoolean("fromUser"),
                        text = item.optString("text"),
                        sourceLabel = item.optString("source").ifBlank { null },
                        originLabel = item.optString("origin").ifBlank { null },
                        cards = parseCards(item.optJSONArray("cards")),
                        // Chips e proposta de memória sobrevivem a sair/voltar:
                        // nada de pergunta "Confirma?" órfã sem botões.
                        chips = parseStrings(item.optJSONArray("chips")),
                        createdAtMs = item.optLong("at", 0L),
                        memoryProposal = item.optString("memoryProposal").ifBlank { null },
                    )
                }
                val memories = mutableListOf<String>()
                val memoryArray = root.optJSONArray("memories") ?: JSONArray()
                for (i in 0 until memoryArray.length()) {
                    memoryArray.optString(i).takeIf { it.isNotBlank() }?.let { memories += it }
                }
                val settingsJson = root.optJSONObject("settings") ?: JSONObject()
                ReiIaState(
                    messages = messages.takeLast(MAX_MESSAGES),
                    memories = memories.take(MAX_MEMORIES),
                    settings = ReiIaSettings(
                        personality = ReiIaPersonality.fromId(settingsJson.optString("personality")),
                        memoryEnabled = settingsJson.optBoolean("memoryEnabled", false),
                        transparencySeen = settingsJson.optBoolean("transparencySeen", false),
                    ),
                )
            }.getOrDefault(ReiIaState())
        }
    }

    suspend fun save(state: ReiIaState) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching {
                    val root = JSONObject()
                    val messages = JSONArray()
                    state.messages.takeLast(MAX_MESSAGES).forEach { message ->
                        val item = JSONObject()
                            .put("id", message.id)
                            .put("fromUser", message.fromUser)
                            .put("text", message.text.take(4000))
                            .put("source", message.sourceLabel ?: "")
                            .put("origin", message.originLabel ?: "")
                            .put("at", message.createdAtMs)
                            .put("memoryProposal", message.memoryProposal?.take(200) ?: "")
                            .put("chips", JSONArray(message.chips.take(6).map { it.take(120) }))
                        val cards = JSONArray()
                        message.cards.take(8).forEach { card ->
                            cards.put(
                                JSONObject()
                                    .put("animeId", card.animeId)
                                    .put("title", card.title)
                                    .put("detail", card.detail ?: "")
                                    .put("favorite", card.favorite)
                                    // Histórico preserva capa/ano/gêneros/nota/progresso
                                    // no arquivo próprio da Rei IA (só neste aparelho).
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
                        messages.put(item)
                    }
                    root.put("messages", messages)
                    root.put("memories", JSONArray(state.memories.take(MAX_MEMORIES)))
                    root.put(
                        "settings",
                        JSONObject()
                            .put("personality", state.settings.personality.id)
                            .put("memoryEnabled", state.settings.memoryEnabled)
                            .put("transparencySeen", state.settings.transparencySeen),
                    )
                    file.parentFile?.mkdirs()
                    val temp = File(file.parentFile, file.name + ".tmp")
                    temp.writeText(root.toString())
                    if (!temp.renameTo(file)) {
                        file.writeText(root.toString())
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
                }
            }
        }
    }

    private fun parseCards(array: JSONArray?): List<AiAnimeCard> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                add(
                    AiAnimeCard(
                        animeId = item.optLong("animeId"),
                        title = item.optString("title"),
                        year = item.optInt("year", 0).takeIf { it > 0 },
                        genres = parseStrings(item.optJSONArray("genres")),
                        scoreLabel = item.optString("scoreLabel").ifBlank { null },
                        detail = item.optString("detail").ifBlank { null },
                        progressFraction = item.optDouble("progress", -1.0)
                            .takeIf { it >= 0.0 }?.toFloat(),
                        favorite = item.optBoolean("favorite"),
                        coverPath = item.optString("coverPath").ifBlank { null },
                        aniListId = item.optInt("aniListId", 0).takeIf { it > 0 },
                        coverUrl = item.optString("coverUrl").ifBlank { null },
                    ),
                )
            }
        }
    }

    private fun parseStrings(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                array.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }

    companion object {
        const val MAX_MESSAGES = 200
        const val MAX_MEMORIES = 50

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
