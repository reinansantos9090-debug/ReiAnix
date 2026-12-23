package com.reianix.reianix_local.data.reiia

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class KnowledgeEntry(
    val id: String, val title: String, val aliases: List<String>,
    val steps: List<String>, val facts: List<String>, val limitations: List<String>,
) {
    /**
     * Curto estilo Nyx: caminho em poucas frases, sem limitações não
     * pedidas. pB: renderCurto fato certo — entrada so-de-fatos
     * devolve o fato que casa os termos da pergunta (tirar/apagar/
     * biblioteca), nao cegamente o primeiro.
     */
    fun renderCurto(question: String = ""): String = buildString {
        val qTokens = AiLibraryGateway.normalize(question)
            .split(" ").filter { it.length >= 4 }
        fun factScore(fact: String): Int {
            val fTokens = AiLibraryGateway.normalize(fact)
                .split(" ").filter { it.isNotBlank() }
            return qTokens.count { qt ->
                fTokens.any { ft ->
                    ft == qt || ft.commonPrefixWith(qt).length >= 3
                }
            }
        }
        val bestFact = facts.maxByOrNull { factScore(it) }
        val bestScore = bestFact?.let { factScore(it) } ?: 0
        if (steps.isNotEmpty()) {
            append(steps.joinToString(" → ")).append(".")
            if (bestFact != null && bestScore >= 3 &&
                qTokens.any {
                    it.startsWith("tir") || it.startsWith("apag") ||
                        it.startsWith("remov") || it.startsWith("exclu")
                }
            ) {
                append(" ").append(bestFact)
            }
        } else if (bestFact != null) {
            append(bestFact)
        }
    }.trim()

    fun render(): String = buildString {
        if (steps.isNotEmpty()) {
            append(title).append(":\n")
            steps.forEachIndexed { index, step -> append(index + 1).append(". ").append(step).append("\n") }
        }
        facts.forEach { append(it).append("\n") }
        limitations.forEach { append(it).append("\n") }
    }.trim()
}

/**
 * Base de conhecimento JSON versionada em assets (juiz §5.1). Parse preguiçoso
 * com org.json; falha degrada para "não sei", nunca quebra o app.
 * Recuperação lexical com limiar: abaixo dele, nenhuma entrada é injetada.
 */
class ReiIaKnowledge(private val context: Context) {
    @Volatile private var cache: List<KnowledgeEntry>? = null

    suspend fun entries(): List<KnowledgeEntry> {
        cache?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
                val root = JSONObject(text)
                val array = root.optJSONArray("entries") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until array.length()) {
                        val item = array.optJSONObject(i) ?: continue
                        if (item.optString("status") != "verified") continue
                        add(
                            KnowledgeEntry(
                                id = item.optString("id"),
                                title = item.optString("title"),
                                aliases = strings(item, "aliases"),
                                steps = strings(item, "steps"),
                                facts = strings(item, "facts"),
                                limitations = strings(item, "limitations"),
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
        cache = loaded
        return loaded
    }

    /** Melhor entrada acima do limiar, ou null (anti-invenção). */
    suspend fun bestFor(normalizedQuestion: String): KnowledgeEntry? {
        if (normalizedQuestion.isBlank()) return null
        var best: KnowledgeEntry? = null
        var bestScore = 0
        for (entry in entries()) {
            var score = 0
            for (alias in entry.aliases) {
                val normalizedAlias = AiLibraryGateway.normalize(alias)
                if (normalizedAlias.isBlank()) continue
                if (normalizedQuestion.contains(normalizedAlias)) {
                    score = maxOf(score, 60 + normalizedAlias.length)
                } else {
                    val aliasTokens = normalizedAlias.split(" ").filter { it.length >= 4 }
                    val questionTokens = normalizedQuestion.split(" ").toSet()
                    val hits = aliasTokens.count { it in questionTokens }
                    // Alias com 1 token significativo só vale se ele é o alias
                    // inteiro ("wallpaper"); senão "o que voce faz" colapsa
                    // para "voce" e captura qualquer pergunta com "você".
                    if (aliasTokens.isNotEmpty() && hits == aliasTokens.size &&
                        (aliasTokens.size >= 2 || normalizedAlias.split(" ").size == 1)
                    ) score = maxOf(score, 55)
                }
            }
            val titleTokens = AiLibraryGateway.normalize(entry.title).split(" ")
                .filter { it.length >= 5 }
            val questionTokens = normalizedQuestion.split(" ").toSet()
            score += titleTokens.count { it in questionTokens } * 8
            if (score > bestScore) { bestScore = score; best = entry }
        }
        return if (bestScore >= THRESHOLD) best else null
    }

    private fun strings(item: JSONObject, key: String): List<String> {
        val array = item.optJSONArray(key) ?: return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i).trim()
                if (value.isNotBlank()) add(value)
            }
        }
    }

    companion object {
        const val ASSET = "reiia/knowledge-ptbr-v1.json"
        const val THRESHOLD = 55
    }
}
