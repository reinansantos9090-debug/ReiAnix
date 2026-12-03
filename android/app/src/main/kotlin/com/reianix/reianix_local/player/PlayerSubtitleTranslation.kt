package com.reianix.reianix_local.player

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import android.text.Html
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import com.reianix.reianix_local.data.translation.ReiAnixOnDeviceTranslation
import com.reianix.reianix_local.data.translation.ReiAnixTranslationLanguages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

/** Text only. Never attempt to translate bitmap subtitles or subtitle timing. */
@UnstableApi
internal object SubtitleTranslationText {
    fun selectedFormat(tracks: Tracks): Format? =
        tracks.groups.asSequence().filter { it.type == C.TRACK_TYPE_TEXT }
            .mapNotNull { group ->
                (0 until group.length).firstOrNull(group::isTrackSelected)?.let(group::getTrackFormat)
            }.firstOrNull()

    fun attributed(text: String): CharSequence {
        val suffix = "\nPowered by Google Translate"
        return SpannableString(text + suffix).apply {
            setSpan(RelativeSizeSpan(0.55f), text.length + 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private val assTags = Regex("\\{[^}]*}")
    private val htmlTags = Regex("<[^>]+>")
    private val lineBreak = Regex("\\\\[nN]")
    private val vttTimestamp = Regex("<\\d{2}:\\d{2}[^>]*>")
    private fun plain(text: String): String {
        val clean = text.replace(assTags, "").replace(lineBreak, "\n")
            .replace("\\h", " ").replace(vttTimestamp, "")
            .replace(htmlTags, "")
        return clean.replace("\r\n", "\n").trim()
    }

    fun sidecarTexts(content: String, mime: String): List<String> {
        val body = content.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
        val texts = if (mime == "text/x-ssa") {
            var columns = 10
            body.lineSequence().mapNotNull { line ->
                when {
                    line.startsWith("Format:", ignoreCase = true) && line.contains("Start", true) &&
                        line.contains("Text", true) -> {
                        columns = line.substringAfter(':').split(',').size.coerceIn(3, 24)
                        null
                    }
                    line.startsWith("Dialogue:", ignoreCase = true) ->
                        line.substringAfter(':').split(',', limit = columns)
                            .takeIf { it.size == columns }?.lastOrNull()
                    else -> null
                }
            }.toList()
        } else {
            body.split(Regex("\n[ \t]*\n")).mapNotNull { block ->
                val lines = block.lines()
                val timing = lines.indexOfFirst { it.contains("-->") }
                if (timing < 0) null else lines.drop(timing + 1).joinToString("\n")
            }
        }
        return texts.map(::plain).filter { it.isNotBlank() && it.length <= 2000 && it.any(Char::isLetter) }
            .distinct().take(2000)
    }

    fun isTextMime(mime: String?): Boolean = mime in setOf(
        "application/x-subrip", "text/x-ssa", "text/vtt", "application/x-quicktime-tx3g",
        "text/3gpp", "application/ttml+xml", "text/plain",
    )

    fun sampleText(bytes: ByteArray, mime: String): String? {
        val decoded = if (mime == "text/3gpp" || mime == "application/x-quicktime-tx3g") {
            if (bytes.size < 2) return null
            val size = (bytes[0].toInt() and 255) * 256 + (bytes[1].toInt() and 255)
            if (size <= 0 || size > bytes.size - 2) return null
            String(bytes, 2, size, Charsets.UTF_8)
        } else {
            val str = String(bytes, Charsets.UTF_8)
            // Matroska SSA packets carry ReadOrder, Layer and metadata fields.
            if (mime == "text/x-ssa") {
                if (str.startsWith("Dialogue:", true)) str.substringAfter(':').split(',', limit = 10).last()
                else str.split(',', limit = 9).takeIf { it.size == 9 }?.lastOrNull() ?: return null
            } else str
        }
        if (decoded.any { it == '\u0000' || it == '\uFFFD' }) return null
        return plain(decoded).takeIf { it.isNotBlank() && it.length <= 2000 && it.any(Char::isLetter) }
    }
}

@UnstableApi
internal object PlayerSubtitleTranslation {
    suspend fun translateCues(
        context: Context, cues: List<Cue>, target: String, source: String?,
    ): List<Cue>? {
        val service = ReiAnixOnDeviceTranslation.from(context)
        val hint = ReiAnixTranslationLanguages.normalize(source)
        if (hint != null && hint == ReiAnixTranslationLanguages.normalize(target)) return null
        var changed = false
        var attributed = false
        val result = cues.map { cue ->
            val text = cue.text?.toString()?.trim().orEmpty()
            if (text.isBlank() || cue.bitmap != null) return@map cue
            val translated = try {
                service.translate(text, target, hint)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (translated.isNullOrBlank() || translated == text) cue else {
                changed = true
                val display = if (!attributed) {
                    attributed = true
                    SubtitleTranslationText.attributed(translated)
                } else translated
                cue.buildUpon().setText(display).build()
            }
        }
        return result.takeIf { changed }
    }

    /**
     * Ahead-of-playback cache for the authorized matching sidecar or a bounded
     * sample of a device-exposed embedded text track. It never delays prepare().
     * MPV/Media3 still translate active cues for unscannable containers or misses.
     */
    suspend fun prewarm(
        context: Context,
        videoUri: Uri,
        sidecars: List<LocalSubtitleResolver.SubtitleTrack>,
        selected: Format?,
        targetTag: String,
    ) = withContext(Dispatchers.IO) {
        val service = ReiAnixOnDeviceTranslation.from(context)
        if (!service.isAvailable()) return@withContext
        val target = ReiAnixTranslationLanguages.normalize(targetTag) ?: return@withContext
        val selectedLanguage = ReiAnixTranslationLanguages.normalize(selected?.language)
        if (selectedLanguage == target) return@withContext
        val eligible = sidecars.filter { SubtitleTranslationText.isTextMime(it.mimeType) }
        val sidecar = if (selectedLanguage != null) eligible.firstOrNull {
            ReiAnixTranslationLanguages.normalize(it.language) == selectedLanguage
        } else if (eligible.any { ReiAnixTranslationLanguages.normalize(it.language) == target }) {
            null
        } else eligible.firstOrNull { it.isDefault } ?: eligible.firstOrNull()
        val texts = if (sidecar != null) {
            try {
                // Cap memory and provider I/O; never materialize the video itself.
                val data = context.contentResolver.openInputStream(sidecar.uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (out.size() <= 2 * 1024 * 1024) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                    }
                    if (out.size() <= 2 * 1024 * 1024) out.toString("UTF-8") else null
                }
                data?.let { SubtitleTranslationText.sidecarTexts(it, sidecar.mimeType) }.orEmpty()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
        } else if (selected != null && SubtitleTranslationText.isTextMime(selected.sampleMimeType)) {
            extractTextSamples(context, videoUri, selectedLanguage)
        } else emptyList()
        if (texts.isEmpty()) return@withContext
        val hint = service.identify(texts.take(24).joinToString(" "), sidecar?.language ?: selectedLanguage)
            ?: return@withContext
        if (hint == target) return@withContext
        for (text in texts) {
            currentCoroutineContext().ensureActive()
            val result = try {
                service.translate(text, target, hint)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (result == null) break // Network/model failure: let active cues retry.
            delay(25L) // yield CPU to decode/render and foreground work
        }
    }

    private suspend fun extractTextSamples(
        context: Context, uri: Uri, sourceLanguage: String?,
    ): List<String> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            val formats = (0 until extractor.trackCount).map { it to extractor.getTrackFormat(it) }
                .filter { (_, format) -> SubtitleTranslationText.isTextMime(format.getString(MediaFormat.KEY_MIME)) }
            val selected = if (sourceLanguage != null) formats.firstOrNull { (_, f) ->
                ReiAnixTranslationLanguages.normalize(f.getString(MediaFormat.KEY_LANGUAGE)) == sourceLanguage
            } else formats.singleOrNull()
            if (selected == null) return emptyList()
            val mime = selected.second.getString(MediaFormat.KEY_MIME) ?: return emptyList()
            extractor.selectTrack(selected.first)
            val buffer = ByteBuffer.allocate(128 * 1024)
            val deadline = SystemClock.elapsedRealtime() + 1_500L
            val texts = LinkedHashSet<String>()
            repeat(300) {
                currentCoroutineContext().ensureActive()
                if (SystemClock.elapsedRealtime() >= deadline) return texts.toList()
                buffer.clear()
                val count = extractor.readSampleData(buffer, 0)
                if (count < 0 || count > buffer.capacity()) return texts.toList()
                if (count > 0) {
                    val bytes = ByteArray(count)
                    buffer.position(0)
                    buffer.get(bytes)
                    SubtitleTranslationText.sampleText(bytes, mime)?.let(texts::add)
                }
                if (!extractor.advance()) return texts.toList()
            }
            texts.toList()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        } finally {
            extractor.release()
        }
    }
}
