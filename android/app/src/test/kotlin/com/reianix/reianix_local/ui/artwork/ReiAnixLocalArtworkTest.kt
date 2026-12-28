package com.reianix.reianix_local.ui.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import java.io.File
import org.junit.Test

class ReiAnixLocalArtworkTest {

    @Test
    fun previouslyDecodedPosterIsAvailableAsMemoryPlaceholderOnNavigation() {
        val keys = ArtworkLastSuccessfulMemoryKeys(maxEntries = 2)
        val poster = "/saved/rezero-poster.webp"
        assertEquals("decode-320", keys.placeholderKey("anime:8", "poster", poster, "v1", "decode-320"))
        keys.recordSuccess("anime:8", "poster", poster, "v1", "decode-320")

        // Same validated poster and file revision at different Home/Library sizes.
        assertEquals("decode-320", keys.placeholderKey("anime:8", "poster", poster, "v1", "decode-512"))
    }

    @Test
    fun memoryPlaceholderNeverReusesAnotherAnimeOrAnOldPosterSource() {
        val keys = ArtworkLastSuccessfulMemoryKeys(maxEntries = 2)
        keys.recordSuccess("anime:8", "poster", "/saved/old.webp", "v1", "old-success")

        assertEquals(
            "new-request",
            keys.placeholderKey("anime:9", "poster", "/saved/old.webp", "v1", "new-request"),
        )
        assertEquals(
            "new-request",
            keys.placeholderKey("anime:8", "backdrop", "/saved/old.webp", "v1", "new-request"),
        )
        assertEquals(
            "new-request",
            keys.placeholderKey("anime:8", "poster", "/saved/corrected.webp", "v1", "new-request"),
        )
        // A regenerated file must never display the previous (potentially wrong) poster.
        assertEquals(
            "corrected-request",
            keys.placeholderKey("anime:8", "poster", "/saved/old.webp", "v2", "corrected-request"),
        )
    }

    @Test
    fun rememberedMemoryKeysHaveABoundedSizeAndNeverPinBitmaps() {
        val keys = ArtworkLastSuccessfulMemoryKeys(maxEntries = 2)
        keys.recordSuccess("anime:1", "poster", "a", "v1", "key-a")
        keys.recordSuccess("anime:2", "poster", "b", "v1", "key-b")
        keys.recordSuccess("anime:3", "poster", "c", "v1", "key-c")
        assertEquals("new-a", keys.placeholderKey("anime:1", "poster", "a", "v1", "new-a"))
        assertEquals("key-b", keys.placeholderKey("anime:2", "poster", "b", "v1", "new-b"))
        assertEquals("key-c", keys.placeholderKey("anime:3", "poster", "c", "v1", "new-c"))
    }

    @Test
    fun sampleSizeDownscalesWhenSourceExceedsRequestedDimension() {
        assertEquals(2, calculateSampleSize(1000, 700, 512))
        assertEquals(4, calculateSampleSize(2048, 1200, 512))
        assertEquals(1, calculateSampleSize(512, 300, 512))
        assertEquals(2, calculateSampleSize(513, 300, 512))
    }

    @Test
    fun targetDimensionUsesActualMeasuredSlotAndRetainsExistingCap() {
        assertEquals(320, resolveTargetDimensionPx(900, 280, 320))
        assertEquals(450, resolveTargetDimensionPx(420, 450, 1024))
        assertEquals(512, resolveTargetDimensionPx(0, 0, 512))
        assertEquals(0, resolveTargetDimensionPx(400, 400, 0))
    }

