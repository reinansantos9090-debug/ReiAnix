package com.reianix.reianix_local.data.reiia

import android.content.Context
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.Normalizer
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Neural pequeno do Rei (ordem do Reinan 2026-12-25): MLP de
 * roteamento de intencao, 4096 features hashed -> 64 (ReLU) ->
 * 10 intencoes, pesos int8 em asset de 279.758 bytes. Substitui
 * o classificador Naive Bayes e os corpora de 20/50 MB.
 * Held-out (25.960 frases, nunca treinou): 99,83% int8.
 *
 * O neural SO entende/roteia. Fatos continuam AniList/Kitsu/
 * biblioteca e a resposta continua template/card do Brain.
 * Professor offline: Llama 3.1 8B (licenca Llama 3.1 Community,
 * permite destilacao/sintetico), fora do aparelho. Sem ML Kit,
 * sem Gemini, sem modelo grande no app.
 */
enum class ReiIntent(val id: String) {
    RECOMENDACAO("recomendacao"),
    COMUNIDADE("comunidade"),
    CONTEXTO_CONTINUACAO("contexto_continuacao"),
    CAPACIDADE("capacidade"),
    FACTUAL("factual"),
    OPINIAO("opiniao"),
    SOCIAL("social"),
    AJUDA_APP("ajuda_app"),
    MEMORIA("memoria"),
    OUTRO("outro"),
}

data class ReiIntentResult(
    val intent: ReiIntent,
    val confidence: Double,
    val margin: Double,
    val scores: Map<ReiIntent, Double>,
    val coverage: Double = 0.0,
) {
    /** Portao: abaixo dele, regras atuais mandam. Genero solto
     * (1 token) nunca e confiante: forma manda sobre tema. */
    val isConfident: Boolean
        get() = confidence >= ReiNeural.CONFIDENCE_THRESHOLD &&
            margin >= ReiNeural.MARGIN_THRESHOLD &&
            coverage >= ReiNeural.COVERAGE_THRESHOLD
}

object ReiNeural {
    const val CONFIDENCE_THRESHOLD = 0.45
    const val MARGIN_THRESHOLD = 0.15
    const val COVERAGE_THRESHOLD = 0.5
    const val ASSET = "reiia/rei_neural_int8.bin"

    private const val N_FEATURES = 4096
    private const val HIDDEN = 64
    private val LABELS = listOf(
        "ajuda_app", "capacidade", "comunidade",
        "contexto_continuacao", "factual", "memoria",
        "opiniao", "outro", "recomendacao", "social",
    )
    private val SLANG = mapOf(
        "vc" to "voce", "vcs" to "voces", "pra" to "para",
        "pro" to "para", "ta" to "esta", "to" to "estou",
        "tou" to "estou", "pq" to "porque", "tbm" to "tambem",
        "tb" to "tambem", "hj" to "hoje", "agr" to "agora",
        "dps" to "depois", "mt" to "muito", "mto" to "muito",
        "blz" to "beleza", "vlw" to "valeu", "obg" to "obrigado",
        "pfv" to "por favor", "kd" to "cade", "q" to "que",
        "n" to "nao", "nn" to "nao", "eh" to "e",
        "eps" to "episodios", "ep" to "episodio",
        "favs" to "favoritos", "fav" to "favoritos",
        "cel" to "celular",
    )

    @Volatile private var w1: ByteArray? = null
    @Volatile private var w1Scales: FloatArray? = null
    @Volatile private var b1: FloatArray? = null
    @Volatile private var w2: ByteArray? = null
    @Volatile private var w2Scales: FloatArray? = null
    @Volatile private var b2: FloatArray? = null

    val loaded: Boolean get() = w1 != null
    val modelMarker: String
        get() = if (loaded) "neural-int8-pronto" else "neural-sem-pesos"

    private val initStarted =
        java.util.concurrent.atomic.AtomicBoolean(false)

