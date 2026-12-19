package com.reianix.reianix_local.ui.profile

import androidx.compose.ui.res.stringResource

import com.reianix.reianix_local.data.artwork.ReiAnixAdultArtworkPolicy

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import coil3.compose.AsyncImage
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ReiAnixAppDependencies
import com.reianix.reianix_local.ui.collector.rememberCollectorRewards
import com.reianix.reianix_local.ui.collector.CollectorBannerArt
import com.reianix.reianix_local.ui.collector.rememberCollectorRewardLevel
import com.reianix.reianix_local.data.collector.CollectorRewardItem
import com.reianix.reianix_local.data.collector.ReiAnixCollectorRewardStore
import com.reianix.reianix_local.data.profile.DEFAULT_PROFILE_AVATAR_ID
import com.reianix.reianix_local.data.profile.ReiAnixProfile
import com.reianix.reianix_local.data.profile.ReiAnixProfileStore
import com.reianix.reianix_local.data.profile.ReiAnixWallpaperStore
import com.reianix.reianix_local.ui.theme.ReiAnixWallpaperLayer
import com.reianix.reianix_local.ui.theme.WallpaperImageLoad
import com.reianix.reianix_local.ui.theme.rememberWallpaperImage
import com.reianix.reianix_local.data.sqlite.ReiAnixAnimeRecord
import com.reianix.reianix_local.data.sqlite.ReiAnixCollectorEpisodeRow
import com.reianix.reianix_local.data.sqlite.ReiAnixEpisodeRecord
import com.reianix.reianix_local.player.PlayerLocalMetadataStore
import com.reianix.reianix_local.ui.ReiAnixTopBar
import com.reianix.reianix_local.ui.collections.ReiAnixWatchStatusCollections
import com.reianix.reianix_local.ui.navigation.ReiAnixRoutes
import com.reianix.reianix_local.ui.navigation.navigateToDetails
import com.reianix.reianix_local.ui.player.rememberEpisodeLauncher
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.viewmodel.ReiAnixLibraryViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.File
import java.text.DateFormat
import java.util.Date

private data class AvatarPreset(val id: String, @androidx.annotation.StringRes val label: Int, @DrawableRes val image: Int)

private val presets = listOf(
    AvatarPreset("moon", R.string.profile_avatar_happy, R.drawable.profile_avatar_raposa_curiosa),
    AvatarPreset("bolt", R.string.profile_avatar_affectionate, R.drawable.profile_avatar_abraco_raposa),
    AvatarPreset(DEFAULT_PROFILE_AVATAR_ID, R.string.profile_avatar_stylish, R.drawable.profile_avatar_dragao_estiloso),
    AvatarPreset("game", R.string.profile_avatar_playful, R.drawable.profile_avatar_festa_raposa),
    AvatarPreset("celular_dragao", R.string.profile_avatar_celular_dragao, R.drawable.profile_avatar_celular_dragao),
    AvatarPreset("cinema_3d", R.string.profile_avatar_cinema_3d, R.drawable.profile_avatar_cinema_3d),
    AvatarPreset("filmando", R.string.profile_avatar_filmando, R.drawable.profile_avatar_filmando),
    AvatarPreset("dormindo_tablet", R.string.profile_avatar_dormindo_tablet, R.drawable.profile_avatar_dormindo_tablet),
    AvatarPreset("refrigerante_dragao", R.string.profile_avatar_refrigerante_dragao, R.drawable.profile_avatar_refrigerante_dragao),
    AvatarPreset("botao_play", R.string.profile_avatar_botao_play, R.drawable.profile_avatar_botao_play),
    AvatarPreset("tablet_raposa", R.string.profile_avatar_tablet_raposa, R.drawable.profile_avatar_tablet_raposa),
    AvatarPreset("video_raposa", R.string.profile_avatar_video_raposa, R.drawable.profile_avatar_video_raposa),
    AvatarPreset("pipoca_raposa", R.string.profile_avatar_pipoca_raposa, R.drawable.profile_avatar_pipoca_raposa),
    AvatarPreset("festa_bastao", R.string.profile_avatar_festa_bastao, R.drawable.profile_avatar_festa_bastao),
    AvatarPreset("play_celular", R.string.profile_avatar_play_celular, R.drawable.profile_avatar_play_celular),
    AvatarPreset("pipoca_gamer", R.string.profile_avatar_pipoca_gamer, R.drawable.profile_avatar_pipoca_gamer),
    AvatarPreset("live_dragao", R.string.profile_avatar_live_dragao, R.drawable.profile_avatar_live_dragao),
    AvatarPreset("soneca_dragao", R.string.profile_avatar_soneca_dragao, R.drawable.profile_avatar_soneca_dragao),
    AvatarPreset("conversa_dragao", R.string.profile_avatar_conversa_dragao, R.drawable.profile_avatar_conversa_dragao),
    AvatarPreset("tablet_e_raposa", R.string.profile_avatar_tablet_e_raposa, R.drawable.profile_avatar_tablet_e_raposa),
    AvatarPreset("play_raposa", R.string.profile_avatar_play_raposa, R.drawable.profile_avatar_play_raposa),
    AvatarPreset("cinema_raposa", R.string.profile_avatar_cinema_raposa, R.drawable.profile_avatar_cinema_raposa),
    AvatarPreset("podcast_raposa", R.string.profile_avatar_podcast_raposa, R.drawable.profile_avatar_podcast_raposa),
    AvatarPreset("oculos_festa", R.string.profile_avatar_oculos_festa, R.drawable.profile_avatar_oculos_festa),
)
private val defaultAvatarPreset = presets.first { it.id == "game" }

private fun avatarPresetFor(id: String): AvatarPreset =
    presets.firstOrNull { it.id == id } ?: defaultAvatarPreset

