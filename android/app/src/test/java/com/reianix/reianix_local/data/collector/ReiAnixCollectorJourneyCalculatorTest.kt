package com.reianix.reianix_local.data.collector

import com.reianix.reianix_local.data.sqlite.ReiAnixCollectorEpisodeRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Manual Kotlin/JVM regression coverage. Deliberately not wired to an automatic CI trigger. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ReiAnixCollectorJourneyCalculatorTest {
    @Test
    fun completionThresholdIsNinetyPercent() {
        val result = ReiAnixCollectorJourneyCalculator.build(
            listOf(
                row(id = 1, animeId = 1, progress = 89.9),
                row(id = 2, animeId = 2, progress = 90.0),
            ),
            savedActiveTitle = null,
        )

        assertEquals(result.achievements.filter { it.unlocked }.sumOf(CollectorProgression::points), result.xp)
        assertEquals(1, result.episodesCompleted)
        assertEquals(1, result.animesCompleted)
        assertTrue(result.achievements.first { it.id == "first_episode" }.unlocked)
    }

    @Test
    fun activityThresholdIsFivePercent() {
        val result = ReiAnixCollectorJourneyCalculator.build(
            listOf(
                row(id = 1, animeId = 1, progress = 5.0, lastPlayedAt = 1_700_000_000.0),
                row(id = 2, animeId = 2, progress = 4.9, lastPlayedAt = 1_700_086_400.0),
            ),
            savedActiveTitle = null,
        )

        assertEquals(1, result.activeDays)
        assertEquals(0, result.episodesCompleted)
    }

    @Test
    fun onlyFullyCompletedAnimeUnlocksAnimeTitle() {
        val result = ReiAnixCollectorJourneyCalculator.build(
            listOf(
                row(id = 1, animeId = 10, watched = true),
                row(id = 2, animeId = 10, progress = 50.0),
                row(id = 3, animeId = 20, watched = true),
            ),
            savedActiveTitle = null,
        )

        assertEquals(2, result.episodesCompleted)
        assertEquals(1, result.animesCompleted)
        assertEquals(2, result.libraryTitles)
        assertFalse(result.titles.first { it.id == "collector" }.unlocked)
    }

    @Test
    fun missingOnlyAnimeStillCountsAsLibraryTitleButNotAsConsumption() {
        val result = ReiAnixCollectorJourneyCalculator.build(
            (1L..10L).map { animeId ->
                row(id = animeId, animeId = animeId, missing = true, watched = true)
            },
            savedActiveTitle = null,
        )

        assertEquals(10, result.libraryTitles)
        assertEquals(0, result.episodesCompleted)
        assertEquals(0, result.animesCompleted)
        assertTrue(result.achievements.first { it.id == "library_10" }.unlocked)
        assertFalse(result.achievements.first { it.id == "first_episode" }.unlocked)
    }

    @Test
    fun genreAchievementUsesCompletedTitles() {
        val result = ReiAnixCollectorJourneyCalculator.build(
            listOf(
                row(id = 1, animeId = 1, watched = true, genresJson = "[\"Comedy\"]"),
                row(id = 2, animeId = 2, watched = true, genresJson = "[\"Comedy\"]"),
                row(id = 3, animeId = 3, watched = true, genresJson = "[\"Comedy\"]"),
            ),
            savedActiveTitle = null,
        )

        assertEquals(1, result.genresExplored)
        assertTrue(result.titles.first { it.id == "genre_comedy" }.unlocked)
        assertTrue(result.achievements.first { it.id == "genre_comedy" }.unlocked)
    }

    @Test
    fun corruptOrLockedActiveTitleFallsBackWithoutPersistingDerivedState() {
        val result = ReiAnixCollectorJourneyCalculator.build(
            listOf(row(id = 1, animeId = 1, watched = true)),
            savedActiveTitle = "old-title-that-is-not-unlocked",
        )

        assertEquals("collector_beginner", result.activeTitle)
        assertEquals(result.achievements.filter { it.unlocked }.sumOf(CollectorProgression::points), result.xp)
        assertNotNull(result.activeTitleLabel)
    }

    @Test
    fun expansionPreservesUniqueIdsAndExistingTitle() {
        val result = ReiAnixCollectorJourneyCalculator.build(
            (1L..25L).map { id -> row(id, id, watched = true) },
            "collector",
        )
        assertEquals("collector", result.activeTitle)
        assertEquals(result.achievements.size, result.achievements.map { it.id }.distinct().size)
        assertEquals(result.titles.size, result.titles.map { it.id }.distinct().size)
        assertTrue(result.achievements.first { it.id == "extra_library_25" }.unlocked)
        assertTrue(result.titles.first { it.id == "extra_episodes_25" }.unlocked)
        assertFalse(result.titles.first { it.id == "extra_episodes_50" }.unlocked)
    }

    @Test
    fun consecutiveActivityRequiresAdjacentDates() {
        assertEquals(3, longestCollectorStreak(setOf("2026-01-31", "2026-02-01", "2026-02-02", "2026-02-04")))
        assertEquals(0, longestCollectorStreak(emptySet()))
    }

    @Test
    fun rouletteDoesNotInventPastCompletion() {
        val preferences = mapOf("collector.history.roulette.1" to "1700000000")
        val result = ReiAnixCollectorJourneyCalculator.build(listOf(row(1, 1, watched = true)), null, CollectorExtras(preferences))
        assertFalse(result.achievements.first { it.id == "extra_roulette_1" }.unlocked)
    }

    @Test
    fun completeFranchiseCountsOnlyFullyKnownConnectedTitles() {
        val facts = mapOf(1 to CollectorCatalogFact(1_000, "FINISHED", setOf(2)),
            2 to CollectorCatalogFact(1_000, "FINISHED", setOf(1, 3)),
            3 to CollectorCatalogFact(1_000, "FINISHED", setOf(2)))
        assertEquals(0, completedCollectorFranchises(setOf(1, 2), facts))
        assertEquals(1, completedCollectorFranchises(setOf(1, 2, 3), facts))
        assertEquals(0, completedCollectorFranchises(setOf(1, 2, 3), facts - 3))
    }

    @Test
    fun selectedFixedGoalsAndTitlesArePresentEvenWithEmptyLibrary() {
        val result = ReiAnixCollectorJourneyCalculator.build(emptyList(), null)
        assertEquals(97, result.achievements.size)
        assertEquals(60, result.titles.size)
        assertEquals(result.achievements.size, result.achievements.map { it.id }.distinct().size)
        assertEquals(result.titles.size, result.titles.map { it.id }.distinct().size)
    }

    @Test
    fun progressionUsesDifficultyAndPermanentGrants() {
        val rows=(1L..10L).map { row(it,it,watched=true) }
        val raw=ReiAnixCollectorJourneyCalculator.build(rows,null)
        assertEquals(1,CollectorProgression.points(raw.achievements.first { it.id=="anime_1" }))
        assertEquals(2,CollectorProgression.points(raw.achievements.first { it.id=="anime_5" }))
        assertEquals(4,CollectorProgression.points(raw.achievements.first { it.id=="anime_10" }))
        val first=CollectorProgression.reconcile(raw,rows,emptyMap(),today="2026-12-01")
        val second=CollectorProgression.reconcile(raw,rows,first.writes,today="2026-12-01")
        assertEquals(first.journey.xp,second.journey.xp)
        assertTrue(second.writes.isEmpty())
        val empty=ReiAnixCollectorJourneyCalculator.build(emptyList(),null)
        val afterRemoval=CollectorProgression.reconcile(empty,emptyList(),first.writes,today="2026-12-02")
        assertTrue(afterRemoval.journey.xp>=first.journey.xp)
    }

    @Test
    fun curveAndLegacyMigrationPreserveLevels() {
        assertEquals(40,CollectorProgression.threshold(5))
        assertEquals(90,CollectorProgression.threshold(10))
        assertEquals(1872,CollectorProgression.threshold(100))
        for (level in 1..150) assertEquals(level,CollectorProgression.level(CollectorProgression.threshold(level)))
        val rows=(1L..990L).map { row(it,1,watched=true) }
        val raw=ReiAnixCollectorJourneyCalculator.build(rows,null)
        val migrated=CollectorProgression.reconcile(raw,rows,emptyMap(),today="2026-12-01")
        assertTrue(migrated.journey.level>=100)
    }

    @Test
    fun dailyAndWeeklyPlansGrantOnceAndRotateWithoutResettingXp() {
        val rows=listOf(row(1,1))
        val raw=ReiAnixCollectorJourneyCalculator.build(rows,null)
        val day="2026-12-01"
        val events=mapOf("collector.event.v2."+day+".seconds" to "3600",
            "collector.event.v2."+day+".episodes.1" to "1",
            "collector.event.v2."+day+".rating.1" to "1",
            "collector.event.v2."+day+".note.1" to "1",
            "collector.event.v2."+day+".roulette.1" to "1",
            "collector.event.v2."+day+".scene.saved" to "1")
        val first=CollectorProgression.reconcile(raw,rows,events,today=day)
        assertEquals(3,first.journey.challenges.daily.size)
        assertEquals(9,first.journey.challenges.bingo.size)
        assertTrue(first.journey.challenges.dailyBonus)
        val again=CollectorProgression.reconcile(raw,rows,events+first.writes,today=day)
        assertEquals(first.journey.xp,again.journey.xp)
        val next=CollectorProgression.reconcile(raw,rows,events+first.writes,today="2026-12-07")
        assertEquals(first.journey.xp,next.journey.xp)
        assertFalse(next.journey.challenges.dailyBonus)
        assertFalse(next.journey.challenges.bingoFull)
    }

    @Test
    fun supremePackCanBeEquippedAndRemovedWithoutDestroyingOrdinarySettings() {
        val selected=CollectorRewardSelection().toggle(CollectorReward.SUPREME)
        assertTrue(selected.selected(CollectorReward.SUPREME))
        assertEquals("SUPREME",selected.theme)
        val changed=selected.toggle(CollectorReward.AVATAR)
        val cleared=changed.toggle(CollectorReward.SUPREME)
        assertEquals("AVATAR",cleared.avatar)
        assertEquals("",cleared.banner)
        assertEquals("",cleared.theme)
    }

    @Test
    fun wallpaperOnlyChoiceSurvivesEquippingAndRemovingSupremePack() {
        val selected=CollectorRewardSelection(matchColors=false).toggle(CollectorReward.SUPREME)
        assertEquals("SUPREME",selected.theme)
        assertFalse(selected.matchColors)
        val removed=selected.toggle(CollectorReward.SUPREME)
        assertEquals("",removed.theme)
        assertFalse(removed.matchColors)
    }

    private fun row(
        id: Long,
        animeId: Long,
        progress: Double = 0.0,
        duration: Double = 100.0,
        watched: Boolean = false,
        missing: Boolean = false,
        lastPlayedAt: Double? = null,
        year: Int = 2020,
        genresJson: String? = "[\"Action\"]",
        format: String? = "TV",
        mediaKind: String? = "series",
    ) = ReiAnixCollectorEpisodeRow(
        id = id,
        animeId = animeId,
        progress = progress,
        duration = duration,
        watched = watched,
        missing = missing,
        lastPlayedAt = lastPlayedAt,
        episodeType = "regular",
        animeTitle = "Anime " + animeId,
        year = year,
        genresJson = genresJson,
        format = format,
        mediaKind = mediaKind,
    )
}
