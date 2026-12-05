package com.reianix.reianix_local.ui.collector

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource
import com.reianix.reianix_local.ui.localizedGenreLabel

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import com.reianix.reianix_local.ui.theme.reiAnixContentBackground

import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import com.reianix.reianix_local.data.collector.ReiAnixMonthlyActivity
import com.reianix.reianix_local.data.collector.ReiAnixCollectorAchievement
import com.reianix.reianix_local.data.collector.COLLECTOR_BINGO_IDS
import com.reianix.reianix_local.data.collector.CollectorProgression
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.reianix.reianix_local.ui.library.rememberReiAnixLibraryViewModel
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToTopLevel
import com.reianix.reianix_local.viewmodel.ReiAnixCollectorJourneyViewModel
import com.reianix.reianix_local.viewmodel.ReiAnixCollectorJourneyViewModelFactory
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private data class CollectorCatalogSignal(
    val id: Long,
    val year: Int?,
    val genres: List<String>,
    val watchedEpisodes: Int,
    val availableEpisodes: Int,
)

@Composable
fun ReiAnixCollectorJourneyRoute(
    navController: NavHostController,
    libraryViewModel: ReiAnixLibraryViewModel = rememberReiAnixLibraryViewModel(),
) {
    CollectorJourneyObserved(
        libraryViewModel = libraryViewModel,
        showBack = true,
        onBack = {
            if (!navController.popBackStack()) {
                navController.navigateToTopLevel(ReiAnixRoutes.HOME)
            }
        },
    )
}

/**
 * Embedded version uses the exact same ViewModel, SQLite-backed progress and
 * event-driven refresh as the standalone Collector destination.
 */
@Composable
fun ReiAnixCollectorJourneyTab(
    libraryViewModel: ReiAnixLibraryViewModel,
    page: String = "menu",
    onPageChange: ((String) -> Unit)? = null,
) {
    CollectorJourneyObserved(
        libraryViewModel = libraryViewModel,
        showBack = false,
        onBack = {},
        embeddedPage = page.takeIf { onPageChange != null },
        onEmbeddedPageChange = onPageChange,
    )
}

@Composable
private fun CollectorJourneyObserved(
    libraryViewModel: ReiAnixLibraryViewModel,
    showBack: Boolean,
    onBack: () -> Unit,
    embeddedPage: String? = null,
    onEmbeddedPageChange: ((String) -> Unit)? = null,
) {
    val context = LocalContext.current
    val viewModel: ReiAnixCollectorJourneyViewModel = viewModel(
        factory = ReiAnixCollectorJourneyViewModelFactory(context),
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Artwork, episode progress seconds and sort-order updates must not restart
    // the Collector's SQLite read or visibly replace its header every few seconds.
    // Only changes relevant to collection stats/unlocks trigger a refresh.
    LaunchedEffect(libraryViewModel, viewModel) {
        val catalogSignals = libraryViewModel.uiState.map { state ->
            state.animes.map { anime ->
                CollectorCatalogSignal(
                    id = anime.id,
                    year = anime.year,
                    genres = anime.genres.map { it.name },
                    watchedEpisodes = anime.contentEpisodes.count { it.isWatched },
                    availableEpisodes = anime.availableContentCount,
                )
            }
        }.distinctUntilChanged()
        val activitySignals = libraryViewModel.continueWatching.map { episodes ->
            episodes.map { item ->
                // Ignore per-second playback progress; only first activity and
                // which episode is active may matter for Collector achievements.
                item.episodeId to ((item.progressSeconds ?: 0.0) > 0.0)
            }
        }.distinctUntilChanged()
        combine(catalogSignals, activitySignals) { catalog, activity ->
            catalog to activity
        }.distinctUntilChanged().collect {
            viewModel.refresh()
        }
    }

    // Refresh only while this destination is composed, including midnight rollover.
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel,lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.refresh()
                kotlinx.coroutines.delay(60_000L)
            }
        }
    }

    ReiAnixCollectorJourneyScreen(
        state = state,
        onBack = onBack,
        showBack = showBack,
        onRefresh = viewModel::refresh,
        onSelectTitle = viewModel::selectActiveTitle,
        embeddedPage = embeddedPage,
        onEmbeddedPageChange = onEmbeddedPageChange,
    )
}