/** Shared renderer for actual profiles and reward previews. Preview mode never equips an item. */
@Composable
internal fun ProfileAvatar(profile: ReiAnixProfile, store: ReiAnixProfileStore, size: Dp, modifier: Modifier = Modifier, showRewards: Boolean = true) {
    val display = if(showRewards) {
        val reward = rememberCollectorRewards()
        profile.copy(
            avatar = reward.avatar.ifEmpty { profile.avatar.takeIf { CollectorRewardItem.find("avatar",it)==null } ?: "game" },
            photo = if(reward.avatar.isNotEmpty()) null else profile.photo,
            frame = reward.frame.ifEmpty { profile.frame.takeIf { CollectorRewardItem.find("frame",it)==null } ?: "none" }
        )
    } else profile
    val preset = avatarPresetFor(display.avatar)
    val photo = store.image(display.photo)
    var photoFailed by remember(photo) { mutableStateOf(false) }
    val animated = isAnimatedProfileFrame(display.frame)
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        // The Royal crown is a top accessory, not a circular ring. Its illustration
        // is cropped and anchored to the upper edge of the portrait.
        // Keep an actual round photo (not an oval) and don't move other frame styles.
        val topAccessory = topAccessoryGeometry(display.frame)
        val portraitModifier = when {
            topAccessory != null -> Modifier
                .size(size * topAccessory.portraitDiameter)
                .offset(y = size * topAccessory.portraitOffsetY)
            display.frame == "neon" ->
                Modifier.fillMaxSize().padding(size * 0.11f)
            else -> Modifier.fillMaxSize().padding(if (animated) size * 0.11f else 0.dp)
        }
        Box(
            portraitModifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            AsyncImage(
                model = if (photo != null && !photoFailed) photo else preset.image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { if (photo != null) photoFailed = true },
            )
        }
        if (animated) {
            AnimatedProfileFrame(
                frame = display.frame,
                modifier = Modifier.fillMaxSize().testTag("profile-frame-animation-" + display.frame),
            )
        }
    }
}

/** Camera badge is centered on the circular avatar's lower-right edge.
 * A single accessible click target covers both the photo and the badge. */
