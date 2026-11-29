@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.reianix.reianix_local.ui.motion

import android.animation.ValueAnimator
import android.os.Build
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Reads the Android system animator setting for accessibility.
 *
 * This is intentionally not a ReiAnix user preference and contains no product
 * or domain state. When system animations are disabled, small visual transitions
 * switch to their immediate equivalents instead of introducing a second motion
 * configuration.
 */
object ReiAnixMotionPolicy {
    fun systemAnimationsEnabled(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ValueAnimator.areAnimatorsEnabled()
}

internal val PosterTransition = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.animation.SharedTransitionScope?> { null }
internal val PosterDestination = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.animation.AnimatedVisibilityScope?> { null }

@androidx.compose.runtime.Composable
internal fun androidx.compose.ui.Modifier.posterMotion(key: String?): androidx.compose.ui.Modifier {
    val shared = PosterTransition.current ?: return this
    if (key == null || !ReiAnixMotionPolicy.systemAnimationsEnabled()) return this
    val retained = LocalRetainedPosterVisibility.current
    val destination = PosterDestination.current
    return with(shared) {
        val state = rememberSharedContentState("poster/$key")
        val bounds = androidx.compose.animation.BoundsTransform { _, _ ->
            androidx.compose.animation.core.tween(ReiAnixMotionTokens.POSTER_OPEN, easing = ReiAnixMotionTokens.posterBounds)
        }
        val element = when {
            retained != null -> this@posterMotion.sharedElementWithCallerManagedVisibility(state, visible = retained, boundsTransform = bounds)
            destination != null -> this@posterMotion.sharedElement(state, destination, boundsTransform = bounds)
            else -> this@posterMotion
        }
        if (Build.VERSION.SDK_INT < 31 || destination == null) return@with element
        val blur = remember { Animatable(0f) }
        val entering = destination.transition.targetState == EnterExitState.Visible &&
            destination.transition.currentState != EnterExitState.Visible
        val moving = entering && state.isMatchFound && shared.isTransitionActive
        LaunchedEffect(moving) {
            if (moving) {
                blur.animateTo(1f, tween(120, easing = ReiAnixMotionTokens.standard))
                blur.animateTo(0f, tween(230, easing = ReiAnixMotionTokens.standard))
            } else blur.snapTo(0f)
        }
        element.graphicsLayer {
            val radius = 5.dp.toPx() * blur.value
            renderEffect = if (radius > .1f) BlurEffect(radius, radius, TileMode.Clamp) else null
        }
    }
}

/** Only the exact card used to open Details participates, even if the same
 * anime is visible in two Home shelves. The saved occurrence token survives
 * the normal Navigation save/restore path. */
internal class PosterMotionSelection {
    var token = androidx.compose.runtime.mutableStateOf<String?>(null)
        private set
    var key = androidx.compose.runtime.mutableStateOf<String?>(null)
        private set
    fun choose(identity: String?, occurrence: String) {
        key.value = identity
        token.value = occurrence
    }
}

internal val LocalPosterMotionSelection =
    androidx.compose.runtime.staticCompositionLocalOf<PosterMotionSelection?> { null }

/** Foreground destinations may collect at STARTED, including their entrance
 * transition. Inactive back-stack entries are normally capped below RESUMED. */
@androidx.compose.runtime.Composable
internal fun reiAnixVisibleCollectionState(): androidx.lifecycle.Lifecycle.State =
    if (LocalReiAnixDestinationActive.current) androidx.lifecycle.Lifecycle.State.STARTED
    else androidx.lifecycle.Lifecycle.State.RESUMED

/** Animate placement only. Keep decoded artwork opaque when rows reorder. */
internal fun reiAnixPlacementMotionSpec(): androidx.compose.animation.core.FiniteAnimationSpec<androidx.compose.ui.unit.IntOffset>? =
    if (ReiAnixMotionPolicy.systemAnimationsEnabled())
        androidx.compose.animation.core.spring(dampingRatio = .9f, stiffness = 550f)
    else null

/** Null means ordinary NavHost-owned transition. */
internal val LocalRetainedPosterVisibility = androidx.compose.runtime.staticCompositionLocalOf<Boolean?> { null }
