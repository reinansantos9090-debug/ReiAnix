package com.reianix.reianix_local.data.anilist

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReiAnixAniListDescriptionLocalizerTest {
    @Test
    fun validatedTranslationIsPersistedAndReusableWithoutNetwork() = runBlocking {
        val directory = File(System.getProperty("java.io.tmpdir"), "reianix-anilist-" + System.nanoTime())
        assertTrue(directory.mkdirs())
        try {
            val cacheFile = File(directory, "anilist_description_ptbr.json")
            val source = "The story follows a young hero who protects their people from danger every day."
            val translated = "A história acompanha um jovem herói que protege seu povo do perigo todos os dias."
            val firstTransport = FakeTranslationTransport(
                AniListTranslationHttpResponse(
                    200,
                    JSONObject()
                        .put("responseStatus", 200)
                        .put("responseData", JSONObject().put("translatedText", translated))
                        .toString(),
                ),
            )
            val first = ReiAnixAniListDescriptionLocalizer(cacheFile, firstTransport)
            assertEquals(translated, first.localizeToPtBr(source, "en"))
            assertEquals(1, firstTransport.calls)
            assertTrue(cacheFile.isFile)

            val offlineTransport = FakeTranslationTransport(
                AniListTranslationHttpResponse(503, """{"error":"offline"}"""),
            )
            val second = ReiAnixAniListDescriptionLocalizer(cacheFile, offlineTransport)
            assertEquals(translated, second.getCachedDescriptionPtBr(source, "en"))
            assertEquals(0, offlineTransport.calls)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun PortugueseDescriptionIsReturnedWithoutCallingTranslationService() = runBlocking {
        val directory = File(System.getProperty("java.io.tmpdir"), "reianix-anilist-" + System.nanoTime())
        assertTrue(directory.mkdirs())
        try {
            val transport = FakeTranslationTransport(AniListTranslationHttpResponse(500, "{}"))
            val localizer = ReiAnixAniListDescriptionLocalizer(
                File(directory, "anilist_description_ptbr.json"),
                transport,
            )
            val source = "Esta é uma história sobre uma jovem que protege seu povo."
            assertEquals(source, localizer.localizeToPtBr(source, "pt-BR"))
            assertEquals(0, transport.calls)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun normalizationRemovesHtmlWithoutLosingSynopsisText() {
        val localizer = ReiAnixAniListDescriptionLocalizer(
            File(System.getProperty("java.io.tmpdir"), "reianix-unused-" + System.nanoTime() + ".json"),
        )
        val normalized = localizer.normalizeDescription("<p>The <b>story</b> begins.</p><p>Another paragraph.</p>")
        assertTrue(normalized.contains("The story begins."))
        assertTrue(normalized.contains("Another paragraph."))
        assertTrue(!normalized.contains("<p>"))
        assertNotNull(normalized)
    }

    @Test
    fun anonymousQuotaPersistsAcrossInstancesAndRespectsRollingWindow() {
        val directory = File(System.getProperty("java.io.tmpdir"), "reianix-quota-" + System.nanoTime())
        try {
            val file = File(directory, "quota.json")
            var now = 100_000_000L
            val first = ReiAnixMyMemoryQuota(file) { now }
            assertTrue(first.reserve(4_900))
            val reopened = ReiAnixMyMemoryQuota(file) { now }
            assertTrue(reopened.reserve(100))
            assertTrue(!reopened.reserve(1))
            now += ReiAnixMyMemoryQuota.WINDOW_MS
            assertTrue(reopened.reserve(480))
            reopened.pause(60)
            assertTrue(!ReiAnixMyMemoryQuota(file) { now }.reserve(1))
            now += 60_000L
            assertTrue(reopened.reserve(1))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun targetLanguagesHaveIndependentCachesAndEnglishNeedsNoRequest() = runBlocking {
        val directory = File(System.getProperty("java.io.tmpdir"), "reianix-multilang-" + System.nanoTime())
        assertTrue(directory.mkdirs())
        try {
            val source = "The story follows a young hero who protects their people from danger every day."
            val spanish = "La historia sigue a una joven chica que protege a sus personas de peligro."
            val portuguese = "A história acompanha um jovem herói que protege seu povo do perigo todos os dias."
            val transport = FakeTranslationTransport(
                AniListTranslationHttpResponse(200, JSONObject().put("responseStatus", 200)
                    .put("responseData", JSONObject().put("translatedText", spanish)).toString()),
            )
            val cacheFile = File(directory, "anilist_description_ptbr.json")
            val localizer = ReiAnixAniListDescriptionLocalizer(cacheFile, transport)
            assertEquals(source, localizer.localize(source, "en", "en"))
            assertEquals(0, transport.calls)
            assertEquals(spanish, localizer.localize(source, "es", "en"))
            assertEquals(1, transport.calls)
            assertTrue(transport.lastUrl.orEmpty().contains("en%7Ces"))
            assertEquals(null, localizer.getCachedDescription(source, "pt-BR", "en"))
            assertEquals(spanish, localizer.getCachedDescription(source, "es", "en"))
            val ptTransport = FakeTranslationTransport(
                AniListTranslationHttpResponse(200, JSONObject().put("responseStatus", 200)
                    .put("responseData", JSONObject().put("translatedText", portuguese)).toString()),
            )
            val ptLocalizer = ReiAnixAniListDescriptionLocalizer(cacheFile, ptTransport)
            assertEquals(portuguese, ptLocalizer.localizeToPtBr(source, "en"))
            assertEquals(1, ptTransport.calls)
            assertEquals(spanish, ptLocalizer.getCachedDescription(source, "es", "en"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun successfulChunksAreReusedAfterInterruptedTranslation() = runBlocking {
        val directory = File(System.getProperty("java.io.tmpdir"), "reianix-progress-" + System.nanoTime())
        assertTrue(directory.mkdirs())
        try {
            val first = List(6) { "The story follows a young hero who protects their people from danger every day." }.joinToString(" ")
            val second = "The boy and his friends travel through the forest to find a new home."
            val firstPt = List(6) { "A história acompanha um jovem herói que protege seu povo do perigo todos os dias." }.joinToString(" ")
            val secondPt = "O garoto e seus amigos atravessam a floresta para encontrar um novo lar."
            val cacheFile = File(directory, "anilist_description_ptbr.json")
            val combined = "$first $second"
            fun response(text: String) = AniListTranslationHttpResponse(
                200, JSONObject().put("responseStatus", 200)
                    .put("responseData", JSONObject().put("translatedText", text)).toString(),
            )
            var firstCalls = 0
            val failing = ReiAnixAniListDescriptionLocalizer(cacheFile, AniListTranslationTransport {
                if (++firstCalls == 1) response(firstPt) else AniListTranslationHttpResponse(503, "{}")
            })
            assertEquals(null, failing.localize(combined, "pt-BR", "en"))
            assertEquals(2, firstCalls)
            val progress = File(directory, "synopsis_partial_v1").listFiles().orEmpty()
                .filter { it.name.endsWith(".json") }
            assertEquals(1, progress.size)

            // Expire the existing failed-entry backoff without sleeping.
            val root = JSONObject(cacheFile.readText())
            val key = root.keys().next()
            val entry = root.getJSONObject(key).put("retry_after", 0)
            ReiAnixSynopsisCache(cacheFile).saveEntry(key, entry)

            var retryCalls = 0
            val retried = ReiAnixAniListDescriptionLocalizer(cacheFile, AniListTranslationTransport {
                retryCalls++
                response(secondPt)
            })
            assertEquals("$firstPt $secondPt", retried.localize(combined, "pt-BR", "en"))
            assertEquals(1, retryCalls)
            assertEquals(0, File(directory, "synopsis_partial_v1").listFiles().orEmpty().size)
            assertEquals("$firstPt $secondPt", retried.getCachedDescription(combined, "pt-BR", "en"))
        } finally {
            directory.deleteRecursively()
        }
    }

    private class FakeTranslationTransport(
        private val response: AniListTranslationHttpResponse,
    ) : AniListTranslationTransport {
        var calls: Int = 0
        var lastUrl: String? = null

        override suspend fun get(url: String): AniListTranslationHttpResponse {
            calls++
            lastUrl = url
            return response
        }
    }
}
