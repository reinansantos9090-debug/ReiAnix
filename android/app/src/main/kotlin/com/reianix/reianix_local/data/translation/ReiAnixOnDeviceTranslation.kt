package com.reianix.reianix_local.data.translation

import android.content.Context
import android.content.res.Configuration
import android.os.SystemClock
import android.util.AtomicFile
import android.util.LruCache
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger

/** Map app locales and common ISO-639 subtitle tags to the ML Kit codes. */
internal object ReiAnixTranslationLanguages {
    private val iso3 by lazy {
        Locale.getISOLanguages().mapNotNull { code ->
            runCatching { Locale(code).getISO3Language() to code }.getOrNull()
        }.toMap()
    }

    fun normalize(tag: String?): String? {
        val raw = tag?.trim()?.lowercase(Locale.ROOT)?.replace('_', '-')?.substringBefore('-')
            ?.takeIf { it.isNotBlank() && it != "und" } ?: return null
        val mapped = when (raw) {
            "nb", "nn", "nob", "nno", "nor" -> "no"
            "fil", "tgl" -> "tl"
            "chi", "zho", "cmn" -> "zh"
            "ger" -> "de"
            "fre" -> "fr"
            "dut" -> "nl"
            "cze" -> "cs"
            "rum" -> "ro"
            "gre" -> "el"
            "may" -> "ms"
            "alb" -> "sq"
            "per" -> "fa"
            "iw" -> "he"
            "in" -> "id"
            else -> iso3[raw] ?: raw
        }
        return TranslateLanguage.fromLanguageTag(mapped)
    }
}

/**
 * One process-wide translation service. The text itself is processed on device;
 * ML Kit downloads only the language models requested by visible content.
 * No translation API key, network text request, or SQLite/catalog mutation.
 */
internal class ReiAnixOnDeviceTranslation private constructor(context: Context) {
    private val app = context.applicationContext
    private val cacheDir = File(app.cacheDir, "on-device-translations-v1")
    private val memory = LruCache<String, String>(512)
    private val cacheLock = Any()
    private var writes = 0
    private val clientLock = Any()
    private val clients = LinkedHashMap<String, Entry>(4, 0.75f, true)
    private val permits = Semaphore(2)
    private val identifier by lazy { LanguageIdentification.getClient() }
    private val directExecutor = Executor { it.run() }

    private class Entry(val translator: Translator) {
        var users = 0
        val pending = AtomicInteger(0)
        var modelTask: Task<Void>? = null
        var retryAt = 0L
    }

    // ML Kit's translation terms restrict embedded devices; leave original text
    // untouched on TV, automotive, watch and appliance builds.
    fun isAvailable(): Boolean {
        val type = app.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        return type == Configuration.UI_MODE_TYPE_NORMAL ||
            type == Configuration.UI_MODE_TYPE_UNDEFINED
    }

    suspend fun identify(text: String, hint: String? = null): String? =
        withContext(Dispatchers.IO) {
            if (!isAvailable()) return@withContext null
            ReiAnixTranslationLanguages.normalize(hint)?.let { return@withContext it }
            if (text.none(Char::isLetter)) return@withContext null
            try {
                ReiAnixTranslationLanguages.normalize(identifier.identifyLanguage(text.take(4000)).await())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            } catch (_: LinkageError) {
                null
            }
        }

    /** Start an automatic model download as soon as the selected subtitle language is known. */
    suspend fun prepare(sourceTag: String?, targetTag: String): Boolean = withContext(Dispatchers.IO) {
        if (!isAvailable()) return@withContext false
        val source = ReiAnixTranslationLanguages.normalize(sourceTag) ?: return@withContext false
        val target = ReiAnixTranslationLanguages.normalize(targetTag) ?: return@withContext false
        if (source == target) return@withContext true
        val entry = try {
            acquire(source, target)
        } catch (_: Exception) {
            null
        } catch (_: LinkageError) {
            null
        } ?: return@withContext false
        try {
            val task = modelTask(entry) ?: return@withContext false
            task.await()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        } catch (_: LinkageError) {
            false
        } finally {
            synchronized(clientLock) { entry.users-- }
        }
    }

