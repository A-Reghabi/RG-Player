package com.rgplayer.shared.state

import com.rgplayer.shared.db.RgPlayerRepository
import com.rgplayer.shared.library.ArtworkCache
import com.rgplayer.shared.library.FileTagWriteResult
import com.rgplayer.shared.library.LibraryDeltaEvent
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Base64
import java.util.concurrent.atomic.AtomicBoolean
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
    val playbackSpeed: Float = 1.0f,
    val resumeBehavior: ContextResumeBehavior = ContextResumeBehavior.ASK,
    val pendingResumePrompt: PendingResumePrompt? = null,
    val userProfile: UserProfile = UserProfile(),
    val watermarkedTrackCount: Int = 0,
    val syncProfileEnabled: Boolean = true,
    val syncResumePointsEnabled: Boolean = true,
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
    private val lastResumeCheckpointAtMs = AtomicLong(0L)
    private val lastResumeTimestampMs = AtomicLong(0L)
    @Volatile
    private var contextEndedNaturally: Boolean = false
    private var pendingAutoSyncJob: Job? = null
    private val autoSyncPendingWhileRunning = AtomicBoolean(false)
    private val watcherLock = Any()
    private var watchedRootsSnapshot: List<String> = emptyList()
    private var stopLibraryWatcher: (() -> Unit)? = null
    private val pendingWatcherPaths = LinkedHashSet<String>()
    private var pendingWatcherNeedsFullDiff: Boolean = false
    private var pendingWatcherJob: Job? = null
    private val lastAutoDeltaCheckMs = AtomicLong(0L)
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
            val activeCtx = queueManager.state.value.context
            if (finishedTrack != null) {
                scope.launch { repository.recordTrackPlay(finishedTrack.id, skippedEarly = false) }
            }
            val next = queueManager.nextTrack(autoAdvance = true)
            if (next != null) {
                startPlayingTrack(next)
            } else {
                contextEndedNaturally = true
                if (activeCtx != null && (activeCtx.type == PlaybackContextType.PLAYLIST || activeCtx.type == PlaybackContextType.FOLDER)) {
                    scope.launch {
                        repository.clearContextResumePoint(
                            contextKey = buildContextResumeKey(activeCtx.type, activeCtx.id),
                            contextType = activeCtx.type,
                            contextId = activeCtx.id,
                            clearedAt = nextMonotonicResumeTimestamp(),
                        )
                        scheduleFolderAutoSync()
                    }
                }
                if (_uiState.value.smartAutoplayEnabled && finishedTrack != null) {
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
                    prev.playbackSpeed != p.playbackSpeed ||
                    prev.errorMessage != p.errorMessage
                if (coarseChanged) {
                    _uiState.update { it.copy(playbackState = p) }
                    if (prev.isPlaying && !p.isPlaying && p.currentTrack != null && !contextEndedNaturally) {
                        checkpointContextResume(p.currentTrack, p.positionMs, force = true)
                        scheduleFolderAutoSync(delayMs = 3_000L)
                    }
                }
                if (p.isPlaying && p.currentTrack != null && p.positionMs >= 2_000L && !contextEndedNaturally) {
                    checkpointContextResume(p.currentTrack, p.positionMs, force = false)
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
            val savedSpeed = repository.getSyncValue(KEY_PLAYBACK_SPEED)?.toFloatOrNull()?.coerceIn(0.5f, 2.5f) ?: 1.0f
            val savedResumeBehavior = repository.getSyncValue(KEY_RESUME_BEHAVIOR)?.let { name ->
                runCatching { ContextResumeBehavior.valueOf(name) }.getOrNull()
            } ?: ContextResumeBehavior.ASK
            var loadedProfile = repository.getUserProfile()
            if (!loadedProfile.avatarBase64.isNullOrBlank() &&
                (loadedProfile.avatarPath.isNullOrBlank() || !File(loadedProfile.avatarPath!!).exists())
            ) {
                val restoredPath = runCatching {
                    val bytes = Base64.getDecoder().decode(loadedProfile.avatarBase64)
                    ArtworkCache.saveArtworkBytes(libraryBridge.artworkCacheDir, bytes, "image/jpeg")
                }.getOrNull()
                if (restoredPath != null) {
                    loadedProfile = loadedProfile.copy(avatarPath = restoredPath)
                    repository.saveUserProfile(loadedProfile)
                }
            }
            val watermarkedCount = tracks.count { MetadataSanitizer.hasWebsiteArtifacts(it) }
            val syncProfileEnabled = repository.getSyncValue(KEY_SYNC_INCLUDE_PROFILE) != "0"
            val syncResumePointsEnabled = repository.getSyncValue(KEY_SYNC_INCLUDE_RESUME_POINTS) != "0"
            playerEngine.setPlaybackSpeed(savedSpeed)
            RgPlayerColors.applyAccentTheme(savedAccent)
            _uiState.update { current ->
                val keepCurrentSelection = current.selectedPlaylistId != selectedId
                current.copy(
                    allTracks = tracks,
                    playlists = playlists,
                    libraryRoots = roots,
                    selectedPlaylistId = if (keepCurrentSelection) current.selectedPlaylistId else selectedPlaylist?.id,
                    selectedPlaylist = if (keepCurrentSelection) current.selectedPlaylist else selectedPlaylist,
                    selectedPlaylistEntries = if (keepCurrentSelection) current.selectedPlaylistEntries else entries,
                    syncStatus = if (current.syncStatus.isSyncing) current.syncStatus else syncStatus,
                    accentTheme = savedAccent,
                    onboardingDismissed = onboardingDismissed,
                    syncFolderUri = syncFolderUri,
                    syncFolderName = syncFolderName,
                    syncFolderLastSyncedAt = syncFolderLastSyncedAt,
                    playbackSpeed = savedSpeed,
                    resumeBehavior = savedResumeBehavior,
                    userProfile = loadedProfile,
                    watermarkedTrackCount = watermarkedCount,
                    syncProfileEnabled = syncProfileEnabled,
                    syncResumePointsEnabled = syncResumePointsEnabled,
                )
            }
            // Background pre-warm top artwork bitmaps so Home & Library scroll with zero decode stutter
            val topArtworkPaths = (tracks.mapNotNull { it.artworkPath } + playlists.mapNotNull { it.coverPath })
                .distinct()
                .take(30)
            ArtworkBitmapCache.prewarm(topArtworkPaths, maxSizePx = 256)
            ensureLibraryWatcher(roots.map { it.first })
        }
    }

    // ---- Library & Scanning ----

    private fun ensureLibraryWatcher(rootUris: List<String>) {
        val normalized = rootUris.map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
        synchronized(watcherLock) {
            if (normalized == watchedRootsSnapshot) return
            runCatching { stopLibraryWatcher?.invoke() }
            stopLibraryWatcher = null
            watchedRootsSnapshot = normalized
            if (normalized.isNotEmpty()) {
                stopLibraryWatcher = runCatching {
                    libraryBridge.startLibraryWatcher(normalized) { event ->
                        onLibraryWatcherEvent(event)
                    }
                }.getOrNull()
            }
        }
    }

    private fun onLibraryWatcherEvent(event: LibraryDeltaEvent) {
        synchronized(watcherLock) {
            if (event.requiresFullDiff) {
                pendingWatcherNeedsFullDiff = true
            }
            pendingWatcherPaths.addAll(event.changedPaths)
            pendingWatcherJob?.cancel()
            pendingWatcherJob = scope.launch {
                delay(WATCHER_DEBOUNCE_MS)
                val (paths, needsFullDiff) = synchronized(watcherLock) {
                    val copiedPaths = LinkedHashSet(pendingWatcherPaths)
                    val full = pendingWatcherNeedsFullDiff
                    pendingWatcherPaths.clear()
                    pendingWatcherNeedsFullDiff = false
                    copiedPaths to full
                }
                if (!needsFullDiff && paths.isNotEmpty()) {
                    applyTargetedFileDelta(paths)
                } else {
                    scanLibraryInternal(silent = true)
                }
            }
        }
    }

    private suspend fun applyTargetedFileDelta(changedPaths: Set<String>) {
        if (_uiState.value.scanProgress.isScanning) {
            synchronized(watcherLock) {
                pendingWatcherPaths.addAll(changedPaths)
            }
            return
        }
        val roots = repository.getLibraryRoots().map { it.first }
        if (roots.isEmpty()) return
        runCatching {
            val existingTracks = repository.getAllTracks()
            val deltaTracks = libraryBridge.scanDeltaFiles(changedPaths, roots, existingTracks)
            if (deltaTracks == null) {
                scanLibraryInternal(silent = true)
                return
            }
            if (deltaTracks.isEmpty()) return
            var newlyAdded = 0
            var updated = 0
            repository.db.transaction {
                for (track in deltaTracks) {
                    val (_, wasExisting) = repository.upsertOrRelinkScannedTrack(scanned = track)
                    if (wasExisting) updated++ else newlyAdded++
                }
            }
            if (newlyAdded > 0 || updated > 0) {
                reloadFromDatabase()
                val msg = when {
                    newlyAdded > 0 && updated > 0 -> "Auto-detected $newlyAdded new & $updated updated track(s)"
                    newlyAdded > 0 -> "Auto-added $newlyAdded new track(s)"
                    else -> "Auto-updated $updated track(s)"
                }
                showSnackbar(msg)
            }
        }
    }

    fun syncLibraryDeltaIfNeeded(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force) {
            val prev = lastAutoDeltaCheckMs.get()
            if (now - prev < AUTO_DELTA_COOLDOWN_MS) return
            if (!lastAutoDeltaCheckMs.compareAndSet(prev, now)) return
        } else {
            lastAutoDeltaCheckMs.set(now)
        }
        scope.launch {
            if (_uiState.value.scanProgress.isScanning) return@launch
            val roots = repository.getLibraryRoots().map { it.first }
            if (roots.isEmpty()) return@launch
            scanLibraryInternal(silent = true)
        }
    }

    fun addLibraryRootAndScan(uri: String, displayName: String) {
        scope.launch {
            repository.addLibraryRoot(uri, displayName)
            reloadFromDatabase()
            scanLibraryInternal(silent = false)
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
            scanLibraryInternal(silent = false)
        }
    }

    private suspend fun scanLibraryInternal(silent: Boolean = false) {
        if (_uiState.value.scanProgress.isScanning) return
        val roots = repository.getLibraryRoots().map { it.first }
        if (roots.isEmpty()) {
            if (!silent) showSnackbar("Add a music folder first to scan your local library")
            return
        }

        val existingTracks = repository.getAllTracks()
        // Ultra-fast OS delta path (e.g. Android 11+ MediaStore GENERATION_MODIFIED > lastGen):
        // detects 1-2 new songs in ~15ms or confirms 0 changes in 0ms without walking the library!
        if (existingTracks.isNotEmpty()) {
            val savedToken = repository.getSyncValue(KEY_LIBRARY_DELTA_TOKEN)
            val quickDelta = runCatching {
                libraryBridge.checkQuickDelta(roots, existingTracks, savedToken)
            }.getOrNull()
            if (quickDelta != null) {
                var deltaAdded = 0
                var deltaUpdated = 0
                val deltaRemoved = quickDelta.removedTrackIds.size
                if (quickDelta.changedTracks.isNotEmpty()) {
                    repository.db.transaction {
                        for (track in quickDelta.changedTracks) {
                            val (_, wasExisting) = repository.upsertOrRelinkScannedTrack(scanned = track)
                            if (wasExisting) deltaUpdated++ else deltaAdded++
                        }
                    }
                }
                if (quickDelta.removedTrackIds.isNotEmpty()) {
                    repository.markTrackIdsUnavailable(quickDelta.removedTrackIds)
                }
                quickDelta.newToken?.takeIf { it.isNotBlank() }?.let { token ->
                    repository.setSyncValue(KEY_LIBRARY_DELTA_TOKEN, token)
                }
                if (quickDelta.handledAllRoots) {
                    if (deltaAdded > 0 || deltaUpdated > 0 || deltaRemoved > 0) {
                        reloadFromDatabase()
                        val summary = buildString {
                            if (deltaAdded > 0) append("+$deltaAdded new")
                            if (deltaUpdated > 0) {
                                if (isNotEmpty()) append(", ")
                                append("$deltaUpdated updated")
                            }
                            if (deltaRemoved > 0) {
                                if (isNotEmpty()) append(", ")
                                append("$deltaRemoved removed")
                            }
                        }
                        showSnackbar("Library synced: $summary")
                    } else if (!silent) {
                        showSnackbar("Library is already up to date (${existingTracks.count { it.isAvailableLocally }} tracks)")
                    }
                    return
                }
            }
        }

        if (!silent) {
            _uiState.update { it.copy(scanProgress = ScanProgress(isScanning = true, currentFile = "Preparing scan...")) }
        }
        runCatching {
            val latestExisting = repository.getAllTracks()
            val existingById = latestExisting.associateBy { it.id }
            val seenTrackIds = LinkedHashSet<String>(maxOf(latestExisting.size, 64))
            val processedNormalizedUris = LinkedHashSet<String>(maxOf(latestExisting.size, 64))
            val failedRoots = LinkedHashSet<String>()
            val deferredFilenameCandidates = ArrayList<Track>()
            val existingAvailableContentFileNames = latestExisting
                .filter { it.isAvailableLocally && it.localUri.startsWith("content://", ignoreCase = true) }
                .map { it.fileName.lowercase() }
                .toHashSet()
            var newlyAdded = 0
            var relinked = 0
            var lastUiReloadMs = 0L

            fun persistBatch(batch: List<Track>, forceUiReload: Boolean = false) {
                if (batch.isEmpty()) return
                val toPersist = ArrayList<Track>()
                for (track in batch) {
                    val uriKey = normalizeRootPrefix(track.localUri).ifBlank { track.id }
                    if (!processedNormalizedUris.add(uriKey)) continue
                    // Zero-write fast-path: skip SQLite completely for byte-for-byte unchanged cached tracks!
                    val exactExisting = existingById[track.id]
                    val isUnchangedInDb = exactExisting != null &&
                        exactExisting.isAvailableLocally &&
                        exactExisting.localUri == track.localUri &&
                        exactExisting.contentHash == track.contentHash &&
                        exactExisting.fileSize == track.fileSize &&
                        exactExisting.fileModifiedAt == track.fileModifiedAt &&
                        exactExisting.relativePath == track.relativePath
                    if (isUnchangedInDb) {
                        seenTrackIds.add(exactExisting!!.id)
                        continue
                    }
                    toPersist.add(track)
                }
                if (toPersist.isEmpty()) return

                repository.db.transaction {
                    for (track in toPersist) {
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
                existingTracks = latestExisting,
                onBatchScanned = { batch -> persistBatch(batch, forceUiReload = false) },
                onRootInaccessible = { failedRoot -> failedRoots.add(failedRoot) },
                onProgress = { progress ->
                    if (!silent) {
                        _uiState.update {
                            it.copy(
                                scanProgress = progress.copy(
                                    newlyAdded = newlyAdded,
                                    relinked = relinked,
                                ),
                            )
                        }
                    }
                },
            )

            // Process any tracks not already flushed via progressive batches (unchanged tracks hit O(1) zero-write fast-path)
            val remainingToPersist = scannedTracks.filter { track ->
                val uriKey = normalizeRootPrefix(track.localUri).ifBlank { track.id }
                uriKey !in processedNormalizedUris
            }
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
                latestExisting.map { it.id }.toSet()
            } else {
                findProtectedTrackIdsForFailedRoots(latestExisting, failedRoots)
            }
            val removedCount = latestExisting.count {
                it.isAvailableLocally && it.id !in seenTrackIds && it.id !in protectedTrackIds
            }
            if (removedCount > 0) {
                repository.markTracksUnavailableExcept(seenTrackIds, protectedTrackIds)
            }

            libraryBridge.currentLibraryDeltaToken()?.takeIf { it.isNotBlank() }?.let { token ->
                repository.setSyncValue(KEY_LIBRARY_DELTA_TOKEN, token)
            }

            if (!silent) {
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
            }
            val anyChange = newlyAdded > 0 || relinked > 0 || removedCount > 0
            if (anyChange || !silent) {
                reloadFromDatabase()
            }
            if (!silent) {
                val message = when {
                    failedRoots.isNotEmpty() ->
                        "Scanned ${scannedTracks.size} tracks ($newlyAdded new, $relinked updated). " +
                            "${failedRoots.size} unavailable folder(s) skipped — their songs were kept intact."
                    newlyAdded == 0 && relinked == 0 && removedCount == 0 ->
                        "Library up to date (${scannedTracks.size} tracks — 0 changes)"
                    else ->
                        "Library scanned: ${scannedTracks.size} tracks ($newlyAdded new, $relinked updated)"
                }
                showSnackbar(message)
            } else if (anyChange) {
                val summary = buildString {
                    if (newlyAdded > 0) append("+$newlyAdded new")
                    if (relinked > 0) {
                        if (isNotEmpty()) append(", ")
                        append("$relinked updated")
                    }
                    if (removedCount > 0) {
                        if (isNotEmpty()) append(", ")
                        append("$removedCount removed")
                    }
                }
                showSnackbar("Library auto-updated: $summary")
            }
        }.onFailure { err ->
            if (!silent) {
                _uiState.update { it.copy(scanProgress = ScanProgress(isScanning = false)) }
                showSnackbar("Scan failed: ${err.message ?: "Unknown error"}")
            }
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
            scheduleFolderAutoSync()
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
            scheduleFolderAutoSync()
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
            scheduleFolderAutoSync()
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
            scheduleFolderAutoSync()
            showSnackbar("Playlist deleted")
        }
    }

    fun togglePlaylistPinned(playlistId: String) {
        scope.launch {
            repository.togglePlaylistPinned(playlistId)
            reloadFromDatabase()
            scheduleFolderAutoSync()
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        scope.launch {
            val added = repository.addTrackToPlaylist(playlistId, trackId)
            val playlistName = repository.getPlaylistById(playlistId)?.name ?: "playlist"
            reloadFromDatabase()
            if (added) scheduleFolderAutoSync()
            showSnackbar(if (added) "Added to $playlistName" else "Already in $playlistName")
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        scope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            reloadFromDatabase()
            scheduleFolderAutoSync()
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
            scheduleFolderAutoSync()
        }
    }

    fun setPlaylistSort(playlistId: String, order: PlaylistSortOrder, direction: SortDirection) {
        scope.launch {
            repository.updatePlaylistSort(playlistId, order, direction)
            reloadFromDatabase()
            scheduleFolderAutoSync()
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

    fun seekTo(positionMs: Long) {
        playerEngine.seekTo(positionMs)
        val current = queueManager.state.value.currentTrack ?: playerEngine.playbackState.value.currentTrack
        if (current != null) {
            checkpointContextResume(current, positionMs, force = true)
        }
    }

    fun setVolume(volume: Float) = playerEngine.setVolume(volume.coerceIn(0f, 1f))

    fun setPlaybackSpeed(speed: Float) {
        val clamped = (kotlin.math.round(speed.coerceIn(0.5f, 2.5f) * 20f) / 20f)
        playerEngine.setPlaybackSpeed(clamped)
        _uiState.update {
            it.copy(
                playbackSpeed = clamped,
                playbackState = it.playbackState.copy(playbackSpeed = clamped),
            )
        }
        scope.launch {
            repository.setSyncValue(KEY_PLAYBACK_SPEED, clamped.toString())
        }
    }

    fun setContextResumeBehavior(behavior: ContextResumeBehavior) {
        _uiState.update { it.copy(resumeBehavior = behavior) }
        scope.launch {
            repository.setSyncValue(KEY_RESUME_BEHAVIOR, behavior.name)
        }
        showSnackbar("Folder & playlist resume: ${behavior.label}")
    }

    fun setSyncProfileEnabled(enabled: Boolean) {
        _uiState.update { it.copy(syncProfileEnabled = enabled) }
        scope.launch {
            repository.setSyncValue(KEY_SYNC_INCLUDE_PROFILE, if (enabled) "1" else "0")
        }
    }

    fun setSyncResumePointsEnabled(enabled: Boolean) {
        _uiState.update { it.copy(syncResumePointsEnabled = enabled) }
        scope.launch {
            repository.setSyncValue(KEY_SYNC_INCLUDE_RESUME_POINTS, if (enabled) "1" else "0")
        }
    }

    fun updateUserProfile(
        displayName: String,
        bio: String = "",
        avatarBytes: ByteArray? = null,
        clearAvatar: Boolean = false,
    ) {
        scope.launch {
            val current = repository.getUserProfile()
            val (nextPath, nextB64) = when {
                clearAvatar -> null to null
                avatarBytes != null && avatarBytes.isNotEmpty() -> {
                    val savedPath = ArtworkCache.saveArtworkBytes(libraryBridge.artworkCacheDir, avatarBytes, "image/jpeg")
                    val encoded = Base64.getEncoder().encodeToString(avatarBytes)
                    savedPath to encoded
                }
                else -> current.avatarPath to current.avatarBase64
            }
            val updated = UserProfile(
                displayName = displayName.trim(),
                bio = bio.trim(),
                avatarPath = nextPath,
                avatarBase64 = nextB64,
                updatedAt = System.currentTimeMillis(),
            )
            repository.saveUserProfile(updated)
            _uiState.update { it.copy(userProfile = updated) }
            showSnackbar("Profile saved")
            scheduleFolderAutoSync()
        }
    }

    fun onEnterPlaylistContext(playlistId: String) {
        val behavior = _uiState.value.resumeBehavior
        if (behavior == ContextResumeBehavior.OFF) return
        val activeCtx = queueManager.state.value.context
        if (activeCtx?.type == PlaybackContextType.PLAYLIST && activeCtx.id == playlistId &&
            playerEngine.playbackState.value.currentTrack != null
        ) {
            return
        }
        scope.launch {
            val contextKey = buildContextResumeKey(PlaybackContextType.PLAYLIST, playlistId)
            val saved = repository.getContextResumePoint(contextKey) ?: return@launch
            if (saved.positionMs < 2_000L && saved.trackId.isBlank()) return@launch
            val playlist = repository.getPlaylistById(playlistId) ?: return@launch
            val entries = repository.getPlaylistTrackEntries(playlist.id, playlist.sortOrder, playlist.sortDirection)
            val tracks = entries.map { it.track }.filter { it.isAvailableLocally }
            val match = resolveResumeTrack(tracks, saved) ?: return@launch
            if (behavior == ContextResumeBehavior.AUTO_RESUME) {
                resumeFromContext(
                    tracks = tracks,
                    targetTrack = match,
                    context = PlaybackContext(playlist.id, playlist.name, PlaybackContextType.PLAYLIST),
                    positionMs = saved.positionMs,
                )
            } else {
                _uiState.update {
                    it.copy(
                        pendingResumePrompt = PendingResumePrompt(
                            contextKey = contextKey,
                            contextType = PlaybackContextType.PLAYLIST,
                            contextId = playlist.id,
                            contextTitle = playlist.name,
                            track = match,
                            positionMs = saved.positionMs,
                        ),
                    )
                }
            }
        }
    }

    fun onEnterFolderContext(folderPath: String) {
        val behavior = _uiState.value.resumeBehavior
        if (behavior == ContextResumeBehavior.OFF) return
        val activeCtx = queueManager.state.value.context
        val normFolder = folderPath.replace('\\', '/').trim('/')
        if (activeCtx?.type == PlaybackContextType.FOLDER &&
            activeCtx.id.replace('\\', '/').trim('/') == normFolder &&
            playerEngine.playbackState.value.currentTrack != null
        ) {
            return
        }
        scope.launch {
            val contextKey = buildContextResumeKey(PlaybackContextType.FOLDER, normFolder)
            val saved = repository.getContextResumePoint(contextKey) ?: return@launch
            val folder = getFolderGroups().firstOrNull {
                it.path.replace('\\', '/').trim('/').equals(normFolder, ignoreCase = true)
            } ?: return@launch
            val tracks = folder.tracks.filter { it.isAvailableLocally }
            val match = resolveResumeTrack(tracks, saved) ?: return@launch
            if (behavior == ContextResumeBehavior.AUTO_RESUME) {
                resumeFromContext(
                    tracks = tracks,
                    targetTrack = match,
                    context = PlaybackContext(folder.path, folder.displayName, PlaybackContextType.FOLDER),
                    positionMs = saved.positionMs,
                )
            } else {
                _uiState.update {
                    it.copy(
                        pendingResumePrompt = PendingResumePrompt(
                            contextKey = contextKey,
                            contextType = PlaybackContextType.FOLDER,
                            contextId = folder.path,
                            contextTitle = folder.displayName,
                            track = match,
                            positionMs = saved.positionMs,
                        ),
                    )
                }
            }
        }
    }

    fun confirmPendingResume() {
        val prompt = _uiState.value.pendingResumePrompt ?: return
        _uiState.update { it.copy(pendingResumePrompt = null) }
        scope.launch {
            when (prompt.contextType) {
                PlaybackContextType.PLAYLIST -> {
                    val playlist = repository.getPlaylistById(prompt.contextId) ?: return@launch
                    val tracks = repository.getPlaylistTrackEntries(
                        playlist.id,
                        playlist.sortOrder,
                        playlist.sortDirection,
                    ).map { it.track }.filter { it.isAvailableLocally }
                    resumeFromContext(
                        tracks = tracks,
                        targetTrack = prompt.track,
                        context = PlaybackContext(playlist.id, playlist.name, PlaybackContextType.PLAYLIST),
                        positionMs = prompt.positionMs,
                    )
                }
                PlaybackContextType.FOLDER -> {
                    val folder = getFolderGroups().firstOrNull { it.path == prompt.contextId } ?: return@launch
                    val tracks = folder.tracks.filter { it.isAvailableLocally }
                    resumeFromContext(
                        tracks = tracks,
                        targetTrack = prompt.track,
                        context = PlaybackContext(folder.path, folder.displayName, PlaybackContextType.FOLDER),
                        positionMs = prompt.positionMs,
                    )
                }
                else -> Unit
            }
        }
    }

    fun dismissPendingResume(clearSaved: Boolean = false) {
        val prompt = _uiState.value.pendingResumePrompt
        _uiState.update { it.copy(pendingResumePrompt = null) }
        if (clearSaved && prompt != null) {
            scope.launch {
                repository.clearContextResumePoint(
                    contextKey = prompt.contextKey,
                    contextType = prompt.contextType,
                    contextId = prompt.contextId,
                    clearedAt = nextMonotonicResumeTimestamp(),
                )
                scheduleFolderAutoSync()
            }
        }
    }

    private fun resolveResumeTrack(tracks: List<Track>, saved: ContextResumePoint): Track? {
        return tracks.firstOrNull { it.id == saved.trackId }
            ?: saved.trackContentHash.takeIf { it.isNotBlank() }?.let { h -> tracks.firstOrNull { it.contentHash == h } }
            ?: if (saved.trackContentHash.isBlank()) {
                saved.trackRelativePath.takeIf { it.isNotBlank() }?.let { p -> tracks.firstOrNull { it.relativePath.equals(p, ignoreCase = true) } }
                    ?: saved.trackFileName.takeIf { it.isNotBlank() }?.let { n -> tracks.firstOrNull { it.fileName.equals(n, ignoreCase = true) } }
            } else {
                null
            }
    }

    private fun resumeFromContext(
        tracks: List<Track>,
        targetTrack: Track,
        context: PlaybackContext,
        positionMs: Long,
    ) {
        val idx = tracks.indexOfFirst { it.id == targetTrack.id }
        if (idx < 0) return
        val safePos = if (targetTrack.durationMs > 0L) {
            positionMs.coerceIn(0L, (targetTrack.durationMs - 1_500L).coerceAtLeast(0L))
        } else {
            positionMs.coerceAtLeast(0L)
        }
        val chosen = queueManager.playFromContext(
            tracks = tracks,
            startIndex = idx,
            playbackContext = context,
        )
        if (chosen != null) {
            startPlayingTrack(chosen, startPositionMs = safePos)
        }
    }

    private fun nextMonotonicResumeTimestamp(): Long =
        lastResumeTimestampMs.updateAndGet { prev -> maxOf(System.currentTimeMillis(), prev + 1L) }

    private fun checkpointContextResume(track: Track, positionMs: Long, force: Boolean) {
        if (_uiState.value.resumeBehavior == ContextResumeBehavior.OFF) return
        if (contextEndedNaturally) return
        val qState = queueManager.state.value
        if (qState.isCurrentTrackFromUserQueue) return
        val ctx = qState.context ?: return
        if (ctx.type != PlaybackContextType.PLAYLIST && ctx.type != PlaybackContextType.FOLDER) return
        if (track.durationMs > 5_000L && positionMs >= track.durationMs - 1_500L) return
        val now = System.currentTimeMillis()
        if (!force) {
            val prev = lastResumeCheckpointAtMs.get()
            if (now - prev < RESUME_CHECKPOINT_INTERVAL_MS) return
            if (!lastResumeCheckpointAtMs.compareAndSet(prev, now)) return
        } else {
            lastResumeCheckpointAtMs.set(now)
        }
        val key = buildContextResumeKey(ctx.type, ctx.id)
        val clampedPos = positionMs.coerceAtLeast(0L)
        val monotonicTs = nextMonotonicResumeTimestamp()
        scope.launch {
            repository.saveContextResumePoint(
                ContextResumePoint(
                    contextKey = key,
                    contextType = ctx.type,
                    contextId = ctx.id,
                    trackId = track.id,
                    trackContentHash = track.contentHash,
                    trackRelativePath = track.relativePath,
                    trackFileName = track.fileName,
                    trackTitle = track.title,
                    positionMs = clampedPos,
                    updatedAt = monotonicTs,
                    deletedAt = null,
                ),
            )
        }
    }

    fun toggleShuffle() = queueManager.toggleShuffle()

    fun cycleRepeatMode() = queueManager.cycleRepeatMode()

    private fun startPlayingTrack(track: Track, startPositionMs: Long = 0L) {
        contextEndedNaturally = false
        playerEngine.setPlaybackSpeed(_uiState.value.playbackSpeed)
        if (startPositionMs > 0L) {
            playerEngine.play(track, startPositionMs)
        } else {
            playerEngine.play(track)
        }
        checkpointContextResume(track, startPositionMs, force = true)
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
            scheduleFolderAutoSync()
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

    fun cleanWebsiteArtifactsAcrossLibrary(
        writeToAudioFiles: Boolean = true,
        renameAudioFiles: Boolean = true,
    ) {
        scope.launch {
            val candidates = repository.getAllTracks()
            var cleanedCount = 0
            var filesWritten = 0
            var filesRenamed = 0
            var fileWriteSkipped = 0
            for (track in candidates) {
                val patch = MetadataSanitizer.buildCleanPatch(
                    track = track,
                    writeToAudioFile = writeToAudioFiles,
                    renameAudioFile = writeToAudioFiles && renameAudioFiles,
                ) ?: continue
                var fileWriteRes: FileTagWriteResult? = null
                if (patch.writeToAudioFile) {
                    if (track.isAvailableLocally) {
                        libraryBridge.writeTagsToLocalFile(track, patch)
                            .onSuccess { res ->
                                fileWriteRes = res
                                filesWritten++
                                if (res.renamed) filesRenamed++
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
                    newContentHash = fileWriteRes?.contentHash,
                    newLocalUri = fileWriteRes?.newLocalUri,
                    newFileName = fileWriteRes?.newFileName,
                    newRelativePath = fileWriteRes?.newRelativePath,
                    newFileSize = fileWriteRes?.newFileSize,
                    newFileModifiedAt = fileWriteRes?.newFileModifiedAt,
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
                    fileWriteSkipped > 0 -> "Cleaned $cleanedCount entries ($filesWritten files written, $filesRenamed renamed, $fileWriteSkipped skipped)"
                    filesRenamed > 0 -> "Cleaned $cleanedCount tracks, wrote $filesWritten audio files & renamed $filesRenamed"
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

    fun applyBatchMetadataChanges(
        writeToAudioFiles: Boolean = true,
        renameAudioFiles: Boolean = true,
    ) {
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
            var filesRenamed = 0
            var fileWriteWarnings = 0
            val shouldRename = writeToAudioFiles && renameAudioFiles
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
                            renameAudioFile = shouldRename,
                        )
                    }
                    BatchMetadataAction.CLEAN_SITE_LINKS_ONLY -> {
                        MetadataSanitizer.buildCleanPatch(
                            track = track,
                            writeToAudioFile = writeToAudioFiles,
                            renameAudioFile = shouldRename,
                        ) ?: continue
                    }
                    BatchMetadataAction.SKIP -> continue
                }

                val newArtPath = patch.artworkBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
                    ArtworkCache.saveArtworkBytes(libraryBridge.artworkCacheDir, bytes, patch.artworkMimeType)
                }
                var fileWriteRes: FileTagWriteResult? = null
                if (patch.writeToAudioFile) {
                    if (track.isAvailableLocally) {
                        libraryBridge.writeTagsToLocalFile(track, patch)
                            .onSuccess { res ->
                                fileWriteRes = res
                                filesWritten++
                                if (res.renamed) filesRenamed++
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
                    newContentHash = fileWriteRes?.contentHash,
                    newLocalUri = fileWriteRes?.newLocalUri,
                    newFileName = fileWriteRes?.newFileName,
                    newRelativePath = fileWriteRes?.newRelativePath,
                    newFileSize = fileWriteRes?.newFileSize,
                    newFileModifiedAt = fileWriteRes?.newFileModifiedAt,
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
                    fileWriteWarnings == 0 && filesRenamed > 0 ->
                        "Updated $libraryUpdated tracks, wrote $filesWritten audio files & renamed $filesRenamed"
                    fileWriteWarnings == 0 ->
                        "Updated $libraryUpdated tracks & wrote $filesWritten audio files"
                    else ->
                        "Updated $libraryUpdated tracks ($filesWritten written, $filesRenamed renamed, $fileWriteWarnings skipped — check write access)"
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

            var fileWriteRes: FileTagWriteResult? = null
            var fileWriteWarning: String? = null
            if (patch.writeToAudioFile && track.isAvailableLocally) {
                val writeResult = libraryBridge.writeTagsToLocalFile(track, patch)
                writeResult.onSuccess { res ->
                    fileWriteRes = res
                }.onFailure { err ->
                    fileWriteWarning = err.message ?: "Could not write directly to audio file"
                }
            }

            val updated = repository.updateTrackMetadata(
                trackId = track.id,
                patch = patch,
                newArtworkPath = newArtworkPath,
                newContentHash = fileWriteRes?.contentHash,
                newLocalUri = fileWriteRes?.newLocalUri,
                newFileName = fileWriteRes?.newFileName,
                newRelativePath = fileWriteRes?.newRelativePath,
                newFileSize = fileWriteRes?.newFileSize,
                newFileModifiedAt = fileWriteRes?.newFileModifiedAt,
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
                    val renamedName = fileWriteRes?.takeIf { it.renamed }?.newFileName
                    when {
                        renamedName != null -> "Saved tags & renamed file to $renamedName"
                        patch.writeToAudioFile -> "Saved metadata to database & audio file"
                        else -> "Saved metadata to database"
                    }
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

    fun scheduleFolderAutoSync(delayMs: Long = 1_500L) {
        val hasFolder = !_uiState.value.syncFolderUri.isNullOrBlank() ||
            !repository.getSyncValue(KEY_SYNC_FOLDER_URI).isNullOrBlank()
        if (!hasFolder) return
        if (_uiState.value.isFolderSyncing) {
            autoSyncPendingWhileRunning.set(true)
            return
        }
        pendingAutoSyncJob?.cancel()
        pendingAutoSyncJob = scope.launch {
            if (delayMs > 0L) delay(delayMs)
            syncWithFolder(silent = true)
        }
    }

    fun syncWithFolder(silent: Boolean = false) {
        if (_uiState.value.isFolderSyncing) {
            autoSyncPendingWhileRunning.set(true)
            return
        }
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
                if (autoSyncPendingWhileRunning.compareAndSet(true, false)) {
                    scheduleFolderAutoSync(delayMs = 500L)
                }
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
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_RESUME_BEHAVIOR = "context_resume_behavior"
        private const val KEY_SYNC_INCLUDE_PROFILE = "sync_include_profile"
        private const val KEY_SYNC_INCLUDE_RESUME_POINTS = "sync_include_resume_points"
        private const val KEY_LIBRARY_DELTA_TOKEN = "library_delta_token"
        private const val RESUME_CHECKPOINT_INTERVAL_MS = 4_000L
        private const val WATCHER_DEBOUNCE_MS = 1_500L
        private const val AUTO_DELTA_COOLDOWN_MS = 15_000L

        fun buildContextResumeKey(type: PlaybackContextType, id: String): String = when (type) {
            PlaybackContextType.PLAYLIST -> "playlist:${id.trim()}"
            PlaybackContextType.FOLDER -> "folder:${id.replace('\\', '/').trim('/').lowercase()}"
            else -> "${type.name.lowercase()}:${id.trim()}"
        }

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
        val qState = queueManager.state.value
        val current = qState.currentTrack ?: playerEngine.playbackState.value.currentTrack
        val ctx = qState.context
        val pos = playerEngine.playbackState.value.positionMs
        val nearEnd = current != null && current.durationMs > 5_000L && pos >= current.durationMs - 1_500L
        if (
            _uiState.value.resumeBehavior != ContextResumeBehavior.OFF &&
            !contextEndedNaturally &&
            !qState.isCurrentTrackFromUserQueue &&
            !nearEnd &&
            current != null &&
            ctx != null &&
            (ctx.type == PlaybackContextType.PLAYLIST || ctx.type == PlaybackContextType.FOLDER)
        ) {
            runCatching {
                repository.saveContextResumePoint(
                    ContextResumePoint(
                        contextKey = buildContextResumeKey(ctx.type, ctx.id),
                        contextType = ctx.type,
                        contextId = ctx.id,
                        trackId = current.id,
                        trackContentHash = current.contentHash,
                        trackRelativePath = current.relativePath,
                        trackFileName = current.fileName,
                        trackTitle = current.title,
                        positionMs = pos.coerceAtLeast(0L),
                        updatedAt = nextMonotonicResumeTimestamp(),
                        deletedAt = null,
                    ),
                )
            }
        }
        pendingAutoSyncJob?.cancel()
        synchronized(watcherLock) {
            pendingWatcherJob?.cancel()
            pendingWatcherJob = null
            runCatching { stopLibraryWatcher?.invoke() }
            stopLibraryWatcher = null
        }
        scope.cancel()
        playerEngine.release()
        metadataService.close()
        lyricsService.close()
        googleDriveSyncService.close()
        updateCheckerService.close()
        repository.db.close()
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
