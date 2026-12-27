package com.reianix.reianix_local.data.reiia

import android.content.Context
import java.text.Normalizer
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Hibrido local leve de intencao/parafrase: BM25 de
 * palavras + vetor esparso TF-IDF palavra/char-ngram
 * sobre as licoes Llama ja embarcadas e prototipos
 * curados pequenos por intencao, agregados por
 * intencao, com margem top1-top2 para clarificacao.
 *
 * Sem API, sem chave e sem asset grande: reusa
 * assets/rei/licoes-*.txt (~0,5 MB). O embedding denso
 * de 7 MB foi removido em 2026-12-27 por ordem do
 * Reinan; online quem controla a pergunta geral e o
 * Kilo, offline este hibrido esparso ajuda o Rei
 * local. Regras deterministicas continuam validando
 * fonte, negacao, contexto e dados do app.
 */
object ReiParaphraseHybrid {
    data class Result(
        val intent: ReiIntent,
        val score: Double,
        val secondIntent: ReiIntent?,
        val secondScore: Double,
    ) {
        val margin: Double get() = score - secondScore
        val isConfident: Boolean
            get() = score >= 0.42 && margin >= 0.03
        val isAmbiguous: Boolean
            get() = score >= 0.38 && margin < 0.03 &&
                secondIntent != null
    }

    private data class Example(
        val intent: ReiIntent,
        val tokens: List<String>,
        val vector: Map<String, Double>,
        val norm: Double,
    )

    @Volatile private var examples: List<Example> = emptyList()
    @Volatile private var idf: Map<String, Double> = emptyMap()
    @Volatile private var avgLen: Double = 1.0

    private val SYNONYMS = mapOf(
        "ver" to "assistir", "maratonar" to "assistir",
        "acompanhar" to "assistir", "olhar" to "assistir",
        "indica" to "recomenda", "sugere" to "recomenda",
        "sugerir" to "recomenda", "indicar" to "recomenda",
        "manda" to "recomenda", "separa" to "recomenda",
        "solta" to "recomenda", "joga" to "recomenda",
        "bota" to "recomenda", "passa" to "recomenda",
        "vc" to "voce", "pra" to "para", "pro" to "para",
        "ta" to "esta", "to" to "estou", "tava" to "estava",
        "qro" to "quero", "queria" to "quero",
        "gostaria" to "quero", "preciso" to "quero",
        "fora" to "anilist", "galera" to "comunidade",
        "pessoal" to "comunidade", "povo" to "comunidade",
        "opiniao" to "nota", "avaliacao" to "nota",
        "score" to "nota", "funcoes" to "capacidades",
        "habilidades" to "capacidades",
        "lembrar" to "memoria", "guardar" to "memoria",
        "salvar" to "memoria", "continuar" to "continuacao",
        "retomar" to "continuacao", "voltar" to "continuacao",
        "guarda" to "memoria", "desenrola" to "capacidades",
        "poderes" to "capacidades", "gostando" to "nota",
    )

    // Prototipos curados que antes alimentavam o
    // embedding denso removido. Agora entram uma vez
    // no hibrido esparso: custo de poucos KB no codigo,
    // sem asset de 7 MB, e seguram a rota offline.
    private val PROTOTYPES: Map<ReiIntent, List<String>> =
        mapOf(
            ReiIntent.RECOMENDACAO to listOf(
                "me recomenda um anime",
                "quero assistir algo bom hoje",
                "indica um romance",
                "separa uns animes de acao pra mim",
                "to sem nada pra ver",
            ),
            ReiIntent.COMUNIDADE to listOf(
                "qual a nota da comunidade",
                "o que o pessoal achou desse anime",
                "reviews e opiniao da galera",
                "forum e feed do anilist",
            ),
            ReiIntent.CAPACIDADE to listOf(
                "o que voce consegue fazer",
                "quais sao suas funcoes e poderes",
                "me mostra tudo que voce faz aqui",
                "suas habilidades",
            ),
            ReiIntent.CONTEXTO_CONTINUACAO to listOf(
                "onde eu parei de assistir",
                "quero continuar o episodio que " +
                    "estava vendo",
                "voltar de onde parei",
                "o que eu estava assistindo",
            ),
            ReiIntent.MEMORIA to listOf(
                "guarda que eu gosto de romance",
                "lembra da minha preferencia",
                "salva isso na memoria",
            ),
            ReiIntent.AJUDA_APP to listOf(
                "como adiciono anime na biblioteca",
                "como uso o aplicativo",
                "como baixar episodio no reianix",
                "ajuda com configuracao do app",
            ),
            ReiIntent.FACTUAL to listOf(
                "quantos episodios tem esse anime",
                "quando lanca a proxima temporada",
                "sinopse e generos desse anime",
            ),
            ReiIntent.OPINIAO to listOf(
                "esse anime e bom vale a pena",
                "voce gostou desse anime",
                "sua opiniao sobre esse anime",
            ),
            ReiIntent.SOCIAL to listOf(
                "oi tudo bem", "obrigado tchau",
                "quem e voce",
            ),
            ReiIntent.OUTRO to listOf(
                "qual a previsao do tempo",
                "me conta uma piada de futebol",
                "receita de bolo",
            ),
        )

