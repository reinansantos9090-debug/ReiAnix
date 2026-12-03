package com.reianix.reianix_local.ui.home

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.AtomicFile
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.Normalizer
import java.util.Locale
import kotlin.coroutines.coroutineContext

@Composable
internal fun CommonsFeaturedTitle(title: String, lookupEnabled: Boolean) {
    val context = LocalContext.current.applicationContext
    var logo by remember(title) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(context, title, lookupEnabled) {
        if (!lookupEnabled || logo != null) return@LaunchedEffect
        delay(350)
        logo = CommonsTitleLogoCache.load(context, title)
    }
    val image = logo
    if (image == null) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    } else {
        Image(
            bitmap = remember(image) { image.asImageBitmap() },
            contentDescription = title,
            modifier = Modifier.widthIn(max = 252.dp).fillMaxWidth().height(66.dp),
            alignment = androidx.compose.ui.Alignment.CenterStart,
            contentScale = ContentScale.Fit,
        )
    }
}

/** Conservative name and rights policy. Never use Wikipedia fair-use files. */
internal object CommonsTitleLogoPolicy {
    fun normalize(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFKD)
        .lowercase(Locale.ROOT)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim()

    fun matchRank(title: String, fileName: String, categories: String): Int? {
        val name = normalize(title)
        if (name.length < 2 || name.length > 160) return null
        val file = fileName.removePrefix("File:")
        val extension = file.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in setOf("svg", "png")) return null
        val stem = normalize(file.substringBeforeLast('.'))
        // Commons often categorizes a logo under its franchise rather than "anime logos".
        val category = normalize(categories)
        val animeCategory = category.contains("anime") || category.contains("manga")
        val franchiseCategory = (" " + category + " ").contains(" " + name + " ")
        if (!animeCategory && !franchiseCategory && !stem.endsWith(" anime logo")) return null
        val rank = when (stem) {
            "$name anime logo", "$name logo anime" -> 0
            "$name english logo", "$name logo english" -> 1
            "$name logo", "logo $name", "$name" -> 2
            "$name japanese logo", "$name logo japanese" -> 3
            else -> return null
        }
        if (stem == name && !category.contains("logo")) return null
        return rank * 2 + if (extension == "svg") 0 else 1
    }

    fun allowed(
        license: String,
        copyrighted: String,
        attributionRequired: String,
        nonFree: String,
        restrictions: List<String>,
        deletionReason: String,
    ): Boolean {
        val shortName = license.trim().lowercase(Locale.ROOT)
        val isPublicDomain = shortName == "public domain" && copyrighted.equals("false", true)
        val isCc0 = shortName in setOf("cc0", "cc0 1.0", "cc0 1.0 universal") &&
            !copyrighted.equals("true", true)
        return (isPublicDomain || isCc0) &&
            !attributionRequired.equals("true", true) &&
            !nonFree.equals("true", true) &&
            deletionReason.isBlank() &&
            // A trademark notice is not a copyright license. Only descriptive identification
            // is intended here; do not imply affiliation or authorization by rights holders.
            restrictions.all { it.trim().lowercase(Locale.ROOT) in setOf("trademark", "trademarked") }
    }
}

private object CommonsTitleLogoCache {
    private const val DAY = 86_400_000L
    private const val MAX_BYTES = 1_048_576
    private const val MAX_ENTRIES = 96
    private const val USER_AGENT = "ReiAnix-Android/1.0 (https://github.com/reinansantos9090-debug/ReiAnix)"
    private val mutex = Mutex()
    private val retryAfter = mutableMapOf<String, Long>()

    private data class Candidate(val rank: Int, val url: String, val source: String, val license: String, val restrictions: List<String>)

