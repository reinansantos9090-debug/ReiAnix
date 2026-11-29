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
    val destination = PosterDestination.current ?: return this
    if (key == null || !ReiAnixMotionPolicy.systemAnimationsEnabled()) return this
    return with(shared) {
        this@posterMotion.sharedElement(rememberSharedContentState("poster/$key"), destination)
    }
}
