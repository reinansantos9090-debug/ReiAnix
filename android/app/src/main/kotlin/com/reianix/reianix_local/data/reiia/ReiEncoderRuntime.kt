package com.reianix.reianix_local.data.reiia

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.LongBuffer
import java.security.MessageDigest
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * Runtime minimo do encoder MiniLM podado 16k (Frente 1, patch-ready, NAO ligado).
 *
 * Estado honesto (rei-encoder-ram/09 e /10): candidato 1 REPROVADO no selo
 * (66,7% x 73,5% do NB); cascata/ensemble so promessa de dev (+6,9pp, dev facil).
 * Por isso este runtime nasce em modo SOMBRA p/ reiTest: calcula o sinal,
 * entrega ao [shadowSink] e NUNCA altera a resposta. Ligar na cascata exige
 * passar nos gates do 10 (dev fresco duro >=+8pp) + teste no Galaxy A15.
 *
 * Pack (fora do APK, fast-follow/aviso 1 toque): model-podado-qint8.onnx
 * (28.542.189 B) + vocab.bin (194.493 B) + head.bin (15.400 B) = 28.752.082 B.
 * Runtime ORT custom minimal (required_operators.config, 24 ops, opset 14)
 * entra no APK como AAR local pinado+sha256, igual ao padrao MPV do repo:
 * .so arm64 estimado 4-6 MB instalado / 2-3 MB bundle (NAO medido).
 * Modelo .onnx direto (sem conversao .ort) p/ manter 1 artefato so; se o
 * minimal build exigir .ort, converter offline e trocar so o nome no manifesto.
 */
data class ReiEncoderSignal(
    val intent: ReiIntent,
    val confidence: Double,
    val margin: Double,
    val probs: DoubleArray, // ordem = ReiIntent.entries (contrato da cabeca)
    val latencyMs: Long,
) {
    val passesGate: Boolean get() = confidence >= CONF_THRESHOLD && margin >= MARGIN_THRESHOLD
    companion object {
        const val CONF_THRESHOLD = 0.79 // congelado no dev (09), nao validado no selo p/ cascata
        const val MARGIN_THRESHOLD = 0.0
        const val TEMPERATURE = 0.7
        const val ENSEMBLE_ALPHA_ENCODER = 0.7 // candidato 2 dev (10), so sombra
    }
}

/** Unigram Viterbi sobre vocab.bin compacto. Sem dependencia de tokenizer nativo.
 *  Normalizacao: NFKC + espacos -> '▁' com prefixo (Metaspace do original).
 *  RISCO: o normalizer Precompiled (charsmap SentencePiece) foi descartado p/
 *  caber em 194 KB; paridade de ids vs HF e gate obrigatorio antes de ligar. */
class ReiUnigramTokenizer(vocabBin: ByteArray) {
    private val pieces: Array<String>
    private val scores: FloatArray
    private val byFirstChar: Map<Char, IntArray>
    private val maxPieceLen: Int

    init {
        val buf = ByteBuffer.wrap(vocabBin).order(ByteOrder.LITTLE_ENDIAN)
        val n = buf.int
        pieces = Array(n) { "" }; scores = FloatArray(n)
        var maxLen = 0
        for (id in 0 until n) {
            val len = buf.short.toInt() and 0xFFFF
            val bytes = ByteArray(len); buf.get(bytes)
            pieces[id] = String(bytes, Charsets.UTF_8); scores[id] = buf.float
            if (pieces[id].length > maxLen) maxLen = pieces[id].length
        }
        maxPieceLen = maxLen
        val tmp = HashMap<Char, MutableList<Int>>()
        for (id in 4 until n) if (pieces[id].isNotEmpty())
            tmp.getOrPut(pieces[id][0]) { mutableListOf() }.add(id)
        byFirstChar = tmp.mapValues { it.value.toIntArray() }
    }

