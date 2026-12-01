package com.reianix.reianix_local.player

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.Surface
import android.view.TextureView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.TrackGroup
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.jdtech.mpv.MPVLib

/**
 * Experimental one-item, local-only MPV backend for the existing Media3 PlayerView.
 * Native instances and SAF descriptors belong to one media generation. The existing
 * Activity owns progress, gestures, episode navigation and the Android MediaSession.
 */
@UnstableApi
internal class MpvLocalPlayer(private val context: Context) : SimpleBasePlayer(Looper.getMainLooper()) {
    private val main = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var focusEnabled = true
    private var focusHeld = false
    private var native: MPVLib? = null
    private var observer: MPVLib.EventObserver? = null
    private var generation = 0L
    private var closed = false
    private var item: MediaItem? = null
    private var itemUid = 0L
    private var status = Player.STATE_IDLE
    private var wantsPlay = false
    private var positionMs = 0L
    private var durationMs = C.TIME_UNSET
    private var seekable = false
    private var speed = PlaybackParameters.DEFAULT
    private var selections = TrackSelectionParameters.DEFAULT
    private var tracks = Tracks.EMPTY
    private var attributes = AudioAttributes.DEFAULT
    private var volume = 1f
    private var video = VideoSize.UNKNOWN
    private var outputSize = Size.ZERO
    private var error: PlaybackException? = null
    private var firstFrame = false
    private var texture: TextureView? = null
    private var previousListener: TextureView.SurfaceTextureListener? = null
    private var surface: Surface? = null
    private var output: Any? = null
    private var ownsSurface = false
    private val descriptors = mutableListOf<ParcelFileDescriptor>()
    private var clipStart = 0L
    private var clipEnd = C.TIME_END_OF_SOURCE

    private val commands = Player.Commands.Builder()
        .addAll(
            Player.COMMAND_RELEASE, Player.COMMAND_PREPARE, Player.COMMAND_STOP,
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA,
            Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
            Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
            Player.COMMAND_GET_TRACKS, Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS,
            Player.COMMAND_GET_TEXT, Player.COMMAND_SET_VIDEO_SURFACE,
            Player.COMMAND_SET_SPEED_AND_PITCH, Player.COMMAND_GET_AUDIO_ATTRIBUTES,
            Player.COMMAND_SET_AUDIO_ATTRIBUTES, Player.COMMAND_SET_VOLUME, Player.COMMAND_GET_VOLUME,
        ).build()

