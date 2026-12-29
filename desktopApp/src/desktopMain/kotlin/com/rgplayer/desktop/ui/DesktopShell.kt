package com.rgplayer.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rgplayer.desktop.sync.DesktopOAuthHelper
import com.rgplayer.shared.model.FolderGroup
import com.rgplayer.shared.model.LibrarySortOrder
import com.rgplayer.shared.model.PlaybackContextType
import com.rgplayer.shared.model.PlaybackState
import com.rgplayer.shared.model.Playlist
import com.rgplayer.shared.model.PlaylistSortOrder
import com.rgplayer.shared.model.PlaylistTrackEntry
import com.rgplayer.shared.model.RepeatMode
import com.rgplayer.shared.model.ScanProgress
import com.rgplayer.shared.model.SortDirection
import com.rgplayer.shared.model.SyncStatus
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.search.TrackSearchEngine
import com.rgplayer.shared.state.RgPlayerStore
import com.rgplayer.shared.state.RgPlayerUiState
import com.rgplayer.shared.ui.components.AddToPlaylistDialog
import com.rgplayer.shared.ui.components.BatchMetadataFixerDialog
import com.rgplayer.shared.ui.components.ContextResumePromptDialog
import com.rgplayer.shared.ui.components.CreatePlaylistDialog
import com.rgplayer.shared.ui.components.MetadataFixerDialog
import com.rgplayer.shared.ui.components.PlaybackSpeedDialog
import com.rgplayer.shared.ui.components.UserProfileAvatar
import com.rgplayer.shared.ui.components.UserProfileEditorDialog
import com.rgplayer.shared.ui.components.formatPlaybackSpeed
import com.rgplayer.shared.ui.components.PlaylistCollageArtwork
import com.rgplayer.shared.ui.components.QueuePanelContent
import com.rgplayer.shared.ui.components.SortOrderDialog
import com.rgplayer.shared.ui.components.PlayerIcons
import com.rgplayer.shared.ui.components.PlayerPlayButton
import com.rgplayer.shared.ui.components.PlayerSlimSlider
import com.rgplayer.shared.ui.components.SwipeableTrackRow
import com.rgplayer.shared.ui.components.SyncAndBackupDialog
import com.rgplayer.shared.ui.components.SyncedLyricsContent
import com.rgplayer.shared.ui.components.TrackArtwork
import kotlinx.coroutines.flow.StateFlow
import com.rgplayer.shared.ui.theme.RgPlayerColors
import com.rgplayer.shared.ui.theme.RgPlayerDimens
import com.rgplayer.shared.ui.util.formatDuration
import com.rgplayer.shared.update.UpdatePlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.Image
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.WindowScope
import java.util.Calendar

private enum class DesktopDestination {
    HOME,
    SEARCH,
    LOCAL_FILES,
    FOLDERS,
    PLAYLIST,
}

private data class DesktopNavEntry(
    val destination: DesktopDestination,
    val playlistId: String? = null,
    val folderPath: String? = null,
)

private enum class RightPanelMode {
    CLOSED,
    QUEUE,
    LYRICS,
    NOW_PLAYING,
}

private enum class SortDialogTarget {
    LOCAL_FILES,
    PLAYLIST,
}