    /** ids com <s>=0 ... </s>=2, truncado em [maxLen] (mesmo do prototipo: 96). */
    fun encode(text: String, maxLen: Int = 96): LongArray {
        val norm = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
            .trim().replace(Regex("\\s+"), " ")
        if (norm.isEmpty()) return longArrayOf(0, 2)
        val s = "▁" + norm.replace(' ', '▁')
        val len = s.length
        val best = DoubleArray(len + 1) { Double.NEGATIVE_INFINITY }; best[0] = 0.0
        val backId = IntArray(len + 1) { -1 }; val backPos = IntArray(len + 1) { -1 }
        for (i in 0 until len) {
            if (best[i] == Double.NEGATIVE_INFINITY) continue
            val cands = byFirstChar[s[i]]
            var matched = false
            if (cands != null) for (id in cands) {
                val p = pieces[id]; val end = i + p.length
                if (end <= len && s.startsWith(p, i)) {
                    matched = true
                    val v = best[i] + scores[id]
                    if (v > best[end]) { best[end] = v; backId[end] = id; backPos[end] = i }
                }
            }
            if (!matched) { // caractere fora do vocab -> <unk>=3, avanca 1
                val v = best[i] - 20.0
                if (v > best[i + 1]) { best[i + 1] = v; backId[i + 1] = 3; backPos[i + 1] = i }
            }
        }
        val ids = ArrayList<Long>(); var pos = len
        while (pos > 0) { ids.add(backId[pos].toLong()); pos = backPos[pos] }
        ids.reverse()
        val out = LongArray(minOf(ids.size + 2, maxLen))
        out[0] = 0
        for (i in 1 until out.size - 1) out[i] = ids[i - 1]
        out[out.size - 1] = 2
        return out
    }
}

/** Cabeca linear 385x10 (384 embedding + bias) + pooling medio mascarado + L2,
 *  identico ao prototipo.py embed()/logits(). Puro: testavel em JVM sem ORT. */
object ReiEncoderHead {
    const val HIDDEN = 384
    fun pooled(hidden: FloatArray, seqLen: Int): FloatArray {
        val out = FloatArray(HIDDEN)
        for (t in 0 until seqLen) for (d in 0 until HIDDEN) out[d] += hidden[t * HIDDEN + d]
        var norm = 0.0
        for (d in 0 until HIDDEN) { out[d] /= seqLen; norm += out[d].toDouble() * out[d] }
        val inv = 1.0 / maxOf(sqrt(norm), 1e-9)
        for (d in 0 until HIDDEN) out[d] = (out[d] * inv).toFloat()
        return out
    }

    fun signal(embedding: FloatArray, headBin: ByteArray, latencyMs: Long): ReiEncoderSignal {
        val w = ByteBuffer.wrap(headBin).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val logits = DoubleArray(10)
        for (c in 0 until 10) {
            var acc = w.get(384 * 10 + c).toDouble() // bias = ultima linha
            for (d in 0 until HIDDEN) acc += embedding[d] * w.get(d * 10 + c)
            logits[c] = acc / ReiEncoderSignal.TEMPERATURE
        }
        val m = logits.max(); var sum = 0.0
        val probs = DoubleArray(10) { exp(logits[it] - m).also { e -> sum += e } }
        for (c in 0 until 10) probs[c] /= sum
        val order = probs.indices.sortedByDescending { probs[it] }
        return ReiEncoderSignal(
            ReiIntent.entries[order[0]], probs[order[0]],
            probs[order[0]] - probs[order[1]], probs, latencyMs,
        )
    }

    /** Ensemble so-no-incerto do candidato 2 (dev): alpha*encoder+(1-alpha)*NB.
     *  So chamar quando !nb.isConfident; NB confiante nunca e derrubado. */
    fun ensemble(nb: ReiIntentResult, enc: ReiEncoderSignal): ReiEncoderSignal {
        val a = ReiEncoderSignal.ENSEMBLE_ALPHA_ENCODER
        val probs = DoubleArray(10) { c ->
            a * enc.probs[c] + (1 - a) * (nb.scores[ReiIntent.entries[c]] ?: 0.0)
        }
        val order = probs.indices.sortedByDescending { probs[it] }
        return ReiEncoderSignal(
            ReiIntent.entries[order[0]], probs[order[0]],
            probs[order[0]] - probs[order[1]], probs, enc.latencyMs,
        )
    }
}


