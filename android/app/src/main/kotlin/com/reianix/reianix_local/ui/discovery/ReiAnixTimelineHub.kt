package com.reianix.reianix_local.ui.discovery

import androidx.compose.ui.platform.LocalContext

import com.reianix.reianix_local.R

import androidx.compose.ui.res.stringResource

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.reianix.reianix_local.data.library.ReiAnixLibraryDiscovery
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.collections.ReiAnixRouletteTab
import com.reianix.reianix_local.ui.collector.ReiAnixCollectorJourneyTab
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.player.rememberEpisodeLauncher
import com.reianix.reianix_local.ui.theme.LocalReiAnixResponsiveMetrics
import com.reianix.reianix_local.ui.theme.ReiAnixResponsiveRoot
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import kotlinx.coroutines.CancellationException

/**
 * Full-screen Timeline hub with three independent tabs. The anime timeline
 * query runs only on demand, the roulette uses the canonical in-memory catalog,
 * and the Collector uses its existing ViewModel and local achievement data.
 */
@Composable
fun ReiAnixTimelineHubRoute(
    navController: NavHostController,
    viewModel: ReiAnixLibraryViewModel,
    initialSection: String,
) {
    val context = LocalContext.current
    val playEpisode = rememberEpisodeLauncher(viewModel)
    val allowedSections = listOf("animes", "roleta", "colecionador")
    var selectedTab by rememberSaveable(initialSection) {
        mutableStateOf(initialSection.takeIf(allowedSections::contains) ?: "animes")
    }

    var collectorPage by rememberSaveable { mutableStateOf("menu") }

    var groups by remember(viewModel) {
        mutableStateOf<List<ReiAnixLibraryDiscovery.TimelineGroup>?>(null)
    }
    var loading by remember(viewModel) { mutableStateOf(true) }
    var error by remember(viewModel) { mutableStateOf<String?>(null) }
    var retryToken by remember(viewModel) { mutableIntStateOf(0) }
    var loadedToken by remember(viewModel) { mutableIntStateOf(-1) }

    LaunchedEffect(viewModel, selectedTab, retryToken) {
        if (selectedTab != "animes" || loadedToken == retryToken) return@LaunchedEffect
        loading = true
        error = null
        try {
            groups = viewModel.queryNativeTimelineGroups()
            loadedToken = retryToken
        } catch (cancelled: CancellationException) {
            // Switching tabs cancels this read. Do not mark a partial result as loaded.
            throw cancelled
        } catch (failure: Exception) {
            groups = null
            error = failure.message?.takeIf(String::isNotBlank)
                ?: context.getString(R.string.finish_timeline_error)
            loadedToken = retryToken
        } finally {
            loading = false
        }
    }

    ReiAnixResponsiveRoot {
        Column(
            modifier = Modifier.fillMaxSize().background(reiAnixScreenBackground()),
        ) {
            val collectorSubpage = selectedTab == "colecionador" && collectorPage != "menu"
            if (!collectorSubpage) {
            ReiAnixTopBar(
                title = stringResource(R.string.more_timeline),
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                onNavigationClick = { navController.popBackStack() },
            )
            // Three equal-width tabs, matching the approved collector mockup.
            // Intrinsic row height lets long translations wrap without clipping
            // while keeping all three touch targets the same height.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .height(IntrinsicSize.Min)
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "animes" to stringResource(R.string.profile_anime),
                    "roleta" to stringResource(R.string.finish_timeline_roulette),
                    "colecionador" to stringResource(R.string.finish_timeline_collector),
                ).forEach { (section, label) ->
                    val selected = selectedTab == section
                    val shape = RoundedCornerShape(8.dp)
                    Box(
                        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                            .clip(shape)
                            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .then(if (selected) Modifier else Modifier.border(
                                1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = .16f), shape,
                            ))
                            .selectable(selected = selected, role = Role.Tab, onClick = { selectedTab = section })
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleMedium,
                            fontSize = 16.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f).reiAnixScreenFade(selectedTab)) {
                when (selectedTab) {
                    "animes" -> {
                        val homeState by viewModel.homeState.collectAsStateWithLifecycle()
                        val artworkByAnimeId = remember(homeState.animes) {
                            homeState.animes.associate { it.id to it.artwork }
                        }
                        when {
                            loading -> CircularProgressIndicator(
                                modifier = Modifier.align(Alignment.Center),
                            )
                            error != null -> Column(
                                modifier = Modifier.align(Alignment.Center).padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                                Button(onClick = { retryToken++ }) { Text(stringResource(R.string.ui_retry)) }
                            }
                            groups.orEmpty().isEmpty() -> Text(
                                text = stringResource(R.string.more_timeline_empty),
                                modifier = Modifier.align(Alignment.Center).padding(20.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            else -> {
                                ReiAnixTimelineList(
                                    groups = groups.orEmpty(),
                                    artworkByAnimeId = artworkByAnimeId,
                                    modifier = Modifier.fillMaxSize().padding(
                                        horizontal = LocalReiAnixResponsiveMetrics.current.horizontalPadding,
                                    ),
                                    onOpenAnime = { animeId ->
                                        navController.navigateToDetails(
                                            animeId = animeId.toString(),
                                            origin = ReiAnixRoutes.HOME,
                                        )
                                    },
                                )
                            }
                        }
                    }
                    "roleta" -> {
                        val catalog by viewModel.uiState.collectAsStateWithLifecycle()
                        ReiAnixRouletteTab(
                            viewModel = viewModel,
                            animes = catalog.animes,
                            onOpenAnime = { animeId ->
                                navController.navigateToDetails(
                                    animeId = animeId.toString(),
                                    origin = ReiAnixRoutes.HOME,
                                )
                            },
                            onWatch = playEpisode,
                        )
                    }
                    "colecionador" -> ReiAnixCollectorJourneyTab(
                        libraryViewModel = viewModel,
                        page = collectorPage,
                        onPageChange = { collectorPage = it },
                    )
                }
            }
        }
    }
}
