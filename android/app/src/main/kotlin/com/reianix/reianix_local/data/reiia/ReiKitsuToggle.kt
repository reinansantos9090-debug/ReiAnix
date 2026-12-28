package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.data.catalog.ReiAnixCatalogAnime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Kitsu como segunda fonte das pesquisas do Rei (ordem do
 * Reinan 2026-12-25): so entra quando o AniList falha ou
 * volta vazio, nunca sobrescreve dado do AniList, fonte
 * sempre declarada no card. Toggle permanente;
 * desligado/fora = normal identico. Ganho quem decide e
 * o Galaxy A15 ligado x desligado.
 */
object ReiKitsuToggle {
    private val _ligado = MutableStateFlow(true)
    val ligado: StateFlow<Boolean> = _ligado.asStateFlow()
    fun definir(valor: Boolean) { _ligado.value = valor }
    fun ativo(buildType: String = BuildConfig.BUILD_TYPE): Boolean =
        true // permanente parte do Rei (2026-12-25)
}

/** Mapeamento puro catalogo Kitsu -> card do Rei (testavel). */
object ReiKitsuFallback {
    fun card(anime: ReiAnixCatalogAnime, language: String = "pt"): AiAnimeCard {
        val en = language == "en"
        val detail = buildString {
            val parts = listOfNotNull(
                if (en) "Source: Kitsu" else "Fonte: Kitsu",
                anime.episodes?.takeIf { it > 0 }?.let {
                    if (en) "$it episodes" else "$it episódios"
                },
                anime.format,
            )
            append(parts.joinToString(" · "))
            anime.synopsis?.trim()?.takeIf { it.isNotBlank() }?.let {
                append(
                    if (en) "\nKitsu synopsis (in English): "
                    else "\nSinopse do Kitsu (em inglês): ",
                ).append(it.take(600))
            }
        }
        val chain = listOfNotNull(anime.coverUrl, anime.bannerUrl)
            .filter { it.startsWith("https://") }.distinct()
        return AiAnimeCard(
            animeId = 0,
            title = anime.title.take(120),
            genres = anime.genres.take(8),
            year = anime.releaseYear,
            scoreLabel = anime.averageScore?.takeIf { it > 0 }?.let {
                String.format(
                    Locale(if (en) "en" else "pt", if (en) "US" else "BR"),
                    "★ %.1f", it / 10.0,
                )
            },
            detail = detail,
            coverUrl = chain.firstOrNull(),
            coverUrls = chain,
            statusLabel = anime.status,
            episodes = anime.episodes?.takeIf { it > 0 },
        )
    }

    /** Fallback so com AniList vazio/falho e toggle ativo. */
    fun deveConsultarKitsu(
        aniListTemResultado: Boolean,
        toggleAtivo: Boolean,
    ): Boolean = toggleAtivo && !aniListTemResultado

    /** Complemento: AniList parcial (menos
     * cards que o pedido) o Kitsu preenche as
     * vagas que faltam, AniList principal. */
    fun deveCompletarComKitsu(
        aniListQtd: Int,
        cap: Int,
        toggleAtivo: Boolean,
    ): Boolean = toggleAtivo && aniListQtd < cap
}