    @Test
    fun artworkCacheKeysStayStableAcrossRecompositionInputs() {
        val memoryA = buildArtworkMemoryCacheKey("anime:10:poster", "https://img/a.jpg", 320, 480)
        val memoryB = buildArtworkMemoryCacheKey("anime:10:poster", "https://img/a.jpg", 322, 484)
        val memoryDifferentSize = buildArtworkMemoryCacheKey("anime:10:poster", "https://img/a.jpg", 512, 768)
        val diskA = buildArtworkDiskCacheKey("https://img/a.jpg")
        val diskB = buildArtworkDiskCacheKey("https://img/a.jpg")

        assertEquals(memoryA, memoryB)
        assertEquals(diskA, diskB)
        assertNotEquals(memoryA, memoryDifferentSize)
        val memoryRevisionA = buildArtworkMemoryCacheKey(
            "episode:42:thumbnail", "/cache/episode.jpg", 320, 180, "1024-1000",
        )
        val memoryRevisionB = buildArtworkMemoryCacheKey(
            "episode:42:thumbnail", "/cache/episode.jpg", 320, 180, "1030-2000",
        )
        val diskRevisionA = buildArtworkDiskCacheKey("/cache/episode.jpg", "1024-1000")
        val diskRevisionB = buildArtworkDiskCacheKey("/cache/episode.jpg", "1030-2000")
        assertNotEquals(memoryRevisionA, memoryRevisionB)
        assertNotEquals(diskRevisionA, diskRevisionB)
    }

    @Test
    fun localArtworkSourceRevisionChangesWhenTheFileIsRegenerated() {
        val file = File.createTempFile("reianix-thumb-revision-", ".jpg")
        try {
            file.writeBytes(byteArrayOf(1, 2, 3, 4))
            val firstRevision = localArtworkSourceRevision(file.absolutePath)

            file.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))
            file.setLastModified(file.lastModified() + 2_000L)
            val secondRevision = localArtworkSourceRevision(file.absolutePath)

