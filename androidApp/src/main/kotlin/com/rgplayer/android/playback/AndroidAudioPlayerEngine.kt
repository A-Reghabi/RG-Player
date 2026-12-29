package com.rgplayer.android.playback

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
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
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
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
    private var currentSpeed: Float = 1.0f
    private var completionDispatched: Boolean = false
    private var isReleased: Boolean = false
    private var trackLoadGeneration: Long = 0L
    private var activeTrackId: String? = null

    private var pollingJob: Job? = null
    private var loadMediaJob: Job? = null
    private val notificationArtCache = LruCache<String, ByteArray>(16)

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
                    val endedId = player.currentMediaItem?.mediaId
                    if (activeTrackId != null && endedId != null && endedId != activeTrackId) {
                        return
                    }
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
                    controller.setPlaybackParameters(PlaybackParameters(currentSpeed, 1.0f))
                    flushPendingTrack(controller)
                } catch (_: Exception) {
                    val local = createFallbackPlayer()
                    fallbackPlayer = local
                    local.addListener(playerListener)
                    local.volume = currentVolume
                    local.setPlaybackParameters(PlaybackParameters(currentSpeed, 1.0f))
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
        play(track, 0L)
    }

    override fun play(track: Track, startPositionMs: Long) {
        runOnMain {
            if (isReleased) return@runOnMain
            completionDispatched = false
            pendingAutoPlay = true
            val initialPos = startPositionMs.coerceAtLeast(0L)
            pendingSeekMs = initialPos.takeIf { it > 0L }

            _playbackState.update {
                it.copy(
                    currentTrack = track,
                    isPlaying = false,
                    positionMs = initialPos,
                    durationMs = track.durationMs.coerceAtLeast(0L),
                    playbackSpeed = currentSpeed,
                    isBuffering = true,
                    errorMessage = null,
                )
            }

            val player = activePlayer()
            if (player != null) {
                startTrackOnPlayer(player, track, autoPlay = true, seekMs = initialPos.takeIf { it > 0L })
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
        val gen = ++trackLoadGeneration
        loadMediaJob?.cancel()
        activeTrackId = track.id

        // Immediately bind & prepare MediaItem on Main thread so pause()/seekTo()/STATE_ENDED
        // never race with asynchronous artwork decoding!
        val cacheKey = track.artworkPath?.takeIf { it.isNotBlank() } ?: track.localUri
        val cachedArt = notificationArtCache.get(cacheKey)
        try {
            val active = activePlayer() ?: player
            val mediaItem = buildMediaItem(track, cachedArt)
            active.setMediaItem(mediaItem)
            active.volume = currentVolume
            active.setPlaybackParameters(PlaybackParameters(currentSpeed, 1.0f))
            active.prepare()
            if (seekMs != null && seekMs > 0L) {
                active.seekTo(seekMs)
            }
            if (autoPlay) {
                active.play()
                startPositionPolling()
            } else {
                active.pause()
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
            return
        }

        // If artwork wasn't cached yet, decode & scale on IO thread and attach to MediaSession overlay seamlessly
        if (cachedArt == null) {
            loadMediaJob = scope.launch {
                val scaledArtworkBytes = withContext(Dispatchers.IO) {
                    loadNotificationArtworkBytes(track)
                }
                if (isReleased || gen != trackLoadGeneration || activeTrackId != track.id) return@launch
                if (scaledArtworkBytes != null && scaledArtworkBytes.isNotEmpty()) {
                    RgPlayerPlaybackService.updateActiveArtwork(track.id, scaledArtworkBytes)
                }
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

    override fun setPlaybackSpeed(speed: Float) {
        runOnMain {
            if (isReleased) return@runOnMain
            val clamped = speed.coerceIn(0.5f, 2.5f)
            currentSpeed = clamped
            // Media3 ExoPlayer uses built-in Sonic time-stretching: pitch = 1.0f preserves natural pitch
            activePlayer()?.setPlaybackParameters(PlaybackParameters(clamped, 1.0f))
            _playbackState.update { it.copy(playbackSpeed = clamped) }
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
    private fun buildMediaItem(track: Track, artworkBytes: ByteArray?): MediaItem {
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

        // Provide scaled JPEG artwork bytes directly (safe for Android Binder IPC & SystemUI notifications;
        // avoids file:// URIs which Android's notification shade cannot access across process boundaries).
        if (artworkBytes != null && artworkBytes.isNotEmpty()) {
            metadataBuilder.setArtworkData(
                artworkBytes,
                MediaMetadata.PICTURE_TYPE_FRONT_COVER,
            )
        }

        val itemBuilder = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(mediaUri)
            .setMediaMetadata(metadataBuilder.build())

        resolveExplicitMimeType(track.fileName)?.let { itemBuilder.setMimeType(it) }
        return itemBuilder.build()
    }

    private fun loadNotificationArtworkBytes(track: Track): ByteArray? {
        val cacheKey = track.artworkPath?.takeIf { it.isNotBlank() } ?: track.localUri
        notificationArtCache.get(cacheKey)?.let { return it }

        val rawBytes: ByteArray? = runCatching {
            val cachedFile = track.artworkPath
                ?.takeIf { it.isNotBlank() }
                ?.let(::File)
                ?.takeIf { it.exists() && it.isFile && it.length() > 0L }
            if (cachedFile != null) {
                cachedFile.readBytes()
            } else {
                extractEmbeddedArtwork(track.localUri)
            }
        }.getOrNull()

        if (rawBytes == null || rawBytes.isEmpty()) return null
        val scaled = scaleArtworkForNotification(rawBytes) ?: return null
        notificationArtCache.put(cacheKey, scaled)
        return scaled
    }

    private fun extractEmbeddedArtwork(localUri: String): ByteArray? {
        if (localUri.isBlank()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            if (localUri.startsWith("content://", ignoreCase = true)) {
                retriever.setDataSource(appContext, Uri.parse(localUri))
            } else {
                val path = if (localUri.startsWith("file://", ignoreCase = true)) {
                    Uri.parse(localUri).path ?: localUri
                } else {
                    localUri
                }
                retriever.setDataSource(path)
            }
            retriever.embeddedPicture
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun scaleArtworkForNotification(rawBytes: ByteArray): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (w <= 0 || h <= 0) return@runCatching null

        var sampleSize = 1
        while (maxOf(w / sampleSize, h / sampleSize) > NOTIFICATION_ART_MAX_PX * 2) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            },
        ) ?: return@runCatching null

        val maxDim = maxOf(decoded.width, decoded.height)
        val finalBitmap = if (maxDim > NOTIFICATION_ART_MAX_PX) {
            val scale = NOTIFICATION_ART_MAX_PX.toFloat() / maxDim.toFloat()
            val tw = (decoded.width * scale).toInt().coerceAtLeast(1)
            val th = (decoded.height * scale).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, tw, th, true).also {
                if (it !== decoded) decoded.recycle()
            }
        } else {
            decoded
        }
        try {
            val out = ByteArrayOutputStream()
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            out.toByteArray().takeIf { it.isNotEmpty() && it.size <= MAX_NOTIFICATION_ART_BYTES }
        } finally {
            finalBitmap.recycle()
        }
    }.getOrNull()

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
        private const val NOTIFICATION_ART_MAX_PX = 512
        private const val MAX_NOTIFICATION_ART_BYTES = 350 * 1024
    }
}
