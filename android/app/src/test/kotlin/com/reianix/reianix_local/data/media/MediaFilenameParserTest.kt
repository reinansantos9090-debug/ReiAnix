package com.reianix.reianix_local.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFilenameParserTest {
    @org.junit.Test
    fun portugueseLevelNumberIsPartOfAnimeName() {
        val parsed = MediaFilenameParser.parseVideoPath("Minha História de Amor com Yamada-kun Nível 999 (2023) - E02.mkv")
        org.junit.Assert.assertTrue(parsed.animeTitle.contains("999"))
        org.junit.Assert.assertEquals(2.0, parsed.episodeNumber ?: -1.0, 0.0)
        val withoutEpisode = MediaFilenameParser.parseVideoPath("Minha História de Amor com Yamada-kun Nível 999 (2023).mkv")
        org.junit.Assert.assertTrue(withoutEpisode.animeTitle.contains("999"))
        org.junit.Assert.assertNull(withoutEpisode.episodeNumber)
    }

    @Test
    fun simpleTitleRemainsPartialWithoutInventingEpisodeOrSeason() {
        val parsed = MediaFilenameParser.parseVideoPath("Cowboy Bebop.mkv")

        assertEquals("Cowboy Bebop", parsed.animeTitle)
        assertEquals("Cowboy Bebop.mkv", parsed.originalFileName)
        assertEquals("Cowboy Bebop", parsed.baseName)
        assertNull(parsed.season)
        assertNull(parsed.episodeNumber)
        assertEquals(ParsedMediaKind.UNKNOWN, parsed.kind)
        assertTrue(parsed.unknownFields.contains(ParsedMediaField.SEASON))
        assertTrue(parsed.unknownFields.contains(ParsedMediaField.EPISODE_NUMBER))
    }

    @Test
    fun explicitEpisodeMarkersSupportOneAndMultipleDigits() {
        val oneDigit = MediaFilenameParser.parseVideoPath("Frieren Episode 1.mkv")
        val multipleDigits = MediaFilenameParser.parseVideoPath("One Piece EP1100.mkv")

        assertEquals(1.0, oneDigit.episodeNumber!!, 0.0)
        assertEquals(1, oneDigit.season)
        assertEquals("episode_marker", oneDigit.identificationSource)
        assertEquals(1100.0, multipleDigits.episodeNumber!!, 0.0)
    }

    @Test
    fun seasonEpisodeAndAlternateSeparatorsAreRecognized() {
        val sxxexx = MediaFilenameParser.parseVideoPath("Anime S02E03.mkv")
        val tempEpisode = MediaFilenameParser.parseVideoPath("Anime Temporada_02_EP-003v2.mkv")
        val cross = MediaFilenameParser.parseVideoPath("Anime 2x03.mkv")

        assertEquals(2, sxxexx.season)
        assertEquals(3.0, sxxexx.episodeNumber!!, 0.0)
        assertEquals(2, tempEpisode.season)
        assertEquals(3.0, tempEpisode.episodeNumber!!, 0.0)
        assertEquals(2, cross.season)
        assertEquals(3.0, cross.episodeNumber!!, 0.0)
    }

    @Test
    fun releaseGroupResolutionCodecAndAudioTokensAreExposed() {
        val parsed = MediaFilenameParser.parseVideoPath(
            "[SubsPlease] One.Piece.S02E03.Title.1080p.WEB-DL.x265.Dual.Audio.pt-BR.mkv"
        )

        assertEquals("One Piece", parsed.animeTitle)
        assertEquals("Title", parsed.displayTitle)
        assertTrue(parsed.technicalTokens.any { it.equals("1080p", ignoreCase = true) })
        assertTrue(parsed.technicalTokens.any { it.equals("WEB-DL", ignoreCase = true) })
        assertTrue(parsed.technicalTokens.any { it.equals("x265", ignoreCase = true) })
        assertTrue(parsed.technicalTokens.any { it.contains("audio", ignoreCase = true) })
        assertTrue(parsed.technicalTokens.any { it.equals("pt-BR", ignoreCase = true) })
        assertEquals(MediaIdentificationConfidence.HIGH, parsed.fieldConfidence[ParsedMediaField.EPISODE_NUMBER])
    }

    @Test
    fun organizationFolderIsNotMistakenForAnimeTitle() {
        val folderOnly = MediaFilenameParser.parseVideoPath(
            "/library/Home Animes/Episode 01.mkv",
            "/library",
        )
        val nestedAnime = MediaFilenameParser.parseVideoPath(
            "/library/Home Animes/Nyaight of the Living Cat/Episode 01.mkv",
            "/library",
        )

        assertEquals("Arquivo não identificado", folderOnly.animeTitle)
        assertEquals("Nyaight of the Living Cat", nestedAnime.animeTitle)
        assertEquals("Episode 01.mkv", folderOnly.originalFileName)
    }

    @Test
    fun everyLegacyVideoExtensionIsRecognizedCaseInsensitively() {
        val expected = setOf(".mp4", ".mkv", ".webm", ".avi", ".mov", ".m4v", ".ts", ".m2ts", ".flv", ".wmv", ".rmvb")

        assertEquals(expected, MediaFilenameParser.supportedVideoExtensions)
        expected.forEach { extension ->
            assertTrue(
                "$extension should be supported",
                MediaFilenameParser.parseVideoPath("Show Episode 01${extension.uppercase()}").isSupportedVideoExtension
            )
        }
        assertFalse(MediaFilenameParser.parseVideoPath("Show Episode 01.xyz").isSupportedVideoExtension)
        assertFalse(MediaFilenameParser.parseVideoPath("Show Episode 01").isSupportedVideoExtension)
    }

    @Test
    fun unknownExtensionDoesNotPreventSafeNameParsing() {
        val parsed = MediaFilenameParser.parseVideoPath("Show Episode 12.xyz")

        assertEquals("Show", parsed.animeTitle)
        assertEquals(12.0, parsed.episodeNumber!!, 0.0)
        assertEquals(".xyz", parsed.extension)
        assertFalse(parsed.isSupportedVideoExtension)
    }

    @Test
    fun episodeDisplayTitlePreservesOrdinaryWordsWhileRemovingTechnicalTokens() {
        val parsed = MediaFilenameParser.parseVideoPath(
            "Show Episode 03 - Complete Batch 1080p WEB-DL.mkv"
        )

        // core.library_parser._episode_title_after removes release tokens, not
        // words such as "Complete" or "Batch" that happen to also be title text.
        assertEquals("Complete Batch", parsed.displayTitle)
    }

    @Test
    fun episodeDisplayTitleFallsBackWhenSuffixHasOnlyVersionNumber() {
        val parsed = MediaFilenameParser.parseVideoPath("Show Episode 03 - v2.mkv")

        assertEquals("Show", parsed.displayTitle)
    }

    @Test
    fun titleAndTechnicalNormalizationPreserveUnicodeText() {
        val accented = MediaFilenameParser.parseVideoPath("Café des Étoiles Episode 02.mkv")
        val japanese = MediaFilenameParser.parseVideoPath("/library/進撃の巨人/Season 01/teaser_日本.mkv", "/library")

        assertEquals("Café des Étoiles", accented.animeTitle)
        assertEquals(2.0, accented.episodeNumber!!, 0.0)
        assertEquals("進撃の巨人", japanese.animeTitle)
        assertNull(japanese.episodeNumber)
        assertEquals("Café des Étoiles Episode 02.mkv", accented.originalFileName)
    }

    @Test
    fun yearsAndPureNumericFilenamesAreNotPromotedToEpisodes() {
        listOf(
            "001.mkv", "01.mkv", "2024.mkv", "Anime 2024.mkv",
            "Anime.2160p.mkv", "Anime.10bit.mkv", "Anime.x265.mkv",
            "Anime.Vol.01.mkv", "Anime.Disc.01.mkv"
        ).forEach { name ->
            val parsed = MediaFilenameParser.parseVideoPath(name)
            assertNull("$name must not fabricate an episode", parsed.episodeNumber)
        }
    }

    @Test
    fun codecNumbersAndVolumeDiscNumbersMatchLegacyPythonExclusions() {
        listOf(
            "Show h.10.mkv",
            "Show codec 4320.mkv",
            "Show x 8.mkv",
            "Show Vol.02 and 03.mkv",
            "Show Disc 01 and 02.mkv",
        ).forEach { name ->
            assertNull("$name must not become an episode under Python-compatible filtering",
                MediaFilenameParser.parseVideoPath(name).episodeNumber)
        }
    }

    @Test
    fun ambiguousNumericSuffixIsReportedRatherThanHidden() {
        val parsed = MediaFilenameParser.parseVideoPath("Series - 02 - 03.mkv")

        assertEquals(3.0, parsed.episodeNumber!!, 0.0)
        assertEquals(MediaIdentificationConfidence.MEDIUM, parsed.confidence)
        assertTrue(parsed.unresolved.contains("multiple_numeric_candidates"))
        assertTrue(parsed.ambiguities.contains("multiple_numeric_candidates"))
    }

    @Test
    fun fileSeasonWinsButConflictWithFolderSeasonRemainsExplicit() {
        val parsed = MediaFilenameParser.parseVideoPath(
            "/library/Anime/Season 2/Anime.S01E03.mkv", "/library"
        )

        assertEquals(1, parsed.season)
        assertEquals(3.0, parsed.episodeNumber!!, 0.0)
        assertEquals(MediaIdentificationConfidence.MEDIUM, parsed.confidence)
        assertTrue(parsed.ambiguities.any { it.startsWith("season_conflict:") })
    }

    @Test
    fun specialsMoviesAbsoluteNumbersAndMultiEpisodeRangesRemainDistinct() {
        val special = MediaFilenameParser.parseVideoPath("Show OVA 01.mkv")
        val seasonZero = MediaFilenameParser.parseVideoPath("Show S00E01.mkv")
        val movie = MediaFilenameParser.parseVideoPath("Show Movie.mkv")
        val absolute = MediaFilenameParser.parseVideoPath("One Piece ABS1122.mkv")
        val multi = MediaFilenameParser.parseVideoPath("Show S01E01E02.mkv")

        assertEquals(ParsedMediaKind.OVA, special.kind)
        assertEquals(1.0, special.episodeNumber!!, 0.0)
        assertEquals(ParsedMediaKind.SPECIAL, seasonZero.kind)
        assertEquals(1.0, seasonZero.episodeNumber!!, 0.0)
        assertEquals(ParsedMediaKind.MOVIE, movie.kind)
        assertNull(movie.episodeNumber)
        assertEquals(1122, absolute.absoluteNumber)
        assertNull(absolute.episodeNumber)
        assertEquals(1.0, multi.episodeNumber!!, 0.0)
        assertTrue(multi.ambiguities.contains("multi_episode_range"))
    }

    @Test
    fun folderContextAndEmptyInputsRemainConservative() {
        val fromFolder = MediaFilenameParser.parseVideoPath("/library/One Piece/Season 03/teaser.mkv", "/library")
        val empty = MediaFilenameParser.parseVideoPath("")

        assertEquals("One Piece", fromFolder.animeTitle)
        assertEquals(3, fromFolder.season)
        assertNull(fromFolder.episodeNumber)
        assertTrue(fromFolder.unresolved.contains("episode_not_identified"))
        assertEquals("Arquivo não identificado", empty.animeTitle)
        assertTrue(empty.unknownFields.contains(ParsedMediaField.TITLE))
        assertTrue(empty.unknownFields.contains(ParsedMediaField.EXTENSION))
    }

    @Test
    fun extensionAndFieldConfidenceAreExplicitEvenForPartialResults() {
        val parsed = MediaFilenameParser.parseVideoPath("Show S01E02.mkv")

        assertEquals("Show S01E02", parsed.baseName)
        assertEquals(".mkv", parsed.extension)
        assertTrue(parsed.isSupportedVideoExtension)
        assertEquals(MediaIdentificationConfidence.HIGH, parsed.fieldConfidence[ParsedMediaField.ORIGINAL_FILE_NAME])
        assertEquals(MediaIdentificationConfidence.HIGH, parsed.fieldConfidence[ParsedMediaField.BASE_NAME])
        assertEquals(MediaIdentificationConfidence.HIGH, parsed.fieldConfidence[ParsedMediaField.SEASON])
        assertEquals(MediaIdentificationConfidence.HIGH, parsed.fieldConfidence[ParsedMediaField.EPISODE_NUMBER])
    }

    @Test
    fun portugueseReleaseLanguageEpisodeNumbersAreExplicitAndPreserveSequelSuffixes() {
        val seihantai = listOf(9, 10, 11).map { number ->
            MediaFilenameParser.parseVideoPath(
                "Seihantai na Kimi to Boku $number Dublado %02d [720p].mp4".format(number)
            )
        }
        val yozakura = listOf(2, 3, 12).map { number ->
            MediaFilenameParser.parseVideoPath(
                "Yozakura-san Chi no Daisakusen 2 Dublado %02d [720p].mp4".format(number)
            )
        }
        val otome = MediaFilenameParser.parseVideoPath(
            "Otome Game Sekai wa Mob ni Kibishii Sekai desu 2 Dublado 1 [720p].mp4"
        )

        assertEquals(listOf(9.0, 10.0, 11.0), seihantai.map { it.episodeNumber })
        assertTrue(seihantai.all { it.identificationSource == "release_language_episode" })
        assertTrue(seihantai.all { it.confidence == MediaIdentificationConfidence.HIGH })
        assertTrue(seihantai.all { it.animeTitle.startsWith("Seihantai na Kimi to Boku ") })

        assertEquals(listOf(2.0, 3.0, 12.0), yozakura.map { it.episodeNumber })
        assertTrue(yozakura.all { it.animeTitle == "Yozakura-san Chi no Daisakusen 2" })
        assertTrue(yozakura.all { it.confidence == MediaIdentificationConfidence.HIGH })

        assertEquals("Otome Game Sekai wa Mob ni Kibishii Sekai desu 2", otome.animeTitle)
        assertEquals(1.0, otome.episodeNumber!!, 0.0)
        assertEquals("release_language_episode", otome.identificationSource)
    }

    @Test
    fun websiteSuffixAfterEpisodeNumberDoesNotReplaceItsOriginalFilename() {
        val filename="Akane-banashi Dublado Episódio 1 - Animes Online.mp4"
        val parsed=MediaFilenameParser.parseVideoPath(filename)
        assertEquals(1.0,parsed.episodeNumber!!,0.0)
        assertEquals(filename,parsed.displayTitle)
        val genuine=MediaFilenameParser.parseVideoPath(
            "Pass the Monster Meat Episode 07 - Those Who Inherit the Galbraith Name.mkv"
        )
        assertEquals("Those Who Inherit the Galbraith Name",genuine.displayTitle)
    }

    @Test
    fun titledSeasonFoldersIdentifyNumberOnlyEpisodesWithoutLosingTheSequel() {
        val dressUp = MediaFilenameParser.parseVideoPath(
            "Animes/Anime/Sono Bisque Doll wa Koi wo Suru Season 2 Dublado/01.mkv",
        )
        val windBreaker = MediaFilenameParser.parseVideoPath(
            "Animes/Anime/Wind Breaker Season 2/02.mp4",
        )

        assertEquals("Sono Bisque Doll wa Koi wo Suru Season 2", dressUp.animeTitle)
        assertEquals("Wind Breaker Season 2", windBreaker.animeTitle)
        listOf(dressUp, windBreaker).forEach { parsed ->
            assertEquals(2, parsed.season)
            assertEquals(ParsedMediaKind.REGULAR, parsed.kind)
            assertEquals(MediaIdentificationConfidence.HIGH, parsed.confidence)
            assertEquals("numbered_episode_in_titled_season_folder", parsed.identificationSource)
            assertFalse(parsed.unresolved.contains("episode_not_identified"))
        }
        assertEquals(1.0, dressUp.episodeNumber!!, 0.0)
        assertEquals(2.0, windBreaker.episodeNumber!!, 0.0)
    }

    @Test
    fun matchingSeasonFolderConfirmsSingleNumericSuffixButNotAnUnrelatedNumber() {
        val numbered = MediaFilenameParser.parseVideoPath(
            "Animes/Wind Breaker Season 2/Wind Breaker Season 2 - 07.mkv",
        )
        val ordinal = MediaFilenameParser.parseVideoPath(
            "Animes/Wind Breaker 2nd Season/08.mkv",
        )
        val uncorroborated = MediaFilenameParser.parseVideoPath(
            "Animes/Wind Breaker/Season 2/08.mkv",
        )

        assertEquals("Wind Breaker Season 2", numbered.animeTitle)
        assertEquals(7.0, numbered.episodeNumber!!, 0.0)
        assertEquals(MediaIdentificationConfidence.HIGH, numbered.confidence)
        assertEquals("confirmed_numeric_suffix_in_titled_season_folder", numbered.identificationSource)
        assertEquals(2, ordinal.season)
        assertEquals(8.0, ordinal.episodeNumber!!, 0.0)
        assertEquals("Wind Breaker 2nd Season", ordinal.animeTitle)
        assertEquals(ParsedMediaKind.UNKNOWN, uncorroborated.kind)
        assertNull(uncorroborated.episodeNumber)
    }

    @Test
    fun seasonNumberAloneIsNeverGuessedAsAnEpisode() {
        val parsed = MediaFilenameParser.parseVideoPath("Wind Breaker Season 2.mkv")
        val standaloneSeason = MediaFilenameParser.parseVideoPath("Animes/Season 2/01.mkv")

        assertEquals("Wind Breaker Season 2", parsed.animeTitle)
        assertNull(parsed.episodeNumber)
        assertEquals(ParsedMediaKind.UNKNOWN, parsed.kind)
        assertEquals(ParsedMediaKind.UNKNOWN, standaloneSeason.kind)
        assertNull(standaloneSeason.episodeNumber)
    }

    @Test
    fun rootLevelPlainNamedVideoCanBeRecognizedAsMovieOnlyWhenOptedIn() {
        val lookBack = MediaFilenameParser.parseVideoPath("Look Back.mp4", allowStandaloneMovie = true)
        val nestedVideo = MediaFilenameParser.parseVideoPath(
            "Films/Look Back.mp4",
            allowStandaloneMovie = true,
        )
        val ordinaryVideo = MediaFilenameParser.parseVideoPath("Look Back.mp4")

        assertEquals("Look Back", lookBack.animeTitle)
        assertEquals(ParsedMediaKind.MOVIE, lookBack.kind)
        assertEquals("standalone_root_movie", lookBack.identificationSource)
        assertEquals(MediaIdentificationConfidence.HIGH, lookBack.confidence)
        assertNull(lookBack.episodeNumber)
        assertTrue(nestedVideo.kind != ParsedMediaKind.MOVIE)
        assertTrue(ordinaryVideo.kind != ParsedMediaKind.MOVIE)
    }
}
