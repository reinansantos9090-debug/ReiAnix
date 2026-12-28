package com.reianix.reianix_local.data.reiia

import android.content.Context
import java.text.Normalizer
import kotlin.math.ln

/**
 * Busca de memoria do Rei por relevancia (BM25), em Kotlin
 * puro, sem biblioteca nova.
 *
 * Por que nao SQLite FTS5 aqui: a memoria de fatos do Rei
 * tem teto de 50 fatos (ReiIaStore.MAX_MEMORIES). Indexar
 * 50 textos curtos num banco FTS5 nao ganha nada e ainda
 * depende do SQLite do aparelho ter o modulo FTS5 compilado
 * (nao e garantido em todo Android). BM25 sobre a lista em
 * memoria da o mesmo ranking, sem APK maior, sem schema
 * novo e sem risco de o modulo faltar no celular.
 *
 * Se um dia o corpus pesquisavel crescer (historico inteiro
 * de conversas), ai sim vale reavaliar FTS5 com fallback.
 */
object ReiMemorySearch {

    data class Hit(
        val text: String,
        val index: Int,
        val score: Double,
    )

    private val stopwords = setOf(
        "a", "o", "as", "os", "um", "uma", "uns", "umas",
        "de", "do", "da", "dos", "das", "em", "no", "na",
        "nos", "nas", "por", "para", "pra", "com", "sem",
        "que", "e", "ou", "se", "eu", "voce", "ele", "ela",
        "meu", "minha", "seu", "sua", "isso", "esse", "essa",
        "este", "esta", "ao", "aos", "foi", "ser", "ter",
        "gosta", "gosto", "adoro", "curto", "prefiro",
        "fato", "memoria", "memorias", "guardado", "guardou",
    )

    /** Minusculas, sem acento, so letras/numeros separados. */
    fun tokens(text: String): List<String> {
        val folded = Normalizer.normalize(
            text.lowercase(), Normalizer.Form.NFD,
        ).replace(Regex("\\p{Mn}+"), "")
        return folded.split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 && it !in stopwords }
    }

    private fun fold(text: String): String =
        tokens(text).joinToString(" ")

    /**
     * Ordena [docs] pela relevancia para [query].
     * So devolve documentos com alguma correspondencia
     * (score > 0), do mais relevante para o menos.
     * Termo que e prefixo de palavra do documento (ou o
     * contrario, com 4+ letras) conta com peso menor, para
     * "romantico" achar "romance" sem casar qualquer coisa.
     */
    fun rank(
        query: String,
        docs: List<String>,
        limit: Int = 5,
    ): List<Hit> {
        val queryTerms = tokens(query).distinct()
        if (queryTerms.isEmpty() || docs.isEmpty()) {
            return emptyList()
        }
        val docTokens = docs.map { tokens(it) }
        val avgLen = docTokens
            .map { it.size.coerceAtLeast(1) }
            .average()
            .coerceAtLeast(1.0)
        val n = docs.size.toDouble()
        val idf = queryTerms.associateWith { term ->
            val df = docTokens.count { tokens ->
                tokens.any { matches(term, it) }
            }.toDouble()
            if (df == 0.0) 0.0
            else ln(1.0 + (n - df + 0.5) / (df + 0.5))
        }
        val phrase = fold(query)
        return docs.mapIndexed { index, doc ->
            val tokens = docTokens[index]
            val len = tokens.size.coerceAtLeast(1)
            var score = 0.0
            for (term in queryTerms) {
                val termIdf = idf[term] ?: 0.0
                if (termIdf == 0.0) continue
                var tf = 0.0
                for (token in tokens) {
                    tf += matchWeight(term, token)
                }
                if (tf == 0.0) continue
                val norm = 1.0 - B + B * len / avgLen
                score += termIdf *
                    (tf * (K1 + 1.0)) / (tf + K1 * norm)
            }
            // Frase citada inteira dentro do fato e o
            // sinal mais forte de que e aquele fato.
            if (phrase.length >= 4 &&
                phrase in fold(doc)
            ) {
                score += PHRASE_BONUS
            }
            Hit(doc, index, score)
        }.filter { it.score > 0.0 }
            .sortedWith(
                compareByDescending<Hit> { it.score }
                    .thenBy { it.index },
            )
            .take(limit)
    }

    /**
     * Busca com SQLite FTS5 quando o aparelho tem o
     * modulo; sem modulo, ranking local assume.
     */
    fun rankFts5(
        context: Context,
        query: String,
        docs: List<String>,
        limit: Int = 5,
    ): List<Hit> {
        val indices = ReiIntelligenceLibraries.fts5Search(
            context, query, docs, limit,
        )
        if (indices.isEmpty()) return rank(query, docs, limit)
        return indices.mapIndexed { order, index ->
            Hit(docs[index], index, (limit - order).toDouble())
        }
    }

    /**
     * Melhor fato para apagar pelo conteudo citado, ou
     * null se nao achou / ficou ambiguo. Ambiguidade nao
     * apaga nada: so apaga quando o primeiro e claramente
     * mais relevante que o segundo.
     */
    fun clearWinner(
        query: String,
        docs: List<String>,
    ): Hit? {
        val hits = rank(query, docs, limit = 2)
        val top = hits.firstOrNull() ?: return null
        val second = hits.getOrNull(1) ?: return top
        return if (top.score >= second.score * 1.5) {
            top
        } else {
            null
        }
    }

    /** 1.0 exato; variante pesa pelo prefixo comum. */
    private fun matchWeight(
        term: String,
        token: String,
    ): Double {
        if (term == token) return 1.0
        if (!matches(term, token)) return 0.0
        val shorter = minOf(term.length, token.length)
        val common = term.commonPrefixWith(token).length
        return 0.6 * common / shorter
    }

    private fun matches(term: String, token: String): Boolean {
        if (term == token) return true
        val shorter = minOf(term.length, token.length)
        if (shorter < 4) return false
        if (token.startsWith(term) ||
            term.startsWith(token)
        ) {
            return true
        }
        // Variante da mesma palavra (romantico x
        // romantica): prefixo comum longo, resto curto.
        val common = term.commonPrefixWith(token).length
        return common >= 5 && common >= shorter - 2
    }

    private const val K1 = 1.2
    private const val B = 0.75
    private const val PHRASE_BONUS = 2.0
}