    override fun getState(): State {
        val current = item
        val builder = State.Builder()
            .setAvailableCommands(commands)
            .setPlaybackState(if (current == null) Player.STATE_IDLE else status)
            .setPlayWhenReady(wantsPlay, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackParameters(speed)
            .setTrackSelectionParameters(selections)
            .setAudioAttributes(attributes)
            .setVolume(volume)
            .setVideoSize(video)
            .setSurfaceSize(outputSize)
            .setNewlyRenderedFirstFrame(firstFrame)
            .setPlayerError(error)
            .setContentPositionMs(positionMs)
            .setContentBufferedPositionMs(PositionSupplier.getConstant(positionMs))
        if (current != null) {
            builder.setPlaylist(listOf(MediaItemData.Builder(itemUid)
                .setMediaItem(current)
                .setTracks(tracks)
                .setDurationUs(if (durationMs == C.TIME_UNSET) C.TIME_UNSET else durationMs * 1000)
                .setIsSeekable(seekable)
                .build()))
        }
        return builder.build()
    }

    private fun changed() {
        if (!closed) {
            invalidateState()
            firstFrame = false
        }
    }
    private fun done(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleSetMediaItems(
        mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
    ): ListenableFuture<*> {
        require(mediaItems.size <= 1)
        destroyNative()
        item = mediaItems.firstOrNull()
        itemUid++
        status = Player.STATE_IDLE
        error = null
        tracks = Tracks.EMPTY
        video = VideoSize.UNKNOWN
        durationMs = C.TIME_UNSET
        seekable = false
        positionMs = if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs.coerceAtLeast(0)
        return done()
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int): ListenableFuture<*> =
        handleSetMediaItems(mutableListOf(), 0, 0)

    override fun handlePrepare(): ListenableFuture<*> {
        val current = item ?: return done()
        destroyNative()
        status = Player.STATE_BUFFERING
        error = null
        try {
            val player = requireNotNull(MPVLib.create(context)) { "MPV creation failed" }
            native = player
            val session = generation
            val listener = object : MPVLib.EventObserver {
                override fun event(eventId: Int) {
                    main.post {
                        if (session != generation || closed) return@post
                        when (eventId) {
                            MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                                current.localConfiguration?.subtitleConfigurations.orEmpty().forEach { sub ->
                                    runCatching { player.command(arrayOf("sub-add", localPath(sub.uri), "auto")) }
                                }
                                applyTracks()
                                status = Player.STATE_READY
                                refresh()
                                updatePause()
                            }
                            MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                                refresh()
                                status = Player.STATE_READY
                                firstFrame = video.width > 0 && video.height > 0 && surface != null
                            }
                            MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG,
                            MPVLib.MpvEvent.MPV_EVENT_AUDIO_RECONFIG -> refresh()
                        }
                        changed()
                    }
                }

                override fun eventEndFile(reason: Int, error: Int) {
                    main.post {
                        if (session != generation || closed) return@post
                        when (reason) {
                            MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_EOF -> {
                                status = Player.STATE_ENDED
                                if (durationMs != C.TIME_UNSET) positionMs = durationMs
                                abandonFocus()
                            }
                            MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR -> fail("MPV error $error")
                        }
                        changed()
                    }
                }
            }
            observer = listener
            player.addObserver(listener)
            fun opt(key: String, value: String) {
                check(player.setOptionString(key, value) >= 0) { "MPV option rejected: $key" }
            }
            opt("config", "no")
            opt("load-scripts", "no")
            opt("idle", "yes")
            opt("force-window", "no")
            opt("vo", "gpu")
            opt("gpu-context", "android")
            opt("hwdec", "auto-safe")
            opt("ao", "audiotrack,opensles")
            opt("sub-auto", "no")
            opt("audio-file-auto", "no")
            opt("autoload-files", "no")
            opt("pause", "yes")
            opt("osd-level", "0")
            // Preserve clip-relative timing and the existing resume point.
            clipStart = current.clippingConfiguration.startPositionMs.coerceAtLeast(0)
            clipEnd = current.clippingConfiguration.endPositionMs
            opt("start", ((clipStart + positionMs) / 1000.0).toString())
            if (clipEnd != C.TIME_END_OF_SOURCE) opt("end", (clipEnd / 1000.0).toString())
            player.init()
            surface?.takeIf { it.isValid }?.let { player.attachSurface(it) }
            player.setPropertyDouble("speed", speed.speed.toDouble())
            player.setPropertyDouble("volume", volume * 100.0)
            player.command(arrayOf("loadfile", localPath(requireNotNull(current.localConfiguration).uri), "replace"))
            main.post(poll)
        } catch (failure: Exception) {
            fail(failure.message ?: "MPV initialization failed", failure)
            destroyNative()
        } catch (failure: LinkageError) {
            fail("Native MPV linkage failed", failure)
            destroyNative()
        }
        return done()
    }

    private fun localPath(uri: Uri): String = when (uri.scheme) {
        "file" -> requireNotNull(uri.path).also { require(it.startsWith("/")) }
        "content" -> {
            val descriptor = requireNotNull(context.contentResolver.openFileDescriptor(uri, "r"))
            descriptors += descriptor
            // fd:// does not transfer close ownership. Release only after native destroy.
            "fd://${descriptor.fd}"
        }
        else -> throw IllegalArgumentException("Only local file/content URIs are allowed")
    }

    private fun fail(message: String, cause: Throwable? = null) {
        status = Player.STATE_IDLE
        error = PlaybackException(message, cause, PlaybackException.ERROR_CODE_UNSPECIFIED)
        abandonFocus()
    }

    private val poll = object : Runnable {
        override fun run() {
            if (closed || native == null) return
            if (status == Player.STATE_READY || status == Player.STATE_BUFFERING) {
                refresh()
                changed()
                main.postDelayed(this, 250)
            }
        }
    }