@Composable
internal fun EditableProfileAvatar(
    profile: ReiAnixProfile,
    store: ReiAnixProfileStore,
    size: Dp = 112.dp,
    enabled: Boolean = true,
    onSelectPhoto: () -> Unit,
) {
    val photoDescription = stringResource(R.string.profile_photo_change)
    Box(
        modifier = Modifier.size(size)
            .clickable(enabled = enabled, role = Role.Button, onClick = onSelectPhoto)
            .semantics { contentDescription = photoDescription },
        contentAlignment = Alignment.Center,
    ) {
        ProfileAvatar(profile, store, size)
        val badgeSize = 24.dp
        // At 45 degrees, the circular boundary is r/sqrt(2) from the center.
        val inset = size * 0.1464466f - badgeSize / 2
        Box(
            modifier = Modifier.align(Alignment.BottomEnd)
                .offset(x = -inset, y = -inset)
                .size(badgeSize)
                .background(Color(0xFF2675EF), CircleShape)
                .border(1.5.dp, Color.Black, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoCamera,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

/** The avatar is centered exactly on the lower edge of the optional banner. */
@Composable
private fun ProfileBannerHeader(
    profile: ReiAnixProfile,
    store: ReiAnixProfileStore,
    showCamera: Boolean = false,
    enabled: Boolean = true,
    onEditPhoto: () -> Unit,
    retainedImage: WallpaperImageLoad? = null,
) {
    val context = LocalContext.current
    val bannerStore = remember(context) { ReiAnixWallpaperStore.banner(context) }
    val banner by bannerStore.state.collectAsStateWithLifecycle()
    val imageLoad = retainedImage ?: rememberWallpaperImage(bannerStore, banner)
    val image = imageLoad.image
    val exclusiveBanner=rememberCollectorRewards().banner
    if (exclusiveBanner.isEmpty() && image == null && !imageLoad.loading) {
        if (showCamera) {
            EditableProfileAvatar(profile, store, enabled = enabled, onSelectPhoto = onEditPhoto)
        } else {
            ProfileAvatar(profile, store, 112.dp)
        }
    } else {
        Box(Modifier.fillMaxWidth().padding(bottom = 58.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(3f).clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF202530))) {
                if(exclusiveBanner.isNotEmpty()) CollectorBannerArt(exclusiveBanner,Modifier.matchParentSize(),animate=true)
                else image?.let { ReiAnixWallpaperLayer(it, banner, Modifier.matchParentSize(), editing = true) }
            }
            Box(Modifier.align(Alignment.BottomCenter).offset(y = 58.dp).size(116.dp)
                .background(Color(0xFF101010), CircleShape)
                .then(if (showCamera) Modifier else Modifier.clip(CircleShape).clickable(onClick = onEditPhoto)),
                contentAlignment = Alignment.Center) {
                if (showCamera) {
                    EditableProfileAvatar(profile, store, size = 108.dp,
                        enabled = enabled, onSelectPhoto = onEditPhoto)
                } else {
                    ProfileAvatar(profile, store, 108.dp)
                }
            }
        }
    }
}

@Composable
fun ReiAnixProfileHeaderAction(onClick: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { ReiAnixProfileStore.from(context) }
    val profile by store.state.collectAsStateWithLifecycle()
    IconButton(onClick = onClick, modifier = Modifier.size(ReiAnixTokens.Dimensions.touchTarget)
        .semantics { contentDescription = context.getString(R.string.profile_title) }) {
        ProfileAvatar(profile, store, 32.dp)
    }
}

internal data class ProfileStats(
    val animeCount: Int,
    val episodeCount: Int,
    val completedEpisodes: Int,
    val watchedSeconds: Double,
    val favoriteCount: Int,
    val startedAnimeCount: Int,
    val genres: List<Pair<String, Int>>,
    val availableCompletedEpisodes: Int = completedEpisodes,
)
internal fun profileStatistics(animes: List<ReiAnixAnimeRecord>, rows: List<ReiAnixCollectorEpisodeRow>): ProfileStats {
    val episodes = rows.distinctBy { it.id }
    val available = episodes.filter { it.missing != true }
    fun safe(n: Double?) = n?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    val completed = episodes.filter { it.watched == true || (safe(it.duration) > 0 && safe(it.progress) >= safe(it.duration) * 0.9) }
    val started = episodes.filter { it.watched == true || safe(it.progress) > 0 }
    val watched = episodes.sumOf { row ->
        val duration = safe(row.duration)
        if (duration > 0) {
            if (row.watched == true) duration else safe(row.progress).coerceAtMost(duration)
        } else safe(row.progress)
    }
    val startedIds = started.mapTo(HashSet()) { it.animeId }
    val genres = animes.filter { it.id in startedIds }
        .flatMap { anime ->
            runCatching {
                val json = JSONArray(anime.genresJson ?: "[]")
                (0 until json.length()).map { json.optString(it).trim() }.filter { it.isNotBlank() }.distinct()
            }.getOrDefault(emptyList())
        }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
    return ProfileStats(animes.size, available.size, completed.size, watched, animes.count { it.favorite == true },
        startedIds.size, genres, completed.count { it.missing != true })
}

@Composable
private fun timeText(seconds: Double): String {
    val minutes = ((seconds.takeIf { it.isFinite() } ?: 0.0).coerceAtLeast(0.0) / 60).toLong()
    return if (minutes >= 60) {
        stringResource(R.string.profile_time_hours_minutes, minutes / 60, minutes % 60)
    } else {
        stringResource(R.string.profile_time_minutes, minutes)
    }
}
private fun sceneTime(ms: Long) = "%02d:%02d".format(ms / 60_000, (ms / 1000) % 60)
private fun normalizedMedia(path: String): String = if (path.startsWith("/")) Uri.fromFile(File(path)).toString() else path

@Composable
fun ReiAnixProfileRoute(navController: NavHostController, viewModel: ReiAnixLibraryViewModel) {
    // Profile deliberately follows the supplied black reference, independently
    // of the optional app-wide light theme. Keep inherited content colors readable.
    com.reianix.reianix_local.ui.theme.ReiAnixComposeTheme(themeMode = "dark") {
        Surface(color = reiAnixScreenBackground(), contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
            ProfileContent(navController, viewModel)
        }
    }
}

@Composable
private fun ProfileContent(navController: NavHostController, viewModel: ReiAnixLibraryViewModel) {
    val context = LocalContext.current
    val dependencies = remember(context) { ReiAnixAppDependencies.from(context) }
    val store = remember(context) { ReiAnixProfileStore.from(context) }
    val profile by store.state.collectAsStateWithLifecycle()
    val catalog by viewModel.uiState.collectAsStateWithLifecycle()
    val library = dependencies.sqliteLibraryRepository
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var section by rememberSaveable { mutableStateOf("profile") }
    var records by remember { mutableStateOf<List<ReiAnixAnimeRecord>>(emptyList()) }
    var episodes by remember { mutableStateOf<List<ReiAnixCollectorEpisodeRow>>(emptyList()) }
    var stats by remember { mutableStateOf<ProfileStats?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    val openAnime: (Long) -> Unit = { id -> navController.navigateToDetails(id.toString(), ReiAnixRoutes.PROFILE) }

    val goBack: () -> Unit = { if (section != "profile") section = "profile" else navController.popBackStack() }
    BackHandler(enabled = section != "profile" && section !in setOf("edit", "customize")) { goBack() }
    val playEpisode = rememberEpisodeLauncher(viewModel)

    // Section changes reuse the same snapshot. Refresh at first entry/return,
    // after reported catalog or playback changes, and on explicit retry.
    LaunchedEffect(library, viewModel, lifecycle, retry) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.profileDataChanges.conflate().collect {
                loading = stats == null
                error = null
                try {
                    val all = buildList {
                        var offset = 0
                        while (true) {
                            val page = library.listAnime(200, offset)
                            addAll(page)
                            if (page.size < 200) break
                            offset += page.size
                        }
                    }
                    val rows = library.collectorSnapshot()
                    val summary = withContext(Dispatchers.Default) { profileStatistics(all, rows) }
                    records = all
                    episodes = rows
                    stats = summary
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) { error = context.getString(R.string.profile_load_error) }
                finally { loading = false }
            }
        }
    }

    val bannerStore = remember(context) { ReiAnixWallpaperStore.banner(context) }
    val banner by bannerStore.state.collectAsStateWithLifecycle()
    val bannerImage = rememberWallpaperImage(bannerStore, banner)

    Box(Modifier.fillMaxSize().reiAnixScreenFade(section)) {
    when (section) {
        // "customize" remains a compatibility alias for restored navigation state.
        "edit", "customize" -> {
            ProfileCustomization(store, records.filter { it.favorite == true }, goBack)
            return@Box
        }
        "lists" -> {
            ReiAnixWatchStatusCollections(catalog.animes, onOpenAnime = openAnime, onBack = goBack)
            return@Box
        }
        "scenes" -> {
            ProfileScenes(viewModel, goBack, records)
            return@Box
        }
        "favorites" -> {
            ProfileFavorites(records, catalog.animes, episodes, loading, openAnime, goBack)
            return@Box
        }
        "history" -> {
            ProfileHistory(episodes, catalog.animes, loading, library, playEpisode, goBack)
            return@Box
        }
    }
    val title = when (section) {
        "stats" -> stringResource(R.string.profile_stats)
        "favorites" -> stringResource(R.string.ui_favorites)
        "history" -> stringResource(R.string.ui_history)
        else -> stringResource(R.string.profile_title)
    }
    Column(Modifier.fillMaxSize().background(reiAnixScreenBackground()).navigationBarsPadding()) {
        ReiAnixTopBar(title = title, navigationIcon = Icons.AutoMirrored.Filled.ArrowBack, onNavigationClick = goBack)
        if (error != null) {
            Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
            TextButton(onClick = { retry++ }) { Text(stringResource(R.string.ui_retry)) }
        }
        when (section) {
            "profile" -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ProfileBannerHeader(profile, store, onEditPhoto = { section = "edit" }, retainedImage = bannerImage)
                        Text(profile.name.ifBlank { stringResource(R.string.extra_profile_username) }, style = MaterialTheme.typography.headlineSmall, color = Color.White, textAlign = TextAlign.Center)
                        Text(profile.bio.ifBlank { stringResource(R.string.profile_default_bio) }, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFAAAAAA),
                            textAlign = TextAlign.Center)
                        OutlinedButton(onClick = { section = "edit" }, border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF454545))) {
                            Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp), tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.extra_profile_edit), color = Color.White)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth()) {
                            ProfileNumber(stats?.animeCount?.toString() ?: "—", stringResource(R.string.profile_anime), Modifier.weight(1f))
                            ProfileNumber(stats?.episodeCount?.toString() ?: "—", stringResource(R.string.ui_episodes), Modifier.weight(1f))
                            ProfileNumber(stats?.let { timeText(it.watchedSeconds) } ?: "—", stringResource(R.string.profile_watched), Modifier.weight(1f))
                        }
                        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                        val featured = records.firstOrNull { it.id == profile.featuredAnimeId && it.favorite == true }
                        if (featured != null) {
                            Text(stringResource(R.string.extra_profile_featured), color = Color(0xFFAAAAAA), style = MaterialTheme.typography.labelMedium)
                            AnimeProfileRow(featured, onClick = { openAnime(featured.id) })
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = Color(0xFF292929))
                    }
                }
                item {
                    Spacer(Modifier.height(14.dp))
                    ProfileRow(Icons.Outlined.BarChart, stringResource(R.string.profile_stats)) { section = "stats" }
                    ProfileRow(Icons.Outlined.FavoriteBorder, stringResource(R.string.ui_favorites)) { section = "favorites" }
                    ProfileRow(Icons.Outlined.FolderCopy, stringResource(R.string.profile_collections)) { navController.navigate(ReiAnixRoutes.COLLECTIONS) { launchSingleTop = true } }
                    ProfileRow(Icons.Outlined.Movie, stringResource(R.string.aux_favorite_scenes)) { section = "scenes" }
                    ProfileRow(Icons.Outlined.BookmarkBorder, stringResource(R.string.profile_tracking)) { section = "lists" }
                    ProfileRow(Icons.Outlined.EmojiEvents, stringResource(R.string.more_achievements)) { navController.navigate(ReiAnixRoutes.COLLECTOR) { launchSingleTop = true } }
                    ProfileRow(Icons.Outlined.History, stringResource(R.string.ui_history)) { section = "history" }
                    ProfileRow(Icons.Outlined.Settings, stringResource(R.string.profile_general)) { navController.navigate(ReiAnixRoutes.SETTINGS_GENERAL) { launchSingleTop = true } }
                }
            }
            "stats" -> ProfileStatisticsContent(stats, loading)

        }
    }
    }
}

