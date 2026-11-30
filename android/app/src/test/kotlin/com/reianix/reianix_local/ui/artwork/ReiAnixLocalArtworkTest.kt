package com.reianix.reianix_local.ui.artwork

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import java.io.File
import org.junit.Test

class ReiAnixLocalArtworkTest {

    @Test
    fun sharedMemoryKeyNeverReusesAnotherSourceRevisionOrDecodeConfiguration() {
        val source = "/saved/poster.webp"
        val key = buildArtworkMemoryCacheKey(source, "v1")
        assertEquals(key, buildArtworkMemoryCacheKey(source, "v1"))
        assertNotEquals(key, buildArtworkMemoryCacheKey("/saved/other.webp", "v1"))
        assertNotEquals(key, buildArtworkMemoryCacheKey(source, "v2"))
        assertNotEquals(key, buildArtworkMemoryCacheKey(source, "v1", allowHardware = false))
        assertNotEquals(key, buildArtworkMemoryCacheKey(source, "v1", decodeScale = coil3.size.Scale.FIT))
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
    fun diskKeyKeepsCommittedHttpCacheAndSeparatesRevisions() {
        val url = "https://img/a.jpg"
        assertEquals("reianix-artwork-disk|" + url, buildArtworkDiskCacheKey(url))
        assertNotEquals(buildArtworkDiskCacheKey(url, "v1"), buildArtworkDiskCacheKey(url, "v2"))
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
    fun artworkSizeUsesConstraintsWithoutExceedingExistingCap() {
        assertEquals(coil3.size.Size(240, 320), constrainArtworkSize(coil3.size.Size(240, 440), 320))
        assertEquals(coil3.size.Size(192, 192), constrainArtworkSize(coil3.size.Size(
            coil3.size.Dimension.Undefined, coil3.size.Dimension.Pixels(192),
        ), 320))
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
