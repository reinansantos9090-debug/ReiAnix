package com.reianix.reianix_local.ui.shell

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlin.math.abs
import kotlin.math.min
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

data class ReiAnixBottomNavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector = selectedIcon,
    val contentDescription: String = label,
)

/** Horizontal cutout clearance for the shared viewport. */
internal fun reiAnixAppContentInsets(safeInsets: WindowInsets): WindowInsets =
    safeInsets.only(WindowInsetsSides.Horizontal)

/** Stable end-of-list clearance; the floating bar never resizes the NavHost. */
internal val LocalFloatingNavClearance = staticCompositionLocalOf { 0.dp }

private class FloatingNavScroll : NestedScrollConnection {
    var expanded by mutableStateOf(true)
        private set
    private var travel = 0f

    // Switching destinations clears residual scroll distance, not the bar state.
    fun clearScrollTravel() {
        travel = 0f
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        val y = available.y
        if (y == 0f) return Offset.Zero
        if ((y < 0f && travel > 0f) || (y > 0f && travel < 0f)) travel = 0f
        travel += y
        if (travel <= -60f || travel >= 60f) {
            expanded = travel > 0f
            travel = 0f
        }
        return Offset.Zero
    }
}

@Composable
fun ReiAnixAppShell(
    selectedRoute: String?,
    bottomDestinations: List<ReiAnixBottomNavDestination>,
    onBottomDestinationClick: (String) -> Unit,
    navigationContent: @Composable (PaddingValues) -> Unit,
    modifier: Modifier = Modifier,
    showBottomNavigation: Boolean = true,
) {
    val visible = showBottomNavigation && bottomDestinations.isNotEmpty()
    val scroll = remember { FloatingNavScroll() }
    val backdrop = remember { HazeState() }
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    LaunchedEffect(selectedRoute, visible) { scroll.clearScrollTravel() }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize()
                .then(if (visible && canBlur) Modifier.hazeSource(backdrop) else Modifier)
                .then(if (visible) Modifier.nestedScroll(scroll) else Modifier),
            containerColor = reiAnixScreenBackground(),
            contentColor = MaterialTheme.colorScheme.onBackground,
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
            ),
        ) { innerPadding ->
            CompositionLocalProvider(LocalFloatingNavClearance provides if (visible) 78.dp else 0.dp) {
                navigationContent(innerPadding)
            }
        }
        if (visible) {
            FloatingBottomNavigation(
                selectedRoute = selectedRoute,
                destinations = bottomDestinations,
                expanded = scroll.expanded,
                backdrop = if (canBlur) backdrop else null,
                onDestinationClick = onBottomDestinationClick,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
            )
        }
    }
}

private fun DrawScope.floatingIndicatorPath(frame: FloatingIndicatorFrame, count: Int, rtl: Boolean): Path {
    val inset = 4.dp.toPx()
    val tab = ((size.width - inset * 2f) / count).coerceAtLeast(0f)
    val innerHeight = (size.height - inset * 2f).coerceAtLeast(0f)
    val physical = if (rtl) count - 1f - frame.index else frame.index
    val cx = inset + tab * (physical + 0.5f)
    val cy = size.height / 2f
    val halfW = tab * frame.widthScale / 2f
    val halfH = innerHeight * frame.heightScale / 2f
    val radius = min(tab, innerHeight) / 2f
    return Path().apply {
        addRoundRect(RoundRect(
            left = cx - halfW,
            top = cy - halfH,
            right = cx + halfW,
            bottom = cy + halfH,
            cornerRadius = CornerRadius(radius * frame.widthScale, radius * frame.heightScale),
        ))
    }
}

private fun DrawScope.floatingNavGlow(frame: FloatingIndicatorFrame, color: Color, strength: Float) {
    if (frame.glow <= 0.001f || size.width <= 0f || size.height <= 0f) return
    val opacity = frame.glow * strength
    drawRect(brush = Brush.radialGradient(
        colors = listOf(color.copy(alpha = opacity), color.copy(alpha = opacity * 0.4f), color.copy(alpha = 0f)),
        center = Offset(frame.touchX * size.width, frame.touchY * size.height),
        radius = 300.dp.toPx(),
    ))
}