@Composable
fun DesktopShell(
    store: RgPlayerStore,
    logoBitmap: ImageBitmap? = null,
    windowScope: WindowScope? = null,
    isMaximized: Boolean = false,
    onMinimizeWindow: (() -> Unit)? = null,
    onToggleMaximizeWindow: (() -> Unit)? = null,
    onCloseWindow: (() -> Unit)? = null,
    onSuppressSpaceShortcutChanged: (Boolean) -> Unit = {},
) {
    val uiState by store.uiState.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var destination by remember { mutableStateOf(DesktopDestination.HOME) }
    var lastNonSearchDestination by remember { mutableStateOf(DesktopDestination.HOME) }
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }
    var navHistory by remember { mutableStateOf(listOf(DesktopNavEntry(DesktopDestination.HOME))) }
    var navIndex by remember { mutableStateOf(0) }
    var rightPanelMode by remember { mutableStateOf(RightPanelMode.CLOSED) }

    val folderGroups = remember(uiState.allTracks) { store.getFolderGroups() }

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var confirmDeletePlaylist by remember { mutableStateOf<Playlist?>(null) }
    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var containingPlaylistIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sortDialogTarget by remember { mutableStateOf<SortDialogTarget?>(null) }
    var showSyncDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var googleClientId by remember { mutableStateOf<String?>(null) }

    var textFieldFocusedCount by remember { mutableStateOf(0) }
    val onTextFocusChanged: (Boolean) -> Unit = { focused ->
        textFieldFocusedCount = (textFieldFocusedCount + if (focused) 1 else -1).coerceAtLeast(0)
    }

    val hasBlockingDialog = showCreatePlaylistDialog ||
        editingPlaylist != null ||
        confirmDeletePlaylist != null ||
        addToPlaylistTrack != null ||
        sortDialogTarget != null ||
        showSyncDialog ||
        showProfileDialog ||
        showSpeedDialog ||
        uiState.pendingResumePrompt != null ||
        uiState.metadataTargetTrack != null ||
        uiState.batchMetadataState.isOpen

    LaunchedEffect(textFieldFocusedCount, hasBlockingDialog) {
        onSuppressSpaceShortcutChanged(textFieldFocusedCount > 0 || hasBlockingDialog)
    }

    // Playlist 2x2 collage cover cache computed in a single batched SQL query off the UI thread.
    var playlistCovers by remember { mutableStateOf<Map<String, List<String?>>>(emptyMap()) }
    LaunchedEffect(uiState.playlists, uiState.allTracks, uiState.selectedPlaylistEntries) {
        playlistCovers = withContext(Dispatchers.IO) {
            val batched = store.repository.getPlaylistCoverPathsBatch(maxPerPlaylist = 4)
            uiState.playlists.associate { playlist ->
                val covers = if (!playlist.coverPath.isNullOrBlank()) {
                    listOf(playlist.coverPath)
                } else {
                    batched[playlist.id].orEmpty()
                }
                playlist.id to covers
            }
        }
    }

    // Load playlists containing target track when opening AddToPlaylistDialog.
    LaunchedEffect(addToPlaylistTrack, uiState.playlists) {
        val target = addToPlaylistTrack
        containingPlaylistIds = if (target != null) {
            withContext(Dispatchers.IO) { store.getPlaylistsContainingTrack(target.id) }
        } else {
            emptySet()
        }
    }

    // Load Google Drive OAuth Client ID when opening SyncAndBackupDialog.
    LaunchedEffect(showSyncDialog, uiState.syncStatus) {
        if (showSyncDialog) {
            googleClientId = withContext(Dispatchers.IO) { store.getGoogleDriveClientId() }
        }
    }

    // Fallback if currently viewed playlist is deleted.
    LaunchedEffect(destination, uiState.selectedPlaylistId, uiState.selectedPlaylist) {
        if (destination == DesktopDestination.PLAYLIST &&
            uiState.selectedPlaylistId == null &&
            uiState.selectedPlaylist == null
        ) {
            destination = DesktopDestination.HOME
        }
    }

    // Fallback if currently viewed folder disappears after a rescan.
    LaunchedEffect(destination, selectedFolderPath, folderGroups) {
        if (destination == DesktopDestination.FOLDERS &&
            selectedFolderPath != null &&
            folderGroups.none { it.path == selectedFolderPath }
        ) {
            selectedFolderPath = null
        }
    }

    // Snackbar bridge.
    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        store.clearSnackbar()
    }

    val currentTrack = uiState.queueState.currentTrack ?: uiState.playbackState.currentTrack

    val pickAndAddFolder: () -> Unit = {
        scope.launch {
            val selectedPath = DesktopFileDialogs.pickMusicFolder()
            if (!selectedPath.isNullOrBlank()) {
                val displayName = File(selectedPath).name.ifBlank { selectedPath }
                store.addLibraryRootAndScan(selectedPath, displayName)
            }
        }
    }

    var navTransitionDir by remember { mutableStateOf(0) }

    val pushNavEntry: (DesktopNavEntry) -> Unit = { entry ->
        val current = navHistory.getOrNull(navIndex)
        if (current != entry) {
            navTransitionDir = when {
                current?.destination == DesktopDestination.FOLDERS &&
                    entry.destination == DesktopDestination.FOLDERS &&
                    current.folderPath == null && entry.folderPath != null -> 1
                current?.destination == DesktopDestination.FOLDERS &&
                    entry.destination == DesktopDestination.FOLDERS &&
                    current.folderPath != null && entry.folderPath == null -> -1
                else -> 0
            }
            navHistory = navHistory.take(navIndex + 1) + entry
            navIndex = navHistory.lastIndex
        }
    }

    val applyNavEntry: (DesktopNavEntry) -> Unit = { entry ->
        if (entry.destination != DesktopDestination.SEARCH && uiState.searchQuery.isNotEmpty()) {
            store.setSearchQuery("")
        }
        store.selectPlaylist(entry.playlistId)
        selectedFolderPath = entry.folderPath
        if (entry.destination != DesktopDestination.SEARCH) {
            lastNonSearchDestination = entry.destination
        }
        destination = entry.destination
    }

    val canGoBack = navIndex > 0
    val canGoForward = navIndex < navHistory.lastIndex

    val navigateBack: () -> Unit = {
        if (navIndex > 0) {
            navTransitionDir = -1
            navIndex -= 1
            applyNavEntry(navHistory[navIndex])
        }
    }

    val navigateForward: () -> Unit = {
        if (navIndex < navHistory.lastIndex) {
            navTransitionDir = 1
            navIndex += 1
            applyNavEntry(navHistory[navIndex])
        }
    }

    val openPlaylist: (String) -> Unit = { playlistId ->
        store.selectPlaylist(playlistId)
        selectedFolderPath = null
        lastNonSearchDestination = DesktopDestination.PLAYLIST
        destination = DesktopDestination.PLAYLIST
        pushNavEntry(DesktopNavEntry(DesktopDestination.PLAYLIST, playlistId = playlistId))
        store.onEnterPlaylistContext(playlistId)
    }

    val openLocalFiles: () -> Unit = {
        store.selectPlaylist(null)
        selectedFolderPath = null
        lastNonSearchDestination = DesktopDestination.LOCAL_FILES
        destination = DesktopDestination.LOCAL_FILES
        pushNavEntry(DesktopNavEntry(DesktopDestination.LOCAL_FILES))
    }

    val openFolders: (String?) -> Unit = { folderPath ->
        store.selectPlaylist(null)
        selectedFolderPath = folderPath
        lastNonSearchDestination = DesktopDestination.FOLDERS
        destination = DesktopDestination.FOLDERS
        pushNavEntry(DesktopNavEntry(DesktopDestination.FOLDERS, folderPath = folderPath))
        if (!folderPath.isNullOrBlank()) {
            store.onEnterFolderContext(folderPath)
        }
    }

    val openHome: () -> Unit = {
        if (uiState.searchQuery.isNotEmpty()) {
            store.setSearchQuery("")
        }
        store.selectPlaylist(null)
        selectedFolderPath = null
        lastNonSearchDestination = DesktopDestination.HOME
        destination = DesktopDestination.HOME
        pushNavEntry(DesktopNavEntry(DesktopDestination.HOME))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.AppFrameBase),
    ) {
        // 1. Top Global Nav Bar (64.dp, #000000)
        DesktopTopBar(
            searchQuery = uiState.searchQuery,
            isHomeSelected = destination == DesktopDestination.HOME,
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            scanProgress = uiState.scanProgress,
            syncStatus = uiState.syncStatus,
            onBackClick = navigateBack,
            onForwardClick = navigateForward,
            onHomeClick = openHome,
            onSearchQueryChange = { query ->
                store.setSearchQuery(query)
                if (query.isNotBlank()) {
                    if (destination != DesktopDestination.SEARCH) {
                        lastNonSearchDestination = destination
                        pushNavEntry(DesktopNavEntry(DesktopDestination.SEARCH))
                    }
                    destination = DesktopDestination.SEARCH
                } else if (destination == DesktopDestination.SEARCH) {
                    destination = lastNonSearchDestination
                }
            },
            onSearchFocusChanged = onTextFocusChanged,
            onAddFolderClick = pickAndAddFolder,
            onBatchFixTagsClick = { store.openBatchMetadataFixer() },
            onSyncBackupClick = { showSyncDialog = true },
            onRescanClick = { store.rescanLibrary() },
            logoBitmap = logoBitmap,
            windowScope = windowScope,
            isMaximized = isMaximized,
            onMinimizeWindow = onMinimizeWindow,
            onToggleMaximizeWindow = onToggleMaximizeWindow,
            onCloseWindow = onCloseWindow,
        )

        // 2. 3-Pane Body (#000000 frame with 8.dp gaps between rounded 8.dp #121212 panels)
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Left Library Sidebar (290.dp)
            LibrarySidebar(
                playlists = uiState.playlists,
                playlistCovers = playlistCovers,
                localTrackCount = uiState.allTracks.size,
                folderCount = folderGroups.size,
                librarySortOrder = uiState.librarySortOrder,
                destination = destination,
                selectedPlaylistId = uiState.selectedPlaylistId,
                playingContext = uiState.queueState.context,
                isPlaying = uiState.playbackState.isPlaying,
                onSelectLocalFiles = openLocalFiles,
                onSelectFolders = { openFolders(null) },
                onSelectPlaylist = openPlaylist,
                onCreatePlaylist = { showCreatePlaylistDialog = true },
                onCycleSortOrder = {
                    val values = LibrarySortOrder.entries
                    val next = values[(values.indexOf(uiState.librarySortOrder) + 1) % values.size]
                    store.setLibrarySortOrder(next)
                },
                onPlayPlaylist = { store.playPlaylist(it.id, shuffled = false) },
                onRenamePlaylist = { editingPlaylist = it },
                onTogglePinPlaylist = { store.togglePlaylistPinned(it.id) },
                onDeletePlaylist = { confirmDeletePlaylist = it },
                modifier = Modifier
                    .width(290.dp)
                    .fillMaxHeight(),
            )

            // Center Main Content (weight 1f) with smooth crossfade transitions
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RgPlayerColors.BackgroundBase),
            ) {
                AnimatedContent(
                    targetState = Triple(destination, uiState.selectedPlaylistId, selectedFolderPath),
                    transitionSpec = {
                        when {
                            navTransitionDir > 0 -> {
                                (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { it / 14 } +
                                    scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.985f)) togetherWith
                                    (fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                        slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -it / 22 } +
                                        scaleOut(tween(180), targetScale = 0.99f))
                            }
                            navTransitionDir < 0 -> {
                                (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                    slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 14 } +
                                    scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.985f)) togetherWith
                                    (fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                        slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 22 } +
                                        scaleOut(tween(180), targetScale = 0.99f))
                            }
                            else -> {
                                (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                    slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it / 20 } +
                                    scaleIn(tween(280, easing = FastOutSlowInEasing), initialScale = 0.982f)) togetherWith
                                    (fadeOut(tween(150, easing = FastOutSlowInEasing)) +
                                        slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { -it / 36 })
                            }
                        }
                    },
                    label = "desktopCenterCanvas",
                ) { (targetDest, _, targetFolderPath) ->
                when (targetDest) {
                    DesktopDestination.HOME -> HomeContent(
                        uiState = uiState,
                        playlistCovers = playlistCovers,
                        currentTrack = currentTrack,
                        onOpenLocalFiles = openLocalFiles,
                        onOpenPlaylist = openPlaylist,
                        onPlayLocalFiles = { store.playAllTracks(shuffled = false) },
                        onPlayPlaylist = { store.playPlaylist(it.id, shuffled = false) },
                        onPlayTrack = { store.playTrackFromAllTracks(it) },
                        onAddFolder = pickAndAddFolder,
                        onImportBackup = {
                            scope.launch {
                                val file = DesktopFileDialogs.pickBackupImportFile()
                                if (file != null) store.importLocalBackup(file)
                            }
                        },
                        onAddToQueue = store::addToQueue,
                        onPlayNext = store::playNext,
                        onAddToPlaylist = { addToPlaylistTrack = it },
                        onEditMetadata = store::openMetadataFixer,
                    )

                    DesktopDestination.SEARCH -> SearchResultsContent(
                        query = uiState.searchQuery,
                        allTracks = uiState.allTracks,
                        playlists = uiState.playlists,
                        playlistCovers = playlistCovers,
                        currentTrack = currentTrack,
                        isPlaying = uiState.playbackState.isPlaying,
                        onOpenPlaylist = openPlaylist,
                        onPlayPlaylist = { store.playPlaylist(it.id, shuffled = false) },
                        onPlayTrack = { store.playTrackFromAllTracks(it) },
                        onAddToQueue = store::addToQueue,
                        onPlayNext = store::playNext,
                        onAddToPlaylist = { addToPlaylistTrack = it },
                        onEditMetadata = store::openMetadataFixer,
                    )

                    DesktopDestination.LOCAL_FILES -> LocalFilesContent(
                        tracks = uiState.allTracks,
                        folderCount = uiState.libraryRoots.size,
                        sortOrder = uiState.allTracksSortOrder,
                        sortDirection = uiState.allTracksSortDirection,
                        currentTrack = currentTrack,
                        isPlaying = uiState.playbackState.isPlaying,
                        isPlayingLocalContext = uiState.queueState.context?.type == PlaybackContextType.ALL_TRACKS,
                        shuffleEnabled = uiState.queueState.shuffleEnabled,
                        onPlayPauseLocal = {
                            if (uiState.queueState.context?.type == PlaybackContextType.ALL_TRACKS && currentTrack != null) {
                                store.togglePlayPause()
                            } else {
                                store.playAllTracks(shuffled = false)
                            }
                        },
                        onShuffleLocal = { store.playAllTracks(shuffled = true) },
                        onOpenSortDialog = { sortDialogTarget = SortDialogTarget.LOCAL_FILES },
                        onAddFolder = pickAndAddFolder,
                        onRescan = { store.rescanLibrary() },
                        onBatchFixTags = { store.openBatchMetadataFixer("Local Files") },
                        onPlayTrack = { store.playTrackFromAllTracks(it) },
                        onAddToQueue = store::addToQueue,
                        onPlayNext = store::playNext,
                        onAddToPlaylist = { addToPlaylistTrack = it },
                        onEditMetadata = store::openMetadataFixer,
                        onFilterFocusChanged = onTextFocusChanged,
                    )

                    DesktopDestination.FOLDERS -> {
                        val activeFolder = targetFolderPath?.let { path ->
                            folderGroups.firstOrNull { it.path == path }
                        }
                        if (activeFolder == null) {
                            FoldersOverviewContent(
                                folders = folderGroups,
                                totalSongCount = uiState.allTracks.size,
                                playingContext = uiState.queueState.context,
                                isPlaying = uiState.playbackState.isPlaying,
                                onOpenFolder = { folder -> openFolders(folder.path) },
                                onPlayFolder = { folder ->
                                    val isCurrent = uiState.queueState.context?.type == PlaybackContextType.FOLDER &&
                                        uiState.queueState.context?.id == folder.path &&
                                        currentTrack != null
                                    if (isCurrent) {
                                        store.togglePlayPause()
                                    } else {
                                        store.playFolder(folder, shuffled = false)
                                    }
                                },
                                onAddFolder = pickAndAddFolder,
                                onFilterFocusChanged = onTextFocusChanged,
                            )
                        } else {
                            val isPlayingThisFolder =
                                uiState.queueState.context?.type == PlaybackContextType.FOLDER &&
                                    uiState.queueState.context?.id == activeFolder.path
                            FolderDetailContent(
                                folder = activeFolder,
                                currentTrack = currentTrack,
                                isPlaying = uiState.playbackState.isPlaying,
                                isPlayingThisFolder = isPlayingThisFolder,
                                shuffleEnabled = uiState.queueState.shuffleEnabled,
                                onBackToFolders = { openFolders(null) },
                                onPlayPauseFolder = {
                                    if (isPlayingThisFolder && currentTrack != null) {
                                        store.togglePlayPause()
                                    } else {
                                        store.playFolder(activeFolder, shuffled = false)
                                    }
                                },
                                onShuffleFolder = { store.playFolder(activeFolder, shuffled = true) },
                                onFixTagsInFolder = {
                                    store.startBatchMetadataScan(
                                        activeFolder.tracks,
                                        "Folder: ${activeFolder.displayName}",
                                    )
                                },
                                onCreatePlaylistFromFolder = {
                                    store.createPlaylistFromFolder(activeFolder) { created ->
                                        scope.launch { openPlaylist(created.id) }
                                    }
                                },
                                onPlayTrack = { track -> store.playTrackFromFolder(activeFolder, track) },
                                onAddToQueue = store::addToQueue,
                                onPlayNext = store::playNext,
                                onAddToPlaylist = { addToPlaylistTrack = it },
                                onEditMetadata = store::openMetadataFixer,
                                onFilterFocusChanged = onTextFocusChanged,
                            )
                        }
                    }

                    DesktopDestination.PLAYLIST -> {
                        val playlist = uiState.selectedPlaylist
                        if (playlist != null) {
                            val detailCovers = remember(playlist, uiState.selectedPlaylistEntries, playlistCovers) {
                                if (!playlist.coverPath.isNullOrBlank()) {
                                    listOf(playlist.coverPath)
                                } else {
                                    uiState.selectedPlaylistEntries
                                        .mapNotNull { it.track.artworkPath }
                                        .distinct()
                                        .take(4)
                                        .ifEmpty { playlistCovers[playlist.id].orEmpty() }
                                }
                            }
                            PlaylistDetailContent(
                                playlist = playlist,
                                entries = uiState.selectedPlaylistEntries,
                                coverPaths = detailCovers,
                                currentTrack = currentTrack,
                                isPlaying = uiState.playbackState.isPlaying,
                                isPlayingThisPlaylist = uiState.queueState.context?.type == PlaybackContextType.PLAYLIST &&
                                    uiState.queueState.context?.id == playlist.id,
                                shuffleEnabled = uiState.queueState.shuffleEnabled,
                                onPlayPausePlaylist = {
                                    val isCurrent = uiState.queueState.context?.type == PlaybackContextType.PLAYLIST &&
                                        uiState.queueState.context?.id == playlist.id &&
                                        currentTrack != null
                                    if (isCurrent) {
                                        store.togglePlayPause()
                                    } else {
                                        store.playPlaylist(playlist.id, shuffled = false)
                                    }
                                },
                                onShufflePlaylist = { store.playPlaylist(playlist.id, shuffled = true) },
                                onOpenSortDialog = { sortDialogTarget = SortDialogTarget.PLAYLIST },
                                onRenamePlaylist = { editingPlaylist = playlist },
                                onTogglePin = { store.togglePlaylistPinned(playlist.id) },
                                onBatchFixTags = {
                                    store.openBatchMetadataFixer(
                                        scopeLabel = playlist.name,
                                        initialPlaylistId = playlist.id,
                                    )
                                },
                                onDeletePlaylist = { confirmDeletePlaylist = playlist },
                                onPlayTrack = { store.playTrackFromPlaylist(playlist.id, it.id) },
                                onAddToQueue = store::addToQueue,
                                onPlayNext = store::playNext,
                                onAddToPlaylist = { addToPlaylistTrack = it },
                                onEditMetadata = store::openMetadataFixer,
                                onRemoveFromPlaylist = { track -> store.removeTrackFromPlaylist(playlist.id, track.id) },
                                onMoveTrack = { from, to -> store.reorderPlaylistTrack(playlist.id, from, to, playlist.sortDirection) },
                                onBrowseLocalFiles = openLocalFiles,
                                onFilterFocusChanged = onTextFocusChanged,
                            )
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    text = "Select a playlist from Your Library",
                                    color = RgPlayerColors.EssentialSecondary,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
                }

                // Floating Snackbar above player bar
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp, start = 16.dp, end = 16.dp),
                ) { data ->
                    Snackbar(
                        containerColor = RgPlayerColors.BackgroundElevatedHighlight,
                        contentColor = RgPlayerColors.EssentialBase,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = data.visuals.message,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }

            // Right Expandable Side Panel (340.dp) with smooth smooth slide-in/out
            var lastOpenPanelMode by remember { mutableStateOf(RightPanelMode.QUEUE) }
            if (rightPanelMode != RightPanelMode.CLOSED) {
                lastOpenPanelMode = rightPanelMode
            }
            AnimatedVisibility(
                visible = rightPanelMode != RightPanelMode.CLOSED,
                enter = expandHorizontally(tween(260, easing = FastOutSlowInEasing), expandFrom = Alignment.End) +
                    slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { it / 3 } +
                    fadeIn(tween(220)),
                exit = shrinkHorizontally(tween(210, easing = FastOutSlowInEasing), shrinkTowards = Alignment.End) +
                    slideOutHorizontally(tween(210, easing = FastOutSlowInEasing)) { it / 3 } +
                    fadeOut(tween(150)),
            ) {
                RightSidePanel(
                    mode = if (rightPanelMode != RightPanelMode.CLOSED) rightPanelMode else lastOpenPanelMode,
                    uiState = uiState,
                    playbackStateFlow = store.playbackStateFlow,
                    currentTrack = currentTrack,
                    onSelectMode = { rightPanelMode = it },
                    onClose = { rightPanelMode = RightPanelMode.CLOSED },
                    onJumpToUserQueue = store::jumpToUserQueueItem,
                    onRemoveFromUserQueue = store::removeFromUserQueue,
                    onMoveUserQueueItem = store::reorderUserQueue,
                    onClearUserQueue = store::clearUserQueue,
                    onJumpToContextUpcoming = store::jumpToContextUpcomingItem,
                    onSeekTo = store::seekTo,
                    onFetchLyrics = { force -> currentTrack?.let { store.fetchLyricsForTrack(it, force) } },
                    onSaveManualLyrics = { synced, plain ->
                        currentTrack?.let { store.saveManualLyrics(it, synced, plain) }
                    },
                    onOpenMetadataFixer = { currentTrack?.let { store.openMetadataFixer(it) } },
                    onOpenAddToPlaylist = { currentTrack?.let { addToPlaylistTrack = it } },
                    onToggleSmartAutoplay = store::toggleSmartAutoplay,
                    onPlayRecommended = store::playRecommendedTrack,
                    onQueueRecommended = store::addToQueue,
                    onAnalyzeLibraryAudio = { store.analyzeMissingAudioFeatures() },
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight(),
                )
            }
        }

        // 3. Bottom Player Bar (72.dp, #000000)
        DesktopBottomPlayerBar(
            currentTrack = currentTrack,
            uiState = uiState,
            playbackStateFlow = store.playbackStateFlow,
            rightPanelMode = rightPanelMode,
            onTogglePlayPause = store::togglePlayPause,
            onSkipPrevious = store::skipPrevious,
            onSkipNext = store::skipNext,
            onToggleShuffle = store::toggleShuffle,
            onCycleRepeat = store::cycleRepeatMode,
            onSeekTo = store::seekTo,
            onVolumeChange = store::setVolume,
            onOpenSpeedDialog = { showSpeedDialog = true },
            onAddToPlaylist = { currentTrack?.let { addToPlaylistTrack = it } },
            onToggleRightPanel = { mode ->
                rightPanelMode = if (rightPanelMode == mode) RightPanelMode.CLOSED else mode
            },
        )
    }

    // ---- Modal Dialogs ----

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            title = "Create playlist",
            confirmLabel = "Create",
            onPickCoverImage = { DesktopFileDialogs.pickImageFile() },
            onConfirmWithCover = { name, description, coverBytes, _ ->
                store.createPlaylist(name, description, coverBytes = coverBytes) { created ->
                    scope.launch { openPlaylist(created.id) }
                }
                showCreatePlaylistDialog = false
            },
            onDismiss = { showCreatePlaylistDialog = false },
        )
    }

    editingPlaylist?.let { target ->
        CreatePlaylistDialog(
            initialName = target.name,
            initialDescription = target.description,
            initialCoverPath = target.coverPath,
            title = "Edit playlist details",
            confirmLabel = "Save",
            onPickCoverImage = { DesktopFileDialogs.pickImageFile() },
            onConfirmWithCover = { name, description, coverBytes, clearCover ->
                store.updatePlaylistDetails(
                    playlistId = target.id,
                    name = name,
                    description = description,
                    coverBytes = coverBytes,
                    clearCover = clearCover,
                )
                editingPlaylist = null
            },
            onDismiss = { editingPlaylist = null },
        )
    }

    confirmDeletePlaylist?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeletePlaylist = null },
            containerColor = RgPlayerColors.BackgroundElevated,
            titleContentColor = RgPlayerColors.EssentialBase,
            textContentColor = RgPlayerColors.EssentialSecondary,
            title = {
                Text(
                    text = "Delete from Your Library?",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Text(
                    text = "This will delete \"${target.name}\". Your local audio files will not be affected.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        store.deletePlaylist(target.id)
                        confirmDeletePlaylist = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RgPlayerColors.Negative,
                        contentColor = RgPlayerColors.EssentialBase,
                    ),
                    shape = CircleShape,
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePlaylist = null }) {
                    Text("Cancel", color = RgPlayerColors.EssentialSecondary)
                }
            },
        )
    }

    addToPlaylistTrack?.let { targetTrack ->
        AddToPlaylistDialog(
            track = targetTrack,
            playlists = uiState.playlists,
            containingPlaylistIds = containingPlaylistIds,
            onTogglePlaylist = { playlistId, currentlyIn ->
                if (currentlyIn) {
                    store.removeTrackFromPlaylist(playlistId, targetTrack.id)
                    containingPlaylistIds = containingPlaylistIds - playlistId
                } else {
                    store.addTrackToPlaylist(playlistId, targetTrack.id)
                    containingPlaylistIds = containingPlaylistIds + playlistId
                }
            },
            onCreateNewPlaylist = { name ->
                store.createPlaylist(name) { created ->
                    store.addTrackToPlaylist(created.id, targetTrack.id)
                    scope.launch { containingPlaylistIds = containingPlaylistIds + created.id }
                }
            },
            onDismiss = { addToPlaylistTrack = null },
        )
    }

    sortDialogTarget?.let { target ->
        val (currentOrder, currentDirection) = when (target) {
            SortDialogTarget.LOCAL_FILES -> uiState.allTracksSortOrder to uiState.allTracksSortDirection
            SortDialogTarget.PLAYLIST -> {
                val p = uiState.selectedPlaylist
                (p?.sortOrder ?: PlaylistSortOrder.CUSTOM) to (p?.sortDirection ?: SortDirection.ASC)
            }
        }
        SortOrderDialog(
            currentOrder = currentOrder,
            currentDirection = currentDirection,
            onSelect = { order, direction ->
                when (target) {
                    SortDialogTarget.LOCAL_FILES -> store.setAllTracksSort(order, direction)
                    SortDialogTarget.PLAYLIST -> {
                        uiState.selectedPlaylist?.let { p ->
                            store.setPlaylistSort(p.id, order, direction)
                        }
                    }
                }
                sortDialogTarget = null
            },
            onDismiss = { sortDialogTarget = null },
        )
    }

    uiState.metadataTargetTrack?.let { targetTrack ->
        MetadataFixerDialog(
            track = targetTrack,
            proposals = uiState.metadataProposals,
            isLookingUp = uiState.isLookingUpMetadata,
            isApplying = uiState.isApplyingMetadata,
            errorMessage = uiState.metadataError,
            onLookup = { title, artist, album ->
                store.lookupMetadataProposals(title = title, artist = artist, album = album)
            },
            onDownloadArtwork = { url -> store.downloadProposalArtwork(url) },
            onApply = { patch -> store.applyApprovedMetadata(targetTrack, patch) },
            onDismiss = { store.closeMetadataFixer() },
        )
    }

    if (uiState.batchMetadataState.isOpen) {
        val folderPrefixes = remember(uiState.libraryRoots, uiState.allTracks) {
            store.getAvailableFolderPrefixes()
        }
        BatchMetadataFixerDialog(
            batchState = uiState.batchMetadataState,
            allTracks = uiState.allTracks,
            playlists = uiState.playlists,
            folderPrefixes = folderPrefixes,
            onStartScan = { tracks, scopeLabel ->
                store.startBatchMetadataScan(tracks, scopeLabel)
            },
            onSetItemAction = { trackId, action ->
                store.setBatchItemAction(trackId, action)
            },
            onApplyAll = { writeToAudioFiles, renameAudioFiles ->
                store.applyBatchMetadataChanges(writeToAudioFiles, renameAudioFiles)
            },
            onInspectSingleTrack = { track ->
                store.closeBatchMetadataFixer()
                store.openMetadataFixer(track)
            },
            onDismiss = { store.closeBatchMetadataFixer() },
            playlistTracksProvider = { pid ->
                store.repository
                    .getPlaylistTrackEntries(pid, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
                    .map { it.track }
            },
        )
    }

    if (showSyncDialog) {
        SyncAndBackupDialog(
            syncStatus = uiState.syncStatus,
            libraryRoots = uiState.libraryRoots,
            scanProgress = uiState.scanProgress,
            googleClientId = googleClientId,
            onAddFolder = pickAndAddFolder,
            onAddMediaStore = null,
            onRemoveFolder = { uri -> store.removeLibraryRoot(uri) },
            onRescan = { store.rescanLibrary() },
            onExportLocalBackup = {
                scope.launch {
                    val file = DesktopFileDialogs.pickBackupExportFile()
                    if (file != null) store.exportLocalBackup(file)
                }
            },
            onImportLocalBackup = {
                scope.launch {
                    val file = DesktopFileDialogs.pickBackupImportFile()
                    if (file != null) store.importLocalBackup(file)
                }
            },
            onSaveGoogleClientId = { clientId ->
                googleClientId = clientId.trim()
                store.configureGoogleDriveClient(clientId.trim())
            },
            onConnectGoogleDrive = {
                scope.launch {
                    var verifier: String? = null
                    val authResult = DesktopOAuthHelper.authorize(
                        buildAuthUrl = { redirectUri ->
                            val prepared = store.prepareGoogleDriveAuth(redirectUri)
                                ?: throw IllegalStateException(
                                    "Save your Google Drive OAuth Client ID before connecting.",
                                )
                            verifier = prepared.second
                            prepared.first
                        },
                    )
                    authResult.onSuccess { loopback ->
                        val pkceVerifier = verifier
                        if (pkceVerifier != null) {
                            store.completeGoogleDriveOAuth(
                                authCode = loopback.code,
                                redirectUri = loopback.redirectUri,
                                codeVerifier = pkceVerifier,
                            )
                        }
                    }.onFailure { err ->
                        store.showSnackbar(err.message ?: "Google Drive sign-in cancelled")
                    }
                }
            },
            onSyncGoogleDriveNow = { store.syncWithGoogleDrive() },
            onDisconnectGoogleDrive = { store.disconnectGoogleDrive() },
            onDismiss = { showSyncDialog = false },
            accentTheme = uiState.accentTheme,
            onSelectAccentTheme = store::setAccentTheme,
            watermarkedTrackCount = uiState.watermarkedTrackCount,
            onCleanWebsiteWatermarks = { store.cleanWebsiteArtifactsAcrossLibrary(writeToAudioFiles = true) },
            updateCheckState = uiState.updateCheckState,
            onCheckUpdates = {
                val os = System.getProperty("os.name").orEmpty().lowercase()
                val arch = System.getProperty("os.arch").orEmpty().lowercase()
                val platform = when {
                    os.contains("win") -> UpdatePlatform.WINDOWS
                    os.contains("mac") -> if ("aarch64" in arch || "arm64" in arch) {
                        UpdatePlatform.MACOS_ARM64
                    } else {
                        UpdatePlatform.MACOS_X64
                    }
                    else -> UpdatePlatform.LINUX
                }
                store.checkForUpdates(platform)
            },
            hasBuiltInGoogleClientId = store.hasBuiltInGoogleClientId,
            syncFolderName = uiState.syncFolderName,
            syncFolderLastSyncedAt = uiState.syncFolderLastSyncedAt,
            isFolderSyncing = uiState.isFolderSyncing,
            onChooseSyncFolder = {
                scope.launch {
                    val selectedPath = DesktopFileDialogs.pickMusicFolder()
                    if (!selectedPath.isNullOrBlank()) {
                        val displayName = File(selectedPath).name.ifBlank { selectedPath }
                        store.configureSyncFolder(selectedPath, displayName)
                    }
                }
            },
            onSyncFolderNow = { store.syncWithFolder() },
            onDisconnectSyncFolder = { store.clearSyncFolder() },
            userProfile = uiState.userProfile,
            onEditProfile = {
                showSyncDialog = false
                showProfileDialog = true
            },
            playbackSpeed = uiState.playbackSpeed,
            onSelectPlaybackSpeed = store::setPlaybackSpeed,
            resumeBehavior = uiState.resumeBehavior,
            onSelectResumeBehavior = store::setContextResumeBehavior,
            syncProfileEnabled = uiState.syncProfileEnabled,
            onToggleSyncProfile = store::setSyncProfileEnabled,
            syncResumePointsEnabled = uiState.syncResumePointsEnabled,
            onToggleSyncResumePoints = store::setSyncResumePointsEnabled,
        )
    }

    if (showProfileDialog) {
        UserProfileEditorDialog(
            profile = uiState.userProfile,
            connectedEmail = uiState.syncStatus.accountEmail,
            onPickAvatarImage = { DesktopFileDialogs.pickImageFile() },
            onSave = { name, bio, avatarBytes, clearAvatar ->
                store.updateUserProfile(
                    displayName = name,
                    bio = bio,
                    avatarBytes = avatarBytes,
                    clearAvatar = clearAvatar,
                )
            },
            onDismiss = { showProfileDialog = false },
        )
    }

    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            currentSpeed = uiState.playbackSpeed,
            onSelectSpeed = store::setPlaybackSpeed,
            onDismiss = { showSpeedDialog = false },
        )
    }

    uiState.pendingResumePrompt?.let { prompt ->
        ContextResumePromptDialog(
            prompt = prompt,
            onContinue = { store.confirmPendingResume() },
            onStartFresh = { store.dismissPendingResume(clearSaved = true) },
            onDismiss = { store.dismissPendingResume(clearSaved = false) },
        )
    }
}

