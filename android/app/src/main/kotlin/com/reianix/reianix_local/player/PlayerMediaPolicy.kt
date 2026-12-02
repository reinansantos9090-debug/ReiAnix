package com.reianix.reianix_local.player
import java.util.Locale

/** Pure playback policy helpers; no I/O, Android state, network, or player ownership. */
internal object PlayerMediaPolicy {
    enum class ErrorCategory {
        SOURCE_UNAVAILABLE,
        DECODER_UNSUPPORTED,
        TRANSIENT,
        NON_RECOVERABLE,
        UNKNOWN,
    }

    /**
     * Fine-grained playback failure classes used by diagnostics and retry policy.
     * These deliberately remain a single flat classification instead of introducing
     * a parallel error hierarchy.
     */
    enum class PlaybackFailureKind {
        MEDIA_NOT_FOUND,
        PERMISSION,
        SOURCE,
        PARSER,
        DECODER,
        CODEC,
        RENDERER,
        TIMEOUT,
        LIFECYCLE,
        STALE,
        UNKNOWN,
    }

    data class ErrorClassification(
        val kind: PlaybackFailureKind,
        val legacyCategory: ErrorCategory,
        val retryable: Boolean,
    )

    private val mpvFirstExtensions = setOf("mkv", "wmv", "flv", "rmvb", "avi")
    private val mpvFirstMimeTypes = setOf(
        "video/x-matroska", "video/matroska",
        "video/x-ms-wmv", "video/wmv",
        "video/x-flv", "video/flv",
        "video/vnd.rn-realvideo", "video/x-pn-realvideo", "video/x-realvideo",
        "application/vnd.rn-realmedia", "application/vnd.rn-realmedia-vbr",
        "video/x-msvideo", "video/avi", "video/msvideo", "video/vnd.avi",
    )

    private val media3FirstExtensions = setOf(
        "mp4", "m4v", "webm", "mov", "mpeg", "mpg", "mpe", "ts", "m2ts", "mts",
        "3gp", "3g2", "3gpp", "ogv", "vob", "asf", "f4v", "divx", "mk3d",
    )

    // A known extension outranks a potentially stale provider MIME.
    fun mpvPreferenceForFileName(fileName: String?): Boolean? {
        val ext = fileName?.substringAfterLast('.', "")?.trim()?.lowercase(Locale.ROOT)
        if (ext in mpvFirstExtensions) return true
        if (ext in media3FirstExtensions) return false
        return null
    }

