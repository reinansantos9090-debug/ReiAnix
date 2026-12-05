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
)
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
    private val anchors = listOf(1 to 0, 5 to 40, 10 to 90, 20 to 208, 30 to 346, 50 to 682, 75 to 1218, 100 to 1872)
    fun threshold(level: Int): Int {
        val l = level.coerceAtLeast(1)
        val upper = anchors.indexOfFirst { it.first >= l }
        if (upper == 0) return 0
        if (upper < 0) return (1872L + (l - 100L) * 28L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val (a,x) = anchors[upper-1]
        val (b,y) = anchors[upper]
        return x + (y-x) * (l-a) / (b-a)
    }
    fun level(xp: Int): Int {
        var low = 1
        var high = (xp.coerceAtLeast(0) / 10 + 2).coerceAtMost(Int.MAX_VALUE / 28)
        while (low < high) {
            val mid = low + (high-low+1)/2
            if (threshold(mid) <= xp) low = mid else high = mid-1
        }
        return low
    }
    fun points(a: ReiAnixCollectorAchievement): Int {
        val id = a.id.removePrefix("extra_")
        val n = a.target
        return when {
            id.startsWith("anime_") -> when { n <= 1 -> 1; n <= 5 -> 2; n <= 10 -> 4; n <= 25 -> 6; else -> 10 }
            id == "first_episode" -> 1
            id.startsWith("episodes_") -> when { n <= 10 -> 2; n <= 50 -> 3; n <= 100 -> 5; n <= 500 -> 15; else -> 25 }
            id.startsWith("content_") -> when {
                n <= 3600 -> 1; n <= 10*3600 -> 3; n <= 25*3600 -> 5; n <= 50*3600 -> 7
                n <= 100*3600 -> 10; n <= 250*3600 -> 15; n <= 500*3600 -> 20
                n <= 1000*3600 -> 30; n <= 2500*3600 -> 50; n <= 5000*3600 -> 75; else -> 100
            }
            id.startsWith("active_") || id.startsWith("streak_") -> when { n <= 1 -> 1; n <= 7 -> 4; n <= 14 -> 6; n <= 30 -> 10; n <= 100 -> 20; n <= 365 -> 40; else -> 75 }
            id.startsWith("library_") -> when { n <= 1 -> 1; n <= 10 -> 2; n <= 50 -> 3; n <= 100 -> 5; n <= 500 -> 10; else -> 15 }
            id.startsWith("genre_") -> when { n <= 3 -> 2; n <= 10 -> 4; n <= 25 -> 8; else -> 15 }
            id.startsWith("marathon_") -> when { n <= 10 -> 3; n <= 25 -> 5; n <= 50 -> 8; n <= 100 -> 12; n <= 200 -> 20; else -> 35 }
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
    private fun dailyPlan(day: String, rows: List<ReiAnixCollectorEpisodeRow>): List<Goal> {
        val pool = listOf(Goal("minutes",10,1),Goal("minutes",20,2),Goal("minutes",30,2))
        val active = rows.filter { it.missing != true }
        if (active.isEmpty()) return emptyList()
        val tasks = mutableListOf(Goal("rating",1,1),Goal("note",1,1),Goal("scene",1,1))
        if (active.any { !it.mediaKind.equals("video",true) }) tasks += Goal("roulette",1,1)
        if (active.any { it.watched != true && ((it.progress ?: 0.0) < (it.duration ?: Double.MAX_VALUE)*.90) }) tasks += Goal("episodes",1,2)
        // Deterministic per date. One viewing task + two different optional actions.
        val seed = day.hashCode()
        val offset = (seed and Int.MAX_VALUE) % tasks.size
        return listOf(pool[(seed and Int.MAX_VALUE)%pool.size],tasks[offset],tasks[(offset+1)%tasks.size])
    }
    private fun weeklyPlan(week: String, rows: List<ReiAnixCollectorEpisodeRow>): List<Goal> {
        val available=rows.filter { it.missing != true }
        if (available.isEmpty()) return emptyList()
        val offset=(week.hashCode() and Int.MAX_VALUE)%3
        val goals=listOf(
            Goal("minutes",10+offset*5,0), Goal("rating",1,0), Goal("minutes",30+offset*5,0),
            if(available.any { !it.mediaKind.equals("video",true) }) Goal("roulette",1,0) else Goal("minutes",5,0),
            Goal("days",2,0), Goal("note",1,0), Goal("scene",1,0), Goal("days",3+offset,0), Goal("minutes",60+offset*15,0),
        )
        return goals.shuffled(kotlin.random.Random(week.hashCode()))
    }
    private fun completedLine(goals: List<CollectorGoal>): Boolean =
        goals.size == 9 && listOf(listOf(0,1,2),listOf(3,4,5),listOf(6,7,8),
            listOf(0,3,6),listOf(1,4,7),listOf(2,5,8),listOf(0,4,8),listOf(2,4,6)).any { line -> line.all { goals[it].completed } }

    fun reconcile(original: ReiAnixCollectorJourney, rows: List<ReiAnixCollectorEpisodeRow>, prefs: Map<String,String>,
        sceneDates: List<String> = emptyList(), today: String = day()): CollectorProgressionResult {
        val writes = linkedMapOf<String,String>()
        val state = prefs.toMutableMap()
        fun write(key: String, value: String) { if (state[key] != value) { state[key]=value; writes[key]=value } }
        fun grant(id: String, points: Int) { val k=GRANT+id; if (k !in state) write(k,points.toString()) }
        val effectiveDay = maxOf(today, prefs[LAST_DAY]?.takeIf(::validDay) ?: today)
        write(LAST_DAY,effectiveDay)
        // Keep the old fixed bingo only for players who had already earned it.
        // New progress for this same stable achievement comes from the weekly card.
        original.achievements.filter { it.unlocked && (it.id!="extra_bingo" || MIGRATION !in prefs) }
            .distinctBy { it.id }.forEach { grant("a."+it.id,points(it)) }
        fun sumXp(): Int = state.asSequence().filter { it.key.startsWith(GRANT) }.sumOf { (it.value.toLongOrNull() ?: 0L).coerceIn(0L,100L) }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        if (MIGRATION !in state) {
            val oldLevel = 1 + original.episodesCompleted / 10
            // Keep already earned legacy levels; only the difference is credited once.
            write(MIGRATION,(threshold(oldLevel)-sumXp()).coerceAtLeast(0).toString())
        }
        val week = week(effectiveDay)
        fun plan(key: String, generate: () -> List<Goal>): List<Goal> {
            state[key]?.let { return decode(it) }
            val goals = generate()
            if (goals.isNotEmpty()) write(key,goals.joinToString(",") { it.encode() })
            return goals
        }
        plan(PLAN+"d."+effectiveDay) { dailyPlan(effectiveDay,rows) }
        plan(PLAN+"w."+week) { weeklyPlan(week,rows) }
        // Activity is recorded at committed playback/action events, not at screen visits.
        // Settle every previously issued card, even if the app was not opened at midnight.
        val facts = mutableMapOf<String,MutableMap<String,Int>>()
        state.forEach { (key,value) ->
            if (!key.startsWith(EVENT)) return@forEach
            val parts=key.removePrefix(EVENT).split(".")
            if (parts.size < 2 || !validDay(parts[0]) || parts[0] > effectiveDay) return@forEach
            val metrics=facts.getOrPut(parts[0]) { mutableMapOf() }
            val amount=if(parts[1]=="seconds") (value.toIntOrNull() ?: 0).coerceIn(0,86400) else 1
            metrics[parts[1]]=(metrics[parts[1]] ?: 0)+amount
        }
        val firstDay=prefs[FIRST_DAY]?.takeIf(::validDay)
            ?: minOf(effectiveDay,facts.keys.minOrNull() ?: effectiveDay)
        write(FIRST_DAY,firstDay)
        sceneDates.distinct().filter { validDay(it) && it in firstDay..effectiveDay }.forEach { date ->
            write(EVENT+date+".scene.saved","1")
            val metrics=facts.getOrPut(date) { mutableMapOf() }; metrics["scene"]=1
        }
        // A user need not open the Collector on each day to earn an issued challenge.
        // Missing periods with real events receive their deterministic plan on the next refresh.
        val activeDates=facts.keys.filter { it in firstDay..effectiveDay }.sorted()
        activeDates.forEach { date -> plan(PLAN+"d."+date) { dailyPlan(date,rows) } }
        val daysByWeek=activeDates.groupBy(::week)
        daysByWeek.keys.forEach { start -> plan(PLAN+"w."+start) { weeklyPlan(start,rows) } }
        fun project(goals: List<Goal>, dates: List<String>): List<CollectorGoal> {
            fun count(key:String) = dates.sumOf { facts[it]?.get(key) ?: 0 }
            return goals.mapIndexed { index,g ->
                val value = when(g.kind) {
                    "minutes" -> count("seconds")/60
                    "days" -> dates.count { (facts[it]?.get("seconds") ?: 0)>=60 || (facts[it]?.get("episodes") ?: 0)>0 }
                    else -> count(g.kind)
                }
                CollectorGoal(index.toString(),g.kind,g.target,value.coerceIn(0,g.target),g.xp)
            }
        }
        var daily = emptyList<CollectorGoal>()
        var bingo = emptyList<CollectorGoal>()
        state.filterKeys { it.startsWith(PLAN) }.toList().forEach { (key,raw) ->
            val period=key.removePrefix(PLAN)
            val start=period.substringAfter('.')
            if (!validDay(start) || start>effectiveDay) return@forEach
            val dailyPeriod=period.startsWith("d.")
            val dates=if(dailyPeriod) listOf(start).filter { it >= firstDay } else daysByWeek[start].orEmpty()
            val goals=project(decode(raw),dates)
            if(dailyPeriod) {
                goals.filter { it.completed }.forEach { grant("d."+start+"."+it.id,it.xp) }
                if(goals.size==3 && goals.all { it.completed }) grant("d."+start+".bonus",2)
                if(start==effectiveDay) daily=goals.map { goal ->
                    if(GRANT+"d."+start+"."+goal.id in state) goal.copy(progress=goal.target) else goal
                }
            } else {
                if(completedLine(goals)) grant("w."+start+".line",3)
                if(goals.size==9 && goals.all { it.completed }) {
                    grant("w."+start+".full",10)
                    original.achievements.firstOrNull { it.id=="extra_bingo" }?.let { grant("a."+it.id,points(it)) }
                }
                if(start==week) bingo=if(GRANT+"w."+start+".full" in state) goals.map { it.copy(progress=it.target) } else goals
            }
        }
        // A second time projection cannot revoke already earned points.
        val xp=(sumXp().toLong()+(state[MIGRATION]?.toLongOrNull() ?: 0L).coerceAtLeast(0)).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        val level=level(xp)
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
        val titles=original.titles.map { title ->
            when(title.id) {
                "extra_achievements_100" -> title.copy(unlocked=achievements.count { it.unlocked }>=100)
                "extra_all_fixed" -> title.copy(unlocked=achievements.filterNot {
                    it.id.startsWith("genre_") || it.id.startsWith("extra_genre_")
                }.all { it.unlocked })
                else -> title
            }
        }
        val active=titles.firstOrNull { it.id==original.activeTitle && it.unlocked } ?: titles.firstOrNull { it.unlocked }
        // Keep dynamic or removed achievements in the permanent XP ledger, not as duplicate goals.
        val challenges=CollectorChallenges(daily,bingo,GRANT+"d."+effectiveDay+".bonus" in state,
            GRANT+"w."+week+".line" in state,GRANT+"w."+week+".full" in state)
        return CollectorProgressionResult(original.copy(xp=xp,level=level,xpIntoLevel=into,
            xpToNext=(next-xp).coerceAtLeast(0),levelProgress=(into.toFloat()/(next-start).coerceAtLeast(1)).coerceIn(0f,1f),
            achievements=achievements,achievementsUnlocked=achievements.count { it.unlocked },titles=titles,
            activeTitle=active?.id,activeTitleLabel=active?.title,challenges=challenges,schemaVersion=2),writes)
    }
}
