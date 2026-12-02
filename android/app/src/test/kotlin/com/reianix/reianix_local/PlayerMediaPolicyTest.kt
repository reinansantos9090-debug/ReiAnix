package com.reianix.reianix_local

import com.reianix.reianix_local.player.PlayerMediaPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerMediaPolicyTest {
    @Test
    fun preparedLocalTimelineNeedsBothDurationAndSeekability() {
        assertFalse(PlayerMediaPolicy.hasUsableLocalTimeline(Long.MIN_VALUE + 1L, true))
        assertFalse(PlayerMediaPolicy.hasUsableLocalTimeline(0L, true))
        assertFalse(PlayerMediaPolicy.hasUsableLocalTimeline(1_440_000L, false))
        assertTrue(PlayerMediaPolicy.hasUsableLocalTimeline(1_440_000L, true))
    }

    @Test
    fun knownFilenameTakesPrecedenceOverConflictingStorageHints() {
        assertFalse(PlayerMediaPolicy.prefersMpvForSource(
            "auto", "Episode.MP4", "Different.MKV", "Renamed.MKV", "video/x-matroska",
        ))
        assertFalse(PlayerMediaPolicy.prefersMpvForSource(
            "auto", null, "123", "Episode.WEBM", "video/x-matroska",
        ))
        assertTrue(PlayerMediaPolicy.prefersMpvForSource(
            "auto", null, "123", "Episode", "video/x-matroska",
        ))
    }

    @Test
    fun aPreviousItemCannotCheckpointTheIncomingRequest() {
        assertFalse(PlayerMediaPolicy.playbackPositionBelongsToRequest(
            8L, 7L, "episode:2", "episode:1", "content://2", "content://1",
        ))
        assertFalse(PlayerMediaPolicy.playbackPositionBelongsToRequest(
            8L, 7L, "episode:2", "episode:2", "content://2", "content://2",
        ))
        assertFalse(PlayerMediaPolicy.playbackPositionBelongsToRequest(
            8L, 8L, "episode:2", "episode:2", "content://2", "content://old",
        ))
        assertTrue(PlayerMediaPolicy.playbackPositionBelongsToRequest(
            8L, 8L, "episode:2", "episode:2", "content://2", "content://2",
        ))
    }

    @Test
    fun originalFilenameSelectsMpvEvenWhenProviderHidesOrMislabelsFormat() {
        listOf("MKV", "WMV", "FLV", "RMVB", "AVI").forEach { extension ->
            assertTrue(PlayerMediaPolicy.prefersMpvForSource(
                "auto", "Episode 1.$extension", "123", "Episode 1", "video/mp4",
            ))
        }
        assertFalse(PlayerMediaPolicy.prefersMpvForSource(
            "auto", "Episode 2.mp4", "124", "Episode 2", "video/mp4",
        ))
        assertFalse(PlayerMediaPolicy.prefersMpvForSource(
            "media3", "Episode 1.mkv", "123", null, "video/x-matroska",
        ))
        assertTrue(PlayerMediaPolicy.prefersMpvForSource("mpv", "Episode 2.mp4", "124"))
    }

    @Test
    fun automaticEngineSelectsMpvForProblematicFormats() {
        listOf("mkv", "WMV", "flv", "RMVB", "avi").forEach {
            assertTrue(PlayerMediaPolicy.prefersMpv("auto", "episode.$it"))
        }
        listOf("mp4", "webm", "mov", "ts", "unknown").forEach {
            assertFalse(PlayerMediaPolicy.prefersMpv("auto", "episode.$it"))
        }
        assertTrue(PlayerMediaPolicy.prefersMpv("auto", "42", "video/x-matroska"))
        assertTrue(PlayerMediaPolicy.prefersMpv("auto", null, "application/vnd.rn-realmedia-vbr"))
        assertFalse(PlayerMediaPolicy.prefersMpv("auto", null, "video/mp4"))
        assertFalse(PlayerMediaPolicy.prefersMpv("media3", "episode.mkv", "video/x-matroska"))
        assertTrue(PlayerMediaPolicy.prefersMpv("mpv", "episode.mp4"))
        assertEquals("video/vnd.rn-realvideo", PlayerMediaPolicy.resolveVideoMimeType(null, "episode.RMVB"))
    }

    @Test
    fun resolvesFallbackMimeWhenProviderIsGeneric() {
        assertEquals(
            "video/x-matroska",
            PlayerMediaPolicy.resolveVideoMimeType("application/octet-stream", "episode.mkv"),
        )
        assertEquals(
            "video/webm",
            PlayerMediaPolicy.resolveVideoMimeType(null, "episode.webm"),
        )
        assertEquals(
            "video/x-msvideo",
            PlayerMediaPolicy.resolveVideoMimeType("binary/octet-stream", "episode.avi"),
        )
    }

    @Test
    fun preservesValidProviderVideoMime() {
        assertEquals(
            "video/mp4",
            PlayerMediaPolicy.resolveVideoMimeType("video/mp4", "episode.mkv"),
        )
    }

    @Test
    fun doesNotGuessUnknownOrNonVideoProviderMime() {
        assertEquals(
            null,
            PlayerMediaPolicy.resolveVideoMimeType("application/json", "episode.mkv"),
        )
        assertEquals(
            null,
            PlayerMediaPolicy.resolveVideoMimeType(null, "episode.xyz"),
        )
    }

    @Test
    fun resumePositionIsAlwaysSafe() {
        assertEquals(0L, PlayerMediaPolicy.safeResumePosition(-1L, 3_000L))
        assertEquals(0L, PlayerMediaPolicy.safeResumePosition(0L, 3_000L))
        assertEquals(1_000L, PlayerMediaPolicy.safeResumePosition(1_000L, 3_000L))
        assertEquals(2_999L, PlayerMediaPolicy.safeResumePosition(5_000L, 3_000L))
        assertEquals(0L, PlayerMediaPolicy.safeResumePosition(5_000L, 0L))
    }

    @Test
    fun preciseFailureClassificationSeparatesLocalAndMedia3Failures() {
        assertEquals(
            PlayerMediaPolicy.PlaybackFailureKind.MEDIA_NOT_FOUND,
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_IO_FILE_NOT_FOUND",
                listOf("FileNotFoundException"),
            ).kind,
        )
        assertEquals(
            PlayerMediaPolicy.PlaybackFailureKind.PERMISSION,
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_IO_UNSPECIFIED",
                listOf("SecurityException", "SAF_PERMISSION_MISSING"),
            ).kind,
        )
        assertEquals(
            PlayerMediaPolicy.PlaybackFailureKind.PARSER,
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_PARSING_CONTAINER_MALFORMED",
                listOf("UnrecognizedInputFormatException"),
            ).kind,
        )
        assertEquals(
            PlayerMediaPolicy.PlaybackFailureKind.DECODER,
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_DECODER_INIT_FAILED",
                listOf("DecoderInitializationException"),
            ).kind,
        )
        assertEquals(
            PlayerMediaPolicy.PlaybackFailureKind.RENDERER,
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED",
                emptyList(),
            ).kind,
        )
    }

    @Test
    fun preciseRetryPolicyNeverRetriesDeterministicSourceOrDecoderFailures() {
        assertFalse(
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_IO_FILE_NOT_FOUND",
                listOf("FileNotFoundException"),
            ).retryable,
        )
        assertFalse(
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_DECODER_INIT_FAILED",
                listOf("DecoderInitializationException"),
            ).retryable,
        )
        assertTrue(
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_IO_UNSPECIFIED",
                emptyList(),
            ).retryable,
        )
        assertTrue(
            PlayerMediaPolicy.classifyPlaybackFailure(
                "ERROR_CODE_TIMEOUT",
                emptyList(),
            ).retryable,
        )
    }

    @Test
    fun errorClassificationDistinguishesDecoderSourceAndTransientFailures() {
        assertEquals(
            PlayerMediaPolicy.ErrorCategory.DECODER_UNSUPPORTED,
            PlayerMediaPolicy.classifyError("ERROR_CODE_DECODER_INIT_FAILED", listOf("DecoderInitializationException")),
        )
        assertEquals(
            PlayerMediaPolicy.ErrorCategory.SOURCE_UNAVAILABLE,
            PlayerMediaPolicy.classifyError("ERROR_CODE_IO_FILE_NOT_FOUND", listOf("FileNotFoundException")),
        )
        assertEquals(
            PlayerMediaPolicy.ErrorCategory.TRANSIENT,
            PlayerMediaPolicy.classifyError("ERROR_CODE_IO_UNSPECIFIED", emptyList()),
        )
        assertTrue(PlayerMediaPolicy.isRetryable(PlayerMediaPolicy.ErrorCategory.TRANSIENT))
        assertFalse(PlayerMediaPolicy.isRetryable(PlayerMediaPolicy.ErrorCategory.DECODER_UNSUPPORTED))
    }
}
