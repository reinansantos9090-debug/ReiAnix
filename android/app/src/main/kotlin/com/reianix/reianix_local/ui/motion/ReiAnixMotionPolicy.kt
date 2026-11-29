@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.reianix.reianix_local.ui.motion

import android.animation.ValueAnimator
import android.os.Build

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
        when {
            retained != null -> this@posterMotion.sharedElementWithCallerManagedVisibility(state, visible = retained, boundsTransform = bounds)
            destination != null -> this@posterMotion.sharedElement(state, destination, boundsTransform = bounds)
            else -> this@posterMotion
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
