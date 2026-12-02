package com.reianix.reianix_local.player

import android.content.Context
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

@UnstableApi
internal object PlayerMpvSupport {
    fun create(context: Context): Player? = try {
        // Check class presence without loading JNI on the UI thread. Native initialization is queued.
        Class.forName("dev.jdtech.mpv.MPVLib", false, MpvLocalPlayer::class.java.classLoader)
        MpvLocalPlayer(context.applicationContext)
    } catch (error: LinkageError) {
        Log.w("ReiAnixMpv", "Cannot load native MPV", error)
        null
    } catch (error: Exception) {
        Log.w("ReiAnixMpv", "Cannot create MPV adapter", error)
        null
    }

    fun isMpv(player: Player): Boolean = player is MpvLocalPlayer

    fun relativeSeekBasePositionMs(player: Player): Long =
        (player as? MpvLocalPlayer)?.relativeSeekBasePositionMs() ?: player.currentPosition

    fun setPlaybackActive(player: Player, active: Boolean) {
        (player as? MpvLocalPlayer)?.setPlaybackActive(active)
    }
}