    private fun refresh() {
        val player = native ?: return
        val fullDuration = player.getPropertyDouble("duration")?.takeIf { it.isFinite() && it >= 0 }
            ?.let { (it * 1000).toLong() }
        if (fullDuration != null) durationMs = ((if (clipEnd == C.TIME_END_OF_SOURCE) fullDuration
            else minOf(fullDuration, clipEnd)) - clipStart).coerceAtLeast(0)
        player.getPropertyDouble("time-pos")?.takeIf { it.isFinite() }?.let {
            positionMs = ((it * 1000).toLong() - clipStart).coerceAtLeast(0)
                .let { pos -> if (durationMs != C.TIME_UNSET) pos.coerceAtMost(durationMs) else pos }
        }
        seekable = player.getPropertyBoolean("seekable") == true
        val width = player.getPropertyInt("dwidth") ?: 0
        val height = player.getPropertyInt("dheight") ?: 0
        if (width > 0 && height > 0) video = VideoSize(width, height)
        val groups = mutableListOf<Tracks.Group>()
        val count = (player.getPropertyInt("track-list/count") ?: 0).coerceIn(0, 256)
        for (index in 0 until count) {
            val prefix = "track-list/$index/"
            val type = player.getPropertyString(prefix + "type") ?: continue
            val id = player.getPropertyInt(prefix + "id") ?: continue
            val codec = player.getPropertyString(prefix + "codec").orEmpty()
            val mime = when (type) {
                "audio" -> when (codec) {
                    "aac" -> "audio/mp4a-latm"; "opus" -> "audio/opus"; "flac" -> "audio/flac"
                    else -> "audio/x-mpv"
                }
                "video" -> when (codec) {
                    "h264" -> "video/avc"; "hevc" -> "video/hevc"; "av1" -> "video/av01"
                    else -> "video/x-mpv"
                }
                "sub" -> when (codec) {
                    "ass", "ssa" -> "text/x-ssa"
                    else -> "application/x-subrip"
                }
                else -> continue
            }
            val key = "$type:$id"
            val format = Format.Builder().setId(key).setSampleMimeType(mime)
                .setLanguage(player.getPropertyString(prefix + "lang"))
                .setLabel(player.getPropertyString(prefix + "title")).build()
            groups += Tracks.Group(TrackGroup(key, format), false,
                intArrayOf(C.FORMAT_HANDLED), booleanArrayOf(player.getPropertyBoolean(prefix + "selected") == true))
        }
        tracks = Tracks(groups)
    }

    override fun handleSetTrackSelectionParameters(parameters: TrackSelectionParameters): ListenableFuture<*> {
        selections = parameters
        applyTracks()
        return done()
    }