@Composable
private fun ProfileNumber(value: String, label: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(value, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(label, color = Color(0xFFAAAAAA), style = MaterialTheme.typography.bodyMedium)
    }
}
@Composable
internal fun ProfileStatisticsContent(stats: ProfileStats?, loading: Boolean) {
    if (stats == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator() else Text(stringResource(R.string.extra_profile_stats_unavailable))
        }
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.extra_profile_summary), style = MaterialTheme.typography.titleMedium)
        val metrics = listOf(
            Triple(Icons.Outlined.VideoLibrary, stats.animeCount.toString(), stringResource(R.string.profile_library_count)),
            Triple(Icons.Outlined.Movie, stats.episodeCount.toString(), stringResource(R.string.profile_available_count)),
            Triple(Icons.Outlined.CheckCircle, stats.completedEpisodes.toString(), stringResource(R.string.profile_completed_count)),
            Triple(Icons.Outlined.PlayCircleOutline, stats.startedAnimeCount.toString(), stringResource(R.string.profile_started_count)),
            Triple(Icons.Outlined.FavoriteBorder, stats.favoriteCount.toString(), stringResource(R.string.ui_favorites)),
            Triple(Icons.Outlined.Schedule, timeText(stats.watchedSeconds), stringResource(R.string.profile_watch_time)),
        )
        metrics.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (icon, value, label) ->
                    Card(Modifier.weight(1f).fillMaxHeight(), colors = CardDefaults.cardColors(
                        containerColor = com.reianix.reianix_local.ui.theme.reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
                        contentColor = MaterialTheme.colorScheme.onSurface)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                            Text(value, style = MaterialTheme.typography.headlineSmall)
                            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.extra_profile_progress), style = MaterialTheme.typography.titleMedium)
        // The existing completed count may include episodes no longer present.
        // Use the same available-library denominator, avoiding impossible percentages.
        val availableCompleted = stats.availableCompletedEpisodes.coerceIn(0, stats.episodeCount.coerceAtLeast(0))
        val progress = if (stats.episodeCount > 0) availableCompleted.toFloat() / stats.episodeCount else 0f
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.profile_progress_summary, availableCompleted, stats.episodeCount, (progress * 100).toInt()),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.extra_profile_progress_desc),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider()
        Text(stringResource(R.string.extra_profile_top_genres), style = MaterialTheme.typography.titleMedium)
        if (stats.genres.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.BarChart, null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.extra_profile_genres_hint), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        } else {
            val max = stats.genres.maxOf { it.second }.coerceAtLeast(1)
            stats.genres.take(12).forEach { (name, count) ->
                ProfileMetric(name, count.toString())
                LinearProgressIndicator(progress = { (count.toFloat() / max).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun ProfileMetric(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), color = Color.White)
        Text(value, color = Color(0xFFAAAAAA))
    }
}
@Composable
private fun ProfileRow(icon: ImageVector, label: String, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = click).padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, tint = Color(0xFFE0E0E0), modifier = Modifier.size(24.dp))
        Text(label, Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.bodyLarge)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color(0xFF707070), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun AnimeProfileRow(anime: ReiAnixAnimeRecord, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp, 70.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFF171717)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Movie, null)
            anime.coverCache?.takeIf { it.isNotBlank() && !ReiAnixAdultArtworkPolicy.blockedJson(anime.genresJson) }?.let {
                AsyncImage(model = File(it), contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Text(anime.title, Modifier.weight(1f), color = Color.White)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.Gray)
    }
}

