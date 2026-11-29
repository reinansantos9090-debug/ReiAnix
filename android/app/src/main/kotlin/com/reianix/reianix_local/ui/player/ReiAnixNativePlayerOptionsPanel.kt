package com.reianix.reianix_local.ui.player

import androidx.compose.ui.res.stringResource

import com.reianix.reianix_local.ui.motion.reiAnixScreenFade
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Tune
import com.reianix.reianix_local.player.PlayerShortcut
import com.reianix.reianix_local.player.PlayerShortcutPolicy
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import java.util.Locale

private enum class PlayerOptionsPage {
    MAIN,
    AUDIO,
    SUBTITLES,
    GESTURES,
    SHORTCUTS,
    OTHER,
}

/**
 * YouTube-style player settings surface using only ReiAnix playback features.
 * The main page keeps navigation, autoplay, tracks and playback options visible;
 * gesture toggles and secondary destinations live in their own subpages.
 */
@Composable
fun ReiAnixNativePlayerOptionsPanel(
    state: ReiAnixNativePlayerUiState,
    showPictureInPicture: Boolean,
    resetSignal: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onPlaybackSpeed: () -> Unit,
    onSleepTimer: () -> Unit,
    onAudioTracks: () -> Unit,
    onSubtitles: () -> Unit,
    onRestart: () -> Unit,
    onHistory: () -> Unit,
    onMarkers: () -> Unit,
    onAutoplayChanged: (Boolean) -> Unit,
    onGesturesChanged: (Boolean) -> Unit,
    onBrightnessVolumeChanged: (Boolean) -> Unit,
    onZoomChanged: (Boolean) -> Unit,
    onDoubleTapChanged: (Boolean) -> Unit,
    onLongPressChanged: (Boolean) -> Unit,
    onOpenWithExternal: () -> Unit,
    onPictureInPicture: () -> Unit,
    onInformation: () -> Unit,
    onFavoriteScenes: () -> Unit = {},
    onAudioGain: () -> Unit = {},
    onSubtitleAppearance: () -> Unit = {},
    onAudioOnlyChanged: (Boolean) -> Unit = {},
    onShortcutsChanged: (List<PlayerShortcut>) -> Unit = {},
    onMarathon: (() -> Unit)? = null,
    marathonAvailable: Boolean = true,
) {
    var page by remember { mutableStateOf(PlayerOptionsPage.MAIN) }
    LaunchedEffect(resetSignal) {
        page = PlayerOptionsPage.MAIN
    }
    val panelShape = RoundedCornerShape(18.dp)
    val scrollState = key(page, resetSignal) { rememberScrollState() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .shadow(16.dp, panelShape, clip = false)
            .clip(panelShape)
            .background(Color(0xE61B1B1D))
            .reiAnixScreenFade(page)
            .verticalScroll(scrollState)
            .padding(vertical = 5.dp),
    ) {
        when (page) {
            PlayerOptionsPage.MAIN -> {
                PlayerOptionEpisodeNavigationRow(
                    canPrevious = state.canPrevious && !state.episodeTransitionInProgress,
                    canNext = state.canNext && !state.episodeTransitionInProgress,
                    onPrevious = onPrevious,
                    onNext = onNext,
                )
                PlayerOptionToggleRow(
                    icon = Icons.Filled.PlayCircle,
                    label = stringResource(R.string.ui_autoplay),
                    checked = state.autoplayNext,
                    enabled = !state.favoriteClipMode,
                    onCheckedChange = onAutoplayChanged,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.Tune,
                    label = stringResource(R.string.ui_custom_shortcuts),
                    value = "${state.shortcuts.size}/5",
                    onClick = { page = PlayerOptionsPage.SHORTCUTS },
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.Speed,
                    label = stringResource(R.string.ui_speed),
                    value = String.format(Locale.US, "%.1fx", state.playbackSpeed),
                    enabled = !state.episodeTransitionInProgress,
                    onClick = onPlaybackSpeed,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.Timer,
                    label = stringResource(R.string.ui_timer),
                    value = state.sleepTimerLabel,
                    enabled = !state.episodeTransitionInProgress,
                    onClick = onSleepTimer,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.VolumeUp,
                    label = stringResource(R.string.ui_audio),
                    value = if (state.audioOnly) stringResource(R.string.ui_audio_only) else if (state.audioTrackSelectionEnabled) state.audioTrackLabel else stringResource(R.string.ui_unavailable),
                    enabled = !state.episodeTransitionInProgress,
                    onClick = { page = PlayerOptionsPage.AUDIO },
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.Subtitles,
                    label = stringResource(R.string.ui_subtitles),
                    value = if (state.subtitleTrackSelectionEnabled) state.subtitleTrackLabel else stringResource(R.string.ui_unavailable),
                    enabled = !state.episodeTransitionInProgress,
                    onClick = { page = PlayerOptionsPage.SUBTITLES },
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.Gesture,
                    label = stringResource(R.string.ui_gestures),
                    onClick = { page = PlayerOptionsPage.GESTURES },
                )
                if (onMarathon != null) PlayerOptionActionRow(
                    icon = Icons.Filled.PlaylistPlay,
                    label = stringResource(R.string.ui_marathon),
                    enabled = marathonAvailable && !state.favoriteClipMode && !state.episodeTransitionInProgress,
                    onClick = onMarathon,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.BookmarkBorder,
                    label = stringResource(R.string.ui_save_scene),
                    onClick = onFavoriteScenes,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.MoreHoriz,
                    label = stringResource(R.string.ui_other_options),
                    onClick = { page = PlayerOptionsPage.OTHER },
                )
                if (showPictureInPicture) {
                    PlayerOptionActionRow(
                        icon = Icons.Filled.PictureInPictureAlt,
                        label = "PIP",
                        showChevron = false,
                        onClick = onPictureInPicture,
                    )
                }
                PlayerOptionActionRow(
                    icon = Icons.Filled.Replay,
                    label = stringResource(R.string.ui_restart),
                    enabled = !state.episodeTransitionInProgress,
                    showChevron = false,
                    onClick = onRestart,
                )
            }

            PlayerOptionsPage.AUDIO -> {
                PlayerOptionsSubpageHeader(
                    title = stringResource(R.string.ui_audio),
                    onBack = { page = PlayerOptionsPage.MAIN },
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.VolumeUp,
                    label = stringResource(R.string.ui_select_audio),
                    value = if (state.audioTrackSelectionEnabled) state.audioTrackLabel else stringResource(R.string.ui_unavailable),
                    enabled = state.audioTrackSelectionEnabled && !state.episodeTransitionInProgress,
                    onClick = onAudioTracks,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.VolumeUp,
                    label = stringResource(R.string.playback_gain),
                    enabled = !state.episodeTransitionInProgress,
                    onClick = onAudioGain,
                )
                PlayerOptionToggleRow(
                    icon = Icons.Filled.VolumeUp,
                    label = stringResource(R.string.ui_audio_only),
                    checked = state.audioOnly,
                    enabled = !state.episodeTransitionInProgress && (state.audioOnly || state.audioTrackSelectionEnabled),
                    onCheckedChange = onAudioOnlyChanged,
                )
            }

            PlayerOptionsPage.SUBTITLES -> {
                PlayerOptionsSubpageHeader(
                    title = stringResource(R.string.ui_subtitles),
                    onBack = { page = PlayerOptionsPage.MAIN },
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.Subtitles,
                    label = stringResource(R.string.ui_select_subtitles),
                    value = if (state.subtitleTrackSelectionEnabled) state.subtitleTrackLabel else stringResource(R.string.ui_unavailable),
                    enabled = state.subtitleTrackSelectionEnabled && !state.episodeTransitionInProgress,
                    onClick = onSubtitles,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.Subtitles,
                    label = stringResource(R.string.ui_custom_subtitles),
                    enabled = !state.episodeTransitionInProgress,
                    onClick = onSubtitleAppearance,
                )
            }

            PlayerOptionsPage.GESTURES -> {
                PlayerOptionsSubpageHeader(
                    title = stringResource(R.string.ui_gestures),
                    onBack = { page = PlayerOptionsPage.MAIN },
                )
                PlayerOptionToggleRow(
                    icon = ImageVector.vectorResource(R.drawable.ic_gesture_horizontal_seek),
                    label = stringResource(R.string.ui_seek),
                    checked = state.horizontalSeekEnabled,
                    description = stringResource(R.string.ui_seek_desc),
                    onCheckedChange = onGesturesChanged,
                )
                PlayerOptionToggleRow(
                    icon = ImageVector.vectorResource(R.drawable.ic_gesture_vertical_adjust),
                    label = stringResource(R.string.ui_brightness_volume),
                    checked = state.volumeGesturesEnabled || state.brightnessGesturesEnabled,
                    description = stringResource(R.string.ui_brightness_volume_desc),
                    onCheckedChange = onBrightnessVolumeChanged,
                )
                PlayerOptionToggleRow(
                    icon = ImageVector.vectorResource(R.drawable.ic_gesture_adjust_fill),
                    label = stringResource(R.string.ui_fit_fill),
                    checked = state.zoomEnabled,
                    description = stringResource(R.string.ui_fit_fill_desc),
                    onCheckedChange = onZoomChanged,
                )
                PlayerOptionToggleRow(
                    icon = Icons.Filled.TouchApp,
                    label = stringResource(R.string.ui_double_tap),
                    checked = state.doubleTapEnabled,
                    onCheckedChange = onDoubleTapChanged,
                )
                PlayerOptionToggleRow(
                    icon = ImageVector.vectorResource(R.drawable.ic_gesture_long_press),
                    label = stringResource(R.string.ui_long_press),
                    checked = state.longPressEnabled,
                    description = stringResource(R.string.ui_long_press_desc),
                    onCheckedChange = onLongPressChanged,
                )
            }

            PlayerOptionsPage.SHORTCUTS -> {
                PlayerOptionsSubpageHeader(
                    title = stringResource(R.string.ui_custom_shortcuts),
                    onBack = { page = PlayerOptionsPage.MAIN },
                )
                Text(
                    text = stringResource(R.string.ui_shortcut_instructions),
                    fontSize = 12.sp,
                    color = Color(0xFFBBBBBB),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
                val currentShortcuts by rememberUpdatedState(state.shortcuts)
                val currentOnShortcutsChanged by rememberUpdatedState(onShortcutsChanged)
                val stepPx = with(LocalDensity.current) { 48.dp.toPx() }
                val liftShape = remember { RoundedCornerShape(12.dp) }
                val settleScope = rememberCoroutineScope()
                var draggedShortcut by remember(page, resetSignal) { mutableStateOf<PlayerShortcut?>(null) }
                var dragStartIndex by remember(page, resetSignal) { mutableIntStateOf(-1) }
                var previewIndex by remember(page, resetSignal) { mutableIntStateOf(-1) }
                var draggedOffsetPx by remember(page, resetSignal) { mutableFloatStateOf(0f) }
                var settledOrder by remember(page, resetSignal) {
                    mutableStateOf<List<PlayerShortcut>?>(null)
                }
                // Keep the old slots stable throughout the gesture. Reordering the
                // backing list on every threshold crossing made the dragged row jump
                // and its neighbours fight the placement animation.
                LaunchedEffect(state.shortcuts, settledOrder) {
                    if (settledOrder != null && state.shortcuts == settledOrder) {
                        settledOrder = null
                    }
                }
                val effectiveShortcuts = settledOrder ?: state.shortcuts
                val ordered = effectiveShortcuts +
                    PlayerShortcut.entries.filterNot { it in effectiveShortcuts }
                ordered.forEachIndexed { position, shortcut ->
                    key(shortcut) {
                        val isSelected = shortcut in effectiveShortcuts
                        val draggable = isSelected && shortcut != PlayerShortcut.OPTIONS
                        val isDragging = draggedShortcut == shortcut
                        val shift = when {
                            draggedShortcut == null || isDragging -> 0f
                            previewIndex > dragStartIndex &&
                                position > dragStartIndex && position <= previewIndex -> -stepPx
                            previewIndex < dragStartIndex &&
                                position >= previewIndex && position < dragStartIndex -> stepPx
                            else -> 0f
                        }
                        // Only neighbours animate. The selected row tracks the finger
                        // directly without a second interpolation or index relayout.
                        val neighbourOffset by animateFloatAsState(
                            targetValue = shift,
                            animationSpec = if (draggedShortcut == null) snap() else
                                tween(180, easing = FastOutSlowInEasing),
                            label = "Player shortcut neighbour offset",
                        )
                        val highlight by animateColorAsState(
                            targetValue = if (isDragging) Color.White.copy(alpha = 0.16f) else Color.Transparent,
                            animationSpec = tween(150),
                            label = "Player shortcut drag highlight",
                        )
                        val lift by animateDpAsState(
                            targetValue = if (isDragging) 10.dp else 0.dp,
                            animationSpec = tween(150),
                            label = "Player shortcut drag elevation",
                        )
                        val scale by animateFloatAsState(
                            targetValue = if (isDragging) 1.025f else 1f,
                            animationSpec = tween(150),
                            label = "Player shortcut drag scale",
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .zIndex(if (isDragging) 2f else 0f)
                                .graphicsLayer {
                                    translationY = when {
                                        isDragging -> draggedOffsetPx
                                        draggedShortcut != null -> neighbourOffset
                                        else -> 0f // Snap displaced rows to their committed slots.
                                    }
                                    scaleX = scale
                                    scaleY = scale
                                    shadowElevation = lift.toPx()
                                    shape = liftShape
                                    clip = false
                                }
                                .background(highlight, liftShape)
                                .height(48.dp)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Drag anywhere in the label area; do not intercept the
                            // switch or the pinned Options row.
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .then(
                                        if (draggable) Modifier.pointerInput(shortcut, stepPx) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = {
                                                    val from = currentShortcuts.indexOf(shortcut)
                                                    if (from >= 0) {
                                                        dragStartIndex = from
                                                        previewIndex = from
                                                        draggedOffsetPx = 0f
                                                        draggedShortcut = shortcut
                                                    }
                                                },
                                                onDragCancel = {
                                                    draggedShortcut = null
                                                    dragStartIndex = -1
                                                    previewIndex = -1
                                                    draggedOffsetPx = 0f
                                                },
                                                onDragEnd = {
                                                    val from = dragStartIndex
                                                    val to = previewIndex
                                                    val start = currentShortcuts
                                                    if (draggedShortcut == shortcut &&
                                                        from >= 0 && to >= 0
                                                    ) {
                                                        // Land in the preview slot first, then
                                                        // publish the new order in one update.
                                                        // This avoids the offset-reset flicker.
                                                        settleScope.launch {
                                                            val landing = (to - from) * stepPx
                                                            val settle = Animatable(draggedOffsetPx)
                                                            settle.animateTo(
                                                                landing,
                                                                animationSpec = tween(205, easing = FastOutSlowInEasing),
                                                            ) { draggedOffsetPx = value }
                                                            var reordered = start
                                                            repeat(kotlin.math.abs(to - from)) {
                                                                val direction = if (to > from) 1 else -1
                                                                reordered = PlayerShortcutPolicy.move(
                                                                    reordered, shortcut, direction,
                                                                )
                                                            }
                                                            if (reordered != start) {
                                                                settledOrder = reordered
                                                            }
                                                            draggedShortcut = null
                                                            dragStartIndex = -1
                                                            previewIndex = -1
                                                            draggedOffsetPx = 0f
                                                            if (reordered != start) {
                                                                currentOnShortcutsChanged(reordered)
                                                            }
                                                        }
                                                    } else {
                                                        draggedShortcut = null
                                                        dragStartIndex = -1
                                                        previewIndex = -1
                                                        draggedOffsetPx = 0f
                                                    }
                                                },
                                                onDrag = { change, delta ->
                                                    change.consume()
                                                    if (draggedShortcut == shortcut && dragStartIndex >= 0) {
                                                        val lastIndex = (currentShortcuts.size - 2).coerceAtLeast(0)
                                                        val lower = -dragStartIndex * stepPx
                                                        val upper = (lastIndex - dragStartIndex) * stepPx
                                                        draggedOffsetPx = (draggedOffsetPx + delta.y)
                                                            .coerceIn(lower, upper)
                                                        previewIndex = PlayerShortcutPolicy.dragPreviewIndex(
                                                            dragStartIndex, previewIndex, draggedOffsetPx,
                                                            stepPx, lastIndex,
                                                        )
                                                    }
                                                },
                                            )
                                        } else Modifier,
                                    ),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = stringResource(
                                        when (shortcut) {
                                            PlayerShortcut.LOCK -> R.string.ui_lock
                                            PlayerShortcut.EPISODES -> R.string.ui_episodes
                                            PlayerShortcut.NEXT -> R.string.ui_next_episode
                                            PlayerShortcut.OPTIONS -> R.string.ui_options
                                            PlayerShortcut.SPEED -> R.string.ui_speed
                                            PlayerShortcut.CAST -> R.string.ui_cast
                                            PlayerShortcut.ASPECT -> R.string.ui_aspect
                                            PlayerShortcut.SKIP_OP_ED -> R.string.ui_skip_op_ed
                                            PlayerShortcut.AUDIO -> R.string.ui_audio_tracks
                                        },
                                    ),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                )
                            }
                            Switch(
                                checked = isSelected,
                                enabled = shortcut != PlayerShortcut.OPTIONS &&
                                    (isSelected || effectiveShortcuts.size < PlayerShortcutPolicy.MAX_COUNT),
                                onCheckedChange = { selected ->
                                    onShortcutsChanged(PlayerShortcutPolicy.toggle(effectiveShortcuts, shortcut, selected))
                                },
                                colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
                            )
                        }
                    }
                }
                PlayerOptionActionRow(
                    icon = Icons.Filled.Replay,
                    label = stringResource(R.string.ui_reset_shortcuts),
                    showChevron = false,
                    onClick = { onShortcutsChanged(PlayerShortcutPolicy.default) },
                )
            }
            PlayerOptionsPage.OTHER -> {
                PlayerOptionsSubpageHeader(
                    title = stringResource(R.string.ui_other_options),
                    onBack = { page = PlayerOptionsPage.MAIN },
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.History,
                    label = stringResource(R.string.ui_history),
                    showChevron = false,
                    onClick = onHistory,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.BookmarkBorder,
                    label = stringResource(R.string.ui_bookmarks),
                    enabled = !state.favoriteClipMode,
                    showChevron = false,
                    onClick = onMarkers,
                )
                PlayerOptionActionRow(
                    icon = Icons.Filled.Info,
                    label = stringResource(R.string.ui_information),
                    showChevron = false,
                    onClick = onInformation,
                )
            }
        }
    }
}