    fun prefersMpv(
        engineMode: String,
        displayName: String?,
        providerMime: String? = null,
    ): Boolean = when (engineMode) {
        "mpv" -> true
        "auto" -> mpvPreferenceForFileName(displayName)
            ?: (providerMime?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT) in mpvFirstMimeTypes)
        else -> false
    }

    /** The catalog filename is independent of the episode title and opaque storage URI. */
    fun prefersMpvForSource(
        engineMode: String,
        catalogFileName: String?,
        uriFileName: String?,
        providerFileName: String? = null,
        providerMime: String? = null,
    ): Boolean = resolveMpvForSource(engineMode, catalogFileName, { null }, uriFileName, { providerFileName }, { providerMime })

    fun resolveMpvForSource(
        engineMode: String,
        requestedFileName: String?,
        catalogFileName: () -> String?,
        uriFileName: String?,
        providerFileName: () -> String?,
        providerMime: () -> String?,
    ): Boolean = when (engineMode) {
        "mpv" -> true
        "auto" -> mpvPreferenceForFileName(requestedFileName)
            ?: mpvPreferenceForFileName(catalogFileName())
            ?: mpvPreferenceForFileName(uriFileName)
            ?: mpvPreferenceForFileName(providerFileName())
            ?: prefersMpv(engineMode, null, providerMime())
        else -> false
    }

    fun playbackPositionBelongsToRequest(
        requestGeneration: Long,
        dispatchedGeneration: Long,
        expectedMediaId: String,
        attachedMediaId: String?,
        expectedUri: String,
        attachedUri: String?,
    ): Boolean = requestGeneration == dispatchedGeneration &&
        expectedMediaId.isNotBlank() && expectedMediaId == attachedMediaId &&
        expectedUri.isNotBlank() && expectedUri == attachedUri

    /** Only evaluate a prepared local VOD, never a buffering or live timeline. */
    fun hasUsableLocalTimeline(durationMs: Long, seekable: Boolean): Boolean =
        durationMs > 0L && seekable

    fun resolveVideoMimeType(providerMime: String?, displayName: String?): String? {
        val provider = providerMime?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (provider.startsWith("video/")) {
            return provider
        }
        if (provider.isNotBlank() &&
            provider !in setOf("application/octet-stream", "binary/octet-stream", "application/binary")
        ) {
            return provider.takeIf { it.startsWith("video/") }
        }

        val extension = displayName
            ?.substringAfterLast('.', "")
            ?.trim()
            ?.lowercase(Locale.ROOT)
            .orEmpty()
        return when (extension) {
            "mp4", "m4v" -> "video/mp4"
            "mkv", "mk3d" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "mpeg", "mpg", "mpe" -> "video/mpeg"
            "ts", "m2ts", "mts" -> "video/mp2t"
            "3gp", "3gpp" -> "video/3gpp"
            "flv" -> "video/x-flv"
            "wmv" -> "video/x-ms-wmv"
            "rmvb" -> "video/vnd.rn-realvideo"
            else -> null
        }
    }

    fun safeResumePosition(requestedMs: Long, durationMs: Long): Long {
        if (requestedMs <= 0L || durationMs <= 0L) return 0L
        val lastPlayable = (durationMs - 1L).coerceAtLeast(0L)
        return requestedMs.coerceIn(0L, lastPlayable)
    }

    /**
     * Compatibility classifier kept for the earlier earlier validation stage 1-27 tests/contracts.
     * earlier validation stage 28 uses classifyPlaybackFailure for the more precise reason.
     */
    fun classifyError(errorCodeName: String?, causeNames: List<String> = emptyList()): ErrorCategory {
        val code = errorCodeName.orEmpty().uppercase(Locale.ROOT)
        val causes = causeNames.joinToString(" ").uppercase(Locale.ROOT)
        val combined = "$code $causes"
        return when {
            combined.contains("DECODER") ||
                combined.contains("MEDIACODEC") -> ErrorCategory.DECODER_UNSUPPORTED
            combined.contains("SOURCE") &&
                (combined.contains("NOT_FOUND") || combined.contains("UNAVAILABLE")) -> ErrorCategory.SOURCE_UNAVAILABLE
            combined.contains("SECURITY") ||
                combined.contains("PERMISSION") ||
                combined.contains("FILE_NOT_FOUND") ||
                combined.contains("NO_PERMISSION") -> ErrorCategory.SOURCE_UNAVAILABLE
            code.startsWith("ERROR_CODE_IO_") ||
                combined.contains("IOEXCEPTION") ||
                combined.contains("TIMEOUT") -> ErrorCategory.TRANSIENT
            combined.contains("MALFORMED") ||
                combined.contains("UNSUPPORTED_FORMAT") ||
                combined.contains("PARSER") -> ErrorCategory.NON_RECOVERABLE
            else -> ErrorCategory.UNKNOWN
        }
    }

    fun classifyPlaybackFailure(
        errorCodeName: String?,
        causeNames: List<String> = emptyList(),
        messages: List<String> = emptyList(),
        rendererIndex: Int? = null,
    ): ErrorClassification {
        val code = errorCodeName.orEmpty().uppercase(Locale.ROOT)
        val causes = causeNames.joinToString(" ").uppercase(Locale.ROOT)
        val details = messages.joinToString(" ").uppercase(Locale.ROOT)
        val combined = "$code $causes $details"

        val kind = when {
            combined.contains("STALE") ||
                combined.contains("LIFECYCLE") ||
                combined.contains("SESSION_INVALID") ->
                PlaybackFailureKind.LIFECYCLE

            combined.contains("FILE_NOT_FOUND") ||
                combined.contains("NO_SUCH_FILE") ||
                combined.contains("ENOENT") ||
                combined.contains("ITEM_UNAVAILABLE") ||
                combined.contains("MEDIASTORE_ITEM_UNAVAILABLE") ->
                PlaybackFailureKind.MEDIA_NOT_FOUND

            combined.contains("PERMISSION") ||
                combined.contains("SECURITY") ||
                combined.contains("ACCESS_DENIED") ||
                combined.contains("EACCES") ||
                combined.contains("SAF_PERMISSION") ||
                combined.contains("STORAGE_PERMISSION") ->
                PlaybackFailureKind.PERMISSION

            combined.contains("TIMEOUT") ->
                PlaybackFailureKind.TIMEOUT

            combined.contains("DECODER_INIT") ||
                combined.contains("DECODER_QUERY") ||
                combined.contains("DECODING_FAILED") ||
                combined.contains("MEDIACODEC") ||
                combined.contains("DECODER") ->
                PlaybackFailureKind.DECODER

            combined.contains("UNSUPPORTED_CODEC") ||
                combined.contains("CODEC") ->
                PlaybackFailureKind.CODEC

            combined.contains("VIDEO_FRAME_PROCESSING") ||
                combined.contains("RENDERER") ||
                (rendererIndex != null && rendererIndex >= 0) ->
                PlaybackFailureKind.RENDERER

            combined.contains("PARSING_") ||
                combined.contains("PARSER") ||
                combined.contains("MALFORMED") ||
                combined.contains("UNRECOGNIZED_INPUT") ||
                combined.contains("UNSUPPORTED_FORMAT") ->
                PlaybackFailureKind.PARSER

            combined.contains("MEDIA_URI_INVALID") ||
                combined.contains("PROVIDER_UNAVAILABLE") ||
                code.startsWith("ERROR_CODE_IO_") ||
                combined.contains("IOEXCEPTION") ||
                combined.contains("DATASOURCE") ||
                combined.contains("DATA_SOURCE") ||
                combined.contains("SOURCE") ->
                PlaybackFailureKind.SOURCE

            else ->
                PlaybackFailureKind.UNKNOWN
        }

        val legacyCategory = when (kind) {
            PlaybackFailureKind.MEDIA_NOT_FOUND,
            PlaybackFailureKind.PERMISSION,
            PlaybackFailureKind.SOURCE -> ErrorCategory.SOURCE_UNAVAILABLE
            PlaybackFailureKind.TIMEOUT -> ErrorCategory.TRANSIENT
            PlaybackFailureKind.DECODER,
            PlaybackFailureKind.CODEC -> ErrorCategory.DECODER_UNSUPPORTED
            PlaybackFailureKind.PARSER,
            PlaybackFailureKind.RENDERER -> ErrorCategory.NON_RECOVERABLE
            PlaybackFailureKind.LIFECYCLE,
            PlaybackFailureKind.STALE,
            PlaybackFailureKind.UNKNOWN -> ErrorCategory.UNKNOWN
        }

        // Retrying is intentionally narrow. Missing files, revoked permissions,
        // parser failures and decoder/renderer failures are deterministic for the
        // current source/device and must not be retried as a masking mechanism.
        val retryable = when (kind) {
            PlaybackFailureKind.TIMEOUT -> true
            PlaybackFailureKind.SOURCE ->
                code.contains("IO_UNSPECIFIED") ||
                    code.contains("CONNECTION_CLOSED") ||
                    details.contains("TEMPORARY")
            else -> false
        }

        return ErrorClassification(
            kind = kind,
            legacyCategory = legacyCategory,
            retryable = retryable,
        )
    }

    fun isRetryableFailure(kind: PlaybackFailureKind): Boolean =
        when (kind) {
            PlaybackFailureKind.TIMEOUT,
            PlaybackFailureKind.SOURCE -> true
            else -> false
        }

    fun isRetryable(category: ErrorCategory): Boolean = when (category) {
        ErrorCategory.SOURCE_UNAVAILABLE,
        ErrorCategory.TRANSIENT,
        ErrorCategory.UNKNOWN -> true
        ErrorCategory.DECODER_UNSUPPORTED,
        ErrorCategory.NON_RECOVERABLE -> false
    }
}
