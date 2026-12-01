package com.reianix.reianix_local.ui.shell

import com.reianix.reianix_local.ui.diagnostics.ReiAnixRenderPerformance
import com.reianix.reianix_local.ui.diagnostics.RenderPerformanceMode
import com.reianix.reianix_local.ui.diagnostics.AnimeCardRenderStyle
import com.reianix.reianix_local.ui.diagnostics.LocalAnimeCardRenderStyle

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.graphics.lerp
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
import kotlin.math.sqrt
import kotlin.math.ceil
import kotlin.math.min
import com.reianix.reianix_local.R
import com.reianix.reianix_local.BuildConfig
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import com.reianix.reianix_local.ui.theme.reiAnixScreenBackground
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

@Immutable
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
            val next = travel > 0f
            if (expanded != next) expanded = next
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
    navigationStyle: String = "classic",
    lightweightBar: Boolean = false,
    lightweightCards: Boolean = false,
    flatCards: Boolean = false,
    hideBarForComparison: Boolean = false,
) {
    val visible = showBottomNavigation && bottomDestinations.isNotEmpty()
    val capsules = visible && navigationStyle == "capsules"
    val floating = visible && navigationStyle != "classic" && !capsules
    val classic = visible && !floating && !capsules
    val showBar = floating && !hideBarForComparison
    val cardStyle = when {
        flatCards -> AnimeCardRenderStyle.FLAT
        lightweightCards -> AnimeCardRenderStyle.LIGHT
        else -> AnimeCardRenderStyle.ORIGINAL
    }
    val scroll = remember { FloatingNavScroll() }
    // Allocate and attach Haze only in the developer's original comparison.
    // Normal rendering never captures or reprocesses the scrolling viewport.
    val canBlur = showBar && !lightweightBar && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val backdrop = if (canBlur) remember { HazeState() } else null
    LaunchedEffect(selectedRoute, showBar) { scroll.clearScrollTravel() }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize()
                .then(if (backdrop != null) Modifier.hazeSource(backdrop) else Modifier)
                .then(if (showBar) Modifier.nestedScroll(scroll) else Modifier),
            containerColor = reiAnixScreenBackground(),
            contentColor = MaterialTheme.colorScheme.onBackground,
            bottomBar = {
                if (capsules) {
                    IndependentCapsuleNavigation(
                        selectedRoute, bottomDestinations, onBottomDestinationClick,
                        hidden = hideBarForComparison,
                    )
                } else if (classic && !hideBarForComparison) {
                    ClassicBottomNavigation(selectedRoute, bottomDestinations, onBottomDestinationClick)
                } else if (classic) {
                    // Keep the same viewport height during the no-bar comparison.
                    Box(Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp))
                }
            },
            contentWindowInsets = WindowInsets.safeDrawing.only(
                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
            ),
        ) { innerPadding ->
            CompositionLocalProvider(
                LocalFloatingNavClearance provides if (floating) 78.dp else 0.dp,
                LocalAnimeCardRenderStyle provides cardStyle,
            ) {
                navigationContent(innerPadding)
            }
        }
        if (showBar) {
            FloatingBottomNavigation(
                selectedRoute = selectedRoute,
                destinations = bottomDestinations,
                scroll = scroll,
                backdrop = backdrop,
                lightweight = lightweightBar,
                onDestinationClick = onBottomDestinationClick,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 14.dp),
            )
        }
        androidx.activity.compose.BackHandler(enabled = visible && hideBarForComparison) {
            ReiAnixRenderPerformance.select(RenderPerformanceMode.LIGHT)
        }
    }
}

/**
 * Separate tab surfaces, with no shared track or backdrop capture.
 * Reserve the same viewport even when hidden for performance comparison.
 */