// =================================================================================================
// 1. TOP GLOBAL NAV BAR (64.dp, #000000)
// =================================================================================================

@Composable
private fun DesktopTopBar(
    searchQuery: String,
    isHomeSelected: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    scanProgress: ScanProgress,
    syncStatus: SyncStatus,
    onBackClick: () -> Unit,
    onForwardClick: () -> Unit,
    onHomeClick: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSearchFocusChanged: (Boolean) -> Unit,
    onAddFolderClick: () -> Unit,
    onBatchFixTagsClick: () -> Unit,
    onSyncBackupClick: () -> Unit,
    onRescanClick: () -> Unit,
    logoBitmap: ImageBitmap? = null,
    windowScope: WindowScope? = null,
    isMaximized: Boolean = false,
    onMinimizeWindow: (() -> Unit)? = null,
    onToggleMaximizeWindow: (() -> Unit)? = null,
    onCloseWindow: (() -> Unit)? = null,
) {
    var isSearchFocused by remember { mutableStateOf(false) }
    val homeHoverSource = remember { MutableInteractionSource() }
    val isHomeHovered by homeHoverSource.collectIsHoveredAsState()
    val searchHoverSource = remember { MutableInteractionSource() }
    val isSearchHovered by searchHoverSource.collectIsHoveredAsState()
    val browseHoverSource = remember { MutableInteractionSource() }
    val isBrowseHovered by browseHoverSource.collectIsHoveredAsState()

    DisposableEffect(Unit) {
        onDispose {
            if (isSearchFocused) {
                onSearchFocusChanged(false)
            }
        }
    }

    val barContent: @Composable () -> Unit = {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RgPlayerDimens.DesktopGlobalNavHeight)
            .background(RgPlayerColors.AppFrameBase)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left: Crisp RG Player Logo (32.dp) + subtle Back/Forward chevrons (32.dp)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (logoBitmap == null) RgPlayerColors.BrightAccent else Color.Transparent)
                    .clickable(onClick = onHomeClick),
                contentAlignment = Alignment.Center,
            ) {
                if (logoBitmap != null) {
                    Image(
                        bitmap = logoBitmap,
                        contentDescription = "RG Player",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "RG Player",
                        tint = RgPlayerColors.OnBrightAccent,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Spacer(Modifier.width(4.dp))

            TopBarNavChevron(
                icon = Icons.Rounded.ChevronLeft,
                contentDescription = "Back",
                enabled = canGoBack,
                onClick = onBackClick,
            )

            TopBarNavChevron(
                icon = Icons.Rounded.ChevronRight,
                contentDescription = "Forward",
                enabled = canGoForward,
                onClick = onForwardClick,
            )
        }

        // Center: 48.dp Circular Home Button + 8.dp gap + 48.dp-tall, 474.dp-max-width Global Search Pill
        Box(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier
                    .widthIn(max = 530.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 48.dp Circular Home Button (#1F1F1F, hover #2A2A2A)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isHomeHovered) {
                                RgPlayerColors.BackgroundElevatedHighlight
                            } else {
                                RgPlayerColors.BackgroundElevated
                            },
                        )
                        .hoverable(homeHoverSource)
                        .clickable(onClick = onHomeClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isHomeSelected) Icons.Rounded.Home else Icons.Outlined.Home,
                        contentDescription = "Home",
                        tint = if (isHomeSelected || isHomeHovered) {
                            RgPlayerColors.EssentialBase
                        } else {
                            RgPlayerColors.EssentialSecondary
                        },
                        modifier = Modifier.size(24.dp),
                    )
                }

                // 48.dp-tall, 474.dp-max-width Rounded-Pill Global Search Bar
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 474.dp)
                        .height(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSearchHovered || isSearchFocused) {
                                RgPlayerColors.BackgroundElevatedHighlight
                            } else {
                                RgPlayerColors.BackgroundElevated
                            },
                        )
                        .then(
                            when {
                                isSearchFocused -> Modifier.border(1.dp, RgPlayerColors.EssentialBase, CircleShape)
                                isSearchHovered -> Modifier.border(1.dp, Color(0x26FFFFFF), CircleShape)
                                else -> Modifier
                            },
                        )
                        .hoverable(searchHoverSource)
                        .padding(start = 14.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = if (isSearchFocused || isSearchHovered) {
                            RgPlayerColors.EssentialBase
                        } else {
                            RgPlayerColors.EssentialSecondary
                        },
                        modifier = Modifier.size(22.dp),
                    )

                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "What do you want to play?",
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 14.sp,
                            ),
                            cursorBrush = SolidColor(RgPlayerColors.BrightAccent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    if (isSearchFocused != focusState.isFocused) {
                                        isSearchFocused = focusState.isFocused
                                        onSearchFocusChanged(focusState.isFocused)
                                    }
                                },
                        )
                    }

                    if (searchQuery.isNotEmpty()) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = RgPlayerColors.EssentialSecondary,
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .clickable { onSearchQueryChange("") },
                        )
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(RgPlayerColors.EssentialSubdued.copy(alpha = 0.45f)),
                    )

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .hoverable(browseHoverSource)
                            .clickable(onClick = onAddFolderClick),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = "Add Music Folder",
                            tint = if (isBrowseHovered) {
                                RgPlayerColors.EssentialBase
                            } else {
                                RgPlayerColors.EssentialSecondary
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // Right: Minimal, uncluttered circular icon buttons (Batch Fix Tags, Rescan, Settings/Sync)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TopBarCircularIconButton(
                icon = Icons.Rounded.AutoFixHigh,
                contentDescription = "Batch Fix Tags & Artwork",
                onClick = onBatchFixTagsClick,
            )

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !scanProgress.isScanning, onClick = onRescanClick),
                contentAlignment = Alignment.Center,
            ) {
                if (scanProgress.isScanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = RgPlayerColors.BrightAccent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Rescan library",
                        tint = RgPlayerColors.EssentialSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            // Circular 32.dp Settings/Sync avatar-gear circle (#1F1F1F)
            val settingsHoverSource = remember { MutableInteractionSource() }
            val isSettingsHovered by settingsHoverSource.collectIsHoveredAsState()
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(
                        if (isSettingsHovered) {
                            RgPlayerColors.BackgroundElevatedHighlight
                        } else {
                            RgPlayerColors.BackgroundElevated
                        },
                    )
                    .hoverable(settingsHoverSource)
                    .clickable(onClick = onSyncBackupClick),
                contentAlignment = Alignment.Center,
            ) {
                if (syncStatus.isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = RgPlayerColors.BrightAccent,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings, Sync & Backup",
                        tint = if (isSettingsHovered) {
                            RgPlayerColors.EssentialBase
                        } else {
                            RgPlayerColors.EssentialSecondary
                        },
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (!syncStatus.accountEmail.isNullOrBlank() && !syncStatus.isSyncing) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 5.dp, end = 5.dp)
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(RgPlayerColors.BrightAccent),
                    )
                }
            }

            if (onMinimizeWindow != null && onToggleMaximizeWindow != null && onCloseWindow != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(RgPlayerColors.Divider),
                )
                Spacer(Modifier.width(4.dp))
                WindowControlButton(
                    symbol = "—",
                    contentDescription = "Minimize",
                    isClose = false,
                    onClick = onMinimizeWindow,
                )
                WindowControlButton(
                    symbol = if (isMaximized) "❐" else "☐",
                    contentDescription = if (isMaximized) "Restore" else "Maximize",
                    isClose = false,
                    onClick = onToggleMaximizeWindow,
                )
                WindowControlButton(
                    symbol = "✕",
                    contentDescription = "Close",
                    isClose = true,
                    onClick = onCloseWindow,
                )
            }
        }
    }
    }

    if (windowScope != null) {
        with(windowScope) {
            WindowDraggableArea {
                barContent()
            }
        }
    } else {
        barContent()
    }
}

