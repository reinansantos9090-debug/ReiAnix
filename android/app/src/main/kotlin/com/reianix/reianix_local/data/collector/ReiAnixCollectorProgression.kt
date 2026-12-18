package com.reianix.reianix_local.data.collector

import com.reianix.reianix_local.data.sqlite.ReiAnixCollectorEpisodeRow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class CollectorGoal(val id: String, val kind: String, val target: Int, val progress: Int, val xp: Int) {
    val completed get() = progress >= target
}
data class CollectorChallenges(
    val daily: List<CollectorGoal> = emptyList(),
    val bingo: List<CollectorGoal> = emptyList(),
    val dailyBonus: Boolean = false,
    val bingoLine: Boolean = false,
    val bingoFull: Boolean = false,
) {
    // Stable legacy field names retain compatibility with saved progression.
    val weekly get() = bingo
    val weeklyBonus get() = bingoFull
}
internal data class CollectorProgressionResult(
    val journey: ReiAnixCollectorJourney,
    val writes: Map<String, String>,
)

/** Permanent grants use stable IDs, not translated names or mutable counters. */
internal object CollectorProgression {
    const val PREFIX = "collector.xp.v2."
    const val EVENT = "collector.event.v2."
    const val PLAN = "collector.plan.v2."
    private const val MIGRATION = PREFIX + "migration"
    private const val LAST_DAY = PREFIX + "latest_day"
    private const val FIRST_DAY = PREFIX + "first_day"
    private const val GRANT = PREFIX + "grant."
    private const val LEVEL_FLOOR = PREFIX + "level_floor"
    private val anchors = listOf(1 to 0, 5 to 40, 10 to 90, 20 to 208, 30 to 346, 50 to 682, 75 to 1218, 100 to 1872)