/** Unified profile editor. Identity and profile choices save automatically;
 * image editors retain their explicit crop/preview confirmation. */
@Composable
internal fun ProfileCustomization(
    store: ReiAnixProfileStore,
    favorites: List<ReiAnixAnimeRecord>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val profile by store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf("menu") }
    val rewards = rememberCollectorRewards()
    val rewardLevel = rememberCollectorRewardLevel(refresh=page=="photo" || page=="frame")
    val rewardStore = remember(context.applicationContext) { ReiAnixCollectorRewardStore.from(context) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Keep the raw text while typing (the store trims surrounding whitespace).
    // The job snapshots only identity fields, never stale photo/frame/banner values.
    var name by rememberSaveable { mutableStateOf(profile.name) }
    var bio by rememberSaveable { mutableStateOf(profile.bio) }
    var textSaveJob by remember { mutableStateOf<Job?>(null) }

    suspend fun persistIdentity(newName: String, newBio: String) {
        store.update { it.copy(name = newName, bio = newBio) }
    }

    fun scheduleTextSave() {
        val newName = name
        val newBio = bio
        val previous = textSaveJob
        previous?.cancel()
        error = null
        textSaveJob = scope.launch {
            try {
                previous?.join()
                delay(200)
                persistIdentity(newName, newBio)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = context.getString(R.string.profile_autosave_error) }
        }
    }

    // Flush the latest text before navigating so a rapid Back or menu tap
    // cannot discard the last edit or race with a customization write.
    fun leaveMenu(next: () -> Unit) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                textSaveJob?.cancelAndJoin()
                val current = store.state.value
                if (name.trim() != current.name || bio.trim() != current.bio) {
                    persistIdentity(name, bio)
                }
                next()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = context.getString(R.string.profile_save_error) }
            finally { busy = false }
        }
    }

    fun goBack() {
        if (busy) return
        error = null
        if (page == "menu") leaveMenu(onBack) else page = "menu"
    }
    fun saveChange(clearRewardSlot:String?=null,change: (ReiAnixProfile) -> ReiAnixProfile) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            try {
                store.update(change)
                if(clearRewardSlot!=null) rewardStore.clear(clearRewardSlot)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { error = context.getString(R.string.profile_customize_error) }
            finally { busy = false }
        }
    }
    fun chooseCosmetic(slot:String,id:String,freeChange:(ReiAnixProfile)->ReiAnixProfile) {
        val item=CollectorRewardItem.find(slot,id)
        if(item==null) { saveChange(slot,freeChange);return }
        if(busy || rewardLevel<item.level) return
        busy=true;error=null
        scope.launch {
            try {
                val confirmed=ReiAnixAppDependencies.from(context).collectorJourneyService.loadJourney()
                rewardStore.equip(item,confirmed.level)
            } catch(cancelled:CancellationException) { throw cancelled }
            catch(_:Exception) { error=context.getString(R.string.profile_customize_error) }
            finally { busy=false }
        }
    }
    var photoDraft by rememberSaveable { mutableStateOf<String?>(null) }
    // Keep the editor on screen behind the system picker, even while importing.
    // Persist only the external picker state, not an interrupted import job.
    var photoPickerOpen by rememberSaveable { mutableStateOf(false) }
    var launchPhotoPicker by remember { mutableStateOf(false) }
    var photoPreparing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (photoPickerOpen) {
            photoPickerOpen = false
            if (uri != null && photoDraft == null) {
                photoPreparing = true
                busy = true
                error = null
                scope.launch {
                    try {
                        photoDraft = store.importPhotoDraft(uri)
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { error = context.getString(R.string.profile_photo_error) }
                    finally {
                        photoPreparing = false
                        busy = false
                    }
                }
            }
        }
    }
    LaunchedEffect(launchPhotoPicker) {
        if (launchPhotoPicker) {
            // Commit the editor's layout and give it a frame to draw before
            // covering this activity with the external gallery.
            withFrameNanos { }
            withFrameNanos { }
            launchPhotoPicker = false
            try {
                picker.launch("image/*")
            } catch (_: Exception) {
                photoPickerOpen = false
                error = context.getString(R.string.profile_gallery_error)
            }
        }
    }
    val draft = photoDraft
    val waitingForPhoto = photoPickerOpen || photoPreparing
    val showPhotoEditor = waitingForPhoto || draft != null
    BackHandler(enabled = !showPhotoEditor && page != "banner" && page != "wallpaper") { goBack() }
    Box(Modifier.fillMaxSize().reiAnixScreenFade(if (showPhotoEditor) "crop" else page)) {
    if (showPhotoEditor) {
        ReiAnixAvatarEditor(
            draft = draft?.let { store.photoDraftFile(it) },
            busy = busy || waitingForPhoto,
            error = error,
            loadingSelection = waitingForPhoto,
            onCancel = {
                if (!busy) {
                    photoDraft = null
                    error = null
                    if (draft != null) scope.launch { store.discardPhotoDraft(draft) }
                }
            },
            onSave = { crop ->
                if (!busy && !waitingForPhoto && draft != null) {
                    busy = true
                    error = null
                    scope.launch {
                        var imported: String? = null
                        try {
                            val result = store.importCroppedPhoto(draft, crop.left, crop.top, crop.size)
                            imported = result
                            store.update { it.copy(photo = result) }
                            rewardStore.clear("avatar")
                            photoDraft = null
                            store.discardPhotoDraft(draft)
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { error = context.getString(R.string.profile_photo_save_error) }
                        finally {
                            try {
                                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { store.discard(imported) }
                            } finally { busy = false }
                        }
                    }
                }
            },
        )
        return@Box
    }
    if (page == "banner" || page == "wallpaper") {
        ReiAnixWallpaperEditor(onBack = { page = "menu" }, banner = page == "banner")
        return@Box
    }
    val title = when (page) {
        "photo" -> stringResource(R.string.profile_custom_avatars)
        "frame" -> stringResource(R.string.profile_frame)
        "featured" -> stringResource(R.string.extra_profile_featured)
        else -> stringResource(R.string.extra_profile_edit)
    }
    Column(Modifier.fillMaxSize().background(reiAnixScreenBackground()).imePadding().navigationBarsPadding()) {
        ReiAnixTopBar(title = title, navigationIcon = Icons.AutoMirrored.Filled.ArrowBack, onNavigationClick = { goBack() })
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (page == "featured") {
            // Favorites can be large; do not compose all thumbnails at once.
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp)) {
                item {
                    Text(stringResource(R.string.extra_profile_featured_hint),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ProfileFeaturedChoice(stringResource(R.string.profile_none), profile.featuredAnimeId == null, !busy) {
                        saveChange { it.copy(featuredAnimeId = null) }
                    }
                }
                items(favorites, key = { it.id }) { anime ->
                    ProfileFeaturedChoice(anime.title, profile.featuredAnimeId == anime.id, !busy) {
                        saveChange { it.copy(featuredAnimeId = anime.id) }
                    }
                }
            }
        } else {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                when (page) {
                    "photo" -> {
                        ProfileAvatar(profile, store, 112.dp)
                        if (profile.photo != null) TextButton(enabled = !busy, onClick = {
                            saveChange { it.copy(photo = null) }
                        }) { Text(stringResource(R.string.extra_profile_remove_photo)) }
                        Text(stringResource(R.string.extra_profile_avatar), style = MaterialTheme.typography.titleMedium, modifier = Modifier.fillMaxWidth())
                        val selectedAvatarId = rewards.avatar.ifEmpty {
                            avatarPresetFor(profile.avatar.takeIf { CollectorRewardItem.find("avatar",it)==null } ?: "game").id
                        }
                        presets.chunked(4).forEach { group ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                group.forEach { p ->
                                    val required = CollectorRewardItem.requiredLevel("avatar",p.id)
                                    val locked = rewardLevel<required
                                    val selected = selectedAvatarId == p.id && (profile.photo == null || rewards.avatar.isNotEmpty())
                                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f).clickable(enabled = !busy && !locked) {
                                            chooseCosmetic("avatar",p.id) { it.copy(avatar = p.id, photo = null) }
                                        }.padding(vertical = 8.dp)) {
                                        Box(contentAlignment=Alignment.Center) {
                                            ProfileAvatar(profile.copy(avatar = p.id, photo = null,
                                                frame = "none"), store, 48.dp, showRewards = false)
                                            if(locked) Icon(Icons.Outlined.Lock,stringResource(R.string.more_locked),
                                                modifier=Modifier.align(Alignment.BottomEnd).size(17.dp).background(MaterialTheme.colorScheme.surface,CircleShape))
                                            else if(selected) Icon(Icons.Outlined.CheckCircle,null,
                                                tint=MaterialTheme.colorScheme.primary,modifier=Modifier.align(Alignment.BottomEnd).size(17.dp))
                                        }
                                        Text(stringResource(p.label), style = MaterialTheme.typography.labelSmall)
                                        if(locked) Text(stringResource(R.string.finish_journey_level,required.toString()),style=MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                    "frame" -> {
                        Box(
                            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 2.dp)
                                .testTag("profile-frame-preview"),
                            contentAlignment = Alignment.Center,
                        ) {
                            ProfileAvatar(profile, store, 148.dp)
                        }
                        Text(
                            stringResource(R.string.frame_choose_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        profileFrameOptions.forEach { option ->
                            val required=CollectorRewardItem.requiredLevel("frame",option.id)
                            val locked=rewardLevel<required
                            val selected = rewards.frame.ifEmpty {
                                profile.frame.takeIf { CollectorRewardItem.find("frame",it)==null } ?: "none"
                            } == option.id
                            val shape = RoundedCornerShape(18.dp)
                            Row(
                                Modifier.fillMaxWidth()
                                    .clip(shape)
                                    .background(if (selected) Color(0xFF101C32) else Color.Transparent)
                                    .border(
                                        if (selected) 1.dp else 0.dp,
                                        if (selected) Color(0xFF3E84FF) else Color.Transparent,
                                        shape,
                                    )
                                    .clickable(enabled = !busy && !locked) {
                                        chooseCosmetic("frame",option.id) { it.copy(frame = option.id) }
                                    }
                                    .testTag("profile-frame-option-" + option.id)
                                    .heightIn(min = 76.dp)
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                val previewAvatar=rewards.avatar.ifEmpty {
                                    profile.avatar.takeIf { CollectorRewardItem.find("avatar",it)==null } ?: "game"
                                }
                                ProfileAvatar(profile.copy(avatar=previewAvatar,photo=if(rewards.avatar.isNotEmpty()) null else profile.photo,
                                    frame = option.id), store, 58.dp, showRewards = false)
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(localizedFrameTitle(option), style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        localizedFrameDescription(option),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if(locked) Column(horizontalAlignment=Alignment.CenterHorizontally) {
                                    Icon(Icons.Outlined.Lock,stringResource(R.string.more_locked))
                                    Text(stringResource(R.string.finish_journey_level,required.toString()),style=MaterialTheme.typography.labelSmall)
                                } else RadioButton(selected = selected, onClick = null, enabled = !busy)
                            }
                        }
                    }
                    else -> {
                        ProfileBannerHeader(
                            profile = profile,
                            store = store,
                            showCamera = true,
                            enabled = !busy,
                            onEditPhoto = {
                                leaveMenu {
                                    photoPickerOpen = true
                                    launchPhotoPicker = true
                                }
                            },
                        )
                        Text(stringResource(R.string.extra_profile_preview), style = MaterialTheme.typography.labelLarge)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it.take(40); scheduleTextSave() },
                            label = { Text(stringResource(R.string.extra_profile_username)) },
                            singleLine = true,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = bio,
                            onValueChange = { bio = it.take(160); scheduleTextSave() },
                            label = { Text(stringResource(R.string.extra_profile_bio)) },
                            maxLines = 4,
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        HorizontalDivider(color = Color(0xFF292929))
                        Spacer(Modifier.height(4.dp))
                        CustomizationCategory(Icons.Outlined.Person, stringResource(R.string.profile_custom_avatars),
                            stringResource(R.string.profile_avatar_hint), !busy) { leaveMenu { page = "photo" } }
                        CustomizationCategory(Icons.Outlined.CropSquare, stringResource(R.string.profile_frame),
                            stringResource(R.string.profile_frame_hint), !busy) { leaveMenu { page = "frame" } }
                        CustomizationCategory(Icons.Outlined.Image, stringResource(R.string.profile_banner),
                            stringResource(R.string.profile_banner_hint), !busy) { leaveMenu { page = "banner" } }
                        CustomizationCategory(Icons.Outlined.Wallpaper, stringResource(R.string.profile_wallpaper),
                            stringResource(R.string.profile_wallpaper_hint), !busy) { leaveMenu { page = "wallpaper" } }
                        CustomizationCategory(Icons.Outlined.StarBorder, stringResource(R.string.extra_profile_featured),
                            stringResource(R.string.profile_featured_choose), !busy) { leaveMenu { page = "featured" } }
                    }
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
    }
    }
}

@Composable
private fun CustomizationCategory(icon: ImageVector, title: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurface)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ProfileFeaturedChoice(title: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = enabled, onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RadioButton(selected = selected, onClick = null)
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ProfileScenes(viewModel: ReiAnixLibraryViewModel, onBack: () -> Unit, records: List<ReiAnixAnimeRecord>) {
    val context = LocalContext.current
    val repository = remember(context) { ReiAnixAppDependencies.from(context).sqliteLibraryRepository }
    val store = remember(context) { PlayerLocalMetadataStore(context) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var scenes by remember { mutableStateOf<List<PlayerLocalMetadataStore.FavoriteScene>>(emptyList()) }
    var matches by remember { mutableStateOf<Map<String, ReiAnixEpisodeRecord>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var request by remember { mutableStateOf<String?>(null) }
    var delete by remember { mutableStateOf<PlayerLocalMetadataStore.FavoriteScene?>(null) }
    var reload by remember { mutableStateOf(0) }
    var search by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var edit by remember { mutableStateOf<PlayerLocalMetadataStore.FavoriteScene?>(null) }
    var saving by remember { mutableStateOf(false) }
    val titles = remember(records) { records.associate { it.id to it.title } }
    val scope = rememberCoroutineScope()
    LaunchedEffect(records, reload) {
        loading = true
        error = null
        try {
            val saved = withContext(Dispatchers.IO) { store.favoriteScenes() }
            val wanted = saved.map { it.mediaId }.toSet()
            val found: Map<String, ReiAnixEpisodeRecord> = if (wanted.isEmpty()) emptyMap() else buildMap {
                for (anime in records) {
                    repository.listEpisodes(anime.id).forEach { episode ->
                        val path = normalizedMedia(episode.path)
                        if (path in wanted && episode.missing != true) put(path, episode)
                    }
                    if (size == wanted.size) break
                }
            }
            scenes = saved
            matches = found
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = context.getString(R.string.profile_scenes_error) }
        finally { loading = false }
    }
    LaunchedEffect(state.lastCommandId, state.lastCommandStatus, request) {
        if (request != null && state.lastCommandId == request && state.lastCommandStatus?.uppercase() == "FAILED") {
            error = state.lastCommandError ?: context.getString(R.string.profile_scene_open_error)
            request = null
        }
    }
    val visible = scenes.filter { scene ->
        val episode = matches[scene.mediaId]
        listOf(scene.note.text, scene.note.animeTitle, scene.note.episodeLabel, episode?.let { titles[it.animeId] }.orEmpty())
            .any { it.contains(query.trim(), ignoreCase = true) }
    }
    Column(Modifier.fillMaxSize().background(reiAnixScreenBackground()).navigationBarsPadding()) {
        ReiAnixTopBar(stringResource(R.string.aux_favorite_scenes), subtitle = androidx.compose.ui.res.pluralStringResource(R.plurals.aux_saved_scenes, scenes.size, scenes.size),
            navigationIcon = Icons.AutoMirrored.Filled.ArrowBack, onNavigationClick = onBack, actions = {
                IconButton(onClick = { search = !search; if (!search) query = "" }) { Icon(Icons.Outlined.Search, "Pesquisar cenas") }
            })
        if (search) ProfileMediaSearch(query) { query = it }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
        if (loading || saving) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!loading && visible.isEmpty()) Text(stringResource(if (scenes.isEmpty()) R.string.aux_favorite_scene_here else R.string.profile_scenes_no_match), Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(visible, key = { it.note.id }) { scene ->
                val episode = matches[scene.mediaId]
                val note = scene.note
                var menu by remember { mutableStateOf(false) }
                val playable = episode != null && note.clipEndMs != null && !saving
                Card(Modifier.fillMaxWidth().clickable(enabled = playable) {
                    episode?.let { request = viewModel.openEpisode(it.id, it.animeId, favoriteSceneId = note.id) }
                }, colors = CardDefaults.cardColors(
                    containerColor = com.reianix.reianix_local.ui.theme.reiAnixContentBackground(MaterialTheme.colorScheme.surfaceContainer),
                    contentColor = MaterialTheme.colorScheme.onSurface)) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.width(116.dp).aspectRatio(16f / 9f)) {
                            ProfileVideoFrame(episode?.path, note.timestampMs, episode?.modifiedAt.toString(),
                                Modifier.fillMaxSize(), exactScene = true)
                            Icon(Icons.Outlined.PlayCircleOutline, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(28.dp))
                            note.clipEndMs?.let { end ->
                                Text(sceneTime((end - note.timestampMs).coerceAtLeast(0L)),
                                    color = Color.White, style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                        .background(Color.Black.copy(alpha = .75f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 2.dp))
                            }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(note.text, style = MaterialTheme.typography.titleMedium)
                            val animeTitle = episode?.let { titles[it.animeId] } ?: note.animeTitle
                            Text(animeTitle.ifBlank { stringResource(R.string.a11y_local_anime) }, style = MaterialTheme.typography.bodySmall)
                            Text(if (episode != null) profileEpisodeLabel(episode.number, episode.episodeTitle, episode.fileName)
                                else note.episodeLabel.ifBlank { stringResource(R.string.common_local_episode) }, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(sceneTime(note.timestampMs) + (note.clipEndMs?.let { " – " + sceneTime(it) } ?: " · " + stringResource(R.string.profile_bookmark)),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (episode == null) Text(stringResource(R.string.extra_profile_original_unavailable), style = MaterialTheme.typography.labelSmall)
                        }
                        Box {
                            IconButton(onClick = { menu = true }, enabled = !saving) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.aux_scene_options)) }
                            com.reianix.reianix_local.ui.motion.ReiAnixAnimatedMenu(menu, { menu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.extra_edit)) }, enabled = episode != null && note.clipEndMs != null,
                                    onClick = { menu = false; edit = scene })
                                DropdownMenuItem(text = { Text(stringResource(R.string.ui_delete)) }, onClick = { menu = false; delete = scene })
                            }
                        }
                    }
                }
            }
        }
    }
    edit?.let { scene ->
        val episode = matches[scene.mediaId]
        val note = scene.note
        var name by remember(note.id) { mutableStateOf(note.text) }
        var from by remember(note.id) { mutableStateOf((note.timestampMs / 1000.0).toString()) }
        var to by remember(note.id) { mutableStateOf(((note.clipEndMs ?: note.timestampMs) / 1000.0).toString()) }
        val start = from.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 && it <= Long.MAX_VALUE / 1000.0 }?.let { (it * 1000).toLong() }
        val end = to.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 && it <= Long.MAX_VALUE / 1000.0 }?.let { (it * 1000).toLong() }
        val duration = episode?.duration?.takeIf { it.isFinite() && it > 0 }?.let { (it * 1000).toLong() }
            ?: note.clipEndMs ?: 0L
        AlertDialog(onDismissRequest = { if (!saving) edit = null }, title = { Text(stringResource(R.string.extra_profile_edit_scene)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.extra_profile_scene_name)) })
                    OutlinedTextField(from, { from = it }, singleLine = true, label = { Text(stringResource(R.string.extra_profile_start_seconds)) })
                    OutlinedTextField(to, { to = it }, singleLine = true, label = { Text(stringResource(R.string.extra_profile_end_seconds)) })
                    Text(stringResource(R.string.profile_duration_available, sceneTime(duration)), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(enabled = !saving && start != null && end != null && end > start && end <= duration,
                onClick = {
                    saving = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                store.saveFavoriteClip(scene.mediaId, requireNotNull(start), requireNotNull(end), duration,
                                    name, episode?.let { titles[it.animeId] } ?: note.animeTitle,
                                    note.episodeLabel, existingId = note.id)
                            }
                            edit = null
                            reload++
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (_: Exception) { error = context.getString(R.string.profile_scene_edit_error); edit = null }
                        finally { saving = false }
                    }
                }) { Text(stringResource(R.string.pref_save)) } },
            dismissButton = { TextButton(enabled = !saving, onClick = { edit = null }) { Text(stringResource(R.string.locale_cancel)) } })
    }
    delete?.let { scene ->
        AlertDialog(onDismissRequest = { delete = null }, title = { Text(stringResource(R.string.extra_profile_delete_scene)) },
            text = { Text(stringResource(R.string.extra_profile_preserve_video)) },
            confirmButton = { TextButton(onClick = {
                delete = null
                scope.launch {
                    try { withContext(Dispatchers.IO) { store.deleteNote(scene.mediaId, scene.note.id) }; reload++ }
                    catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { error = context.getString(R.string.profile_scene_delete_error) }
                }
            }) { Text(stringResource(R.string.ui_delete)) } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text(stringResource(R.string.locale_cancel)) } })
    }
}


