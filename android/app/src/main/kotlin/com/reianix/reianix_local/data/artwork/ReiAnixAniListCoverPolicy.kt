package com.reianix.reianix_local.data.artwork

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/** A validated AniList poster candidate. The variant is descriptive metadata, not a new provider. */
internal data class ReiAnixAniListCoverCandidate(val variant: String, val url: String)

/**
 * Accept only URLs the Android app can actually fetch. Cleartext HTTP is deliberately
 * rejected so an unusable extraLarge URL cannot suppress a valid HTTPS large variant.
 */
internal fun validReiAnixArtworkHttpUrl(value: String?): String? {
    val candidate = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
    if (candidate.any { it.isWhitespace() || it.isISOControl() }) return null
    val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
    if (!uri.scheme.equals("https", ignoreCase = true)) return null
    if (uri.host.isNullOrBlank() || uri.rawUserInfo != null) return null
    if (uri.port !in -1..65535) return null
    return candidate
}

/** AniList cover variants: extraLarge first, then large; reject invalid and duplicate URLs. */
internal fun resolveAniListCoverCandidates(
    extraLargeUrl: String?,
    largeUrl: String?,
): List<ReiAnixAniListCoverCandidate> =
    listOf("extraLarge" to extraLargeUrl, "large" to largeUrl)
        .mapNotNull { (variant, value) ->
            validReiAnixArtworkHttpUrl(value)?.let { ReiAnixAniListCoverCandidate(variant, it) }
        }
        .distinctBy(ReiAnixAniListCoverCandidate::url)

/** Cadeia de capa do card do Rei: large > extraLarge > banner, so HTTPS
 *  valido, sem duplicata. Large primeiro (Reinan 2026-12-28: capa o mais
 *  rapido possivel sem capa errada; large e menor e baixa antes, a mesma
 *  capa certa). Banner e paisagem: ultimo degrau, nunca o 1o.
 *  Card local chama (null, coverUrl gravado, bannerUrl): o coverUrl
 *  ocupa o degrau "large". */
internal fun reiCardCoverChain(
    extraLargeUrl: String?,
    largeUrl: String?,
    bannerUrl: String?,
): List<String> =
    (listOfNotNull(
        validReiAnixArtworkHttpUrl(largeUrl),
        validReiAnixArtworkHttpUrl(extraLargeUrl),
        validReiAnixArtworkHttpUrl(bannerUrl),
    )).distinct()

/** Stable identity for alternate cover rows, scoped to local anime + AniList + URL. */
internal fun aniListArtworkCandidateKey(
    animeId: Long,
    aniListId: Long,
    url: String,
    artworkType: String = "poster",
): String {
    require(animeId > 0L) { "Anime ID must be positive." }
    require(aniListId > 0L) { "AniList ID must be positive." }
    val material = "reianix|anime:$animeId|anilist:$aniListId|$url|$artworkType|candidate"
    val digest = MessageDigest.getInstance("SHA-256").digest(material.toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { byte -> (byte.toInt() and 0xff).toString(16).padStart(2, '0') }
}

/**
 * An alternate AniList cover is tried only after the primary is absent or failed.
 * Manual/local art is never eligible, and obsolete URLs are never retried.
 */
internal fun canMaterializeAniListFallbackCandidate(
    primaryUrl: String?,
    primaryStatus: String?,
    candidateUrl: String?,
    candidateStatus: String?,
    artworkIsUserOwned: Boolean,
): Boolean {
    val candidate = validReiAnixArtworkHttpUrl(candidateUrl) ?: return false
    val primary = validReiAnixArtworkHttpUrl(primaryUrl)
    if (candidate == primary || artworkIsUserOwned) return false
    val candidateState = candidateStatus?.trim()?.lowercase(Locale.ROOT) ?: return false
    if (candidateState !in setOf("source_candidate", "downloading", "not_requested", "pending", "ready", "failed", "retry_wait")) {
        return false
    }
    if (primary == null) return true
    val primaryState = primaryStatus?.trim()?.lowercase(Locale.ROOT)
    return primaryState == "failed" || primaryState == "retry_wait"
}