    // Previous curve, retained only to grandfather the level a player had before this redesign.
    private fun legacyThreshold(level: Int): Int {
        val l = level.coerceAtLeast(1)
        val upper = anchors.indexOfFirst { it.first >= l }
        if (upper == 0) return 0
        if (upper < 0) return (1872L + (l - 100L) * 28L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val (a,x) = anchors[upper-1]
        val (b,y) = anchors[upper]
        return x + (y-x) * (l-a) / (b-a)
    }

    /** Increasing XP per level after 100 makes the long tail progressively harder. */
    fun threshold(level: Int): Int {
        val l = level.coerceAtLeast(1)
        if (l <= 100) return legacyThreshold(l)
        val delta = (l - 100L)
        return (1872L + delta * 28L + delta * (delta - 1L) / 20L)
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private fun levelFor(xp: Int, thresholdAt: (Int) -> Int): Int {
        var low = 1
        var high = (xp.coerceAtLeast(0) / 10 + 2).coerceAtMost(Int.MAX_VALUE / 28)
        while (low < high) {
            val mid = low + (high-low+1)/2
            if (thresholdAt(mid) <= xp) low = mid else high = mid-1
        }
        return low
    }

    fun level(xp: Int): Int = levelFor(xp, ::threshold)
    private fun legacyLevel(xp: Int): Int = levelFor(xp, ::legacyThreshold)
    fun points(a: ReiAnixCollectorAchievement): Int {
        val id = a.id.removePrefix("extra_")
        val n = a.target
        return when {
            id.startsWith("legacy_") -> n.coerceIn(1L, 100L).toInt()
            id.startsWith("anime_") -> when { n <= 1 -> 1; n <= 5 -> 2; n <= 10 -> 4; n <= 25 -> 6; else -> 10 }
            id == "first_episode" -> 1
            id.startsWith("episodes_") -> when { n <= 10 -> 2; n <= 50 -> 3; n <= 100 -> 5; n <= 500 -> 15; else -> 25 }
            id.startsWith("content_") -> when {
                n <= 3600 -> 1
                n <= 10*3600 -> 3
                n <= 50*3600 -> 5
                n <= 100*3600 -> 7
                n <= 250*3600 -> 10
                n <= 500*3600 -> 12
                else -> 1 // 1,000 hours is optional prestige, not a level gate.
            }
            id.startsWith("active_") || id.startsWith("streak_") -> when {
                n <= 1 -> 1; n <= 7 -> 4; n <= 14 -> 6; n <= 30 -> 10; n <= 100 -> 20; n <= 365 -> 30; else -> 40
            }
            id.startsWith("library_") -> when { n <= 1 -> 1; n <= 10 -> 2; n <= 50 -> 3; n <= 100 -> 5; n <= 500 -> 8; else -> 12 }
            id.startsWith("genre_") -> when { n <= 3 -> 2; n <= 10 -> 4; n <= 25 -> 8; else -> 12 }
            id.startsWith("marathon_") -> when { n <= 10 -> 3; n <= 50 -> 8; n <= 100 -> 12; else -> 1 }
            id in setOf("alphabet","franchises_10","yearly") -> 25
            id in setOf("hidden_gems","monthly","bingo","years_40","decades_7") -> 10
            id in setOf("pre1960","relics","high_score") -> 6
            else -> when { n <= 1 -> 1; n <= 5 -> 3; n <= 10 -> 4; n <= 25 -> 6; n <= 50 -> 10; else -> 15 }
        }
    }
    private fun format() = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
    fun day(ms: Long = System.currentTimeMillis()) = format().format(Date(ms))
    private fun date(value: String): Calendar = Calendar.getInstance().apply { time = requireNotNull(format().parse(value)) }
    fun week(value: String): String {
        val calendar = date(value)
        val days = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7
        calendar.add(Calendar.DAY_OF_YEAR, -days)
        return format().format(calendar.time)
    }
    private fun validDay(value: String): Boolean = value.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")) && runCatching { format().parse(value) != null }.getOrDefault(false)
    private data class Goal(val kind: String, val target: Int, val xp: Int) {
        fun encode() = "$kind:$target:$xp"
    }
    private fun decode(raw: String): List<Goal> = raw.split(",").mapNotNull { item ->
        val parts = item.split(":")
        if (parts.size != 3) return@mapNotNull null
        val n = parts[1].toIntOrNull()?.takeIf { it in 1..600 } ?: return@mapNotNull null
        val xp = parts[2].toIntOrNull()?.takeIf { it in 0..3 } ?: return@mapNotNull null
        Goal(parts[0],n,xp)
    }
    private const val MISSION_PLAN = "collector.missions.v3.plan."
    private const val MISSION_SEED = "collector.missions.v3.seed"
    private const val MISSION_START = "collector.missions.v3.start"

    private fun completedEpisode(row:ReiAnixCollectorEpisodeRow):Boolean =
        row.watched==true || (row.duration?.let { it.isFinite() && it>0 && (row.progress ?: 0.0)>=it*.90 }==true)

    /** Only feasible goals enter the pool. One family per period; duration and
     * completion variants are alternatives, never extra copies of a mission. */
    private fun family(kind:String):String=when(kind) {
        "episodes","finish_anime" -> "completion"
        "titles" -> "discovery"
        else -> kind
    }

    private fun pool(rows:List<ReiAnixCollectorEpisodeRow>,weekly:Boolean):List<Goal> {
        val active=rows.filter { it.missing!=true }
        if(active.isEmpty()) return emptyList()
        val titles=active.groupBy { it.animeId }
        val anime=titles.filterValues { it.any { row -> !row.mediaKind.equals("video",true) } }
        val unfinished=active.count { !completedEpisode(it) }
        val unfinishedTitles=anime.count { (_,items)->items.any { !completedEpisode(it) } }
        val result=mutableListOf<Goal>()
        fun add(kind:String,targets:List<Int>,capacity:Int=Int.MAX_VALUE) {
            targets.distinct().filter { it<=capacity }.forEach { n ->
                val xp=when {
                    kind=="minutes" -> if(n >= (if(weekly) 120 else 25)) 2 else 1
                    kind=="episodes" -> if(n>=2) 2 else 1
                    kind=="finish_anime" -> 3
                    n>=3 -> 2
                    else -> 1
                }
                result+=Goal(kind,n,xp)
            }
        }
        val seconds=active.sumOf { (it.duration?.takeIf { n-> n.isFinite() && n>0 } ?: 0.0).coerceAtMost(86400.0) }
        val hasUnknownDuration=active.any { row->row.duration?.let { it.isFinite() && it>0 }!=true }
        val feasibleMinutes=(seconds/60).toInt().coerceAtLeast(if(hasUnknownDuration) 5 else 0)
        add("minutes",if(weekly) listOf(5,10,15,30,45,60,90,120,150,180,240) else listOf(5,10,15,20,25,30,40),feasibleMinutes)
        add("episodes",if(weekly) listOf(1,2,3,5,7,10,15) else listOf(1,2,3),unfinished)
        // Completing a title is offered only when its remaining episodes fit the period.
        val completable=anime.count { (_,items) ->
            val remaining=items.filterNot(::completedEpisode)
            remaining.isNotEmpty() && remaining.size <= (if(weekly) 12 else 2)
        }
        if(unfinishedTitles>0) add("finish_anime",listOf(1),completable)
        add("titles",if(weekly) listOf(1,2,3,4,5,7) else listOf(1,2,3),titles.size)
        if(weekly) add("days",listOf(2,3,4,5))
        val sizes=if(weekly) listOf(1,2,3,4,5) else listOf(1,2)
        add("rating",sizes,anime.size)
        add("note",sizes,anime.size)
        add("tags",sizes,anime.size)
        add("status",sizes,anime.size)
        add("favorite",sizes,anime.values.count { it.first().favorite!=true })
        add("pin",sizes,anime.values.count { it.first().pinned!=true })
        add("scene",listOf(1))
        add("roulette",if(weekly) listOf(1,2,3) else listOf(1),anime.size)
        return result
    }

    private fun choosePlan(period:String,weekly:Boolean,rows:List<ReiAnixCollectorEpisodeRow>,
        state:Map<String,String>,seed:String,other:List<Goal> = emptyList()):List<Goal> {
        val prefix=MISSION_PLAN+(if(weekly) "w." else "d.")
        val previous=state.entries.filter { it.key.startsWith(prefix) && it.key.removePrefix(prefix)<period }
            .sortedByDescending { it.key }.take(if(weekly) 8 else 14).map { decode(it.value) }
        val candidates=pool(rows,weekly).shuffled(kotlin.random.Random((seed+"|"+prefix+period).hashCode()))
        fun recency(goal:Goal,exact:Boolean):Int {
            val index=previous.indexOfFirst { old -> old.any {
                if(exact) it.kind==goal.kind && it.target==goal.target else family(it.kind)==family(goal.kind)
            } }
            return if(index<0) Int.MAX_VALUE else index
        }
        val ranked=candidates.sortedWith(compareByDescending<Goal> { recency(it,false) }
            .thenByDescending { recency(it,true) }
            .thenByDescending { candidate -> other.none { it.kind==candidate.kind && it.target==candidate.target } })
        return ranked.distinctBy { family(it.kind) }.take(if(weekly) 9 else 3)
    }

    private fun completedLine(goals: List<CollectorGoal>): Boolean =
        goals.size == 9 && listOf(listOf(0,1,2),listOf(3,4,5),listOf(6,7,8),
            listOf(0,3,6),listOf(1,4,7),listOf(2,5,8),listOf(0,4,8),listOf(2,4,6)).any { line -> line.all { goals[it].completed } }

    fun reconcile(original: ReiAnixCollectorJourney, rows: List<ReiAnixCollectorEpisodeRow>, prefs: Map<String,String>,
        sceneDates: List<String> = emptyList(), today: String = day()): CollectorProgressionResult {
        val writes = linkedMapOf<String,String>()
        val state = prefs.toMutableMap()
        val hadLegacyProgression =
            MIGRATION in prefs ||
                FIRST_DAY in prefs ||
                prefs.keys.any { it.startsWith(GRANT) } ||
                original.episodesCompleted > 0 ||
                original.achievements.any { it.unlocked }
        fun write(key: String, value: String) { if (state[key] != value) { state[key]=value; writes[key]=value } }
        fun grant(id: String, points: Int) { val k=GRANT+id; if (k !in state) write(k,points.toString()) }
        val effectiveDay = maxOf(today, prefs[LAST_DAY]?.takeIf(::validDay) ?: today)
        write(LAST_DAY,effectiveDay)
        // A legacy one-off genre badge is the same Bronze milestone in the new ladder.
        // Grant its replacement with zero XP so the redesign never awards the same goal twice.
        val currentAchievementIds = original.achievements.mapTo(hashSetOf()) { it.id }
        state.keys.filter { it.startsWith(GRANT + "a.genre_") }.forEach { key ->
            val oldId = key.removePrefix(GRANT + "a.")
            val genre = oldId.removePrefix("genre_")
            val replacementId = "extra_genre_" + genre + "_3"
            val replacement = GRANT + "a." + replacementId
            // Only map a legacy badge into the new curated ladder when that exact
            // genre still has a Bronze card. Rare/removed genres remain archived once.
            if (replacementId in currentAchievementIds && replacement !in state) {
                write(replacement, "0")
            }
        }
        // Keep the old fixed bingo only for players who had already earned it.
        // New progress for this same stable achievement comes from the weekly card.
        original.achievements.filter { it.unlocked && (it.id!="extra_bingo" || MIGRATION !in prefs) }
            .distinctBy { it.id }.forEach { grant("a."+it.id,points(it)) }
        fun sumXp(): Int = state.asSequence().filter { it.key.startsWith(GRANT) }.sumOf { (it.value.toLongOrNull() ?: 0L).coerceIn(0L,100L) }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (MIGRATION !in state) {
            val oldLevel = 1 + original.episodesCompleted / 10
            // Keep already earned legacy levels; only the difference is credited once.
            write(MIGRATION,(legacyThreshold(oldLevel)-sumXp()).coerceAtLeast(0).toString())
        }
        val week = week(effectiveDay)
        fun plan(key: String, generate: () -> List<Goal>): List<Goal> {
            state[key]?.let { return decode(it) }
            val goals = generate()
            if (goals.isNotEmpty()) write(key,goals.joinToString(",") { it.encode() })
            return goals
        }
        val seed=state[MISSION_SEED] ?: java.util.UUID.randomUUID().toString().also { write(MISSION_SEED,it) }
        val missionStart=state[MISSION_START]?.takeIf(::validDay) ?: effectiveDay.also { write(MISSION_START,it) }
        // Activity is recorded at committed playback/action events, not at screen visits.
        // Settle every previously issued card, even if the app was not opened at midnight.
        val facts = mutableMapOf<String,MutableMap<String,Int>>()
        val distinctFacts=mutableMapOf<String,MutableMap<String,MutableSet<String>>>()
        state.forEach { (key,value) ->
            if (!key.startsWith(EVENT)) return@forEach
            val parts=key.removePrefix(EVENT).split(".")
            if (parts.size < 2 || !validDay(parts[0]) || parts[0] > effectiveDay) return@forEach
            val metrics=facts.getOrPut(parts[0]) { mutableMapOf() }
            val amount=if(parts[1]=="seconds") (value.toIntOrNull() ?: 0).coerceIn(0,86400) else 1
            metrics[parts[1]]=(metrics[parts[1]] ?: 0)+amount
            if(parts.size>=3 && parts[1]!="seconds") distinctFacts.getOrPut(parts[0]) { mutableMapOf() }
                .getOrPut(parts[1]) { mutableSetOf() }.add(parts.drop(2).joinToString("."))
        }
        val firstDay=prefs[FIRST_DAY]?.takeIf(::validDay)
            ?: minOf(effectiveDay,facts.keys.minOrNull() ?: effectiveDay)
        write(FIRST_DAY,firstDay)
        sceneDates.distinct().filter { validDay(it) && it in firstDay..effectiveDay }.forEach { date ->
            write(EVENT+date+".scene.saved","1")
            val metrics=facts.getOrPut(date) { mutableMapOf() }; metrics["scene"]=1
        }
        val activeDates=facts.keys.filter { it in firstDay..effectiveDay }.sorted()
        val daysByWeek=activeDates.groupBy(::week)
        // Existing earned XP remains permanent. Replace the old active bingo
        // with a new mission plan; old expired issued cards settle only once.
        val missionDates=(activeDates.filter { it>=missionStart }+effectiveDay).distinct().sorted()
        val weeks=(missionDates.map(::week)+week).distinct().sorted()
        weeks.forEach { start -> plan(MISSION_PLAN+"w."+start) { choosePlan(start,true,rows,state,seed) } }
        missionDates.forEach { date ->
            val weekly=state[MISSION_PLAN+"w."+week(date)]?.let(::decode).orEmpty()
            plan(MISSION_PLAN+"d."+date) { choosePlan(date,false,rows,state,seed,weekly) }
        }
        fun project(goals: List<Goal>, dates: List<String>,modern:Boolean): List<CollectorGoal> {
            fun count(key:String) = dates.sumOf { facts[it]?.get(key) ?: 0 }
            return goals.mapIndexed { index,g ->
                val value = when(g.kind) {
                    "minutes" -> count("seconds")/60
                    "days" -> dates.count { (facts[it]?.get("seconds") ?: 0)>=60 || (facts[it]?.get("episodes") ?: 0)>0 }
                    "scene" -> count("scene")
                    else -> if(modern) dates.flatMap { distinctFacts[it]?.get(g.kind).orEmpty() }.toSet().size else count(g.kind)
                }
                CollectorGoal(if(modern) g.kind else index.toString(),g.kind,g.target,value.coerceIn(0,g.target),g.xp)
            }
        }
        var daily = emptyList<CollectorGoal>()
        var bingo = emptyList<CollectorGoal>()
        state.filterKeys { it.startsWith(PLAN) || it.startsWith(MISSION_PLAN) }.toList().forEach { (key,raw) ->
            val modern=key.startsWith(MISSION_PLAN)
            val period=key.removePrefix(if(modern) MISSION_PLAN else PLAN)
            val start=period.substringAfter('.')
            if (!validDay(start) || start>effectiveDay) return@forEach
            val dailyPeriod=period.startsWith("d.")
            if(!modern && ((dailyPeriod && start>=missionStart) || (!dailyPeriod && start>=week(missionStart)))) return@forEach
            val dates=if(dailyPeriod) listOf(start).filter { it >= firstDay } else daysByWeek[start].orEmpty()
            val goals=project(decode(raw),dates,modern)
            if(dailyPeriod) {
                goals.filter { it.completed }.forEach { grant("d."+start+"."+it.id,it.xp) }
                if(goals.isNotEmpty() && goals.all { it.completed } && (modern || goals.size==3)) grant("d."+start+".bonus",2)
                if(start==effectiveDay) daily=goals.map { goal ->
                    if(GRANT+"d."+start+"."+goal.id in state) goal.copy(progress=goal.target) else goal
                }
            } else {
                if(modern) goals.filter { it.completed }.forEach { grant("w."+start+"."+it.id,it.xp) }
                else if(completedLine(goals)) grant("w."+start+".line",3)
                if(goals.isNotEmpty() && goals.all { it.completed } && (modern || goals.size==9)) {
                    grant("w."+start+".full",10)
                    if(goals.size==9) original.achievements.firstOrNull { it.id=="extra_bingo" }?.let { grant("a."+it.id,points(it)) }
                }
                if(start==week) bingo=goals.map { goal ->
                    if(GRANT+"w."+start+"."+goal.id in state) goal.copy(progress=goal.target) else goal
                }
            }
        }
        // A second time projection cannot revoke already earned points.
        val xp=(sumXp().toLong()+(state[MIGRATION]?.toLongOrNull() ?: 0L).coerceAtLeast(0)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val previousLevelFloor = state[LEVEL_FLOOR]?.toIntOrNull()?.coerceAtLeast(1) ?: if (hadLegacyProgression) legacyLevel(xp) else level(xp)
        val level = maxOf(previousLevelFloor, level(xp))
        write(LEVEL_FLOOR, level.toString())
        val start=threshold(level)
        val next=threshold(level+1)
        val into=(xp-start).coerceAtLeast(0)
        val achievements=original.achievements.map { a ->
            if (GRANT+"a."+a.id in state) a.copy(unlocked=true, progress=a.target, value=maxOf(a.value,a.target))
            else if(a.id=="extra_bingo") {
                val completed=bingo.count { it.completed }.toLong()
                a.copy(unlocked=false,progress=completed,value=completed)
            } else a
        }
        val currentIds = achievements.mapTo(hashSetOf()) { it.id }
        val historicIds = state.keys.asSequence()
            .filter { it.startsWith(GRANT + "a.") }
            .map { it.removePrefix(GRANT + "a.") }
            .filter { it !in currentIds }
            // Do not create a second archive card for a zero-XP Bronze alias when its old badge is archived.
            .filterNot { id ->
                // The legacy one-off genre badge is represented by the new Bronze card
                // when that genre remains in the curated set. Rare removed genres stay archived.
                id.startsWith("genre_") &&
                    (GRANT + "a.extra_genre_" + id.removePrefix("genre_") + "_3") in state &&
                    ("extra_genre_" + id.removePrefix("genre_") + "_3") in currentIds
            }
            .distinct().sorted().toList()
        val historicAchievements = historicIds.map { oldId ->
            val readable = oldId.removePrefix("extra_").replace('_', ' ')
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }
            val historicPoints = (state[GRANT + "a." + oldId]?.toIntOrNull() ?: 1).coerceIn(1, 100)
            ReiAnixCollectorAchievement(
                id = "legacy_" + oldId,
                title = "Conquista preservada: " + readable,
                description = "Desbloqueada antes da reformulação. O XP histórico foi mantido.",
                category = "Histórico",
                target = historicPoints.toLong(), progress = historicPoints.toLong(),
                value = historicPoints.toLong(), unlocked = true, icon = "WORKSPACE_PREMIUM",
            )
        }
        val allAchievements = (achievements + historicAchievements).sortedWith(
            compareBy<ReiAnixCollectorAchievement> { it.category }.thenBy { it.id }
        )
        val titles=original.titles
        val active=titles.firstOrNull { it.id==original.activeTitle && it.unlocked } ?: titles.firstOrNull { it.unlocked }
        // Keep dynamic or removed achievements in the permanent XP ledger, not as duplicate goals.
        val challenges=CollectorChallenges(daily,bingo,GRANT+"d."+effectiveDay+".bonus" in state,
            GRANT+"w."+week+".line" in state,GRANT+"w."+week+".full" in state)
        return CollectorProgressionResult(original.copy(xp=xp,level=level,xpIntoLevel=into,
            xpToNext=(next-xp).coerceAtLeast(0),levelProgress=(into.toFloat()/(next-start).coerceAtLeast(1)).coerceIn(0f,1f),
            achievements=allAchievements,achievementsUnlocked=achievements.count { it.unlocked },achievementsTotal=achievements.size,titles=titles,
            activeTitle=active?.id,activeTitleLabel=active?.title,challenges=challenges,schemaVersion=3),writes)
    }
}
