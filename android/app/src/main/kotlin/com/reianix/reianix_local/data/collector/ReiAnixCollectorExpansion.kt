package com.reianix.reianix_local.data.collector

import com.reianix.reianix_local.data.organize.ReiAnixGenreNames
import com.reianix.reianix_local.data.sqlite.ReiAnixCollectorEpisodeRow
import com.reianix.reianix_local.data.sqlite.ReiAnixCollectorHistory
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

internal data class CollectorExtras(
    val preferences: Map<String, String> = emptyMap(),
    val savedScenes: Int = 0,
    val folderCount: Int = 0,
    val catalogFacts: Map<Int, CollectorCatalogFact> = emptyMap(),
)

/** The expansion keeps legacy IDs, thresholds and active title selection intact.
 * All new values come from local records or explicitly captured history.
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
    val fixedIds = achievements.filterNot { it.id.startsWith("genre_") }.map { it.id }.toMutableSet()
    val achievementNames = achievements.mapTo(hashSetOf()) { it.title.lowercase(Locale.ROOT) }
    val titleNames = titles.mapTo(hashSetOf()) { it.title.lowercase(Locale.ROOT) }
    fun achievement(id: String, name: String, desc: String, category: String, target: Long, value: Long, icon: String = "CHECK_CIRCLE", dynamic: Boolean = false) {
        val stable = "extra_" + id
        if (achievements.any { it.id == stable }) return
        val display = if (achievementNames.add(name.lowercase(Locale.ROOT))) name
            else name + " (" + target + ")"
        achievementNames.add(display.lowercase(Locale.ROOT))
        val safe = value.coerceAtLeast(0L)
        achievements += ReiAnixCollectorAchievement(stable, display, desc, category, target, safe.coerceAtMost(target), safe, safe >= target, icon)
        if (!dynamic) fixedIds.add(stable)
    }
    fun title(id: String, name: String, condition: String, unlocked: Boolean) {
        val stable = "extra_" + id
        if (titles.any { it.id == stable } || !titleNames.add(name.lowercase(Locale.ROOT))) return
        titles += ReiAnixCollectorTitle(stable, name, condition, unlocked)
    }
    fun n(value: Int) = value.toLong()
    val libraryCount = n(library.size)
    val animeEpisodes = completedRows.filter { it.animeId in library }
    val episodeCount = n(animeEpisodes.size)
    val animeMarathon = animeEpisodes.groupingBy { it.animeId }.eachCount().values.maxOrNull() ?: 0
    val animeCount = n(complete.size)
    val genres = complete.flatMap { row -> decodeGenres(row.genresJson).map(ReiAnixGenreNames::key).distinct() }
        .groupingBy { it }.eachCount()
    val catalogGenres = catalog.flatMap { decodeGenres(it.genresJson) }.map(ReiAnixGenreNames::key).distinct().sorted()
    val years = complete.mapNotNull { it.year?.takeIf { y -> y in 1900..3000 } }
    val decades = years.map { it / 10 }.toSet().size
    val studios = complete.mapNotNull { it.studio }.flatMap { it.split(',') }
        .map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotBlank() }.toSet()
    fun format(row: ReiAnixCollectorEpisodeRow): String =
        row.format?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: row.mediaKind?.uppercase(Locale.ROOT).orEmpty()
    fun formatCount(vararg names: String) = n(complete.count { format(it) in names })
    val films = formatCount("MOVIE", "FILM")
    val remoteIds = complete.mapNotNull { it.aniListId?.takeIf { id -> id in 1L..Int.MAX_VALUE.toLong() }?.toInt() }.toSet()
    val hiddenGems = n(remoteIds.count { id -> (extras.catalogFacts[id]?.popularity ?: 0) in 1..10_000 })
    // Franchise completion is stricter than "all currently available local files":
    // the provider's announced episode count must be known and present in the library.
    val fullRemoteIds = complete.mapNotNull { row ->
        val id = row.aniListId?.takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt() ?: return@mapNotNull null
        val expected = extras.catalogFacts[id]?.episodes ?: return@mapNotNull null
        val local = library[row.animeId].orEmpty().filter {
            it.missing != true && it.episodeType?.lowercase(Locale.ROOT) !in setOf("special", "ova", "oad", "extra")
        }
        val uniqueEpisodes = local.map {
            if (it.episodeNumber != null) (it.seasonNumber ?: 0).toString() + ":" + it.episodeNumber
            else "id:" + it.id
        }.distinct().size
        id.takeIf { uniqueEpisodes >= expected && local.all(isCompleted) }
    }.toSet()
    val franchises = n(completedCollectorFranchises(fullRemoteIds, extras.catalogFacts))
    val rewatches = n(completed.keys.count { id ->
        library[id].orEmpty().filter { it.missing != true }.let { episodes ->
            episodes.isNotEmpty() && episodes.all { extras.preferences[ReiAnixCollectorHistory.REPLAY_PREFIX + it.id] == "done" }
        }
    })
    val notes = n(catalog.count { !it.personalNote.isNullOrBlank() })
    val tagged = n(catalog.count { decodeGenres(it.userTagsJson).isNotEmpty() })
    val ratings = n(library.keys.count { (extras.preferences["reianix.personal.rating." + it]?.toIntOrNull() ?: -1) in 0..100 })
    val scenes = n(extras.savedScenes)
    val completionTimes = completed.keys.mapNotNull { id ->
        extras.preferences[ReiAnixCollectorHistory.COMPLETION_PREFIX + id]?.toDoubleOrNull()
            ?.takeIf { it.isFinite() && it > 0 }?.let { id to it }
    }.toMap()
    val completedDates = completionTimes.values.mapNotNull(ReiAnixCollectorHistory::day)
    val monthlyMax = completedDates.groupingBy { it.take(7) }.eachCount().values.maxOrNull() ?: 0
    val yearlyMax = completedDates.groupingBy { it.take(4) }.eachCount().values.maxOrNull() ?: 0
    val rouletteCount = n(completionTimes.count { (id, time) ->
        val picked = extras.preferences[ReiAnixCollectorHistory.ROULETTE_PREFIX + id]?.toDoubleOrNull()
        picked != null && picked.isFinite() && picked <= time
    })
    val alphabet = complete.mapNotNull { row ->
        val clean = Normalizer.normalize(row.animeTitle.orEmpty().trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").uppercase(Locale.ROOT)
        clean.firstOrNull()?.takeIf { it in 'A'..'Z' }
    }.toSet().size
    val numeric = n(complete.count { it.animeTitle.orEmpty().trim().firstOrNull()?.isDigit() == true })
    val noDropped = library.keys.none { extras.preferences["reianix.personal.status." + it] == "DROPPED" }
    val highScore = n(complete.count { row ->
        val fact = row.aniListId?.takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()?.let { extras.catalogFacts[it] }
        val isPublic = row.metadataSource.orEmpty().lowercase(Locale.ROOT) in setOf("anilist", "kitsu", "kitsu_candidate") &&
            decodeGenres(row.metadataManualFieldsJson).none { it.equals("score", true) }
        val score = fact?.averageScore ?: row.publicScore?.takeIf { isPublic }
        (score ?: 0) >= 90
    })
    val maxStreak = longestCollectorStreak(activeDays)
    val shortTitles = n(completed.keys.count { id ->
        library[id].orEmpty().filter { it.missing != true }.let { episodes ->
            episodes.isNotEmpty() && episodes.all { (it.duration ?: 0.0) in 0.001..899.999 }
        }
    })
    val fullSeasons = n(library.values.count { episodes ->
        episodes.filter { (it.seasonNumber ?: 0) > 0 && it.episodeType.equals("regular", true) }
            .groupBy { it.seasonNumber }.values.any { season ->
                season.isNotEmpty() && season.all { it.missing != true && isCompleted(it) }
            }
    })
    listOf(1 to "Minha primeira coleção", 25 to "Pequeno acervo", 100 to "Biblioteca expansiva",
        250 to "Grande biblioteca", 500 to "Arquivo de animes", 1000 to "Biblioteca infinita").forEach { (target, name) ->
        achievement("library_" + target, name, "Mantenha " + target + " títulos na biblioteca local.", "Coleção", n(target), libraryCount, "STAR")
    }
    listOf(1, 25, 250, 500, 1000, 2500, 5000, 10000).forEach { target ->
        achievement("content_" + target + "h", if (target == 1) "Primeira hora" else target.toString() + " horas",
            "Conclua " + target + " horas de conteúdo local.", "Consumo", target * 3600L, completedDurationSeconds, "SCHEDULE_OUTLINED")
    }
    listOf(1 to "Primeiro dia", 60 to "60 dias ativos", 100 to "100 dias ativos", 180 to "180 dias ativos",
        365 to "Um ano de jornada", 730 to "Dois anos de jornada").forEach { (target, name) ->
        achievement("active_" + target, name, "Registre atividade em " + target + " dias diferentes.", "Atividade", n(target), n(activeDays.size), "HISTORY")
    }
    listOf(7 to "Semana consecutiva", 14 to "Quinzena consecutiva", 30 to "Mês consecutivo").forEach { (target, name) ->
        achievement("streak_" + target, name, "Registre atividade por " + target + " dias consecutivos.", "Atividade", n(target), n(maxStreak), "HISTORY")
    }
    listOf(25, 50, 100, 200, 500).forEach { target ->
        achievement("marathon_" + target, "Maratona de " + target, "Conclua " + target + " episódios de um mesmo anime.",
            "Consumo", n(target), n(animeMarathon), "SCHEDULE_OUTLINED")
    }
    achievement("short", "Histórias curtas", "Conclua 10 animes com episódios inferiores a 15 minutos.", "Consumo", 10, shortTitles)
    achievement("season", "Temporada completa", "Conclua todos os episódios locais de uma temporada, sem arquivos ausentes.", "Consumo", 1, fullSeasons)
    achievement("franchises_10", "Explorador de franquias", "Conclua 10 franquias principais completas (prequelas e sequências finalizadas).", "Exploração", 10, franchises)
    listOf(10 to "Diversidade", 15 to "Multigênero", 20 to "Explorador supremo").forEach { (target, name) ->
        achievement("genres_" + target, name, "Conclua animes de " + target + " gêneros.", "Exploração", n(target), n(genres.size))
    }
    catalogGenres.distinctBy { ReiAnixGenreNames.label(it.removePrefix(ReiAnixGenreNames.PREFIX)).lowercase(Locale.ROOT) }.forEach { key ->
        val label = ReiAnixGenreNames.label(key.removePrefix(ReiAnixGenreNames.PREFIX))
        val value = n(genres[key] ?: 0)
        listOf(10 to "Especialista", 25 to "Mestre", 50 to "Lenda").forEach { (target, name) ->
            achievement("genre_" + key.removePrefix(ReiAnixGenreNames.PREFIX).replace(' ', '_') + "_" + target,
                name + " de " + label, "Conclua " + target + " animes de " + label + ".", "Exploração", n(target), value, dynamic = true)
        }
    }
    achievement("pre1960", "Pioneiros", "Conclua um anime anterior a 1960.", "Exploração", 1, n(years.count { it < 1960 }))
    achievement("decade_1960", "Anos 60", "Conclua um anime da década de 1960.", "Exploração", 1, n(years.count { it in 1960..1969 }))
    achievement("decade_1970", "Anos 70", "Conclua um anime da década de 1970.", "Exploração", 1, n(years.count { it in 1970..1979 }))
    achievement("classics", "Clássicos", "Conclua 10 animes anteriores a 2000.", "Exploração", 10, n(years.count { it < 2000 }))
    achievement("relics", "Relíquias", "Conclua 20 animes anteriores a 1980.", "Exploração", 20, n(years.count { it < 1980 }))
    achievement("decades_5", "Viajante temporal", "Explore 5 décadas.", "Exploração", 5, n(decades))
    achievement("decades_7", "Mestre temporal", "Explore 7 décadas.", "Exploração", 7, n(decades))
    achievement("years_20", "Cronologia", "Conclua animes de 20 anos de lançamento diferentes.", "Exploração", 20, n(years.toSet().size))
    achievement("years_40", "Cronomestre", "Conclua animes de 40 anos de lançamento diferentes.", "Exploração", 40, n(years.toSet().size))
    listOf(1 to "Sessão de cinema", 10 to "Cinéfilo", 25 to "Festival de cinema", 50 to "Mestre do cinema").forEach { (target, name) ->
        achievement("films_" + target, name, "Conclua " + target + " filmes.", "Consumo", n(target), films, "MOVIE_OUTLINED")
    }
    achievement("ova_1", "Primeiro OVA", "Conclua o primeiro OVA.", "Consumo", 1, formatCount("OVA"))
    achievement("ova_10", "Colecionador de OVAs", "Conclua 10 OVAs.", "Consumo", 10, formatCount("OVA"))
    achievement("ona_10", "Explorador de ONAs", "Conclua 10 ONAs.", "Consumo", 10, formatCount("ONA"))
    achievement("specials_10", "Episódios especiais", "Conclua 10 especiais.", "Consumo", 10,
        n(completedRows.count { it.episodeType.equals("special", true) || format(it) == "SPECIAL" }))
    achievement("studios_5", "Explorador de estúdios", "Conclua animes de 5 estúdios.", "Exploração", 5, n(studios.size))
    achievement("alphabet", "Alfabeto", "Conclua um anime de cada letra de A a Z.", "Exploração", 26, n(alphabet))
    achievement("numeric", "Desafio numérico", "Conclua um anime cujo nome começa com número.", "Exploração", 1, numeric)
    listOf(1 to "Destino aleatório", 5 to "Sorte de principiante", 25 to "Mestre da roleta").forEach { (target, name) ->
        achievement("roulette_" + target, name, "Conclua " + target + " animes escolhidos pela roleta.", "Exploração", n(target), rouletteCount)
    }
    achievement("hidden_gems", "Joias escondidas", "Conclua 10 animes com até 10.000 usuários no AniList.", "Exploração", 10, hiddenGems)
    achievement("high_score", "Os melhores", "Conclua 10 animes com nota pública de 9 ou superior.", "Exploração", 10, highScore)
    achievement("no_drop", "Sem desistir", "Conclua 20 animes sem nenhum marcado como abandonado.", "Consumo", 20, if (noDropped) animeCount else 0)
    achievement("monthly", "Desafio mensal", "Conclua 5 animes no mesmo mês.", "Atividade", 5, n(monthlyMax))
    achievement("yearly", "Desafio anual", "Conclua 50 animes no mesmo ano.", "Atividade", 50, n(yearlyMax))
    achievement("notes_1", "Primeira anotação", "Adicione uma nota pessoal.", "Coleção", 1, notes)
    achievement("notes_25", "Cronista", "Adicione notas em 25 animes.", "Coleção", 25, notes)
    achievement("tags_25", "Organização perfeita", "Adicione tags em 25 animes.", "Coleção", 25, tagged)
    achievement("ratings_1", "Minha avaliação", "Avalie um anime.", "Coleção", 1, ratings)
    achievement("ratings_50", "Crítico de animes", "Avalie 50 animes.", "Coleção", 50, ratings)
    achievement("scenes_1", "Memórias", "Salve a primeira cena.", "Coleção", 1, scenes)
    achievement("scenes_25", "Álbum de memórias", "Salve 25 cenas.", "Coleção", 25, scenes)
    achievement("folders_5", "Bibliotecário", "Organize uma biblioteca com 5 pastas.", "Coleção", 5, n(extras.folderCount))

    listOf(25 to "Aprendiz", 50 to "Aventureiro", 500 to "Colecionador de Elite", 1000 to "Otaku Veterano",
        2500 to "Otaku Supremo", 5000 to "Grão-Mestre", 10000 to "Lenda dos Animes", 25000 to "Imperador dos Animes").forEach { (target, name) ->
        title("episodes_" + target, name, target.toString() + " episódios concluídos.", episodeCount >= target)
    }
    listOf(1000 to "Rei dos Animes", 5000 to "Divindade dos Animes", 10000 to "ReiAnix Supremo").forEach { (target, name) ->
        title("animes_" + target, name, target.toString() + " animes concluídos.", animeCount >= target)
    }
    title("library_100", "Bibliotecário do Acervo", "100 animes na biblioteca.", libraryCount >= 100)
    title("scenes_25", "Guardião das Memórias", "25 cenas salvas.", scenes >= 25)
    title("decades_5", "Viajante do Tempo", "5 décadas exploradas.", decades >= 5)
    title("decades_7", "Cronomestre das Décadas", "7 décadas exploradas.", decades >= 7)
    title("films_25", "Cinéfilo de Elite", "25 filmes concluídos.", films >= 25)
    title("marathon_100", "Mestre das Maratonas", "100 episódios de um mesmo anime.", animeMarathon >= 100)
    title("genres_15", "Explorador de Mundos", "15 gêneros explorados.", genres.size >= 15)
    title("studios_25", "Mestre dos Estúdios", "25 estúdios explorados.", studios.size >= 25)
    title("days_365", "Jornada Eterna", "365 dias ativos.", activeDays.size >= 365)
    title("hours_1000", "Imortal", "1.000 horas de conteúdo concluído.", completedDurationSeconds >= 1000L * 3600L)
    val specializations = listOf(
        "action" to "Guerreiro Lendário", "adventure" to "Aventureiro dos Mundos", "fantasy" to "Mago Supremo",
        "romance" to "Coração Romântico", "comedy" to "Mestre do Humor", "drama" to "Alma Dramática",
        "mystery" to "Detetive Supremo", "horror" to "Caçador de Pesadelos", "psychological" to "Mestre da Mente",
        "sci fi" to "Viajante Estelar", "mecha" to "Piloto de Elite", "sports" to "Campeão Olímpico",
        "music" to "Alma Musical", "slice of life" to "Mestre da Tranquilidade", "historical" to "Arqueólogo",
        "isekai" to "Viajante de Isekai", "supernatural" to "Guardião Sobrenatural", "thriller" to "Mestre do Suspense",
        "shounen" to "Lenda Shounen", "seinen" to "Mestre Seinen", "shoujo" to "Explorador Shoujo",
        "josei" to "Especialista Josei", "magical girls" to "Guardião da Magia",
    )
    specializations.forEach { (genre, name) ->
        val count = if (genre == "magical girls") complete.count { row ->
            decodeGenres(row.genresJson).any {
                it.trim().lowercase(Locale.ROOT) in setOf("magical girls", "magical girl", "mahou shoujo", "garotas mágicas")
            }
        } else genres[ReiAnixGenreNames.key(genre)] ?: 0
        val label = if (genre == "magical girls") "garotas mágicas" else ReiAnixGenreNames.label(genre)
        title("specialization_" + genre.replace(' ', '_'), name, "10 animes de " + label + " concluídos.", count >= 10)
    }
    title("roulette_10", "Escolhido pelo Destino", "Conclua 10 animes escolhidos pela roleta.", rouletteCount >= 10)
    title("alphabet", "Mestre do Alfabeto", "Complete o desafio A–Z.", alphabet == 26)
    title("relics", "Caçador de Relíquias", "Conclua 20 animes anteriores a 1980.", years.count { it < 1980 } >= 20)
    title("hidden_gems", "Caçador de Joias", "Conclua 10 animes com até 10.000 usuários no AniList.", hiddenGems >= 10)
    title("rewatches_20", "Eterno Nostálgico", "Reassista 20 animes completos.", rewatches >= 20)
    title("franchises_10", "Mestre das Franquias", "Conclua 10 franquias principais completas.", franchises >= 10)
    title("ghibli", "Espírito Ghibli", "Conclua 10 animes do Studio Ghibli.", complete.count {
        it.studio.orEmpty().split(',').any { studio -> studio.trim().equals("Studio Ghibli", true) }
    } >= 10)
    // The card is a complete 3x3 challenge, not a random or time-based unlock.
    val bingoCompleted = achievements.count { it.id in COLLECTOR_BINGO_IDS && it.unlocked }.toLong()
    achievement("bingo", "Bingo de animes", "Complete as 9 metas: primeiro episódio, anime, acervo, hora, dia, filme, nota, avaliação e cena.", "Exploração", 9, bingoCompleted)
    title("achievements_100", "Mestre das Conquistas", "Desbloqueie 100 conquistas.", achievements.count { it.unlocked } >= 100)
    title("all_fixed", "Lenda das Animações", "Desbloqueie todas as conquistas fixas.",
        achievements.filter { it.id in fixedIds }.all { it.unlocked })
}

internal val COLLECTOR_BINGO_IDS = listOf("first_episode", "anime_1", "extra_library_1", "extra_content_1h",
    "extra_active_1", "extra_films_1", "extra_notes_1", "extra_ratings_1", "extra_scenes_1")

/** Longest recorded run; calendar arithmetic avoids 23/25-hour DST errors. */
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
