package com.rgplayer.shared.playback

import com.rgplayer.shared.model.PlaybackState
import com.rgplayer.shared.model.Track
import kotlinx.coroutines.flow.StateFlow

interface AudioPlayerEngine {
    val playbackState: StateFlow<PlaybackState>
    var onTrackCompleted: (() -> Unit)?
    var onNextRequested: (() -> Unit)?
    var onPreviousRequested: (() -> Unit)?

    fun play(track: Track)
    fun play(track: Track, startPositionMs: Long) {
        play(track)
        if (startPositionMs > 0L) {
            seekTo(startPositionMs)
        }
    }
    fun pause()
    fun resume()
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun setVolume(volume: Float)
    fun setPlaybackSpeed(speed: Float) {}
    fun stop()
    fun release()
}
