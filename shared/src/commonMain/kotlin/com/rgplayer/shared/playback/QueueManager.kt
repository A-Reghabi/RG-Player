package com.rgplayer.shared.playback

import com.rgplayer.shared.model.PlaybackContext
import com.rgplayer.shared.model.QueueState
import com.rgplayer.shared.model.RepeatMode
import com.rgplayer.shared.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

/**
 * dual-layer dual-layer queue engine:
 *  1. `userQueue` ("Next in Queue"): Explicitly queued tracks via swipe-to-queue or menu.
 *     Always consumed BEFORE context tracks, even when shuffle is enabled!
 *  2. `contextUpcoming` ("Next from: <Playlist>"): Remaining tracks from the active playback context.
 */
class QueueManager {
    private val _state = MutableStateFlow(QueueState())
    val state: StateFlow<QueueState> = _state.asStateFlow()

    private var originalContextTracks: List<Track> = emptyList()
    private var orderedContextTracks: List<Track> = emptyList()
    private var currentContextIndex: Int = -1
    private var lastContextTrackId: String? = null
    private val userQueue = mutableListOf<Track>()
    private val history = mutableListOf<Track>()
    private val historyFromUserQueue = mutableListOf<Boolean>()
    private var currentTrack: Track? = null
    private var currentFromUserQueue: Boolean = false
    private var context: PlaybackContext? = null
    private var shuffleEnabled: Boolean = false
    private var repeatMode: RepeatMode = RepeatMode.OFF

    fun playFromContext(
        tracks: List<Track>,
        startIndex: Int,
        playbackContext: PlaybackContext,
    ): Track? {
        if (tracks.isEmpty() || startIndex !in tracks.indices) return null
        originalContextTracks = tracks.toList()
        context = playbackContext

        val selected = tracks[startIndex]
        if (shuffleEnabled) {
            val rest = tracks.filterIndexed { idx, _ -> idx != startIndex }.shuffled(Random.Default)
            orderedContextTracks = listOf(selected) + rest
            currentContextIndex = 0
        } else {
            orderedContextTracks = originalContextTracks
            currentContextIndex = startIndex
        }

        currentTrack?.let {
            history.add(it)
            historyFromUserQueue.add(currentFromUserQueue)
        }
        currentTrack = selected
        currentFromUserQueue = false
        lastContextTrackId = selected.id
        emitState()
        return selected
    }

    /** Swipe-to-queue / "Add to Queue": appends to explicit userQueue. */
    fun addToQueue(track: Track) {
        userQueue.add(track)
        emitState()
    }

    /** Play immediately after current track (front of userQueue). */
    fun playNext(track: Track) {
        userQueue.add(0, track)
        emitState()
    }

    fun removeFromUserQueue(index: Int) {
        if (index in userQueue.indices) {
            userQueue.removeAt(index)
            emitState()
        }
    }

    fun reorderUserQueue(fromIndex: Int, toIndex: Int) {
        if (fromIndex in userQueue.indices && toIndex in userQueue.indices && fromIndex != toIndex) {
            val item = userQueue.removeAt(fromIndex)
            userQueue.add(toIndex, item)
            emitState()
        }
    }

    fun clearUserQueue() {
        userQueue.clear()
        emitState()
    }

    fun nextTrack(autoAdvance: Boolean = false): Track? {
        if (autoAdvance && repeatMode == RepeatMode.ONE && currentTrack != null) {
            return currentTrack
        }

        val previous = currentTrack
        if (userQueue.isNotEmpty()) {
            previous?.let {
                history.add(it)
                historyFromUserQueue.add(currentFromUserQueue)
            }
            currentTrack = userQueue.removeAt(0)
            currentFromUserQueue = true
            emitState()
            return currentTrack
        }

        if (orderedContextTracks.isEmpty()) return null

        val nextIdx = currentContextIndex + 1
        return when {
            nextIdx in orderedContextTracks.indices -> {
                previous?.let {
                    history.add(it)
                    historyFromUserQueue.add(currentFromUserQueue)
                }
                currentContextIndex = nextIdx
                currentTrack = orderedContextTracks[currentContextIndex]
                currentFromUserQueue = false
                lastContextTrackId = currentTrack?.id
                emitState()
                currentTrack
            }
            repeatMode == RepeatMode.ALL -> {
                previous?.let {
                    history.add(it)
                    historyFromUserQueue.add(currentFromUserQueue)
                }
                currentContextIndex = 0
                currentTrack = orderedContextTracks[0]
                currentFromUserQueue = false
                lastContextTrackId = currentTrack?.id
                emitState()
                currentTrack
            }
            else -> null
        }
    }

