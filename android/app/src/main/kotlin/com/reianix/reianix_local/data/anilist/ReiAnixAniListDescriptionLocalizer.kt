package com.reianix.reianix_local.data.anilist

import android.text.Html
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.util.concurrent.TimeUnit
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Synopsis translation with a persistent cache keyed by original text, source and target language.
 *
 * The cache path is the legacy cache file so cached translations remain reusable across
 * app launches and the hybrid transition. It is a cache only: SQLite remains the source
 * of truth for the displayed/persisted description. Raw synopsis text and API payloads
 * are never logged.
 */
class ReiAnixAniListDescriptionLocalizer(
    private val cacheFile: File,
    private val transport: AniListTranslationTransport = OkHttpAniListTranslationTransport(),
) {
    private val diskCache = ReiAnixSynopsisCache(cacheFile)
    private val translationQuota = ReiAnixMyMemoryQuota(File(cacheFile.parentFile, "mymemory-quota-v1.json"))
    private val translationPermits = Semaphore(MAX_CONCURRENT_TRANSLATIONS)
    private val keyLocks = ConcurrentHashMap<String, Mutex>()

    suspend fun localizeToPtBr(description: String, sourceLanguage: String? = null): String? =
        localize(description, TARGET_LANGUAGE, sourceLanguage)

    suspend fun localize(description: String, targetLanguage: String, sourceLanguage: String? = null): String? =
        withContext(Dispatchers.IO) {
            val target = normalizeTargetLanguage(targetLanguage) ?: return@withContext null
            localizeOnIo(description, sourceLanguage, target)
        }

    private suspend fun localizeOnIo(description: String, sourceLanguage: String?, target: String): String? {
        val original = normalizeDescription(description)
        if (original.isEmpty()) return null

        var source = normalizeSourceLanguage(sourceLanguage)
        if (source == "unknown") source = detectDescriptionLanguage(original).first
        if (source == "unknown") return null
        if (source == normalizeSourceLanguage(target)) return original

        val key = cacheKey(original, source, target)
        val lock = keyLocks.getOrPut(key) { Mutex() }
        return try {
            lock.withLock {
                cachedTranslation(original, source, target)?.let { return@withLock it }
                val now = epochSeconds()
                val existing = readCacheEntry(key)
                // Expire legacy hour-long failure markers as well.
                val retryAfter = minOf(
                    existing?.optDouble("retry_after", 0.0) ?: 0.0,
                    (existing?.optDouble("updated_at", 0.0) ?: 0.0) + FAILED_RETRY_WINDOW_SECONDS,
                )
                if (existing?.optString("status") == "failed" && now < retryAfter) {
                    return@withLock null
                }

                // Only an opened synopsis starts network translation. A cancelled
                // screen releases its permit and keeps completed chunks for next time.
                val translated = translationPermits.withPermit {
                    currentCoroutineContext().ensureActive()
                    translateDescription(original, source, target, key)
                }
                if (translated != null &&
                    isValidTranslation(original, translated) &&
                    matchesTargetLanguage(translated, target)
                ) {
                    val saved = cacheEntry(
                        key,
                        JSONObject()
                            .put("status", "ok")
                            .put("translated", translated)
                            .put("source_language", source)
                            .put("target_language", target)
                            .put("updated_at", epochSeconds()),
                    )
                    if (saved) diskCache.removePartial(key)
                    translated
                } else {
                    // If assembly itself failed validation, do not permanently
                    // retry the same cached fragments. Network failures keep progress.
                    if (translated != null) diskCache.removePartial(key)
                    // Bound repeated failures without treating the failure as a translation.
                    cacheEntry(
                        key,
                        JSONObject()
                            .put("status", "failed")
                            .put("source_language", source)
                            .put("target_language", target)
                            .put("updated_at", epochSeconds())
                            .put("retry_after", epochSeconds() + FAILED_RETRY_WINDOW_SECONDS),
                    )
                    null
                }
            }
        } finally {
            evictUnusedKeyLocksIfNeeded()
        }
    }

    suspend fun getCachedDescriptionPtBr(description: String, sourceLanguage: String? = null): String? =
        getCachedDescription(description, TARGET_LANGUAGE, sourceLanguage)

    suspend fun getCachedDescription(description: String, targetLanguage: String, sourceLanguage: String? = null): String? =
        withContext(Dispatchers.IO) {
            val target = normalizeTargetLanguage(targetLanguage) ?: return@withContext null
            getCachedDescriptionOnIo(description, sourceLanguage, target)
        }

    private suspend fun getCachedDescriptionOnIo(description: String, sourceLanguage: String?, target: String): String? {
        val original = normalizeDescription(description)
        if (original.isEmpty()) return null
        var source = normalizeSourceLanguage(sourceLanguage)
        if (source == "unknown") source = detectDescriptionLanguage(original).first
        if (source == "unknown") return null
        if (source == normalizeSourceLanguage(target)) return original
        return cachedTranslation(original, source, target)
    }

    fun normalizeDescription(description: String?): String {
        val raw = description.orEmpty()
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(Regex("(?i)<br\\s*/?>"), "\n\n")
            .replace(Regex("(?i)</p>\\s*<p\\b[^>]*>"), "\n\n")
        val htmlText = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString()
        return htmlText.replace("\u00a0", " ")
            .replace(Regex("[\t ]+"), " ")
            .replace(Regex(" *\n *"), "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
            .split(Regex("\n\\s*\n"))
            .map { paragraph -> paragraph.split(Regex("\\s+")).filter(String::isNotBlank).joinToString(" ") }
            .filter(String::isNotBlank)
            .joinToString("\n\n")
    }

    fun detectDescriptionLanguage(description: String): Pair<String, Double> {
        val normalized = normalizeDescription(description)
        if (normalized.isEmpty()) return "unknown" to 0.0
        // Check distinctive scripts before generic Cyrillic; mixed names in
        // otherwise Latin synopses should not decide the source language.
        val letters = normalized.count(Char::isLetter).coerceAtLeast(1)
        val cyrillic = normalized.count { it.code in 0x0400..0x04FF }
        if (cyrillic * 3 >= letters) {
            if (normalized.any { it.lowercaseChar() in "іїєґ" }) return "uk" to 0.99
            if (normalized.any { it.lowercaseChar() in "ыэё" }) return "ru" to 0.99
            val lower = normalized.lowercase(Locale.ROOT)
            if (Regex("\\b(съм|беше|които|това|един|една|със)\\b").containsMatchIn(lower)) return "bg" to 0.90
            return "ru" to 0.75
        }
        val scripts = listOf(
            "ja" to (0x3040..0x30FF), "ko" to (0xAC00..0xD7AF),
            "hi" to (0x0900..0x097F), "bn" to (0x0980..0x09FF),
            "th" to (0x0E00..0x0E7F), "ar" to (0x0600..0x06FF),
            "el" to (0x0370..0x03FF),
        )
        val han = normalized.count { it.code in 0x4E00..0x9FFF }
        val kana = normalized.count { it.code in 0x3040..0x30FF }
        if (kana > 0 && (kana + han) * 3 >= letters) return "ja" to 0.99
        for ((language, range) in scripts) {
            if (normalized.count { it.code in range } * 3 >= letters) return language to 0.99
        }
        if (han * 3 >= letters) return "zh-CN" to 0.99

        val tokens = Regex("[\\p{L}]+").findAll(normalized.lowercase(Locale.ROOT))
            .map { it.value }.toList()
        if (tokens.isEmpty()) return "unknown" to 0.0
        val unique = tokens.toSet()
        val ranked = LANGUAGE_PROFILES.map { (language, words) ->
            val hits = unique.intersect(words).size
            val weighted = tokens.count { it in words } +
                if (language == "pt") tokens.count { token -> token.any { it in "ãõçáéíóúâêô" } } else 0
            Triple(language, hits, weighted)
        }.sortedWith(compareByDescending<Triple<String, Int, Int>> { it.second }.thenByDescending { it.third })
        val (language, hits, weighted) = ranked.first()
        val second = ranked.getOrNull(1) ?: return "unknown" to 0.0
        val strongEnough = hits >= 3 || (hits >= 2 && tokens.size <= 6 && weighted >= 3)
        val margin = hits - second.second
        if (!strongEnough || (margin < 1 && weighted - second.third < 2)) return "unknown" to 0.0
        val confidence = minOf(0.99, 0.45 + (hits.toDouble() / maxOf(4, tokens.size)) * 0.5 + minOf(0.15, maxOf(0, margin) * 0.05))
        return language to String.format(Locale.ROOT, "%.3f", confidence).toDouble()
    }

    fun isValidTranslation(sourceText: String, translatedText: String): Boolean {
        val source = normalizeDescription(sourceText)
        val translated = normalizeDescription(translatedText)
        if (source.isEmpty() || translated.isEmpty()) return false
        if (translated.equals(source, ignoreCase = true)) return false
        if (Regex("(?i)<(?:html|body|script|json)\\b").containsMatchIn(translatedText)) return false
        val trimmed = translatedText.trim()
        if ((trimmed.startsWith("{") && trimmed.endsWith("}")) ||
            (trimmed.startsWith("[") && trimmed.endsWith("]"))
        ) {
            try {
                if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
                return false
            } catch (_: Exception) {
                // Not a JSON response envelope.
            }
        }
        val upper = translated.uppercase(Locale.ROOT)
        val errorMarkers = listOf(
            "MYMEMORY WARNING", "MYMEMORY ERROR", "RATE LIMIT", "TOO MANY REQUESTS",
            "SERVICE UNAVAILABLE", "INTERNAL SERVER ERROR", "BAD REQUEST", "TRANSLATION ERROR", "ERROR:",
        )
        if (errorMarkers.any(upper::contains)) return false
        val sourceCompact = source.filterNot(Char::isWhitespace).length
        val translatedCompact = translated.filterNot(Char::isWhitespace).length
        if (sourceCompact >= 80 && translatedCompact < maxOf(8, (sourceCompact * 0.08).toInt())) return false
        if (translatedCompact > maxOf(120, sourceCompact * 4)) return false
        return true
    }

    fun isPtBrDescription(text: String): Boolean {
        val normalized = normalizeDescription(text)
        if (normalized.isEmpty()) return false
        if (detectDescriptionLanguage(normalized).first == "pt") return true
        val tokens = Regex("[\\p{L}]+").findAll(normalized.lowercase(Locale.ROOT)).map { it.value }.toSet()
        if (tokens.intersect(PORTUGUESE_WORDS).size >= 2) return true
        return normalized.any { it in "çãõ" }
    }

    private fun evictUnusedKeyLocksIfNeeded() {
        if (keyLocks.size <= MAX_CACHE_ENTRIES) return
        keyLocks.entries.forEach { entry ->
            if (keyLocks.size > MAX_CACHE_ENTRIES &&
                !entry.value.isLocked
            ) {
                keyLocks.remove(entry.key, entry.value)
            }
        }
    }

    private suspend fun translateDescription(
        original: String, source: String, target: String, synopsisKey: String,
    ): String? {
        val paragraphs = original.split("\n\n").filter(String::isNotBlank)
        if (paragraphs.isEmpty()) return null
        val partial = diskCache.readPartial(synopsisKey)
        val translatedParagraphs = mutableListOf<String>()
        for (paragraph in paragraphs) {
            val chunks = splitUtf8Chunks(paragraph, MAX_TRANSLATION_BYTES) ?: return null
            val translatedChunks = mutableListOf<String>()
            for (chunk in chunks) {
                currentCoroutineContext().ensureActive()
                val chunkKey = cacheKey(chunk, source, target)
                val reused = partial.optString(chunkKey).takeIf {
                    it.isNotBlank() && isValidTranslation(chunk, it) && matchesTargetLanguage(it, target)
                }
                val translated = reused ?: translateChunk(chunk, source, target) ?: return null
                if (reused == null && isValidTranslation(chunk, translated) && matchesTargetLanguage(translated, target)) {
                    // Commit small progress files rather than rewriting the entire
                    // catalog translation cache on every successful HTTP request.
                    partial.put(chunkKey, translated)
                    diskCache.savePartial(synopsisKey, partial)
                }
                translatedChunks += translated
            }
            translatedParagraphs += translatedChunks.joinToString(" ")
        }
        return normalizeDescription(translatedParagraphs.joinToString("\n\n"))
    }

    private suspend fun translateChunk(text: String, source: String, target: String): String? {
        val encodedText = URLEncoder.encode(text, Charsets.UTF_8.name())
        val langPair = URLEncoder.encode("$source|$target", Charsets.UTF_8.name())
        val url = "$TRANSLATION_ENDPOINT?q=$encodedText&langpair=$langPair&mt=1"
        var attempt = 0
        while (attempt < MAX_TRANSLATION_ATTEMPTS) {
            attempt++
            // Reserve before every attempt, including retries. Cache hits never spend quota.
            currentCoroutineContext().ensureActive()
            if (!translationQuota.reserve(text.toByteArray(Charsets.UTF_8).size)) return null
            val response = try {
                currentCoroutineContext().ensureActive()
                transport.get(url)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                return null
            } catch (_: Exception) {
                return null
            }
            if (response.statusCode == 429 || response.statusCode == 403) {
                translationQuota.pause(response.retryAfterSeconds)
                return null
            }
            if (response.statusCode !in 200..299) {
                // Retry only when the service explicitly asks the client to wait.
                val retryAfter = response.retryAfterSeconds
                if (attempt < MAX_TRANSLATION_ATTEMPTS &&
                    (response.statusCode == 429 || response.statusCode >= 500) &&
                    retryAfter != null &&
                    retryAfter in 0L..MAX_RETRY_AFTER_SECONDS
                ) {
                    delay(retryAfter * 1000L)
                    continue
                }
                return null
            }
            val translated = try {
                val payload = JSONObject(response.body)
                val status = payload.opt("responseStatus")?.toString()?.toIntOrNull() ?: 200
                if (status != 200) {
                    if (status == 429 || status == 403 || payload.optString("responseDetails").contains("quota", ignoreCase = true)) {
                        translationQuota.pause(response.retryAfterSeconds)
                    }
                    // The translation endpoint returned an application-level failure
                    // without an HTTP Retry-After header. Do not add speculative delays.
                    return null
                }
                payload.optJSONObject("responseData")?.optString("translatedText")
                    ?.takeIf(String::isNotBlank)
            } catch (_: Exception) {
                null
            }
            if (translated != null) {
                val normalized = normalizeDescription(translated)
                // Proper names or individual short fragments can remain unchanged.
                // The complete synopsis still has to pass the translation checks.
                if (normalized == normalizeDescription(text) || isValidTranslation(text, translated)) {
                    return normalized
                }
            }
            return null
        }
        return null
    }

    /** Respect the API byte limit, preferring sentence and then word boundaries. */
    private fun splitUtf8Chunks(paragraph: String, maxBytes: Int): List<String>? {
        if (maxBytes < 4) return null
        val chunks = mutableListOf<String>()
        var remaining = paragraph.trim()
        while (remaining.isNotEmpty()) {
            var cursor = 0
            var bytes = 0
            var sentenceEnd = 0
            var wordEnd = 0
            while (cursor < remaining.length) {
                val cp = remaining.codePointAt(cursor)
                val count = Character.charCount(cp)
                val cost = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).size
                if (bytes + cost > maxBytes) break
                val next = cursor + count
                val atBoundary = next == remaining.length || Character.isWhitespace(remaining.codePointAt(next))
                if ((cp in listOf(46, 33, 63) && atBoundary) || cp in listOf(0x3002, 0xFF01, 0xFF1F)) {
                    if (bytes + cost >= maxBytes / 2) sentenceEnd = next
                }
                if (Character.isWhitespace(cp)) wordEnd = cursor
                bytes += cost
                cursor = next
            }
            if (cursor == 0) return null
            val end = if (cursor == remaining.length) cursor
                else if (sentenceEnd > 0) sentenceEnd
                else if (wordEnd > 0) wordEnd
                else cursor
            val part = remaining.substring(0, end).trim()
            if (part.isNotEmpty()) chunks.add(part)
            remaining = remaining.substring(end).trimStart()
        }
        return chunks
    }

    private suspend fun cachedTranslation(original: String, source: String, target: String): String? {
        val entry = readCacheEntry(cacheKey(original, source, target)) ?: return null
        if (entry.optString("status") != "ok") return null
        val translated = normalizeDescription(entry.optString("translated"))
        return translated.takeIf { isValidTranslation(original, it) && matchesTargetLanguage(it, target) }
    }

    private fun matchesTargetLanguage(text: String, target: String): Boolean {
        if (target == TARGET_LANGUAGE && isPtBrDescription(text)) return true
        val (detected, confidence) = detectDescriptionLanguage(text)
        // Short or ambiguous output cannot be classified reliably; reject only
        // clearly mismatched languages, in addition to the existing response checks.
        return detected == "unknown" || detected == normalizeSourceLanguage(target) || confidence < 0.80
    }

    private fun readCacheEntry(key: String): JSONObject? = diskCache.readEntry(key)

    private fun cacheEntry(key: String, entry: JSONObject): Boolean = diskCache.saveEntry(key, entry)

    private fun normalizeSourceLanguage(value: String?): String {
        val source = value.orEmpty().trim().lowercase(Locale.ROOT).replace('_', '-')
        return when (source) {
            "pt", "pt-br", "pt-pt" -> "pt"
            "en", "en-us", "en-gb" -> "en"
            "zh", "zh-cn", "zh-hans" -> "zh-CN"
            "no", "nb" -> "nb"
            "tl", "fil" -> "fil"
            "es", "fr", "it", "de", "nl", "pl", "tr", "ja", "ko", "ru", "ar", "el",
            "id", "vi", "th", "uk", "ro", "cs", "sv", "hi", "bn", "fi", "ms", "hu", "da", "bg" -> source
            else -> "unknown"
        }
    }

    private fun normalizeTargetLanguage(value: String): String? =
        when (val normalized = normalizeSourceLanguage(value)) {
            "unknown" -> null
            "pt" -> TARGET_LANGUAGE
            else -> normalized
        }

    private fun cacheKey(description: String, source: String, target: String): String {
        val material = "$source|$target|$description"
        return MessageDigest.getInstance("SHA-256")
            .digest(material.toByteArray(Charsets.UTF_8))
            .joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun epochSeconds(): Double = System.currentTimeMillis() / 1000.0

    companion object {
        const val TARGET_LANGUAGE = "pt-BR"
        const val TRANSLATION_ENDPOINT = "https://api.mymemory.translated.net/get"
        const val MAX_TRANSLATION_BYTES = 480
        const val MAX_CACHE_ENTRIES = 4096
        const val MAX_TRANSLATION_ATTEMPTS = 3
        const val MAX_CONCURRENT_TRANSLATIONS = 2
        const val MAX_RETRY_AFTER_SECONDS = 8L
        const val FAILED_RETRY_WINDOW_SECONDS = 45.0

        private val PORTUGUESE_WORDS = setOf(
            "que", "uma", "um", "não", "com", "quando", "através", "está", "são", "dos", "das",
            "para", "por", "como", "história", "segue", "jovem", "garota", "garoto", "pessoas",
            "seus", "suas", "eles", "elas", "tem", "têm", "isso", "esta", "este", "depois",
            "antes", "entre", "sobre", "sem", "mais", "também", "porque", "onde",
        )

        private val LANGUAGE_PROFILES = mapOf(
            "en" to setOf("the", "this", "that", "with", "from", "when", "where", "after", "before", "into", "about", "story", "follows", "young", "girl", "boy", "people", "their", "they", "is", "are", "has", "have", "for", "and", "but", "not", "who", "his", "her"),
            "pt" to PORTUGUESE_WORDS,
            "es" to setOf("que", "una", "uno", "con", "cuando", "desde", "después", "antes", "sobre", "para", "por", "como", "historia", "sigue", "joven", "chica", "chico", "personas", "sus", "ellos", "ellas", "tiene", "está", "son", "esta", "este", "entre", "pero"),
            "fr" to setOf("que", "une", "un", "avec", "quand", "dans", "après", "avant", "pour", "par", "comme", "histoire", "suit", "jeune", "fille", "garçon", "personnes", "leurs", "ils", "elles", "est", "sont", "avoir", "cette", "ce", "mais", "entre", "sans"),
            "it" to setOf("che", "una", "uno", "con", "quando", "dopo", "prima", "per", "come", "storia", "segue", "giovane", "ragazza", "ragazzo", "persone", "loro", "sono", "questa", "questo", "avere", "ma", "tra", "senza", "dove", "anche"),
            "de" to setOf("der", "die", "das", "ein", "eine", "mit", "wenn", "nach", "vor", "für", "von", "wie", "geschichte", "folgt", "junge", "mädchen", "menschen", "ihre", "sie", "ist", "sind", "haben", "dies", "diese", "aber", "ohne"),
            "nl" to setOf("de", "het", "een", "met", "wanneer", "na", "voor", "van", "zoals", "verhaal", "volgt", "jonge", "meisje", "jongen", "mensen", "hun", "zij", "is", "zijn", "heeft", "maar", "zonder"),
            "pl" to setOf("że", "jest", "są", "z", "do", "dla", "kiedy", "po", "przed", "jak", "historia", "śledzi", "młody", "dziewczyna", "chłopak", "ludzie", "ich", "ma", "ten", "ta", "ale", "bez"),
            "tr" to setOf("bir", "ve", "ile", "ne", "zaman", "sonra", "önce", "için", "gibi", "hikaye", "takip", "genç", "kız", "erkek", "insanlar", "onların", "onlar", "olan", "ama", "bu"),
            "id" to setOf("yang", "dengan", "untuk", "dari", "setelah", "seorang", "cerita", "mereka", "adalah", "tetapi", "tidak", "ketika", "dalam", "sebuah"),
            "ms" to setOf("yang", "dengan", "untuk", "daripada", "selepas", "seorang", "kisah", "mereka", "ialah", "tetapi", "tidak", "apabila", "dalam"),
            "vi" to setOf("của", "những", "một", "người", "trong", "được", "không", "sau", "khi", "với", "câu", "chuyện", "nhưng", "phải"),
            "nb" to setOf("det", "som", "med", "fra", "etter", "før", "historien", "følger", "unge", "mennesker", "deres", "ikke", "og", "men", "hun"),
            "da" to setOf("det", "som", "med", "fra", "efter", "før", "historien", "følger", "unge", "mennesker", "deres", "ikke", "og", "men", "hun"),
            "fil" to setOf("ang", "mga", "isang", "para", "mula", "pagkatapos", "kuwento", "sila", "hindi", "ngunit", "kanyang", "niya", "nang"),
            "ro" to setOf("care", "este", "sunt", "după", "înainte", "pentru", "povestea", "urmează", "tânăr", "oameni", "lor", "dar", "fără", "din"),
            "cs" to setOf("který", "která", "jsou", "jeho", "její", "když", "příběh", "sleduje", "mladý", "lidé", "jejich", "ale", "bez", "před"),
            "sv" to setOf("det", "som", "med", "från", "efter", "före", "berättelsen", "följer", "unga", "människor", "deras", "inte", "och", "men", "hon"),
            "fi" to setOf("joka", "jotka", "kanssa", "jälkeen", "ennen", "tarina", "seuraa", "nuori", "ihmiset", "heidän", "mutta", "ilman", "kun"),
            "hu" to setOf("egy", "aki", "akik", "amikor", "után", "előtt", "történet", "követi", "fiatal", "emberek", "nem", "azonban", "nélkül"),
        )
    }
}

data class AniListTranslationHttpResponse(
    val statusCode: Int,
    val body: String,
    val retryAfterSeconds: Long? = null,
)

fun interface AniListTranslationTransport {
    suspend fun get(url: String): AniListTranslationHttpResponse
}

/**
 * Reuses one OkHttp connection pool. Cancelling the visible details coroutine
 * cancels the actual HTTP call immediately, including DNS/connect/read waits.
 * Automatic transport retries and redirects are disabled to preserve quota.
 */
class OkHttpAniListTranslationTransport(
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 12_000,
) : AniListTranslationTransport {
    init {
        require(connectTimeoutMs > 0 && readTimeoutMs > 0)
    }

    private val client = if (connectTimeoutMs == 8_000 && readTimeoutMs == 12_000) sharedClient
        else sharedClient.newBuilder()
            .connectTimeout(connectTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
            .build()

    override suspend fun get(url: String): AniListTranslationHttpResponse =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "ReiAnix/1.0")
                .get()
                .build()
            val call = client.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            if (!continuation.isActive) return@suspendCancellableCoroutine
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        val result = response.use { active ->
                            val source = active.body?.source()
                            if (source != null && source.request(MAX_RESPONSE_BYTES + 1)) {
                                throw IOException("Translation response exceeded size limit")
                            }
                            AniListTranslationHttpResponse(
                                statusCode = active.code,
                                body = source?.readUtf8().orEmpty(),
                                retryAfterSeconds = active.header("Retry-After")?.toLongOrNull(),
                            )
                        }
                        if (continuation.isActive) continuation.resume(result)
                    } catch (error: Exception) {
                        if (continuation.isActive) continuation.resumeWithException(error)
                    }
                }
            })
        }

    private companion object {
        const val MAX_RESPONSE_BYTES = 64L * 1024L
        val sharedClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .callTimeout(25, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .build()
        }
    }
}