@Composable
private fun IndependentCapsuleNavigation(
    selectedRoute: String?,
    destinations: List<ReiAnixBottomNavDestination>,
    onDestinationClick: (String) -> Unit,
    hidden: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val animate = ReiAnixMotionPolicy.systemAnimationsEnabled()
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (hidden) {
            Box(Modifier.widthIn(max = 480.dp).fillMaxWidth().height(64.dp))
        } else {
            Row(
                modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()
                    .height(64.dp).selectableGroup(),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEach { destination ->
                    val selected = destination.route == selectedRoute
                    val label = when (destination.route) {
                        "home" -> stringResource(R.string.nav_home)
                        "library" -> stringResource(R.string.nav_library)
                        "search" -> stringResource(R.string.nav_search)
                        "settings" -> stringResource(R.string.nav_settings)
                        else -> destination.label
                    }
                    val description = if (destination.contentDescription == destination.label) label else destination.contentDescription
                    val state = stringResource(if (selected) R.string.nav_selected else R.string.nav_not_selected)
                    val surface by animateColorAsState(
                        targetValue = if (selected) lerp(colors.surfaceContainerHighest, colors.primary, 0.22f)
                            else colors.surfaceContainerHighest,
                        animationSpec = if (animate) tween(160) else snap(),
                        label = "capsule-surface",
                    )
                    val border by animateColorAsState(
                        targetValue = if (selected) colors.primary.copy(alpha = 0.85f) else colors.outlineVariant,
                        animationSpec = if (animate) tween(160) else snap(),
                        label = "capsule-border",
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) colors.primary else colors.onSurfaceVariant,
                        animationSpec = if (animate) tween(160) else snap(),
                        label = "capsule-content",
                    )
                    val interaction = remember(destination.route) { MutableInteractionSource() }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight()
                            .clip(shape)
                            .background(surface)
                            .border(1.dp, border, shape)
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onDestinationClick(destination.route) },
                            )
                            .semantics {
                                contentDescription = description
                                stateDescription = state
                            }
                            .then(
                                if (BuildConfig.BUILD_TYPE == "benchmark" &&
                                    (destination.route == "home" || destination.route == "library")
                                ) Modifier.testTag("reianix-benchmark-${destination.route}-tab") else Modifier,
                            )
                            .padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp),
                        )
                        Text(
                            text = label,
                            color = tint,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClassicBottomNavigation(
    selectedRoute: String?,
    destinations: List<ReiAnixBottomNavDestination>,
    onDestinationClick: (String) -> Unit,
) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .height(64.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        destinations.forEach { destination ->
            val selected = destination.route == selectedRoute
            val label = when (destination.route) {
                "home" -> stringResource(R.string.nav_home)
                "library" -> stringResource(R.string.nav_library)
                "search" -> stringResource(R.string.nav_search)
                "settings" -> stringResource(R.string.nav_settings)
                else -> destination.label
            }
            val description = if (destination.contentDescription == destination.label) label else destination.contentDescription
            val state = stringResource(if (selected) R.string.nav_selected else R.string.nav_not_selected)
            val tint = if (selected) active else inactive
            val interaction = remember(destination.route) { MutableInteractionSource() }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight()
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        interactionSource = interaction,
                        indication = null,
                        onClick = { onDestinationClick(destination.route) },
                    )
                    .semantics {
                        contentDescription = description
                        stateDescription = state
                    }
                    .then(
                        if (BuildConfig.BUILD_TYPE == "benchmark" &&
                            (destination.route == "home" || destination.route == "library")
                        ) Modifier.testTag("reianix-benchmark-${destination.route}-tab") else Modifier,
                    )
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
            ) {
                Icon(
                    imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(24.dp),
                )
                Text(
                    text = label,
                    color = tint,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {},
                )
            }
        }
    }
}

/**
 * Each channel keeps its own momentum. Integrate in bounded substeps so the
 * response stays consistent at 60/90/120 Hz and after a dropped frame.
 */
private class NavElasticChannel(initial: Float, private val stiffness: Float, dampingRatio: Float) {
    var value = initial
        private set
    var speed = 0f
        private set
    private val damping = 2f * dampingRatio * sqrt(stiffness)

    fun settle(target: Float) {
        value = target
        speed = 0f
    }

    fun tick(target: Float, elapsed: Float) {
        if (atRest(target) || elapsed <= 0f) return
        val steps = ceil(elapsed / 0.004f).toInt().coerceAtLeast(1)
        val dt = elapsed / steps
        repeat(steps) {
            speed += ((target - value) * stiffness - damping * speed) * dt
            value += speed * dt
        }
        if (abs(value - target) < 0.0005f && abs(speed) < 0.005f) settle(target)
    }

