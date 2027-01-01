package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy
import com.reianix.reianix_local.data.catalog.ReiAnixCatalogAnime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Kitsu como fonte complementar das pesquisas do Rei
 * (ordem do Reinan 2026-12-27, outra IA sem excecoes):
 * AniList tem prioridade e o card/capa principal; o
 * Kitsu completa quando o AniList falha, volta vazio
 * ou parcial (falta vaga), e o contrario quando o
 * Kitsu e a principal e volta parcial. Fonte sempre
 * declarada no card; fonte exclusiva pedida nao tem
 * fallback. Toggle permanente.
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
        // Capa do card Kitsu (juiz 2026-12-27):
        // poster, backdrop e banner na cadeia,
        // http sobe pra https (host do Kitsu
        // serve os dois); sem capa nenhuma o
        // enrich busca pelo titulo na fonte.
        // Adulto bloqueado: cadeia vazia,
        // igual AniList/local (QA B2).
        val chain = if (
            ReiAnixAdultArtworkPolicy
                .blocked(anime.genres)
        ) {
            emptyList()
        } else listOfNotNull(
            anime.coverUrl, anime.backdropUrl,
            anime.bannerUrl,
        ).map { url ->
            if (url.startsWith("http://")) {
                "https://" +
                    url.removePrefix("http://")
            } else {
                url
            }
        }.filter {
            it.startsWith("https://")
        }.distinct()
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
            format = anime.format,
        )
    }

    /** Capa AniList+Kitsu em paralelo (Reinan
     * 2026-12-28: busca capa nos 2, primeiro
     * certo ganha, sem capa errada): card
     * AniList ganha as URLs de capa do card
     * Kitsu de MESMO titulo normalizado (e
     * mesmo ano quando os dois tem ano) como
     * alternativas na cadeia; o prefetch
     * corre todas e a primeira que baixar
     * fica no cache. Titulo diferente nao
     * mistura capa. Adulto bloqueado de
     * qualquer lado nao ganha capa do
     * outro (QA B2). */
    fun mesclarCapas(
        aniCards: List<AiAnimeCard>,
        kitsuCards: List<AiAnimeCard>,
    ): List<AiAnimeCard> {
        if (aniCards.isEmpty() ||
            kitsuCards.isEmpty()
        ) return aniCards
        return aniCards.map { ani ->
            if (ReiAnixAdultArtworkPolicy
                    .blocked(ani.genres)
            ) {
                return@map ani
            }
            // Norm unica + ambiguidade de ano
            // (Grupo 3 E): mesmo titulo com
            // anos diferentes e card sem ano
            // nao mistura capa de outra obra;
            // ano conhecido casa o ano exato
            // (ou candidato sem ano unico).
            val candidatos = kitsuCards.filter {
                reiTituloCardNorm(it.title) ==
                    reiTituloCardNorm(ani.title)
            }
            val kitsu = when {
                candidatos.isEmpty() -> null
                ani.year != null ->
                    candidatos.firstOrNull {
                        it.year == ani.year
                    } ?: candidatos
                        .filter { it.year == null }
                        .singleOrNull()
                candidatos.mapNotNull { it.year }
                    .distinct().size > 1 -> null
                else -> candidatos.first()
            } ?: return@map ani
            if (ReiAnixAdultArtworkPolicy
                    .blocked(kitsu.genres)
            ) {
                return@map ani
            }
            val urls = (
                ani.coverUrls +
                    listOfNotNull(ani.coverUrl) +
                    kitsu.coverUrls +
                    listOfNotNull(kitsu.coverUrl)
                ).distinct()
            if (urls == ani.coverUrls) {
                ani
            } else {
                ani.copy(
                    coverUrl = urls.firstOrNull(),
                    coverUrls = urls,
                )
            }
        }
    }

    /** Consulta complementar com toggle ativo. */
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
        poucoConhecido: Boolean = false,
    ): Boolean = toggleAtivo && !poucoConhecido && aniListQtd < cap

    /** Vice-versa: Kitsu principal parcial, o
     * AniList preenche as vagas que faltam. */
    fun deveCompletarComAniList(
        kitsuQtd: Int,
        cap: Int,
    ): Boolean = kitsuQtd < cap

    /**
     * Preenche as vagas do principal com o
     * complemento, sem duplicar titulo e sem
     * passar do cap. Principal sempre primeiro
     * (card/capa principal dele).
     */
    fun completarVagas(
        principal: List<AiAnimeCard>,
        complemento: List<AiAnimeCard>,
        cap: Int,
    ): List<AiAnimeCard> =
        // Dedup unico (Grupo 3 E):
        // placeholder+resolvido e duplicado
        // interno fundem e liberam vaga pro
        // complemento; anos diferentes nao
        // fundem. Principal primeiro.
        reiDedupCards(principal + complemento)
            .take(cap)
}
