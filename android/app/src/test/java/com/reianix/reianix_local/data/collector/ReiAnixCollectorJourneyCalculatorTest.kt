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
        assertFalse(result.achievements.any { it.id == "genre_comedy" })
        assertTrue(result.achievements.first { it.id == "extra_genre_comedy_3" }.unlocked)
    }

    @Test
    fun newLocalMilestonesUseCanonicalCollectionAndPersistedEvents() {
        val preferences = mapOf(
            "collector.event.v2.2026-12-05.backlog_resume.1" to "1",
            "collector.event.v2.2026-12-05.weekend_episode.99" to "1",
            "collector.achievement.backup_export.v1" to "1",
        )
        val result = ReiAnixCollectorJourneyCalculator.build(
            listOf(row(id = 1, animeId = 1, watched = true)),
            savedActiveTitle = null,
            extras = CollectorExtras(preferences, customCollectionCount = 1),
        )
        assertTrue(result.achievements.first { it.id == "extra_curator" }.unlocked)
        assertTrue(result.achievements.first { it.id == "extra_backlog" }.unlocked)
        assertFalse(result.achievements.first { it.id == "extra_weekend" }.unlocked)
        assertTrue(result.achievements.first { it.id == "extra_backup" }.unlocked)
    }

    @Test
    fun weekendAchievementCountsDistinctEpisodesAndComfortZoneAcceptsOneNewGenre() {
        val weekend = (1L..5L).associate { id ->
            "collector.event.v2.2026-12-06.weekend_episode." + id to "1"
        }
        val rows = buildList {
            (1L..3L).forEach { add(row(id = it, animeId = it, watched = true, genresJson = """["Action"]""")) }
            (4L..5L).forEach { add(row(id = it, animeId = it, watched = true, genresJson = """["Comedy"]""")) }
            add(row(id = 6, animeId = 6, watched = true, genresJson = """["Drama"]"""))
            add(row(id = 7, animeId = 7, watched = true, genresJson = """["Action","Horror"]"""))
        }
        val result = ReiAnixCollectorJourneyCalculator.build(
            rows,
            savedActiveTitle = null,
            extras = CollectorExtras(weekend),
        )
        assertTrue(result.achievements.first { it.id == "extra_weekend" }.unlocked)
        assertTrue(result.achievements.first { it.id == "extra_comfort_zone" }.unlocked)
    }

    @Test
    fun xpCurveGetsSteeperAfterLevelOneHundred() {
        assertEquals(1872, CollectorProgression.threshold(100))
        assertTrue(
            CollectorProgression.threshold(200) - CollectorProgression.threshold(199) >
                CollectorProgression.threshold(101) - CollectorProgression.threshold(100),
        )
    }

    @Test
    fun legacyGenreUnlockMapsOnlyWhenTheNewGenreTrackStillExists() {
        val rows = (1L..3L).map { id ->
            row(id = id, animeId = id, watched = true, genresJson = """["Action"]""")
        }
        val raw = ReiAnixCollectorJourneyCalculator.build(rows, null)
        val oldGrants = mapOf(
            "collector.xp.v2.migration" to "0",
            "collector.xp.v2.grant.a.genre_action" to "2",
            "collector.xp.v2.grant.a.genre_josei" to "4",
        )
        val migrated = CollectorProgression.reconcile(raw, rows, oldGrants, today = "2026-12-01")
        assertFalse(migrated.journey.achievements.any { it.id == "legacy_genre_action" })
        val preservedRare = migrated.journey.achievements.first { it.id == "legacy_genre_josei" }
        assertTrue(preservedRare.unlocked)
        assertEquals(4, CollectorProgression.points(preservedRare))
        assertEquals(52, migrated.journey.achievementsTotal)
    }

    @Test
    fun legacyEpisodeProgressKeepsOldLevelEvenWithoutPriorCollectorPreferences() {
        val rows = (1L..1490L).map { id -> row(id = id, animeId = 1L, watched = true) }
        val raw = ReiAnixCollectorJourneyCalculator.build(rows, null)
        val migrated = CollectorProgression.reconcile(
            raw,
            rows,
            emptyMap(),
            today = "2026-12-01",
        )
        assertEquals(150, migrated.journey.level)
        assertTrue(migrated.journey.xp >= 1872 + (150 - 100) * 28)
    }

    @Test
    fun existingUnlockedGoalsAreArchivedAndTheirLevelDoesNotDrop() {
        val empty = ReiAnixCollectorJourneyCalculator.build(emptyList(), null)
        val previousXp = 1872 + (250 - 100) * 28
        val prefs = mapOf(
            "collector.xp.v2.migration" to previousXp.toString(),
            "collector.xp.v2.grant.a.old_ratings_achievement" to "25",
        )
        val migrated = CollectorProgression.reconcile(empty, emptyList(), prefs, today = "2026-12-01")
        assertTrue(migrated.journey.level >= 250)
        val preserved = migrated.journey.achievements.first {
            it.id == "legacy_old_ratings_achievement"
        }
        assertTrue(preserved.unlocked)
        assertEquals("Histórico", preserved.category)
        assertEquals(48, migrated.journey.achievementsTotal)
        assertTrue(migrated.journey.achievementsUnlocked < migrated.journey.achievementsTotal)
        assertTrue(migrated.journey.xp >= previousXp)
    }

    @Test
    fun selectedRetiredProfileTitleRemainsActiveAfterAchievementRedesign() {
        val result = ReiAnixCollectorJourneyCalculator.build(
            listOf(row(id = 1, animeId = 1, watched = true)),
            savedActiveTitle = "extra_specialization_action",
        )
        assertEquals("extra_specialization_action", result.activeTitle)
        assertTrue(result.titles.any {
            it.id == "extra_specialization_action" && it.unlocked
        })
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
            (1L..100L).map { id -> row(id, id, watched = true) },
            "collector",
        )
        assertEquals("collector", result.activeTitle)
        assertEquals(result.achievements.size, result.achievements.map { it.id }.distinct().size)
        assertEquals(result.titles.size, result.titles.map { it.id }.distinct().size)
        assertTrue(result.achievements.first { it.id == "extra_library_100" }.unlocked)
        assertTrue(result.titles.first { it.id == "extra_library_100" }.unlocked)
        assertFalse(result.titles.first { it.id == "extra_episodes_500" }.unlocked)
    }

    @Test
    fun consecutiveActivityRequiresAdjacentDates() {
        assertEquals(3, longestCollectorStreak(setOf("2026-01-31", "2026-02-01", "2026-02-02", "2026-02-04")))
        assertEquals(0, longestCollectorStreak(emptySet()))
    }

    @Test
    fun removedRouletteMilestonesAreNotRegeneratedFromOldTimestamps() {
        val preferences = mapOf("collector.history.roulette.1" to "1700000000")
        val result = ReiAnixCollectorJourneyCalculator.build(
            listOf(row(1, 1, watched = true)),
            null,
            CollectorExtras(preferences),
        )
        assertFalse(result.achievements.any { it.id.startsWith("extra_roulette_") })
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
        assertEquals(48, result.achievements.size)
        assertEquals(15, result.titles.size)
        assertTrue(result.achievements.any { it.id == "extra_content_1000h" })
        assertFalse(result.titles.any { it.id == "extra_hours_1000" })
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
    fun missionsArePersonalizedPersistentAndDistinctByFamily() {
        val rows=(1L..20L).map { row(it,it,duration=1440.0) }
        val raw=ReiAnixCollectorJourneyCalculator.build(rows,null)
        val seedKey="collector.missions.v3.seed"
        val day="2026-12-01"
        fun run(seed:String)=CollectorProgression.reconcile(raw,rows,mapOf(seedKey to seed),today=day)
        val first=run("local-user-A")
        fun family(goal:CollectorGoal)=if(goal.kind in setOf("episodes","finish_anime")) "completion" else goal.kind
        val daily=first.journey.challenges.daily
        val weekly=first.journey.challenges.weekly
        assertEquals(3,daily.size)
        assertEquals(9,weekly.size)
        assertEquals(daily.size,daily.map(::family).distinct().size)
        assertEquals(weekly.size,weekly.map(::family).distinct().size)
        assertTrue((1..10).any { run("local-user-"+it).journey.challenges!=first.journey.challenges })
        val persisted=mapOf(seedKey to "local-user-A")+first.writes
        val again=CollectorProgression.reconcile(raw,rows,persisted,today=day)
        assertEquals(first.journey.challenges,again.journey.challenges)
        val tomorrow=CollectorProgression.reconcile(raw,rows,persisted,today="2026-12-02")
        assertTrue(tomorrow.journey.challenges.daily.none { next -> daily.any { family(it)==family(next) } })
        assertEquals(weekly,tomorrow.journey.challenges.weekly)
        val next=CollectorProgression.reconcile(raw,rows,persisted+tomorrow.writes,today="2026-12-07")
        assertTrue(weekly!=next.journey.challenges.weekly)
    }

    @Test
    fun missionXpIsGrantedOnlyOnceAndDistinctTitlesAreNotCountedTwice() {
        val rows=(1L..3L).map { row(it,it,duration=1440.0) }
        val raw=ReiAnixCollectorJourneyCalculator.build(rows,null)
        val day="2026-12-01"
        val prefix="collector.event.v2."
        val prefs=mapOf(
            "collector.missions.v3.seed" to "test-user",
            "collector.missions.v3.start" to day,
            "collector.missions.v3.plan.d."+day to "rating:1:1,note:1:1,minutes:10:1",
            "collector.missions.v3.plan.w.2026-11-30" to "rating:2:1,tags:1:1,titles:1:1",
            prefix+day+".rating.1" to "1",
            prefix+day+".note.1" to "1",
            prefix+day+".seconds" to "600",
            prefix+day+".tags.1" to "1",
            prefix+day+".titles.1" to "1"
        )
        val first=CollectorProgression.reconcile(raw,rows,prefs,today=day)
        assertTrue(first.journey.challenges.dailyBonus)
        assertEquals(2,first.journey.challenges.weekly.count { it.completed })
        val again=CollectorProgression.reconcile(raw,rows,prefs+first.writes,today=day)
        assertEquals(first.journey.xp,again.journey.xp)
        val repeated=CollectorProgression.reconcile(raw,rows,prefs+first.writes+
            (prefix+"2026-12-02.rating.1" to "1"),today="2026-12-02")
        assertEquals(1,repeated.journey.challenges.weekly.first { it.kind=="rating" }.progress)
        val completed=CollectorProgression.reconcile(raw,rows,prefs+first.writes+repeated.writes+
            mapOf(prefix+"2026-12-02.rating.1" to "1",prefix+"2026-12-02.rating.2" to "1"),today="2026-12-02")
        assertTrue(completed.journey.challenges.weeklyBonus)
        val settled=CollectorProgression.reconcile(raw,rows,prefs+first.writes+repeated.writes+completed.writes+
            mapOf(prefix+"2026-12-02.rating.1" to "1",prefix+"2026-12-02.rating.2" to "1"),today="2026-12-02")
        assertEquals(completed.journey.xp,settled.journey.xp)
    }

    @Test
    fun catalogMatchesApprovedOrderAndHasExactly22UniqueItems() {
        val stages=CollectorReward.entries
        assertEquals((5..100 step 5).toList(),stages.map { it.level })
        assertEquals(22,stages.sumOf { it.items.size })
        assertEquals(22,stages.flatMap { it.items }.map { it.slot to it.id }.distinct().size)
        assertTrue(stages.dropLast(1).all { it.items.size==1 })
        assertEquals(listOf("costa_estelar_turquesa","caminho_sakura","galaxy","ruas_neon_violeta","moon",
            "crepusculo_urbano","sakura","sakura_lunar","cafe_chuvoso","quarto_gamer","bolt",
            "ruinas_submersas","neon","chuva_neon","cidade_chuvosa_violeta","oceano_azul",
            "ANIMATED_BANNER","samurai_rubro_cinematico","magia_violeta"),stages.dropLast(1).map { it.items.single().id })
        assertEquals(listOf("gold","viajante_lunar","fire"),stages.last().items.map { it.id })
        assertEquals(100,CollectorRewardItem.requiredLevel("avatar","fire"))
        assertEquals(1,CollectorRewardItem.requiredLevel("avatar","game"))
        assertEquals(1,CollectorRewardItem.requiredLevel("frame","white"))
    }

    @Test
    fun supremePackChangesOnlyThreeSlotsAndPreservesBanner() {
        val supreme=CollectorReward.entries.last()
        val original=CollectorRewardSelection(banner="ANIMATED_BANNER")
        val selected=original.toggle(supreme)
        assertTrue(selected.selected(supreme))
        assertEquals("gold",selected.frame)
        assertEquals("viajante_lunar",selected.theme)
        assertEquals("fire",selected.avatar)
        assertEquals(original.banner,selected.banner)
        assertEquals(original,selected.toggle(supreme))
        val partial=selected.withSlot("avatar","moon")
        assertFalse(partial.selected(supreme))
        assertEquals(selected,partial.toggle(supreme))
    }

    @Test
    fun everyGalleryAssetHasOneRewardAndNoNewImagesAreRequired() {
        val arts=com.reianix.reianix_local.data.profile.ReiAnixArtPack
        assertTrue(arts.banners.map { it.id }.toSet().containsAll(CollectorRewardItem.entries.filter { it.slot=="banner" && it!=CollectorRewardItem.ANIMATED_GALAXY }.map { it.id }.toSet()))
        assertEquals(arts.wallpapers.map { it.id }.toSet(),CollectorRewardItem.entries.filter { it.slot=="theme" }.map { it.id }.toSet())
    }

    @Test
    fun lockedRewardCannotBeEquippedAndLevelCannotBeLost() = kotlinx.coroutines.runBlocking {
        val context=org.robolectric.RuntimeEnvironment.getApplication()
        val store=ReiAnixCollectorRewardStore.from(context)
        try {
            store.equip(CollectorRewardItem.STYLISH,1)
            org.junit.Assert.fail("Locked reward was equipped")
        } catch (_:IllegalArgumentException) { }
        store.recordLevel(100)
        store.equip(CollectorRewardItem.STYLISH,100)
        assertEquals("fire",store.state.value.avatar)
        store.recordLevel(1)
        assertEquals(100,store.level.value)
        store.clear("avatar")
        assertEquals("",store.state.value.avatar)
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