    fun atRest(target: Float) = value == target && speed == 0f
}

private data class FloatingIndicatorFrame(
    val index: Float,
    val widthScale: Float = 1f,
    val heightScale: Float = 1f,
    val contentScale: Float = 1f,
    val barScale: Float = 1f,
    val barShift: Float = 0f,
    val glow: Float = 0f,
    val touchX: Float = 0.5f,
    val touchY: Float = 0.5f,
)

/** One frame drives every visual layer; only input/route changes start motion. */
private class FloatingIndicatorMotion(initialIndex: Int, private val count: Int, private val lightweight: Boolean = false) {
    private val center = NavElasticChannel(initialIndex.toFloat(), 1000f, 1f)
    private val width = NavElasticChannel(1f, 250f, 0.6f)
    private val height = NavElasticChannel(1f, 250f, 0.7f)
    private val content = NavElasticChannel(1f, 1000f, 1f)
    private val track = NavElasticChannel(1f, 267f, 0.61f)
    private val shift = NavElasticChannel(0f, 267f, 0.61f)
    private val light = NavElasticChannel(0f, 267f, 0.61f)
    private val momentum = NavElasticChannel(0f, 300f, 0.5f)
    private var destination = initialIndex.toFloat()
    private var held = false
    private var releasing = false
    private var releaseAge = 0f
    private var shiftTarget = 0f
    private var x = 0.5f
    private var y = 0.5f
    var running by mutableStateOf(false)
        private set
    var frame by mutableStateOf(FloatingIndicatorFrame(initialIndex.toFloat()))
        private set
    // Production renders only the center. Reading this primitive during draw
    // avoids allocating a full elastic frame for each animation tick.
    var lightIndex by mutableFloatStateOf(initialIndex.toFloat())
        private set

    fun begin(index: Int, touchX: Float, touchY: Float, animate: Boolean) {
        destination = index.toFloat()
        held = true
        releasing = false
        releaseAge = 0f
        x = touchX.coerceIn(0f, 1f)
        y = touchY.coerceIn(0f, 1f)
        if (animate) running = !lightweight || !center.atRest(destination) else immediate(index)
    }

    fun move(index: Float, touchX: Float, touchY: Float, vertical: Float, animate: Boolean) {
        destination = index.coerceIn(0f, (count - 1).toFloat())
        x = touchX.coerceIn(0f, 1f)
        y = touchY.coerceIn(0f, 1f)
        shiftTarget = (vertical * 0.12f).coerceIn(-0.12f, 0.12f)
        if (animate) running = !lightweight || !center.atRest(destination) else immediate(destination.roundToInt())
    }

    fun release(index: Int, animate: Boolean) {
        destination = index.coerceIn(0, count - 1).toFloat()
        held = false
        releasing = true
        releaseAge = 0f
        shiftTarget = 0f
        if (animate) running = !lightweight || !center.atRest(destination) else immediate(index)
    }

    fun select(index: Int, animate: Boolean) {
        if (index < 0 || held) return
        if (!animate) {
            immediate(index)
        } else if (destination != index.toFloat()) {
            destination = index.toFloat()
            releasing = false
            running = true
        }
    }

    private fun immediate(index: Int) {
        destination = index.coerceIn(0, count - 1).toFloat()
        center.settle(destination)
        width.settle(1f)
        height.settle(1f)
        content.settle(1f)
        track.settle(1f)
        shift.settle(0f)
        light.settle(0f)
        momentum.settle(0f)
        if (lightweight) lightIndex = destination else frame = FloatingIndicatorFrame(destination)
        running = false
    }

