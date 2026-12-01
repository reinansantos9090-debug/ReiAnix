package com.reianix.reianix_local.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.SubtitleView
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.AssHandlerConfig
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.kt.withAssSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.type.AssRenderType
import io.github.peerless2012.ass.media.widget.AssSubtitleView

/**
 * Debug-only integration of the upstream libass Media3 adapter.
 * Video/audio, controls, track selection and progress remain owned by ExoPlayer.
 * ASS uses a separate GL overlay rather than processing every video frame.
 */
@OptIn(UnstableApi::class)
internal class PlayerAssSupport {
    private var handler: AssHandler? = null
    private var overlay: AssSubtitleView? = null
    private var host: SubtitleView? = null

    fun build(context: Context, subtitleView: SubtitleView?): ExoPlayer {
        if (subtitleView == null) return ExoPlayer.Builder(context).build()
        var candidate: ExoPlayer? = null
        try {
            val ass = AssHandler(
                AssRenderType.OVERLAY_OPEN_GL,
                AssHandlerConfig(glyphSize = 4000, cacheSize = 32, maxRenderPixels = 1920 * 1080),
            )
            handler = ass
            val parser = AssSubtitleParserFactory(ass)
            val sources = DefaultMediaSourceFactory(
                DefaultDataSource.Factory(context),
                DefaultExtractorsFactory().withAssMkvSupport(parser, ass),
            ).setSubtitleParserFactory(parser)
            val built = ExoPlayer.Builder(context)
                .setMediaSourceFactory(sources)
                .setRenderersFactory(DefaultRenderersFactory(context).withAssSupport(ass))
                .build()
            candidate = built
            ass.init(built)
            val view = AssSubtitleView(context, ass)
            host = subtitleView
            overlay = view
            subtitleView.addView(
                view,
                android.widget.FrameLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
            return built
        } catch (error: LinkageError) {
            Log.w("ReiAnixAss", "Native/Media3 linkage unavailable at initialization", error)
        } catch (error: Exception) {
            Log.w("ReiAnixAss", "Advanced subtitles unavailable at initialization", error)
        }
        detachOverlay()
        try {
            candidate?.release()
        } finally {
            release()
        }
        return ExoPlayer.Builder(context).build()
    }

    fun detachOverlay() {
        overlay?.let { host?.removeView(it) }
        overlay = null
        host = null
    }

    /** Call only after releasing ExoPlayer's playback thread. */
    fun release() {
        val previous = handler
        handler = null
        runCatching { previous?.release() }
            .onFailure { Log.w("ReiAnixAss", "Could not release subtitle renderer", it) }
    }
}