/**
 * Motor MiniLM podado da mistura (ordem Rei 2026-12-25: testar no
 * celular real, nao so em teste daqui). Modelo FORA do APK: pack
 * 28.752.082 B crus (zip 23 MB) baixado 1x ao ligar a mistura no
 * reiTest, hash conferido arquivo a arquivo. Runtime ONNX so entra
 * no build reiTest (reiTestImplementation); o codigo main chama por
 * reflexao p/ o release/loja nao carregar nem o runtime. Qualquer
 * falha = null = Rei normal intacto.
 */
class ReiMiniLmEngine(context: android.content.Context) : ReiEncoderEngine {
    override val alpha: Double = 0.7
    private val dir = java.io.File(context.filesDir, "rei-model-pack")
    @Volatile private var session: Any? = null
    @Volatile private var tokenizer: ReiUnigramTokenizer? = null
    @Volatile private var head: ByteArray? = null
    @Volatile private var failed = false

    /** Prepara download+hash+sessao fora do timeout de inferencia,
     *  publicando baixando/preparando/pronta/erro p/ a faixa. */
    suspend fun prepare(): Boolean =
        kotlinx.coroutines.withContext(
            kotlinx.coroutines.Dispatchers.IO,
        ) { prepareInternal() }

    private fun prepareInternal(): Boolean =
        synchronized(PREPARE_LOCK) { prepareLocked() }

    private fun prepareLocked(): Boolean {
        failed = false
        return try {
            ensurePack()
            ReiMisturaToggle.atualizarStatus(
                ReiMisturaStatus(
                    ReiMisturaStatusKind.ABRINDO, 100,
                ),
            )
            if (session == null) loadSession()
            ReiMisturaToggle.atualizarStatus(
                ReiMisturaStatus(
                    ReiMisturaStatusKind.PRONTA, 100,
                ),
            )
            true
        } catch (e: ReiMisturaPackException) {
            failed = true
            ReiMisturaToggle.atualizarStatus(
                ReiMisturaStatus(
                    ReiMisturaStatusKind.ERRO, e.percent,
                    e.message ?: "falha no preparo do modelo",
                ),
            )
            false
        } catch (t: Throwable) {
            failed = true
            ReiMisturaToggle.atualizarStatus(
                ReiMisturaStatus(
                    ReiMisturaStatusKind.ERRO, 0,
                    ReiMisturaErro.mensagem("abertura", t),
                ),
            )
            false
        }
    }

    override suspend fun probabilities(
        normalizedText: String,
    ): Map<ReiIntent, Double>? = kotlinx.coroutines.withContext(
        kotlinx.coroutines.Dispatchers.Default,
    ) { classify(normalizedText) }