    fun advance(elapsed: Float) {
        val dt = elapsed.coerceIn(0f, 0.064f)
        center.tick(destination, dt)
        if (lightweight) {
            // Only the pill position animates. No elastic shape, glow, scale or
            // frame loop while a stationary finger holds the bar.
            lightIndex = center.value.coerceIn(0f, (count - 1).toFloat())
            running = !center.atRest(destination)
            return
        }
        if (releasing) {
            releaseAge += dt
            // A quick tap must still produce the expansion before settling.
            if (releaseAge >= 0.07f && abs(center.value - destination) < 0.075f) releasing = false
        }
        val elastic = held || releasing
        val shape = if (elastic) 1.30f else 1f
        val icon = if (elastic) 1.20f else 1f
        val bar = if (held) 1.025f else 1f
        val shine = if (held || (releasing && releaseAge < 0.09f)) 1f else 0f
        width.tick(shape, dt)
        height.tick(shape, dt)
        content.tick(icon, dt)
        track.tick(bar, dt)
        shift.tick(shiftTarget, dt)
        light.tick(shine, dt)
        momentum.tick(if (elastic) abs(center.speed) / count.coerceAtLeast(1) else 0f, dt)
        val stretch = (momentum.value * 0.035f).coerceIn(0f, 0.18f)
        frame = FloatingIndicatorFrame(
            index = center.value.coerceIn(0f, (count - 1).toFloat()),
            widthScale = (width.value + stretch).coerceIn(0.85f, 1.55f),
            heightScale = (height.value - stretch * 0.25f).coerceIn(0.85f, 1.45f),
            contentScale = content.value.coerceIn(0.95f, 1.25f),
            barScale = track.value.coerceIn(0.99f, 1.04f),
            barShift = shift.value,
            glow = light.value.coerceIn(0f, 1f),
            touchX = x,
            touchY = y,
        )
        running = elastic || !center.atRest(destination) || !width.atRest(1f) ||
            !height.atRest(1f) || !content.atRest(1f) || !track.atRest(1f) ||
            !shift.atRest(0f) || !light.atRest(0f) || !momentum.atRest(0f)
    }
}

