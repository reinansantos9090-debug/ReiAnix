package com.reianix.reianix_local.player

import android.content.Context
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.SubtitleView

/** Stable release path; no extra decoder or native library is loaded. */
internal class PlayerAssSupport {
    @Suppress("UNUSED_PARAMETER")
    fun build(context: Context, subtitleView: SubtitleView?): ExoPlayer =
        ExoPlayer.Builder(context).build()

    @Suppress("UNUSED_PARAMETER")
    fun setPlaybackActive(active: Boolean) = Unit

    fun detachOverlay() = Unit
    fun release() = Unit
}