    @Synchronized
    private fun classify(text: String): Map<ReiIntent, Double>? {
        if (failed) return null
        return try {
            if (session == null) ensurePack()
            if (session == null) loadSession()
            ReiMisturaToggle.atualizarStatus(
                ReiMisturaStatus(
                    ReiMisturaStatusKind.PRONTA, 100,
                ),
            )
            val ids = tokenizer!!.encode(text)
            val env = ortEnv()
            val shape = longArrayOf(1, ids.size.toLong())
            fun tensor(v: LongArray): Any {
                val cls = Class.forName("ai.onnxruntime.OnnxTensor")
                return cls.getMethod(
                    "createTensor",
                    Class.forName("ai.onnxruntime.OrtEnvironment"),
                    java.nio.LongBuffer::class.java,
                    LongArray::class.java,
                ).invoke(null, env, java.nio.LongBuffer.wrap(v), shape)
            }
            val inputs = mapOf(
                "input_ids" to tensor(ids),
                "attention_mask" to tensor(LongArray(ids.size) { 1 }),
                "token_type_ids" to tensor(LongArray(ids.size)),
            )
            val result = session!!.javaClass
                .getMethod("run", Map::class.java)
                .invoke(session, inputs)
            val first = (result as Iterable<*>).first()
            @Suppress("UNCHECKED_CAST")
            val arr = first!!.javaClass.getMethod("getValue")
                .invoke(first) as Array<Array<FloatArray>>
            val flat = FloatArray(ids.size * ReiEncoderHead.HIDDEN)
            for (t in arr[0].indices) {
                arr[0][t].copyInto(flat, t * ReiEncoderHead.HIDDEN)
            }
            inputs.values.forEach {
                runCatching { it.javaClass.getMethod("close").invoke(it) }
            }
            runCatching {
                result.javaClass.getMethod("close").invoke(result)
            }
            val emb = ReiEncoderHead.pooled(flat, ids.size)
            val sig = ReiEncoderHead.signal(emb, head!!, 0)
            ReiIntent.entries.indices.associate {
                ReiIntent.entries[it] to sig.probs[it]
            }
        } catch (e: ReiMisturaPackException) {
            failed = true
            ReiMisturaToggle.atualizarStatus(
                ReiMisturaStatus(
                    ReiMisturaStatusKind.ERRO, e.percent,
                    e.message ?: "falha no preparo do modelo",
                ),
            )
            null
        } catch (t: Throwable) {
            failed = true
            ReiMisturaToggle.atualizarStatus(
                ReiMisturaStatus(
                    ReiMisturaStatusKind.ERRO, 0,
                    ReiMisturaErro.mensagem("abertura", t) +
                        "; Rei normal segue",
                ),
            )
            null
        }
    }

    private fun ortEnv(): Any = Class
        .forName("ai.onnxruntime.OrtEnvironment")
        .getMethod("getEnvironment").invoke(null)

    private fun loadSession() {
        tokenizer = ReiUnigramTokenizer(
            java.io.File(dir, "vocab.bin").readBytes(),
        )
        head = java.io.File(dir, "head.bin").readBytes()
        val optsCls = Class.forName(
            "ai.onnxruntime.OrtSession\$SessionOptions",
        )
        val opts = optsCls.getDeclaredConstructor().newInstance()
        optsCls.getMethod("setIntraOpNumThreads", Int::class.java)
            .invoke(opts, 2)
        optsCls.getMethod("setInterOpNumThreads", Int::class.java)
            .invoke(opts, 1)
        session = ortEnv().javaClass.getMethod(
            "createSession", String::class.java, optsCls,
        ).invoke(
            ortEnv(),
            java.io.File(dir, "model-podado-qint8.onnx").absolutePath,
            opts,
        )
    }

    /** Erro de preparo com motivo pt-BR e % alcancado. */
    class ReiMisturaPackException(
        message: String,
        val percent: Int = 0,
    ) : Exception(message)