    fun init(context: Context) {
        if (examples.isNotEmpty()) return
        val lines = mutableListOf<String>()
        for (asset in listOf(
            "rei/licoes-rem-llama.txt",
            "rei/licoes-ram-llama3b.txt",
        )) {
            runCatching {
                context.assets.open(asset)
                    .bufferedReader().useLines {
                        lines += it
                    }
            }
        }
        loadExamples(lines)
    }

    fun loadExamples(lines: List<String>) {
        val parsed = lines.mapNotNull { line ->
            val parts = line.split("|", limit = 2)
            if (parts.size < 2) return@mapNotNull null
            val intent = ReiIntent.values()
                .firstOrNull { it.id == parts[0].trim() }
                ?: return@mapNotNull null
            intent to tokens(parts[1])
        }.filter { it.second.isNotEmpty() } +
            PROTOTYPES.flatMap { (intent, phrases) ->
                phrases.map { intent to tokens(it) }
            }.filter { it.second.isNotEmpty() }
        if (parsed.isEmpty()) return
        val df = mutableMapOf<String, Int>()
        for ((_, toks) in parsed) {
            for (f in features(toks).keys) {
                df[f] = (df[f] ?: 0) + 1
            }
        }
        val n = parsed.size.toDouble()
        idf = df.mapValues { (_, c) ->
            ln(1.0 + (n - c + 0.5) / (c + 0.5)) + 1.0
        }
        avgLen = parsed.sumOf { it.second.size } / n
        examples = parsed.map { (intent, toks) ->
            val vec = vector(toks)
            Example(
                intent, toks, vec,
                sqrt(vec.values.sumOf { it * it }),
            )
        }
    }

    fun isLoaded(): Boolean = examples.isNotEmpty()

    fun classify(raw: String): Result? {
        val exs = examples
        if (exs.isEmpty()) return null
        val qTokens = tokens(raw)
        if (qTokens.isEmpty()) return null
        val qVec = vector(qTokens)
        val qNorm = sqrt(qVec.values.sumOf { it * it })
        if (qNorm == 0.0) return null
        // BM25 palavras + cosseno TF-IDF palavra/char.
        val bm25 = DoubleArray(exs.size)
        val cos = DoubleArray(exs.size)
        val qSet = qTokens.toSet()
        for ((i, ex) in exs.withIndex()) {
            var b = 0.0
            val tf = ex.tokens.groupingBy { it }
                .eachCount()
            for (t in qSet) {
                val f = tf[t] ?: continue
                val idfT = idf["w:$t"] ?: continue
                b += idfT * f * 2.2 /
                    (f + 1.2 * (0.5 + 0.5 *
                        ex.tokens.size / avgLen))
            }
            bm25[i] = b
            if (ex.norm > 0.0) {
                var dot = 0.0
                for ((f, w) in qVec) {
                    val ew = ex.vector[f] ?: continue
                    dot += w * ew
                }
                cos[i] = dot / (qNorm * ex.norm)
            }
        }
        // Fusao BM25 + cosseno TF-IDF, agregacao por
        // intencao (melhor + media top3). RRF puro
        // achatava margem: rank alto sempre ~igual.
        val perIntent = mutableMapOf<
            ReiIntent, MutableList<Double>>()
        for (i in exs.indices) {
            if (bm25[i] <= 0.0 && cos[i] <= 0.0) continue
            val fused = cos[i] +
                0.15 * (bm25[i] / (bm25[i] + 5.0))
            perIntent.getOrPut(exs[i].intent) {
                mutableListOf()
            } += fused
        }
        if (perIntent.isEmpty()) return null
        val aggregated = perIntent.mapValues { (_, v) ->
            val top = v.sortedDescending().take(3)
            top.first() * 0.6 + top.average() * 0.4
        }.entries.sortedByDescending { it.value }
        val top = aggregated.first()
        val second = aggregated.getOrNull(1)
        return Result(
            top.key, top.value,
            second?.key, second?.value ?: 0.0,
        )
    }

    private fun tokens(raw: String): List<String> {
        val norm = Normalizer.normalize(
            raw.lowercase(), Normalizer.Form.NFD,
        ).replace("\\p{M}+".toRegex(), "")
            .replace("[^a-z0-9 ]".toRegex(), " ")
        return norm.split(" ")
            .filter { it.isNotBlank() }
            .map { SYNONYMS[it] ?: it }
    }

    private fun features(
        toks: List<String>,
    ): Map<String, Int> {
        val out = mutableMapOf<String, Int>()
        for (t in toks) {
            out["w:$t"] = (out["w:$t"] ?: 0) + 1
            val padded = " $t "
            for (n in 3..5) {
                if (padded.length < n) continue
                for (i in 0..padded.length - n) {
                    val g = "c:" +
                        padded.substring(i, i + n)
                    out[g] = (out[g] ?: 0) + 1
                }
            }
        }
        for (i in 0 until toks.size - 1) {
            val g = "b:${toks[i]} ${toks[i + 1]}"
            out[g] = (out[g] ?: 0) + 1
        }
        return out
    }

    private fun vector(
        toks: List<String>,
    ): Map<String, Double> =
        features(toks).mapValues { (f, c) ->
            (1.0 + ln(c.toDouble())) *
                (idf[f] ?: 1.0)
        }
}