@Composable
private fun localizedFrameTitle(option: ProfileFrameOption): String = when (option.id) {
    "none" -> stringResource(R.string.frame_none)
    "neon" -> stringResource(R.string.frame_neon)
    "sakura" -> stringResource(R.string.frame_sakura)
    "gold" -> stringResource(R.string.frame_gold)
    "jardim_rosado" -> stringResource(R.string.frame_jardim_rosado)
    "guirlanda_sakura" -> stringResource(R.string.frame_guirlanda_sakura)
    "dragao_dourado" -> stringResource(R.string.frame_dragao_dourado)
    "dragao_tinta" -> stringResource(R.string.frame_dragao_tinta)
    else -> option.title
}

@Composable
private fun localizedFrameDescription(option: ProfileFrameOption): String = when (option.id) {
    "none" -> stringResource(R.string.frame_none_desc)
    "neon" -> stringResource(R.string.frame_neon_desc)
    "sakura" -> stringResource(R.string.frame_sakura_desc)
    "gold" -> stringResource(R.string.frame_gold_desc)
    "jardim_rosado" -> stringResource(R.string.frame_jardim_rosado_desc)
    "guirlanda_sakura" -> stringResource(R.string.frame_guirlanda_sakura_desc)
    "dragao_dourado" -> stringResource(R.string.frame_dragao_dourado_desc)
    "dragao_tinta" -> stringResource(R.string.frame_dragao_tinta_desc)
    else -> option.description
}