    private fun ensurePack() {
        val files = mapOf(
            "model-podado-qint8.onnx" to
                "b687b372a11fdd81c6700f80e253a9996a66ee4ddd1f3f601a4b09911d8c68e7",
            "vocab.bin" to
                "65b30a0fdd53b484500f53c4181969be4290cedd684e836f69b89a77d6f144c8",
            "head.bin" to
                "806eab3c0cdf706dceacabc3c83496539bb684ece1e721e2bbb7c3d70a9a2874",
        )
        fun conferidos() = files.all { (n, h) ->
            java.io.File(dir, n).isFile &&
                sha256(java.io.File(dir, n)) == h
        }
        if (conferidos()) return
        dir.mkdirs()
        val zip = java.io.File(dir.parentFile, "rei-model-pack.zip")
        // Zip ja baixado e conferido: reaproveita, sem baixar de novo.
        val zipOk = zip.isFile && zip.length() > 0 &&
            runCatching { sha256(zip) == PACK_ZIP_SHA256 }
                .getOrDefault(false)
        if (!zipOk) baixarZip(zip)
        ReiMisturaToggle.atualizarStatus(
            ReiMisturaStatus(
                ReiMisturaStatusKind.CONFERINDO, 100,
            ),
        )
        try {
            java.util.zip.ZipInputStream(zip.inputStream())
                .use { zis ->
                    var e = zis.nextEntry
                    while (e != null) {
                        val name = e.name.substringAfterLast('/')
                        if (name in files) {
                            java.io.File(dir, name)
                                .outputStream().use {
                                    zis.copyTo(it)
                                }
                        }
                        e = zis.nextEntry
                    }
                }
        } catch (t: Throwable) {
            throw ReiMisturaPackException(
                ReiMisturaErro.mensagem("conferencia", t), 100,
            )
        }
        // Zip conferido fica guardado p/ reaproveitar se precisar.
        if (!conferidos()) {
            throw ReiMisturaPackException(
                "arquivo do modelo conferiu errado", 100,
            )
        }
    }

    /** Download com retry automatico: 3 tentativas, espera curta,
     *  timeout folgado p/ Wi-Fi lento. Motivo especifico no erro. */
    private fun baixarZip(zip: java.io.File) {
        var ultimoErro: Throwable? = null
        var ultimoPercent = 0
        for (tentativa in 1..3) {
            try {
                ReiMisturaToggle.atualizarStatus(
                    ReiMisturaStatus(
                        ReiMisturaStatusKind.BAIXANDO, 0,
                        if (tentativa > 1) {
                            "tentativa $tentativa de 3"
                        } else {
                            ""
                        },
                    ),
                )
                val conn = java.net.URL(PACK_URL)
                    .openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 30_000
                conn.readTimeout = 120_000
                val codigo = conn.responseCode
                if (codigo !in 200..299) {
                    throw ReiMisturaPackException(
                        "servidor respondeu $codigo no download",
                    )
                }
                val total = conn.contentLengthLong
                    .takeIf { it > 0 } ?: 23_000_000L
                conn.inputStream.use { input ->
                    zip.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            ultimoPercent =
                                (done * 100 / total)
                                    .toInt().coerceIn(0, 99)
                            ReiMisturaToggle.atualizarStatus(
                                ReiMisturaStatus(
                                    ReiMisturaStatusKind.BAIXANDO,
                                    ultimoPercent,
                                ),
                            )
                        }
                    }
                }
                ReiMisturaToggle.atualizarStatus(
                    ReiMisturaStatus(
                        ReiMisturaStatusKind.CONFERINDO, 100,
                    ),
                )
                if (sha256(zip) != PACK_ZIP_SHA256) {
                    throw ReiMisturaPackException(
                        "arquivo do modelo conferiu errado", 100,
                    )
                }
                return
            } catch (e: ReiMisturaPackException) {
                ultimoErro = e
                if (e.percent == 100) throw e
            } catch (t: Throwable) {
                ultimoErro = t
            }
            if (tentativa < 3) Thread.sleep(2_000L * tentativa)
        }
        val erro = ultimoErro
        throw ReiMisturaPackException(
            when (erro) {
                is ReiMisturaPackException ->
                    erro.message ?: "download interrompido"
                null -> "download interrompido"
                else -> ReiMisturaErro.mensagem(
                    "download", erro,
                ) + " em $ultimoPercent%"
            },
            ultimoPercent,
        )
    }

    private fun sha256(f: java.io.File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") {
            "%02x".format(it.toInt() and 255)
        }
    }

    companion object {
        private val PREPARE_LOCK = Any()
        const val PACK_URL =
            "https://raw.githubusercontent.com/" +
                "reinansantos9090-debug/ReiAnix/rei-modelo-pack/" +
                "rei-model-pack.zip"
        const val PACK_ZIP_SHA256 =
            "35388ba297f292ef1661d55c8fc3ad392654963e72fce3588b64ac50f464bf71"
    }
}
