package com.reianix.reianix_local.ui.reiia

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State as ComposeState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.reianix.reianix_local.R
import com.reianix.reianix_local.ui.motion.ReiAnixMotionPolicy
import com.reianix.reianix_local.ui.theme.ReiAnixTokens
import com.reianix.reianix_local.ui.theme.reiAnixLandscapeSafeSides

/** Which bottom bar the shell is showing; drives the clearance math below. */
internal enum class ReiFloatingNavBar { CLASSIC, CAPSULES, FLOATING, NONE }

internal object ReiFloatingButtonSpec {
    /** Whole button: touch target and visual circle (spec 52-56dp). */
    val size = 56.dp
    /** Avatar photo inside the black ring (56 - 2x2dp padding). */
    val avatarSize = 52.dp
    val endMargin = 16.dp
    /** Breathing room between the top of the bottom bar and the button. */
    val gapAboveBar = 12.dp
    /** Bottom margin when the route has no bottom bar at all. */
    val bottomMarginNoBar = 16.dp
    /** Extra end-of-list space so the last row can scroll clear of the button. */
    val listClearance = 56.dp

    /** One gentle float cycle (up and back), Rem-like, never bouncy. */
    const val FLOAT_MILLIS = 2_600
    const val FLOAT_LIFT_DP = 2f
    const val PULSE_SCALE = 0.02f
}

/**
 * Distance from the top of the system navigation bar to the bottom of the
 * button. The caller adds navigationBarsPadding() on top of this, so the
 * real gesture/3-button inset is always respected. Heights mirror
 * ReiAnixAppShell: classic 64dp, capsules 8+64+8dp, floating 14dp margin +
 * 64dp expanded (fixed at the expanded height so the button never jumps
 * when the floating bar collapses to 48dp while scrolling).
 */
// Posicao FIXA global (Reinan 21:55): mesmo canto inferior direito
// acima da barra em toda aba/tela, inclusive detalhes sem barra.
// Antes NONE usava 16dp e o icone descia nos detalhes.
internal fun reiFloatingBottomClearance(bar: ReiFloatingNavBar): Dp =
    78.dp + ReiFloatingButtonSpec.gapAboveBar

/**
 * Value for LocalFloatingNavClearance. Without the button this preserves the
 * historic behaviour exactly (78dp floating, 0 elsewhere); with the button,
 * lists that consume the clearance gain enough end space for the last row
 * to scroll fully above the button in every navigation style.
 */
internal fun reiFloatingContentClearance(
    bar: ReiFloatingNavBar,
    buttonVisible: Boolean,
): Dp {
    val barClearance = if (bar == ReiFloatingNavBar.FLOATING) 78.dp else 0.dp
    if (!buttonVisible) return barClearance
    return maxOf(barClearance, ReiFloatingButtonSpec.listClearance)
}

/**
 * Global floating Rei entry point, anchored to the bottom-end corner of the
 * app shell, above whichever bottom bar is showing. Visibility by route is
 * the caller's policy; this overlay additionally hides itself while the
 * keyboard is open so it never covers search fields, results or send
 * actions, and reappears when the keyboard fully closes.
 */
@Composable
internal fun BoxScope.ReiFloatingButtonOverlay(
    visible: Boolean,
    navBar: ReiFloatingNavBar,
    motionEnabled: Boolean = true,
    onClick: () -> Unit,
) {
    val animate = motionEnabled && ReiAnixMotionPolicy.systemAnimationsEnabled()
    // Pre-aquecimento (video 2026-12-27): com o flutuante
    // na tela, hibrido/neural/classificador carregam em
    // background; tocar no Rei abre ja, sem trava. Uma
    // vez so (guardas internas), sem mudar visual.
    val prewarmContext = LocalContext.current
    LaunchedEffect(visible) {
        if (visible) {
            com.reianix.reianix_local.data.reiia
                .ReiParaphraseHybrid
                .initAsync(prewarmContext.applicationContext)
            com.reianix.reianix_local.data.reiia
                .ReiNeural
                .initAsync(prewarmContext.applicationContext)
            com.reianix.reianix_local.data.reiia
                .ReiIntentClassifier
                .init(prewarmContext.applicationContext)
        }
    }
    // The overlay is a sibling of the Scaffold, outside the NavHost, so the
    // IME inset arrives unconsumed even on screens that imePadding().
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    AnimatedVisibility(
        visible = visible && imeBottom == 0,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .reiAnixLandscapeSafeSides()
            .navigationBarsPadding()
            .padding(
                end = ReiFloatingButtonSpec.endMargin,
                bottom = reiFloatingBottomClearance(navBar),
            ),
        enter = if (animate) {
            fadeIn(tween(180)) + scaleIn(
                animationSpec = tween(180),
                initialScale = 0.85f,
                transformOrigin = TransformOrigin(1f, 1f),
            )
        } else EnterTransition.None,
        exit = if (animate) {
            fadeOut(tween(140)) + scaleOut(
                animationSpec = tween(140),
                targetScale = 0.85f,
                transformOrigin = TransformOrigin(1f, 1f),
            )
        } else ExitTransition.None,
    ) {
        ReiFloatingButton(motionEnabled = animate, onClick = onClick)
    }
}

@Composable
internal fun ReiFloatingButton(
    motionEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val description = stringResource(R.string.reiia_floating_open)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val focused by interaction.collectIsFocusedAsState()
    // States are read inside graphicsLayer so the infinite float and the
    // press scale redraw the layer only, never recompose the button.
    val pressScale = animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = if (motionEnabled) tween(120) else snap(),
        label = "rei-floating-press",
    )
    val phase: ComposeState<Float> = if (motionEnabled) {
        val transition = rememberInfiniteTransition(label = "rei-floating")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    ReiFloatingButtonSpec.FLOAT_MILLIS,
                    easing = FastOutSlowInEasing,
                ),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "rei-floating-phase",
        )
    } else {
        // Reduced motion / lightweight mode: fully static, no frame clock.
        remember { mutableFloatStateOf(0f) }
    }
    Box(
        modifier = modifier
            .size(ReiFloatingButtonSpec.size)
            .testTag("rei-floating-button")
            .graphicsLayer {
                val p = phase.value
                translationY = -ReiFloatingButtonSpec.FLOAT_LIFT_DP.dp.toPx() * p
                val scale = pressScale.value * (1f + ReiFloatingButtonSpec.PULSE_SCALE * p)
                scaleX = scale
                scaleY = scale
            }
            // Discreet blue glow: coloured shadow + solid translucent ring.
            // No new gradient, AMOLED black behind the avatar.
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = primary.copy(alpha = 0.35f),
                spotColor = primary.copy(alpha = 0.55f),
            )
            .background(ReiAnixTokens.Colors.background, CircleShape)
            .border(
                width = if (focused) 2.dp else 1.5.dp,
                color = primary.copy(alpha = if (focused) 0.95f else 0.55f),
                shape = CircleShape,
            )
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = primary),
                role = Role.Button,
                onClickLabel = description,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                contentDescription = description
            },
        contentAlignment = Alignment.Center,
    ) {
        // Same avatar, crop and circle as the Rei screen header/bubbles.
        // Animated "parado" loop while waiting; photo fallback and no
        // video at all when motion is off (reduced motion/lightweight).
        // Decorative for accessibility: the button node carries the label.
        ReiAnimatedAvatar(
            state = ReiAvatarState.PARADO,
            animate = motionEnabled,
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp),
        )
    }
}