    /** Abertura sem trava: pesos fora da main. */
    fun initAsync(context: Context) {
        if (loaded ||
            !initStarted.compareAndSet(false, true)
        ) return
        val appContext = context.applicationContext
        Thread({
            runCatching { init(appContext) }
            if (!loaded) initStarted.set(false)
        }, "rei-neural-init").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
            start()
        }
    }

    /** Carrega pesos do asset uma vez; falha = regras mandam. */
    fun init(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            runCatching {
                val bytes = context.assets.open(ASSET)
                    .use { it.readBytes() }
                loadBytes(bytes)
            }
        }
    }

    internal fun loadBytes(bytes: ByteArray) {
        val buf = ByteBuffer.wrap(bytes)
            .order(ByteOrder.LITTLE_ENDIAN)
        val magic = ByteArray(8); buf.get(magic)
        require(String(magic, Charsets.US_ASCII)
            .startsWith("REIN1")) { "magic neural invalido" }
        val hlen = buf.int
        buf.position(buf.position() + hlen)
        val w1b = ByteArray(N_FEATURES * HIDDEN); buf.get(w1b)
        val s1 = FloatArray(N_FEATURES) { buf.float }
        val bb1 = FloatArray(HIDDEN) { buf.float }
        val w2b = ByteArray(HIDDEN * LABELS.size); buf.get(w2b)
        val s2 = FloatArray(LABELS.size) { buf.float }
        val bb2 = FloatArray(LABELS.size) { buf.float }
        w1 = w1b; w1Scales = s1; b1 = bb1
        w2 = w2b; w2Scales = s2; b2 = bb2
    }

    internal fun resetForTest() {
        w1 = null; w1Scales = null; b1 = null
        w2 = null; w2Scales = null; b2 = null
    }

    private fun collapseRuns(token: String): String {
        if (token.length < 3) return token
        val out = StringBuilder()
        var i = 0
        while (i < token.length) {
            var j = i
            while (j < token.length && token[j] == token[i]) j++
            val run = j - i
            if (run >= 3) {
                out.append(if (token[i] == 'k') "kkk"
                    else token[i].toString())
            } else {
                repeat(run) { out.append(token[i]) }
            }
            i = j
        }
        return out.toString()
    }

    internal fun normalizeTokens(text: String): List<String> {
        val stripped = Normalizer.normalize(
            text.lowercase(), Normalizer.Form.NFKD,
        ).replace(Regex("\\p{Mn}+"), "")
        val tokens = mutableListOf<String>()
        for (raw in Regex("[a-z0-9]+").findAll(stripped)) {
            val collapsed = collapseRuns(raw.value)
            val expanded = SLANG[collapsed]
            if (expanded == null) tokens += collapsed
            else tokens += expanded.split(" ")
        }
        return tokens
    }

    private fun fnv1a(s: String): Int {
        var h = 0x811C9DC5.toInt()
        for (b in s.toByteArray(Charsets.UTF_8)) {
            h = h xor (b.toInt() and 0xFF)
            h *= 0x01000193
        }
        return h
    }

    private fun idxSign(h: Int): Pair<Int, Float> {
        val idx = (h xor (h ushr 12)) and (N_FEATURES - 1)
        val sign = if ((h ushr 24) and 1 == 1) -1f else 1f
        return idx to sign
    }

    fun classify(raw: String): ReiIntentResult {
        val tokens = normalizeTokens(raw)
        val w1l = w1
        if (w1l == null || tokens.size < 2) {
            // Sem pesos ou genero solto: nao confiante, regra manda.
            return ReiIntentResult(
                ReiIntent.OUTRO, 0.0, 0.0,
                ReiIntent.entries.associateWith { 0.0 },
                coverage = 0.0,
            )
        }
        val indices = mutableListOf<Int>()
        val coeffs = mutableListOf<Float>()
        var prevHash: Int? = null
        for (token in tokens) {
            val hWord = fnv1a("w:$token")
            val (idx, sign) = idxSign(hWord)
            indices += idx; coeffs += sign * 1.0f
            val padded = "^$token$"
            for (i in 0 until padded.length - 2) {
                val (cIdx, cSign) =
                    idxSign(fnv1a("c:" + padded.substring(i, i + 3)))
                indices += cIdx; coeffs += cSign * 0.35f
            }
            val prev = prevHash
            if (prev != null) {
                var h = (prev * 1000003) xor hWord xor
                    0x9E3779B9.toInt()
                h = h xor (h ushr 16)
                h *= 0x85EBCA6B.toInt()
                h = h xor (h ushr 13)
                val (bIdx, bSign) = idxSign(h)
                indices += bIdx; coeffs += bSign * 0.8f
            }
            prevHash = hWord
        }
        var normSq = 0f
        for (c in coeffs) normSq += c * c
        val norm = sqrt(normSq).takeIf { it > 0f } ?: 1f
        val hidden = b1!!.copyOf()
        val scales = w1Scales!!
        for (k in indices.indices) {
            val row = indices[k]
            val coef = coeffs[k] / norm
            val scale = scales[row] * coef
            val base = row * HIDDEN
            for (j in 0 until HIDDEN) {
                hidden[j] += w1l[base + j] * scale
            }
        }
        for (j in 0 until HIDDEN) {
            if (hidden[j] < 0f) hidden[j] = 0f
        }
        val logits = b2!!.copyOf()
        val w2l = w2!!; val s2 = w2Scales!!
        for (j in 0 until HIDDEN) {
            if (hidden[j] == 0f) continue
            val base = j * LABELS.size
            for (o in LABELS.indices) {
                logits[o] += hidden[j] * w2l[base + o] * s2[o]
            }
        }
        val max = logits.max()
        var sum = 0.0
        val probs = DoubleArray(LABELS.size)
        for (o in LABELS.indices) {
            probs[o] = exp((logits[o] - max).toDouble())
            sum += probs[o]
        }
        for (o in LABELS.indices) probs[o] /= sum
        val order = LABELS.indices.sortedByDescending { probs[it] }
        val best = order[0]; val second = order[1]
        val scores = LABELS.indices.associate { o ->
            ReiIntent.entries.first { it.id == LABELS[o] } to probs[o]
        }
        return ReiIntentResult(
            intent = ReiIntent.entries
                .first { it.id == LABELS[best] },
            confidence = probs[best],
            margin = probs[best] - probs[second],
            scores = scores,
            coverage = 1.0,
        )
    }

    fun classifyOrNull(raw: String): ReiIntent? =
        classify(raw).takeIf { it.isConfident }?.intent
}
