package com.reianix.reianix_local.data.collector

import com.reianix.reianix_local.data.organize.ReiAnixGenreNames
import com.reianix.reianix_local.data.sqlite.ReiAnixCollectorEpisodeRow
import com.reianix.reianix_local.data.sqlite.ReiAnixCollectorHistory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal data class CollectorExtras(
    val preferences: Map<String, String> = emptyMap(),
    val savedScenes: Int = 0,
    val folderCount: Int = 0,
    val catalogFacts: Map<Int, CollectorCatalogFact> = emptyMap(),
)

/**
 * Curated second half of the Collector Journey. Every metric comes from the
 * canonical library or an event recorded by an existing local action.
 */
internal fun extendCollectorJourney(
    rows: List<ReiAnixCollectorEpisodeRow>,
    completedTitles: Map<Long, ReiAnixCollectorEpisodeRow>,
    completedRows: List<ReiAnixCollectorEpisodeRow>,
    activeDays: Set<String>,
    completedDurationSeconds: Long,
    extras: CollectorExtras,
    achievements: MutableList<ReiAnixCollectorAchievement>,
    titles: MutableList<ReiAnixCollectorTitle>,
    isCompleted: (ReiAnixCollectorEpisodeRow) -> Boolean,
    decodeGenres: (String?) -> List<String>,
) {
    val library = rows.filter { !it.mediaKind.equals("video", true) }.groupBy { it.animeId }
    val completed = completedTitles.filterKeys { it in library }
    val complete = completed.values
    val catalog = library.values.map { it.first() }
    val achievementNames = achievements.mapTo(hashSetOf()) { it.title.lowercase(Locale.ROOT) }
    val titleNames = titles.mapTo(hashSetOf()) { it.title.lowercase(Locale.ROOT) }

    fun achievement(
        id: String,
        name: String,
        desc: String,
        category: String,
        target: Long,
        value: Long,
        icon: String = "CHECK_CIRCLE",
        @Suppress("UNUSED_PARAMETER") dynamic: Boolean = false,
    ) {
        val stable = "extra_" + id
        if (achievements.any { it.id == stable }) return
        val display = if (achievementNames.add(name.lowercase(Locale.ROOT))) name else name + " (" + target + ")"
        achievementNames.add(display.lowercase(Locale.ROOT))
        val safeTarget = target.coerceAtLeast(1L)
        val safeValue = value.coerceAtLeast(0L)
        achievements += ReiAnixCollectorAchievement(
            stable, display, desc, category, safeTarget,
            safeValue.coerceAtMost(safeTarget), safeValue, safeValue >= safeTarget, icon,
        )
    }

    fun title(id: String, name: String, condition: String, unlocked: Boolean) {
        val stable = "extra_" + id
        if (titles.any { it.id == stable } || !titleNames.add(name.lowercase(Locale.ROOT))) return
        titles += ReiAnixCollectorTitle(stable, name, condition, unlocked)
    }

    fun n(value: Int) = value.toLong()
    val libraryCount = n(library.size)
    val episodeCount = n(completedRows.count { it.animeId in library })
    val animeCount = n(complete.size)
    val animeMarathon = completedRows.filter { it.animeId in library }
        .groupingBy { it.animeId }.eachCount().values.maxOrNull() ?: 0
    val genres = complete.flatMap { row ->
        decodeGenres(row.genresJson).map(ReiAnixGenreNames::key).distinct()
    }.groupingBy { it }.eachCount()
    val catalogGenres = catalog.flatMap { decodeGenres(it.genresJson) }
        .map(ReiAnixGenreNames::key).distinct().toSet()
    val films = n(complete.count { row ->
        (row.format?.trim()?.uppercase(Locale.ROOT) ?: row.mediaKind.orEmpty().uppercase(Locale.ROOT)) in setOf("MOVIE", "FILM")
    })
    val notes = n(catalog.count { !it.personalNote.isNullOrBlank() })
    val tagged = n(catalog.count { decodeGenres(it.userTagsJson).isNotEmpty() })
    val ratings = n(library.keys.count { (extras.preferences["reianix.personal.rating." + it]?.toIntOrNull() ?: -1) in 0..100 })
    val scenes = n(extras.savedScenes)

    fun eventIds(eventName: String): Set<String> = extras.preferences.keys.asSequence()
        .filter { it.startsWith("collector.event.v2.") && ("." + eventName + ".") in it }
        .map { it.substringAfterLast('.') }
        .filter { it.isNotBlank() }
        .toSet()

    val curatorItems = eventIds("favorite")
    val weekendEpisodes = eventIds("weekend_episode")
    val backlogResumedIds = eventIds("backlog_resume").mapNotNull(String::toLongOrNull).toSet()
    val backlogCompleted = n(complete.count { it.animeId.toString() in backlogResumedIds })
    val archiveOrganized = n(catalog.count { row ->
        !row.personalNote.isNullOrBlank() ||
            decodeGenres(row.userTagsJson).isNotEmpty() ||
            decodeGenres(row.metadataManualFieldsJson).isNotEmpty()
    })

    val topThreeGenres = genres.entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
        .take(3).map { it.key }.toSet()
    val comfortZoneBreaks = n(complete.count { row ->
        val rowGenres = decodeGenres(row.genresJson).map(ReiAnixGenreNames::key).toSet()
        rowGenres.isNotEmpty() && rowGenres.none { it in topThreeGenres }
    })

    fun publicScore(row: ReiAnixCollectorEpisodeRow): Int? {
        val catalogFact = row.aniListId
            ?.takeIf { it in 1L..Int.MAX_VALUE.toLong() }
            ?.toInt()
            ?.let { extras.catalogFacts[it] }
        val isPublic = row.metadataSource.orEmpty().lowercase(Locale.ROOT) in
            setOf("anilist", "kitsu", "kitsu_candidate") &&
            decodeGenres(row.metadataManualFieldsJson).none { it.equals("score", true) }
        return catalogFact?.averageScore ?: row.publicScore?.takeIf { isPublic }
    }
    val classicHighScore = n(complete.count { row ->
        val year = row.year
        year != null && year in 1800..2009 && (publicScore(row) ?: 0) >= 90
    })

    val fullSeasons = n(library.entries.sumOf { (animeId, episodes) ->
        if (extras.preferences["reianix.personal.status." + animeId] == "DROPPED") 0
        else episodes.filter { (it.seasonNumber ?: 0) > 0 && it.episodeType.equals("regular", true) }
            .groupBy { it.seasonNumber }.values.count { season ->
                season.isNotEmpty() && season.all { it.missing != true && isCompleted(it) }
            }
    })
    val rewatches = n(completed.keys.count { animeId ->
        library[animeId].orEmpty().filter { it.missing != true }.let { episodes ->
            episodes.isNotEmpty() && episodes.all {
                extras.preferences[ReiAnixCollectorHistory.REPLAY_PREFIX + it.id] == "done"
            }
        }
    })

    // Library and consumption progression use broad, readable milestones.
    listOf(100, 250, 500).forEach { target ->
        achievement("library_" + target, when (target) {
            100 -> "Biblioteca expansiva"
            250 -> "Grande biblioteca"
            else -> "Arquivo de animes"
        }, "Mantenha " + target + " títulos na biblioteca local.", "Coleção",
            target.toLong(), libraryCount, "STAR")
    }
    listOf(1, 250, 500, 1000).forEach { hours ->
        achievement("content_" + hours + "h",
            if (hours == 1) "Primeira hora" else hours + " horas de conteúdo",
            "Conclua " + hours + " horas de conteúdo local.", "Consumo",
            hours.toLong() * 3600L, completedDurationSeconds, "SCHEDULE_OUTLINED")
    }
    achievement("active_100", "Cem dias de jornada",
        "Tenha atividade de consumo significativa em 100 dias diferentes.", "Atividade",
        100, activeDays.size.toLong(), "HISTORY")
    listOf(50, 100).forEach { target ->
        achievement("marathon_" + target, "Maratona de " + target,
            "Conclua " + target + " episódios de um mesmo anime.", "Consumo",
            target.toLong(), animeMarathon.toLong(), "SCHEDULE_OUTLINED")
    }

    // One four-tier ladder for six commonly used genres; no parallel specialization families.
    listOf("Action", "Adventure", "Comedy", "Drama", "Fantasy", "Romance").forEach { rawGenre ->
        val key = ReiAnixGenreNames.key(rawGenre)
        if (key !in catalogGenres) return@forEach
        val stableGenre = key.removePrefix(ReiAnixGenreNames.PREFIX).replace(' ', '_')
        val label = ReiAnixGenreNames.label(key.removePrefix(ReiAnixGenreNames.PREFIX))
        val count = n(genres[key] ?: 0)
        listOf(3 to "Bronze", 10 to "Prata", 25 to "Ouro", 50 to "Mestre").forEach { (target, tier) ->
            achievement(
                "genre_" + stableGenre + "_" + target,
                tier + " de " + label,
                "Conclua " + target + " títulos de " + label + ".",
                "Exploração", target.toLong(), count, "LOCAL_OFFER_OUTLINED", dynamic = true,
            )
        }
    }

    // New goals use only capabilities/events already owned by ReiAnix.
    achievement("curator", "Curador",
        "Adicione seu primeiro título à Minha Lista.", "Coleção", 1, curatorItems.size.toLong(), "STAR")
    achievement("archivist", "Arquivista",
        "Organize 10 títulos com etiquetas, notas ou metadados manuais.", "Coleção", 10, archiveOrganized, "FOLDER")
    achievement("backlog", "Limpador de Backlog",
        "Retome um título pausado ou abandonado e conclua-o.", "Consumo", 1, backlogCompleted, "CHECK_CIRCLE")
    achievement("season", "Fechamento Limpo",
        "Conclua uma temporada inteira sem marcar o título como abandonado.", "Consumo", 1, fullSeasons, "CHECK_CIRCLE")
    achievement("weekend", "Fim de Semana Leve",
        "Conclua 5 episódios em sábados ou domingos.", "Atividade", 5, weekendEpisodes.size.toLong(), "EVENT")
    achievement("comfort_zone", "Fora da Zona de Conforto",
        "Conclua um título cujos gêneros não estejam entre seus três mais explorados.", "Exploração", 1, comfortZoneBreaks, "EXPLORE")
    achievement("classic_high_score", "Clássico Redescoberto",
        "Conclua um título anterior a 2010 com nota pública igual ou superior a 9.", "Exploração", 1, classicHighScore, "HISTORY")
    achievement("backup", "Primeiro Backup",
        "Crie e valide seu primeiro backup local do ReiAnix.", "Coleção", 1,
        if (extras.preferences["collector.achievement.backup_export.v1"] == "1") 1 else 0, "BACKUP")

    // A small set of meaningful collection milestones; close duplicate thresholds were removed.
    achievement("films_25", "Cinéfilo", "Conclua 25 filmes locais.", "Consumo", 25, films, "MOVIE_OUTLINED")
    achievement("notes_25", "Cronista", "Adicione notas pessoais a 25 títulos.", "Coleção", 25, notes, "EDIT")
    achievement("tags_25", "Organizador", "Adicione etiquetas a 25 títulos.", "Coleção", 25, tagged, "LOCAL_OFFER_OUTLINED")
    achievement("ratings_50", "Crítico", "Avalie 50 títulos da sua biblioteca.", "Coleção", 50, ratings, "STAR")
    achievement("scenes_25", "Guardião das Memórias", "Salve 25 cenas favoritas.", "Coleção", 25, scenes, "MOVIE_OUTLINED")
    achievement("folders_5", "Bibliotecário", "Organize sua biblioteca em 5 pastas locais.", "Coleção", 5, extras.folderCount.toLong(), "FOLDER")
    achievement("rewatches_20", "Eterno Nostálgico", "Reassista integralmente a 20 títulos.", "Consumo", 20, rewatches, "REPLAY")

    // Prestigious profile titles are separate from XP progression.
    title("episodes_500", "Veterano", "Conclua 500 episódios.", episodeCount >= 500)
    title("episodes_1000", "Mestre", "Conclua 1.000 episódios.", episodeCount >= 1000)
    title("library_100", "Bibliotecário do Acervo", "Mantenha 100 títulos na biblioteca.", libraryCount >= 100)
    title("films_25", "Cinéfilo de Elite", "Conclua 25 filmes.", films >= 25)
    title("marathon_100", "Mestre das Maratonas", "Conclua 100 episódios de um mesmo anime.", animeMarathon >= 100)
    title("genres_15", "Explorador de Mundos", "Explore 15 gêneros.", genres.size >= 15)
    title("days_365", "Jornada Eterna", "Tenha atividade em 365 dias diferentes.", activeDays.size >= 365)
    title("hours_1000", "Imortal", "Conclua 1.000 horas de conteúdo.", completedDurationSeconds >= 1000L * 3600L)
    title("rewatches_20", "Eterno Nostálgico", "Reassista integralmente a 20 títulos.", rewatches >= 20)
}

/** Longest recorded run retained for compatibility with historical diagnostics/tests. */
internal fun longestCollectorStreak(days: Set<String>): Int {
    val format = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
    var best = 0
    var run = 0
    var previous: Calendar? = null
    days.sorted().forEach { day ->
        val date = runCatching { format.parse(day) }.getOrNull() ?: return@forEach
        val next = previous?.apply { add(Calendar.DAY_OF_YEAR, 1) }
        run = if (next != null && next.time == date) run + 1 else 1
        best = maxOf(best, run)
        previous = Calendar.getInstance().apply { time = date }
    }
    return best
}