@Composable
private fun PlayerOptionEpisodeNavigationRow(
    canPrevious: Boolean,
    canNext: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerOptionNavigationAction(
            icon = Icons.Filled.SkipPrevious,
            label = stringResource(R.string.ui_previous),
            enabled = canPrevious,
            onClick = onPrevious,
            modifier = Modifier.weight(1f),
        )
        PlayerOptionNavigationAction(
            icon = Icons.Filled.SkipNext,
            label = stringResource(R.string.ui_next),
            enabled = canNext,
            onClick = onNext,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PlayerOptionNavigationAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alpha = if (enabled) 1f else 0.38f
    Row(
        modifier = modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = null,
                indication = ripple(color = Color.White),
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = alpha),
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = alpha),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PlayerOptionsSubpageHeader(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(
                interactionSource = null,
                indication = ripple(color = Color.White),
                onClick = onBack,
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.ArrowBack,
            contentDescription = stringResource(R.string.ui_back),
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PlayerOptionActionRow(
    icon: ImageVector,
    label: String,
    value: String? = null,
    trailing: String? = null,
    enabled: Boolean = true,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    val contentAlpha = if (enabled) 1f else 0.42f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clickable(
                interactionSource = null,
                indication = ripple(color = Color.White),
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = contentAlpha),
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = contentAlpha),
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val trailingText = value ?: trailing
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                color = Color(0xFFD0D0D0).copy(alpha = contentAlpha),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = Color(0xFFC8C8C8).copy(alpha = contentAlpha),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun PlayerOptionToggleRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    description: String = label,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .padding(horizontal = 14.dp, vertical = 2.dp)
            .semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedBorderColor = MaterialTheme.colorScheme.primary,
                uncheckedThumbColor = Color(0xFFBDBDBD),
                uncheckedTrackColor = Color(0xFF555555),
                uncheckedBorderColor = Color(0xFF777777),
            ),
            modifier = Modifier.semantics {
                this.contentDescription = description
            },
        )
    }
}
