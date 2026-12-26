package com.rgplayer.shared.state

import com.rgplayer.shared.db.RgPlayerRepository
import com.rgplayer.shared.library.ArtworkCache
import com.rgplayer.shared.library.PlatformLibraryBridge
import com.rgplayer.shared.lyrics.LrcParser
import com.rgplayer.shared.lyrics.LrclibService
import com.rgplayer.shared.metadata.MetadataLookupService
import com.rgplayer.shared.metadata.MetadataSanitizer
import com.rgplayer.shared.model.*
import com.rgplayer.shared.playback.AudioPlayerEngine
import com.rgplayer.shared.playback.QueueManager
import com.rgplayer.shared.recommendation.LocalRecommendationEngine
import com.rgplayer.shared.sync.GoogleDriveSyncService
import com.rgplayer.shared.sync.LocalBackupManager
import com.rgplayer.shared.ui.components.ArtworkBitmapCache
import com.rgplayer.shared.ui.theme.RgPlayerColors
import com.rgplayer.shared.update.UpdateCheckState
import com.rgplayer.shared.update.UpdateCheckStatus
import com.rgplayer.shared.update.UpdateCheckerService
import com.rgplayer.shared.update.UpdatePlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong

data class RgPlayerUiState(
    val allTracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val libraryRoots: List<Pair<String, String>> = emptyList(),
    val librarySortOrder: LibrarySortOrder = LibrarySortOrder.RECENTS,
    val selectedPlaylistId: String? = null,
    val selectedPlaylist: Playlist? = null,
    val selectedPlaylistEntries: List<PlaylistTrackEntry> = emptyList(),
    val allTracksSortOrder: PlaylistSortOrder = PlaylistSortOrder.RECENTLY_ADDED,
    val allTracksSortDirection: SortDirection = SortDirection.DESC,
    val searchQuery: String = "",
    val queueState: QueueState = QueueState(),
    val playbackState: PlaybackState = PlaybackState(),
    val currentLyrics: LyricsRecord? = null,
    val parsedLyrics: List<LyricLine> = emptyList(),
    val isLoadingLyrics: Boolean = false,
    val lyricsError: String? = null,
    val scanProgress: ScanProgress = ScanProgress(),
    val syncStatus: SyncStatus = SyncStatus(),
    val metadataTargetTrack: Track? = null,
    val metadataProposals: List<MetadataProposal> = emptyList(),
    val isLookingUpMetadata: Boolean = false,
    val isApplyingMetadata: Boolean = false,
    val metadataError: String? = null,
    val snackbarMessage: String? = null,
    val smartAutoplayEnabled: Boolean = true,
    val recommendedNext: List<RecommendedTrack> = emptyList(),
    val isAnalyzingAudio: Boolean = false,
    val accentTheme: AccentTheme = AccentTheme.RG_BLUE,
    val batchMetadataState: BatchMetadataState = BatchMetadataState(),
    val onboardingDismissed: Boolean = false,
    val updateCheckState: UpdateCheckState = UpdateCheckState(),
    val syncFolderUri: String? = null,
    val syncFolderName: String? = null,
    val syncFolderLastSyncedAt: Long? = null,
    val isFolderSyncing: Boolean = false,
)

