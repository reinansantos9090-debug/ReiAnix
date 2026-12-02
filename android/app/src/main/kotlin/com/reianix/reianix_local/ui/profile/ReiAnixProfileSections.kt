package com.reianix.reianix_local.ui.profile

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationActive
import com.reianix.reianix_local.ui.motion.LocalReiAnixDestinationSettled
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import com.reianix.reianix_local.ui.motion.reiAnixProfileEnterTransition
import com.reianix.reianix_local.ui.motion.reiAnixProfileExitTransition

internal val LocalReiAnixProfileSectionActive = compositionLocalOf { true }

/** Retain the outgoing section for exactly the same fade/scale as the incoming one. */
@Composable
internal fun <T> ReiAnixProfileSections(destination: T, content: @Composable (T) -> Unit) {
    val parentActive = LocalReiAnixProfileSectionActive.current && LocalReiAnixDestinationActive.current
    val animate = parentActive && LocalReiAnixDestinationSettled.current &&
        ReiAnixMotionPolicy.systemAnimationsEnabled()
    val currentDestination = rememberUpdatedState(destination)
    AnimatedContent(
        targetState = destination,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            if (animate) reiAnixProfileEnterTransition() togetherWith reiAnixProfileExitTransition()
            else EnterTransition.None togetherWith ExitTransition.None
        },
        label = "profile-section",
    ) { shown ->
        val active = parentActive && shown == currentDestination.value
        // A retained outgoing section must not dispatch a second navigation or
        // consume Back via an editor still present during the cross-fade.
        val interactionGuard = if (active) Modifier else Modifier
            .clearAndSetSemantics {}
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
        Box(Modifier.fillMaxSize().then(interactionGuard)) {
            CompositionLocalProvider(LocalReiAnixProfileSectionActive provides active) {
                content(shown)
            }
        }
    }
}