@Composable
internal fun ReiAnixCollectorJourneyScreen(
    state: com.reianix.reianix_local.viewmodel.ReiAnixCollectorJourneyUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectTitle: (String) -> Unit,
    showBack: Boolean = true,
    embeddedPage: String? = null,
    onEmbeddedPageChange: ((String) -> Unit)? = null,
) {
    var localPage by rememberSaveable { mutableStateOf("menu") }
    val page = embeddedPage ?: localPage
    fun openPage(value: String) {
        if (onEmbeddedPageChange != null) onEmbeddedPageChange(value) else localPage = value
    }
    fun back() { if (page == "menu") onBack() else openPage("menu") }
    BackHandler(enabled = page != "menu") { back() }
    val pageFade = Modifier.reiAnixScreenFade(page)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(reiAnixScreenBackground())
            .then(pageFade),
    ) {
        if (showBack || page != "menu") Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (showBack || embeddedPage != null) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                    else Modifier,
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showBack || page != "menu") {
                IconButton(onClick = { back() }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.ui_back),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (page) {
                        "daily" -> stringResource(R.string.collector_daily)
                        "weekly" -> stringResource(R.string.collector_weekly)
                        "rewards" -> stringResource(R.string.collector_rewards)
                        "stats" -> stringResource(R.string.finish_journey_stats)
                        "activity" -> stringResource(R.string.finish_journey_my_activity)
                        "titles" -> stringResource(R.string.more_journey_titles)
                        "achievements" -> stringResource(R.string.more_achievements)
                        else -> stringResource(R.string.collector_journey_title)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (state.isLoading && state.journey != null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }

        if (state.error != null) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                ),
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(stringResource(state.error), color = MaterialTheme.colorScheme.onErrorContainer)
                    if (state.journey != null) {
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = onRefresh, enabled = !state.isLoading && !state.isSaving) { Text(stringResource(R.string.ui_retry)) }
                    }
                }
            }
        }

        val journey = state.journey
        if (journey == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                if (state.isLoading) {
                    androidx.compose.material3.CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.more_library_read))
                } else {
                    Text(stringResource(R.string.more_journey_unavailable), fontWeight = FontWeight.SemiBold)
                    Text(
                        stringResource(R.string.more_journey_error),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRefresh) { Text(stringResource(R.string.ui_retry)) }
                }
            }
            return
        }

        key(page) {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (page) {
                    "daily" -> item { CollectorDailyPage(journey.challenges) }
                    "weekly" -> item { CollectorWeeklyPage(journey.challenges) }
                    "rewards" -> item { CollectorRewardsPage(journey.level) }
                    "stats" -> {
            item {
                MetricCard(
                    firstIcon = Icons.Outlined.Tv,
                    firstLabel = stringResource(R.string.finish_journey_completed),
                    firstValue = journey.animesCompleted.toString(),
                    secondIcon = Icons.Outlined.PlayCircleOutline,
                    secondLabel = stringResource(R.string.profile_completed_count),
                    secondValue = journey.episodesCompleted.toString(),
                )
            }
            item {
                MetricCard(
                    firstIcon = Icons.Outlined.CalendarToday,
                    firstLabel = stringResource(R.string.finish_journey_days),
                    firstValue = journey.activeDays.toString(),
                    secondIcon = Icons.Outlined.Category,
                    secondLabel = stringResource(R.string.finish_journey_genres),
                    secondValue = journey.genresExplored.toString(),
                )
            }
            item {
                MetricCard(
                    firstIcon = Icons.Outlined.History,
                    firstLabel = stringResource(R.string.finish_journey_decades),
                    firstValue = journey.decadesExplored.toString(),
                    secondIcon = Icons.Outlined.EmojiEvents,
                    secondLabel = stringResource(R.string.more_achievements),
                    secondValue = journey.achievementsUnlocked.toString() + "/" + journey.achievementsTotal,
                )
            }
            item {
                MetricCard(
                    firstIcon = Icons.Outlined.Schedule,
                    firstLabel = stringResource(R.string.finish_journey_hours),
                    firstValue = (journey.completedDurationSeconds / 3600L).toString() + " h",
                    secondIcon = Icons.Outlined.Movie,
                    secondLabel = stringResource(R.string.finish_journey_formats),
                    secondValue = journey.formatsExplored.toString(),
                )
            }
                    }
                    "activity" -> {
                        item {
                            ActivityChart(journey.monthlyActivity)
                        }
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Outlined.CalendarToday, null, tint = MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.finish_journey_my_activity),
                                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        items(journey.monthlyActivity.asReversed(), key = { it.month }) { month ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(localizedMonth(month.month, "MMMM yyyy"),
                                    modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text(month.activeDays.toString(), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    "titles" -> {
                        item {
                            Text(stringResource(R.string.more_journey_title_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(journey.titles, key = { it.id }) { title ->
                            val active = title.id == journey.activeTitle
                            val tint = if (title.unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
                                        else reiAnixContentBackground(MaterialTheme.colorScheme.surface),
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                            ) {
                                Row(Modifier.fillMaxWidth()
                                    .then(if (title.unlocked && !active && !state.isSaving)
                                        Modifier.clickable { onSelectTitle(title.id) } else Modifier)
                                    .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = .06f)),
                                        contentAlignment = Alignment.Center) {
                                        Icon(journeyTitleIcon(title.id), null, tint = tint, modifier = Modifier.size(26.dp))
                                    }
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(localizedJourneyTitle(title.id, title.title),
                                            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                        Text(localizedJourneyCondition(title.id, title.title, title.condition),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (active) Text(stringResource(R.string.finish_journey_active_title),
                                            style = MaterialTheme.typography.labelSmall, color = tint)
                                    }
                                    Icon(
                                        if (!title.unlocked) Icons.Outlined.Lock else if (active) Icons.Outlined.CheckCircle
                                        else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = stringResource(if (!title.unlocked) R.string.more_locked
                                            else if (active) R.string.finish_journey_active_title else R.string.finish_journey_select_title),
                                        tint = tint,
                                    )
                                }
                            }
                        }
                    }
                    "achievements" -> {
                        item {
                            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = reiAnixContentBackground(MaterialTheme.colorScheme.surface),
                                    contentColor = MaterialTheme.colorScheme.onSurface)) {
                                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Icon(Icons.Outlined.EmojiEvents, null, tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(44.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(stringResource(R.string.finish_journey_unlock_count,
                                            journey.achievementsUnlocked.toString(), journey.achievementsTotal.toString()),
                                            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                        LinearProgressIndicator(
                                            progress = { (journey.achievementsUnlocked.toFloat() / journey.achievementsTotal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(4.dp)),
                                            drawStopIndicator = {},
                                        )
                                    }
                                }
                            }
                        }
                        val grouped = journey.achievements.groupBy { it.category }
                        val categories = (listOf("Coleção", "Consumo", "Exploração", "Atividade") + grouped.keys).distinct()
                        categories.forEach { category ->
                            val entries = grouped[category].orEmpty()
                            if (entries.isNotEmpty()) {
                                item(key = "category:" + category) {
                                    Text(localizedJourneyCategory(category), color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
                                }
                                items(entries.sortedWith(compareBy<ReiAnixCollectorAchievement> { achievementFamily(it.id) }
                                    .thenBy { it.target }.thenBy { it.id }), key = { it.id }) { achievement ->
                                    AchievementCard(achievement, if (achievement.id == "extra_bingo")
                                        journey.achievements.filter { it.id in COLLECTOR_BINGO_IDS } else emptyList())
                                }
                            }
                        }
                    }
                    else -> {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = collectorDashboardSurface(),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Box(
                                Modifier.size(68.dp).clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = .18f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(38.dp))
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(R.string.finish_journey_level, journey.level.toString()),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold)
                                Text(stringResource(R.string.finish_journey_xp, journey.xp.toString()),
                                    style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp, lineHeight = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                // A level-one descriptor is not the user's equipped title.
                                if (journey.level == 1) {
                                    Text(stringResource(R.string.journey_title_beginner),
                                        style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp, lineHeight = 20.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            LinearProgressIndicator(
                                progress = { journey.levelProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = collectorDashboardDivider(strength = .16f),
                                drawStopIndicator = {},
                                gapSize = 0.dp,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(journey.xpIntoLevel.toString() + " / " + (journey.xpIntoLevel + journey.xpToNext) + " XP",
                                    style = MaterialTheme.typography.labelMedium, fontSize = 13.sp, lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(stringResource(R.string.more_next_level), modifier = Modifier.weight(1f),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                    style = MaterialTheme.typography.labelMedium, fontSize = 13.sp, lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(color = collectorDashboardDivider())
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(Icons.Outlined.MilitaryTech, null, modifier = Modifier.size(22.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(stringResource(R.string.finish_journey_active_title),
                                    style = MaterialTheme.typography.titleMedium, fontSize = 17.sp, lineHeight = 23.sp,
                                    fontWeight = FontWeight.SemiBold)
                                Text(journey.activeTitleLabel?.let { localizedJourneyTitle(journey.activeTitle ?: "", it) }
                                    ?: stringResource(R.string.finish_journey_no_title),
                                    style = MaterialTheme.typography.bodyMedium, fontSize = 14.sp, lineHeight = 20.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JourneySummaryCard(Icons.Outlined.EmojiEvents, journey.achievementsUnlocked.toString() + "/" + journey.achievementsTotal,
                        stringResource(R.string.more_achievements), Color(0xFFFFC768), Modifier.weight(1f)) { openPage("achievements") }
                    JourneySummaryCard(Icons.Outlined.CalendarToday, journey.activeDays.toString(),
                        stringResource(R.string.finish_journey_days), MaterialTheme.colorScheme.primary, Modifier.weight(1f)) { openPage("activity") }
                }
            }
            item {
                Text(stringResource(R.string.collector_dashboard_journey), style = MaterialTheme.typography.titleSmall,
                    fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp, bottom = 6.dp))
                JourneyCategory(Icons.Outlined.CalendarToday, stringResource(R.string.collector_daily), stringResource(R.string.collector_daily_hint)) { openPage("daily") }
                HorizontalDivider(color = collectorDashboardDivider())
                JourneyCategory(Icons.Outlined.GridOn, stringResource(R.string.collector_weekly), stringResource(R.string.collector_weekly_hint)) { openPage("weekly") }
                HorizontalDivider(color = collectorDashboardDivider())
                JourneyCategory(Icons.Outlined.CardGiftcard, stringResource(R.string.collector_rewards), stringResource(R.string.collector_rewards_hint)) { openPage("rewards") }
                HorizontalDivider(color = collectorDashboardDivider())
                JourneyCategory(Icons.Outlined.BarChart, stringResource(R.string.finish_journey_stats), stringResource(R.string.finish_journey_evolution)) { openPage("stats") }
                HorizontalDivider(color = collectorDashboardDivider())
                JourneyCategory(Icons.Outlined.ShowChart, stringResource(R.string.finish_journey_my_activity), stringResource(R.string.more_journey_activity)) { openPage("activity") }
                HorizontalDivider(color = collectorDashboardDivider())
                JourneyCategory(Icons.Outlined.MilitaryTech, stringResource(R.string.more_journey_titles), stringResource(R.string.finish_journey_equip)) { openPage("titles") }
                HorizontalDivider(color = collectorDashboardDivider())
                JourneyCategory(Icons.Outlined.EmojiEvents, stringResource(R.string.more_achievements),
                    stringResource(R.string.finish_journey_unlock_count, journey.achievementsUnlocked.toString(), journey.achievementsTotal.toString())) { openPage("achievements") }
            }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun MetricCard(
    firstIcon: ImageVector,
    firstLabel: String,
    firstValue: String,
    secondIcon: ImageVector,
    secondLabel: String,
    secondValue: String,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricTile(firstIcon, firstLabel, firstValue, Modifier.weight(1f))
        MetricTile(secondIcon, secondLabel, secondValue, Modifier.weight(1f))
    }
}

@Composable
private fun MetricTile(icon: ImageVector, label: String, value: String, modifier: Modifier) {
    Card(modifier, shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = reiAnixContentBackground(MaterialTheme.colorScheme.surface),
            contentColor = MaterialTheme.colorScheme.onSurface)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun localizedMonth(value: String, pattern: String): String {
    val locale = LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    return rememberMonthLabel(value, pattern, locale)
}

private fun rememberMonthLabel(value: String, pattern: String, locale: java.util.Locale): String =
    runCatching {
        val date = java.text.SimpleDateFormat("MM/yyyy", java.util.Locale.ROOT).parse(value)
        if (date == null) value else java.text.SimpleDateFormat(pattern, locale).format(date)
    }.getOrDefault(value)

@Composable
private fun ActivityChart(months: List<ReiAnixMonthlyActivity>) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = reiAnixContentBackground(MaterialTheme.colorScheme.surface),
            contentColor = MaterialTheme.colorScheme.onSurface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.more_journey_activity), style = MaterialTheme.typography.titleSmall)
            Text(months.sumOf { it.activeDays }.toString(), style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.finish_journey_days), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.more_journey_activity_desc), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f)
            val barColor = MaterialTheme.colorScheme.primary
            Box(Modifier.fillMaxWidth().height(112.dp)) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                    repeat(5) { Spacer(Modifier.fillMaxWidth().height(1.dp).background(gridColor)) }
                }
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom) {
                    months.forEach { month ->
                        val fraction = (month.activeDays / 31f).coerceIn(0f, 1f)
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth(.62f)
                                .then(if (fraction > 0f) Modifier.fillMaxHeight(fraction) else Modifier.height(2.dp))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(barColor))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                months.forEach { month ->
                    Text(localizedMonth(month.month, "MMM"), modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private fun journeyTitleIcon(id: String): ImageVector = when {
    id.startsWith("extra_episodes_") || id.startsWith("extra_animes_") -> Icons.Outlined.WorkspacePremium
    id.startsWith("extra_specialization_") -> Icons.Outlined.Explore
    id.startsWith("extra_") -> achievementIcon(id)
    else -> when (id) {
    "collector_beginner" -> Icons.Outlined.Shield
    "collector" -> Icons.Outlined.MilitaryTech
    "temporal_explorer" -> Icons.Outlined.History
    "genre_explorer" -> Icons.Outlined.Explore
    "marathon_local" -> Icons.Outlined.LocalFireDepartment
    "veteran" -> Icons.Outlined.EmojiEvents
    "master" -> Icons.Outlined.WorkspacePremium
    else -> Icons.Outlined.Explore
    }
}

private fun achievementFamily(rawId: String): Int {
    val id = rawId.removePrefix("extra_")
    return when {
    id.startsWith("library_") -> 0
    id.startsWith("anime_") -> 1
    id == "first_episode" || id.startsWith("episodes_") -> 2
    id.startsWith("content_") -> 3
    id.startsWith("active_") -> 4
    else -> 5
    }
}

private fun achievementIcon(rawId: String): ImageVector {
    val id = rawId.removePrefix("extra_")
    return when {
    id.startsWith("library_") -> Icons.Outlined.CollectionsBookmark
    id.startsWith("anime_") -> Icons.Outlined.Tv
    id == "first_episode" || id.startsWith("episodes_") -> Icons.Outlined.PlayCircleOutline
    id.startsWith("content_") -> Icons.Outlined.Schedule
    id.startsWith("active_") -> Icons.Outlined.CalendarToday
    id.startsWith("marathon_") -> Icons.Outlined.LocalFireDepartment
    id.startsWith("decade") -> Icons.Outlined.History
    id.startsWith("films_") || id.startsWith("ova_") || id.startsWith("ona_") || id.startsWith("specials_") -> Icons.Outlined.Movie
    id.startsWith("roulette_") -> Icons.Outlined.Shuffle
    id.startsWith("notes_") -> Icons.Outlined.Edit
    id.startsWith("ratings_") -> Icons.Outlined.Star
    id.startsWith("tags_") -> Icons.Outlined.LocalOffer
    id.startsWith("scenes_") -> Icons.Outlined.Movie
    id.startsWith("folders_") -> Icons.Outlined.Folder
    id.startsWith("streak_") -> Icons.Outlined.CalendarToday
    id.startsWith("franchises_") -> Icons.Outlined.AccountTree
    id == "hidden_gems" -> Icons.Outlined.Diamond
    id.startsWith("rewatches_") -> Icons.Outlined.Replay
    id == "bingo" -> Icons.Outlined.GridOn
    else -> Icons.Outlined.Explore
    }
}

@Composable
private fun AchievementCard(achievement: ReiAnixCollectorAchievement, bingo: List<ReiAnixCollectorAchievement> = emptyList()) {
    val fraction = (achievement.progress.toDouble() / achievement.target.coerceAtLeast(1L)).toFloat().coerceIn(0f, 1f)
    val tint = if (achievement.unlocked || fraction > 0f) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurfaceVariant
    val progressLabel = if (achievement.id.removePrefix("extra_").startsWith("content_")) {
        val format = java.text.NumberFormat.getNumberInstance(LocalConfiguration.current.locales[0]).apply {
            maximumFractionDigits = 1
        }
        format.format(achievement.value / 3600.0) + "/" + format.format(achievement.target / 3600.0) + " h"
    } else achievement.value.toString() + "/" + achievement.target
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = reiAnixContentBackground(MaterialTheme.colorScheme.surface),
            contentColor = MaterialTheme.colorScheme.onSurface)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(if (achievement.unlocked) Icons.Outlined.CheckCircle else achievementIcon(achievement.id),
                    null, tint = tint, modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(localizedAchievementTitle(achievement.id, achievement.title),
                        fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleSmall)
                    Text(localizedAchievementDescription(achievement.id, achievement.title, achievement.description),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(progressLabel, style = MaterialTheme.typography.labelMedium)
            }
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().height(5.dp)
                .clip(RoundedCornerShape(4.dp)), drawStopIndicator = {})
            if (bingo.isNotEmpty()) {
                COLLECTOR_BINGO_IDS.chunked(3).forEach { ids ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ids.forEach { id ->
                            val goal = bingo.firstOrNull { it.id == id }
                            val unlocked = goal?.unlocked == true
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                                .background(if (unlocked) MaterialTheme.colorScheme.primary.copy(alpha = .14f)
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = .06f)).padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(if (unlocked) Icons.Outlined.CheckCircle else achievementIcon(id), null,
                                    tint = if (unlocked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp))
                                if (goal != null) Text(localizedAchievementTitle(goal.id, goal.title),
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Text(stringResource(if (achievement.unlocked) R.string.journey_unlocked else R.string.journey_in_progress),
                    style = MaterialTheme.typography.labelSmall, color = tint)
                CollectorXpLabel(CollectorProgression.points(achievement))
            }
        }
    }
}

/** Use the mockup's raised neutral surfaces in dark mode without changing
 * global palette, wallpaper behavior, or light-theme contrast. */
@Composable
private fun collectorDashboardSurface(): Color {
    val scheme = MaterialTheme.colorScheme
    return reiAnixContentBackground(if (rememberCollectorRewards().theme.isNotEmpty()) scheme.surfaceContainer
        else if (scheme.background.luminance() < .15f) Color(0xFF121212) else scheme.surfaceContainer)
}

@Composable
private fun collectorDashboardDivider(strength: Float = .12f): Color =
    MaterialTheme.colorScheme.onSurface.copy(alpha = strength)

@Composable
private fun JourneyCategory(icon: ImageVector, title: String, description: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 100.dp).clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(8.dp))
                .background(collectorDashboardSurface()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium,
                fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodyMedium,
                fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null,
            modifier = Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun JourneySummaryCard(icon: ImageVector, value: String, label: String, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Card(
        modifier.heightIn(min = 116.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = collectorDashboardSurface(),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(24.dp))
            Text(value, style = MaterialTheme.typography.headlineSmall,
                fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.bodyMedium,
                fontSize = 14.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// Localize presentation only; achievement IDs, criteria and saved titles are unchanged.
@Composable
private fun localizedAchievementTitle(id: String, original: String): String = when (id) {
    "first_episode" -> stringResource(R.string.journey_achievement_first_episode)
    "anime_1" -> stringResource(R.string.journey_achievement_anime_1)
    "library_10" -> stringResource(R.string.journey_achievement_library_10)
    "library_50" -> stringResource(R.string.journey_achievement_library_50)
    "genres_5" -> stringResource(R.string.journey_achievement_genres_5)
    "decades_3" -> stringResource(R.string.journey_achievement_decades_3)
    "formats_2" -> stringResource(R.string.journey_achievement_formats_2)
    "active_7" -> stringResource(R.string.journey_achievement_active_7)
    "active_30" -> stringResource(R.string.journey_achievement_active_30)
    "active_14" -> stringResource(R.string.journey_achievement_active_14)
    "marathon_10" -> stringResource(R.string.journey_achievement_marathon_10)
    else -> when {
        id.startsWith("extra_") -> localizedCollectorExpansion(id, original, title = false, description = false)
        id.startsWith("episodes_") -> stringResource(R.string.journey_number_episodes, id.removePrefix("episodes_"))
        id.startsWith("anime_") -> stringResource(R.string.journey_number_animes, id.removePrefix("anime_"))
        id.startsWith("content_") -> stringResource(R.string.journey_number_hours, id.removePrefix("content_").removeSuffix("h"))
        id.startsWith("decade_") -> stringResource(R.string.journey_decade, id.removePrefix("decade_"))
        id.startsWith("genre_") -> stringResource(R.string.journey_genre_explorer, localizedGenreLabel(original.removePrefix("Explorador de ")))
        else -> original
    }
}

@Composable
private fun localizedAchievementDescription(id: String, originalTitle: String, original: String): String = when (id) {
    "first_episode" -> stringResource(R.string.journey_achievement_first_episode_desc)
    "anime_1" -> stringResource(R.string.journey_achievement_anime_1_desc)
    "library_10" -> stringResource(R.string.journey_achievement_library_10_desc)
    "library_50" -> stringResource(R.string.journey_achievement_library_50_desc)
    "genres_5" -> stringResource(R.string.journey_achievement_genres_5_desc)
    "decades_3" -> stringResource(R.string.journey_achievement_decades_3_desc)
    "formats_2" -> stringResource(R.string.journey_achievement_formats_2_desc)
    "active_7" -> stringResource(R.string.journey_achievement_active_7_desc)
    "active_30" -> stringResource(R.string.journey_achievement_active_30_desc)
    "active_14" -> stringResource(R.string.journey_achievement_active_14_desc)
    "marathon_10" -> stringResource(R.string.journey_achievement_marathon_10_desc)
    else -> when {
        id.startsWith("extra_") -> localizedCollectorExpansion(id, original, title = false, description = true)
        id.startsWith("episodes_") -> stringResource(R.string.journey_number_episodes_desc, id.removePrefix("episodes_"))
        id.startsWith("anime_") -> stringResource(R.string.journey_number_animes_desc, id.removePrefix("anime_"))
        id.startsWith("content_") -> stringResource(R.string.journey_number_hours_desc, id.removePrefix("content_").removeSuffix("h"))
        id.startsWith("decade_") -> stringResource(R.string.journey_decade_desc, id.removePrefix("decade_"))
        id.startsWith("genre_") -> stringResource(R.string.journey_genre_explorer_desc, localizedGenreLabel(originalTitle.removePrefix("Explorador de ")))
        else -> original
    }
}

@Composable
private fun localizedJourneyTitle(id: String, original: String): String = when (id) {
    "collector_beginner" -> stringResource(R.string.journey_title_beginner)
    "collector" -> stringResource(R.string.journey_achievement_library_10)
    "temporal_explorer" -> stringResource(R.string.journey_achievement_decades_3)
    "genre_explorer" -> stringResource(R.string.journey_achievement_genres_5)
    "marathon_local" -> stringResource(R.string.journey_title_marathon)
    "veteran" -> stringResource(R.string.journey_title_veteran)
    "master" -> stringResource(R.string.journey_title_master)
    else -> if (id.startsWith("extra_")) localizedCollectorExpansion(id, original, title = true, description = false)
        else if (id.startsWith("genre_")) stringResource(R.string.journey_genre_explorer, localizedGenreLabel(original.removePrefix("Explorador de "))) else original
}

@Composable
private fun localizedJourneyCondition(id: String, title: String, original: String): String = when (id) {
    "collector_beginner" -> stringResource(R.string.journey_episode_done, "1")
    "collector" -> stringResource(R.string.journey_episode_done, "10")
    "temporal_explorer" -> stringResource(R.string.journey_decades_done)
    "genre_explorer" -> stringResource(R.string.journey_genres_done)
    "marathon_local" -> stringResource(R.string.journey_achievement_marathon_10_desc)
    "veteran" -> stringResource(R.string.journey_episode_done, "100")
    "master" -> stringResource(R.string.journey_episode_done, "300")
    else -> if (id.startsWith("extra_")) localizedCollectorExpansion(id, original, title = true, description = true)
        else if (id.startsWith("genre_")) stringResource(R.string.journey_genre_explorer_desc, localizedGenreLabel(title.removePrefix("Explorador de "))) else original
}

@Composable
private fun localizedJourneyCategory(category: String): String = when (category) {
    "Consumo" -> stringResource(R.string.journey_category_0)
    "Coleção" -> stringResource(R.string.journey_category_1)
    "Exploração" -> stringResource(R.string.journey_category_2)
    "Atividade" -> stringResource(R.string.journey_category_3)
    else -> category
}