@Composable
private fun WindowControlButton(
    symbol: String,
    contentDescription: String,
    isClose: Boolean,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val bg by animateColorAsState(
        targetValue = when {
            isClose && isHovered -> Color(0xFFE81123)
            isHovered -> RgPlayerColors.BackgroundElevatedHighlight
            else -> Color.Transparent
        },
        animationSpec = tween(120),
        label = "winCtrlBg",
    )
    val fg by animateColorAsState(
        targetValue = if (isHovered) Color.White else RgPlayerColors.EssentialSecondary,
        animationSpec = tween(120),
        label = "winCtrlFg",
    )
    Box(
        modifier = Modifier
            .size(width = 36.dp, height = 32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = symbol,
            color = fg,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun TopBarNavChevron(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val isPressed by hoverSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (enabled && isHovered) RgPlayerColors.BackgroundElevated else Color.Transparent,
        animationSpec = tween(120),
        label = "navChevronBg",
    )
    val tint by animateColorAsState(
        targetValue = when {
            !enabled -> RgPlayerColors.EssentialSubdued.copy(alpha = 0.45f)
            isHovered -> RgPlayerColors.EssentialBase
            else -> RgPlayerColors.EssentialSecondary
        },
        animationSpec = tween(120),
        label = "navChevronTint",
    )
    val scale by animateFloatAsState(
        targetValue = when {
            !enabled -> 1f
            isPressed -> 0.92f
            isHovered -> 1.05f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "navChevronScale",
    )
    Box(
        modifier = Modifier
            .size(32.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .hoverable(hoverSource, enabled = enabled)
            .clickable(interactionSource = hoverSource, indication = null, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun TopBarCircularIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val isPressed by hoverSource.collectIsPressedAsState()
    val bg by animateColorAsState(
        targetValue = if (isHovered) RgPlayerColors.BackgroundElevated else Color.Transparent,
        animationSpec = tween(120),
        label = "topBtnBg",
    )
    val tint by animateColorAsState(
        targetValue = if (isHovered) RgPlayerColors.EssentialBase else RgPlayerColors.EssentialSecondary,
        animationSpec = tween(120),
        label = "topBtnTint",
    )
    val scale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.92f
            isHovered -> 1.06f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "topBtnScale",
    )
    Box(
        modifier = Modifier
            .size(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(bg)
            .hoverable(hoverSource)
            .clickable(interactionSource = hoverSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

// =================================================================================================
// 2. LEFT LIBRARY SIDEBAR (290.dp, #121212, 8.dp radius)
// =================================================================================================

@Composable
private fun LibrarySidebar(
    playlists: List<Playlist>,
    playlistCovers: Map<String, List<String?>>,
    localTrackCount: Int,
    folderCount: Int,
    librarySortOrder: LibrarySortOrder,
    destination: DesktopDestination,
    selectedPlaylistId: String?,
    playingContext: com.rgplayer.shared.model.PlaybackContext?,
    isPlaying: Boolean,
    onSelectLocalFiles: () -> Unit,
    onSelectFolders: () -> Unit,
    onSelectPlaylist: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onCycleSortOrder: () -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onTogglePinPlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (Playlist) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(RgPlayerColors.BackgroundBase),
    ) {
        // Header: "Your Library" + "+" + Sort cycle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.LibraryMusic,
                contentDescription = null,
                tint = RgPlayerColors.EssentialSecondary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Your Library",
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = onCreatePlaylist,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Create playlist",
                    tint = RgPlayerColors.EssentialSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Sort indicator row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onCycleSortOrder)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Text(
                    text = librarySortOrder.label,
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                    contentDescription = "Cycle library sort order",
                    tint = RgPlayerColors.EssentialSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Pinned "Local Files" item with animated accent indicator & tactile hover
            item(key = "local_files_pinned") {
                val isSelected = destination == DesktopDestination.LOCAL_FILES
                val isActivePlayback = playingContext?.type == PlaybackContextType.ALL_TRACKS
                val hoverSource = remember { MutableInteractionSource() }
                val isHovered by hoverSource.collectIsHoveredAsState()
                val isPressed by hoverSource.collectIsPressedAsState()
                val rowBg by animateColorAsState(
                    targetValue = when {
                        isSelected -> RgPlayerColors.BackgroundElevatedHighlight
                        isHovered -> RgPlayerColors.BackgroundElevated
                        else -> Color.Transparent
                    },
                    animationSpec = tween(180),
                    label = "localFilesRowBg",
                )
                val indicatorHeight by animateDpAsState(
                    targetValue = if (isSelected) 26.dp else 0.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "localFilesIndicatorH",
                )
                val rowScale by animateFloatAsState(
                    targetValue = if (isPressed) 0.985f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "localFilesScale",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { scaleX = rowScale; scaleY = rowScale }
                        .clip(RoundedCornerShape(6.dp))
                        .background(rowBg)
                        .hoverable(hoverSource)
                        .clickable(interactionSource = hoverSource, indication = null, onClick = onSelectLocalFiles)
                        .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(indicatorHeight)
                            .clip(CircleShape)
                            .background(RgPlayerColors.BrightAccent),
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(RgPlayerColors.LocalFilesAccent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = "Local Files",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Files",
                            color = if (isActivePlayback) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Library • $localTrackCount ${if (localTrackCount == 1) "song" else "songs"}",
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (isActivePlayback && isPlaying) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Playing",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // Sleek "Folders" Browser item with animated accent indicator & tactile hover
            item(key = "folders_browser_pinned") {
                val isSelected = destination == DesktopDestination.FOLDERS
                val isActivePlayback = playingContext?.type == PlaybackContextType.FOLDER
                val hoverSource = remember { MutableInteractionSource() }
                val isHovered by hoverSource.collectIsHoveredAsState()
                val isPressed by hoverSource.collectIsPressedAsState()
                val rowBg by animateColorAsState(
                    targetValue = when {
                        isSelected -> RgPlayerColors.BackgroundElevatedHighlight
                        isHovered -> RgPlayerColors.BackgroundElevated
                        else -> Color.Transparent
                    },
                    animationSpec = tween(180),
                    label = "foldersRowBg",
                )
                val indicatorHeight by animateDpAsState(
                    targetValue = if (isSelected) 26.dp else 0.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "foldersIndicatorH",
                )
                val rowScale by animateFloatAsState(
                    targetValue = if (isPressed) 0.985f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "foldersScale",
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { scaleX = rowScale; scaleY = rowScale }
                        .clip(RoundedCornerShape(6.dp))
                        .background(rowBg)
                        .hoverable(hoverSource)
                        .clickable(interactionSource = hoverSource, indication = null, onClick = onSelectFolders)
                        .padding(start = 4.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(indicatorHeight)
                            .clip(CircleShape)
                            .background(RgPlayerColors.BrightAccent),
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF1F4E5F), Color(0xFF132D38)),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = "Folders",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Folders",
                            color = if (isActivePlayback) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$folderCount ${if (folderCount == 1) "folder" else "folders"}",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (isActivePlayback && isPlaying) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Playing",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }

            // User Playlists
            items(playlists, key = { it.id }) { playlist ->
                SidebarPlaylistRow(
                    playlist = playlist,
                    coverPaths = playlistCovers[playlist.id].orEmpty(),
                    isSelected = destination == DesktopDestination.PLAYLIST && selectedPlaylistId == playlist.id,
                    isActivePlayback = playingContext?.type == PlaybackContextType.PLAYLIST && playingContext.id == playlist.id,
                    isPlaying = isPlaying,
                    onClick = { onSelectPlaylist(playlist.id) },
                    onPlay = { onPlayPlaylist(playlist) },
                    onRename = { onRenamePlaylist(playlist) },
                    onTogglePin = { onTogglePinPlaylist(playlist) },
                    onDelete = { onDeletePlaylist(playlist) },
                )
            }

            if (playlists.isEmpty()) {
                item(key = "empty_playlists_card") {
                    Surface(
                        color = RgPlayerColors.BackgroundElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, start = 4.dp, end = 4.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Create your first playlist",
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "Organize local songs with zero file duplication.",
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 12.sp,
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = onCreatePlaylist,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RgPlayerColors.EssentialBase,
                                    contentColor = RgPlayerColors.AppFrameBase,
                                ),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "Create playlist",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarPlaylistRow(
    playlist: Playlist,
    coverPaths: List<String?>,
    isSelected: Boolean,
    isActivePlayback: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val isPressed by hoverSource.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = when {
            isSelected -> RgPlayerColors.BackgroundElevatedHighlight
            isHovered -> RgPlayerColors.BackgroundElevated
            else -> Color.Transparent
        },
        animationSpec = tween(180),
        label = "playlistRowBg",
    )
    val indicatorHeight by animateDpAsState(
        targetValue = if (isSelected) 26.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "playlistIndicatorH",
    )
    val rowScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "playlistRowScale",
    )

    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { scaleX = rowScale; scaleY = rowScale }
                .clip(RoundedCornerShape(6.dp))
                .background(rowBg)
                .hoverable(hoverSource)
                .pointerInput(playlist.id) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                                menuExpanded = true
                            }
                        }
                    }
                }
                .clickable(interactionSource = hoverSource, indication = null, onClick = onClick)
                .padding(start = 4.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(indicatorHeight)
                    .clip(CircleShape)
                    .background(RgPlayerColors.BrightAccent),
            )
            PlaylistCollageArtwork(
                coverPaths = coverPaths,
                fallbackTitle = playlist.name,
                size = 48.dp,
                cornerRadius = 4.dp,
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    color = if (isActivePlayback) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (playlist.isPinned) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = "Playlist • ${playlist.trackCount} ${if (playlist.trackCount == 1) "song" else "songs"}",
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (isActivePlayback && isPlaying) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "Playing",
                    tint = RgPlayerColors.BrightAccent,
                    modifier = Modifier.size(16.dp),
                )
            }

            IconButton(
                onClick = { menuExpanded = true },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Playlist options",
                    tint = RgPlayerColors.EssentialSubdued,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
            containerColor = RgPlayerColors.BackgroundElevated,
        ) {
            DropdownMenuItem(
                text = { Text("Play", color = RgPlayerColors.EssentialBase) },
                leadingIcon = {
                    Icon(Icons.Rounded.PlayArrow, null, tint = RgPlayerColors.EssentialBase)
                },
                onClick = {
                    menuExpanded = false
                    onPlay()
                },
            )
            DropdownMenuItem(
                text = { Text("Edit details", color = RgPlayerColors.EssentialBase) },
                leadingIcon = {
                    Icon(Icons.Rounded.Edit, null, tint = RgPlayerColors.EssentialBase)
                },
                onClick = {
                    menuExpanded = false
                    onRename()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        if (playlist.isPinned) "Unpin playlist" else "Pin playlist",
                        color = RgPlayerColors.EssentialBase,
                    )
                },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.PushPin,
                        null,
                        tint = if (playlist.isPinned) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                    )
                },
                onClick = {
                    menuExpanded = false
                    onTogglePin()
                },
            )
            HorizontalDivider(color = RgPlayerColors.Divider)
            DropdownMenuItem(
                text = { Text("Delete", color = RgPlayerColors.Negative) },
                leadingIcon = {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = RgPlayerColors.Negative)
                },
                onClick = {
                    menuExpanded = false
                    onDelete()
                },
            )
        }
    }
}

// =================================================================================================
// 3A. CENTER VIEW: HOME
// =================================================================================================

@Composable
private fun HomeContent(
    uiState: RgPlayerUiState,
    playlistCovers: Map<String, List<String?>>,
    currentTrack: Track?,
    onOpenLocalFiles: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onPlayLocalFiles: () -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddFolder: () -> Unit,
    onImportBackup: () -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
) {
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val recentlyAdded = remember(uiState.allTracks) {
        uiState.allTracks.sortedByDescending { it.addedAt }.take(12)
    }

    val quickPickPlaylists = remember(uiState.playlists) {
        uiState.playlists.take(5)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        // Hero Greeting Header with subtle ambient gradient
        item(key = "home_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                RgPlayerColors.HeaderTint,
                                RgPlayerColors.BackgroundBase,
                            ),
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 20.dp),
            ) {
                Text(
                    text = greeting,
                    color = RgPlayerColors.EssentialBase,
                    style = MaterialTheme.typography.displaySmall,
                )

                Spacer(Modifier.height(16.dp))

                // Quick-Pick 2x3 Grid (Local Files + up to 5 playlists)
                val quickItems = buildList<QuickPickEntry> {
                    add(QuickPickEntry.LocalFiles(uiState.allTracks.size))
                    quickPickPlaylists.forEach { add(QuickPickEntry.UserPlaylist(it)) }
                }

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    quickItems.chunked(3).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowItems.forEach { entry ->
                                when (entry) {
                                    is QuickPickEntry.LocalFiles -> QuickPickTile(
                                        title = "Local Files",
                                        artwork = {
                                            Box(
                                                modifier = Modifier
                                                    .size(56.dp)
                                                    .background(RgPlayerColors.LocalFilesAccent),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Folder,
                                                    contentDescription = null,
                                                    tint = RgPlayerColors.BrightAccent,
                                                    modifier = Modifier.size(26.dp),
                                                )
                                            }
                                        },
                                        onClick = onOpenLocalFiles,
                                        onPlayClick = onPlayLocalFiles,
                                        modifier = Modifier.weight(1f),
                                    )

                                    is QuickPickEntry.UserPlaylist -> QuickPickTile(
                                        title = entry.playlist.name,
                                        artwork = {
                                            PlaylistCollageArtwork(
                                                coverPaths = playlistCovers[entry.playlist.id].orEmpty(),
                                                fallbackTitle = entry.playlist.name,
                                                size = 56.dp,
                                                cornerRadius = 0.dp,
                                            )
                                        },
                                        onClick = { onOpenPlaylist(entry.playlist.id) },
                                        onPlayClick = { onPlayPlaylist(entry.playlist) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                            repeat(3 - rowItems.size) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // Onboarding Card when library is empty
        if (uiState.allTracks.isEmpty()) {
            item(key = "onboarding_card") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RgPlayerColors.BackgroundElevated,
                    border = BorderStroke(1.dp, RgPlayerColors.Divider),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(RgPlayerColors.LocalFilesAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Bring your local music to RG Player",
                                color = RgPlayerColors.EssentialBase,
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = "Scan folders of MP3, FLAC, WAV, and OGG tracks. Build playlists without duplicating files, fetch offline synced lyrics, fix tags, and sync across desktop and Android.",
                                color = RgPlayerColors.EssentialSecondary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(
                                    onClick = onAddFolder,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RgPlayerColors.BrightAccent,
                                        contentColor = RgPlayerColors.OnBrightAccent,
                                    ),
                                ) {
                                    Icon(Icons.Rounded.CreateNewFolder, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Add Music Folder", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = onImportBackup,
                                    shape = CircleShape,
                                    border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = RgPlayerColors.EssentialBase,
                                    ),
                                ) {
                                    Text("Import Backup", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Recently Added Cards Shelf
        if (recentlyAdded.isNotEmpty()) {
            item(key = "recently_added_title") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Recently Added",
                        color = RgPlayerColors.EssentialBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "Show all",
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onOpenLocalFiles)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }

            item(key = "recently_added_shelf") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(recentlyAdded, key = { it.id }) { track ->
                        RecentlyAddedTrackCard(
                            track = track,
                            isCurrent = currentTrack?.id == track.id,
                            onClick = { onPlayTrack(track) },
                        )
                    }
                }
            }
        }

        // Quick Play List of Recent Tracks
        if (recentlyAdded.isNotEmpty()) {
            item(key = "jump_back_in_header") {
                Text(
                    text = "Jump back in",
                    color = RgPlayerColors.EssentialBase,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 8.dp),
                )
            }

            itemsIndexed(recentlyAdded.take(6), key = { _, t -> "home_row_${t.id}" }) { index, track ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SwipeableTrackRow(
                        track = track,
                        isPlaying = uiState.playbackState.isPlaying,
                        isCurrentTrack = currentTrack?.id == track.id,
                        indexNumber = index + 1,
                        showAlbum = true,
                        onClick = { onPlayTrack(track) },
                        onSwipeAddToQueue = { onAddToQueue(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onEditMetadata = { onEditMetadata(track) },
                    )
                }
            }
        }
    }
}

private sealed interface QuickPickEntry {
    data class LocalFiles(val count: Int) : QuickPickEntry
    data class UserPlaylist(val playlist: Playlist) : QuickPickEntry
}

@Composable
private fun QuickPickTile(
    title: String,
    artwork: @Composable () -> Unit,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val playAlpha by animateFloatAsState(if (isHovered) 1f else 0f)

    Surface(
        shape = RoundedCornerShape(4.dp),
        color = if (isHovered) RgPlayerColors.BackgroundTintedHighlight else RgPlayerColors.BackgroundTintedBase,
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(4.dp))
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxSize(),
        ) {
            artwork()
            Text(
                text = title,
                color = RgPlayerColors.EssentialBase,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
            )
            if (playAlpha > 0.02f) {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(36.dp)
                        .graphicsLayer { alpha = playAlpha }
                        .clip(CircleShape)
                        .background(RgPlayerColors.BrightAccent)
                        .clickable(onClick = onPlayClick),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play $title",
                        tint = RgPlayerColors.OnBrightAccent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentlyAddedTrackCard(
    track: Track,
    isCurrent: Boolean,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val showPlayButton = isHovered || isCurrent
    val playAlpha by animateFloatAsState(if (showPlayButton) 1f else 0f)
    val playOffsetY by animateDpAsState(if (showPlayButton) 0.dp else 8.dp)

    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (isHovered) RgPlayerColors.BackgroundElevated else Color.Transparent,
        modifier = Modifier
            .width(172.dp)
            .clip(RoundedCornerShape(6.dp))
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Box {
                TrackArtwork(
                    artworkPath = track.artworkPath,
                    title = track.title,
                    size = 148.dp,
                    cornerRadius = 6.dp,
                )
                if (playAlpha > 0.02f) {
                    Surface(
                        shape = CircleShape,
                        color = RgPlayerColors.BrightAccent,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(44.dp)
                            .graphicsLayer {
                                alpha = playAlpha
                                translationY = playOffsetY.toPx()
                            },
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play ${track.title}",
                                tint = RgPlayerColors.OnBrightAccent,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = track.title,
                color = if (isCurrent) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = track.artist.ifBlank { "Unknown Artist" },
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// =================================================================================================
// 3B. CENTER VIEW: SEARCH RESULTS
// =================================================================================================

@Composable
private fun SearchResultsContent(
    query: String,
    allTracks: List<Track>,
    playlists: List<Playlist>,
    playlistCovers: Map<String, List<String?>>,
    currentTrack: Track?,
    isPlaying: Boolean,
    onOpenPlaylist: (String) -> Unit,
    onPlayPlaylist: (Playlist) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
) {
    val trimmed = query.trim()
    val matchingPlaylists = remember(trimmed, playlists) {
        if (trimmed.isEmpty()) emptyList() else TrackSearchEngine.searchPlaylists(playlists, trimmed)
    }
    val matchingTracks = remember(trimmed, allTracks) {
        if (trimmed.isEmpty()) emptyList() else TrackSearchEngine.searchTracks(allTracks, trimmed)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 20.dp),
    ) {
        item(key = "search_header") {
            Text(
                text = "Search results for \"$trimmed\"",
                color = RgPlayerColors.EssentialBase,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            )
        }

        if (matchingPlaylists.isEmpty() && matchingTracks.isEmpty()) {
            item(key = "search_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 80.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = RgPlayerColors.EssentialSubdued,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = "No results found for \"$trimmed\"",
                        color = RgPlayerColors.EssentialBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "Try searching by song title, artist, album, file name, or playlist name.",
                        color = RgPlayerColors.EssentialSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        if (matchingPlaylists.isNotEmpty()) {
            item(key = "search_playlists_heading") {
                Text(
                    text = "Playlists",
                    color = RgPlayerColors.EssentialBase,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 10.dp),
                )
            }
            item(key = "search_playlists_row") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(matchingPlaylists, key = { it.id }) { playlist ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RgPlayerColors.BackgroundElevated,
                            modifier = Modifier
                                .width(164.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onOpenPlaylist(playlist.id) },
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Box {
                                    PlaylistCollageArtwork(
                                        coverPaths = playlistCovers[playlist.id].orEmpty(),
                                        fallbackTitle = playlist.name,
                                        size = 140.dp,
                                        cornerRadius = 6.dp,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(6.dp)
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(RgPlayerColors.BrightAccent)
                                            .clickable { onPlayPlaylist(playlist) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play ${playlist.name}",
                                            tint = RgPlayerColors.OnBrightAccent,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = playlist.name,
                                    color = RgPlayerColors.EssentialBase,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${playlist.trackCount} songs",
                                    color = RgPlayerColors.EssentialSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (matchingTracks.isNotEmpty()) {
            item(key = "search_songs_heading") {
                Text(
                    text = "Songs (${matchingTracks.size})",
                    color = RgPlayerColors.EssentialBase,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                )
            }
            itemsIndexed(matchingTracks, key = { _, track -> "search_track_${track.id}" }) { index, track ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SwipeableTrackRow(
                        track = track,
                        isPlaying = isPlaying,
                        isCurrentTrack = currentTrack?.id == track.id,
                        indexNumber = index + 1,
                        showAlbum = true,
                        onClick = { onPlayTrack(track) },
                        onSwipeAddToQueue = { onAddToQueue(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onEditMetadata = { onEditMetadata(track) },
                    )
                }
            }
        }
    }
}

// =================================================================================================
// 3C. CENTER VIEW: LOCAL FILES
// =================================================================================================

@Composable
private fun LocalFilesContent(
    tracks: List<Track>,
    folderCount: Int,
    sortOrder: PlaylistSortOrder,
    sortDirection: SortDirection,
    currentTrack: Track?,
    isPlaying: Boolean,
    isPlayingLocalContext: Boolean,
    shuffleEnabled: Boolean,
    onPlayPauseLocal: () -> Unit,
    onShuffleLocal: () -> Unit,
    onOpenSortDialog: () -> Unit,
    onAddFolder: () -> Unit,
    onRescan: () -> Unit,
    onBatchFixTags: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
    onFilterFocusChanged: (Boolean) -> Unit,
) {
    var filterText by remember { mutableStateOf("") }
    val filteredTracks = remember(tracks, filterText) {
        val q = filterText.trim()
        if (q.isEmpty()) tracks else TrackSearchEngine.searchTracks(tracks, q)
    }
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs.coerceAtLeast(0L) } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        // Gradient Hero Header (#1E3264 -> #121212)
        item(key = "local_hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                RgPlayerColors.LocalFilesAccent,
                                RgPlayerColors.BackgroundBase,
                            ),
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 24.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(192.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(RgPlayerColors.LocalFilesAccent)
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = "Local Files",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(84.dp),
                        )
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Local Library",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Local Files",
                            color = RgPlayerColors.EssentialBase,
                            style = MaterialTheme.typography.displaySmall,
                        )
                        Text(
                            text = "${tracks.size} ${if (tracks.size == 1) "song" else "songs"} • ${formatDuration(totalDurationMs)} • $folderCount ${if (folderCount == 1) "folder" else "folders"}",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 14.sp,
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Action Bar: Play, Shuffle, Add Folder, Filter, Sort
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlayerPlayButton(
                        isPlaying = isPlayingLocalContext && isPlaying,
                        onClick = onPlayPauseLocal,
                        size = 52.dp,
                    )
                    IconButton(onClick = onShuffleLocal) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle Local Files",
                            tint = if (shuffleEnabled) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = onAddFolder,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.CreateNewFolder,
                            null,
                            tint = RgPlayerColors.EssentialBase,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Add Folder", color = RgPlayerColors.EssentialBase, fontSize = 12.sp)
                    }
                    IconButton(onClick = onRescan) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Rescan folders",
                            tint = RgPlayerColors.EssentialSecondary,
                        )
                    }
                    IconButton(onClick = onBatchFixTags) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "Batch Fix Tags",
                            tint = RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    InlineFilterField(
                        value = filterText,
                        placeholder = "Filter in Local Files",
                        onValueChange = { filterText = it },
                        onFocusChanged = onFilterFocusChanged,
                    )

                    SortTriggerButton(
                        sortOrder = sortOrder,
                        sortDirection = sortDirection,
                        onClick = onOpenSortDialog,
                    )
                }
            }
        }

        // Column header row
        item(key = "local_table_header") {
            TrackTableHeader(showReorderColumn = false)
        }

        if (filteredTracks.isEmpty()) {
            item(key = "local_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = RgPlayerColors.EssentialSubdued,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = if (tracks.isEmpty()) "No local audio files yet" else "No tracks match \"$filterText\"",
                        color = RgPlayerColors.EssentialBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (tracks.isEmpty()) {
                        Button(
                            onClick = onAddFolder,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.BrightAccent,
                                contentColor = RgPlayerColors.OnBrightAccent,
                            ),
                        ) {
                            Text("Add Music Folder", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            itemsIndexed(filteredTracks, key = { _, t -> "local_${t.id}" }) { index, track ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SwipeableTrackRow(
                        track = track,
                        isPlaying = isPlaying,
                        isCurrentTrack = currentTrack?.id == track.id,
                        indexNumber = index + 1,
                        showAlbum = true,
                        onClick = { onPlayTrack(track) },
                        onSwipeAddToQueue = { onAddToQueue(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onEditMetadata = { onEditMetadata(track) },
                    )
                }
            }
        }
    }
}

// =================================================================================================
// 3C-2. CENTER VIEW: MUSIC FOLDERS OVERVIEW & FOLDER DETAIL
// =================================================================================================

@Composable
private fun FoldersOverviewContent(
    folders: List<FolderGroup>,
    totalSongCount: Int,
    playingContext: com.rgplayer.shared.model.PlaybackContext?,
    isPlaying: Boolean,
    onOpenFolder: (FolderGroup) -> Unit,
    onPlayFolder: (FolderGroup) -> Unit,
    onAddFolder: () -> Unit,
    onFilterFocusChanged: (Boolean) -> Unit,
) {
    var filterText by remember { mutableStateOf("") }
    val filteredFolders = remember(folders, filterText) {
        val q = filterText.trim()
        if (q.isEmpty()) folders
        else folders.filter {
            it.displayName.contains(q, ignoreCase = true) ||
                it.path.contains(q, ignoreCase = true)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = (maxWidth.value / 215f).toInt().coerceIn(2, 5)
        val rows = remember(filteredFolders, columns) { filteredFolders.chunked(columns) }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            // Gradient Header ("Music Folders", "N folders · M songs")
            item(key = "folders_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF1A3A4A),
                                    RgPlayerColors.BackgroundBase,
                                ),
                            ),
                        )
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(156.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(Color(0xFF1F4E5F), Color(0xFF132D38)),
                                    ),
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = "Music Folders",
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(72.dp),
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "Folder Browser",
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Music Folders",
                                color = RgPlayerColors.EssentialBase,
                                style = MaterialTheme.typography.displaySmall,
                            )
                            Text(
                                text = "${folders.size} ${if (folders.size == 1) "folder" else "folders"} · $totalSongCount ${if (totalSongCount == 1) "song" else "songs"}",
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 14.sp,
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = onAddFolder,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                Icons.Rounded.CreateNewFolder,
                                null,
                                tint = RgPlayerColors.EssentialBase,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add Folder", color = RgPlayerColors.EssentialBase, fontSize = 12.sp)
                        }

                        Spacer(Modifier.weight(1f))

                        InlineFilterField(
                            value = filterText,
                            placeholder = "Filter folders",
                            onValueChange = { filterText = it },
                            onFocusChanged = onFilterFocusChanged,
                        )
                    }
                }
            }

            if (filteredFolders.isEmpty()) {
                item(key = "folders_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = RgPlayerColors.EssentialSubdued,
                            modifier = Modifier.size(48.dp),
                        )
                        Text(
                            text = if (folders.isEmpty()) "No music folders scanned yet" else "No folders match \"$filterText\"",
                            color = RgPlayerColors.EssentialBase,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        if (folders.isEmpty()) {
                            Button(
                                onClick = onAddFolder,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RgPlayerColors.BrightAccent,
                                    contentColor = RgPlayerColors.OnBrightAccent,
                                ),
                            ) {
                                Text("Add Music Folder", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(rows, key = { rowIdx, _ -> "folder_row_$rowIdx" }) { _, rowItems ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        rowItems.forEach { folder ->
                            val isActiveFolder =
                                playingContext?.type == PlaybackContextType.FOLDER &&
                                    playingContext.id == folder.path
                            DesktopFolderCard(
                                folder = folder,
                                isActivePlayback = isActiveFolder,
                                isPlaying = isActiveFolder && isPlaying,
                                onClick = { onOpenFolder(folder) },
                                onPlayClick = { onPlayFolder(folder) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopFolderCard(
    folder: FolderGroup,
    isActivePlayback: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val showPlayButton = isHovered || isActivePlayback
    val playAlpha by animateFloatAsState(if (showPlayButton) 1f else 0f)
    val playOffsetY by animateDpAsState(if (showPlayButton) 0.dp else 8.dp)

    val coverPaths = remember(folder.tracks) {
        folder.tracks
            .mapNotNull { it.artworkPath?.takeIf { p -> p.isNotBlank() } }
            .distinct()
            .take(4)
    }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (isHovered) RgPlayerColors.BackgroundElevatedHighlight else RgPlayerColors.BackgroundElevated,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val artSize = maxWidth.coerceAtLeast(96.dp)
                Box(modifier = Modifier.size(artSize)) {
                    if (coverPaths.isNotEmpty()) {
                        PlaylistCollageArtwork(
                            coverPaths = coverPaths,
                            fallbackTitle = folder.displayName,
                            size = artSize,
                            cornerRadius = 6.dp,
                        )
                        Surface(
                            color = Color(0xB3000000),
                            shape = RoundedCornerShape(4.dp),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(14.dp),
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(artSize)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            deriveDesktopFolderAccent(folder.path),
                                            RgPlayerColors.BackgroundTintedBase,
                                        ),
                                    ),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = folder.displayName,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size((artSize * 0.36f).coerceIn(36.dp, 64.dp)),
                            )
                        }
                    }

                    if (playAlpha > 0.02f) {
                        Surface(
                            shape = CircleShape,
                            color = RgPlayerColors.BrightAccent,
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .size(44.dp)
                                .graphicsLayer {
                                    alpha = playAlpha
                                    translationY = playOffsetY.toPx()
                                },
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(onClick = onPlayClick),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play ${folder.displayName}",
                                    tint = RgPlayerColors.OnBrightAccent,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = folder.displayName,
                color = if (isActivePlayback) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(2.dp))

            Text(
                text = folder.path,
                color = RgPlayerColors.EssentialSubdued,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = "${folder.tracks.size} ${if (folder.tracks.size == 1) "song" else "songs"} · ${formatDuration(folder.totalDurationMs)}",
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FolderDetailContent(
    folder: FolderGroup,
    currentTrack: Track?,
    isPlaying: Boolean,
    isPlayingThisFolder: Boolean,
    shuffleEnabled: Boolean,
    onBackToFolders: () -> Unit,
    onPlayPauseFolder: () -> Unit,
    onShuffleFolder: () -> Unit,
    onFixTagsInFolder: () -> Unit,
    onCreatePlaylistFromFolder: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
    onFilterFocusChanged: (Boolean) -> Unit,
) {
    var filterText by remember(folder.path) { mutableStateOf("") }
    val filteredTracks = remember(folder.tracks, filterText) {
        val q = filterText.trim()
        if (q.isEmpty()) folder.tracks
        else folder.tracks.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true) ||
                it.fileName.contains(q, ignoreCase = true)
        }
    }
    val coverPaths = remember(folder.tracks) {
        folder.tracks
            .mapNotNull { it.artworkPath?.takeIf { p -> p.isNotBlank() } }
            .distinct()
            .take(4)
    }
    val headerTint = remember(folder.path) { deriveDesktopFolderAccent(folder.path) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        // Folder Hero Header with "← All Folders" Breadcrumb
        item(key = "folder_hero_${folder.path}") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                headerTint,
                                RgPlayerColors.BackgroundBase,
                            ),
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 20.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0x40000000),
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onBackToFolders),
                ) {
                    Text(
                        text = "← All Folders",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }

                Spacer(Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    if (coverPaths.isNotEmpty()) {
                        PlaylistCollageArtwork(
                            coverPaths = coverPaths,
                            fallbackTitle = folder.displayName,
                            size = 192.dp,
                            cornerRadius = 8.dp,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(192.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(headerTint, RgPlayerColors.BackgroundElevated),
                                    ),
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = folder.displayName,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(84.dp),
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "Folder",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = folder.displayName,
                            color = RgPlayerColors.EssentialBase,
                            style = MaterialTheme.typography.displaySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = folder.path,
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${folder.tracks.size} ${if (folder.tracks.size == 1) "song" else "songs"} · ${formatDuration(folder.totalDurationMs)}",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Action Bar: Play, Shuffle, Fix Tags in Folder, In-folder Search
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PlayerPlayButton(
                        isPlaying = isPlayingThisFolder && isPlaying,
                        onClick = onPlayPauseFolder,
                        size = 52.dp,
                    )
                    IconButton(onClick = onShuffleFolder) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle folder",
                            tint = if (shuffleEnabled) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    OutlinedButton(
                        onClick = onCreatePlaylistFromFolder,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, RgPlayerColors.BrightAccent.copy(alpha = 0.7f)),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Create Playlist",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    OutlinedButton(
                        onClick = onFixTagsInFolder,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Fix Tags in Folder",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    InlineFilterField(
                        value = filterText,
                        placeholder = "Find in folder",
                        onValueChange = { filterText = it },
                        onFocusChanged = onFilterFocusChanged,
                    )
                }
            }
        }

        item(key = "folder_table_header") {
            TrackTableHeader(showReorderColumn = false)
        }

        if (filteredTracks.isEmpty()) {
            item(key = "folder_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = RgPlayerColors.EssentialSubdued,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = if (folder.tracks.isEmpty()) "This folder has no songs" else "No songs match \"$filterText\"",
                        color = RgPlayerColors.EssentialBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
        } else {
            itemsIndexed(filteredTracks, key = { _, t -> "folder_${folder.path}_${t.id}" }) { index, track ->
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    SwipeableTrackRow(
                        track = track,
                        isPlaying = isPlaying,
                        isCurrentTrack = currentTrack?.id == track.id,
                        indexNumber = index + 1,
                        showAlbum = true,
                        onClick = { onPlayTrack(track) },
                        onSwipeAddToQueue = { onAddToQueue(track) },
                        onAddToQueue = { onAddToQueue(track) },
                        onPlayNext = { onPlayNext(track) },
                        onAddToPlaylist = { onAddToPlaylist(track) },
                        onEditMetadata = { onEditMetadata(track) },
                    )
                }
            }
        }
    }
}

private fun deriveDesktopFolderAccent(seed: String): Color {
    val palette = listOf(
        Color(0xFF1F4E5F),
        Color(0xFF28466E),
        Color(0xFF1E4D3B),
        Color(0xFF4A355C),
        Color(0xFF5A2A3B),
        Color(0xFF5C3D2E),
    )
    val idx = (seed.hashCode().let { if (it == Int.MIN_VALUE) 0 else kotlin.math.abs(it) }) % palette.size
    return palette[idx]
}

// =================================================================================================
// 3D. CENTER VIEW: PLAYLIST DETAIL
// =================================================================================================

@Composable
private fun PlaylistDetailContent(
    playlist: Playlist,
    entries: List<PlaylistTrackEntry>,
    coverPaths: List<String?>,
    currentTrack: Track?,
    isPlaying: Boolean,
    isPlayingThisPlaylist: Boolean,
    shuffleEnabled: Boolean,
    onPlayPausePlaylist: () -> Unit,
    onShufflePlaylist: () -> Unit,
    onOpenSortDialog: () -> Unit,
    onRenamePlaylist: () -> Unit,
    onTogglePin: () -> Unit,
    onBatchFixTags: () -> Unit,
    onDeletePlaylist: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
    onRemoveFromPlaylist: (Track) -> Unit,
    onMoveTrack: (fromIndex: Int, toIndex: Int) -> Unit,
    onBrowseLocalFiles: () -> Unit,
    onFilterFocusChanged: (Boolean) -> Unit,
) {
    var filterText by remember(playlist.id) { mutableStateOf("") }
    val filteredEntries = remember(entries, filterText) {
        val q = filterText.trim()
        if (q.isEmpty()) entries
        else entries.filter {
            it.track.title.contains(q, ignoreCase = true) ||
                it.track.artist.contains(q, ignoreCase = true) ||
                it.track.album.contains(q, ignoreCase = true)
        }
    }
    val canCustomReorder = playlist.sortOrder == PlaylistSortOrder.CUSTOM && filterText.isBlank()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
    ) {
        // Desktop Playlist Hero Header
        item(key = "playlist_hero_${playlist.id}") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF2B2D38),
                                RgPlayerColors.BackgroundBase,
                            ),
                        ),
                    )
                    .padding(horizontal = 24.dp, vertical = 24.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    PlaylistCollageArtwork(
                        coverPaths = coverPaths,
                        fallbackTitle = playlist.name,
                        size = 192.dp,
                        cornerRadius = 8.dp,
                    )

                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Playlist",
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (playlist.isPinned) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = "Pinned",
                                    tint = RgPlayerColors.BrightAccent,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Text(
                            text = playlist.name,
                            color = RgPlayerColors.EssentialBase,
                            style = MaterialTheme.typography.displaySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (playlist.description.isNotBlank()) {
                            Text(
                                text = playlist.description,
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 14.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = "${playlist.trackCount} ${if (playlist.trackCount == 1) "song" else "songs"} • ${formatDuration(playlist.totalDurationMs)}",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Spacer(Modifier.height(22.dp))

                // Playlist Action Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PlayerPlayButton(
                        isPlaying = isPlayingThisPlaylist && isPlaying,
                        onClick = onPlayPausePlaylist,
                        size = 52.dp,
                    )
                    IconButton(onClick = onShufflePlaylist) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle playlist",
                            tint = if (shuffleEnabled) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    IconButton(onClick = onRenamePlaylist) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit playlist",
                            tint = RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onTogglePin) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = if (playlist.isPinned) "Unpin playlist" else "Pin playlist",
                            tint = if (playlist.isPinned) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onBatchFixTags) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "Batch Fix Tags",
                            tint = RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(onClick = onDeletePlaylist) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete playlist",
                            tint = RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Spacer(Modifier.weight(1f))

                    InlineFilterField(
                        value = filterText,
                        placeholder = "Find in playlist",
                        onValueChange = { filterText = it },
                        onFocusChanged = onFilterFocusChanged,
                    )

                    SortTriggerButton(
                        sortOrder = playlist.sortOrder,
                        sortDirection = playlist.sortDirection,
                        onClick = onOpenSortDialog,
                    )
                }
            }
        }

        item(key = "playlist_table_header") {
            TrackTableHeader(showReorderColumn = canCustomReorder)
        }

        if (filteredEntries.isEmpty()) {
            item(key = "playlist_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp, horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = null,
                        tint = RgPlayerColors.EssentialSubdued,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = if (entries.isEmpty()) "This playlist is empty" else "No matching tracks in this playlist",
                        color = RgPlayerColors.EssentialBase,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (entries.isEmpty()) {
                        Text(
                            text = "Add songs from Local Files using any track's menu — files are never duplicated.",
                            color = RgPlayerColors.EssentialSecondary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = onBrowseLocalFiles,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.EssentialBase,
                                contentColor = RgPlayerColors.AppFrameBase,
                            ),
                        ) {
                            Text("Browse Local Files", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                filteredEntries,
                key = { _, entry -> "pl_${playlist.id}_${entry.trackId}" },
            ) { index, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (canCustomReorder) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(28.dp),
                        ) {
                            IconButton(
                                onClick = { if (index > 0) onMoveTrack(index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier.size(22.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Move up",
                                    tint = if (index > 0) RgPlayerColors.EssentialSecondary else RgPlayerColors.Divider,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (index < filteredEntries.lastIndex) onMoveTrack(index, index + 1)
                                },
                                enabled = index < filteredEntries.lastIndex,
                                modifier = Modifier.size(22.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Move down",
                                    tint = if (index < filteredEntries.lastIndex) RgPlayerColors.EssentialSecondary else RgPlayerColors.Divider,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        SwipeableTrackRow(
                            track = entry.track,
                            isPlaying = isPlaying,
                            isCurrentTrack = currentTrack?.id == entry.track.id,
                            indexNumber = index + 1,
                            showAlbum = true,
                            onClick = { onPlayTrack(entry.track) },
                            onSwipeAddToQueue = { onAddToQueue(entry.track) },
                            onAddToQueue = { onAddToQueue(entry.track) },
                            onPlayNext = { onPlayNext(entry.track) },
                            onAddToPlaylist = { onAddToPlaylist(entry.track) },
                            onEditMetadata = { onEditMetadata(entry.track) },
                            onRemoveFromPlaylist = { onRemoveFromPlaylist(entry.track) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineFilterField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onFocusChanged: (Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            if (focused) {
                onFocusChanged(false)
            }
        }
    }

    Row(
        modifier = Modifier
            .width(200.dp)
            .height(34.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(RgPlayerColors.BackgroundElevated)
            .border(
                width = 1.dp,
                color = if (focused) RgPlayerColors.EssentialSecondary else RgPlayerColors.Divider,
                shape = RoundedCornerShape(4.dp),
            )
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = RgPlayerColors.EssentialSecondary,
            modifier = Modifier.size(15.dp),
        )
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = RgPlayerColors.EssentialSubdued,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = RgPlayerColors.EssentialBase, fontSize = 12.sp),
                cursorBrush = SolidColor(RgPlayerColors.BrightAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { state ->
                        if (focused != state.isFocused) {
                            focused = state.isFocused
                            onFocusChanged(state.isFocused)
                        }
                    },
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Clear filter",
                tint = RgPlayerColors.EssentialSecondary,
                modifier = Modifier
                    .size(14.dp)
                    .clickable { onValueChange("") },
            )
        }
    }
}

@Composable
private fun SortTriggerButton(
    sortOrder: PlaylistSortOrder,
    sortDirection: SortDirection,
    onClick: () -> Unit,
) {
    val arrow = if (sortDirection == SortDirection.ASC) "↑" else "↓"
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = Color.Transparent,
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "${sortOrder.label} $arrow",
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Sort,
                contentDescription = "Sort tracks",
                tint = RgPlayerColors.EssentialSecondary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun TrackTableHeader(showReorderColumn: Boolean) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (showReorderColumn) {
                Spacer(Modifier.width(28.dp))
            }
            Text(
                text = "#",
                color = RgPlayerColors.EssentialSubdued,
                fontSize = 12.sp,
                modifier = Modifier.width(32.dp),
            )
            Text(
                text = "Title",
                color = RgPlayerColors.EssentialSubdued,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = "Duration",
                tint = RgPlayerColors.EssentialSubdued,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(44.dp))
        }
        HorizontalDivider(color = RgPlayerColors.Divider)
    }
}

// =================================================================================================
// 4. RIGHT EXPANDABLE SIDE PANEL (340.dp, #121212, 8.dp radius)
// =================================================================================================

@Composable
private fun RightSidePanel(
    mode: RightPanelMode,
    uiState: RgPlayerUiState,
    playbackStateFlow: StateFlow<PlaybackState>,
    currentTrack: Track?,
    onSelectMode: (RightPanelMode) -> Unit,
    onClose: () -> Unit,
    onJumpToUserQueue: (Int) -> Unit,
    onRemoveFromUserQueue: (Int) -> Unit,
    onMoveUserQueueItem: (Int, Int) -> Unit,
    onClearUserQueue: () -> Unit,
    onJumpToContextUpcoming: (Int) -> Unit,
    onSeekTo: (Long) -> Unit,
    onFetchLyrics: (Boolean) -> Unit,
    onSaveManualLyrics: (String?, String?) -> Unit,
    onOpenMetadataFixer: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onToggleSmartAutoplay: () -> Unit,
    onPlayRecommended: (Track) -> Unit,
    onQueueRecommended: (Track) -> Unit,
    onAnalyzeLibraryAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(RgPlayerColors.BackgroundBase),
    ) {
        // Panel Header with Quick Mode Switcher + Close Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            RightPanelTabChip(
                label = "Now Playing",
                selected = mode == RightPanelMode.NOW_PLAYING,
                onClick = { onSelectMode(RightPanelMode.NOW_PLAYING) },
            )
            RightPanelTabChip(
                label = "Queue",
                selected = mode == RightPanelMode.QUEUE,
                onClick = { onSelectMode(RightPanelMode.QUEUE) },
            )
            RightPanelTabChip(
                label = "Lyrics",
                selected = mode == RightPanelMode.LYRICS,
                onClick = { onSelectMode(RightPanelMode.LYRICS) },
            )
            Spacer(Modifier.weight(1f))
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(28.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close side panel",
                    tint = RgPlayerColors.EssentialSecondary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        HorizontalDivider(color = RgPlayerColors.Divider)

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val enterSlide = if (forward) { width: Int -> width / 8 } else { width: Int -> -width / 8 }
                    val exitSlide = if (forward) { width: Int -> -width / 10 } else { width: Int -> width / 10 }
                    (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(240, easing = FastOutSlowInEasing), initialOffsetX = enterSlide)) togetherWith
                        (fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                            slideOutHorizontally(tween(180, easing = FastOutSlowInEasing), targetOffsetX = exitSlide))
                },
                label = "rightPanelContent",
            ) { targetMode ->
            when (targetMode) {
                RightPanelMode.QUEUE -> QueuePanelContent(
                    queueState = uiState.queueState,
                    playbackState = uiState.playbackState,
                    onJumpToUserQueue = onJumpToUserQueue,
                    onRemoveFromUserQueue = onRemoveFromUserQueue,
                    onMoveUserQueueItem = onMoveUserQueueItem,
                    onClearUserQueue = onClearUserQueue,
                    onJumpToContextUpcoming = onJumpToContextUpcoming,
                    recommendedTracks = uiState.recommendedNext,
                    smartAutoplayEnabled = uiState.smartAutoplayEnabled,
                    isAnalyzingAudio = uiState.isAnalyzingAudio,
                    onToggleSmartAutoplay = onToggleSmartAutoplay,
                    onPlayRecommended = onPlayRecommended,
                    onQueueRecommended = onQueueRecommended,
                    onAnalyzeLibraryAudio = onAnalyzeLibraryAudio,
                    modifier = Modifier.fillMaxSize(),
                )

                RightPanelMode.LYRICS -> {
                    val livePlayback by playbackStateFlow.collectAsState()
                    SyncedLyricsContent(
                        track = currentTrack,
                        lyrics = uiState.currentLyrics,
                        parsedLines = uiState.parsedLyrics,
                        positionMs = livePlayback.positionMs,
                        isLoading = uiState.isLoadingLyrics,
                        errorMessage = uiState.lyricsError,
                        onSeekTo = onSeekTo,
                        onFetchOnline = onFetchLyrics,
                        onSaveManualLyrics = onSaveManualLyrics,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                RightPanelMode.NOW_PLAYING -> NowPlayingSideContent(
                    track = currentTrack,
                    contextTitle = uiState.queueState.context?.title,
                    nextUpTrack = uiState.queueState.userQueue.firstOrNull()
                        ?: uiState.queueState.contextUpcoming.firstOrNull(),
                    onOpenMetadataFixer = onOpenMetadataFixer,
                    onOpenAddToPlaylist = onOpenAddToPlaylist,
                    onOpenQueue = { onSelectMode(RightPanelMode.QUEUE) },
                )

                RightPanelMode.CLOSED -> Unit
            }
            }
        }
    }
}

@Composable
private fun RightPanelTabChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val bg by animateColorAsState(
        targetValue = when {
            selected -> RgPlayerColors.BackgroundElevatedHighlight
            isHovered -> RgPlayerColors.BackgroundElevated
            else -> Color.Transparent
        },
        animationSpec = tween(120),
        label = "rightTabBg",
    )
    val fg by animateColorAsState(
        targetValue = if (selected || isHovered) RgPlayerColors.EssentialBase else RgPlayerColors.EssentialSecondary,
        animationSpec = tween(120),
        label = "rightTabFg",
    )
    Surface(
        shape = CircleShape,
        color = bg,
        modifier = Modifier
            .clip(CircleShape)
            .hoverable(hoverSource)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun NowPlayingSideContent(
    track: Track?,
    contextTitle: String?,
    nextUpTrack: Track?,
    onOpenMetadataFixer: () -> Unit,
    onOpenAddToPlaylist: () -> Unit,
    onOpenQueue: () -> Unit,
) {
    if (track == null) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Album,
                    contentDescription = null,
                    tint = RgPlayerColors.EssentialSubdued,
                    modifier = Modifier.size(48.dp),
                )
                Text(
                    text = "Nothing playing right now",
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 14.sp,
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!contextTitle.isNullOrBlank()) {
            Text(
                text = contextTitle,
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        TrackArtwork(
            artworkPath = track.artworkPath,
            title = track.title,
            size = 308.dp,
            cornerRadius = 8.dp,
        )

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = track.title,
                    color = RgPlayerColors.EssentialBase,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (track.metadataVerified) {
                    Icon(
                        imageVector = Icons.Rounded.Verified,
                        contentDescription = "Verified metadata",
                        tint = RgPlayerColors.BrightAccent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Text(
                text = track.artist.ifBlank { "Unknown Artist" },
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.album.isNotBlank()) {
                Text(
                    text = track.album,
                    color = RgPlayerColors.EssentialSubdued,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Primary Fix Metadata & Cover CTA + Add to Playlist
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = onOpenMetadataFixer,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RgPlayerColors.BrightAccent,
                    contentColor = RgPlayerColors.OnBrightAccent,
                ),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Fix Metadata & Cover",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }

            OutlinedButton(
                onClick = onOpenAddToPlaylist,
                shape = CircleShape,
                border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = "Add to playlist",
                    tint = RgPlayerColors.EssentialBase,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        // Track Metadata Details Card
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = RgPlayerColors.BackgroundElevated,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Track Details",
                    color = RgPlayerColors.EssentialBase,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
                MetadataDetailRow("Duration", formatDuration(track.durationMs))
                track.year?.let { MetadataDetailRow("Year", it.toString()) }
                if (track.genre.isNotBlank()) MetadataDetailRow("Genre", track.genre)
                track.trackNumber?.let { MetadataDetailRow("Track #", it.toString()) }
                MetadataDetailRow("File", track.fileName)
            }
        }

        // Next in Queue Preview Card
        if (nextUpTrack != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = RgPlayerColors.BackgroundElevated,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenQueue),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Next in queue",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Open queue",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TrackArtwork(
                            artworkPath = nextUpTrack.artworkPath,
                            title = nextUpTrack.title,
                            size = 42.dp,
                            cornerRadius = 4.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nextUpTrack.title,
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = nextUpTrack.artist.ifBlank { "Unknown Artist" },
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetadataDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = RgPlayerColors.EssentialSubdued,
            fontSize = 12.sp,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = RgPlayerColors.EssentialSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// =================================================================================================
// 5. BOTTOM NOW PLAYING BAR (72.dp, #000000)
// =================================================================================================

@Composable
private fun DesktopBottomPlayerBar(
    currentTrack: Track?,
    uiState: RgPlayerUiState,
    playbackStateFlow: StateFlow<PlaybackState>,
    rightPanelMode: RightPanelMode,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onOpenSpeedDialog: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleRightPanel: (RightPanelMode) -> Unit,
) {
    val playback by playbackStateFlow.collectAsState()
    val queue = uiState.queueState
    val effectiveDurationMs = (playback.durationMs.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L).coerceAtLeast(0L)

    var isDraggingSeek by remember(currentTrack?.id) { mutableStateOf(false) }
    var dragSeekMs by remember(currentTrack?.id) { mutableLongStateOf(0L) }
    var lastNonZeroVolume by remember { mutableFloatStateOf(1f) }

    val displayedPositionMs = if (isDraggingSeek) dragSeekMs else playback.positionMs.coerceIn(0L, effectiveDurationMs.coerceAtLeast(1L))
    val sliderFraction = if (effectiveDurationMs > 0L) {
        (displayedPositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    val playInteractionSource = remember { MutableInteractionSource() }
    val isPlayHovered by playInteractionSource.collectIsHoveredAsState()
    val isPlayPressed by playInteractionSource.collectIsPressedAsState()
    val playScale by animateFloatAsState(
        targetValue = when {
            currentTrack == null -> 1f
            isPlayPressed -> 0.94f
            isPlayHovered -> 1.06f
            else -> 1f
        },
        label = "desktopPlayScale",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(RgPlayerDimens.DesktopPlayerBarHeight)
            .background(RgPlayerColors.AppFrameBase)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Left (30%): 56.dp rounded (4.dp) cover + Title (14.sp) + Artist (11.sp) + subtle Add icon
        AnimatedContent(
            targetState = currentTrack,
            contentKey = { it?.id },
            transitionSpec = {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 4 } +
                    scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 0.96f)) togetherWith
                    (fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 5 })
            },
            label = "bottomBarTrack",
            modifier = Modifier
                .weight(0.30f)
                .padding(horizontal = 8.dp),
        ) { animatedTrack ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (animatedTrack != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onToggleRightPanel(RightPanelMode.NOW_PLAYING) },
                    ) {
                        TrackArtwork(
                            artworkPath = animatedTrack.artworkPath,
                            title = animatedTrack.title,
                            size = 56.dp,
                            cornerRadius = 4.dp,
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = animatedTrack.title,
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = animatedTrack.artist.ifBlank { "Unknown Artist" },
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        playback.errorMessage?.let { err ->
                            Text(
                                text = err,
                                color = RgPlayerColors.Negative,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    PlayerBarIconButton(
                        icon = Icons.Rounded.AddCircleOutline,
                        contentDescription = "Add to playlist",
                        active = false,
                        iconSize = 18.dp,
                        onClick = onAddToPlaylist,
                    )
                }
            }
        }

        // Center (40%, max 620.dp): Authentic Desktop Transport Controls + Slim 4dp Seek Bar
        Box(
            modifier = Modifier
                .weight(0.40f)
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 620.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // Top transport row (34.dp): Shuffle / Previous / 32dp White Play-Pause / Next / Repeat
                Row(
                    modifier = Modifier.height(34.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    PlayerBarIconButton(
                        icon = PlayerIcons.Shuffle,
                        contentDescription = "Shuffle",
                        active = queue.shuffleEnabled,
                        showActiveDot = true,
                        iconSize = 16.dp,
                        onClick = onToggleShuffle,
                    )

                    PlayerBarIconButton(
                        icon = PlayerIcons.Previous,
                        contentDescription = "Previous",
                        active = false,
                        enabled = currentTrack != null,
                        iconSize = 16.dp,
                        onClick = onSkipPrevious,
                    )

                    // Crisp 32.dp White Circle Play/Pause button (exact Desktop proportions)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            }
                            .clip(CircleShape)
                            .background(
                                if (currentTrack != null) RgPlayerColors.EssentialBase else Color(0xFF535353),
                            )
                            .hoverable(playInteractionSource, enabled = currentTrack != null)
                            .clickable(
                                interactionSource = playInteractionSource,
                                indication = null,
                                enabled = currentTrack != null,
                                onClick = onTogglePlayPause,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playback.isBuffering) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = RgPlayerColors.AppFrameBase,
                            )
                        } else {
                            Icon(
                                imageVector = if (playback.isPlaying) PlayerIcons.Pause else PlayerIcons.Play,
                                contentDescription = if (playback.isPlaying) "Pause" else "Play",
                                tint = RgPlayerColors.AppFrameBase,
                                modifier = Modifier
                                    .size(15.dp)
                                    .graphicsLayer {
                                        translationX = if (playback.isPlaying) 0f else 1.2f
                                    },
                            )
                        }
                    }

                    PlayerBarIconButton(
                        icon = PlayerIcons.Next,
                        contentDescription = "Next",
                        active = false,
                        enabled = currentTrack != null,
                        iconSize = 16.dp,
                        onClick = onSkipNext,
                    )

                    PlayerBarIconButton(
                        icon = if (queue.repeatMode == RepeatMode.ONE) PlayerIcons.RepeatOne else PlayerIcons.Repeat,
                        contentDescription = "Repeat",
                        active = queue.repeatMode != RepeatMode.OFF,
                        showActiveDot = true,
                        iconSize = 16.dp,
                        onClick = onCycleRepeat,
                    )
                }

                // Bottom progress row (16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = formatDuration(displayedPositionMs),
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(38.dp),
                    )

                    PlayerSlimSlider(
                        value = sliderFraction,
                        onValueChange = { fraction ->
                            if (effectiveDurationMs > 0L) {
                                isDraggingSeek = true
                                dragSeekMs = (fraction * effectiveDurationMs).toLong().coerceIn(0L, effectiveDurationMs)
                            }
                        },
                        onValueChangeFinished = {
                            if (isDraggingSeek) {
                                onSeekTo(dragSeekMs)
                                isDraggingSeek = false
                            }
                        },
                        enabled = currentTrack != null && effectiveDurationMs > 0L,
                        alwaysShowThumb = false,
                        modifier = Modifier.weight(1f),
                    )

                    Text(
                        text = formatDuration(effectiveDurationMs),
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.width(38.dp),
                    )
                }
            }
        }

        // Right (30%): Authentic Desktop right controls (Speed pill, Now Playing View, Lyrics Mic, Queue, Volume + 93dp bar)
        Row(
            modifier = Modifier
                .weight(0.30f)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val isCustomSpeed = kotlin.math.abs(uiState.playbackSpeed - 1.0f) >= 0.02f
            Surface(
                shape = CircleShape,
                color = if (isCustomSpeed) RgPlayerColors.BrightAccent.copy(alpha = 0.2f) else RgPlayerColors.BackgroundElevated,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSpeedDialog),
            ) {
                Text(
                    text = formatPlaybackSpeed(uiState.playbackSpeed),
                    color = if (isCustomSpeed) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            Spacer(Modifier.width(6.dp))

            PlayerBarIconButton(
                icon = PlayerIcons.NowPlayingView,
                contentDescription = "Now Playing view",
                active = rightPanelMode == RightPanelMode.NOW_PLAYING,
                showActiveDot = true,
                iconSize = 16.dp,
                onClick = { onToggleRightPanel(RightPanelMode.NOW_PLAYING) },
            )

            Spacer(Modifier.width(4.dp))

            PlayerBarIconButton(
                icon = PlayerIcons.LyricsMic,
                contentDescription = "Lyrics",
                active = rightPanelMode == RightPanelMode.LYRICS,
                showActiveDot = true,
                iconSize = 16.dp,
                onClick = { onToggleRightPanel(RightPanelMode.LYRICS) },
            )

            Spacer(Modifier.width(4.dp))

            PlayerBarIconButton(
                icon = PlayerIcons.Queue,
                contentDescription = "Queue",
                active = rightPanelMode == RightPanelMode.QUEUE,
                showActiveDot = true,
                iconSize = 16.dp,
                onClick = { onToggleRightPanel(RightPanelMode.QUEUE) },
            )

            Spacer(Modifier.width(6.dp))

            val volIcon = when {
                playback.volume <= 0.001f -> PlayerIcons.VolumeMute
                playback.volume < 0.55f -> PlayerIcons.VolumeMedium
                else -> PlayerIcons.VolumeHigh
            }
            PlayerBarIconButton(
                icon = volIcon,
                contentDescription = "Mute or unmute",
                active = false,
                iconSize = 16.dp,
                onClick = {
                    if (playback.volume > 0.001f) {
                        lastNonZeroVolume = playback.volume
                        onVolumeChange(0f)
                    } else {
                        onVolumeChange(lastNonZeroVolume.coerceAtLeast(0.25f))
                    }
                },
            )

            Spacer(Modifier.width(4.dp))

            PlayerSlimSlider(
                value = playback.volume.coerceIn(0f, 1f),
                onValueChange = { v ->
                    if (v > 0.01f) lastNonZeroVolume = v
                    onVolumeChange(v)
                },
                alwaysShowThumb = false,
                modifier = Modifier.width(93.dp),
            )
        }
    }
}

@Composable
private fun PlayerBarIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean,
    enabled: Boolean = true,
    showActiveDot: Boolean = false,
    iconSize: androidx.compose.ui.unit.Dp = 16.dp,
    onClick: () -> Unit,
) {
    val hoverSource = remember { MutableInteractionSource() }
    val isHovered by hoverSource.collectIsHoveredAsState()
    val isPressed by hoverSource.collectIsPressedAsState()
    val tint by animateColorAsState(
        targetValue = when {
            !enabled -> RgPlayerColors.EssentialSubdued.copy(alpha = 0.5f)
            active -> RgPlayerColors.BrightAccent
            isHovered -> RgPlayerColors.EssentialBase
            else -> RgPlayerColors.EssentialSecondary
        },
        animationSpec = tween(110),
        label = "barIconTint",
    )
    val scale by animateFloatAsState(
        targetValue = when {
            !enabled -> 1f
            isPressed -> 0.90f
            isHovered -> 1.07f
            else -> 1f
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "barIconScale",
    )
    val dotScale by animateFloatAsState(
        targetValue = if (showActiveDot && active) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "barDotScale",
    )
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .hoverable(hoverSource, enabled = enabled)
            .clickable(
                interactionSource = hoverSource,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
        if (showActiveDot && dotScale > 0.01f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 1.dp)
                    .size(4.dp)
                    .graphicsLayer {
                        scaleX = dotScale
                        scaleY = dotScale
                    }
                    .clip(CircleShape)
                    .background(RgPlayerColors.BrightAccent),
            )
        }
    }
}
