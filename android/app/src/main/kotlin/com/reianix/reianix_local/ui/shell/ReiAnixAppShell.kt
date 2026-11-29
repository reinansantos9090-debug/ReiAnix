package com.reianix.reianix_local.ui.shell

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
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

    fun reset() {
        expanded = true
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
    LaunchedEffect(selectedRoute, visible) { scroll.reset() }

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

@Composable
private fun FloatingBottomNavigation(
    selectedRoute: String?,
    destinations: List<ReiAnixBottomNavDestination>,
    expanded: Boolean,
    backdrop: HazeState?,
    onDestinationClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = ReiAnixMotionPolicy.systemAnimationsEnabled()
    val fraction by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (motion) tween(300, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)) else snap(),
        label = "floating-nav-labels",
    )
    val selectedIndex = destinations.indexOfFirst { it.route == selectedRoute }
    var dragIndex by remember(selectedRoute, destinations.size) { mutableStateOf<Float?>(null) }
    val currentDestinations by rememberUpdatedState(destinations)
    val currentClick by rememberUpdatedState(onDestinationClick)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val position by animateFloatAsState(
        targetValue = dragIndex ?: selectedIndex.coerceAtLeast(0).toFloat(),
        animationSpec = if (motion && dragIndex == null) spring(dampingRatio = 0.82f, stiffness = 450f) else snap(),
        label = "floating-nav-selection",
    )
    val light = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val surface = if (light) MaterialTheme.colorScheme.surface else Color(0xFF1C1C1E)
    val active = MaterialTheme.colorScheme.primary
    val inactive = if (light) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFF969CA3)
    val edge = if (light) Color.Black else Color.White
    val trackHeight = 48.dp + 16.dp * fraction
    val sideInset = 58.dp - 30.dp * fraction

    Box(
        modifier = modifier.fillMaxWidth().padding(horizontal = sideInset),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = 400.dp)
                .fillMaxWidth()
                .height(trackHeight)
                .shadow(4.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .then(if (backdrop != null) Modifier.hazeEffect(state = backdrop) {
                    blurRadius = 24.dp
                    backgroundColor = surface
                    tints = listOf(HazeTint(Color.Transparent))
                    noiseFactor = 0f
                } else Modifier)
                .background(surface.copy(alpha = if (backdrop != null) 0.55f else 0.82f))
                .border(
                    0.75.dp,
                    Brush.verticalGradient(listOf(edge.copy(alpha = 0.27f), edge.copy(alpha = 0.02f))),
                    CircleShape,
                )
                .pointerInput(destinations.size, rtl) {
                    fun indexAt(x: Float): Float {
                        val padding = 4.dp.toPx()
                        val step = ((size.width - 2 * padding) / currentDestinations.size).coerceAtLeast(1f)
                        val physical = (x - padding) / step - 0.5f
                        val logical = if (rtl) currentDestinations.lastIndex - physical else physical
                        return logical.coerceIn(0f, currentDestinations.lastIndex.toFloat())
                    }
                    detectHorizontalDragGestures(
                        onDragStart = { dragIndex = indexAt(it.x) },
                        onHorizontalDrag = { change, _ -> dragIndex = indexAt(change.position.x) },
                        onDragCancel = { dragIndex = null },
                        onDragEnd = {
                            val target = dragIndex?.roundToInt()
                            dragIndex = null
                            target?.let { currentDestinations.getOrNull(it)?.route?.let(currentClick) }
                        },
                    )
                }
                .semantics { isTraversalGroup = true },
        ) {
            val tabWidth = (maxWidth - 8.dp) / destinations.size
            if (selectedIndex >= 0) {
                Box(
                    Modifier.align(Alignment.CenterStart)
                        .offset(x = 4.dp + tabWidth * position.coerceIn(0f, destinations.lastIndex.toFloat()))
                        .width(tabWidth)
                        .height(trackHeight - 8.dp)
                        .clip(CircleShape)
                        .background(active.copy(alpha = 0.15f))
                        .border(
                            0.75.dp,
                            Brush.verticalGradient(listOf(active.copy(alpha = 0.32f), active.copy(alpha = 0.04f))),
                            CircleShape,
                        ),
                )
            }
            Row(
                Modifier.fillMaxSize().padding(horizontal = 4.dp).selectableGroup(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                destinations.forEachIndexed { index, destination ->
                    val selected = selectedRoute == destination.route
                    val highlighted = (dragIndex?.roundToInt() ?: selectedIndex) == index
                    val label = when (destination.route) {
                        "home" -> stringResource(R.string.nav_home)
                        "library" -> stringResource(R.string.nav_library)
                        "search" -> stringResource(R.string.nav_search)
                        "settings" -> stringResource(R.string.nav_settings)
                        else -> destination.label
                    }
                    val description = if (destination.contentDescription == destination.label) label else destination.contentDescription
                    val state = stringResource(if (selected) R.string.nav_selected else R.string.nav_not_selected)
                    val tint = if (highlighted) active else inactive
                    Box(
                        Modifier.weight(1f).fillMaxHeight()
                            .clip(CircleShape)
                            .selectable(selected = selected, role = Role.Tab, onClick = { onDestinationClick(destination.route) })
                            .semantics {
                                contentDescription = description
                                stateDescription = state
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = if (highlighted) destination.selectedIcon else destination.unselectedIcon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(28.dp).graphicsLayer { translationY = 2.dp.toPx() * fraction },
                            )
                            if (fraction > 0f) {
                                Box(Modifier.height(16.dp * fraction).fillMaxWidth().clipToBounds()
                                    .graphicsLayer { alpha = fraction }.clearAndSetSemantics {}) {
                                    Text(
                                        text = label,
                                        color = tint,
                                        fontSize = 13.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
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
    }
}