    private fun applyTracks() {
        val player = native ?: return
        if (status == Player.STATE_IDLE) return
        for ((trackType, property) in listOf(C.TRACK_TYPE_AUDIO to "aid", C.TRACK_TYPE_VIDEO to "vid", C.TRACK_TYPE_TEXT to "sid")) {
            val override = selections.overrides.values.firstOrNull { it.mediaTrackGroup.type == trackType }
            val id = override?.mediaTrackGroup?.id?.substringAfterLast(':')?.toIntOrNull()
            val selection = when {
                trackType in selections.disabledTrackTypes -> "no"
                id != null -> id.toString()
                else -> "auto"
            }
            player.setPropertyString(property, selection)
        }
        selections.preferredAudioLanguages.firstOrNull()?.let { player.setPropertyString("alang", it) }
        selections.preferredTextLanguages.firstOrNull()?.let { player.setPropertyString("slang", it) }
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        val target = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0)
        this.positionMs = if (durationMs == C.TIME_UNSET) target else target.coerceAtMost(durationMs)
        native?.command(arrayOf("seek", ((clipStart + this.positionMs) / 1000.0).toString(), "absolute+exact"))
        return done()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        wantsPlay = playWhenReady
        updatePause()
        return done()
    }

    private fun updatePause() {
        val player = native ?: return
        if (wantsPlay && focusEnabled && !focusHeld) {
            val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setOnAudioFocusChangeListener({ change ->
                    if (change <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                        wantsPlay = false
                        native?.setPropertyBoolean("pause", true)
                        abandonFocus()
                        changed()
                    }
                }, main).build().also { focusRequest = it }
            focusHeld = audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (!focusHeld) wantsPlay = false
        }
        player.setPropertyBoolean("pause", !wantsPlay)
        if (!wantsPlay) abandonFocus()
    }

    private fun abandonFocus() {
        if (focusHeld) focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        focusHeld = false
    }

    override fun handleSetAudioAttributes(attributes: AudioAttributes, handleAudioFocus: Boolean): ListenableFuture<*> {
        this.attributes = attributes
        focusEnabled = handleAudioFocus
        if (!focusEnabled) abandonFocus()
        return done()
    }

    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters): ListenableFuture<*> {
        speed = playbackParameters
        native?.setPropertyDouble("speed", speed.speed.toDouble())
        return done()
    }

    override fun handleSetVolume(volume: Float, volumeOperationType: Int): ListenableFuture<*> {
        this.volume = volume.coerceIn(0f, 1f)
        native?.setPropertyDouble("volume", this.volume * 100.0)
        return done()
    }

    // ReiAnix's PlayerView uses TextureView. Preserve the view itself, own only its Surface wrapper.
    private val textureListener = object : TextureView.SurfaceTextureListener {
        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
            previousListener?.onSurfaceTextureAvailable(st, w, h)
            replaceSurface(Surface(st), true, w, h)
        }
        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
            previousListener?.onSurfaceTextureSizeChanged(st, w, h)
            outputSize = Size(w, h)
            native?.setPropertyString("android-surface-size", "${w}x${h}")
            changed()
        }
        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
            replaceSurface(null, false, 0, 0)
            return previousListener?.onSurfaceTextureDestroyed(st) ?: true
        }
        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
            previousListener?.onSurfaceTextureUpdated(st)
        }
    }

    private fun replaceSurface(next: Surface?, owned: Boolean, width: Int, height: Int) {
        native?.detachSurface()
        if (ownsSurface) surface?.release()
        surface = next
        ownsSurface = owned
        outputSize = Size(width.coerceAtLeast(0), height.coerceAtLeast(0))
        if (next?.isValid == true) {
            native?.attachSurface(next)
            if (width > 0 && height > 0) native?.setPropertyString("android-surface-size", "${width}x${height}")
        }
    }

    override fun handleSetVideoOutput(videoOutput: Any): ListenableFuture<*> {
        clearOutput()
        output = videoOutput
        when (videoOutput) {
            is TextureView -> {
                texture = videoOutput
                previousListener = videoOutput.surfaceTextureListener
                videoOutput.surfaceTextureListener = textureListener
                if (videoOutput.isAvailable) videoOutput.surfaceTexture?.let {
                    replaceSurface(Surface(it), true, videoOutput.width, videoOutput.height)
                }
            }
            is Surface -> replaceSurface(videoOutput, false, 0, 0)
            else -> return Futures.immediateFailedFuture<Void>(IllegalArgumentException("Unsupported video output"))
        }
        return done()
    }

    override fun handleClearVideoOutput(videoOutput: Any?): ListenableFuture<*> {
        if (videoOutput == null || output === videoOutput) clearOutput()
        return done()
    }

    private fun clearOutput() {
        texture?.let { if (it.surfaceTextureListener === textureListener) it.surfaceTextureListener = previousListener }
        texture = null
        previousListener = null
        output = null
        replaceSurface(null, false, 0, 0)
    }

    override fun handleStop(): ListenableFuture<*> {
        destroyNative()
        status = Player.STATE_IDLE
        error = null
        return done()
    }

    override fun handleRelease(): ListenableFuture<*> {
        closed = true
        destroyNative()
        clearOutput()
        main.removeCallbacksAndMessages(null)
        return done()
    }

    private fun destroyNative() {
        generation++
        main.removeCallbacks(poll)
        val old = native
        native = null
        observer?.let { old?.removeObserver(it) }
        observer = null
        try {
            old?.destroy()
        } finally {
            descriptors.forEach { runCatching { it.close() } }
            descriptors.clear()
            abandonFocus()
        }
    }
}