private fun DrawScope.updateFloatingIndicatorPath(path: Path, frame: FloatingIndicatorFrame, count: Int, rtl: Boolean) {
    val inset = 4.dp.toPx()
    val tab = ((size.width - inset * 2f) / count).coerceAtLeast(0f)
    val innerHeight = (size.height - inset * 2f).coerceAtLeast(0f)
    val physical = if (rtl) count - 1f - frame.index else frame.index
    val cx = inset + tab * (physical + 0.5f)
    val cy = size.height / 2f
    val halfW = tab * frame.widthScale / 2f
    val halfH = innerHeight * frame.heightScale / 2f
    val radius = min(tab, innerHeight) / 2f
    path.apply {
        rewind()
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
private fun FloatingNavFrameClock(motion: FloatingIndicatorMotion, animate: Boolean) {
    // Observe running only in this tiny scope, not the layout or the tabs.
    val running = motion.running
    LaunchedEffect(motion, running, animate) {
        if (!running || !animate) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (motion.running) {
            withFrameNanos { now ->
                motion.advance((now - last) / 1_000_000_000f)
                last = now
            }
        }
    }
}

@Composable
private fun FloatingBottomNavigation(
    selectedRoute: String?,
    destinations: List<ReiAnixBottomNavDestination>,
    scroll: FloatingNavScroll,
    backdrop: HazeState?,
    onDestinationClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    lightweight: Boolean = false,
) {
    // Only this restart scope reads the scroll state. Scaffold/NavHost do not
    // recompose when the library collapses or expands the floating bar.
    val expanded = scroll.expanded
    val animate = ReiAnixMotionPolicy.systemAnimationsEnabled()
    val fraction = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (animate && !lightweight) tween(300, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)) else snap(),
        label = "floating-nav-labels",
    )
    val selectedIndex = destinations.indexOfFirst { it.route == selectedRoute }
    val count = destinations.size
    val motion = remember(count, lightweight) { FloatingIndicatorMotion(selectedIndex.coerceAtLeast(0), count, lightweight) }
    val currentDestinations by rememberUpdatedState(destinations)
    val currentClick by rememberUpdatedState(onDestinationClick)
    val currentSelected by rememberUpdatedState(selectedIndex)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    LaunchedEffect(selectedIndex, animate) { motion.select(selectedIndex, animate) }
    FloatingNavFrameClock(motion, animate)

    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val surface = if (light) MaterialTheme.colorScheme.surface else Color(0xFF1C1C1E)
    // Keep the diagnostic reference unchanged; refine only the production glass tint.
    val lightweightSurface = if (light) surface else Color(0xFF131313)
    val active = MaterialTheme.colorScheme.primary
    val inactive = if (light) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF969CA3)
    val lightweightInactive = if (light) inactive else Color(0xFFCCCCCC)
    val edge = if (light) Color.Black else Color.White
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
        modifier = modifier.fillMaxWidth().then(if (lightweight) {
            // The production bar has always snapped between its two sizes.
            // Use ordinary fixed constraints instead of animated layout nodes.
            Modifier.padding(horizontal = if (expanded) 28.dp else 58.dp)
        } else Modifier.layout { measurable, constraints ->
            val inset = (58.dp - 30.dp * fraction.value).roundToPx()
            val horizontal = inset * 2
            val child = measurable.measure(Constraints(
                minWidth = (constraints.minWidth - horizontal).coerceAtLeast(0),
                maxWidth = if (constraints.hasBoundedWidth) (constraints.maxWidth - horizontal).coerceAtLeast(0)
                    else Constraints.Infinity,
                minHeight = constraints.minHeight,
                maxHeight = constraints.maxHeight,
            ))
            layout(constraints.constrainWidth(child.width + horizontal), child.height) {
                child.placeRelative(inset, 0)
            }
        }),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().then(if (lightweight) {
                Modifier.height(if (expanded) 64.dp else 48.dp)
            } else Modifier.layout { measurable, constraints ->
                val height = constraints.constrainHeight((48.dp + 16.dp * fraction.value).roundToPx())
                val child = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(child.width, child.height) { child.placeRelative(0, 0) }
            })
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
            if (lightweight) {
                // One small background drawing node. Cache geometry and colors;
                // the indicator is a native round-rect, not a rebuilt Path.
                Box(
                    Modifier.matchParentSize()
                        .background(lightweightSurface.copy(alpha = 0.75f), CircleShape)
                        .border(0.5.dp, edge.copy(alpha = 0.10f), CircleShape)
                        .drawWithCache {
                            val inset = 4.dp.toPx()
                            val tab = ((size.width - inset * 2f) / count).coerceAtLeast(0f)
                            val innerHeight = (size.height - inset * 2f).coerceAtLeast(0f)
                            val dimensions = Size(tab, innerHeight)
                            val radius = CornerRadius(min(tab, innerHeight) / 2f)
                            val fill = active.copy(alpha = 0.12f)
                            val outline = active.copy(alpha = 0.08f)
                            val stroke = Stroke(0.5.dp.toPx())
                            onDrawBehind {
                                if (selectedIndex >= 0 && tab > 0f && innerHeight > 0f) {
                                    val index = motion.lightIndex
                                    val physical = if (rtl) count - 1f - index else index
                                    val position = Offset(inset + tab * physical, inset)
                                    drawRoundRect(fill, position, dimensions, radius)
                                    drawRoundRect(outline, position, dimensions, radius, style = stroke)
                                }
                            }
                        },
                ) {
                    // Reuse the visual tabs as the actual touch/accessibility
                    // targets. A single retained display list isolates labels
                    // and icons from the moving indicator's draw invalidations.
                    FloatingNavLightRow(
                        destinations, labels, expanded, selectedIndex, active, lightweightInactive,
                        motion, rtl, animate, onDestinationClick,
                    )
                }
            } else Box(
                Modifier.matchParentSize()
                    .graphicsLayer {
                        val frame = motion.frame
                        scaleX = frame.barScale
                        scaleY = frame.barScale
                        transformOrigin = TransformOrigin(frame.touchX, 0.5f)
                        translationY = frame.barShift * size.height
                    }
                    .shadow(4.dp, CircleShape, clip = false)
                    .clip(CircleShape),
            ) {
                Box(
                    Modifier.matchParentSize()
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
                Box(Modifier.matchParentSize().clearAndSetSemantics {}.drawWithCache {
                    val pill = Path()
                    onDrawWithContent {
                        if (selectedIndex >= 0) {
                            updateFloatingIndicatorPath(pill, motion.frame, count, rtl)
                            clipPath(pill, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
                        } else drawContent()
                    }
                }) {
                    FloatingNavVisualRow(destinations, labels, fraction, inactive, false, motion)
                }
                if (selectedIndex >= 0) {
                    Box(Modifier.matchParentSize().clearAndSetSemantics {}.drawWithCache {
                        val pill = Path()
                        val border = Stroke(0.75.dp.toPx())
                        onDrawWithContent {
                            val frame = motion.frame
                            updateFloatingIndicatorPath(pill, frame, count, rtl)
                            clipPath(pill) {
                                drawRect(active.copy(alpha = 0.15f))
                                floatingNavGlow(frame, active, 0.18f)
                                this@onDrawWithContent.drawContent()
                            }
                            drawPath(pill, brush = Brush.verticalGradient(listOf(
                                active.copy(alpha = 0.32f + frame.glow * 0.20f),
                                active.copy(alpha = 0.04f),
                            )), style = border)
                        }
                    }) {
                        FloatingNavVisualRow(destinations, labels, fraction, active, true, motion)
                    }
                }
            }
            // Only the original developer comparison needs separate targets.
            // The production row already supplies its own accessible tabs.
            if (!lightweight) Row(Modifier.matchParentSize().padding(horizontal = 4.dp).selectableGroup()) {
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
                    }.then(
                        if (BuildConfig.BUILD_TYPE == "benchmark" &&
                            (destination.route == "home" || destination.route == "library")
                        ) Modifier.testTag("reianix-benchmark-${destination.route}-tab") else Modifier,
                    ))
                }
            }
        }
    }
}