@Composable
private fun FloatingBottomNavigation(
    selectedRoute: String?,
    destinations: List<ReiAnixBottomNavDestination>,
    expanded: Boolean,
    backdrop: HazeState?,
    onDestinationClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val animate = ReiAnixMotionPolicy.systemAnimationsEnabled()
    val fraction by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (animate) tween(com.reianix.reianix_local.ui.motion.ReiAnixMotionTokens.PANEL_ENTER, easing = com.reianix.reianix_local.ui.motion.ReiAnixMotionTokens.standard) else snap(),
        label = "floating-nav-labels",
    )
    val selectedIndex = destinations.indexOfFirst { it.route == selectedRoute }
    val count = destinations.size
    val motion = remember(count) { FloatingIndicatorMotion(selectedIndex.coerceAtLeast(0), count) }
    val currentDestinations by rememberUpdatedState(destinations)
    val currentClick by rememberUpdatedState(onDestinationClick)
    val currentSelected by rememberUpdatedState(selectedIndex)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    LaunchedEffect(selectedIndex, animate) { motion.select(selectedIndex, animate) }
    LaunchedEffect(motion, motion.running, animate) {
        if (!motion.running || !animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (motion.running) {
            withFrameNanos { now ->
                motion.advance((now - last) / 1_000_000_000f)
                last = now
            }
        }
    }

    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val surface = if (light) MaterialTheme.colorScheme.surface else Color(0xFF1C1C1E)
    val active = MaterialTheme.colorScheme.primary
    val inactive = if (light) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF969CA3)
    val edge = if (light) Color.Black else Color.White
    val trackHeight = 48.dp + 16.dp * fraction
    val sideInset = 58.dp - 30.dp * fraction
    val labels = destinations.map { destination ->
        when (destination.route) {
            "home" -> stringResource(R.string.nav_home)
            "library" -> stringResource(R.string.nav_library)
            "search" -> stringResource(R.string.nav_search)
            "settings" -> stringResource(R.string.nav_settings)
            else -> destination.label
        }
    }

    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = sideInset),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().height(trackHeight)
                .pointerInput(motion, count, rtl, animate) {
                    fun indexAt(x: Float): Float {
                        val inset = 4.dp.toPx()
                        val step = ((size.width - 2 * inset) / count).coerceAtLeast(1f)
                        val visual = (x - inset) / step - 0.5f
                        return (if (rtl) count - 1 - visual else visual).coerceIn(0f, (count - 1).toFloat())
                    }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val start = indexAt(down.position.x).roundToInt()
                        var target = start
                        var completed = false
                        motion.begin(start, down.position.x / size.width.coerceAtLeast(1),
                            down.position.y / size.height.coerceAtLeast(1), animate)
                        down.consume()
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (event.changes.count { it.pressed } > 1) break
                                if (abs(change.position.x - down.position.x) > viewConfiguration.touchSlop ||
                                    target != start) {
                                    val index = indexAt(change.position.x)
                                    target = index.roundToInt()
                                    motion.move(index, change.position.x / size.width.coerceAtLeast(1),
                                        change.position.y / size.height.coerceAtLeast(1),
                                        (change.position.y - down.position.y) / size.height.coerceAtLeast(1), animate)
                                } else if (abs(change.position.y - down.position.y) > viewConfiguration.touchSlop) {
                                    motion.move(start.toFloat(), change.position.x / size.width.coerceAtLeast(1),
                                        change.position.y / size.height.coerceAtLeast(1),
                                        (change.position.y - down.position.y) / size.height.coerceAtLeast(1), animate)
                                }
                                change.consume()
                                if (!change.pressed) {
                                    motion.release(target, animate)
                                    completed = true
                                    currentDestinations.getOrNull(target)?.let { currentClick(it.route) }
                                    break
                                }
                            }
                        } finally {
                            if (!completed) motion.release(currentSelected.coerceAtLeast(0), animate)
                        }
                    }
                }
                .semantics { isTraversalGroup = true },
        ) {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        val frame = motion.frame
                        scaleX = frame.barScale * frame.barWidthScale
                        scaleY = frame.barScale
                        transformOrigin = TransformOrigin(frame.touchX, 0.5f)
                        translationY = frame.barShift * size.height
                        translationX = frame.panelShift * size.width
                    }
                    .shadow(4.dp, CircleShape, clip = false)
                    .clip(CircleShape),
            ) {
                Box(
                    Modifier.matchParentSize()
                        .reiAnixGlassRefraction(backdrop != null)
                        .then(if (backdrop != null) Modifier.hazeEffect(state = backdrop) {
                            blurRadius = 24.dp
                            backgroundColor = surface
                            tints = listOf(HazeTint(Color.Transparent))
                            noiseFactor = 0f
                        } else Modifier)
                        .background(surface.copy(alpha = if (backdrop != null) 0.55f else 0.82f))
                        .border(0.75.dp, Brush.verticalGradient(listOf(edge.copy(alpha = 0.27f), edge.copy(alpha = 0.02f))), CircleShape)
                        .drawWithContent {
                            drawContent()
                            floatingNavGlow(motion.frame, active, 0.15f)
                        },
                )
                // Both rows are rendered with a single shared moving mask:
                // selected color appears only inside the actual glass pill.
                Box(Modifier.matchParentSize().clearAndSetSemantics {}.drawWithContent {
                    if (selectedIndex >= 0) {
                        clipPath(floatingIndicatorPath(motion.frame, count, rtl), ClipOp.Difference) {
                            this@drawWithContent.drawContent()
                        }
                    } else drawContent()
                }) {
                    FloatingNavVisualRow(destinations, labels, fraction, inactive, false, motion)
                }
                if (selectedIndex >= 0) {
                    Box(Modifier.matchParentSize().clearAndSetSemantics {}.drawWithContent {
                        val frame = motion.frame
                        val pill = floatingIndicatorPath(frame, count, rtl)
                        clipPath(pill) {
                            drawRect(active.copy(alpha = 0.15f))
                            floatingNavGlow(frame, active, 0.18f)
                            this@drawWithContent.drawContent()
                        }
                        drawPath(pill, brush = Brush.verticalGradient(listOf(
                            active.copy(alpha = 0.32f + frame.glow * 0.20f),
                            active.copy(alpha = 0.04f),
                        )), style = Stroke(0.75.dp.toPx()))
                    }) {
                        FloatingNavVisualRow(destinations, labels, fraction, active, true, motion)
                    }
                }
            }
            // Real tab targets remain accessible, keyboard-focusable and in
            // their original order; the drawing layers expose no duplicate nodes.
            Row(Modifier.matchParentSize().padding(horizontal = 4.dp).selectableGroup()) {
                destinations.forEachIndexed { index, destination ->
                    val selected = index == selectedIndex
                    val description = if (destination.contentDescription == destination.label) labels[index] else destination.contentDescription
                    val state = stringResource(if (selected) R.string.nav_selected else R.string.nav_not_selected)
                    val interaction = remember(destination.route) { MutableInteractionSource() }
                    Box(Modifier.weight(1f).fillMaxHeight().selectable(
                        selected = selected,
                        role = Role.Tab,
                        interactionSource = interaction,
                        indication = null,
                        onClick = {
                            motion.begin(index, (if (rtl) count - index - 0.5f else index + 0.5f) / count, 0.5f, animate)
                            motion.release(index, animate)
                            onDestinationClick(destination.route)
                        },
                    ).semantics {
                        contentDescription = description
                        stateDescription = state
                    })
                }
            }
        }
    }
}

@Composable
private fun FloatingNavVisualRow(
    destinations: List<ReiAnixBottomNavDestination>,
    labels: List<String>,
    fraction: Float,
    tint: Color,
    active: Boolean,
    motion: FloatingIndicatorMotion,
) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        destinations.forEachIndexed { index, destination ->
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Column(
                    Modifier.graphicsLayer {
                        val frame = motion.frame
                        val coverage = (1f - abs(frame.index - index)).coerceIn(0f, 1f)
                        val scale = if (active) 1f + (frame.contentScale - 1f) * coverage else 1f
                        scaleX = scale
                        scaleY = scale
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = if (active) destination.selectedIcon else destination.unselectedIcon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(28.dp).graphicsLayer { translationY = 2.dp.toPx() * fraction },
                    )
                    if (fraction > 0f) {
                        Box(Modifier.height(16.dp * fraction).fillMaxWidth().clipToBounds()
                            .graphicsLayer { alpha = fraction }) {
                            Text(
                                text = labels[index],
                                color = tint,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
