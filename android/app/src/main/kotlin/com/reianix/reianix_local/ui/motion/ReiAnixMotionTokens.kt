package com.reianix.reianix_local.ui.motion

import androidx.compose.animation.core.CubicBezierEasing

/** Timings for the selected player and launch animations only.
 * Settings, details, menus and navigation label timings remain unchanged. */
internal object ReiAnixMotionTokens {
    const val PLAYER_ENTER = 250
    const val PLAYER_EXIT = 200
    const val LAUNCH_ENTER = 400
    val standard = CubicBezierEasing(.2f, 0f, 0f, 1f)
}