    suspend fun load(context: Context, title: String): Bitmap? = withContext(Dispatchers.IO) {
        val normalized = CommonsTitleLogoPolicy.normalize(title)
        if (normalized.length !in 2..160) return@withContext null
        mutex.withLock {
            val directory = File(context.cacheDir, "commons-title-logos-v2")
            if (!directory.exists() && !directory.mkdirs()) return@withLock null
            val key = MessageDigest.getInstance("SHA-256").digest(title.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 255) }
            val meta = File(directory, "$key.json")
            val image = File(directory, "$key.png")
            val now = System.currentTimeMillis()
            val saved = try { JSONObject(meta.readText()) } catch (_: Exception) { null }
            if (saved != null && saved.optLong("expires") > now) {
                if (!saved.optBoolean("found")) return@withLock null
                val cached = try { decode(image) } catch (_: IOException) { null }
                cached?.let { return@withLock it }
            }
            retryAfter.entries.removeAll { it.value <= now }
            if (now < (retryAfter[key] ?: 0L)) return@withLock null
            try {
                coroutineContext.ensureActive()
                val candidates = find(title)
                if (candidates.isEmpty()) {
                    image.delete()
                    save(meta, JSONObject().put("found", false).put("expires", now + DAY))
                    prune(directory)
                    return@withLock null
                }
                var transientFailure = false
                for (candidate in candidates) {
                    coroutineContext.ensureActive()
                    val bytes = try {
                        request(candidate.url, URL(candidate.url).host, "image/png")
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: IOException) {
                        transientFailure = true
                        continue
                    }
                    val bitmap = decode(bytes) ?: continue
                    write(image, bytes)
                    save(meta, JSONObject()
                        .put("found", true)
                        .put("expires", now + 30 * DAY)
                        .put("source", candidate.source)
                        .put("license", candidate.license)
                        .put("restrictions", JSONArray(candidate.restrictions)))
                    prune(directory)
                    return@withLock bitmap
                }
                if (transientFailure) {
                    retryAfter[key] = now + 60_000L
                } else {
                    image.delete()
                    save(meta, JSONObject().put("found", false).put("expires", now + DAY))
                    prune(directory)
                }
                null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Network failure on one title must not block other anime.
                retryAfter[key] = System.currentTimeMillis() + 60_000L
                null
            }
        }
    }

    private suspend fun find(title: String): List<Candidate> {
        val phrase = title.take(160).replace(Regex("[\"\\\\\\p{Cntrl}]"), " ").trim()
        val uri = Uri.Builder().scheme("https").authority("commons.wikimedia.org")
            .path("/w/api.php")
            .appendQueryParameter("action", "query")
            .appendQueryParameter("format", "json")
            .appendQueryParameter("formatversion", "2")
            .appendQueryParameter("generator", "search")
            .appendQueryParameter("gsrnamespace", "6")
            .appendQueryParameter("gsrlimit", "30")
            .appendQueryParameter("gsrsearch", "\"$phrase\" intitle:logo")
            .appendQueryParameter("prop", "imageinfo")
            .appendQueryParameter("iiprop", "url|mime|extmetadata")
            .appendQueryParameter("iiurlwidth", "640")
            .appendQueryParameter("iiurlheight", "320")
            .appendQueryParameter("iiextmetadatalanguage", "en")
            .appendQueryParameter("iiextmetadatafilter", "LicenseShortName|Copyrighted|AttributionRequired|NonFree|Restrictions|DeletionReason|Categories")
            .appendQueryParameter("maxlag", "5")
            .build()
        val response = JSONObject(String(request(uri.toString(), "commons.wikimedia.org", "application/json"), Charsets.UTF_8))
        if (response.has("error")) throw IOException("Commons API error")
        val pages = response.optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        val candidates = mutableListOf<Candidate>()
        for (index in 0 until pages.length()) {
            val page = pages.optJSONObject(index) ?: continue
            val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
            val metadata = info.optJSONObject("extmetadata") ?: continue
            fun value(key: String) = metadata.optJSONObject(key)?.optString("value").orEmpty()
            val rank = CommonsTitleLogoPolicy.matchRank(title, page.optString("title"), value("Categories")) ?: continue
            val restrictionValue = metadata.optJSONObject("Restrictions")?.opt("value")
            val restrictions = when (restrictionValue) {
                null, JSONObject.NULL -> emptyList()
                is JSONArray -> List(restrictionValue.length()) { restrictionValue.optString(it) }
                is String -> restrictionValue.split('|', ',').map(String::trim).filter(String::isNotEmpty)
                else -> continue
            }
            val license = value("LicenseShortName")
            if (!CommonsTitleLogoPolicy.allowed(license, value("Copyrighted"), value("AttributionRequired"),
                    value("NonFree"), restrictions, value("DeletionReason"))) continue
            val mime = info.optString("mime")
            if (mime !in setOf("image/png", "image/svg+xml")) continue
            // Commons renders SVG to PNG. Never download or execute arbitrary SVG.
            val url = info.optString("thumburl").ifBlank {
                if (mime == "image/png") info.optString("url") else ""
            }
            val source = info.optString("descriptionurl")
            if (!trustedImage(url) || !trusted(source, "commons.wikimedia.org")) continue
            candidates += Candidate(rank, url, source, license, restrictions)
        }
        return candidates.distinctBy { it.source }.sortedBy { it.rank }
    }

    private fun trustedImage(value: String): Boolean =
        trusted(value, "upload.wikimedia.org") || trusted(value, "thumb.wikimedia.org")

    private fun trusted(value: String, host: String): Boolean = try {
        val url = URL(value)
        url.protocol == "https" && url.host.equals(host, true) && url.userInfo == null &&
            (url.port == -1 || url.port == 443)
    } catch (_: Exception) { false }

    private suspend fun request(value: String, host: String, accept: String): ByteArray {
        if (!trusted(value, host) || (accept == "image/png" && !trustedImage(value))) throw IOException("Unexpected Commons host")
        val connection = URL(value).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 4_000
            connection.readTimeout = 4_000
            connection.setRequestProperty("User-Agent", USER_AGENT)
            connection.setRequestProperty("Accept", accept)
            if (connection.responseCode !in 200..299) throw IOException("Commons HTTP error")
            if (connection.contentLengthLong > MAX_BYTES) throw IOException("Commons response too large")
            if (connection.contentType?.substringBefore(';')?.trim()?.equals(accept, true) != true) {
                throw IOException("Unexpected Commons content type")
            }
            return connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > MAX_BYTES) throw IOException("Commons response too large")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun decode(file: File): Bitmap? =
        if (file.isFile && file.length() in 1L..MAX_BYTES.toLong()) decode(file.readBytes()) else null

    private fun decode(bytes: ByteArray): Bitmap? {
        if (bytes.size < 8 || !bytes.take(8).map { it.toInt() and 255 }.equals(listOf(137, 80, 78, 71, 13, 10, 26, 10))) return null
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        val width = options.outWidth
        val height = options.outHeight
        if (width !in 1..1024 || height !in 1..1024) return null
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        if (!bitmap.hasAlpha()) {
            bitmap.recycle()
            return null
        }
        // Require at least one transparent sample instead of displaying an opaque poster.
        val stepX = (width / 24).coerceAtLeast(1)
        val stepY = (height / 24).coerceAtLeast(1)
        for (y in 0 until height step stepY) {
            for (x in 0 until width step stepX) {
                if ((bitmap.getPixel(x, y) ushr 24) < 128) return bitmap
            }
        }
        bitmap.recycle()
        return null
    }

    private fun save(file: File, value: JSONObject) = write(file, value.toString().toByteArray(Charsets.UTF_8))

    private fun write(file: File, bytes: ByteArray) {
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(bytes)
            atomic.finishWrite(stream)
        } catch (error: Exception) {
            atomic.failWrite(stream)
            throw error
        }
    }

    private fun prune(directory: File) {
        val records = directory.listFiles().orEmpty().filter { it.extension == "json" }
        records.sortedByDescending { it.lastModified() }.drop(MAX_ENTRIES).forEach {
            File(directory, it.nameWithoutExtension + ".png").delete()
            it.delete()
        }
    }
}