    fun previousTrack(): Track? {
        if (history.isNotEmpty()) {
            val prev = history.removeAt(history.lastIndex)
            val prevFromQueue = if (historyFromUserQueue.isNotEmpty()) {
                historyFromUserQueue.removeAt(historyFromUserQueue.lastIndex)
            } else {
                false
            }
            val idxInContext = orderedContextTracks.indexOfFirst { it.id == prev.id }
            if (!prevFromQueue && idxInContext >= 0) {
                currentContextIndex = idxInContext
                lastContextTrackId = prev.id
            }
            currentTrack = prev
            currentFromUserQueue = prevFromQueue
            emitState()
            return prev
        }
        if (orderedContextTracks.isNotEmpty() && currentContextIndex > 0) {
            currentContextIndex -= 1
            currentTrack = orderedContextTracks[currentContextIndex]
            currentFromUserQueue = false
            lastContextTrackId = currentTrack?.id
            emitState()
            return currentTrack
        }
        return currentTrack
    }

    fun jumpToUserQueueItem(index: Int): Track? {
        if (index !in userQueue.indices) return null
        currentTrack?.let {
            history.add(it)
            historyFromUserQueue.add(currentFromUserQueue)
        }
        val chosen = userQueue.removeAt(index)
        // Drop earlier queued items automatically when tapping deeper into Next in Queue
        repeat(index) {
            if (userQueue.isNotEmpty()) userQueue.removeAt(0)
        }
        currentTrack = chosen
        currentFromUserQueue = true
        emitState()
        return chosen
    }

    fun jumpToContextUpcomingItem(offsetIndex: Int): Track? {
        val targetIndex = currentContextIndex + 1 + offsetIndex
        if (targetIndex !in orderedContextTracks.indices) return null
        currentTrack?.let {
            history.add(it)
            historyFromUserQueue.add(currentFromUserQueue)
        }
        currentContextIndex = targetIndex
        currentTrack = orderedContextTracks[targetIndex]
        currentFromUserQueue = false
        lastContextTrackId = currentTrack?.id
        emitState()
        return currentTrack
    }

    fun toggleShuffle(): Boolean {
        shuffleEnabled = !shuffleEnabled
        val active = currentTrack
        // If currently playing an explicit user-queued track outside the playlist context,
        // keep anchoring shuffle state to the last played context track so upcoming order resumes cleanly!
        val anchorId = active?.takeIf { cur -> originalContextTracks.any { it.id == cur.id } }?.id
            ?: lastContextTrackId
        if (originalContextTracks.isNotEmpty()) {
            if (shuffleEnabled) {
                val anchorTrack = anchorId?.let { id -> originalContextTracks.firstOrNull { it.id == id } }
                val rest = originalContextTracks.filter { it.id != anchorTrack?.id }.shuffled(Random.Default)
                if (anchorTrack != null) {
                    orderedContextTracks = listOf(anchorTrack) + rest
                    currentContextIndex = 0
                } else {
                    orderedContextTracks = rest
                    currentContextIndex = -1
                }
            } else {
                orderedContextTracks = originalContextTracks
                val anchorIdx = anchorId?.let { id -> orderedContextTracks.indexOfFirst { it.id == id } } ?: -1
                currentContextIndex = if (anchorIdx >= 0) anchorIdx else -1
            }
        }
        emitState()
        return shuffleEnabled
    }

    fun cycleRepeatMode(): RepeatMode {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        emitState()
        return repeatMode
    }

    fun updateTrackMetadataInPlace(updated: Track) {
        if (currentTrack?.id == updated.id) currentTrack = updated
        originalContextTracks = originalContextTracks.map { if (it.id == updated.id) updated else it }
        orderedContextTracks = orderedContextTracks.map { if (it.id == updated.id) updated else it }
        for (i in userQueue.indices) {
            if (userQueue[i].id == updated.id) userQueue[i] = updated
        }
        for (i in history.indices) {
            if (history[i].id == updated.id) history[i] = updated
        }
        emitState()
    }

    private fun emitState() {
        val upcoming = if (orderedContextTracks.isNotEmpty() && currentContextIndex + 1 < orderedContextTracks.size) {
            orderedContextTracks.subList(currentContextIndex + 1, orderedContextTracks.size).toList()
        } else {
            emptyList()
        }
        _state.value = QueueState(
            currentTrack = currentTrack,
            context = context,
            isCurrentTrackFromUserQueue = currentFromUserQueue,
            userQueue = userQueue.toList(),
            contextUpcoming = upcoming,
            history = history.takeLast(50),
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode,
        )
    }
}
