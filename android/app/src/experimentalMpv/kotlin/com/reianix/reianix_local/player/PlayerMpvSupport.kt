package com.reianix.reianix_local.player

import android.content.Context
import android.util.Log
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

@UnstableApi
internal object PlayerMpvSupport {
    fun create(context: Context): Player? = try {
        // Verify JNI can be loaded before replacing the active playback surface.
        Class.forName("dev.jdtech.mpv.MPVLib")
        MpvLocalPlayer(context.applicationContext)
    } catch (error: LinkageError) {
        Log.w("ReiAnixMpv", "Cannot load native MPV", error)
        null
    } catch (error: Exception) {
        Log.w("ReiAnixMpv", "Cannot create MPV adapter", error)
        null
    }

    fun isMpv(player: Player): Boolean = player is MpvLocalPlayer
}