class RgPlayerStore(
    val repository: RgPlayerRepository,
    val playerEngine: AudioPlayerEngine,
    val libraryBridge: PlatformLibraryBridge,
    val deviceName: String = "RG Player Device",
    val metadataService: MetadataLookupService = MetadataLookupService(),
    val lyricsService: LrclibService = LrclibService(),
    val googleDriveSyncService: GoogleDriveSyncService = GoogleDriveSyncService(),
    val updateCheckerService: UpdateCheckerService = UpdateCheckerService(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lyricsRequestGeneration = AtomicLong(0L)
    val queueManager = QueueManager()

    private val _uiState = MutableStateFlow(RgPlayerUiState())
    val uiState: StateFlow<RgPlayerUiState> = _uiState.asStateFlow()

    /** High-frequency playback progress stream (250ms ticks) collected ONLY by player bars & lyrics to prevent full-screen scroll recompositions. */
    val playbackStateFlow: StateFlow<PlaybackState>
        get() = playerEngine.playbackState

    val hasBuiltInGoogleClientId: Boolean
        get() = googleDriveSyncService.hasBuiltInClientId

    init {
        playerEngine.onTrackCompleted = {
            val finishedTrack = queueManager.state.value.currentTrack
            if (finishedTrack != null) {
                scope.launch { repository.recordTrackPlay(finishedTrack.id, skippedEarly = false) }
            }
            val next = queueManager.nextTrack(autoAdvance = true)
            if (next != null) {
                startPlayingTrack(next)
            } else if (_uiState.value.smartAutoplayEnabled && finishedTrack != null) {
                scope.launch {
                    val available = repository.getAllTracks().filter { it.isAvailableLocally }
                    val memberships = repository.getPlaylistMembershipsByTrack()
                    val picked = LocalRecommendationEngine.pickNextAutoplayTrack(
                        seedTrack = finishedTrack,
                        candidates = available,
                        recentHistory = queueManager.state.value.history,
                        playlistMemberships = memberships,
                        diversityTopK = 3,
                    )
                    if (picked != null) {
                        queueManager.playNext(picked.track)
                        val autoplayTrack = queueManager.nextTrack(autoAdvance = false)
                        if (autoplayTrack != null) {
                            startPlayingTrack(autoplayTrack)
                            val reason = picked.reasons.firstOrNull()?.let { " · $it" }.orEmpty()
                            showSnackbar("Local Radio: ${picked.track.title}$reason")
                        }
                    }
                }
            }
        }
        playerEngine.onNextRequested = { skipNext() }
        playerEngine.onPreviousRequested = { skipPrevious() }

        scope.launch {
            queueManager.state.collect { q ->
                val prevTrackId = _uiState.value.queueState.currentTrack?.id
                _uiState.update { it.copy(queueState = q) }
                if (q.currentTrack != null && q.currentTrack.id != prevTrackId) {
                    loadCachedLyrics(q.currentTrack)
                    refreshRecommendationsForTrack(q.currentTrack)
                    ensureTrackAudioAnalyzed(q.currentTrack)
                }
            }
        }

        scope.launch {
            playerEngine.playbackState.collect { p ->
                // Avoid triggering full-tree UI recompositions on 250ms positionMs ticks;
                // only update uiState.playbackState when coarse playback state changes.
                val prev = _uiState.value.playbackState
                val coarseChanged = prev.isPlaying != p.isPlaying ||
                    prev.isBuffering != p.isBuffering ||
                    prev.currentTrack?.id != p.currentTrack?.id ||
                    prev.durationMs != p.durationMs ||
                    prev.volume != p.volume ||
                    prev.errorMessage != p.errorMessage
                if (coarseChanged) {
                    _uiState.update { it.copy(playbackState = p) }
                }
            }
        }

        reloadFromDatabase()
        scope.launch {
            val savedSyncFolder = repository.getSyncValue(KEY_SYNC_FOLDER_URI)?.takeIf { it.isNotBlank() }
            if (savedSyncFolder != null) {
                syncWithFolder(silent = true)
            }
        }
    }

    fun reloadFromDatabase() {
        scope.launch {
            val state = _uiState.value
            val tracks = RgPlayerRepository.sortTracks(
                repository.getAllTracks(),
                state.allTracksSortOrder,
                state.allTracksSortDirection,
            )
            val rawPlaylists = repository.getAllPlaylists().map { pl ->
                val needsMaterialize = !pl.coverBase64.isNullOrBlank() &&
                    (pl.coverPath.isNullOrBlank() || !File(pl.coverPath).exists())
                if (needsMaterialize) {
                    val savedPath = runCatching {
                        val bytes = Base64.getDecoder().decode(pl.coverBase64)
                        ArtworkCache.saveArtworkBytes(libraryBridge.artworkCacheDir, bytes, "image/jpeg")
                    }.getOrNull()
                    if (savedPath != null) {
                        repository.updatePlaylistCoverPath(pl.id, savedPath)
                        pl.copy(coverPath = savedPath)
                    } else {
                        pl
                    }
                } else {
                    pl
                }
            }
            val playlists = sortPlaylists(rawPlaylists, state.librarySortOrder)
            val roots = repository.getLibraryRoots()
            val selectedId = state.selectedPlaylistId
            val selectedPlaylist = selectedId?.let { id -> playlists.firstOrNull { it.id == id } ?: repository.getPlaylistById(id) }
            val entries = if (selectedPlaylist != null) {
                repository.getPlaylistTrackEntries(
                    selectedPlaylist.id,
                    selectedPlaylist.sortOrder,
                    selectedPlaylist.sortDirection,
                )
            } else {
                emptyList()
            }
            val syncStatus = googleDriveSyncService.getSyncStatus(repository)
            val savedAccent = repository.getSyncValue(KEY_ACCENT_THEME)?.let { name ->
                runCatching { AccentTheme.valueOf(name) }.getOrNull()
            } ?: AccentTheme.RG_BLUE
            val onboardingDismissed = repository.getSyncValue(KEY_ONBOARDING_DISMISSED) == "1"
            val syncFolderUri = repository.getSyncValue(KEY_SYNC_FOLDER_URI)?.takeIf { it.isNotBlank() }
            val syncFolderName = repository.getSyncValue(KEY_SYNC_FOLDER_NAME)?.takeIf { it.isNotBlank() }
            val syncFolderLastSyncedAt = repository.getSyncValue(KEY_SYNC_FOLDER_LAST_SYNCED)?.toLongOrNull()
            RgPlayerColors.applyAccentTheme(savedAccent)
            _uiState.update {
                it.copy(
                    allTracks = tracks,
                    playlists = playlists,
                    libraryRoots = roots,
                    selectedPlaylistId = selectedPlaylist?.id,
                    selectedPlaylist = selectedPlaylist,
                    selectedPlaylistEntries = entries,
                    syncStatus = if (it.syncStatus.isSyncing) it.syncStatus else syncStatus,
                    accentTheme = savedAccent,
                    onboardingDismissed = onboardingDismissed,
                    syncFolderUri = syncFolderUri,
                    syncFolderName = syncFolderName,
                    syncFolderLastSyncedAt = syncFolderLastSyncedAt,
                )
            }
            // Background pre-warm top artwork bitmaps so Home & Library scroll with zero decode stutter
            val topArtworkPaths = (tracks.mapNotNull { it.artworkPath } + playlists.mapNotNull { it.coverPath })
                .distinct()
                .take(30)
            ArtworkBitmapCache.prewarm(topArtworkPaths, maxSizePx = 256)
        }
    }

    // ---- Library & Scanning ----

    fun addLibraryRootAndScan(uri: String, displayName: String) {
        scope.launch {
            repository.addLibraryRoot(uri, displayName)
            reloadFromDatabase()
            scanLibraryInternal()
        }
    }

    fun removeLibraryRoot(uri: String) {
        scope.launch {
            repository.removeLibraryRoot(uri)
            reloadFromDatabase()
            showSnackbar("Removed folder from library")
        }
    }

    fun rescanLibrary() {
        scope.launch {
            scanLibraryInternal()
        }
    }

    private suspend fun scanLibraryInternal() {
        if (_uiState.value.scanProgress.isScanning) return
        val roots = repository.getLibraryRoots().map { it.first }
        if (roots.isEmpty()) {
            showSnackbar("Add a music folder first to scan your local library")
            return
        }
        _uiState.update { it.copy(scanProgress = ScanProgress(isScanning = true, currentFile = "Preparing scan...")) }
        runCatching {
            val existingTracks = repository.getAllTracks()
            val seenTrackIds = LinkedHashSet<String>(maxOf(existingTracks.size, 64))
            val failedRoots = LinkedHashSet<String>()
            val deferredFilenameCandidates = ArrayList<Track>()
            val existingAvailableContentFileNames = existingTracks
                .filter { it.isAvailableLocally && it.localUri.startsWith("content://", ignoreCase = true) }
                .map { it.fileName.lowercase() }
                .toHashSet()
            var newlyAdded = 0
            var relinked = 0
            var lastUiReloadMs = 0L

            fun persistBatch(batch: List<Track>, forceUiReload: Boolean = false) {
                if (batch.isEmpty()) return
                repository.db.transaction {
                    for (track in batch) {
                        val hasDirectMatch = repository.findTrackByContentHash(track.contentHash)?.takeIf { it.id !in seenTrackIds } != null ||
                            repository.findTrackByRelativePath(track.relativePath)?.takeIf { it.id !in seenTrackIds } != null
                        if (!hasDirectMatch && track.fileName.lowercase() in existingAvailableContentFileNames) {
                            // Defer until full scan finishes so we never steal a live content:// file with the same filename
                            deferredFilenameCandidates.add(track)
                            continue
                        }
                        val (saved, wasExisting) = repository.upsertOrRelinkScannedTrack(
                            scanned = track,
                            excludeTrackIds = seenTrackIds,
                        )
                        if (seenTrackIds.add(saved.id)) {
                            if (wasExisting) relinked++ else newlyAdded++
                        }
                    }
                }
                val nowMs = System.currentTimeMillis()
                if (forceUiReload || nowMs - lastUiReloadMs >= 900L) {
                    lastUiReloadMs = nowMs
                    reloadFromDatabase()
                }
            }

            val scannedTracks = libraryBridge.scanRoots(
                roots = roots,
                existingTracks = existingTracks,
                onBatchScanned = { batch -> persistBatch(batch, forceUiReload = false) },
                onRootInaccessible = { failedRoot -> failedRoots.add(failedRoot) },
                onProgress = { progress ->
                    _uiState.update {
                        it.copy(
                            scanProgress = progress.copy(
                                newlyAdded = newlyAdded,
                                relinked = relinked,
                            ),
                        )
                    }
                },
            )

            // Persist any tracks not already flushed via progressive batches
            val deferredUris = deferredFilenameCandidates.map { it.localUri }.toHashSet()
            val remainingToPersist = scannedTracks.filter { it.id !in seenTrackIds && it.localUri !in deferredUris }
            if (remainingToPersist.isNotEmpty()) {
                persistBatch(remainingToPersist, forceUiReload = false)
            }

            // Now all live hash/relativePath matches are recorded in seenTrackIds; safely resolve deferred filename candidates
            if (deferredFilenameCandidates.isNotEmpty()) {
                repository.db.transaction {
                    for (track in deferredFilenameCandidates) {
                        val (saved, wasExisting) = repository.upsertOrRelinkScannedTrack(
                            scanned = track,
                            excludeTrackIds = seenTrackIds,
                        )
                        if (seenTrackIds.add(saved.id)) {
                            if (wasExisting) relinked++ else newlyAdded++
                        }
                    }
                }
            }

            val protectedTrackIds = if (failedRoots.size >= roots.size && roots.isNotEmpty()) {
                // Every configured root was unreachable/disconnected — keep existing availability untouched
                existingTracks.map { it.id }.toSet()
            } else {
                findProtectedTrackIdsForFailedRoots(existingTracks, failedRoots)
            }
            repository.markTracksUnavailableExcept(seenTrackIds, protectedTrackIds)

            _uiState.update {
                it.copy(
                    scanProgress = ScanProgress(
                        isScanning = false,
                        scannedFiles = scannedTracks.size,
                        totalFiles = scannedTracks.size,
                        newlyAdded = newlyAdded,
                        relinked = relinked,
                    ),
                )
            }
            reloadFromDatabase()
            val message = if (failedRoots.isNotEmpty()) {
                "Scanned ${scannedTracks.size} tracks ($newlyAdded new, $relinked matched). " +
                    "${failedRoots.size} unavailable folder(s) skipped — their songs were kept intact."
            } else {
                "Library scanned: ${scannedTracks.size} tracks ($newlyAdded new, $relinked matched)"
            }
            showSnackbar(message)
        }.onFailure { err ->
            _uiState.update { it.copy(scanProgress = ScanProgress(isScanning = false)) }
            showSnackbar("Scan failed: ${err.message ?: "Unknown error"}")
        }
    }

    fun setAllTracksSort(order: PlaylistSortOrder, direction: SortDirection) {
        _uiState.update { state ->
            state.copy(
                allTracksSortOrder = order,
                allTracksSortDirection = direction,
                allTracks = RgPlayerRepository.sortTracks(state.allTracks, order, direction),
            )
        }
    }

    fun setLibrarySortOrder(order: LibrarySortOrder) {
        _uiState.update { state ->
            state.copy(
                librarySortOrder = order,
                playlists = sortPlaylists(state.playlists, order),
            )
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    // ---- Playlists (Zero-Duplication) ----

    fun selectPlaylist(playlistId: String?) {
        scope.launch {
            if (playlistId == null) {
                _uiState.update {
                    it.copy(
                        selectedPlaylistId = null,
                        selectedPlaylist = null,
                        selectedPlaylistEntries = emptyList(),
                    )
                }
                return@launch
            }
            val playlist = repository.getPlaylistById(playlistId)
            val entries = if (playlist != null) {
                repository.getPlaylistTrackEntries(playlist.id, playlist.sortOrder, playlist.sortDirection)
            } else {
                emptyList()
            }
            _uiState.update {
                it.copy(
                    selectedPlaylistId = playlist?.id,
                    selectedPlaylist = playlist,
                    selectedPlaylistEntries = entries,
                )
            }
        }
    }

    fun createPlaylist(
        name: String,
        description: String = "",
        coverBytes: ByteArray? = null,
        onCreated: ((Playlist) -> Unit)? = null,
    ) {
        if (name.isBlank()) return
        scope.launch {
            val coverPath = coverBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
                ArtworkCache.saveArtworkBytes(libraryBridge.artworkCacheDir, bytes, "image/jpeg")
            }
            val coverBase64 = coverBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
                Base64.getEncoder().encodeToString(bytes)
            }
            val playlist = repository.createPlaylist(
                name = name,
                description = description,
                coverPath = coverPath,
                coverBase64 = coverBase64,
            )
            reloadFromDatabase()
            showSnackbar("Created playlist \"${playlist.name}\"")
            onCreated?.invoke(playlist)
        }
    }

    fun createPlaylistFromFolder(
        folder: FolderGroup,
        customName: String? = null,
        onCreated: ((Playlist) -> Unit)? = null,
    ) {
        val targetName = (customName ?: folder.displayName).trim().ifBlank { "Folder Playlist" }
        val trackIds = folder.tracks.map { it.id }
        if (trackIds.isEmpty()) {
            showSnackbar("No tracks in folder \"${folder.displayName}\"")
            return
        }
        scope.launch {
            val playlist = repository.createPlaylistFromTracks(
                name = targetName,
                description = "Created from folder ${folder.path}",
                trackIds = trackIds,
            )
            reloadFromDatabase()
            showSnackbar("Created playlist \"${playlist.name}\" (${playlist.trackCount} songs)")
            onCreated?.invoke(playlist)
        }
    }

    fun renamePlaylist(playlistId: String, name: String, description: String) {
        updatePlaylistDetails(playlistId = playlistId, name = name, description = description)
    }

    fun updatePlaylistDetails(
        playlistId: String,
        name: String,
        description: String,
        coverBytes: ByteArray? = null,
        clearCover: Boolean = false,
    ) {
        if (name.isBlank()) return
        scope.launch {
            val coverPath = if (!clearCover && coverBytes != null && coverBytes.isNotEmpty()) {
                ArtworkCache.saveArtworkBytes(libraryBridge.artworkCacheDir, coverBytes, "image/jpeg")
            } else {
                null
            }
            val coverBase64 = if (!clearCover && coverBytes != null && coverBytes.isNotEmpty()) {
                Base64.getEncoder().encodeToString(coverBytes)
            } else {
                null
            }
            repository.updatePlaylistDetails(
                playlistId = playlistId,
                name = name,
                description = description,
                coverPath = coverPath,
                coverBase64 = coverBase64,
                clearCover = clearCover,
            )
            reloadFromDatabase()
            showSnackbar("Updated playlist")
        }
    }

    fun deletePlaylist(playlistId: String) {
        scope.launch {
            repository.deletePlaylist(playlistId)
            if (_uiState.value.selectedPlaylistId == playlistId) {
                _uiState.update {
                    it.copy(selectedPlaylistId = null, selectedPlaylist = null, selectedPlaylistEntries = emptyList())
                }
            }
            reloadFromDatabase()
            showSnackbar("Playlist deleted")
        }
    }

    fun togglePlaylistPinned(playlistId: String) {
        scope.launch {
            repository.togglePlaylistPinned(playlistId)
            reloadFromDatabase()
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        scope.launch {
            val added = repository.addTrackToPlaylist(playlistId, trackId)
            val playlistName = repository.getPlaylistById(playlistId)?.name ?: "playlist"
            reloadFromDatabase()
            showSnackbar(if (added) "Added to $playlistName" else "Already in $playlistName")
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        scope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            reloadFromDatabase()
            showSnackbar("Removed from playlist")
        }
    }

    fun reorderPlaylistTrack(
        playlistId: String,
        fromIndex: Int,
        toIndex: Int,
        direction: SortDirection? = null,
    ) {
        scope.launch {
            val resolvedDirection = direction
                ?: _uiState.value.selectedPlaylist?.takeIf { it.id == playlistId }?.sortDirection
                ?: repository.getPlaylistById(playlistId)?.sortDirection
                ?: SortDirection.ASC
            repository.reorderPlaylistTrack(playlistId, fromIndex, toIndex, resolvedDirection)
            reloadFromDatabase()
        }
    }

    fun setPlaylistSort(playlistId: String, order: PlaylistSortOrder, direction: SortDirection) {
        scope.launch {
            repository.updatePlaylistSort(playlistId, order, direction)
            reloadFromDatabase()
        }
    }

    fun getPlaylistsContainingTrack(trackId: String): Set<String> =
        repository.getPlaylistsContainingTrack(trackId)

    // ---- Playback & RG Player Dual-Layer Queue ----

    fun playTrackFromAllTracks(track: Track) {
        val available = _uiState.value.allTracks.filter { it.isAvailableLocally }
        val idx = available.indexOfFirst { it.id == track.id }
        if (idx < 0) {
            showSnackbar("Track file not available on this device yet — scan your music folder")
            return
        }
        val chosen = queueManager.playFromContext(
            tracks = available,
            startIndex = idx,
            playbackContext = PlaybackContext("all_tracks", "Local Files", PlaybackContextType.ALL_TRACKS),
        )
        chosen?.let { startPlayingTrack(it) }
    }

    fun getFolderGroups(): List<FolderGroup> {
        val tracks = _uiState.value.allTracks
        if (tracks.isEmpty()) return emptyList()

        val grouped = tracks.groupBy { track ->
            val rel = track.relativePath.replace('\\', '/').trim('/')
            val lastSlash = rel.lastIndexOf('/')
            if (lastSlash > 0) {
                rel.substring(0, lastSlash)
            } else {
                // Fall back to parent folder name from localUri when track sits directly inside a scanned root
                val uriClean = track.localUri.replace('\\', '/').trimEnd('/')
                val parent = uriClean.substringBeforeLast('/', "")
                    .substringAfterLast('/', "")
                    .ifBlank { "Root Folder" }
                parent
            }
        }

        return grouped.entries
            .map { (path, list) ->
                val display = path.substringAfterLast('/').ifBlank { path }
                FolderGroup(
                    path = path,
                    displayName = display,
                    tracks = list,
                    totalDurationMs = list.sumOf { it.durationMs },
                )
            }
            .sortedBy { it.displayName.lowercase() }
    }

    fun playTrackFromFolder(folder: FolderGroup, track: Track) {
        val available = folder.tracks.filter { it.isAvailableLocally }
        val idx = available.indexOfFirst { it.id == track.id }
        if (idx < 0) {
            showSnackbar("Audio file missing locally — rescan folder")
            return
        }
        val chosen = queueManager.playFromContext(
            tracks = available,
            startIndex = idx,
            playbackContext = PlaybackContext(folder.path, folder.displayName, PlaybackContextType.FOLDER),
        )
        chosen?.let { startPlayingTrack(it) }
    }

    fun playFolder(folder: FolderGroup, shuffled: Boolean = false) {
        val available = folder.tracks.filter { it.isAvailableLocally }
        if (available.isEmpty()) return
        if (shuffled != queueManager.state.value.shuffleEnabled) {
            queueManager.toggleShuffle()
        }
        val startIdx = if (shuffled) available.indices.random() else 0
        val chosen = queueManager.playFromContext(
            tracks = available,
            startIndex = startIdx,
            playbackContext = PlaybackContext(folder.path, folder.displayName, PlaybackContextType.FOLDER),
        )
        chosen?.let { startPlayingTrack(it) }
    }

    fun playTrackList(
        tracks: List<Track>,
        contextId: String,
        contextTitle: String,
        contextType: PlaybackContextType = PlaybackContextType.ALL_TRACKS,
        startIndex: Int = 0,
        shuffled: Boolean = false,
    ) {
        val available = tracks.filter { it.isAvailableLocally }
        if (available.isEmpty()) {
            showSnackbar("No locally available songs to play")
            return
        }
        if (shuffled != queueManager.state.value.shuffleEnabled) {
            queueManager.toggleShuffle()
        }
        val safeStart = startIndex.coerceIn(0, available.lastIndex)
        val chosen = queueManager.playFromContext(
            tracks = available,
            startIndex = if (shuffled) available.indices.random() else safeStart,
            playbackContext = PlaybackContext(contextId, contextTitle, contextType),
        )
        chosen?.let { startPlayingTrack(it) }
    }

    fun retryCurrentTrack() {
        val current = queueManager.state.value.currentTrack
            ?: playerEngine.playbackState.value.currentTrack
            ?: return
        startPlayingTrack(current)
    }

    fun playAllTracks(shuffled: Boolean = false) {
        val available = _uiState.value.allTracks.filter { it.isAvailableLocally }
        if (available.isEmpty()) return
        if (shuffled != queueManager.state.value.shuffleEnabled) {
            queueManager.toggleShuffle()
        }
        val startIdx = if (shuffled) available.indices.random() else 0
        val chosen = queueManager.playFromContext(
            tracks = available,
            startIndex = startIdx,
            playbackContext = PlaybackContext("all_tracks", "Local Files", PlaybackContextType.ALL_TRACKS),
        )
        chosen?.let { startPlayingTrack(it) }
    }

    fun playTrackFromPlaylist(playlistId: String, trackId: String) {
        val playlist = _uiState.value.selectedPlaylist?.takeIf { it.id == playlistId }
            ?: _uiState.value.playlists.firstOrNull { it.id == playlistId }
            ?: return
        val entries = if (_uiState.value.selectedPlaylistId == playlistId) {
            _uiState.value.selectedPlaylistEntries
        } else {
            repository.getPlaylistTrackEntries(playlist.id, playlist.sortOrder, playlist.sortDirection)
        }
        val tracks = entries.map { it.track }.filter { it.isAvailableLocally }
        val idx = tracks.indexOfFirst { it.id == trackId }
        if (idx < 0) {
            showSnackbar("Audio file missing locally — scan your music folder to relink")
            return
        }
        val chosen = queueManager.playFromContext(
            tracks = tracks,
            startIndex = idx,
            playbackContext = PlaybackContext(playlist.id, playlist.name, PlaybackContextType.PLAYLIST),
        )
        chosen?.let { startPlayingTrack(it) }
    }

    fun playPlaylist(playlistId: String, shuffled: Boolean = false) {
        val playlist = _uiState.value.selectedPlaylist?.takeIf { it.id == playlistId }
            ?: _uiState.value.playlists.firstOrNull { it.id == playlistId }
            ?: return
        val entries = if (_uiState.value.selectedPlaylistId == playlistId) {
            _uiState.value.selectedPlaylistEntries
        } else {
            repository.getPlaylistTrackEntries(playlist.id, playlist.sortOrder, playlist.sortDirection)
        }
        val tracks = entries.map { it.track }.filter { it.isAvailableLocally }
        if (tracks.isEmpty()) {
            showSnackbar("No locally available tracks in ${playlist.name}")
            return
        }
        if (shuffled != queueManager.state.value.shuffleEnabled) {
            queueManager.toggleShuffle()
        }
        val startIdx = if (shuffled) tracks.indices.random() else 0
        val chosen = queueManager.playFromContext(
            tracks = tracks,
            startIndex = startIdx,
            playbackContext = PlaybackContext(playlist.id, playlist.name, PlaybackContextType.PLAYLIST),
        )
        chosen?.let { startPlayingTrack(it) }
    }

    fun addToQueue(track: Track) {
        queueManager.addToQueue(track)
        showSnackbar("Added to Queue")
    }

    fun playNext(track: Track) {
        queueManager.playNext(track)
        showSnackbar("Playing next: ${track.title}")
    }

    fun removeFromUserQueue(index: Int) = queueManager.removeFromUserQueue(index)

    fun reorderUserQueue(fromIndex: Int, toIndex: Int) = queueManager.reorderUserQueue(fromIndex, toIndex)

    fun clearUserQueue() {
        queueManager.clearUserQueue()
        showSnackbar("Cleared queue")
    }

    fun jumpToUserQueueItem(index: Int) {
        queueManager.jumpToUserQueueItem(index)?.let { startPlayingTrack(it) }
    }

    fun jumpToContextUpcomingItem(offsetIndex: Int) {
        queueManager.jumpToContextUpcomingItem(offsetIndex)?.let { startPlayingTrack(it) }
    }

    fun togglePlayPause() = playerEngine.togglePlayPause()

    fun skipNext() {
        val current = queueManager.state.value.currentTrack
        val pState = playerEngine.playbackState.value
        if (current != null && pState.durationMs > 20_000L && pState.positionMs in 1_500L..(pState.durationMs / 3L)) {
            scope.launch { repository.recordTrackPlay(current.id, skippedEarly = true) }
        }
        val next = queueManager.nextTrack(autoAdvance = false)
        if (next != null) {
            startPlayingTrack(next)
        } else if (_uiState.value.smartAutoplayEnabled && current != null) {
            scope.launch {
                val available = repository.getAllTracks().filter { it.isAvailableLocally }
                val memberships = repository.getPlaylistMembershipsByTrack()
                val picked = LocalRecommendationEngine.pickNextAutoplayTrack(
                    seedTrack = current,
                    candidates = available,
                    recentHistory = queueManager.state.value.history,
                    playlistMemberships = memberships,
                    diversityTopK = 3,
                )
                if (picked != null) {
                    queueManager.playNext(picked.track)
                    queueManager.nextTrack(autoAdvance = false)?.let {
                        startPlayingTrack(it)
                        showSnackbar("Local Radio: ${picked.track.title}")
                    }
                } else {
                    playerEngine.pause()
                }
            }
        } else {
            playerEngine.pause()
        }
    }

    // ---- Local Smart Recommendations & DSP Audio Analysis ----

    fun toggleSmartAutoplay() {
        val nextVal = !_uiState.value.smartAutoplayEnabled
        _uiState.update { it.copy(smartAutoplayEnabled = nextVal) }
        showSnackbar(if (nextVal) "Local Smart Radio Autoplay ON" else "Local Smart Radio Autoplay OFF")
    }

    fun playRecommendedTrack(track: Track) {
        queueManager.playNext(track)
        queueManager.nextTrack(autoAdvance = false)?.let { startPlayingTrack(it) }
    }

    fun refreshRecommendations() {
        val seed = _uiState.value.queueState.currentTrack ?: _uiState.value.allTracks.firstOrNull() ?: return
        refreshRecommendationsForTrack(seed)
    }

    private fun refreshRecommendationsForTrack(seed: Track) {
        scope.launch {
            val available = repository.getAllTracks().filter { it.isAvailableLocally }
            val memberships = repository.getPlaylistMembershipsByTrack()
            val queuedIds = _uiState.value.queueState.userQueue.map { it.id }.toSet()
            val recs = LocalRecommendationEngine.recommendNext(
                seedTrack = seed,
                candidates = available,
                recentHistory = _uiState.value.queueState.history,
                playlistMemberships = memberships,
                limit = 8,
                excludedTrackIds = queuedIds,
            )
            _uiState.update { it.copy(recommendedNext = recs) }
        }
    }

    private fun ensureTrackAudioAnalyzed(track: Track) {
        if (!track.isAvailableLocally || (track.bpm != null && track.energy != null)) return
        scope.launch {
            val features = libraryBridge.analyzeAudioFeatures(track) ?: return@launch
            repository.updateTrackAudioFeatures(
                trackId = track.id,
                bpm = track.bpm ?: features.bpm,
                musicalKey = track.musicalKey,
                energy = features.energy,
                brightness = features.brightness,
            )
            repository.getTrackById(track.id)?.let { updated ->
                queueManager.updateTrackMetadataInPlace(updated)
                refreshRecommendationsForTrack(updated)
            }
            reloadFromDatabase()
        }
    }

    fun analyzeMissingAudioFeatures(maxBatch: Int = 25) {
        if (_uiState.value.isAnalyzingAudio) return
        scope.launch {
            _uiState.update { it.copy(isAnalyzingAudio = true) }
            var analyzedCount = 0
            try {
                val pending = repository.getAllTracks()
                    .filter { it.isAvailableLocally && (it.bpm == null || it.energy == null) }
                    .take(maxBatch)
                for (track in pending) {
                    val features = libraryBridge.analyzeAudioFeatures(track)
                    if (features != null) {
                        repository.updateTrackAudioFeatures(
                            trackId = track.id,
                            bpm = track.bpm ?: features.bpm,
                            musicalKey = track.musicalKey,
                            energy = features.energy,
                            brightness = features.brightness,
                        )
                        analyzedCount++
                    }
                }
                reloadFromDatabase()
                refreshRecommendations()
                showSnackbar(
                    if (analyzedCount > 0) "Analyzed BPM & audio vibe for $analyzedCount tracks"
                    else "All local tracks are already analyzed",
                )
            } finally {
                _uiState.update { it.copy(isAnalyzingAudio = false) }
            }
        }
    }

    fun skipPrevious() {
        if (playerEngine.playbackState.value.positionMs > 3000L) {
            playerEngine.seekTo(0L)
            return
        }
        val prev = queueManager.previousTrack()
        if (prev != null) {
            startPlayingTrack(prev)
        } else {
            playerEngine.seekTo(0L)
        }
    }

    fun seekTo(positionMs: Long) = playerEngine.seekTo(positionMs)

    fun setVolume(volume: Float) = playerEngine.setVolume(volume.coerceIn(0f, 1f))

    fun toggleShuffle() = queueManager.toggleShuffle()

    fun cycleRepeatMode() = queueManager.cycleRepeatMode()

    private fun startPlayingTrack(track: Track) {
        playerEngine.play(track)
        loadCachedLyrics(track)
    }

    // ---- Lyrics (Offline SQLite Cache + Online LRCLIB Fetch + Manual Edit) ----

    private fun loadCachedLyrics(track: Track) {
        val generation = lyricsRequestGeneration.incrementAndGet()
        scope.launch {
            val cached = repository.getLyrics(track.id, track.contentHash)
            if (lyricsRequestGeneration.get() != generation) return@launch
            if (queueManager.state.value.currentTrack?.id != track.id) return@launch
            _uiState.update {
                it.copy(
                    currentLyrics = cached,
                    parsedLyrics = LrcParser.parse(cached?.syncedLrc),
                    isLoadingLyrics = false,
                    lyricsError = null,
                )
            }
        }
    }

    fun fetchLyricsForTrack(track: Track, forceRefresh: Boolean = false) {
        val generation = lyricsRequestGeneration.incrementAndGet()
        scope.launch {
            if (!forceRefresh) {
                val cached = repository.getLyrics(track.id, track.contentHash)
                if (cached != null && (!cached.syncedLrc.isNullOrBlank() || !cached.plainLyrics.isNullOrBlank())) {
                    if (lyricsRequestGeneration.get() == generation && queueManager.state.value.currentTrack?.id == track.id) {
                        _uiState.update {
                            it.copy(
                                currentLyrics = cached,
                                parsedLyrics = LrcParser.parse(cached.syncedLrc),
                                isLoadingLyrics = false,
                                lyricsError = null,
                            )
                        }
                    }
                    return@launch
                }
            }
            if (lyricsRequestGeneration.get() == generation && queueManager.state.value.currentTrack?.id == track.id) {
                _uiState.update { it.copy(isLoadingLyrics = true, lyricsError = null) }
            }
            val result = runCatching { lyricsService.fetchLyrics(track) }
            result.onSuccess { fetched ->
                if (fetched != null) {
                    // Always persist fetched lyrics offline even if user skipped to another song meanwhile
                    repository.saveLyrics(fetched)
                    if (lyricsRequestGeneration.get() == generation && queueManager.state.value.currentTrack?.id == track.id) {
                        _uiState.update {
                            it.copy(
                                currentLyrics = fetched,
                                parsedLyrics = LrcParser.parse(fetched.syncedLrc),
                                isLoadingLyrics = false,
                                lyricsError = null,
                            )
                        }
                        showSnackbar("Lyrics saved offline")
                    }
                } else if (lyricsRequestGeneration.get() == generation && queueManager.state.value.currentTrack?.id == track.id) {
                    _uiState.update {
                        it.copy(
                            isLoadingLyrics = false,
                            lyricsError = "No lyrics found online. You can paste or edit lyrics manually.",
                        )
                    }
                }
            }.onFailure { err ->
                if (lyricsRequestGeneration.get() == generation && queueManager.state.value.currentTrack?.id == track.id) {
                    _uiState.update {
                        it.copy(
                            isLoadingLyrics = false,
                            lyricsError = "Network error while fetching lyrics: ${err.message ?: "Check your connection"}",
                        )
                    }
                }
            }
        }
    }

    fun saveManualLyrics(track: Track, syncedLrc: String?, plainLyrics: String?) {
        scope.launch {
            val record = LyricsRecord(
                trackId = track.id,
                contentHash = track.contentHash,
                syncedLrc = syncedLrc?.takeIf { it.isNotBlank() },
                plainLyrics = plainLyrics?.takeIf { it.isNotBlank() },
                source = "manual",
                updatedAt = System.currentTimeMillis(),
            )
            repository.saveLyrics(record)
            _uiState.update {
                it.copy(
                    currentLyrics = record,
                    parsedLyrics = LrcParser.parse(record.syncedLrc),
                    lyricsError = null,
                )
            }
            showSnackbar("Lyrics saved to database")
        }
    }

    // ---- Manual-Approval Metadata & Artwork Fixer ----

    fun openMetadataFixer(track: Track) {
        _uiState.update {
            it.copy(
                metadataTargetTrack = track,
                metadataProposals = emptyList(),
                isLookingUpMetadata = false,
                isApplyingMetadata = false,
                metadataError = null,
            )
        }
    }

    fun closeMetadataFixer() {
        _uiState.update {
            it.copy(
                metadataTargetTrack = null,
                metadataProposals = emptyList(),
                isLookingUpMetadata = false,
                isApplyingMetadata = false,
                metadataError = null,
            )
        }
    }

    fun lookupMetadataProposals(title: String, artist: String, album: String = "") {
        scope.launch {
            _uiState.update { it.copy(isLookingUpMetadata = true, metadataError = null) }
            runCatching {
                metadataService.lookup(title = title, artist = artist, album = album)
            }.onSuccess { proposals ->
                _uiState.update {
                    it.copy(
                        metadataProposals = proposals,
                        isLookingUpMetadata = false,
                        metadataError = if (proposals.isEmpty()) "No online matches found. You can still edit fields manually." else null,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLookingUpMetadata = false,
                        metadataError = "Lookup failed: ${err.message ?: "Network error"}",
                    )
                }
            }
        }
    }

    suspend fun downloadProposalArtwork(url: String): Pair<ByteArray, String>? =
        metadataService.downloadArtworkBytes(url)

    fun getWatermarkedTrackCount(): Int =
        _uiState.value.allTracks.count { MetadataSanitizer.hasWebsiteArtifacts(it) }

    fun cleanWebsiteArtifactsAcrossLibrary(writeToAudioFiles: Boolean = true) {
        scope.launch {
            val candidates = repository.getAllTracks()
            var cleanedCount = 0
            var filesWritten = 0
            var fileWriteSkipped = 0
            for (track in candidates) {
                val patch = MetadataSanitizer.buildCleanPatch(track, writeToAudioFile = writeToAudioFiles) ?: continue
                var newHash: String? = null
                if (patch.writeToAudioFile) {
                    if (track.isAvailableLocally) {
                        libraryBridge.writeTagsToLocalFile(track, patch)
                            .onSuccess {
                                newHash = it
                                filesWritten++
                            }
                            .onFailure { fileWriteSkipped++ }
                    } else {
                        fileWriteSkipped++
                    }
                }
                val updated = repository.updateTrackMetadata(
                    trackId = track.id,
                    patch = patch,
                    newArtworkPath = null,
                    newContentHash = newHash,
                )
                if (updated != null) {
                    queueManager.updateTrackMetadataInPlace(updated)
                    cleanedCount++
                }
            }
            reloadFromDatabase()
            showSnackbar(
                when {
                    cleanedCount == 0 -> "No website URLs found in your track tags"
                    !writeToAudioFiles -> "Cleaned website URLs in $cleanedCount library entries (audio files unchanged)"
                    fileWriteSkipped > 0 -> "Cleaned $cleanedCount entries ($filesWritten audio files written, $fileWriteSkipped skipped)"
                    else -> "Cleaned website URLs in $cleanedCount tracks & wrote $filesWritten audio files"
                },
            )
        }
    }

    fun openBatchMetadataFixer(
        scopeLabel: String = "All Library Tracks",
        initialPlaylistId: String? = null,
        initialFolderPrefix: String? = null,
    ) {
        _uiState.update {
            it.copy(
                batchMetadataState = BatchMetadataState(
                    isOpen = true,
                    scopeLabel = scopeLabel,
                    initialPlaylistId = initialPlaylistId,
                    initialFolderPrefix = initialFolderPrefix,
                ),
            )
        }
    }

    fun closeBatchMetadataFixer() {
        _uiState.update { it.copy(batchMetadataState = BatchMetadataState(isOpen = false)) }
    }

    fun getAvailableFolderPrefixes(): List<String> {
        val roots = _uiState.value.libraryRoots.map { it.second }.filter { it.isNotBlank() }
        val subdirs = _uiState.value.allTracks
            .mapNotNull { t ->
                val idx = t.relativePath.lastIndexOf('/')
                if (idx > 0) t.relativePath.substring(0, idx) else null
            }
            .distinct()
            .sorted()
        return (roots + subdirs).distinct()
    }

    fun startBatchMetadataScan(
        tracks: List<Track>,
        scopeLabel: String,
    ) {
        if (_uiState.value.batchMetadataState.isScanning) return
        scope.launch {
            val targets = tracks.filter { it.isAvailableLocally }
            _uiState.update {
                it.copy(
                    batchMetadataState = BatchMetadataState(
                        isOpen = true,
                        scopeLabel = scopeLabel,
                        isScanning = true,
                        scannedCount = 0,
                        totalCount = targets.size,
                        items = emptyList(),
                    ),
                )
            }
            val results = mutableListOf<BatchMetadataItem>()
            targets.forEachIndexed { idx, track ->
                val sanitized = MetadataSanitizer.sanitizeTrack(track)
                val proposals = runCatching { metadataService.lookupForTrack(track) }.getOrDefault(emptyList())
                val best = proposals.firstOrNull()
                val confPct = best?.let { (it.confidence.coerceIn(0f, 1f) * 100f).toInt() } ?: 0

                val defaultAction = when {
                    best != null && confPct >= 75 -> BatchMetadataAction.APPLY_MATCH
                    sanitized.hasChanges -> BatchMetadataAction.CLEAN_SITE_LINKS_ONLY
                    else -> BatchMetadataAction.SKIP
                }
                val note = when {
                    best != null && confPct >= 75 -> "High confidence ($confPct% · ${best.source}) — ready to update file tags & cover"
                    best != null && confPct >= 55 && sanitized.hasChanges ->
                        "Uncertain online match ($confPct%) — protected! Defaulting to site-link cleanup only (${sanitized.detectedArtifacts.joinToString(", ")})"
                    best != null && confPct >= 55 ->
                        "Uncertain match ($confPct%) — NOT selected automatically; verify manually"
                    best != null && sanitized.hasChanges ->
                        "Low confidence ($confPct%) — protected! Will only strip site links (${sanitized.detectedArtifacts.joinToString(", ")})"
                    best != null ->
                        "Low confidence ($confPct%) — RG Player is not sure; left untouched"
                    sanitized.hasChanges ->
                        "No online match — will safely strip website watermarks (${sanitized.detectedArtifacts.joinToString(", ")})"
                    else -> "No reliable match found — left untouched"
                }

                results += BatchMetadataItem(
                    track = track,
                    bestProposal = best,
                    confidencePercent = confPct,
                    hasWebsiteWatermarks = sanitized.hasChanges,
                    detectedWatermarks = sanitized.detectedArtifacts,
                    cleanedTitle = sanitized.title,
                    cleanedArtist = sanitized.artist,
                    cleanedAlbum = sanitized.album,
                    action = defaultAction,
                    statusNote = note,
                )

                _uiState.update {
                    it.copy(
                        batchMetadataState = it.batchMetadataState.copy(
                            scannedCount = idx + 1,
                            items = results.toList(),
                        ),
                    )
                }
            }
            _uiState.update {
                it.copy(
                    batchMetadataState = it.batchMetadataState.copy(
                        isScanning = false,
                        scannedCount = targets.size,
                    ),
                )
            }
        }
    }

    fun setBatchItemAction(trackId: String, action: BatchMetadataAction) {
        _uiState.update { state ->
            val updated = state.batchMetadataState.items.map { item ->
                if (item.track.id == trackId) item.copy(action = action) else item
            }
            state.copy(batchMetadataState = state.batchMetadataState.copy(items = updated))
        }
    }

    fun applyBatchMetadataChanges(writeToAudioFiles: Boolean = false) {
        val currentBatch = _uiState.value.batchMetadataState
        if (currentBatch.isApplying || currentBatch.isScanning) return
        val actionable = currentBatch.items.filter { it.action != BatchMetadataAction.SKIP }
        if (actionable.isEmpty()) {
            showSnackbar("No tracks selected to update")
            return
        }
        scope.launch {
            _uiState.update {
                it.copy(batchMetadataState = it.batchMetadataState.copy(isApplying = true, appliedCount = 0))
            }
            var libraryUpdated = 0
            var filesWritten = 0
            var fileWriteWarnings = 0
            for (item in actionable) {
                val track = item.track
                val patch = when (item.action) {
                    BatchMetadataAction.APPLY_MATCH -> {
                        val p = item.bestProposal ?: continue
                        val artPair = p.artworkUrl?.let { url ->
                            runCatching { metadataService.downloadArtworkBytes(url) }.getOrNull()
                        }
                        MetadataPatch(
                            title = p.title?.takeIf { it.isNotBlank() },
                            artist = p.artist?.takeIf { it.isNotBlank() },
                            album = p.album,
                            albumArtist = p.albumArtist,
                            year = p.year,
                            genre = p.genre,
                            trackNumber = p.trackNumber,
                            artworkBytes = artPair?.first,
                            artworkMimeType = artPair?.second ?: "image/jpeg",
                            writeToAudioFile = writeToAudioFiles,
                        )
                    }
                    BatchMetadataAction.CLEAN_SITE_LINKS_ONLY -> {
                        MetadataSanitizer.buildCleanPatch(track, writeToAudioFile = writeToAudioFiles) ?: continue
                    }
                    BatchMetadataAction.SKIP -> continue
                }

                val newArtPath = patch.artworkBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
                    ArtworkCache.saveArtworkBytes(libraryBridge.artworkCacheDir, bytes, patch.artworkMimeType)
                }
                var newHash: String? = null
                if (patch.writeToAudioFile) {
                    if (track.isAvailableLocally) {
                        libraryBridge.writeTagsToLocalFile(track, patch)
                            .onSuccess {
                                newHash = it
                                filesWritten++
                            }
                            .onFailure { fileWriteWarnings++ }
                    } else {
                        fileWriteWarnings++
                    }
                }
                val updated = repository.updateTrackMetadata(
                    trackId = track.id,
                    patch = patch,
                    newArtworkPath = newArtPath,
                    newContentHash = newHash,
                )
                if (updated != null) {
                    queueManager.updateTrackMetadataInPlace(updated)
                    libraryUpdated++
                }
                _uiState.update {
                    it.copy(batchMetadataState = it.batchMetadataState.copy(appliedCount = libraryUpdated))
                }
            }
            reloadFromDatabase()
            _uiState.update {
                it.copy(batchMetadataState = BatchMetadataState(isOpen = false))
            }
            showSnackbar(
                when {
                    !writeToAudioFiles -> "Updated $libraryUpdated library entries (audio files unchanged)"
                    fileWriteWarnings == 0 -> "Updated $libraryUpdated tracks & wrote $filesWritten audio files"
                    else -> "Updated $libraryUpdated tracks ($filesWritten audio files written, $fileWriteWarnings skipped — check write access)"
                },
            )
        }
    }

    fun applyApprovedMetadata(track: Track, patch: MetadataPatch) {
        scope.launch {
            _uiState.update { it.copy(isApplyingMetadata = true, metadataError = null) }
            val newArtworkPath = patch.artworkBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
                ArtworkCache.saveArtworkBytes(libraryBridge.artworkCacheDir, bytes, patch.artworkMimeType)
            }

            var newHash: String? = null
            var fileWriteWarning: String? = null
            if (patch.writeToAudioFile && track.isAvailableLocally) {
                val writeResult = libraryBridge.writeTagsToLocalFile(track, patch)
                writeResult.onSuccess { updatedHash ->
                    newHash = updatedHash
                }.onFailure { err ->
                    fileWriteWarning = err.message ?: "Could not write directly to audio file"
                }
            }

            val updated = repository.updateTrackMetadata(
                trackId = track.id,
                patch = patch,
                newArtworkPath = newArtworkPath,
                newContentHash = newHash,
            )
            if (updated != null) {
                queueManager.updateTrackMetadataInPlace(updated)
            }
            reloadFromDatabase()
            _uiState.update {
                it.copy(
                    isApplyingMetadata = false,
                    metadataTargetTrack = null,
                    metadataProposals = emptyList(),
                )
            }
            showSnackbar(
                if (fileWriteWarning == null) {
                    if (patch.writeToAudioFile) "Saved metadata to database & audio file" else "Saved metadata to database"
                } else {
                    "Saved in database (file write skipped: $fileWriteWarning)"
                },
            )
        }
    }

    // ---- Local Portable Backup & Google Drive Sync ----

    fun exportLocalBackup(outputFile: File) {
        scope.launch {
            _uiState.update { it.copy(syncStatus = it.syncStatus.copy(isSyncing = true, error = null)) }
            val result = LocalBackupManager.exportPortableBackup(
                repo = repository,
                artworkCacheDir = libraryBridge.artworkCacheDir,
                outputFile = outputFile,
                deviceName = deviceName,
            )
            result.onSuccess { file ->
                _uiState.update {
                    it.copy(syncStatus = it.syncStatus.copy(isSyncing = false, message = "Exported to ${file.name}"))
                }
                showSnackbar("Exported portable database: ${file.name}")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(syncStatus = it.syncStatus.copy(isSyncing = false, error = err.message))
                }
                showSnackbar("Export failed: ${err.message}")
            }
        }
    }

    fun importLocalBackup(inputFile: File) {
        scope.launch {
            _uiState.update { it.copy(syncStatus = it.syncStatus.copy(isSyncing = true, error = null)) }
            val result = LocalBackupManager.importPortableBackup(
                repo = repository,
                artworkCacheDir = libraryBridge.artworkCacheDir,
                inputFile = inputFile,
            )
            result.onSuccess { report ->
                reloadFromDatabase()
                _uiState.update {
                    it.copy(syncStatus = it.syncStatus.copy(isSyncing = false, message = report.summary))
                }
                showSnackbar("Imported & merged: ${report.summary}")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(syncStatus = it.syncStatus.copy(isSyncing = false, error = err.message))
                }
                showSnackbar("Import failed: ${err.message}")
            }
        }
    }

    fun configureSyncFolder(uri: String, displayName: String) {
        scope.launch {
            val trimmedUri = uri.trim()
            val cleanName = displayName.trim().ifBlank { "Sync Folder" }
            repository.setSyncValue(KEY_SYNC_FOLDER_URI, trimmedUri)
            repository.setSyncValue(KEY_SYNC_FOLDER_NAME, cleanName)
            reloadFromDatabase()
            syncWithFolder(silent = false)
        }
    }

    fun clearSyncFolder() {
        scope.launch {
            repository.setSyncValue(KEY_SYNC_FOLDER_URI, "")
            repository.setSyncValue(KEY_SYNC_FOLDER_NAME, "")
            repository.setSyncValue(KEY_SYNC_FOLDER_LAST_SYNCED, "")
            reloadFromDatabase()
            showSnackbar("Disconnected Auto-Sync Folder")
        }
    }

    fun syncWithFolder(silent: Boolean = false) {
        if (_uiState.value.isFolderSyncing) return
        scope.launch {
            val folderUri = repository.getSyncValue(KEY_SYNC_FOLDER_URI)?.takeIf { it.isNotBlank() }
            if (folderUri == null) {
                if (!silent) showSnackbar("Choose a Sync Folder first")
                return@launch
            }
            _uiState.update { it.copy(isFolderSyncing = true) }
            val tempIn = File.createTempFile("rgplayer-foldersync-in-", ".rgplayer")
            val tempOut = File.createTempFile("rgplayer-foldersync-out-", ".rgplayer")
            try {
                // 1. Read & smart-merge existing sync archive from folder if present
                val existingBytes = libraryBridge.readSyncFolderFile(folderUri).getOrThrow()
                var mergeSummary: String? = null
                if (existingBytes != null && existingBytes.isNotEmpty()) {
                    tempIn.writeBytes(existingBytes)
                    val report = LocalBackupManager.importPortableBackup(
                        repo = repository,
                        artworkCacheDir = libraryBridge.artworkCacheDir,
                        inputFile = tempIn,
                    ).getOrThrow()
                    mergeSummary = report.summary
                }

                // 2. Export freshly merged credential-free archive back to the sync folder
                LocalBackupManager.exportPortableBackup(
                    repo = repository,
                    artworkCacheDir = libraryBridge.artworkCacheDir,
                    outputFile = tempOut,
                    deviceName = deviceName,
                ).getOrThrow()
                libraryBridge.writeSyncFolderFile(folderUri, bytes = tempOut.readBytes()).getOrThrow()

                val now = System.currentTimeMillis()
                repository.setSyncValue(KEY_SYNC_FOLDER_LAST_SYNCED, now.toString())
                reloadFromDatabase()
                if (!silent) {
                    showSnackbar(
                        if (mergeSummary != null) "Folder synced: $mergeSummary" else "Folder synced & snapshot saved",
                    )
                }
            } catch (err: Throwable) {
                if (!silent) {
                    showSnackbar("Folder sync failed: ${err.message ?: "Check folder access"}")
                }
            } finally {
                runCatching { tempIn.delete() }
                runCatching { tempOut.delete() }
                _uiState.update { it.copy(isFolderSyncing = false) }
            }
        }
    }

    fun configureGoogleDriveClient(clientId: String, clientSecret: String? = null) {
        scope.launch {
            googleDriveSyncService.saveClientConfig(repository, clientId, clientSecret)
            reloadFromDatabase()
            showSnackbar(
                if (clientId.isBlank() && googleDriveSyncService.hasBuiltInClientId) {
                    "Restored built-in RG Player Google sign-in"
                } else {
                    "Saved Google Drive OAuth Client ID"
                },
            )
        }
    }

    fun getGoogleDriveClientId(): String? = googleDriveSyncService.getClientId(repository)

    fun prepareGoogleDriveAuth(redirectUri: String): Pair<String, String>? {
        val clientId = googleDriveSyncService.getEffectiveClientId(repository) ?: return null
        val verifier = googleDriveSyncService.generateCodeVerifier()
        val challenge = googleDriveSyncService.generateCodeChallenge(verifier)
        val url = googleDriveSyncService.buildAuthorizationUrl(
            clientId = clientId,
            redirectUri = redirectUri,
            codeChallenge = challenge,
            useAppDataFolder = true,
        )
        return url to verifier
    }

    fun completeGoogleDriveOAuth(authCode: String, redirectUri: String, codeVerifier: String) {
        scope.launch {
            val clientId = googleDriveSyncService.getEffectiveClientId(repository)
            if (clientId.isNullOrBlank()) {
                showSnackbar("Configure Google Drive Client ID first")
                return@launch
            }
            _uiState.update { it.copy(syncStatus = it.syncStatus.copy(isSyncing = true, error = null)) }
            val clientSecret = googleDriveSyncService.getEffectiveClientSecret(repository)
            val tokenRes = googleDriveSyncService.exchangeCodeForTokens(
                clientId = clientId,
                clientSecret = clientSecret,
                code = authCode,
                redirectUri = redirectUri,
                codeVerifier = codeVerifier,
            )
            tokenRes.onSuccess { tokens ->
                val email = googleDriveSyncService.fetchAccountEmail(tokens.accessToken)
                googleDriveSyncService.saveTokens(repository, tokens, email)
                reloadFromDatabase()
                showSnackbar("Connected Google Drive${email?.let { " ($it)" } ?: ""}")
                syncWithGoogleDrive()
            }.onFailure { err ->
                _uiState.update {
                    it.copy(syncStatus = it.syncStatus.copy(isSyncing = false, error = err.message))
                }
                showSnackbar("Google Drive auth failed: ${err.message}")
            }
        }
    }

    fun syncWithGoogleDrive() {
        scope.launch {
            _uiState.update { it.copy(syncStatus = it.syncStatus.copy(isSyncing = true, error = null)) }
            val result = googleDriveSyncService.syncWithDrive(
                repo = repository,
                artworkCacheDir = libraryBridge.artworkCacheDir,
                deviceName = deviceName,
                useAppDataFolder = true,
            )
            result.onSuccess { report ->
                reloadFromDatabase()
                val updated = googleDriveSyncService.getSyncStatus(repository)
                _uiState.update { it.copy(syncStatus = updated.copy(isSyncing = false, message = report.summary)) }
                showSnackbar("Google Drive synced: ${report.summary}")
            }.onFailure { err ->
                _uiState.update {
                    it.copy(syncStatus = it.syncStatus.copy(isSyncing = false, error = err.message))
                }
                showSnackbar("Drive sync failed: ${err.message}")
            }
        }
    }

    fun disconnectGoogleDrive() {
        scope.launch {
            googleDriveSyncService.clearAuth(repository)
            reloadFromDatabase()
            showSnackbar("Disconnected Google Drive")
        }
    }

    fun checkForUpdates(platform: UpdatePlatform) {
        if (_uiState.value.updateCheckState.status == UpdateCheckStatus.CHECKING) return
        scope.launch {
            _uiState.update {
                it.copy(
                    updateCheckState = it.updateCheckState.copy(
                        status = UpdateCheckStatus.CHECKING,
                        errorMessage = null,
                    ),
                )
            }
            val result = updateCheckerService.checkLatestRelease(
                currentVersion = RgPlayerAppInfo.VERSION_NAME,
                platform = platform,
            )
            _uiState.update { it.copy(updateCheckState = result) }
            when (result.status) {
                UpdateCheckStatus.UPDATE_AVAILABLE ->
                    showSnackbar("New version available: v${result.latestVersion}")
                UpdateCheckStatus.UP_TO_DATE ->
                    showSnackbar("You're up to date (v${result.currentVersion})")
                UpdateCheckStatus.ERROR ->
                    showSnackbar(result.errorMessage ?: "Could not check for updates")
                else -> Unit
            }
        }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun markOnboardingDismissed() {
        _uiState.update { it.copy(onboardingDismissed = true) }
        scope.launch {
            repository.setSyncValue(KEY_ONBOARDING_DISMISSED, "1")
        }
    }

    fun setAccentTheme(theme: AccentTheme) {
        RgPlayerColors.applyAccentTheme(theme)
        _uiState.update { it.copy(accentTheme = theme) }
        scope.launch {
            repository.setSyncValue(KEY_ACCENT_THEME, theme.name)
        }
        showSnackbar("Theme switched to ${theme.label}")
    }

    companion object {
        private const val KEY_ACCENT_THEME = "accent_theme"
        private const val KEY_ONBOARDING_DISMISSED = "onboarding_dismissed"
        private const val KEY_SYNC_FOLDER_URI = "sync_folder_uri"
        private const val KEY_SYNC_FOLDER_NAME = "sync_folder_name"
        private const val KEY_SYNC_FOLDER_LAST_SYNCED = "sync_folder_last_synced_at"

        /**
         * Identifies existing tracks whose local URI belongs to one of the [failedRoots]
         * (e.g., an unplugged USB/SD drive or temporarily revoked SAF tree) so a partial scan
         * does NOT mark those tracks unavailable.
         */
        fun findProtectedTrackIdsForFailedRoots(
            existingTracks: List<Track>,
            failedRoots: Set<String>,
        ): Set<String> {
            if (failedRoots.isEmpty()) return emptySet()
            val normalizedRoots = failedRoots.map { normalizeRootPrefix(it) }.filter { it.isNotBlank() }
            val protected = HashSet<String>()
            for (track in existingTracks) {
                if (!track.isAvailableLocally || track.localUri.isBlank()) continue
                val uriNorm = track.localUri.replace('\\', '/').lowercase()
                val matches = normalizedRoots.any { rootNorm ->
                    when {
                        rootNorm == "media_store://audio" ->
                            uriNorm.startsWith("content://media/external/audio")
                        rootNorm.startsWith("content://") ->
                            uriNorm.startsWith(rootNorm) || uriNorm.startsWith(rootNorm.substringBefore("/document/"))
                        else -> {
                            val prefixWithSlash = if (rootNorm.endsWith("/")) rootNorm else "$rootNorm/"
                            uriNorm == rootNorm || uriNorm.startsWith(prefixWithSlash)
                        }
                    }
                }
                if (matches) protected.add(track.id)
            }
            return protected
        }

        private fun normalizeRootPrefix(raw: String): String {
            val trimmed = raw.trim().replace('\\', '/').trimEnd('/')
            return if (trimmed.startsWith("file://", ignoreCase = true)) {
                runCatching { File(java.net.URI(trimmed)).absolutePath.replace('\\', '/').trimEnd('/').lowercase() }
                    .getOrDefault(trimmed.lowercase())
            } else {
                trimmed.lowercase()
            }
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun close() {
        playerEngine.release()
        metadataService.close()
        lyricsService.close()
        googleDriveSyncService.close()
        updateCheckerService.close()
        repository.db.close()
        scope.cancel()
    }

    private fun sortPlaylists(playlists: List<Playlist>, order: LibrarySortOrder): List<Playlist> {
        val pinned = playlists.filter { it.isPinned }
        val unpinned = playlists.filterNot { it.isPinned }
        fun List<Playlist>.applyOrder(): List<Playlist> = when (order) {
            LibrarySortOrder.RECENTS -> sortedByDescending { it.updatedAt }
            LibrarySortOrder.RECENTLY_ADDED -> sortedByDescending { it.createdAt }
            LibrarySortOrder.ALPHABETICAL -> sortedBy { it.name.lowercase() }
            LibrarySortOrder.CUSTOM -> this
        }
        return pinned.applyOrder() + unpinned.applyOrder()
    }
}
