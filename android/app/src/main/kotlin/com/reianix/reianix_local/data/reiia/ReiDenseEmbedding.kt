package com.reianix.reianix_local.data.reiia

import android.content.Context
import java.text.Normalizer
import kotlin.math.sqrt

/**
 * Embedding denso estatico (Kai Fase 2): derivado
 * podado de sentence-transformers/
 * static-similarity-mrl-multilingual-v1 (Apache-2.0),
 * truncado MRL 128d + int8, vocabulario podado para
 * tokens latinos/ascii (56.056 x 128 = 7.175.168 B).
 * Lookup + media + normalizacao, sem runtime neural,
 * sem ML Kit, sem API. Prototipos curados por
 * intencao (licoes brutas tem ruido de rotulo: denso
 * sobre licoes mediu 1/10, prototipos 9/10 no mesmo
 * held-out de parafrase da Fase 1, que fez 6/10).
 */
object ReiDenseEmbedding {
    private const val DIM = 128
    @Volatile private var vocab: Map<String, Int> =
        emptyMap()
    @Volatile private var matrix: ByteArray? = null
    @Volatile private var prototypes:
        Map<ReiIntent, List<FloatArray>> = emptyMap()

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
        if (matrix != null) return
        runCatching {
            val words = context.assets
                .open("reiia/dense_vocab.txt")
                .bufferedReader().readLines()
            val bytes = context.assets
                .open("reiia/dense_int8.bin")
                .readBytes()
            if (bytes.size != words.size * DIM) return
            vocab = words.withIndex()
                .associate { (i, w) -> w to i }
            matrix = bytes
            prototypes = PROTOTYPES.mapValues { (_, ps) ->
                ps.mapNotNull { embed(it) }
            }.filterValues { it.isNotEmpty() }
        }
    }

    fun isLoaded(): Boolean =
        matrix != null && prototypes.isNotEmpty()

    /** Melhor cosseno por intencao (prototipos). */
    fun scores(raw: String): Map<ReiIntent, Double> {
        if (!isLoaded()) return emptyMap()
        val q = embed(raw) ?: return emptyMap()
        return prototypes.mapValues { (_, ps) ->
            ps.maxOf { p ->
                var dot = 0.0
                for (i in 0 until DIM) {
                    dot += q[i].toDouble() * p[i]
                }
                dot
            }
        }
    }

    private fun embed(raw: String): FloatArray? {
        val m = matrix ?: return null
        val ids = tokenize(raw)
        if (ids.isEmpty()) return null
        val out = FloatArray(DIM)
        for (id in ids) {
            val base = id * DIM
            for (i in 0 until DIM) {
                out[i] += m[base + i].toFloat()
            }
        }
        var norm = 0.0
        for (v in out) norm += v.toDouble() * v
        norm = sqrt(norm)
        if (norm == 0.0) return null
        for (i in out.indices) {
            out[i] = (out[i] / norm).toFloat()
        }
        return out
    }

    private fun tokenize(raw: String): List<Int> {
        val norm = Normalizer.normalize(
            raw.lowercase(), Normalizer.Form.NFD,
        ).replace("\\p{M}+".toRegex(), "")
        val ids = mutableListOf<Int>()
        for (word in "[a-z0-9]+".toRegex()
            .findAll(norm).map { it.value }) {
            vocab[word]?.let { ids += it; continue }
            var start = 0
            val sub = mutableListOf<Int>()
            var ok = true
            while (start < word.length) {
                var end = word.length
                var found: Int? = null
                while (start < end) {
                    val piece = if (start == 0) {
                        word.substring(start, end)
                    } else {
                        "##" + word.substring(start, end)
                    }
                    found = vocab[piece]
                    if (found != null) break
                    end--
                }
                if (found == null) { ok = false; break }
                sub += found
                start = end
            }
            if (ok) ids += sub
        }
        return ids
    }
}
