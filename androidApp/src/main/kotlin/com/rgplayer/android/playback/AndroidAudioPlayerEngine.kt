package com.rgplayer.android.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.rgplayer.shared.model.PlaybackState
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.playback.AudioPlayerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class AndroidAudioPlayerEngine(context: Context) : AudioPlayerEngine {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    override var onTrackCompleted: (() -> Unit)? = null

    override var onNextRequested: (() -> Unit)? = null
        set(value) {
            field = value
            RgPlayerPlaybackService.onNextRequested = value
        }

    override var onPreviousRequested: (() -> Unit)? = null
        set(value) {
            field = value
            RgPlayerPlaybackService.onPreviousRequested = value
        }

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var fallbackPlayer: ExoPlayer? = null

    private var pendingTrack: Track? = null
    private var pendingAutoPlay: Boolean = true
    private var pendingSeekMs: Long? = null
    private var currentVolume: Float = 1.0f
    private var completionDispatched: Boolean = false
    private var isReleased: Boolean = false

    private var pollingJob: Job? = null

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val player = activePlayer() ?: return
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    _playbackState.update { it.copy(isBuffering = true) }
                }
                Player.STATE_READY -> {
                    val dur = resolveDurationMs(player)
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    _playbackState.update {
                        it.copy(
                            isBuffering = false,
                            durationMs = dur,
                            positionMs = pos,
                            errorMessage = null,
                        )
                    }
                    if (player.isPlaying) {
                        startPositionPolling()
                    }
                }
                Player.STATE_ENDED -> {
                    stopPositionPolling()
                    val dur = resolveDurationMs(player)
                    _playbackState.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            durationMs = dur,
                            positionMs = dur,
                        )
                    }
                    if (!completionDispatched) {
                        completionDispatched = true
                        onTrackCompleted?.invoke()
                    }
                }
                Player.STATE_IDLE -> {
                    stopPositionPolling()
                    _playbackState.update {
                        it.copy(isPlaying = false, isBuffering = false)
                    }
                }
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playbackState.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startPositionPolling()
            } else {
                stopPositionPolling()
                activePlayer()?.let { player ->
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    _playbackState.update { it.copy(positionMs = pos) }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopPositionPolling()
            val message = error.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "Playback error (${error.errorCodeName})"
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = message,
                )
            }
        }
    }

    init {
        runOnMain { connectToService() }
    }

    private fun connectToService() {
        if (isReleased || controllerFuture != null) return
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, RgPlayerPlaybackService::class.java),
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (isReleased) {
                    MediaController.releaseFuture(future)
                    return@addListener
                }
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    controller.volume = currentVolume
                    flushPendingTrack(controller)
                } catch (_: Exception) {
                    val local = createFallbackPlayer()
                    fallbackPlayer = local
                    local.addListener(playerListener)
                    local.volume = currentVolume
                    flushPendingTrack(local)
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    @OptIn(UnstableApi::class)
    private fun createFallbackPlayer(): ExoPlayer {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(appContext, extractorsFactory))
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    private fun activePlayer(): Player? = mediaController ?: fallbackPlayer

    private fun flushPendingTrack(player: Player) {
        val track = pendingTrack ?: return
        val autoPlay = pendingAutoPlay
        val seekMs = pendingSeekMs
        pendingTrack = null
        pendingSeekMs = null
        startTrackOnPlayer(player, track, autoPlay, seekMs)
    }

    override fun play(track: Track) {
        runOnMain {
            if (isReleased) return@runOnMain
            completionDispatched = false
            pendingAutoPlay = true
            pendingSeekMs = null

            _playbackState.update {
                it.copy(
                    currentTrack = track,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = track.durationMs.coerceAtLeast(0L),
                    isBuffering = true,
                    errorMessage = null,
                )
            }

            val player = activePlayer()
            if (player != null) {
                startTrackOnPlayer(player, track, autoPlay = true, seekMs = null)
            } else {
                pendingTrack = track
                connectToService()
            }
        }
    }

    private fun startTrackOnPlayer(
        player: Player,
        track: Track,
        autoPlay: Boolean,
        seekMs: Long?,
    ) {
        try {
            val mediaItem = buildMediaItem(track)
            player.setMediaItem(mediaItem)
            player.volume = currentVolume
            player.prepare()
            if (seekMs != null && seekMs > 0L) {
                player.seekTo(seekMs)
            }
            if (autoPlay) {
                player.play()
                startPositionPolling()
            } else {
                player.pause()
            }
        } catch (t: Throwable) {
            stopPositionPolling()
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    errorMessage = t.localizedMessage ?: "Failed to load track: ${track.title}",
                )
            }
        }
    }

    override fun pause() {
        runOnMain {
            if (isReleased) return@runOnMain
            pendingAutoPlay = false
            activePlayer()?.pause()
            stopPositionPolling()
            _playbackState.update { it.copy(isPlaying = false) }
        }
    }

    override fun resume() {
        runOnMain {
            if (isReleased) return@runOnMain
            pendingAutoPlay = true
            val player = activePlayer()
            if (player != null) {
                if (player.playbackState == Player.STATE_ENDED) {
                    completionDispatched = false
                    player.seekTo(0L)
                }
                player.play()
                startPositionPolling()
            } else if (pendingTrack == null) {
                _playbackState.value.currentTrack?.let { play(it) }
            }
        }
    }

    override fun togglePlayPause() {
        runOnMain {
            if (isReleased) return@runOnMain
            val playing = activePlayer()?.isPlaying ?: _playbackState.value.isPlaying
            if (playing) {
                pause()
            } else {
                resume()
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        runOnMain {
            if (isReleased) return@runOnMain
            val clamped = positionMs.coerceAtLeast(0L)
            completionDispatched = false
            val player = activePlayer()
            if (player != null) {
                player.seekTo(clamped)
            } else {
                pendingSeekMs = clamped
            }
            _playbackState.update { it.copy(positionMs = clamped) }
        }
    }

    override fun setVolume(volume: Float) {
        runOnMain {
            if (isReleased) return@runOnMain
            val clamped = volume.coerceIn(0f, 1f)
            currentVolume = clamped
            activePlayer()?.volume = clamped
            _playbackState.update { it.copy(volume = clamped) }
        }
    }

    override fun stop() {
        runOnMain {
            if (isReleased) return@runOnMain
            pendingTrack = null
            pendingSeekMs = null
            pendingAutoPlay = false
            completionDispatched = false
            stopPositionPolling()
            activePlayer()?.let { player ->
                player.stop()
                player.clearMediaItems()
            }
            _playbackState.value = PlaybackState(volume = currentVolume)
        }
    }

    override fun release() {
        runOnMain {
            if (isReleased) return@runOnMain
            isReleased = true
            pendingTrack = null
            stopPositionPolling()
            scope.cancel()

            mediaController?.removeListener(playerListener)
            mediaController = null
            controllerFuture?.let { MediaController.releaseFuture(it) }
            controllerFuture = null

            fallbackPlayer?.let { player ->
                player.removeListener(playerListener)
                player.release()
            }
            fallbackPlayer = null

            if (RgPlayerPlaybackService.onNextRequested === onNextRequested) {
                RgPlayerPlaybackService.onNextRequested = null
            }
            if (RgPlayerPlaybackService.onPreviousRequested === onPreviousRequested) {
                RgPlayerPlaybackService.onPreviousRequested = null
            }
            onTrackCompleted = null
            onNextRequested = null
            onPreviousRequested = null
        }
    }

    private fun startPositionPolling() {
        if (pollingJob?.isActive == true || isReleased) return
        pollingJob = scope.launch {
            while (isActive) {
                val player = activePlayer()
                if (player == null) break
                val pos = player.currentPosition.coerceAtLeast(0L)
                val dur = resolveDurationMs(player)
                _playbackState.update { state ->
                    if (state.positionMs != pos || state.durationMs != dur) {
                        state.copy(positionMs = pos, durationMs = dur)
                    } else {
                        state
                    }
                }
                if (!player.isPlaying) break
                delay(POSITION_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopPositionPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private fun resolveDurationMs(player: Player): Long {
        val playerDur = player.duration
        if (playerDur != C.TIME_UNSET && playerDur > 0L) {
            return playerDur
        }
        return _playbackState.value.currentTrack?.durationMs?.takeIf { it > 0L }
            ?: _playbackState.value.durationMs
    }

    @OptIn(UnstableApi::class)
    private fun buildMediaItem(track: Track): MediaItem {
        val mediaUri = resolveMediaUri(track.localUri)
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(track.title)
            .setDisplayTitle(track.title)
            .setArtist(track.artist)
            .setSubtitle(track.artist)
            .setAlbumTitle(track.album.ifBlank { null })
            .setAlbumArtist(track.albumArtist.ifBlank { null })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)

        val artworkFile = track.artworkPath
            ?.takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.isFile }

        if (artworkFile != null) {
            metadataBuilder.setArtworkUri(Uri.fromFile(artworkFile))
            runCatching {
                if (artworkFile.length() in 1L..MAX_INLINE_ARTWORK_BYTES) {
                    metadataBuilder.setArtworkData(
                        artworkFile.readBytes(),
                        MediaMetadata.PICTURE_TYPE_FRONT_COVER,
                    )
                }
            }
        }

        val itemBuilder = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(mediaUri)
            .setMediaMetadata(metadataBuilder.build())

        resolveExplicitMimeType(track.fileName)?.let { itemBuilder.setMimeType(it) }
        return itemBuilder.build()
    }

    private fun resolveExplicitMimeType(fileName: String): String? {
        return when (fileName.substringAfterLast('.', "").lowercase()) {
            "m4b", "m4a", "mp4" -> MimeTypes.AUDIO_MP4
            "aac" -> MimeTypes.AUDIO_AAC
            "mka" -> MimeTypes.AUDIO_MATROSKA
            "webm" -> MimeTypes.AUDIO_WEBM
            else -> null
        }
    }

    private fun resolveMediaUri(localUri: String): Uri {
        return when {
            localUri.startsWith("content://", ignoreCase = true) ||
                localUri.startsWith("file://", ignoreCase = true) ||
                localUri.startsWith("http://", ignoreCase = true) ||
                localUri.startsWith("https://", ignoreCase = true) -> Uri.parse(localUri)
            else -> Uri.fromFile(File(localUri))
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private const val POSITION_POLL_INTERVAL_MS = 250L
        private const val MAX_INLINE_ARTWORK_BYTES = 2L * 1024L * 1024L
    }
}
