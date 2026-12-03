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
import android.view.View
import android.view.ViewTreeObserver
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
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
import androidx.media3.common.text.Cue
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.Size
import com.reianix.reianix_local.data.translation.ReiAnixOnDeviceTranslation
import com.reianix.reianix_local.ui.settings.ReiAnixAppLocales
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
    // The native handle, SAF descriptors and surface ownership live exclusively on nativeWorker.
    private var native: MPVLib? = null
    private var workerSurface: Surface? = null
    private var workerOwnsSurface = false
    private var workerSurfaceSize = Size.ZERO
    private var workerSurfaceRevision = 0L
    @Volatile private var appliedSurfaceRevision = -1L
    @Volatile private var workerMediaGeneration = -1L
    private var surfaceRevision = 0L
    private var renderedSurfaceRevision = -1L
    private var renderedGeneration = -1L
    private var playbackRestarted = false
    private var firstFrameReported = false
    private var firstFrameObserver: ViewTreeObserver? = null
    private val firstFramePreDraw = ViewTreeObserver.OnPreDrawListener {
        maybeReportFirstFrame()
        true
    }
    private var workerPositionRevision = 0L
    private var workerSeekAwaitingRestart = false
    private var pendingSeekRevision: Long? = null
    private var pendingSeekTargetMs: Long? = null
    private var confirmedSeekPositionMs: Long? = null
    @Volatile private var positionRevision = 0L
    private var pollGeneration: Long? = null
    private var playbackActive = true
    private var observer: MPVLib.EventObserver? = null
    @Volatile private var generation = 0L
    @Volatile private var closed = false
    private var item: MediaItem? = null
    private var itemUid = 0L
    private var status = Player.STATE_IDLE
    private var wantsPlay = false
    private var positionMs = 0L
    private var durationMs = C.TIME_UNSET
    private var seekable = false
    private var speed = PlaybackParameters.DEFAULT
    @Volatile private var selections = TrackSelectionParameters.DEFAULT
    private var tracks = Tracks.EMPTY
    private val subtitleScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var subtitleJob: Job? = null
    private var subtitleCues = CueGroup.EMPTY_TIME_ZERO
    // Worker-owned native subtitle snapshot; never read MPV properties on UI.
    private var workerSubtitleText = ""
    @Volatile private var workerSubtitleRevision = 0L
    private var workerSubtitleHidden = false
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
    private val descriptors = mutableListOf<ParcelFileDescriptor>()
    private var clipStart = 0L
    private var clipEnd = C.TIME_END_OF_SOURCE

    companion object {
        // A single ordered native queue across Activity instances prevents two MPV
        // sessions overlapping while a previous session is being destroyed.
        // The thread expires when idle; no worker is created by the library screen.
        private val nativeWorker = ThreadPoolExecutor(
            0, 1, 30L, TimeUnit.SECONDS, LinkedBlockingQueue<Runnable>(),
        ) { task -> Thread(task, "ReiAnix-MPV") }
    }

    private fun isCurrent(token: Long) = !closed && generation == token

    private fun publish(token: Long, action: () -> Unit) {
        if (isCurrent(token)) main.post { if (isCurrent(token)) action() }
    }

    private fun enqueue(token: Long = generation, action: (MPVLib) -> Unit) {
        if (!isCurrent(token)) return
        nativeWorker.execute {
            if (isCurrent(token)) {
                try { native?.let(action) }
                catch (failure: Exception) { nativeFailure(token, failure) }
                catch (failure: LinkageError) { nativeFailure(token, failure) }
            }
        }
    }

    private fun nativeFailure(token: Long, failure: Throwable) {
        Log.w("ReiAnixMpv", "Native operation failed", failure)
        destroyOnWorker()
        publish(token) {
            fail(failure.message ?: "MPV native operation failed", failure)
            changed()
        }
    }

    private val commands = Player.Commands.Builder()
        .addAll(
            Player.COMMAND_RELEASE, Player.COMMAND_PREPARE, Player.COMMAND_STOP,
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA,
            Player.COMMAND_GET_TRACKS, Player.COMMAND_SET_TRACK_SELECTION_PARAMETERS,
            Player.COMMAND_GET_TEXT, Player.COMMAND_SET_VIDEO_SURFACE,
            Player.COMMAND_SET_SPEED_AND_PITCH, Player.COMMAND_GET_AUDIO_ATTRIBUTES,
            Player.COMMAND_SET_AUDIO_ATTRIBUTES, Player.COMMAND_SET_VOLUME, Player.COMMAND_GET_VOLUME,
        ).build()

    private val seekableCommands = commands.buildUpon().addAll(
        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_DEFAULT_POSITION,
        Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD,
    ).build()

    override fun getState(): State {
        val current = item
        val builder = State.Builder()
            .setAvailableCommands(if (seekable) seekableCommands else commands)
            .setPlaybackState(if (current == null) Player.STATE_IDLE else status)
            .setPlayWhenReady(wantsPlay, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackParameters(speed)
            .setTrackSelectionParameters(selections)
            .setCurrentCues(subtitleCues)
            .setAudioAttributes(attributes)
            .setVolume(volume)
            .setVideoSize(video)
            .setSurfaceSize(outputSize)
            .setNewlyRenderedFirstFrame(firstFrame)
            .setPlayerError(error)
            .setContentPositionMs(positionMs)
            .setContentBufferedPositionMs(PositionSupplier.getConstant(positionMs))
        confirmedSeekPositionMs?.let { builder.setPositionDiscontinuity(Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT, it) }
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
            confirmedSeekPositionMs = null
            firstFrame = false
            schedulePoll()
        }
    }
    private fun done(): ListenableFuture<*> = Futures.immediateVoidFuture()

    override fun handleSetMediaItems(
        mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long,
    ): ListenableFuture<*> {
        require(mediaItems.size <= 1)
        destroyNative()
        positionRevision++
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
        val token = generation
        val initialPosition = positionMs
        val initialRevision = positionRevision
        val initialSpeed = speed.speed.toDouble()
        val initialVolume = volume * 100.0
        nativeWorker.execute {
            if (isCurrent(token)) {
                try {
                    val player = requireNotNull(MPVLib.create(context)) { "MPV creation failed" }
                    native = player
                    workerPositionRevision = initialRevision
                    val trackRefreshQueued = AtomicBoolean(false)
                    val subtitleRefreshQueued = AtomicBoolean(false)
                    fun refreshTracksSoon() {
                        if (!isCurrent(token) || !trackRefreshQueued.compareAndSet(false, true)) return
                        enqueue(token) { active ->
                            trackRefreshQueued.set(false)
                            refreshMetadata(active, token)
                        }
                    }
                    val listener = object : MPVLib.EventObserver {
                        override fun event(eventId: Int) {
                            when (eventId) {
                                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> enqueue(token) { active ->
                                    current.localConfiguration?.subtitleConfigurations.orEmpty().forEach { sub ->
                                        runCatching { active.command(arrayOf("sub-add", localPath(sub.uri), "auto")) }
                                    }
                                    applyTracksOnWorker(active, selections)
                                    refreshMetadata(active, token)
                                    refreshPosition(active, token)
                                    refreshSubtitleText(active, token, force = true)
                                    publish(token) {
                                        status = Player.STATE_READY
                                        updatePause()
                                        changed()
                                    }
                                }
                                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> enqueue(token) { active ->
                                    refreshMetadata(active, token)
                                    refreshPosition(active, token, afterRestart = true)
                                    refreshSubtitleText(active, token)
                                    publish(token) {
                                        status = Player.STATE_READY
                                        playbackRestarted = true
                                        changed()
                                        requestFirstFrameCheck()
                                    }
                                }
                                MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG,
                                MPVLib.MpvEvent.MPV_EVENT_AUDIO_RECONFIG -> refreshTracksSoon()
                            }
                        }

                        override fun eventProperty(property: String) {
                            if (property == "sub-text") {
                                if (isCurrent(token) && subtitleRefreshQueued.compareAndSet(false, true)) {
                                    enqueue(token) { active ->
                                        subtitleRefreshQueued.set(false)
                                        refreshSubtitleText(active, token)
                                    }
                                }
                            } else {
                                // Changes are coalesced. No track enumeration in the position poll.
                                refreshTracksSoon()
                                if (property == "sid") enqueue(token) { active ->
                                    refreshSubtitleText(active, token, force = true)
                                }
                            }
                        }

                        override fun eventEndFile(reason: Int, error: Int) {
                            if (!isCurrent(token)) return
                            when (reason) {
                                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_EOF -> publish(token) {
                                    status = Player.STATE_ENDED
                                    pendingSeekRevision = null
                                    pendingSeekTargetMs = null
                                    if (durationMs != C.TIME_UNSET) positionMs = durationMs
                                    abandonFocus()
                                    changed()
                                }
                                MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR -> enqueue(token) {
                                    nativeFailure(token, IllegalStateException("MPV error $error"))
                                }
                            }
                        }
                    }
                    observer = listener
                    player.addObserver(listener)
                    // The upstream JNI wrapper defaults to verbose logging.
                    player.requestLogMessages("warn")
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
                    clipStart = current.clippingConfiguration.startPositionMs.coerceAtLeast(0)
                    clipEnd = current.clippingConfiguration.endPositionMs
                    opt("start", ((clipStart + initialPosition) / 1000.0).toString())
                    if (clipEnd != C.TIME_END_OF_SOURCE) opt("end", (clipEnd / 1000.0).toString())
                    player.init()
                    workerSurface?.takeIf { it.isValid }?.let { player.attachSurface(it) }
                    if (workerSurfaceSize.width > 0 && workerSurfaceSize.height > 0) {
                        player.setPropertyString("android-surface-size", "${workerSurfaceSize.width}x${workerSurfaceSize.height}")
                    }
                    appliedSurfaceRevision = workerSurfaceRevision
                    // Observe stable metadata, not every decoded frame.
                    for (property in listOf("track-list", "aid", "vid", "sid", "duration", "seekable", "sub-text")) {
                        player.observeProperty(property, MPVLib.MpvFormat.MPV_FORMAT_NONE)
                    }
                    player.setPropertyDouble("speed", initialSpeed)
                    player.setPropertyDouble("volume", initialVolume)
                    if (isCurrent(token)) {
                        workerMediaGeneration = token
                        player.command(arrayOf("loadfile", localPath(requireNotNull(current.localConfiguration).uri), "replace"))
                    }
                } catch (failure: Exception) {
                    nativeFailure(token, failure)
                } catch (failure: LinkageError) {
                    nativeFailure(token, failure)
                }
            }
        }
        schedulePoll()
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
        pendingSeekRevision = null
        pendingSeekTargetMs = null
        stopFirstFrameObserver()
        status = Player.STATE_IDLE
        error = PlaybackException(message, cause, PlaybackException.ERROR_CODE_UNSPECIFIED)
        abandonFocus()
    }

    /** Called by the Activity only when neither visible video nor background audio/PiP needs work. */
    fun setPlaybackActive(active: Boolean) {
        playbackActive = active
        schedulePoll()
    }

    private fun schedulePoll() {
        main.removeCallbacks(poll)
        if (!closed && playbackActive && wantsPlay &&
            (status == Player.STATE_READY || status == Player.STATE_BUFFERING) &&
            pollGeneration == null
        ) main.postDelayed(poll, 250L)
    }

    private val poll = Runnable {
        val token = generation
        if (!isCurrent(token) || !playbackActive || !wantsPlay || pollGeneration != null) return@Runnable
        pollGeneration = token
        nativeWorker.execute {
            try {
                if (isCurrent(token)) native?.let { refreshPosition(it, token) }
            } catch (failure: Exception) {
                if (isCurrent(token)) nativeFailure(token, failure)
            } catch (failure: LinkageError) {
                if (isCurrent(token)) nativeFailure(token, failure)
            } finally {
                publish(token) {
                    if (pollGeneration == token) pollGeneration = null
                    schedulePoll()
                }
            }
        }
    }

    // A periodic tick reads only the playback position. Metadata is event-driven.
    private fun refreshPosition(player: MPVLib, token: Long, afterRestart: Boolean = false) {
        val revision = workerPositionRevision
        val seekPending = workerSeekAwaitingRestart
        if (seekPending && player.getPropertyBoolean("seeking") == true) return
        val position = player.getPropertyDouble("time-pos")?.takeIf { it.isFinite() }?.let {
            ((it * 1000).toLong() - clipStart).coerceAtLeast(0L)
        } ?: return
        val confirmsSeek = seekPending && afterRestart
        if (confirmsSeek) workerSeekAwaitingRestart = false
        publish(token) {
            if (revision == positionRevision && (status != Player.STATE_ENDED || confirmsSeek)) {
                val next = if (durationMs != C.TIME_UNSET) position.coerceAtMost(durationMs) else position
                if (confirmsSeek && pendingSeekRevision == revision) {
                    pendingSeekRevision = null
                    pendingSeekTargetMs = null
                    confirmedSeekPositionMs = next
                }
                if (positionMs != next || confirmedSeekPositionMs != null) {
                    positionMs = next
                    changed()
                }
            }
        }
    }

    /**
     * MPV exposes the current subtitle as plain text (including ASS/SSA).
     * The native subtitle stays visible unless its exact active text has been
     * translated. No seek, pause, reload or timestamp rewriting is needed.
     * Bitmap/PGS tracks never expose translatable text and remain native.
     */
    private fun refreshSubtitleText(active: MPVLib, token: Long, force: Boolean = false) {
        val raw = runCatching { active.getPropertyString("sub-text") }.getOrNull().orEmpty()
        if (!force && raw == workerSubtitleText) return
        workerSubtitleText = raw
        val revision = ++workerSubtitleRevision
        if (workerSubtitleHidden) {
            runCatching { active.setPropertyString("sub-visibility", "yes") }
            workerSubtitleHidden = false
        }
        publish(token) {
            subtitleJob?.cancel()
            if (subtitleCues.cues.isNotEmpty()) {
                subtitleCues = CueGroup.EMPTY_TIME_ZERO
                changed()
            }
            if (raw.isBlank() || C.TRACK_TYPE_TEXT in selections.disabledTrackTypes) return@publish
            val source = SubtitleTranslationText.selectedFormat(tracks)?.language
            val target = ReiAnixAppLocales.selected(context)
            val seekRevision = positionRevision
            subtitleJob = subtitleScope.launch {
                val translated = try {
                    ReiAnixOnDeviceTranslation.from(context).translate(raw, target, source)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                } catch (_: LinkageError) {
                    null
                } ?: return@launch
                if (translated == raw.trim() || !isCurrent(token) ||
                    C.TRACK_TYPE_TEXT in selections.disabledTrackTypes ||
                    ReiAnixAppLocales.selected(context) != target
                ) return@launch
                enqueue(token) { player ->
                    // Re-read the native subtitle on the worker: a late
                    // translation must not replace a subsequent cue or seek.
                    if (workerSubtitleRevision != revision || positionRevision != seekRevision || workerSubtitleText != raw ||
                        runCatching { player.getPropertyString("sub-text") }.getOrNull() != raw ||
                        C.TRACK_TYPE_TEXT in selections.disabledTrackTypes
                    ) return@enqueue
                    val hidden = runCatching {
                        player.setPropertyString("sub-visibility", "no")
                        player.getPropertyBoolean("sub-visibility") == false
                    }.getOrDefault(false)
                    if (!hidden) {
                        // A failed verification must never leave the original invisible.
                        runCatching { player.setPropertyString("sub-visibility", "yes") }
                        return@enqueue
                    }
                    workerSubtitleHidden = true
                    publish(token) {
                        if (workerSubtitleRevision != revision || positionRevision != seekRevision ||
                            C.TRACK_TYPE_TEXT in selections.disabledTrackTypes
                        ) return@publish
                        subtitleCues = CueGroup(
                            listOf(Cue.Builder().setText(SubtitleTranslationText.attributed(translated)).build()),
                            positionMs * 1000L,
                        )
                        changed()
                    }
                }
            }
        }
    }

    private fun refreshMetadata(player: MPVLib, token: Long) {
        val fullDuration = player.getPropertyDouble("duration")?.takeIf { it.isFinite() && it >= 0 }
            ?.let { (it * 1000).toLong() }
        val duration = fullDuration?.let {
            ((if (clipEnd == C.TIME_END_OF_SOURCE) it else minOf(it, clipEnd)) - clipStart).coerceAtLeast(0L)
        }
        val canSeek = player.getPropertyBoolean("seekable") == true
        val width = player.getPropertyInt("dwidth") ?: 0
        val height = player.getPropertyInt("dheight") ?: 0
        val newVideo = if (width > 0 && height > 0) VideoSize(width, height) else null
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
                    "hdmv_pgs_subtitle", "pgssub" -> "application/pgs"
                    "dvd_subtitle", "dvdsub" -> "application/vobsub"
                    "dvb_subtitle", "dvbsub" -> "application/dvbsubs"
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
        val newTracks = Tracks(groups)
        publish(token) {
            val differs = (duration != null && duration != durationMs) || seekable != canSeek ||
                (newVideo != null && newVideo != video) || tracks != newTracks
            if (duration != null) durationMs = duration
            seekable = canSeek
            if (!canSeek) {
                pendingSeekRevision = null
                pendingSeekTargetMs = null
            }
            if (newVideo != null) video = newVideo
            tracks = newTracks
            if (differs) changed()
            if (!firstFrameReported && newVideo != null) requestFirstFrameCheck()
        }
    }

    override fun handleSetTrackSelectionParameters(parameters: TrackSelectionParameters): ListenableFuture<*> {
        val previous = selections
        val textChanged = previous.preferredTextLanguages != parameters.preferredTextLanguages ||
            (C.TRACK_TYPE_TEXT in previous.disabledTrackTypes) != (C.TRACK_TYPE_TEXT in parameters.disabledTrackTypes) ||
            previous.overrides.values.filter { it.mediaTrackGroup.type == C.TRACK_TYPE_TEXT } !=
                parameters.overrides.values.filter { it.mediaTrackGroup.type == C.TRACK_TYPE_TEXT }
        selections = parameters
        if (textChanged) {
            subtitleJob?.cancel()
            subtitleCues = CueGroup.EMPTY_TIME_ZERO
        }
        if (status != Player.STATE_IDLE) {
            val token = generation
            enqueue(token) { active ->
                applyTracksOnWorker(active, parameters)
                refreshMetadata(active, token)
                if (textChanged) refreshSubtitleText(active, token, force = true)
            }
        }
        return done()
    }

    private fun applyTracksOnWorker(player: MPVLib, selections: TrackSelectionParameters) {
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

    fun relativeSeekBasePositionMs(): Long = pendingSeekTargetMs ?: currentPosition

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
        if (!seekable || item == null || mediaItemIndex != 0) return done()
        val target = if (positionMs == C.TIME_UNSET) 0L else positionMs.coerceAtLeast(0)
        val destination = if (durationMs == C.TIME_UNSET) target else target.coerceAtMost(durationMs)
        subtitleJob?.cancel()
        subtitleCues = CueGroup.EMPTY_TIME_ZERO
        val revision = ++positionRevision
        pendingSeekRevision = revision
        pendingSeekTargetMs = destination
        enqueue { active ->
            // Discard superseded scrubbing requests before invoking the decoder.
            if (revision == positionRevision) {
                workerPositionRevision = revision
                workerSeekAwaitingRestart = true
                workerSubtitleRevision++
                workerSubtitleText = ""
                if (workerSubtitleHidden) {
                    runCatching { active.setPropertyString("sub-visibility", "yes") }
                    workerSubtitleHidden = false
                }
                active.command(arrayOf("seek", ((clipStart + destination) / 1000.0).toString(), "absolute+exact"))
            }
        }
        return done()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
        wantsPlay = playWhenReady
        updatePause()
        schedulePoll()
        return done()
    }

    private fun updatePause() {
        if (status == Player.STATE_IDLE || status == Player.STATE_ENDED) return
        if (wantsPlay && focusEnabled && !focusHeld) {
            val request = focusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE).build())
                .setOnAudioFocusChangeListener({ change ->
                    if (change < 0) {
                        wantsPlay = false
                        enqueue { it.setPropertyBoolean("pause", true) }
                        abandonFocus()
                        changed()
                    }
                }, main).build().also { focusRequest = it }
            focusHeld = audioManager.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (!focusHeld) wantsPlay = false
        }
        val pause = !wantsPlay
        val token = generation
        enqueue(token) { active ->
            active.setPropertyBoolean("pause", pause)
            if (pause) refreshPosition(active, token)
        }
        if (pause) abandonFocus()
        schedulePoll()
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
        val value = speed.speed.toDouble()
        enqueue { it.setPropertyDouble("speed", value) }
        return done()
    }

    override fun handleSetVolume(volume: Float, volumeOperationType: Int): ListenableFuture<*> {
        this.volume = volume.coerceIn(0f, 1f)
        val value = this.volume * 100.0
        enqueue { it.setPropertyDouble("volume", value) }
        return done()
    }

    // A playback-restart event is not proof that Android has displayed the
    // decoded frame. Wait for the actual TextureView update, final layout and
    // the corresponding surface size sent to MPV. No timer or frame polling.
    private fun stopFirstFrameObserver() {
        firstFrameObserver?.let { if (it.isAlive) it.removeOnPreDrawListener(firstFramePreDraw) }
        firstFrameObserver = null
    }

    private fun requestFirstFrameCheck() {
        if (closed || firstFrameReported || !playbackRestarted) return
        val view = texture
        if (view == null) {
            maybeReportFirstFrame()
            return
        }
        val observer = view.viewTreeObserver
        if (observer.isAlive && firstFrameObserver !== observer) {
            stopFirstFrameObserver()
            observer.addOnPreDrawListener(firstFramePreDraw)
            firstFrameObserver = observer
        }
        // Also handles a paused first frame already delivered before metadata.
        view.postInvalidateOnAnimation()
    }

    private fun maybeReportFirstFrame() {
        if (closed || firstFrameReported || !playbackRestarted ||
            status != Player.STATE_READY || video.width <= 0 || video.height <= 0 ||
            surface?.isValid != true) return
        val view = texture
        if (view != null) {
            if (!view.isAvailable || !view.isShown ||
                outputSize.width <= 0 || outputSize.height <= 0 ||
                view.width != outputSize.width || view.height != outputSize.height ||
                renderedGeneration != generation ||
                renderedSurfaceRevision != surfaceRevision ||
                appliedSurfaceRevision != surfaceRevision) return
            // PlayerView requests a new aspect-ratio layout on VIDEO_SIZE_CHANGED.
            // Do not reveal a frame while the old geometry is still in use.
            var ancestor: View? = view
            while (ancestor != null) {
                if (ancestor.isLayoutRequested) return
                ancestor = ancestor.parent as? View
            }
        }
        firstFrameReported = true
        stopFirstFrameObserver()
        firstFrame = true
        changed()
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
            val revision = ++surfaceRevision
            nativeWorker.execute {
                workerSurfaceSize = Size(w, h)
                workerSurfaceRevision = revision
                runCatching {
                    native?.let {
                        if (w > 0 && h > 0) {
                            it.setPropertyString("android-surface-size", "${w}x${h}")
                            appliedSurfaceRevision = revision
                        }
                    }
                }.onFailure { Log.w("ReiAnixMpv", "Surface resize failed", it) }
            }
            changed()
        }
        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
            // Keep the SurfaceTexture alive until the serial native detach has completed.
            val releaseTexture = previousListener?.onSurfaceTextureDestroyed(st) ?: true
            replaceSurface(null, false, 0, 0, if (releaseTexture) st else null)
            return false
        }
        override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
            previousListener?.onSurfaceTextureUpdated(st)
            if (!firstFrameReported && texture?.surfaceTexture === st &&
                workerMediaGeneration == generation &&
                appliedSurfaceRevision == surfaceRevision) {
                renderedGeneration = generation
                renderedSurfaceRevision = surfaceRevision
                // Do not dispatch player events reentrantly from TextureView.draw.
                val token = generation
                main.post { if (isCurrent(token)) maybeReportFirstFrame() }
            }
        }
    }

    private fun replaceSurface(
        next: Surface?, owned: Boolean, width: Int, height: Int, releaseTexture: SurfaceTexture? = null,
    ) {
        surface = next
        val revision = ++surfaceRevision
        renderedSurfaceRevision = -1L
        renderedGeneration = -1L
        firstFrameReported = false
        stopFirstFrameObserver()
        outputSize = Size(width.coerceAtLeast(0), height.coerceAtLeast(0))
        // Surface teardown is never skipped, including after a generation change.
        nativeWorker.execute {
            val previous = workerSurface
            try {
                if (previous != null) native?.detachSurface()
            } catch (failure: Exception) {
                Log.w("ReiAnixMpv", "Surface detach failed", failure)
            } catch (failure: LinkageError) {
                Log.w("ReiAnixMpv", "Surface detach failed", failure)
            } finally {
                if (workerOwnsSurface && previous !== next) previous?.release()
                releaseTexture?.release()
            }
            workerSurface = next
            workerOwnsSurface = owned
            workerSurfaceSize = Size(width.coerceAtLeast(0), height.coerceAtLeast(0))
            workerSurfaceRevision = revision
            appliedSurfaceRevision = -1L
            try {
                if (next?.isValid == true) {
                    native?.attachSurface(next)
                    native?.let {
                        if (width > 0 && height > 0) {
                            it.setPropertyString("android-surface-size", "${width}x${height}")
                            appliedSurfaceRevision = revision
                        }
                    }
                }
            } catch (failure: Exception) {
                Log.w("ReiAnixMpv", "Surface attach failed", failure)
            } catch (failure: LinkageError) {
                Log.w("ReiAnixMpv", "Surface attach failed", failure)
            }
        }
        if (next != null) requestFirstFrameCheck()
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
        stopFirstFrameObserver()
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
        subtitleScope.cancel()
        closed = true
        destroyNative()
        clearOutput()
        main.removeCallbacksAndMessages(null)
        return done()
    }

    private fun destroyNative() {
        subtitleJob?.cancel()
        subtitleCues = CueGroup.EMPTY_TIME_ZERO
        generation++
        pendingSeekRevision = null
        pendingSeekTargetMs = null
        confirmedSeekPositionMs = null
        firstFrame = false
        firstFrameReported = false
        playbackRestarted = false
        renderedGeneration = -1L
        renderedSurfaceRevision = -1L
        stopFirstFrameObserver()
        main.removeCallbacks(poll)
        pollGeneration = null
        abandonFocus()
        nativeWorker.execute { destroyOnWorker() }
    }

    private fun destroyOnWorker() {
        workerSubtitleRevision++
        workerSubtitleText = ""
        workerSubtitleHidden = false
        workerSeekAwaitingRestart = false
        workerMediaGeneration = -1L
        appliedSurfaceRevision = -1L
        val old = native
        native = null
        val oldObserver = observer
        observer = null
        try {
            oldObserver?.let { old?.removeObserver(it) }
            old?.destroy()
        } catch (failure: Exception) {
            Log.w("ReiAnixMpv", "Native release failed", failure)
        } catch (failure: LinkageError) {
            Log.w("ReiAnixMpv", "Native release failed", failure)
        } finally {
            descriptors.forEach { runCatching { it.close() } }
            descriptors.clear()
        }
    }
}