            assertNotEquals(firstRevision, secondRevision)
        } finally {
            file.delete()
        }
    }

    @Test
    fun bucketDimensionPxRoundsToNearestStep() {
        assertEquals(320, bucketDimensionPx(320))
        assertEquals(320, bucketDimensionPx(322))
        assertEquals(512, bucketDimensionPx(512))
        assertEquals(0, bucketDimensionPx(0))
    }

    @Test
    fun missingOriginDoesNotCreateAnInvalidCandidateOrPretendToLoad() {
        assertEquals(
            emptyList<String>(),
            artworkCandidates(null, null, null, "file://invalid-remote"),
        )
        assertEquals("none", artworkSourceKind(null))
        assertEquals("remote_http", artworkSourceKind("https://img.example/poster.jpg"))
        assertEquals("content_uri", artworkSourceKind("content://media/poster/1"))
    }

    @Test
    fun episodeThumbnailCandidatesNeverFallBackToRemoteSeriesArtwork() {
        assertEquals(
            listOf("/cache/generated-episode.jpg"),
            artworkCandidatesForType(
                artworkType = "episode_thumbnail",
                localPath = "/cache/generated-episode.jpg",
                fallbackLocalPath = null,
                externalUrl = "https://cdn.example/series-poster.jpg",
                fallbackExternalUrl = "https://cdn.example/backdrop.jpg",
            ),
        )
        assertEquals(
            emptyList<String>(),
            artworkCandidatesForType(
                artworkType = "episode_thumbnail",
                localPath = null,
                fallbackLocalPath = null,
                externalUrl = "https://cdn.example/series-poster.jpg",
                fallbackExternalUrl = null,
            ),
        )
    }

    @Test
    fun disablingInternetArtworkNeverStartsRemoteCoilCandidates() {
        val poster = artworkCandidatesForType(
            artworkType = "poster",
            localPath = "/cache/saved-poster.jpg",
            fallbackLocalPath = null,
            externalUrl = "https://img.example/new-poster.jpg",
            fallbackExternalUrl = "https://img.example/fallback.jpg",
            allowRemoteArtwork = false,
        )
        assertEquals(listOf("/cache/saved-poster.jpg"), poster)

        val enabled = artworkCandidatesForType(
            artworkType = "poster",
            localPath = "/cache/saved-poster.jpg",
            fallbackLocalPath = null,
            externalUrl = "https://img.example/new-poster.jpg",
            fallbackExternalUrl = null,
            allowRemoteArtwork = true,
        )
        assertEquals(listOf("/cache/saved-poster.jpg", "https://img.example/new-poster.jpg"), enabled)
    }

    @Test
    fun composeArtworkPrefersLocalCandidatesBeforeRemoteFallbacks() {
        assertEquals(
            listOf("/cache/poster.jpg", "https://img/a.jpg", "https://img/b.jpg"),
            artworkCandidates("/cache/poster.jpg", null, "https://img/a.jpg", "https://img/b.jpg"),
        )
        assertEquals(
            listOf("/cache/poster.jpg", "https://img/a.jpg", "https://img/b.jpg"),
            artworkCandidates("https://img/a.jpg", "/cache/poster.jpg", "https://img/a.jpg", "https://img/b.jpg"),
        )
        assertEquals(
            listOf("content://media/poster/10", "https://img/a.jpg"),
            artworkCandidates("content://media/poster/10", null, "https://img/a.jpg", "file://invalid-remote"),
        )
        assertEquals(
            emptyList<String>(),
            artworkCandidates("https://img/a.jpg", "https://img/b.jpg", null, "file://invalid-remote"),
        )
    }

    @Test
    fun remoteArtworkChainKeepsThirdCandidateAsLastResort() {
        // Detalhes AniList: extraLarge -> large -> banner, sem duplicar.
        assertEquals(
            listOf(
                "https://img.example/extra-large.jpg",
                "https://img.example/large.jpg",
                "https://img.example/banner.jpg",
            ),
            artworkCandidates(
                null, null,
                "https://img.example/extra-large.jpg",
                "https://img.example/large.jpg",
                "https://img.example/banner.jpg",
            ),
        )
        assertEquals(
            listOf("https://img.example/large.jpg", "https://img.example/banner.jpg"),
            artworkCandidatesForType(
                artworkType = "poster",
                localPath = null,
                fallbackLocalPath = null,
                externalUrl = "https://img.example/large.jpg",
                fallbackExternalUrl = "https://img.example/banner.jpg",
                secondFallbackExternalUrl = "https://img.example/banner.jpg",
            ),
        )
        // Com arte remota desligada, nenhum dos três candidatos entra.
        assertEquals(
            emptyList<String>(),
            artworkCandidatesForType(
                artworkType = "poster",
                localPath = null,
                fallbackLocalPath = null,
                externalUrl = "https://img.example/extra-large.jpg",
                fallbackExternalUrl = "https://img.example/large.jpg",
                secondFallbackExternalUrl = "https://img.example/banner.jpg",
                allowRemoteArtwork = false,
            ),
        )
    }

    @Test
    fun recentRemoteArtworkFailureSkipsOnlyTheFailedFallbackWithoutDelayingFirstAttempt() {
        var now = 1_000L
        val failures = ArtworkRemoteFailureCooldown(retryAfterMillis = 15_000L, nowMillis = { now })
        val sources = listOf("/cache/local.jpg", "https://cdn/a.jpg", "https://cdn/b.jpg")
        assertEquals(0, failures.nextCandidateIndex(sources, 0))
        assertEquals(1, failures.nextCandidateIndex(sources, 1))

        failures.recordFailure(sources[1])
        assertEquals(2, failures.nextCandidateIndex(sources, 1))
        assertEquals(0, failures.nextCandidateIndex(sources, 0))
        now += 14_999L
        assertEquals(2, failures.nextCandidateIndex(sources, 1))
        now += 1L
        assertEquals(1, failures.nextCandidateIndex(sources, 1))
    }

    @Test
    fun lastRemoteCandidateCanBeRetriedAndSuccessClearsCooldown() {
        var now = 10L
        val failures = ArtworkRemoteFailureCooldown(retryAfterMillis = 100L, maxEntries = 1, nowMillis = { now })
        val first = "https://cdn/first.jpg"
        val second = "https://cdn/second.jpg"
        failures.recordFailure(first)
        assertEquals(0, failures.nextCandidateIndex(listOf(first), 0))
        failures.recordFailure(second)
        // Bounded cache evicts the first failure, so the first URL remains eligible.
        assertEquals(0, failures.nextCandidateIndex(listOf(first, second), 0))
        failures.recordFailure(first)
        assertEquals(1, failures.nextCandidateIndex(listOf(first, second), 0))
        failures.recordSuccess(first)
        assertEquals(0, failures.nextCandidateIndex(listOf(first, second), 0))
        failures.recordFailure(first)
        now += 100L
        assertEquals(0, failures.nextCandidateIndex(listOf(first, second), 0))
    }
}
