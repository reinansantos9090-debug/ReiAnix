package com.reianix.reianix_local.player

import android.content.Context
import androidx.media3.common.Player

/** Stable build: MPV is not packaged or available. */
internal object PlayerMpvSupport {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): Player? = null

    @Suppress("UNUSED_PARAMETER")
    fun isMpv(player: Player): Boolean = false

    fun relativeSeekBasePositionMs(player: Player): Long = player.currentPosition

    @Suppress("UNUSED_PARAMETER")
    fun setPlaybackActive(player: Player, active: Boolean) = Unit
}
