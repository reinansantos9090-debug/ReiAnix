package com.reianix.reianix_local.player

import android.content.Context
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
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
 * On-demand integration of the upstream libass Media3 adapter.
 * Video/audio, controls, track selection and progress remain owned by ExoPlayer.
 * ASS uses a separate GL overlay rather than processing every video frame.
 */
@OptIn(UnstableApi::class)
internal class PlayerAssSupport {
    private var handler: AssHandler? = null
    private var overlay: AssSubtitleView? = null
    private var host: SubtitleView? = null
    private var playbackPlayer: ExoPlayer? = null
    private var trackListener: Player.Listener? = null
    private var playbackActive = true

    companion object {
        private val releaseWorker = ThreadPoolExecutor(
            0, 1, 15L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>(),
        ) { task -> Thread(task, "ReiAnix-ASS-release") }
    }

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
            host = subtitleView
            playbackPlayer = built
            val listener = object : Player.Listener {
                override fun onTracksChanged(tracks: Tracks) {
                    updateOverlay(tracks)
                }
            }
            trackListener = listener
            built.addListener(listener)
            updateOverlay(built.currentTracks)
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

    private fun updateOverlay(tracks: Tracks) {
        val parent = host ?: return
        val ass = handler ?: return
        val hasAss = tracks.groups.any { group ->
            group.type == C.TRACK_TYPE_TEXT && (0 until group.length).any { index ->
                val format = group.getTrackFormat(index)
                group.isTrackSelected(index) &&
                    (format.sampleMimeType == MimeTypes.TEXT_SSA || format.codecs == MimeTypes.TEXT_SSA)
            }
        }
        if (!playbackActive || !hasAss || !tracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) {
            hideOverlay()
            return
        }
        if (overlay != null) return
        // No EGL context, render thread or subtitle texture for ordinary media.
        val view = AssSubtitleView(parent.context, ass)
        overlay = view
        parent.addView(
            view,
            android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
    }

    fun setPlaybackActive(active: Boolean) {
        playbackActive = active
        if (!active) hideOverlay()
        else playbackPlayer?.let { updateOverlay(it.currentTracks) }
    }

    private fun hideOverlay() {
        val view = overlay ?: return
        overlay = null
        host?.removeView(view)
    }

    fun detachOverlay() {
        trackListener?.let { listener -> playbackPlayer?.removeListener(listener) }
        trackListener = null
        playbackPlayer = null
        hideOverlay()
        host = null
    }

    /** Call only after releasing ExoPlayer's playback thread. The handler owns
     * its native library, tracks and glyph/font buffers; its cleanup never blocks
     * navigation or the next Activity's first frame. */
    fun release() {
        val previous = handler ?: return
        handler = null
        releaseWorker.execute {
            runCatching { previous.release() }
                .onFailure { Log.w("ReiAnixAss", "Could not release subtitle renderer", it) }
        }
    }
}