    suspend fun translate(text: String, targetTag: String, sourceHint: String? = null): String? =
        withContext(Dispatchers.IO) {
            if (!isAvailable()) return@withContext text
            val original = text.trim()
            if (original.isBlank() || original.none(Char::isLetter)) return@withContext text
            if (original.length > 32_000) return@withContext null
            val target = ReiAnixTranslationLanguages.normalize(targetTag) ?: return@withContext text
            val source = identify(original, sourceHint) ?: return@withContext null
            if (source == target) return@withContext text
            val key = sha256(source + "|" + target + "|" + original)
            cached(key)?.let { return@withContext it }
            permits.withPermit {
                cached(key)?.let { return@withPermit it }
                val entry = try {
                    acquire(source, target)
                } catch (_: Exception) {
                    null
                } catch (_: LinkageError) {
                    null
                } ?: return@withPermit null
                try {
                    val model = modelTask(entry) ?: return@withPermit null
                    model.await()
                    val task = track(entry, entry.translator.translate(original))
                    val translated = task.await().trim().takeIf { it.isNotBlank() && it.length <= 64_000 }
                        ?: return@withPermit null
                    save(key, translated)
                    translated
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    synchronized(entry) {
                        entry.retryAt = SystemClock.elapsedRealtime() + 30_000L
                        if (entry.modelTask?.isComplete == true) entry.modelTask = null
                    }
                    null
                } catch (_: LinkageError) {
                    synchronized(entry) { entry.retryAt = SystemClock.elapsedRealtime() + 60_000L }
                    null
                } finally {
                    synchronized(clientLock) { entry.users-- }
                }
            }
        }

    private fun acquire(source: String, target: String): Entry? = synchronized(clientLock) {
        val key = "$source|$target"
        val existing = clients[key]
        if (existing != null) {
            existing.users++
            return@synchronized existing
        }
        if (clients.size >= 2) {
            val idle = clients.entries.firstOrNull { it.value.users == 0 && it.value.pending.get() == 0 }
                ?: return@synchronized null
            clients.remove(idle.key)
            runCatching { idle.value.translator.close() }
        }
        val entry = Entry(
            Translation.getClient(
                TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build(),
            ),
        )
        entry.users = 1
        clients[key] = entry
        entry
    }

    private fun modelTask(entry: Entry): Task<Void>? = synchronized(entry) {
        if (SystemClock.elapsedRealtime() < entry.retryAt) return@synchronized null
        val existing = entry.modelTask
        if (existing != null && (!existing.isComplete || existing.isSuccessful)) return@synchronized existing
        val task = track(
            entry,
            entry.translator.downloadModelIfNeeded(DownloadConditions.Builder().build()),
        )
        entry.modelTask = task
        task.addOnCompleteListener(directExecutor) {
            if (!it.isSuccessful) synchronized(entry) {
                if (entry.modelTask === it) entry.retryAt = SystemClock.elapsedRealtime() + 30_000L
            }
        }
        task
    }

    private fun <T> track(entry: Entry, task: Task<T>): Task<T> {
        entry.pending.incrementAndGet()
        task.addOnCompleteListener(directExecutor) { entry.pending.decrementAndGet() }
        return task
    }

    private fun cached(key: String): String? = synchronized(cacheLock) {
        memory.get(key)?.let { return@synchronized it }
        val file = File(cacheDir, key)
        runCatching {
            if (!file.isFile || file.length() !in 1L..256_000L) return@runCatching null
            val value = AtomicFile(file).readFully().toString(Charsets.UTF_8).takeIf(String::isNotBlank)
            value?.let { memory.put(key, it) }
            value
        }.getOrNull()
    }

    private fun save(key: String, text: String) = synchronized(cacheLock) {
        memory.put(key, text)
        runCatching {
            if (!cacheDir.isDirectory && !cacheDir.mkdirs()) return@runCatching
            val atomic = AtomicFile(File(cacheDir, key))
            val stream = atomic.startWrite()
            try {
                stream.write(text.toByteArray(Charsets.UTF_8))
                atomic.finishWrite(stream)
            } catch (failure: Exception) {
                atomic.failWrite(stream)
                throw failure
            }
            if (++writes % 128 == 1) {
                val files = cacheDir.listFiles().orEmpty().filter { it.isFile && it.name.length == 64 }
                    .sortedByDescending { it.lastModified() }
                var bytes = 0L
                files.forEachIndexed { index, file ->
                    bytes += file.length()
                    if (index >= 12_000 || bytes > 24L * 1024 * 1024) file.delete()
                }
            }
        }
        Unit
    }

    companion object {
        @Volatile private var instance: ReiAnixOnDeviceTranslation? = null
        fun from(context: Context): ReiAnixOnDeviceTranslation = instance ?: synchronized(this) {
            instance ?: ReiAnixOnDeviceTranslation(context).also { instance = it }
        }

        private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    }
}