@Composable
private fun FloatingNavLightRow(
    destinations: List<ReiAnixBottomNavDestination>,
    labels: List<String>,
    expanded: Boolean,
    selectedIndex: Int,
    activeTint: Color,
    inactiveTint: Color,
    motion: FloatingIndicatorMotion,
    rtl: Boolean,
    animate: Boolean,
    onDestinationClick: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxSize().graphicsLayer().padding(horizontal = 4.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        destinations.forEachIndexed { index, destination ->
            val selected = index == selectedIndex
            val tint = if (selected) activeTint else inactiveTint
            val label = labels[index]
            val description = if (destination.contentDescription == destination.label) label else destination.contentDescription
            val state = stringResource(if (selected) R.string.nav_selected else R.string.nav_not_selected)
            val interaction = remember(destination.route) { MutableInteractionSource() }
            Box(
                Modifier.weight(1f).fillMaxHeight().selectable(
                    selected = selected,
                    role = Role.Tab,
                    interactionSource = interaction,
                    indication = null,
                    onClick = {
                        motion.begin(index, (if (rtl) destinations.size - index - 0.5f else index + 0.5f) / destinations.size, 0.5f, animate)
                        motion.release(index, animate)
                        onDestinationClick(destination.route)
                    },
                ).semantics {
                    contentDescription = description
                    stateDescription = state
                }.then(
                    if (BuildConfig.BUILD_TYPE == "benchmark" &&
                        (destination.route == "home" || destination.route == "library")
                    ) Modifier.testTag("reianix-benchmark-${destination.route}-tab") else Modifier,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(28.dp),
                    )
                    if (expanded) {
                        Text(
                            text = label,
                            color = tint,
                            fontSize = 13.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).clearAndSetSemantics {},
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingNavVisualRow(
    destinations: List<ReiAnixBottomNavDestination>,
    labels: List<String>,
    fraction: State<Float>,
    tint: Color,
    active: Boolean,
    motion: FloatingIndicatorMotion,
) {
    val showLabels by remember(fraction) { derivedStateOf { fraction.value > 0f } }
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
                        modifier = Modifier.size(28.dp).graphicsLayer { translationY = 2.dp.toPx() * fraction.value },
                    )
                    if (showLabels) {
                        Box(Modifier.layout { measurable, constraints ->
                            val height = constraints.constrainHeight((16.dp * fraction.value).roundToPx())
                            val child = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                            layout(child.width, child.height) { child.placeRelative(0, 0) }
                        }.fillMaxWidth().clipToBounds().graphicsLayer { alpha = fraction.value }) {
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
