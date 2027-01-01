package com.reianix.reianix_local.data.anilist

import com.reianix.reianix_local.data.artwork.ReiAnixAniListCoverCandidate
import android.app.Application
import org.robolectric.annotation.Config

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class ReiAnixAniListClientTest {
    @Test
    fun parsesTypedAnimeMetadataAndAliases() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {
              "data": {"Page": {"media": [{
                "id": 16498,
                "title": {"romaji":"Shingeki no Kyojin","english":"Attack on Titan","native":"進撃の巨人"},
                "synonyms": ["Attack on Titan"],
                "description": "Humanity fights titans",
                "format": "TV",
                "episodes": 25,
                "status": "FINISHED",
                "averageScore": 84,
                "duration": 24,
                "season": "SPRING",
                "seasonYear": 2013,
                "genres": ["Action", "Drama"],
                "coverImage": {"large":"https://img.example/cover.jpg","extraLarge":"https://img.example/cover-large.jpg"},
                "bannerImage": "https://img.example/banner.jpg",
                "studios": {"nodes":[{"name":"Wit Studio"}]}
              }]}}
            }
        """.trimIndent()))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("Attack on Titan")
        assertTrue(result is AniListResult.Success)
        val anime = (result as AniListResult.Success).value.single()
        assertEquals(16498, anime.id)
        assertEquals("Attack on Titan", anime.preferredTitle)
        assertTrue(anime.synonyms.contains("Shingeki no Kyojin"))
        assertEquals(25, anime.episodes)
        assertEquals(84, anime.averageScore)
        assertEquals(24, anime.durationMinutes)
        assertEquals(listOf("Action", "Drama"), anime.genres)
        assertEquals("https://img.example/cover.jpg", anime.coverLargeUrl)
        assertEquals(listOf("Wit Studio"), anime.studios)
        assertEquals(ReiAnixAniListClient.ENDPOINT, transport.endpoint)
        assertFalse(transport.requestBody?.optString("query").isNullOrBlank())
    }

    @Test
    fun cleartextExtraLargeCoverDoesNotHideSecureLargeVariant() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"Media":{
              "id":16498,
              "title":{"romaji":"Shingeki no Kyojin"},
              "coverImage":{
                "large":"https://img.example/secure-large.jpg",
                "extraLarge":"http://img.example/cleartext-extra-large.jpg"
              }
            }}}
        """.trimIndent()))

        val result = ReiAnixAniListClient(transport, 0).getAnime(16498)
        assertTrue(result is AniListResult.Success)
        val anime = (result as AniListResult.Success).value!!

        assertEquals(null, anime.coverExtraLargeUrl)
        assertEquals("https://img.example/secure-large.jpg", anime.coverLargeUrl)
        assertEquals(
            listOf(ReiAnixAniListCoverCandidate("large", "https://img.example/secure-large.jpg")),
            anime.coverCandidates,
        )
    }

    @Test
    fun cleartextOnlyCoverVariantsAreDiscarded() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"Media":{
              "id":16498,
              "title":{"romaji":"Shingeki no Kyojin"},
              "coverImage":{
                "large":"http://img.example/cleartext-large.jpg",
                "extraLarge":"http://img.example/cleartext-extra-large.jpg"
              }
            }}}
        """.trimIndent()))

        val result = ReiAnixAniListClient(transport, 0).getAnime(16498)
        assertTrue(result is AniListResult.Success)
        val anime = (result as AniListResult.Success).value!!
        assertEquals(null, anime.coverLargeUrl)
        assertEquals(null, anime.coverExtraLargeUrl)
        assertTrue(anime.coverCandidates.isEmpty())
    }

    @Test
    fun searchSendsLiteralGraphQlVariablesAndExpectedJsonValues() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"Page":{"media":[]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("Dorohedoro", limit = 7)

        assertEquals(AniListResult.Success<List<AniListAnime>>(emptyList()), result)
        val body = transport.requestBody!!
        val query = body.getString("query")
        assertTrue(query.contains("\$search"))
        assertTrue(query.contains("\$page"))
        assertTrue(query.contains("\$perPage"))
        assertTrue(query.contains("media(search: \$search, type: ANIME"))
        val variables = body.getJSONObject("variables")
        assertEquals("Dorohedoro", variables.getString("search"))
        assertEquals(1, variables.getInt("page"))
        assertEquals(7, variables.getInt("perPage"))
        assertFalse(query.contains("relations {"))
    }

    @Test
    fun repairSearchDeduplicatesAliasesAndResultsInOneHttpRequest() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"alias0":{"media":[{"id":42,"title":{"romaji":"Example"}}]},
                     "alias1":{"media":[{"id":42,"title":{"romaji":"Example"}},{"id":43,"title":{"romaji":"Other"}}]}}}
        """.trimIndent()))
        val result = ReiAnixAniListClient(transport, 0).searchAnimeAliases(listOf("Example", "Alternative", "Example"))
        assertTrue(result is AniListResult.Success)
        assertEquals(listOf(42, 43), (result as AniListResult.Success).value.map { it.id })
        assertEquals(1, transport.calls)
        val body = transport.requestBody!!
        assertEquals("Example", body.getJSONObject("variables").getString("term0"))
        assertEquals("Alternative", body.getJSONObject("variables").getString("term1"))
        assertTrue(body.getString("query").contains("alias0: Page"))
        assertTrue(body.getString("query").contains("alias1: Page"))
        assertTrue(body.getString("query").contains("format_not: MUSIC"))
        assertTrue(body.getString("query").contains("perPage: 20"))
        assertTrue(body.getString("query").contains("relationType(version: 2)"))
    }

    @Test
    fun repairSearchRejectsPartialAliasResponse() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"alias0":{"media":[]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).searchAnimeAliases(listOf("Original", "Alternative"))
        assertTrue(result is AniListResult.Failure)
        assertEquals(1, transport.calls)

        val relationTransport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"Page":{"media":[{"id":43,"title":{"romaji":"Example II"},"format":"TV",
              "relations":{"edges":[{"relationType":"PREQUEL","node":{"id":42,"format":"TV","title":{"romaji":"Example"}}}]}}]}}}
        """.trimIndent()))
        val related = ReiAnixAniListClient(relationTransport, 0).lookupRepairRelatedAnime(listOf(43, 43))
        assertTrue(related is AniListResult.Success)
        assertEquals(42, (related as AniListResult.Success).value.single().repairRelations?.single()?.id)
        val relationBody = relationTransport.requestBody!!
        assertEquals(43, relationBody.getJSONObject("variables").getJSONArray("ids").getInt(0))
        assertEquals(1, relationBody.getJSONObject("variables").getJSONArray("ids").length())
        assertTrue(relationBody.getString("query").contains("id_in: " + '$' + "ids"))
    }

    @Test
    fun idLookupSendsLiteralIdVariableAndExpectedJsonValue() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"Media":{"id":42,"title":{}}}}"""))
        val result = ReiAnixAniListClient(transport, 0).getAnime(42)

        assertTrue(result is AniListResult.Success)
        assertEquals(42, (result as AniListResult.Success).value?.id)
        val body = transport.requestBody!!
        assertTrue(body.getString("query").contains("\$id"))
        assertTrue(body.getString("query").contains("Media(id: \$id, type: ANIME, isAdult: false)"))
        assertEquals(42, body.getJSONObject("variables").getInt("id"))
    }

    @Test
    fun blankSearchReturnsEmptyWithoutNetworkRequest() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, "{}"))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("   ")
        assertEquals(AniListResult.Success<List<AniListAnime>>(emptyList()), result)
        assertEquals(0, transport.calls)
    }

    @Test
    fun emptyResultsAreSuccessNotNetworkFailure() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"Page":{"media":[]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("does not exist")
        assertEquals(AniListResult.Success<List<AniListAnime>>(emptyList()), result)
    }

    @Test
    fun graphqlErrorsAreReportedSeparately() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"errors":[{"message":"rate limit"}],"data":null}"""))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("anime")
        assertTrue(result is AniListResult.Failure)
        assertTrue((result as AniListResult.Failure).error is AniListError.GraphQl)
    }

    @Test
    fun http429IncludesRetryAfter() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(429, "{}", 30))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("anime")
        assertEquals(AniListError.RateLimited(30), (result as AniListResult.Failure).error)
    }

    @Test
    fun http429WithoutRetryAfterStillPauses() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(429, "{}"))
        val client = ReiAnixAniListClient(transport, 0)
        val result = client.searchAnime("anime")
        assertEquals(AniListError.RateLimited(60), (result as AniListResult.Failure).error)
        // Segunda chamada na pausa nao bate HTTP novo.
        val again = client.searchAnime("anime")
        assertTrue((again as AniListResult.Failure).error is AniListError.RateLimited)
        assertEquals(1, transport.calls)
    }

    @Test
    fun rateLimitHeadersExhaustedWindowPausesUntilReset() = runBlocking {
        val reset = System.currentTimeMillis() / 1000 + 45
        val transport = FakeTransport(AniListHttpResponse(
            200, """{"data":{"Page":{"media":[]}}}""",
            rateLimitPerMinute = 30, rateLimitRemaining = 0,
            rateLimitResetEpochSeconds = reset,
        ))
        val client = ReiAnixAniListClient(transport, 0)
        assertTrue(client.searchAnime("anime") is AniListResult.Success)
        val again = client.searchAnime("anime")
        assertTrue((again as AniListResult.Failure).error is AniListError.RateLimited)
        assertEquals(1, transport.calls)
    }

    @Test
    fun malformedJsonAndMissingDataAreSafeFailures() = runBlocking {
        val malformed = ReiAnixAniListClient(FakeTransport(AniListHttpResponse(200, "{")), 0)
            .searchAnime("anime")
        assertEquals(AniListError.InvalidResponse("Malformed JSON response"), (malformed as AniListResult.Failure).error)

        val missingData = ReiAnixAniListClient(FakeTransport(AniListHttpResponse(200, "{}")), 0)
            .searchAnime("anime")
        assertTrue((missingData as AniListResult.Failure).error is AniListError.InvalidResponse)
    }

    @Test
    fun missingSearchMediaArrayIsInvalidResponseNotEmptyResults() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"Page":{}}}"""))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("anime")
        assertTrue(result is AniListResult.Failure)
        assertTrue((result as AniListResult.Failure).error is AniListError.InvalidResponse)
    }

    @Test
    fun invalidSearchMediaEntriesAreRejectedInsteadOfSilentlyDropped() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"Page":{"media":[{"title":{}}]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("anime")
        assertTrue(result is AniListResult.Failure)
        assertTrue((result as AniListResult.Failure).error is AniListError.InvalidResponse)
    }

    @Test
    fun missingDetailFieldIsInvalidButExplicitNullMeansNoMatch() = runBlocking {
        val missing = ReiAnixAniListClient(
            FakeTransport(AniListHttpResponse(200, """{"data":{}}""")), 0,
        ).getAnime(42)
        assertTrue(missing is AniListResult.Failure)
        assertTrue((missing as AniListResult.Failure).error is AniListError.InvalidResponse)

        val absent = ReiAnixAniListClient(
            FakeTransport(AniListHttpResponse(200, """{"data":{"Media":null}}""")), 0,
        ).getAnime(42)
        assertEquals(AniListResult.Success<AniListAnime?>(null), absent)
    }

    @Test
    fun missingOptionalMetadataDoesNotRejectAnime() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"Media":{"id":7,"title":{}}}}"""))
        val result = ReiAnixAniListClient(transport, 0).getAnime(7)
        assertTrue(result is AniListResult.Success)
        val anime = (result as AniListResult.Success).value!!
        assertEquals(7, anime.id)
        assertEquals("", anime.preferredTitle)
        assertEquals(null, anime.episodes)
        assertTrue(anime.genres.isEmpty())
    }

    @Test
    fun explicitlyAdultSearchResultsAreExcluded() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"Page":{"media":[{"id":17,"isAdult":true,"title":{"romaji":"Blocked"}},{"id":18,"isAdult":false,"title":{"romaji":"Allowed"}}]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).searchAnime("sample")
        assertTrue(result is AniListResult.Success)
        assertEquals(listOf(18), (result as AniListResult.Success).value.map { it.id })
        assertTrue(transport.requestBody!!.getString("query").contains("isAdult: false"))
    }

    @Test
    fun characterPhotoFallsBackToLargeWhenMediumIsMissing() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"Media":{"isAdult":false,"characters":{"edges":[
              {"role":"MAIN","node":{"id":11,"name":{"full":"Hakumei"},
                "image":{"large":"https://img.example/hakumei-large.jpg","medium":null}}},
              {"role":"MAIN","node":{"id":12,"name":{"full":"Mikochi"},
                "image":{"large":"https://img.example/mikochi-large.jpg",
                         "medium":"https://img.example/mikochi-medium.jpg"}}}
            ]}}}}
        """.trimIndent()))
        val result = ReiAnixAniListClient(transport, 0).getCharacters(42)
        assertTrue(result is AniListResult.Success)
        val characters = (result as AniListResult.Success).value
        // Sem medium, a foto vem da large (antes ficava só o nome).
        assertEquals("https://img.example/hakumei-large.jpg", characters[0].imageUrl)
        assertEquals("https://img.example/hakumei-large.jpg", characters[0].largeImageUrl)
        // Com medium, ela é a principal e a large fica de reserva.
        assertEquals("https://img.example/mikochi-medium.jpg", characters[1].imageUrl)
        assertEquals("https://img.example/mikochi-large.jpg", characters[1].largeImageUrl)
        assertTrue(transport.requestBody!!.getString("query").contains("image { large medium }"))
    }

    @Test
    fun cleartextBannerIsDiscardedLikeCleartextCovers() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"Media":{"id":42,"title":{},
              "coverImage":{"large":"https://img.example/large.jpg"},
              "bannerImage":"http://img.example/banner.jpg"}}}
        """.trimIndent()))
        val anime = (ReiAnixAniListClient(transport, 0).getAnime(42)
            as AniListResult.Success).value!!
        assertEquals(null, anime.bannerUrl)
        assertEquals("https://img.example/large.jpg", anime.coverLargeUrl)
    }

    private class FakeTransport(
        private val response: AniListHttpResponse,
    ) : AniListTransport {
        var calls: Int = 0
        var endpoint: String? = null
        var requestBody: JSONObject? = null

        override suspend fun post(endpoint: String, body: JSONObject): AniListHttpResponse {
            calls++
            this.endpoint = endpoint
            requestBody = body
            return response
        }
    }

    @Test
    fun malformedAniListFieldTypesAreReportedAsInvalidResponse() = runBlocking {
        val malformedId = ReiAnixAniListClient(
            FakeTransport(AniListHttpResponse(200, """{"data":{"Page":{"media":[{"id":1.5,"title":{}}]}}}""")),
            0,
        ).searchAnime("anime")
        assertTrue(malformedId is AniListResult.Failure)
        assertTrue((malformedId as AniListResult.Failure).error is AniListError.InvalidResponse)

        val malformedGenres = ReiAnixAniListClient(
            FakeTransport(AniListHttpResponse(200, """{"data":{"Media":{"id":7,"title":{},"genres":"Action"}}}""")),
            0,
        ).getAnime(7)
        assertTrue(malformedGenres is AniListResult.Failure)
        assertTrue((malformedGenres as AniListResult.Failure).error is AniListError.InvalidResponse)

        val fractionalEpisodes = ReiAnixAniListClient(
            FakeTransport(AniListHttpResponse(200, """{"data":{"Media":{"id":7,"title":{},"episodes":12.5}}}""")),
            0,
        ).getAnime(7)
        assertTrue(fractionalEpisodes is AniListResult.Failure)
        assertTrue((fractionalEpisodes as AniListResult.Failure).error is AniListError.InvalidResponse)

        val malformedGenreItem = ReiAnixAniListClient(
            FakeTransport(AniListHttpResponse(200, """{"data":{"Media":{"id":7,"title":{},"genres":["Action",4]}}}""")),
            0,
        ).getAnime(7)
        assertTrue(malformedGenreItem is AniListResult.Failure)
        assertTrue((malformedGenreItem as AniListResult.Failure).error is AniListError.InvalidResponse)
    }

    @Test
    fun discoverAnimeSendsGenreSortAndEpisodeCapAsVariablesAndExcludesAdult() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"Page":{"media":[
              {"id":101,"isAdult":false,"title":{"romaji":"Romance A"},"genres":["Romance"],
               "averageScore":82,"episodes":12,"seasonYear":2020,
               "coverImage":{"large":"https://img.example/a.jpg"}},
              {"id":102,"isAdult":true,"title":{"romaji":"Adult B"},"genres":["Romance"]}
            ]}}}
        """.trimIndent()))
        val result = ReiAnixAniListClient(transport, 0).discoverAnime(
            genre = "Romance",
            sort = AniListDiscoverSort.POPULARITY_DESC,
            limit = 12,
            maxEpisodes = 14,
        )
        assertTrue(result is AniListResult.Success)
        val anime = (result as AniListResult.Success).value
        assertEquals(listOf(101), anime.map { it.id })
        assertEquals(82, anime.single().averageScore)
        val body = transport.requestBody!!
        val query = body.getString("query")
        assertTrue(query.contains("genre_in: \$genres"))
        assertTrue(query.contains("isAdult: false"))
        assertTrue(query.contains("status_not: NOT_YET_RELEASED"))
        assertFalse(query.contains("Romance"))
        val variables = body.getJSONObject("variables")
        assertEquals("Romance", variables.getJSONArray("genres").getString(0))
        assertEquals("POPULARITY_DESC", variables.getJSONArray("sort").getString(0))
        assertEquals(15, variables.getInt("episodesLesser"))
        assertEquals(12, variables.getInt("perPage"))
    }

    @Test
    fun discoverAnimeWithoutGenreOmitsOptionalVariables() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """{"data":{"Page":{"media":[]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).discoverAnime(
            sort = AniListDiscoverSort.TRENDING_DESC,
            limit = 8,
        )
        assertEquals(AniListResult.Success<List<AniListAnime>>(emptyList()), result)
        assertFalse(transport.requestBody!!.getString("query").contains("relations {"))
        val variables = transport.requestBody!!.getJSONObject("variables")
        assertFalse(variables.has("genres"))
        assertFalse(variables.has("episodesLesser"))
        assertFalse(variables.has("popularityLesser"))
        assertFalse(variables.has("popularityGreater"))
        assertFalse(variables.has("tags"))
        assertFalse(variables.has("avoidTags"))
        assertEquals("TRENDING_DESC", variables.getJSONArray("sort").getString(0))
    }

    // seq42: mecha e TAG AniList — tag_in/tag_not_in como
    // variaveis, nunca texto interpolado na query.
    @Test
    fun discoverAnimeSendsTagsAsVariables() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"Page":{"media":[
              {"id":101,"isAdult":false,"title":{"romaji":"Mecha A"},"genres":["Sci-Fi"],
               "averageScore":82,"episodes":12,"seasonYear":2020,
               "coverImage":{"large":"https://img.example/a.jpg"}}
            ]}}}
        """.trimIndent()))
        val result = ReiAnixAniListClient(transport, 0).discoverAnime(
            genre = "Sci-Fi",
            sort = AniListDiscoverSort.POPULARITY_DESC,
            limit = 8,
            tags = listOf("Mecha"),
            avoidTags = listOf("Isekai"),
        )
        assertTrue(result is AniListResult.Success)
        val body = transport.requestBody!!
        val query = body.getString("query")
        assertTrue(query.contains("tag_in: \$tags"))
        assertTrue(query.contains("tag_not_in: \$avoidTags"))
        assertFalse(query.contains("Mecha"))
        val variables = body.getJSONObject("variables")
        assertEquals("Mecha", variables.getJSONArray("tags").getString(0))
        assertEquals("Isekai", variables.getJSONArray("avoidTags").getString(0))
    }

    // Grupo 3 D: avoidGenres viaja como
    // genre_not_in, variavel fechada.
    @Test
    fun discoverAnimeSendsAvoidGenresAsGenreNotIn() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200,
            """{"data":{"Page":{"media":[]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).discoverAnime(
            genre = "Romance",
            limit = 8,
            avoidGenres = listOf("Action", "Horror"),
        )
        assertTrue(result is AniListResult.Success)
        val body = transport.requestBody!!
        assertTrue(
            body.getString("query")
                .contains("genre_not_in: \$avoidGenres"),
        )
        val variables = body.getJSONObject("variables")
        assertEquals(
            listOf("Action", "Horror"),
            (0 until variables
                .getJSONArray("avoidGenres").length())
                .map {
                    variables.getJSONArray("avoidGenres")
                        .getString(it)
                },
        )
    }

    // seq15: faixa "pouco conhecido" viaja como variavel e a
    // popularidade volta parseada p/ ordem crescente.
    @Test
    fun discoverAnimeSendsPopularityBandAsVariables() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200, """
            {"data":{"Page":{"media":[
              {"id":101,"isAdult":false,"title":{"romaji":"Romance A"},"genres":["Romance"],
               "averageScore":82,"popularity":12345,"episodes":12,"seasonYear":2020,"countryOfOrigin":"JP",
               "relations":{"edges":[
                 {"relationType":"SEQUEL","node":{"id":202,"isAdult":false,"type":"ANIME","format":"TV","popularity":250000}},
                 {"relationType":"SOURCE","node":{"id":303,"isAdult":false,"type":"MANGA","format":null,"popularity":900000,"relations":{"edges":[{"relationType":"ADAPTATION","node":{"id":505,"isAdult":false,"type":"ANIME","format":"TV","popularity":400000}}]}}},
                 {"relationType":"CHARACTER","node":{"id":404,"isAdult":false,"type":"ANIME","format":"TV","popularity":350000}}
               ]},
               "coverImage":{"large":"https://img.example/a.jpg"}}
            ]}}}
        """.trimIndent()))
        val result = ReiAnixAniListClient(transport, 0).discoverAnime(
            genre = "Romance",
            sort = AniListDiscoverSort.SCORE_DESC,
            limit = 12,
            popularityLesser = 75_000,
            popularityGreater = 1_000,
            includeFranchisePopularity = true,
        )
        assertTrue(result is AniListResult.Success)
        val anime = (result as AniListResult.Success).value
        assertEquals(12345, anime.single().popularity)
        // Related anime affect franchise popularity; manga and character links do not.
        assertEquals(400000, anime.single().relatedAnimeMaxPopularity)
        assertEquals("JP", anime.single().countryOfOrigin)
        val body = transport.requestBody!!
        val query = body.getString("query")
        assertTrue(query.contains("popularity_lesser: \$popularityLesser"))
        assertTrue(query.contains("popularity_greater: \$popularityGreater"))
        assertTrue(query.contains("relations {"))
        assertTrue(query.contains("node {"))
        assertTrue(query.contains("relations {"))
        assertFalse(query.contains("node { id isAdult type format popularity }"))
        val variables = body.getJSONObject("variables")
        assertEquals(75_000, variables.getInt("popularityLesser"))
        assertEquals(1_000, variables.getInt("popularityGreater"))
    }

    @Test
    fun discoverAnimeFiltersCountryOfOriginWithGraphQlVariable() = runBlocking {
        for (country in listOf("JP", "CN", "KR")) {
            val transport = FakeTransport(AniListHttpResponse(200, """
                {"data":{"Page":{"media":[
                  {"id":101,"isAdult":false,"countryOfOrigin":"$country",
                   "title":{"romaji":"Anime $country"},"genres":["Comedy"],
                   "popularity":8000,"averageScore":78,
                   "coverImage":{"large":"https://img.example/$country.jpg"}}
                ]}}}
            """.trimIndent()))
            val result = ReiAnixAniListClient(transport, 0).discoverAnime(
                genre = "Comedy",
                limit = 4,
                countryOfOrigin = country,
            )
            assertTrue(result is AniListResult.Success)
            val anime = (result as AniListResult.Success).value.single()
            assertEquals(country, anime.countryOfOrigin)
            val body = transport.requestBody!!
            val query = body.getString("query")
            assertTrue(query.contains("countryOfOrigin: \\$countryOfOrigin"))
            assertTrue(query.contains("countryOfOrigin"))
            assertFalse(query.contains("countryOfOrigin: $country"))
            assertEquals(
                country,
                body.getJSONObject("variables").getString("countryOfOrigin"),
            )
        }
    }

    // Print 10779: romance+drama, sem filme, menos
    // de 24 eps e pagina de repesquisa na consulta.
    @Test
    fun discoverAnimeSendsAllGenresExcludedFormatsAndPage() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200,
            """{"data":{"Page":{"media":[]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).discoverAnime(
            genre = "Drama",
            sort = AniListDiscoverSort.SCORE_DESC,
            limit = 50,
            maxEpisodes = 23,
            extraGenres = listOf("Romance"),
            excludedFormats = listOf("MOVIE"),
            page = 2,
        )
        assertTrue(result is AniListResult.Success)
        val body = transport.requestBody!!
        val query = body.getString("query")
        assertTrue(query.contains("format_not_in: \$excludedFormats"))
        assertTrue(query.contains("episodes_lesser: \$episodesLesser"))
        val variables = body.getJSONObject("variables")
        assertEquals(2, variables.getInt("page"))
        assertEquals(24, variables.getInt("episodesLesser"))
        assertEquals(
            listOf("Drama", "Romance"),
            (0 until variables.getJSONArray("genres").length())
                .map { variables.getJSONArray("genres").getString(it) },
        )
        assertTrue(
            (0 until variables.getJSONArray("excludedFormats").length())
                .map {
                    variables.getJSONArray("excludedFormats")
                        .getString(it)
                }.containsAll(listOf("MUSIC", "MOVIE")),
        )
    }
}
 + "countryOfOrigin"))
            assertTrue(query.contains("countryOfOrigin"))
            assertFalse(query.contains("countryOfOrigin: $country"))
            assertEquals(
                country,
                body.getJSONObject("variables").getString("countryOfOrigin"),
            )
        }
    }

    // Print 10779: romance+drama, sem filme, menos
    // de 24 eps e pagina de repesquisa na consulta.
    @Test
    fun discoverAnimeSendsAllGenresExcludedFormatsAndPage() = runBlocking {
        val transport = FakeTransport(AniListHttpResponse(200,
            """{"data":{"Page":{"media":[]}}}"""))
        val result = ReiAnixAniListClient(transport, 0).discoverAnime(
            genre = "Drama",
            sort = AniListDiscoverSort.SCORE_DESC,
            limit = 50,
            maxEpisodes = 23,
            extraGenres = listOf("Romance"),
            excludedFormats = listOf("MOVIE"),
            page = 2,
        )
        assertTrue(result is AniListResult.Success)
        val body = transport.requestBody!!
        val query = body.getString("query")
        assertTrue(query.contains("format_not_in: \$excludedFormats"))
        assertTrue(query.contains("episodes_lesser: \$episodesLesser"))
        val variables = body.getJSONObject("variables")
        assertEquals(2, variables.getInt("page"))
        assertEquals(24, variables.getInt("episodesLesser"))
        assertEquals(
            listOf("Drama", "Romance"),
            (0 until variables.getJSONArray("genres").length())
                .map { variables.getJSONArray("genres").getString(it) },
        )
        assertTrue(
            (0 until variables.getJSONArray("excludedFormats").length())
                .map {
                    variables.getJSONArray("excludedFormats")
                        .getString(it)
                }.containsAll(listOf("MUSIC", "MOVIE")),
        )
    }
}
