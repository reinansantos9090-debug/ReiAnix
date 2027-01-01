package com.reianix.reianix_local.data.reiia

import com.reianix.reianix_local.data.catalog.ReiAnixCatalogAnime
import com.reianix.reianix_local.data.catalog.ReiAnixCatalogSource
import com.reianix.reianix_local.data.catalog.ReiAnixExternalCatalogIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReiKitsuFallbackTest {
    @Test fun kitsuPermanenteAtivo() {
        assertTrue(ReiKitsuToggle.ativo("release"))
        assertTrue(ReiKitsuToggle.ativo("debug"))
    }

    @Test fun fallbackSoSemResultadoAniList() {
        assertTrue(ReiKitsuFallback.deveConsultarKitsu(false, true))
        assertFalse(ReiKitsuFallback.deveConsultarKitsu(true, true))
        assertFalse(ReiKitsuFallback.deveConsultarKitsu(false, false))
    }

    @Test fun franquiaPopularNaoPassaComoDescobertaObscura() {
        // Missing verification is rejected; an explicitly empty relation set
        // is parsed as zero and remains eligible for niche recommendations.
        assertFalse(relatedAnimeFitsLowPopularityBand(null, 10_000))
        assertTrue(relatedAnimeFitsLowPopularityBand(0, 10_000))
        assertTrue(relatedAnimeFitsLowPopularityBand(9_999, 10_000))
        assertFalse(relatedAnimeFitsLowPopularityBand(10_000, 10_000))
        assertFalse(relatedAnimeFitsLowPopularityBand(250_000, 10_000))
    }

    @Test fun origemEPopularidadeSaoObrigatoriasParaRecomendacaoValidada() {
        assertFalse(hasExplicitRecommendationOriginConstraint(
            "me recomenda 4 animes de comédia desconhecidos",
        ))
        assertTrue(hasExplicitRecommendationOriginConstraint(
            "me recomenda anime japonês de comédia",
        ))
        assertTrue(hasExplicitRecommendationOriginConstraint(
            "me recomenda donghua de comédia",
        ))
        assertTrue(hasExplicitRecommendationOriginConstraint(
            "me indica anime coreano de romance",
        ))
        assertTrue(hasExplicitRecommendationOriginConstraint(
            "me recomenda anime de qualquer país",
        ))
        assertEquals("JP", countryOfOriginForRecommendation(
            "me recomenda 4 animes de comédia desconhecidos",
        ))
        assertEquals("CN", countryOfOriginForRecommendation(
            "me recomenda donghua de comédia",
        ))
        assertEquals("CN", countryOfOriginForRecommendation(
            "quero anime chinês de fantasia",
        ))
        assertEquals("CN", countryOfOriginForRecommendation(
            "me recomenda anime da China",
        ))
        assertEquals("CN", countryOfOriginForRecommendation(
            "recommend Chinese anime",
        ))
        assertEquals("KR", countryOfOriginForRecommendation(
            "me indica anime coreano de romance",
        ))
        assertEquals("KR", countryOfOriginForRecommendation(
            "quero anime da Coreia",
        ))
        assertEquals("KR", countryOfOriginForRecommendation(
            "recommend Korean anime",
        ))
        assertEquals(null, countryOfOriginForRecommendation(
            "me recomenda comédia de qualquer país",
        ))
        assertTrue(isReiRecommendationRequest("me recomende quatro animes"))
        assertTrue(isReiRecommendationRequest("me indique comédias"))
        assertTrue(isReiRecommendationRequest("me sugira quatro animes"))
        assertTrue(isReiRecommendationRequest("separa quatro animes"))
        assertFalse(isReiRecommendationRequest("quantos episódios tem Naruto?"))
        assertFalse(isReiRecommendationRequest(
            "entendi, mas onde voce recomenda eu assistir esse anime?",
        ))
        assertTrue(isReiRecommendationRequest(
            "me recomenda 4 animes de comedia bem desconhecidos",
        ))
        assertTrue(recommendationCardHasRequiredOrigin("JP", "JP"))
        assertFalse(recommendationCardHasRequiredOrigin("CN", "JP"))
        assertFalse(recommendationCardHasRequiredOrigin(null, "JP"))
        assertTrue(recommendationCardHasRequiredOrigin(null, null))
        assertTrue(recommendationCardHasRequiredFormat("TV", movieOnly = false, noMovies = true))
        assertFalse(recommendationCardHasRequiredFormat("MOVIE", movieOnly = false, noMovies = true))
        assertFalse(recommendationCardHasRequiredFormat(null, movieOnly = false, noMovies = true))
        assertTrue(recommendationCardHasRequiredFormat("MOVIE", movieOnly = true, noMovies = false))
        assertFalse(recommendationCardHasRequiredFormat("TV", movieOnly = true, noMovies = false))
        assertTrue(recommendationCardFitsLowPopularityBand(1, 0))
        assertTrue(recommendationCardFitsLowPopularityBand(999, 0))
        assertTrue(recommendationCardFitsLowPopularityBand(9_999, 0))
        assertFalse(recommendationCardFitsLowPopularityBand(0, 0))
        assertFalse(recommendationCardFitsLowPopularityBand(10_000, 0))
        assertFalse(recommendationCardFitsLowPopularityBand(80_000, 0))
        assertFalse(recommendationCardFitsLowPopularityBand(10_000, null))
        assertFalse(recommendationCardFitsLowPopularityBand(null, 0))
    }

    @Test fun fallbackKitsuNaoAfrouxaFiltroDeBaixaPopularidade() {
        assertTrue(
            ReiKitsuFallback.deveCompletarComKitsu(
                aniListQtd = 2, cap = 4, toggleAtivo = true,
            ),
        )
        assertFalse(
            ReiKitsuFallback.deveCompletarComKitsu(
                aniListQtd = 2, cap = 4,
                toggleAtivo = true, poucoConhecido = true,
            ),
        )
    }

    @Test fun cardDeclaraFonteCapaSinopse() {
        val card = ReiKitsuFallback.card(
            ReiAnixCatalogAnime(
                source = ReiAnixCatalogSource.KITSU,
                ids = ReiAnixExternalCatalogIds(kitsuId = "1"),
                title = "Cowboy Bebop",
                synopsis = "Space bounty hunters.",
                coverUrl = "https://media.kitsu.app/anime/1/poster.jpg",
                releaseYear = 1998,
                format = "TV",
                episodes = 26,
                averageScore = 82,
            ),
        )
        assertEquals("Cowboy Bebop", card.title)
        assertTrue(card.detail!!.contains("Fonte: Kitsu"))
        assertTrue(card.detail.contains("Sinopse do Kitsu (em inglês):"))
        assertEquals("★ 8,2", card.scoreLabel)
        assertEquals(26, card.episodes)
        assertTrue(card.coverUrl!!.startsWith("https://"))
        assertEquals(null, card.aniListId)
    }

    @Test fun personagensKitsuExigemIdentidadeDoTitulo() {
        assertTrue(
            AiLibraryGateway.casamentoPlaceholder(
                "Kaguya-sama: Love is War",
                "Kaguya-sama: Love is War",
            ),
        )
        assertFalse(
            AiLibraryGateway.casamentoPlaceholder(
                "Kaguya-sama: Love is War",
                "Demon Slayer",
            ),
        )
        // Nome inglês e romaji da mesma obra permanecem compatíveis.
        assertTrue(
            AiLibraryGateway.casamentoPlaceholder(
                "Kaguya-sama: Love is War",
                "Kaguya-sama wa Kokurasetai: Tensai-tachi no Renai Zunousen",
            ),
        )
    }

    @Test fun adultoNaoGanhaCapaKitsuNemMescla() {
        // QA B2: card Kitsu adulto nasce sem
        // capa e a mescla AniList+Kitsu nao
        // devolve capa a adulto de nenhum lado.
        val adulto = ReiKitsuFallback.card(
            ReiAnixCatalogAnime(
                source = ReiAnixCatalogSource.KITSU,
                ids = ReiAnixExternalCatalogIds(kitsuId = "2"),
                title = "Adulto",
                coverUrl = "https://media.kitsu.app/anime/2/poster.jpg",
                genres = listOf("Hentai"),
            ),
        )
        assertEquals(null, adulto.coverUrl)
        assertTrue(adulto.coverUrls.isEmpty())

        val aniAdulto = AiAnimeCard(
            animeId = 0, title = "Adulto",
            aniListId = 9,
            genres = listOf("Hentai"),
        )
        val kitsuComCapa = AiAnimeCard(
            animeId = 0, title = "Adulto",
            detail = "Fonte: Kitsu",
            coverUrl = "https://media.kitsu.app/a.jpg",
            coverUrls = listOf(
                "https://media.kitsu.app/a.jpg",
            ),
        )
        val mesclado = ReiKitsuFallback
            .mesclarCapas(
                listOf(aniAdulto),
                listOf(kitsuComCapa),
            ).single()
        assertEquals(null, mesclado.coverUrl)
        assertTrue(mesclado.coverUrls.isEmpty())

        val aniLimpo = aniAdulto.copy(
            genres = listOf("Romance"),
        )
        val kitsuAdulto = kitsuComCapa.copy(
            genres = listOf("Adult"),
        )
        val semMescla = ReiKitsuFallback
            .mesclarCapas(
                listOf(aniLimpo),
                listOf(kitsuAdulto),
            ).single()
        assertEquals(null, semMescla.coverUrl)
        assertTrue(semMescla.coverUrls.isEmpty())
    }

    @Test fun dedupPlaceholderResolvidoAnosDiferentesNao() {
        val placeholder = AiAnimeCard(
            0, "Horimiya (2021)",
        )
        val resolvido = AiAnimeCard(
            0, "Horimiya", year = 2021,
            genres = listOf("Romance"),
            aniListId = 124080,
            coverUrl = "https://img.example/h.jpg",
            coverUrls = listOf(
                "https://img.example/h.jpg",
            ),
        )
        val dedup = reiDedupCards(
            listOf(placeholder, resolvido),
        )
        assertEquals(1, dedup.size)
        assertEquals(124080, dedup.single().aniListId)
        assertEquals(
            "horimiya",
            reiTituloCardNorm("Horimiya (2021)"),
        )
        // Anos diferentes nao fundem.
        val dois = reiDedupCards(
            listOf(
                resolvido,
                resolvido.copy(
                    year = 2023, aniListId = null,
                    title = "Horimiya",
                ),
            ),
        )
        assertEquals(2, dois.size)
        // completarVagas = dedup: duplicado
        // interno libera vaga pro complemento.
        val vagas = ReiKitsuFallback
            .completarVagas(
                listOf(placeholder, resolvido),
                listOf(
                    AiAnimeCard(
                        0, "Fruits Basket",
                        aniListId = 105334,
                    ),
                ),
                cap = 2,
            )
        assertEquals(
            listOf("Horimiya", "Fruits Basket"),
            vagas.map { it.title },
        )
    }

    @Test fun mesclarCapasNormAmbiguidadeAno() {
        val ani = AiAnimeCard(
            0, "Kaguya-sama: Love is War",
            aniListId = 101921,
            genres = listOf("Comedy"),
        )
        fun kitsu(ano: Int, url: String) =
            AiAnimeCard(
                0, "Kaguya sama Love is War",
                year = ano,
                detail = "Fonte: Kitsu",
                coverUrl = url,
                coverUrls = listOf(url),
            )
        // Sem ano + anos diferentes: ambiguo,
        // nenhuma capa mistura.
        val ambiguo = ReiKitsuFallback
            .mesclarCapas(
                listOf(ani),
                listOf(
                    kitsu(2019, "https://k.example/19.jpg"),
                    kitsu(2020, "https://k.example/20.jpg"),
                ),
            ).single()
        assertTrue(ambiguo.coverUrls.isEmpty())
        // Ano conhecido casa o ano exato.
        val certo = ReiKitsuFallback
            .mesclarCapas(
                listOf(ani.copy(year = 2020)),
                listOf(
                    kitsu(2019, "https://k.example/19.jpg"),
                    kitsu(2020, "https://k.example/20.jpg"),
                ),
            ).single()
        assertEquals(
            listOf("https://k.example/20.jpg"),
            certo.coverUrls,
        )
    }
}
