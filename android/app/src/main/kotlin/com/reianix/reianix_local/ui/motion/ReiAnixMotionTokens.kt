package com.reianix.reianix_local.ui.motion

import androidx.compose.animation.core.CubicBezierEasing

/** Shared durations for non-settings UI. Settings keeps its existing motion. */
internal object ReiAnixMotionTokens {
    const val FAST = 150
    const val NORMAL = 220
    const val PANEL_ENTER = 300
    const val PANEL_EXIT = 250
    const val PLAYER_ENTER = 250
    const val PLAYER_EXIT = 200
    const val POSTER_OPEN = 550
    const val POSTER_CONTENT_REVEAL = 350
    const val LAUNCH_ENTER = 400
    val standard = CubicBezierEasing(.2f, 0f, 0f, 1f)
    val posterBounds = CubicBezierEasing(.345f, .602f, .186f, 1f)
}
