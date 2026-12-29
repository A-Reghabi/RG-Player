package com.rgplayer.android.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rgplayer.android.R
import com.rgplayer.shared.model.AccentTheme
import com.rgplayer.shared.model.ContextResumeBehavior
import com.rgplayer.shared.model.FolderGroup
import com.rgplayer.shared.model.LibrarySortOrder
import com.rgplayer.shared.model.PlaybackContextType
import com.rgplayer.shared.model.PlaybackState
import com.rgplayer.shared.model.Playlist
import com.rgplayer.shared.model.PlaylistSortOrder
import com.rgplayer.shared.model.RepeatMode
import com.rgplayer.shared.model.RgPlayerAppInfo
import com.rgplayer.shared.model.SortDirection
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.model.UserProfile
import com.rgplayer.shared.search.TrackSearchEngine
import kotlinx.coroutines.flow.StateFlow
import com.rgplayer.shared.state.RgPlayerStore
import com.rgplayer.shared.state.RgPlayerUiState
import com.rgplayer.shared.ui.components.AddToPlaylistDialog
import com.rgplayer.shared.ui.components.BatchMetadataFixerDialog
import com.rgplayer.shared.ui.components.ContextResumePromptDialog
import com.rgplayer.shared.ui.components.ContextResumeSettingsCard
import com.rgplayer.shared.ui.components.CreatePlaylistDialog
import com.rgplayer.shared.ui.components.MetadataFixerDialog
import com.rgplayer.shared.ui.components.PlaybackSpeedDialog
import com.rgplayer.shared.ui.components.PlaybackSpeedSelectorRow
import com.rgplayer.shared.ui.components.PlaylistCollageArtwork
import com.rgplayer.shared.ui.components.QueuePanelContent
import com.rgplayer.shared.ui.components.SortOrderDialog
import com.rgplayer.shared.ui.components.PlayerPlayButton
import com.rgplayer.shared.ui.components.PlayerSlimSlider
import com.rgplayer.shared.ui.components.SwipeableTrackRow
import com.rgplayer.shared.ui.components.SyncAndBackupDialog
import com.rgplayer.shared.ui.components.SyncedLyricsContent
import com.rgplayer.shared.ui.components.TrackArtwork
import com.rgplayer.shared.ui.components.UserProfileAvatar
import com.rgplayer.shared.ui.components.UserProfileEditorDialog
import com.rgplayer.shared.ui.components.formatPlaybackSpeed
import com.rgplayer.shared.ui.theme.RgPlayerColors
import com.rgplayer.shared.ui.theme.RgPlayerDimens
import com.rgplayer.shared.update.UpdateCheckStatus
import com.rgplayer.shared.update.UpdatePlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import kotlin.math.abs

private enum class MobileTab(val label: String) {
    HOME("Home"),
    SEARCH("Search"),
    LIBRARY("Your Library"),
}

private enum class HomeFilterChip(val label: String) {
    ALL("All"),
    MUSIC("Music"),
    PLAYLISTS("Playlists"),
    FOLDERS("Folders"),
}

private enum class LibraryFilter {
    ALL,
    PLAYLISTS,
    FOLDERS,
    LOCAL_FILES,
    UNVERIFIED,
}

private sealed interface DetailRoute {
    data object LocalFiles : DetailRoute
    data class PlaylistDetail(val playlistId: String) : DetailRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AndroidMobileShell(
    store: RgPlayerStore,
    hasAudioPermission: Boolean = true,
    hasNotificationPermission: Boolean = true,
    hasBluetoothPermission: Boolean = true,
    permissionAlreadyAttempted: Boolean = false,
    onRequestAllEssentialPermissions: () -> Unit = {},
    onRequestAudioPermission: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onRequestBluetoothPermission: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onOpenAppSystemSettings: () -> Unit = {},
    onPickPlaylistCoverImage: suspend () -> ByteArray? = { null },
    onPickMusicFolder: () -> Unit,
    onPickSyncFolder: () -> Unit = {},
    onAddMediaStore: () -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
    onConnectGoogleDrive: () -> Unit,
) {
    val uiState by store.uiState.collectAsState()
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var activeTab by remember { mutableStateOf(MobileTab.HOME) }
    var detailRoute by remember { mutableStateOf<DetailRoute?>(null) }
    var selectedFolderPath by remember { mutableStateOf<String?>(null) }
    var libraryFilter by remember { mutableStateOf(LibraryFilter.ALL) }

    val folderGroups = remember(uiState.allTracks) { store.getFolderGroups() }

    var showNowPlaying by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showProfileEditor by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showCreateSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var editingPlaylist by remember { mutableStateOf<Playlist?>(null) }
    var forceShowPermissionOnboarding by remember { mutableStateOf(false) }

    val needsCorePermissions = !hasAudioPermission || !hasNotificationPermission
    val showPermissionOnboarding = forceShowPermissionOnboarding || (needsCorePermissions && !uiState.onboardingDismissed)

    var addToPlaylistTrack by remember { mutableStateOf<Track?>(null) }
    var containingPlaylistIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var currentTrackInAnyPlaylist by remember { mutableStateOf(false) }

    var googleClientId by remember { mutableStateOf<String?>(null) }
    var playlistCovers by remember { mutableStateOf<Map<String, List<String?>>>(emptyMap()) }

    // Display store snackbars (e.g. "Added to Queue") above mini-player & nav bar.
    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
            store.clearSnackbar()
        }
    }

    // Load 2x2 collage cover paths for ALL playlists in a single batched SQL query (canonical CUSTOM order).
    LaunchedEffect(uiState.playlists, uiState.allTracks) {
        playlistCovers = withContext(Dispatchers.IO) {
            val batched = store.repository.getPlaylistCoverPathsBatch(maxPerPlaylist = 4)
            uiState.playlists.associate { playlist ->
                val paths = if (!playlist.coverPath.isNullOrBlank()) {
                    listOf(playlist.coverPath)
                } else {
                    batched[playlist.id].orEmpty()
                }
                playlist.id to paths
            }
        }
    }

    // Keep Google Drive Client ID up to date when Sync dialog opens.
    LaunchedEffect(showSyncDialog, uiState.syncStatus) {
        if (showSyncDialog) {
            googleClientId = withContext(Dispatchers.IO) { store.getGoogleDriveClientId() }
        }
    }

    // Track whether the current playing track belongs to at least one playlist for the Now Playing "+" indicator.
    LaunchedEffect(uiState.queueState.currentTrack?.id, uiState.playlists) {
        val trackId = uiState.queueState.currentTrack?.id
        currentTrackInAnyPlaylist = if (trackId == null) {
            false
        } else {
            withContext(Dispatchers.IO) { store.getPlaylistsContainingTrack(trackId).isNotEmpty() }
        }
    }

    // Synchronize selectedPlaylistId with DetailRoute and trigger per-playlist resume check.
    LaunchedEffect(detailRoute) {
        when (val route = detailRoute) {
            is DetailRoute.PlaylistDetail -> {
                store.selectPlaylist(route.playlistId)
                store.onEnterPlaylistContext(route.playlistId)
            }
            else -> store.selectPlaylist(null)
        }
    }

    // Trigger per-folder resume check when entering a folder.
    LaunchedEffect(selectedFolderPath) {
        val path = selectedFolderPath
        if (!path.isNullOrBlank()) {
            store.onEnterFolderContext(path)
        }
    }

    // Clear selectedFolderPath if the folder disappears after a rescan.
    LaunchedEffect(selectedFolderPath, folderGroups) {
        if (selectedFolderPath != null && folderGroups.none { it.path == selectedFolderPath }) {
            selectedFolderPath = null
        }
    }

    val openAddToPlaylist: (Track) -> Unit = { track ->
        addToPlaylistTrack = track
        coroutineScope.launch {
            containingPlaylistIds = withContext(Dispatchers.IO) {
                store.getPlaylistsContainingTrack(track.id)
            }
        }
    }

    // Handle system back button cleanly across layers.
    val hasFullScreenDrawerPage =
        showSettingsSheet || showProfileEditor || showSyncDialog || uiState.batchMetadataState.isOpen || uiState.metadataTargetTrack != null
    BackHandler(enabled = drawerState.isOpen || hasFullScreenDrawerPage || showQueueSheet || showNowPlaying || selectedFolderPath != null || detailRoute != null || activeTab != MobileTab.HOME) {
        when {
            drawerState.isOpen -> coroutineScope.launch { drawerState.close() }
            uiState.metadataTargetTrack != null -> if (!uiState.isApplyingMetadata) store.closeMetadataFixer()
            uiState.batchMetadataState.isOpen -> if (!uiState.batchMetadataState.isScanning && !uiState.batchMetadataState.isApplying) store.closeBatchMetadataFixer()
            showProfileEditor -> showProfileEditor = false
            showSyncDialog -> showSyncDialog = false
            showSettingsSheet -> showSettingsSheet = false
            showQueueSheet -> showQueueSheet = false
            showNowPlaying -> showNowPlaying = false
            selectedFolderPath != null -> selectedFolderPath = null
            detailRoute != null -> detailRoute = null
            activeTab != MobileTab.HOME -> activeTab = MobileTab.HOME
        }
    }

    val openProfileDrawer: () -> Unit = {
        coroutineScope.launch { drawerState.open() }
    }

    val currentTrack = uiState.queueState.currentTrack
    val bottomChromeClearance = if (currentTrack != null) 144.dp else 80.dp

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !showNowPlaying && !hasFullScreenDrawerPage,
        scrimColor = Color(0xB3000000),
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = RgPlayerColors.BackgroundElevated,
                drawerContentColor = RgPlayerColors.EssentialBase,
                modifier = Modifier.width(304.dp),
            ) {
                ProfileDrawerContent(
                    uiState = uiState,
                    hasAudioPermission = hasAudioPermission,
                    hasNotificationPermission = hasNotificationPermission,
                    onOpenProfile = {
                        coroutineScope.launch {
                            drawerState.snapTo(DrawerValue.Closed)
                            showProfileEditor = true
                        }
                    },
                    onOpenSync = {
                        coroutineScope.launch {
                            drawerState.snapTo(DrawerValue.Closed)
                            showSyncDialog = true
                        }
                    },
                    onOpenSettings = {
                        coroutineScope.launch {
                            drawerState.snapTo(DrawerValue.Closed)
                            showSettingsSheet = true
                        }
                    },
                    onOpenBatchFixer = {
                        coroutineScope.launch {
                            drawerState.snapTo(DrawerValue.Closed)
                            store.openBatchMetadataFixer()
                        }
                    },
                    onRescanLibrary = {
                        coroutineScope.launch { drawerState.close() }
                        store.rescanLibrary()
                    },
                    onToggleAccent = {
                        val next = if (uiState.accentTheme == AccentTheme.RG_BLUE) {
                            AccentTheme.EMERALD_GREEN
                        } else {
                            AccentTheme.RG_BLUE
                        }
                        store.setAccentTheme(next)
                    },
                )
            }
        },
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundBase),
    ) {
        // Primary Content Canvas with smooth tab crossfade & detail slide transitions
        val screenNavKey = Triple(selectedFolderPath, detailRoute, activeTab)
        AnimatedContent(
            targetState = screenNavKey,
            transitionSpec = {
                val targetIsDetail = targetState.first != null || targetState.second != null
                val initialIsDetail = initialState.first != null || initialState.second != null
                when {
                    targetIsDetail && !initialIsDetail -> {
                        (slideInHorizontally(tween(220)) { it / 6 } + fadeIn(tween(180))) togetherWith
                            fadeOut(tween(130))
                    }
                    !targetIsDetail && initialIsDetail -> {
                        fadeIn(tween(180)) togetherWith
                            (slideOutHorizontally(tween(190)) { it / 6 } + fadeOut(tween(150)))
                    }
                    else -> {
                        fadeIn(tween(150)) togetherWith fadeOut(tween(100))
                    }
                }
            },
            label = "mobileMainCanvas",
        ) { (targetFolderPath, targetDetail, targetTab) ->
        val activeFolder = targetFolderPath?.let { path ->
            folderGroups.firstOrNull { it.path == path }
        }
        val activeDetail = targetDetail
        if (activeFolder != null) {
            FolderDetailScreen(
                folder = activeFolder,
                uiState = uiState,
                bottomContentPadding = bottomChromeClearance,
                onBack = { selectedFolderPath = null },
                onPlayFolder = { shuffled -> store.playFolder(activeFolder, shuffled) },
                onTogglePlayPause = { store.togglePlayPause() },
                onToggleShuffle = { store.toggleShuffle() },
                onPlayTrack = { track -> store.playTrackFromFolder(activeFolder, track) },
                onAddToQueue = { track -> store.addToQueue(track) },
                onPlayNext = { track -> store.playNext(track) },
                onAddToPlaylist = openAddToPlaylist,
                onEditMetadata = { track -> store.openMetadataFixer(track) },
                onBatchFixFolderTags = {
                    store.startBatchMetadataScan(
                        activeFolder.tracks,
                        "Folder: ${activeFolder.displayName}",
                    )
                },
                onCreatePlaylistFromFolder = {
                    store.createPlaylistFromFolder(activeFolder) { created ->
                        selectedFolderPath = null
                        detailRoute = DetailRoute.PlaylistDetail(created.id)
                    }
                },
            )
        } else if (activeDetail != null) {
            when (activeDetail) {
                DetailRoute.LocalFiles -> {
                    LocalFilesDetailScreen(
                        uiState = uiState,
                        bottomContentPadding = bottomChromeClearance,
                        onBack = { detailRoute = null },
                        onPlayAll = { shuffled -> store.playAllTracks(shuffled) },
                        onTogglePlayPause = { store.togglePlayPause() },
                        onToggleShuffle = { store.toggleShuffle() },
                        onPlayTrack = { track -> store.playTrackFromAllTracks(track) },
                        onAddToQueue = { track -> store.addToQueue(track) },
                        onPlayNext = { track -> store.playNext(track) },
                        onAddToPlaylist = openAddToPlaylist,
                        onEditMetadata = { track -> store.openMetadataFixer(track) },
                        onChangeSort = { order, dir -> store.setAllTracksSort(order, dir) },
                        onAddFolder = onPickMusicFolder,
                        onRescan = { store.rescanLibrary() },
                        onOpenBatchMetadataFixer = { store.openBatchMetadataFixer("Local Files") },
                    )
                }
                is DetailRoute.PlaylistDetail -> {
                    val playlist = uiState.selectedPlaylist?.takeIf { it.id == activeDetail.playlistId }
                        ?: uiState.playlists.firstOrNull { it.id == activeDetail.playlistId }
                    if (playlist != null) {
                        val detailCoverPaths = remember(playlist, uiState.selectedPlaylistEntries, playlistCovers) {
                            if (!playlist.coverPath.isNullOrBlank()) {
                                listOf(playlist.coverPath)
                            } else {
                                val fromEntries = uiState.selectedPlaylistEntries
                                    .mapNotNull { it.track.artworkPath?.takeIf { p -> p.isNotBlank() } }
                                    .distinct()
                                    .take(4)
                                fromEntries.ifEmpty { playlistCovers[playlist.id].orEmpty() }
                            }
                        }
                        PlaylistDetailScreen(
                            playlist = playlist,
                            entries = if (uiState.selectedPlaylistId == playlist.id) uiState.selectedPlaylistEntries else emptyList(),
                            coverPaths = detailCoverPaths,
                            uiState = uiState,
                            bottomContentPadding = bottomChromeClearance,
                            onBack = { detailRoute = null },
                            onPlayPlaylist = { shuffled -> store.playPlaylist(playlist.id, shuffled) },
                            onTogglePlayPause = { store.togglePlayPause() },
                            onToggleShuffle = { store.toggleShuffle() },
                            onPlayTrack = { track -> store.playTrackFromPlaylist(playlist.id, track.id) },
                            onAddToQueue = { track -> store.addToQueue(track) },
                            onPlayNext = { track -> store.playNext(track) },
                            onAddToPlaylist = openAddToPlaylist,
                            onEditMetadata = { track -> store.openMetadataFixer(track) },
                            onRemoveFromPlaylist = { track -> store.removeTrackFromPlaylist(playlist.id, track.id) },
                            onReorderTrack = { from, to -> store.reorderPlaylistTrack(playlist.id, from, to, playlist.sortDirection) },
                            onChangeSort = { order, dir -> store.setPlaylistSort(playlist.id, order, dir) },
                            onTogglePin = { store.togglePlaylistPinned(playlist.id) },
                            onRename = { editingPlaylist = playlist },
                            onOpenBatchMetadataFixer = {
                                store.openBatchMetadataFixer(
                                    scopeLabel = playlist.name,
                                    initialPlaylistId = playlist.id,
                                )
                            },
                            onDelete = {
                                store.deletePlaylist(playlist.id)
                                detailRoute = null
                            },
                        )
                    } else {
                        detailRoute = null
                    }
                }
            }
        } else {
            when (targetTab) {
                MobileTab.HOME -> HomeTabScreen(
                    uiState = uiState,
                    playlistCovers = playlistCovers,
                    folderGroups = folderGroups,
                    bottomContentPadding = bottomChromeClearance,
                    onOpenProfileDrawer = openProfileDrawer,
                    onOpenLocalFiles = { detailRoute = DetailRoute.LocalFiles },
                    onOpenFolder = { folderPath ->
                        detailRoute = null
                        selectedFolderPath = folderPath
                    },
                    onOpenPlaylist = { playlistId -> detailRoute = DetailRoute.PlaylistDetail(playlistId) },
                    onCreatePlaylist = { showCreatePlaylistDialog = true },
                    onPlayTrack = { track -> store.playTrackFromAllTracks(track) },
                    onPlayTracksMix = { tracks, mixTitle ->
                        store.playTrackList(
                            tracks = tracks,
                            contextId = "mix_${mixTitle.lowercase().replace(' ', '_')}",
                            contextTitle = mixTitle,
                            contextType = PlaybackContextType.ALL_TRACKS,
                        )
                    },
                    onPickMusicFolder = onPickMusicFolder,
                    onAddMediaStore = onAddMediaStore,
                    onImportLocalBackup = onImportLocalBackup,
                )
                MobileTab.SEARCH -> SearchTabScreen(
                    uiState = uiState,
                    playlistCovers = playlistCovers,
                    bottomContentPadding = bottomChromeClearance,
                    onOpenProfileDrawer = openProfileDrawer,
                    onQueryChange = { store.setSearchQuery(it) },
                    onOpenSync = { showSyncDialog = true },
                    onOpenLocalFiles = { detailRoute = DetailRoute.LocalFiles },
                    onOpenPlaylist = { playlistId -> detailRoute = DetailRoute.PlaylistDetail(playlistId) },
                    onOpenLibraryPlaylists = {
                        libraryFilter = LibraryFilter.PLAYLISTS
                        activeTab = MobileTab.LIBRARY
                    },
                    onOpenUnverified = {
                        libraryFilter = LibraryFilter.UNVERIFIED
                        activeTab = MobileTab.LIBRARY
                    },
                    onPlayTrack = { track -> store.playTrackFromAllTracks(track) },
                    onAddToQueue = { track -> store.addToQueue(track) },
                    onPlayNext = { track -> store.playNext(track) },
                    onAddToPlaylist = openAddToPlaylist,
                    onEditMetadata = { track -> store.openMetadataFixer(track) },
                )
                MobileTab.LIBRARY -> YourLibraryTabScreen(
                    uiState = uiState,
                    playlistCovers = playlistCovers,
                    folderGroups = folderGroups,
                    activeFilter = libraryFilter,
                    bottomContentPadding = bottomChromeClearance,
                    onOpenProfileDrawer = openProfileDrawer,
                    onFilterChange = { libraryFilter = it },
                    onSortChange = { store.setLibrarySortOrder(it) },
                    onCreatePlaylist = { showCreatePlaylistDialog = true },
                    onOpenSync = { showSyncDialog = true },
                    onOpenBatchMetadataFixer = { store.openBatchMetadataFixer() },
                    onOpenLocalFiles = { detailRoute = DetailRoute.LocalFiles },
                    onOpenFolder = { folderPath ->
                        detailRoute = null
                        selectedFolderPath = folderPath
                    },
                    onOpenPlaylist = { playlistId -> detailRoute = DetailRoute.PlaylistDetail(playlistId) },
                    onTogglePinPlaylist = { store.togglePlaylistPinned(it) },
                    onRenamePlaylist = { editingPlaylist = it },
                    onDeletePlaylist = { store.deletePlaylist(it) },
                    onPlayTrack = { track -> store.playTrackFromAllTracks(track) },
                    onAddToQueue = { track -> store.addToQueue(track) },
                    onPlayNext = { track -> store.playNext(track) },
                    onAddToPlaylist = openAddToPlaylist,
                    onEditMetadata = { track -> store.openMetadataFixer(track) },
                )
            }
        }
        }

        // Bottom Chrome: Snackbar + Floating Mini-Player + Gradient Bottom Navigation Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0xD9000000),
                            RgPlayerColors.AppFrameBase,
                        ),
                    ),
                ),
        ) {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            ) { data ->
                Snackbar(
                    shape = RoundedCornerShape(8.dp),
                    containerColor = RgPlayerColors.EssentialBase,
                    contentColor = RgPlayerColors.AppFrameBase,
                ) {
                    Text(
                        text = data.visuals.message,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (currentTrack != null) {
                FloatingMiniPlayerBar(
                    track = currentTrack,
                    playbackStateFlow = store.playbackStateFlow,
                    onClick = { showNowPlaying = true },
                    onTogglePlayPause = { store.togglePlayPause() },
                    onSkipNext = { store.skipNext() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .padding(bottom = 8.dp),
                )
            }

            PlayerBottomNavigationBar(
                activeTab = activeTab,
                onSelectTab = { tab ->
                    activeTab = tab
                    detailRoute = null
                    selectedFolderPath = null
                },
                onCreateClick = { showCreateSheet = true },
            )
        }

        // Full-Screen Now Playing Sheet Overlay
        AnimatedVisibility(
            visible = showNowPlaying && currentTrack != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
        ) {
            currentTrack?.let { track ->
                NowPlayingFullScreenSheet(
                    track = track,
                    uiState = uiState,
                    playbackStateFlow = store.playbackStateFlow,
                    isInPlaylist = currentTrackInAnyPlaylist,
                    onDismiss = { showNowPlaying = false },
                    onTogglePlayPause = { store.togglePlayPause() },
                    onRetryPlayback = { store.retryCurrentTrack() },
                    onPickMusicFolder = onPickMusicFolder,
                    onSkipPrevious = { store.skipPrevious() },
                    onSkipNext = { store.skipNext() },
                    onSeekTo = { store.seekTo(it) },
                    onToggleShuffle = { store.toggleShuffle() },
                    onCycleRepeat = { store.cycleRepeatMode() },
                    onAddToPlaylist = { openAddToPlaylist(track) },
                    onOpenMetadataFixer = { store.openMetadataFixer(track) },
                    onOpenQueue = { showQueueSheet = true },
                    onOpenSpeedDialog = { showSpeedDialog = true },
                    onFetchLyrics = { force -> store.fetchLyricsForTrack(track, forceRefresh = force) },
                    onSaveManualLyrics = { synced, plain -> store.saveManualLyrics(track, synced, plain) },
                )
            }
        }

        // Full-Screen Settings Screen (LazyColumn + precomputed state for silky 60/120fps scrolling)
        AnimatedVisibility(
            visible = showSettingsSheet,
            enter = slideInHorizontally(tween(200)) { it / 5 } + fadeIn(tween(160)),
            exit = slideOutHorizontally(tween(170)) { it / 5 } + fadeOut(tween(130)),
        ) {
            AndroidSettingsSheetContent(
                uiState = uiState,
                hasAudioPermission = hasAudioPermission,
                hasNotificationPermission = hasNotificationPermission,
                hasBluetoothPermission = hasBluetoothPermission,
                watermarkedCount = uiState.watermarkedTrackCount,
                onSelectAccentTheme = { store.setAccentTheme(it) },
                onSelectPlaybackSpeed = { store.setPlaybackSpeed(it) },
                onSelectResumeBehavior = { store.setContextResumeBehavior(it) },
                onOpenProfile = {
                    showSettingsSheet = false
                    showProfileEditor = true
                },
                onRequestNotificationPermission = onRequestNotificationPermission,
                onOpenNotificationSettings = onOpenNotificationSettings,
                onRequestAudioPermission = onRequestAudioPermission,
                onRequestBluetoothPermission = onRequestBluetoothPermission,
                onOpenAppSystemSettings = onOpenAppSystemSettings,
                onReviewPermissions = {
                    showSettingsSheet = false
                    forceShowPermissionOnboarding = true
                },
                onPickMusicFolder = onPickMusicFolder,
                onAddMediaStore = onAddMediaStore,
                onRescanLibrary = { store.rescanLibrary() },
                onToggleSmartAutoplay = { store.toggleSmartAutoplay() },
                onAnalyzeAudio = { store.analyzeMissingAudioFeatures() },
                onCleanWatermarks = { store.cleanWebsiteArtifactsAcrossLibrary(writeToAudioFiles = true) },
                onOpenBatchFixer = {
                    showSettingsSheet = false
                    store.openBatchMetadataFixer()
                },
                onOpenSyncAndBackup = {
                    showSettingsSheet = false
                    showSyncDialog = true
                },
                onCheckUpdates = { store.checkForUpdates(detectAndroidUpdatePlatform()) },
                onClose = { showSettingsSheet = false },
            )
        }

        // Full-Screen Profile Editor Page (Name, Bio & Synced Profile Photo)
        AnimatedVisibility(
            visible = showProfileEditor,
            enter = slideInHorizontally(tween(200)) { it / 5 } + fadeIn(tween(160)),
            exit = slideOutHorizontally(tween(170)) { it / 5 } + fadeOut(tween(130)),
        ) {
            UserProfileEditorDialog(
                profile = uiState.userProfile,
                connectedEmail = uiState.syncStatus.accountEmail,
                onPickAvatarImage = onPickPlaylistCoverImage,
                onSave = { name, bio, avatarBytes, clearAvatar ->
                    store.updateUserProfile(
                        displayName = name,
                        bio = bio,
                        avatarBytes = avatarBytes,
                        clearAvatar = clearAvatar,
                    )
                },
                onDismiss = { showProfileEditor = false },
                fullScreen = true,
                fullScreenModifier = Modifier.statusBarsPadding().navigationBarsPadding(),
            )
        }

        // Full-Screen Sync & Cloud Backup Page (matches Spotify full-screen drawer destinations)
        AnimatedVisibility(
            visible = showSyncDialog,
            enter = slideInHorizontally(tween(220)) { it / 4 } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(190)) { it / 4 } + fadeOut(tween(150)),
        ) {
            SyncAndBackupDialog(
                syncStatus = uiState.syncStatus,
                libraryRoots = uiState.libraryRoots,
                scanProgress = uiState.scanProgress,
                googleClientId = googleClientId,
                onAddFolder = onPickMusicFolder,
                onAddMediaStore = onAddMediaStore,
                onRemoveFolder = { uri -> store.removeLibraryRoot(uri) },
                onRescan = { store.rescanLibrary() },
                onExportLocalBackup = onExportLocalBackup,
                onImportLocalBackup = onImportLocalBackup,
                onSaveGoogleClientId = { clientId ->
                    googleClientId = clientId
                    store.configureGoogleDriveClient(clientId)
                },
                onConnectGoogleDrive = onConnectGoogleDrive,
                onSyncGoogleDriveNow = { store.syncWithGoogleDrive() },
                onDisconnectGoogleDrive = { store.disconnectGoogleDrive() },
                onDismiss = { showSyncDialog = false },
                accentTheme = uiState.accentTheme,
                onSelectAccentTheme = { store.setAccentTheme(it) },
                watermarkedTrackCount = uiState.watermarkedTrackCount,
                onCleanWebsiteWatermarks = { store.cleanWebsiteArtifactsAcrossLibrary(writeToAudioFiles = true) },
                updateCheckState = uiState.updateCheckState,
                onCheckUpdates = { store.checkForUpdates(detectAndroidUpdatePlatform()) },
                hasBuiltInGoogleClientId = store.hasBuiltInGoogleClientId,
                syncFolderName = uiState.syncFolderName,
                syncFolderLastSyncedAt = uiState.syncFolderLastSyncedAt,
                isFolderSyncing = uiState.isFolderSyncing,
                onChooseSyncFolder = onPickSyncFolder,
                onSyncFolderNow = { store.syncWithFolder() },
                onDisconnectSyncFolder = { store.clearSyncFolder() },
                syncProfileEnabled = uiState.syncProfileEnabled,
                onToggleSyncProfile = store::setSyncProfileEnabled,
                syncResumePointsEnabled = uiState.syncResumePointsEnabled,
                onToggleSyncResumePoints = store::setSyncResumePointsEnabled,
                fullScreen = true,
                fullScreenModifier = Modifier.statusBarsPadding().navigationBarsPadding(),
            )
        }

        // Full-Screen Batch Metadata & Artwork Fixer Page
        AnimatedVisibility(
            visible = uiState.batchMetadataState.isOpen,
            enter = slideInHorizontally(tween(220)) { it / 4 } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(190)) { it / 4 } + fadeOut(tween(150)),
        ) {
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
                fullScreen = true,
                fullScreenModifier = Modifier.statusBarsPadding().navigationBarsPadding(),
            )
        }

        // Full-Screen Single-Track Metadata & Artwork Fixer Page
        AnimatedVisibility(
            visible = uiState.metadataTargetTrack != null,
            enter = slideInHorizontally(tween(220)) { it / 4 } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(190)) { it / 4 } + fadeOut(tween(150)),
        ) {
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
                    fullScreen = true,
                    fullScreenModifier = Modifier.statusBarsPadding().navigationBarsPadding(),
                )
            }
        }

        // Full-Screen Permission Rationale Onboarding Overlay
        AnimatedVisibility(
            visible = showPermissionOnboarding,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PermissionOnboardingScreen(
                hasAudioPermission = hasAudioPermission,
                hasNotificationPermission = hasNotificationPermission,
                hasBluetoothPermission = hasBluetoothPermission,
                alreadyAttempted = permissionAlreadyAttempted,
                onContinue = {
                    if (needsCorePermissions || !hasBluetoothPermission) {
                        onRequestAllEssentialPermissions()
                    } else {
                        forceShowPermissionOnboarding = false
                        store.markOnboardingDismissed()
                    }
                },
                onOpenSystemSettings = onOpenAppSystemSettings,
                onNotNow = {
                    forceShowPermissionOnboarding = false
                    store.markOnboardingDismissed()
                },
            )
        }
    }
    }

    // Quick "+ Create" Modal Bottom Sheet
    if (showCreateSheet) {
        val createSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            sheetState = createSheetState,
            containerColor = RgPlayerColors.BackgroundElevated,
            contentColor = RgPlayerColors.EssentialBase,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                CreateActionRow(
                    icon = Icons.Rounded.LibraryMusic,
                    title = "Playlist",
                    subtitle = "Create a playlist with custom name & cover photo",
                    onClick = {
                        showCreateSheet = false
                        showCreatePlaylistDialog = true
                    },
                )
                CreateActionRow(
                    icon = Icons.Rounded.FolderOpen,
                    title = "Add Music Folder",
                    subtitle = "Scan a local folder on your device",
                    onClick = {
                        showCreateSheet = false
                        onPickMusicFolder()
                    },
                )
                CreateActionRow(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "Batch Fix Tags & Covers",
                    subtitle = "Clean website URLs & verify metadata in bulk",
                    onClick = {
                        showCreateSheet = false
                        store.openBatchMetadataFixer()
                    },
                )
            }
        }
    }

    // Queue Modal Bottom Sheet
    if (showQueueSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = sheetState,
            containerColor = RgPlayerColors.BackgroundElevated,
            contentColor = RgPlayerColors.EssentialBase,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .navigationBarsPadding(),
            ) {
                QueuePanelContent(
                    queueState = uiState.queueState,
                    playbackState = uiState.playbackState,
                    onJumpToUserQueue = { store.jumpToUserQueueItem(it) },
                    onRemoveFromUserQueue = { store.removeFromUserQueue(it) },
                    onMoveUserQueueItem = { from, to -> store.reorderUserQueue(from, to) },
                    onClearUserQueue = { store.clearUserQueue() },
                    onJumpToContextUpcoming = { store.jumpToContextUpcomingItem(it) },
                    recommendedTracks = uiState.recommendedNext,
                    smartAutoplayEnabled = uiState.smartAutoplayEnabled,
                    isAnalyzingAudio = uiState.isAnalyzingAudio,
                    onToggleSmartAutoplay = { store.toggleSmartAutoplay() },
                    onPlayRecommended = { store.playRecommendedTrack(it) },
                    onQueueRecommended = { store.addToQueue(it) },
                    onAnalyzeLibraryAudio = { store.analyzeMissingAudioFeatures() },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }

    // Create Playlist Dialog (with custom cover photo stored & synced in DB)
    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            title = "Create playlist",
            confirmLabel = "Create",
            onPickCoverImage = onPickPlaylistCoverImage,
            onConfirmWithCover = { name, description, coverBytes, _ ->
                store.createPlaylist(name, description, coverBytes = coverBytes)
                showCreatePlaylistDialog = false
            },
            onDismiss = { showCreatePlaylistDialog = false },
        )
    }

    // Edit Playlist Dialog (name, description & custom cover photo)
    editingPlaylist?.let { target ->
        CreatePlaylistDialog(
            initialName = target.name,
            initialDescription = target.description,
            initialCoverPath = target.coverPath,
            title = "Edit playlist",
            confirmLabel = "Save",
            onPickCoverImage = onPickPlaylistCoverImage,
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

    // Add to Playlist Dialog
    addToPlaylistTrack?.let { track ->
        AddToPlaylistDialog(
            track = track,
            playlists = uiState.playlists,
            containingPlaylistIds = containingPlaylistIds,
            onTogglePlaylist = { playlistId, currentlyIn ->
                if (currentlyIn) {
                    store.removeTrackFromPlaylist(playlistId, track.id)
                    containingPlaylistIds = containingPlaylistIds - playlistId
                } else {
                    store.addTrackToPlaylist(playlistId, track.id)
                    containingPlaylistIds = containingPlaylistIds + playlistId
                }
            },
            onCreateNewPlaylist = { newName ->
                store.createPlaylist(newName) { created ->
                    store.addTrackToPlaylist(created.id, track.id)
                    containingPlaylistIds = containingPlaylistIds + created.id
                }
            },
            onDismiss = { addToPlaylistTrack = null },
        )
    }

    if (showSpeedDialog) {
        PlaybackSpeedDialog(
            currentSpeed = uiState.playbackSpeed,
            onSelectSpeed = { store.setPlaybackSpeed(it) },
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

// ============================================================================
// HOME TAB (MOBILE DARK STUDIO LAYOUT)
// ============================================================================

private data class LocalArtistCard(
    val name: String,
    val artworkPath: String?,
    val tracks: List<Track>,
)

private data class LocalMixCard(
    val id: String,
    val badge: String,
    val title: String,
    val subtitle: String,
    val accentColor: Color,
    val artworkPath: String?,
    val tracks: List<Track>,
)

@Composable
private fun HomeTabScreen(
    uiState: RgPlayerUiState,
    playlistCovers: Map<String, List<String?>>,
    folderGroups: List<FolderGroup>,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onOpenProfileDrawer: () -> Unit,
    onOpenLocalFiles: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onCreatePlaylist: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onPlayTracksMix: (List<Track>, String) -> Unit,
    onPickMusicFolder: () -> Unit,
    onAddMediaStore: () -> Unit,
    onImportLocalBackup: () -> Unit,
) {
    var selectedChip by remember { mutableStateOf(HomeFilterChip.ALL) }

    val availableTracks = remember(uiState.allTracks) {
        uiState.allTracks.filter { it.isAvailableLocally }
    }

    val recentTracks = remember(availableTracks) {
        availableTracks.sortedByDescending { it.addedAt }.take(15)
    }

    val jumpBackInTracks = remember(availableTracks, uiState.queueState.history) {
        val fromHistory = uiState.queueState.history.asReversed()
            .filter { it.isAvailableLocally }
            .distinctBy { it.id }
        val byPlayCount = availableTracks.sortedWith(
            compareByDescending<Track> { it.playCount }.thenByDescending { it.lastPlayedAt ?: 0L }.thenByDescending { it.addedAt },
        )
        (fromHistory + byPlayCount).distinctBy { it.id }.take(12)
    }

    val favoriteArtists = remember(availableTracks) {
        availableTracks
            .filter { it.artist.isNotBlank() && !it.artist.equals("Unknown Artist", ignoreCase = true) }
            .groupBy { it.artist.trim() }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<Track>>> { entry ->
                    entry.value.sumOf { it.playCount }
                }.thenByDescending { entry ->
                    entry.value.maxOfOrNull { it.lastPlayedAt ?: 0L } ?: 0L
                }.thenByDescending { it.value.size },
            )
            .take(10)
            .map { (artistName, tracks) ->
                LocalArtistCard(
                    name = artistName,
                    artworkPath = tracks.firstNotNullOfOrNull { it.artworkPath?.takeIf { p -> p.isNotBlank() } },
                    tracks = tracks,
                )
            }
    }

    val localSmartMixes = remember(availableTracks, uiState.recommendedNext, favoriteArtists) {
        if (availableTracks.size < 2) {
            emptyList()
        } else {
            val mixes = mutableListOf<LocalMixCard>()
            // 1. Local Smart Radio Mix
            val radioTracks = uiState.recommendedNext.map { it.track }.filter { it.isAvailableLocally }.ifEmpty {
                availableTracks.take(20)
            }
            if (radioTracks.isNotEmpty()) {
                val artistsPreview = radioTracks.map { it.artist }.filter { it.isNotBlank() }.distinct().take(3).joinToString(", ")
                mixes += LocalMixCard(
                    id = "mix_smart_radio",
                    badge = "Smart Radio",
                    title = "Local Mix 1",
                    subtitle = artistsPreview.ifBlank { "${radioTracks.size} local picks" },
                    accentColor = Color(0xFF1D9BF0),
                    artworkPath = radioTracks.firstNotNullOfOrNull { it.artworkPath },
                    tracks = radioTracks,
                )
            }
            // 2. Top Artist Mixes (Daily Mix style)
            val mixAccents = listOf(Color(0xFF1ED760), Color(0xFFE91429), Color(0xFFF59B23), Color(0xFF8D67AB))
            favoriteArtists.take(3).forEachIndexed { idx, artistCard ->
                val mixTracks = (artistCard.tracks + availableTracks.filter { it.artist != artistCard.name }.take(6)).distinctBy { it.id }
                val songLabel = if (artistCard.tracks.size == 1) "1 song" else "${artistCard.tracks.size} songs"
                mixes += LocalMixCard(
                    id = "mix_artist_${artistCard.name}",
                    badge = "Daily Mix 0${idx + 1}",
                    title = "${artistCard.name} Mix",
                    subtitle = "$songLabel & similar local tracks",
                    accentColor = mixAccents[idx % mixAccents.size],
                    artworkPath = artistCard.artworkPath,
                    tracks = mixTracks,
                )
            }
            // 3. Recently Added Mix
            if (recentTracks.size >= 3) {
                mixes += LocalMixCard(
                    id = "mix_fresh",
                    badge = "Fresh Finds",
                    title = "Recently Added",
                    subtitle = recentTracks.take(3).joinToString(", ") { it.title },
                    accentColor = Color(0xFF00C2CB),
                    artworkPath = recentTracks.firstNotNullOfOrNull { it.artworkPath },
                    tracks = recentTracks,
                )
            }
            mixes
        }
    }

    // Build authentic 2-column Shortcut Grid (fills up to 8 compact tiles — never sparse!)
    val quickPicks = remember(uiState.allTracks, uiState.playlists, folderGroups, jumpBackInTracks, selectedChip) {
        buildList<QuickPickEntry> {
            when (selectedChip) {
                HomeFilterChip.PLAYLISTS -> {
                    add(QuickPickEntry.LocalFilesEntry(uiState.allTracks.size))
                    uiState.playlists.take(7).forEach { add(QuickPickEntry.PlaylistEntry(it)) }
                    if (size < 2) add(QuickPickEntry.CreatePlaylistEntry)
                }
                HomeFilterChip.FOLDERS -> {
                    folderGroups.take(8).forEach { add(QuickPickEntry.FolderEntry(it)) }
                    if (isEmpty()) add(QuickPickEntry.LocalFilesEntry(uiState.allTracks.size))
                }
                HomeFilterChip.MUSIC -> {
                    add(QuickPickEntry.LocalFilesEntry(uiState.allTracks.size))
                    jumpBackInTracks.take(7).forEach { add(QuickPickEntry.TrackEntry(it)) }
                }
                HomeFilterChip.ALL -> {
                    add(QuickPickEntry.LocalFilesEntry(uiState.allTracks.size))
                    uiState.playlists.take(4).forEach { add(QuickPickEntry.PlaylistEntry(it)) }
                    folderGroups.take(2).forEach { folder ->
                        if (size < 8) add(QuickPickEntry.FolderEntry(folder))
                    }
                    jumpBackInTracks.forEach { track ->
                        if (size < 8) add(QuickPickEntry.TrackEntry(track))
                    }
                    if (size < 2) add(QuickPickEntry.CreatePlaylistEntry)
                }
            }
        }.take(8)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundBase),
    ) {
        // 1. Pinned Top Bar: Profile Avatar + Pill Filter Chips (never overlaps status bar)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(RgPlayerColors.BackgroundBase)
                .statusBarsPadding()
                .padding(top = 12.dp, bottom = 10.dp),
            contentPadding = PaddingValues(horizontal = RgPlayerDimens.LayoutMargin),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "profile_avatar") {
                ProfileAvatarButton(
                    profile = uiState.userProfile,
                    onClick = onOpenProfileDrawer,
                )
                Spacer(Modifier.width(4.dp))
            }
            items(HomeFilterChip.entries, key = { it.name }) { chip ->
                val isSelected = chip == selectedChip
                val chipInteraction = remember { MutableInteractionSource() }
                val isPressed by chipInteraction.collectIsPressedAsState()
                val chipBg by animateColorAsState(
                    targetValue = if (isSelected) RgPlayerColors.BrightAccent else RgPlayerColors.BackgroundElevatedHighlight,
                    animationSpec = tween(160),
                    label = "homeChipBg",
                )
                val chipFg by animateColorAsState(
                    targetValue = if (isSelected) RgPlayerColors.OnBrightAccent else RgPlayerColors.EssentialBase,
                    animationSpec = tween(160),
                    label = "homeChipFg",
                )
                val chipScale by animateFloatAsState(
                    targetValue = if (isPressed) 0.94f else 1f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium),
                    label = "homeChipScale",
                )
                Surface(
                    color = chipBg,
                    shape = CircleShape,
                    modifier = Modifier
                        .height(32.dp)
                        .graphicsLayer {
                            scaleX = chipScale
                            scaleY = chipScale
                        }
                        .clip(CircleShape)
                        .clickable(interactionSource = chipInteraction, indication = null) { selectedChip = chip },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Text(
                            text = chip.label,
                            color = chipFg,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(RgPlayerColors.BackgroundBase),
            contentPadding = PaddingValues(bottom = bottomContentPadding),
        ) {

        // Active Library Scan Progress Card
        if (uiState.scanProgress.isScanning) {
            item(key = "home_scan_progress") {
                ScanProgressCard(
                    scanned = uiState.scanProgress.scannedFiles,
                    total = uiState.scanProgress.totalFiles,
                    currentFile = uiState.scanProgress.currentFile,
                    modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 6.dp),
                )
            }
        }

        // Empty Library Onboarding CTA
        if (uiState.allTracks.isEmpty() && !uiState.scanProgress.isScanning) {
            item(key = "home_onboarding") {
                EmptyLibraryOnboardingCard(
                    onPickMusicFolder = onPickMusicFolder,
                    onAddMediaStore = onAddMediaStore,
                    onImportLocalBackup = onImportLocalBackup,
                    modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 8.dp),
                )
            }
        }

        // 2. 2-Column Compact Shortcuts Grid (up to 4 rows × 2 columns = 8 tiles)
        if (quickPicks.isNotEmpty()) {
            item(key = "home_shortcuts_grid") {
                val rows = quickPicks.chunked(2)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { entry ->
                                val isPlayingEntry = when (entry) {
                                    is QuickPickEntry.TrackEntry -> uiState.queueState.currentTrack?.id == entry.track.id
                                    is QuickPickEntry.PlaylistEntry -> uiState.queueState.context?.id == entry.playlist.id
                                    is QuickPickEntry.FolderEntry -> uiState.queueState.context?.id == entry.folder.path
                                    is QuickPickEntry.LocalFilesEntry -> uiState.queueState.context?.type == PlaybackContextType.ALL_TRACKS
                                    QuickPickEntry.CreatePlaylistEntry -> false
                                }
                                QuickPickTile(
                                    entry = entry,
                                    coverPaths = if (entry is QuickPickEntry.PlaylistEntry) {
                                        playlistCovers[entry.playlist.id].orEmpty()
                                    } else {
                                        emptyList()
                                    },
                                    isActive = isPlayingEntry,
                                    onClick = {
                                        when (entry) {
                                            is QuickPickEntry.LocalFilesEntry -> onOpenLocalFiles()
                                            is QuickPickEntry.PlaylistEntry -> onOpenPlaylist(entry.playlist.id)
                                            is QuickPickEntry.FolderEntry -> onOpenFolder(entry.folder.path)
                                            is QuickPickEntry.TrackEntry -> onPlayTrack(entry.track)
                                            QuickPickEntry.CreatePlaylistEntry -> onCreatePlaylist()
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        // 3. "Made for you" — Local Smart Mixes Carousel (Daily Mix visual style)
        if ((selectedChip == HomeFilterChip.ALL || selectedChip == HomeFilterChip.MUSIC) && localSmartMixes.isNotEmpty()) {
            item(key = "home_made_for_you") {
                SectionTitle(
                    title = "Made for you",
                    modifier = Modifier.padding(
                        start = RgPlayerDimens.LayoutMargin,
                        end = RgPlayerDimens.LayoutMargin,
                        top = 22.dp,
                        bottom = 12.dp,
                    ),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = RgPlayerDimens.LayoutMargin),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(localSmartMixes, key = { it.id }) { mix ->
                        Column(
                            modifier = Modifier
                                .width(152.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onPlayTracksMix(mix.tracks, mix.title) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(152.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                            ) {
                                TrackArtwork(
                                    artworkPath = mix.artworkPath,
                                    title = mix.title,
                                    size = 152.dp,
                                    cornerRadius = 4.dp,
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                colors = listOf(Color(0x22000000), Color(0xBB000000)),
                                            ),
                                        ),
                                )
                                // signature vertical accent stripe + badge on Mix card
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .background(mix.accentColor),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(start = 10.dp, end = 10.dp, bottom = 12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .height(18.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(mix.accentColor),
                                    )
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        text = mix.badge,
                                        color = Color.White,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = mix.title,
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = mix.subtitle,
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 12.sp,
                                maxLines = 2,
                                lineHeight = 16.sp,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        // 4. "Jump back in" Horizontal Square Artwork Carousel
        if ((selectedChip == HomeFilterChip.ALL || selectedChip == HomeFilterChip.MUSIC) && jumpBackInTracks.isNotEmpty()) {
            item(key = "home_jump_back_in") {
                SectionTitle(
                    title = "Jump back in",
                    modifier = Modifier.padding(
                        start = RgPlayerDimens.LayoutMargin,
                        end = RgPlayerDimens.LayoutMargin,
                        top = 24.dp,
                        bottom = 12.dp,
                    ),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = RgPlayerDimens.LayoutMargin),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(jumpBackInTracks, key = { "jbi_${it.id}" }) { track ->
                        Column(
                            modifier = Modifier
                                .width(152.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onPlayTrack(track) },
                        ) {
                            TrackArtwork(
                                artworkPath = track.artworkPath,
                                title = track.title,
                                size = 152.dp,
                                cornerRadius = 4.dp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = track.title,
                                color = if (uiState.queueState.currentTrack?.id == track.id) {
                                    RgPlayerColors.BrightAccent
                                } else {
                                    RgPlayerColors.EssentialBase
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist.ifBlank { "Local track" },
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

        // 5. "Your favorite artists" — Classic Circular Artist Avatars
        if ((selectedChip == HomeFilterChip.ALL || selectedChip == HomeFilterChip.MUSIC) && favoriteArtists.isNotEmpty()) {
            item(key = "home_favorite_artists") {
                SectionTitle(
                    title = "Your favorite artists",
                    modifier = Modifier.padding(
                        start = RgPlayerDimens.LayoutMargin,
                        end = RgPlayerDimens.LayoutMargin,
                        top = 24.dp,
                        bottom = 12.dp,
                    ),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = RgPlayerDimens.LayoutMargin),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(favoriteArtists, key = { "artist_${it.name}" }) { artistCard ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(136.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPlayTracksMix(artistCard.tracks, artistCard.name) },
                        ) {
                            TrackArtwork(
                                artworkPath = artistCard.artworkPath,
                                title = artistCard.name,
                                size = 136.dp,
                                cornerRadius = 68.dp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = artistCard.name,
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${artistCard.tracks.size} ${if (artistCard.tracks.size == 1) "song" else "songs"}",
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 6. "Your playlists" Horizontal Shelf
        if ((selectedChip == HomeFilterChip.ALL || selectedChip == HomeFilterChip.PLAYLISTS) && uiState.playlists.isNotEmpty()) {
            item(key = "home_your_playlists") {
                SectionTitle(
                    title = "Your playlists",
                    modifier = Modifier.padding(
                        start = RgPlayerDimens.LayoutMargin,
                        end = RgPlayerDimens.LayoutMargin,
                        top = 24.dp,
                        bottom = 12.dp,
                    ),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = RgPlayerDimens.LayoutMargin),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(uiState.playlists, key = { it.id }) { playlist ->
                        Column(
                            modifier = Modifier
                                .width(152.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onOpenPlaylist(playlist.id) },
                        ) {
                            PlaylistCollageArtwork(
                                coverPaths = playlistCovers[playlist.id].orEmpty(),
                                fallbackTitle = playlist.name,
                                size = 152.dp,
                                cornerRadius = 4.dp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = playlist.name,
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Playlist • ${playlist.trackCount} ${if (playlist.trackCount == 1) "song" else "songs"}",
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

        // 7. "Browse folders" Shelf
        if ((selectedChip == HomeFilterChip.ALL || selectedChip == HomeFilterChip.FOLDERS) && folderGroups.isNotEmpty()) {
            item(key = "home_folders") {
                SectionTitle(
                    title = "Music folders",
                    modifier = Modifier.padding(
                        start = RgPlayerDimens.LayoutMargin,
                        end = RgPlayerDimens.LayoutMargin,
                        top = 24.dp,
                        bottom = 12.dp,
                    ),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = RgPlayerDimens.LayoutMargin),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(folderGroups, key = { "home_folder_${it.path}" }) { folder ->
                        val folderArt = folder.tracks.firstNotNullOfOrNull { it.artworkPath?.takeIf { p -> p.isNotBlank() } }
                        Column(
                            modifier = Modifier
                                .width(142.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onOpenFolder(folder.path) },
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(142.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(RgPlayerColors.LocalFilesAccent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (folderArt != null) {
                                    TrackArtwork(
                                        artworkPath = folderArt,
                                        title = folder.displayName,
                                        size = 142.dp,
                                        cornerRadius = 4.dp,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(8.dp)
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xAA000000)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Folder,
                                            contentDescription = null,
                                            tint = RgPlayerColors.BrightAccent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = RgPlayerColors.BrightAccent,
                                        modifier = Modifier.size(44.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = folder.displayName,
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${folder.tracks.size} ${if (folder.tracks.size == 1) "song" else "songs"}",
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        // 8. "Recently added" Shelf
        if ((selectedChip == HomeFilterChip.ALL || selectedChip == HomeFilterChip.MUSIC) && recentTracks.isNotEmpty()) {
            item(key = "home_recently_added") {
                SectionTitle(
                    title = "Recently added",
                    modifier = Modifier.padding(
                        start = RgPlayerDimens.LayoutMargin,
                        end = RgPlayerDimens.LayoutMargin,
                        top = 24.dp,
                        bottom = 12.dp,
                    ),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = RgPlayerDimens.LayoutMargin),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(recentTracks, key = { "recent_${it.id}" }) { track ->
                        Column(
                            modifier = Modifier
                                .width(142.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .clickable { onPlayTrack(track) },
                        ) {
                            TrackArtwork(
                                artworkPath = track.artworkPath,
                                title = track.title,
                                size = 142.dp,
                                cornerRadius = 4.dp,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = track.title,
                                color = if (uiState.queueState.currentTrack?.id == track.id) {
                                    RgPlayerColors.BrightAccent
                                } else {
                                    RgPlayerColors.EssentialBase
                                },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = track.artist,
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
}

private sealed interface QuickPickEntry {
    data class LocalFilesEntry(val trackCount: Int) : QuickPickEntry
    data class PlaylistEntry(val playlist: Playlist) : QuickPickEntry
    data class FolderEntry(val folder: FolderGroup) : QuickPickEntry
    data class TrackEntry(val track: Track) : QuickPickEntry
    data object CreatePlaylistEntry : QuickPickEntry
}

@Composable
private fun QuickPickTile(
    entry: QuickPickEntry,
    coverPaths: List<String?>,
    isActive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val tileScale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "quickPickScale",
    )
    Surface(
        color = Color(0xFF282828),
        shape = RoundedCornerShape(4.dp),
        modifier = modifier
            .height(56.dp)
            .graphicsLayer {
                scaleX = tileScale
                scaleY = tileScale
            }
            .clip(RoundedCornerShape(4.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (entry) {
                is QuickPickEntry.LocalFilesEntry -> {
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
                    Text(
                        text = "Local Files",
                        color = if (isActive) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
                is QuickPickEntry.PlaylistEntry -> {
                    PlaylistCollageArtwork(
                        coverPaths = coverPaths,
                        fallbackTitle = entry.playlist.name,
                        size = 56.dp,
                        cornerRadius = 0.dp,
                    )
                    Text(
                        text = entry.playlist.name,
                        color = if (isActive) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
                is QuickPickEntry.FolderEntry -> {
                    val folderArt = entry.folder.tracks.firstNotNullOfOrNull { it.artworkPath?.takeIf { p -> p.isNotBlank() } }
                    if (folderArt != null) {
                        TrackArtwork(
                            artworkPath = folderArt,
                            title = entry.folder.displayName,
                            size = 56.dp,
                            cornerRadius = 0.dp,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(RgPlayerColors.LocalFilesAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Text(
                        text = entry.folder.displayName,
                        color = if (isActive) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
                is QuickPickEntry.TrackEntry -> {
                    TrackArtwork(
                        artworkPath = entry.track.artworkPath,
                        title = entry.track.title,
                        size = 56.dp,
                        cornerRadius = 0.dp,
                    )
                    Text(
                        text = entry.track.title,
                        color = if (isActive) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
                QuickPickEntry.CreatePlaylistEntry -> {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(RgPlayerColors.BackgroundElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = RgPlayerColors.EssentialBase,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                    Text(
                        text = "New Playlist",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(RgPlayerColors.BackgroundElevatedHighlight),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RgPlayerColors.EssentialBase,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = RgPlayerColors.EssentialBase,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = subtitle,
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun EmptyLibraryOnboardingCard(
    onPickMusicFolder: () -> Unit,
    onAddMediaStore: () -> Unit,
    onImportLocalBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        RgPlayerColors.LocalFilesAccent,
                        Color(0xFF1A2438),
                        RgPlayerColors.BackgroundElevated,
                    ),
                ),
            )
            .padding(20.dp),
    ) {
        Column {
            Text(
                text = "Your offline music hub",
                color = RgPlayerColors.EssentialBase,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Pick a music folder on this phone, scan Device Audio, or import a portable .rgplayer backup from desktop.",
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onPickMusicFolder,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RgPlayerColors.BrightAccent,
                    contentColor = RgPlayerColors.OnBrightAccent,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Scan Music Folder", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onAddMediaStore,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RgPlayerColors.EssentialBase),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Device Audio", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onImportLocalBackup,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RgPlayerColors.EssentialBase),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Backup", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

// ============================================================================
// SEARCH TAB
// ============================================================================

@Composable
private fun SearchTabScreen(
    uiState: RgPlayerUiState,
    playlistCovers: Map<String, List<String?>>,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onOpenProfileDrawer: () -> Unit,
    onQueryChange: (String) -> Unit,
    onOpenSync: () -> Unit,
    onOpenLocalFiles: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenLibraryPlaylists: () -> Unit,
    onOpenUnverified: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
) {
    val query = uiState.searchQuery
    val trimmed = query.trim()

    val matchingPlaylists = remember(trimmed, uiState.playlists) {
        if (trimmed.isEmpty()) emptyList() else TrackSearchEngine.searchPlaylists(uiState.playlists, trimmed)
    }

    val matchingTracks = remember(trimmed, uiState.allTracks) {
        if (trimmed.isEmpty()) emptyList() else TrackSearchEngine.searchTracks(uiState.allTracks, trimmed)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundBase),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatarButton(
                        profile = uiState.userProfile,
                        onClick = onOpenProfileDrawer,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Search",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                SyncHeaderActionButton(
                    isConnected = !uiState.syncStatus.accountEmail.isNullOrBlank(),
                    isSyncing = uiState.syncStatus.isSyncing,
                    onClick = onOpenSync,
                )
            }
        }

        // High-Contrast White Search Pill
        item {
            Surface(
                color = RgPlayerColors.EssentialBase,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = RgPlayerDimens.LayoutMargin)
                    .height(48.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                        tint = Color(0xFF121212),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Songs, artists, albums, or playlists",
                                color = Color(0xFF535353),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(
                                color = Color(0xFF121212),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            cursorBrush = SolidColor(Color(0xFF121212)),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { onQueryChange("") },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = Color(0xFF121212),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (trimmed.isEmpty()) {
            // Browse Shortcuts Grid
            item {
                SectionTitle(
                    title = "Browse your library",
                    modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 8.dp),
                )
                Column(
                    modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BrowseCategoryCard(
                            title = "Local Files",
                            subtitle = "${uiState.allTracks.size} tracks",
                            color = RgPlayerColors.LocalFilesAccent,
                            onClick = onOpenLocalFiles,
                            modifier = Modifier.weight(1f),
                        )
                        BrowseCategoryCard(
                            title = "Playlists",
                            subtitle = "${uiState.playlists.size} playlists",
                            color = Color(0xFF148A08),
                            onClick = onOpenLibraryPlaylists,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BrowseCategoryCard(
                            title = "Fix Tags",
                            subtitle = "${uiState.allTracks.count { !it.metadataVerified }} unverified",
                            color = Color(0xFFB06239),
                            onClick = onOpenUnverified,
                            modifier = Modifier.weight(1f),
                        )
                        BrowseCategoryCard(
                            title = "Sync & Backup",
                            subtitle = if (uiState.syncStatus.accountEmail != null) "Drive connected" else "Offline & Drive",
                            color = Color(0xFF477D95),
                            onClick = onOpenSync,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (uiState.allTracks.isNotEmpty()) {
                item {
                    SectionTitle(
                        title = "Quick play",
                        modifier = Modifier.padding(
                            start = RgPlayerDimens.LayoutMargin,
                            end = RgPlayerDimens.LayoutMargin,
                            top = 22.dp,
                            bottom = 6.dp,
                        ),
                    )
                }
                items(uiState.allTracks.take(12), key = { "search_quick_${it.id}" }) { track ->
                    SwipeableTrackRow(
                        track = track,
                        isPlaying = uiState.playbackState.isPlaying,
                        isCurrentTrack = uiState.queueState.currentTrack?.id == track.id,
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
        } else {
            // Search Results
            if (matchingPlaylists.isNotEmpty()) {
                item {
                    SectionTitle(
                        title = "Playlists",
                        modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 8.dp),
                    )
                }
                items(matchingPlaylists, key = { "search_pl_${it.id}" }) { playlist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenPlaylist(playlist.id) }
                            .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaylistCollageArtwork(
                            coverPaths = playlistCovers[playlist.id].orEmpty(),
                            fallbackTitle = playlist.name,
                            size = 52.dp,
                            cornerRadius = 4.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "Playlist • ${playlist.trackCount} ${if (playlist.trackCount == 1) "song" else "songs"}",
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (matchingTracks.isNotEmpty()) {
                item {
                    SectionTitle(
                        title = "Songs (${matchingTracks.size})",
                        modifier = Modifier.padding(
                            start = RgPlayerDimens.LayoutMargin,
                            end = RgPlayerDimens.LayoutMargin,
                            top = 12.dp,
                            bottom = 4.dp,
                        ),
                    )
                }
                items(matchingTracks, key = { "search_tr_${it.id}" }) { track ->
                    SwipeableTrackRow(
                        track = track,
                        isPlaying = uiState.playbackState.isPlaying,
                        isCurrentTrack = uiState.queueState.currentTrack?.id == track.id,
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

            if (matchingPlaylists.isEmpty() && matchingTracks.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 56.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "No results found for \"$trimmed\"",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Check your spelling or scan additional folders in Sync & Library settings.",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowseCategoryCard(
    title: String,
    subtitle: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(88.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(color, color.copy(alpha = 0.72f)),
                ),
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = title,
                color = RgPlayerColors.EssentialBase,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = RgPlayerColors.EssentialBase.copy(alpha = 0.85f),
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ============================================================================
// YOUR LIBRARY TAB
// ============================================================================

@Composable
private fun YourLibraryTabScreen(
    uiState: RgPlayerUiState,
    playlistCovers: Map<String, List<String?>>,
    folderGroups: List<FolderGroup>,
    activeFilter: LibraryFilter,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onOpenProfileDrawer: () -> Unit,
    onFilterChange: (LibraryFilter) -> Unit,
    onSortChange: (LibrarySortOrder) -> Unit,
    onCreatePlaylist: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenBatchMetadataFixer: () -> Unit,
    onOpenLocalFiles: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onTogglePinPlaylist: (String) -> Unit,
    onRenamePlaylist: (Playlist) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
) {
    var showSortMenu by remember { mutableStateOf(false) }
    val unverifiedTracks = remember(uiState.allTracks) {
        uiState.allTracks.filter { !it.metadataVerified }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundBase),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        // Header: Your Library + Sync + Create Playlist (+)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatarButton(
                        profile = uiState.userProfile,
                        onClick = onOpenProfileDrawer,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Your Library",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenBatchMetadataFixer) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "Batch Fix Tags & Artwork",
                            tint = RgPlayerColors.EssentialBase,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    SyncHeaderActionButton(
                        isConnected = !uiState.syncStatus.accountEmail.isNullOrBlank(),
                        isSyncing = uiState.syncStatus.isSyncing,
                        onClick = onOpenSync,
                    )
                    IconButton(onClick = onCreatePlaylist) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Create playlist",
                            tint = RgPlayerColors.EssentialBase,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }

        // Filter Chips: Playlists, Local Files, Unverified Tags
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = RgPlayerDimens.LayoutMargin),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeFilter != LibraryFilter.ALL) {
                    item {
                        Surface(
                            color = RgPlayerColors.BackgroundElevatedHighlight,
                            shape = CircleShape,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onFilterChange(LibraryFilter.ALL) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear filter",
                                tint = RgPlayerColors.EssentialBase,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                    .size(16.dp),
                            )
                        }
                    }
                }
                item {
                    LibraryFilterChip(
                        label = "Playlists",
                        selected = activeFilter == LibraryFilter.PLAYLISTS,
                        onClick = {
                            onFilterChange(
                                if (activeFilter == LibraryFilter.PLAYLISTS) LibraryFilter.ALL else LibraryFilter.PLAYLISTS,
                            )
                        },
                    )
                }
                item {
                    LibraryFilterChip(
                        label = "Folders",
                        selected = activeFilter == LibraryFilter.FOLDERS,
                        onClick = {
                            onFilterChange(
                                if (activeFilter == LibraryFilter.FOLDERS) LibraryFilter.ALL else LibraryFilter.FOLDERS,
                            )
                        },
                    )
                }
                item {
                    LibraryFilterChip(
                        label = "Local Files",
                        selected = activeFilter == LibraryFilter.LOCAL_FILES,
                        onClick = {
                            onFilterChange(
                                if (activeFilter == LibraryFilter.LOCAL_FILES) LibraryFilter.ALL else LibraryFilter.LOCAL_FILES,
                            )
                        },
                    )
                }
                item {
                    LibraryFilterChip(
                        label = "Unverified Tags (${unverifiedTracks.size})",
                        selected = activeFilter == LibraryFilter.UNVERIFIED,
                        onClick = {
                            onFilterChange(
                                if (activeFilter == LibraryFilter.UNVERIFIED) LibraryFilter.ALL else LibraryFilter.UNVERIFIED,
                            )
                        },
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = RgPlayerColors.Divider, thickness = 0.5.dp)
        }

        // Sort Picker Row
        if (activeFilter != LibraryFilter.UNVERIFIED && activeFilter != LibraryFilter.FOLDERS) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showSortMenu = true }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapVert,
                                contentDescription = "Sort library",
                                tint = RgPlayerColors.EssentialBase,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = uiState.librarySortOrder.label,
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                            containerColor = RgPlayerColors.BackgroundElevated,
                        ) {
                            LibrarySortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = order.label,
                                            color = if (order == uiState.librarySortOrder) {
                                                RgPlayerColors.BrightAccent
                                            } else {
                                                RgPlayerColors.EssentialBase
                                            },
                                            fontWeight = if (order == uiState.librarySortOrder) {
                                                FontWeight.Bold
                                            } else {
                                                FontWeight.Normal
                                            },
                                        )
                                    },
                                    trailingIcon = if (order == uiState.librarySortOrder) {
                                        {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = RgPlayerColors.BrightAccent,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    onClick = {
                                        onSortChange(order)
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }

                    Text(
                        text = "${uiState.playlists.size} playlists • ${uiState.allTracks.size} songs",
                        color = RgPlayerColors.EssentialSubdued,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        if (activeFilter == LibraryFilter.FOLDERS) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Music Folders",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "${folderGroups.size} ${if (folderGroups.size == 1) "folder" else "folders"} • ${uiState.allTracks.size} ${if (uiState.allTracks.size == 1) "song" else "songs"}",
                        color = RgPlayerColors.EssentialSubdued,
                        fontSize = 12.sp,
                    )
                }
            }
            if (folderGroups.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = RgPlayerColors.EssentialSubdued,
                            modifier = Modifier.size(42.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No music folders yet",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Scan your local music folders in Sync & Library settings to browse by directory.",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                items(folderGroups, key = { "lib_folder_${it.path}" }) { folder ->
                    val isFolderActive = uiState.queueState.context?.type == PlaybackContextType.FOLDER &&
                        uiState.queueState.context?.id == folder.path
                    LibraryFolderRow(
                        folder = folder,
                        isActivePlayback = isFolderActive,
                        onClick = { onOpenFolder(folder.path) },
                    )
                }
            }
        } else if (activeFilter == LibraryFilter.UNVERIFIED) {
            item {
                Text(
                    text = "Tap the menu on any track to look up tags & artwork and approve changes.",
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 10.dp),
                )
            }
            if (unverifiedTracks.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "All tracks verified!",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            } else {
                items(unverifiedTracks, key = { "unverified_${it.id}" }) { track ->
                    SwipeableTrackRow(
                        track = track,
                        isPlaying = uiState.playbackState.isPlaying,
                        isCurrentTrack = uiState.queueState.currentTrack?.id == track.id,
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
        } else {
            // Local Files Tile (RG Player #1E3264 Blue-Indigo Folder Tile)
            if (activeFilter == LibraryFilter.ALL || activeFilter == LibraryFilter.LOCAL_FILES) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenLocalFiles)
                            .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(RgPlayerColors.LocalFilesAccent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Folder,
                                contentDescription = null,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Local Files",
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.PushPin,
                                    contentDescription = null,
                                    tint = RgPlayerColors.BrightAccent,
                                    modifier = Modifier.size(13.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Playlist • ${uiState.allTracks.size} ${if (uiState.allTracks.size == 1) "song" else "songs"}",
                                    color = RgPlayerColors.EssentialSecondary,
                                    fontSize = 13.sp,
                                )
                            }
                        }
                    }
                }
            }

            // Playlists List
            if (activeFilter == LibraryFilter.ALL || activeFilter == LibraryFilter.PLAYLISTS) {
                items(uiState.playlists, key = { it.id }) { playlist ->
                    LibraryPlaylistRow(
                        playlist = playlist,
                        coverPaths = playlistCovers[playlist.id].orEmpty(),
                        onClick = { onOpenPlaylist(playlist.id) },
                        onTogglePin = { onTogglePinPlaylist(playlist.id) },
                        onRename = { onRenamePlaylist(playlist) },
                        onDelete = { onDeletePlaylist(playlist.id) },
                    )
                }

                // Inline "Create new playlist" row at the bottom
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onCreatePlaylist)
                            .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(RgPlayerColors.BackgroundElevated),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = RgPlayerColors.EssentialSecondary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "Create playlist",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) RgPlayerColors.BrightAccent else RgPlayerColors.BackgroundElevatedHighlight,
        shape = CircleShape,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            color = if (selected) RgPlayerColors.OnBrightAccent else RgPlayerColors.EssentialBase,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun LibraryPlaylistRow(
    playlist: Playlist,
    coverPaths: List<String?>,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = RgPlayerDimens.LayoutMargin, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistCollageArtwork(
            coverPaths = coverPaths,
            fallbackTitle = playlist.name,
            size = 64.dp,
            cornerRadius = 4.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                color = RgPlayerColors.EssentialBase,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playlist.isPinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pinned",
                        tint = RgPlayerColors.BrightAccent,
                        modifier = Modifier.size(13.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text = "Playlist • ${playlist.trackCount} ${if (playlist.trackCount == 1) "song" else "songs"}",
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Playlist options",
                    tint = RgPlayerColors.EssentialSecondary,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = RgPlayerColors.BackgroundElevated,
            ) {
                DropdownMenuItem(
                    text = { Text(if (playlist.isPinned) "Unpin playlist" else "Pin playlist", color = RgPlayerColors.EssentialBase) },
                    leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = RgPlayerColors.EssentialSecondary) },
                    onClick = {
                        menuExpanded = false
                        onTogglePin()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Rename playlist", color = RgPlayerColors.EssentialBase) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = RgPlayerColors.EssentialSecondary) },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Delete playlist", color = RgPlayerColors.Negative) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = RgPlayerColors.Negative) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun LibraryFolderRow(
    folder: FolderGroup,
    isActivePlayback: Boolean,
    onClick: () -> Unit,
) {
    val coverPaths = remember(folder.tracks) {
        folder.tracks
            .mapNotNull { it.artworkPath?.takeIf { p -> p.isNotBlank() } }
            .distinct()
            .take(4)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (coverPaths.isNotEmpty()) {
            PlaylistCollageArtwork(
                coverPaths = coverPaths,
                fallbackTitle = folder.displayName,
                size = 64.dp,
                cornerRadius = 4.dp,
            )
        } else {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                deriveAtmosphereColor(folder.path),
                                RgPlayerColors.BackgroundElevated,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = RgPlayerColors.BrightAccent,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.displayName,
                color = if (isActivePlayback) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = folder.path,
                color = RgPlayerColors.EssentialSubdued,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildFolderSubtitle(folder.tracks.size, folder.totalDurationMs),
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// ============================================================================
// PLAYLIST DETAIL, FOLDER DETAIL & LOCAL FILES DETAIL SCREENS
// ============================================================================

@Composable
private fun FolderDetailScreen(
    folder: FolderGroup,
    uiState: RgPlayerUiState,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    onPlayFolder: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
    onBatchFixFolderTags: () -> Unit,
    onCreatePlaylistFromFolder: () -> Unit,
) {
    var filterQuery by remember(folder.path) { mutableStateOf("") }
    val trimmedQuery = filterQuery.trim()
    val filteredTracks = remember(folder.tracks, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            folder.tracks
        } else {
            folder.tracks.filter { t ->
                t.title.contains(trimmedQuery, ignoreCase = true) ||
                    t.artist.contains(trimmedQuery, ignoreCase = true) ||
                    t.album.contains(trimmedQuery, ignoreCase = true) ||
                    t.fileName.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }
    val coverPaths = remember(folder.tracks) {
        folder.tracks
            .mapNotNull { it.artworkPath?.takeIf { p -> p.isNotBlank() } }
            .distinct()
            .take(4)
    }
    val isThisFolderActive = uiState.queueState.context?.type == PlaybackContextType.FOLDER &&
        uiState.queueState.context?.id == folder.path
    val isThisFolderPlaying = isThisFolderActive && uiState.playbackState.isPlaying
    val headerAccent = remember(folder.path) { deriveAtmosphereColor(folder.path) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundBase),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        // Gradient Folder Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                headerAccent,
                                headerAccent.copy(alpha = 0.45f),
                                RgPlayerColors.BackgroundBase,
                            ),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = RgPlayerColors.EssentialBase,
                        )
                    }
                    IconButton(onClick = onBatchFixFolderTags) {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = "Fix Tags",
                            tint = RgPlayerColors.EssentialBase,
                        )
                    }
                }

                // "Find in folder" Search Bar
                Surface(
                    color = RgPlayerColors.BackgroundTintedBase,
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 6.dp)
                        .height(38.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = RgPlayerColors.EssentialBase.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (filterQuery.isEmpty()) {
                                Text(
                                    text = "Find in folder",
                                    color = RgPlayerColors.EssentialBase.copy(alpha = 0.72f),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                            BasicTextField(
                                value = filterQuery,
                                onValueChange = { filterQuery = it },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = RgPlayerColors.EssentialBase,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(RgPlayerColors.BrightAccent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (filterQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { filterQuery = "" },
                                modifier = Modifier.size(26.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear",
                                    tint = RgPlayerColors.EssentialBase,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Centered 200dp Square Artwork
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (coverPaths.isNotEmpty()) {
                        Box(
                            modifier = Modifier.shadow(elevation = 20.dp, shape = RoundedCornerShape(8.dp)),
                        ) {
                            PlaylistCollageArtwork(
                                coverPaths = coverPaths,
                                fallbackTitle = folder.displayName,
                                size = 200.dp,
                                cornerRadius = 8.dp,
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(200.dp)
                                .shadow(elevation = 20.dp, shape = RoundedCornerShape(8.dp))
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(headerAccent, RgPlayerColors.BackgroundElevated),
                                    ),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(86.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Folder Title, Relative Path, Song Count & Duration
                Column(modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin)) {
                    Text(
                        text = folder.displayName,
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = folder.path,
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = buildFolderSubtitle(folder.tracks.size, folder.totalDurationMs),
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 13.sp,
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Action Row: "As Playlist" + "Fix Tags" on left, Shuffle + 52dp PlayerPlayButton on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = RgPlayerDimens.LayoutMargin),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        OutlinedButton(
                            onClick = onCreatePlaylistFromFolder,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, RgPlayerColors.BrightAccent.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = "Save as Playlist",
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "As Playlist",
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        IconButton(onClick = onBatchFixFolderTags) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "Fix Tags",
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ShuffleToggleIconButton(
                            enabled = uiState.queueState.shuffleEnabled,
                            onClick = onToggleShuffle,
                        )
                        Spacer(Modifier.width(10.dp))
                        PlayerPlayButton(
                            isPlaying = isThisFolderPlaying,
                            onClick = {
                                if (isThisFolderActive) {
                                    onTogglePlayPause()
                                } else {
                                    onPlayFolder(uiState.queueState.shuffleEnabled)
                                }
                            },
                            size = RgPlayerDimens.PlayButtonLarge,
                        )
                    }
                }
            }
        }

        if (filteredTracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (trimmedQuery.isNotEmpty()) {
                            "No songs match \"$trimmedQuery\""
                        } else {
                            "This folder has no songs"
                        },
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            items(filteredTracks, key = { "folder_${folder.path}_${it.id}" }) { track ->
                SwipeableTrackRow(
                    track = track,
                    isPlaying = uiState.playbackState.isPlaying,
                    isCurrentTrack = uiState.queueState.currentTrack?.id == track.id,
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

@Composable
private fun PlaylistDetailScreen(
    playlist: Playlist,
    entries: List<com.rgplayer.shared.model.PlaylistTrackEntry>,
    coverPaths: List<String?>,
    uiState: RgPlayerUiState,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    onPlayPlaylist: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
    onRemoveFromPlaylist: (Track) -> Unit,
    onReorderTrack: (Int, Int) -> Unit,
    onChangeSort: (PlaylistSortOrder, SortDirection) -> Unit,
    onTogglePin: () -> Unit,
    onRename: () -> Unit,
    onOpenBatchMetadataFixer: () -> Unit,
    onDelete: () -> Unit,
) {
    var filterQuery by remember(playlist.id) { mutableStateOf("") }
    var showSortDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val trimmedQuery = filterQuery.trim()
    val filteredEntries = remember(entries, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            entries
        } else {
            entries.filter { entry ->
                val t = entry.track
                t.title.contains(trimmedQuery, ignoreCase = true) ||
                    t.artist.contains(trimmedQuery, ignoreCase = true) ||
                    t.album.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }

    val isThisPlaylistActive = uiState.queueState.context?.type == PlaybackContextType.PLAYLIST &&
        uiState.queueState.context?.id == playlist.id
    val isThisPlaylistPlaying = isThisPlaylistActive && uiState.playbackState.isPlaying
    val headerAccent = remember(playlist.name) { deriveAtmosphereColor(playlist.name) }
    val showCustomReorder = playlist.sortOrder == PlaylistSortOrder.CUSTOM && trimmedQuery.isEmpty()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundBase),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        // Dynamic Dark-Gradient Playlist Header
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                headerAccent,
                                headerAccent.copy(alpha = 0.45f),
                                RgPlayerColors.BackgroundBase,
                            ),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(bottom = 12.dp),
            ) {
                // Top nav bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = RgPlayerColors.EssentialBase,
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Playlist menu",
                                tint = RgPlayerColors.EssentialBase,
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            containerColor = RgPlayerColors.BackgroundElevated,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Rename & edit details", color = RgPlayerColors.EssentialBase) },
                                leadingIcon = { Icon(Icons.Rounded.Edit, null, tint = RgPlayerColors.EssentialSecondary) },
                                onClick = {
                                    showOverflowMenu = false
                                    onRename()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(if (playlist.isPinned) "Unpin playlist" else "Pin playlist", color = RgPlayerColors.EssentialBase) },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, null, tint = RgPlayerColors.EssentialSecondary) },
                                onClick = {
                                    showOverflowMenu = false
                                    onTogglePin()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Batch fix tags & cover art", color = RgPlayerColors.EssentialBase) },
                                leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null, tint = RgPlayerColors.EssentialSecondary) },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenBatchMetadataFixer()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete playlist", color = RgPlayerColors.Negative) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = RgPlayerColors.Negative) },
                                onClick = {
                                    showOverflowMenu = false
                                    onDelete()
                                },
                            )
                        }
                    }
                }

                // In-playlist Search Bar + Sort Pill
                InCollectionSearchAndSortRow(
                    placeholder = "Find in playlist",
                    query = filterQuery,
                    onQueryChange = { filterQuery = it },
                    onSortClick = { showSortDialog = true },
                    modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 6.dp),
                )

                Spacer(Modifier.height(14.dp))

                // Centered 200dp Square Collage Cover Art
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .shadow(elevation = 20.dp, shape = RoundedCornerShape(8.dp)),
                    ) {
                        PlaylistCollageArtwork(
                            coverPaths = coverPaths,
                            fallbackTitle = playlist.name,
                            size = 200.dp,
                            cornerRadius = 8.dp,
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Playlist Title, Description, Track Count & Duration
                Column(modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin)) {
                    Text(
                        text = playlist.name,
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (playlist.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = playlist.description,
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val totalDuration = entries.sumOf { it.track.durationMs }.takeIf { it > 0L } ?: playlist.totalDurationMs
                    Text(
                        text = buildCollectionSubtitle(
                            trackCount = entries.size.takeIf { it > 0 } ?: playlist.trackCount,
                            totalDurationMs = totalDuration,
                            sortOrder = playlist.sortOrder,
                        ),
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 13.sp,
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Action Row: Pin / Rename on left, Shuffle + 52dp PlayerPlayButton on right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = RgPlayerDimens.LayoutMargin),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onTogglePin) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = if (playlist.isPinned) "Unpin" else "Pin",
                                tint = if (playlist.isPinned) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                            )
                        }
                        IconButton(onClick = onRename) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit playlist",
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        }
                        IconButton(onClick = onOpenBatchMetadataFixer) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "Batch Fix Tags",
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ShuffleToggleIconButton(
                            enabled = uiState.queueState.shuffleEnabled,
                            onClick = onToggleShuffle,
                        )
                        Spacer(Modifier.width(10.dp))
                        PlayerPlayButton(
                            isPlaying = isThisPlaylistPlaying,
                            onClick = {
                                if (isThisPlaylistActive) {
                                    onTogglePlayPause()
                                } else {
                                    onPlayPlaylist(uiState.queueState.shuffleEnabled)
                                }
                            },
                            size = RgPlayerDimens.PlayButtonLarge,
                        )
                    }
                }
            }
        }

        // Tracks List
        if (filteredEntries.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (trimmedQuery.isNotEmpty()) {
                            "No songs match \"$trimmedQuery\""
                        } else {
                            "This playlist is empty"
                        },
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    if (trimmedQuery.isEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Open Local Files or Search and tap the menu on any song to add it here.",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            itemsIndexed(filteredEntries, key = { _, entry -> "${entry.playlistId}_${entry.trackId}" }) { index, entry ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        SwipeableTrackRow(
                            track = entry.track,
                            isPlaying = uiState.playbackState.isPlaying,
                            isCurrentTrack = uiState.queueState.currentTrack?.id == entry.track.id,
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
                    if (showCustomReorder && filteredEntries.size > 1) {
                        Column(
                            modifier = Modifier.padding(end = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            IconButton(
                                onClick = { if (index > 0) onReorderTrack(index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Move up",
                                    tint = if (index > 0) RgPlayerColors.EssentialSecondary else RgPlayerColors.Divider,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { if (index < filteredEntries.lastIndex) onReorderTrack(index, index + 1) },
                                enabled = index < filteredEntries.lastIndex,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Move down",
                                    tint = if (index < filteredEntries.lastIndex) RgPlayerColors.EssentialSecondary else RgPlayerColors.Divider,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSortDialog) {
        SortOrderDialog(
            currentOrder = playlist.sortOrder,
            currentDirection = playlist.sortDirection,
            onSelect = { order, dir ->
                onChangeSort(order, dir)
                showSortDialog = false
            },
            onDismiss = { showSortDialog = false },
        )
    }
}

@Composable
private fun LocalFilesDetailScreen(
    uiState: RgPlayerUiState,
    bottomContentPadding: androidx.compose.ui.unit.Dp,
    onBack: () -> Unit,
    onPlayAll: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onEditMetadata: (Track) -> Unit,
    onChangeSort: (PlaylistSortOrder, SortDirection) -> Unit,
    onAddFolder: () -> Unit,
    onRescan: () -> Unit,
    onOpenBatchMetadataFixer: () -> Unit,
) {
    var filterQuery by remember { mutableStateOf("") }
    var showSortDialog by remember { mutableStateOf(false) }

    val trimmedQuery = filterQuery.trim()
    val filteredTracks = remember(uiState.allTracks, trimmedQuery) {
        if (trimmedQuery.isEmpty()) {
            uiState.allTracks
        } else {
            uiState.allTracks.filter { t ->
                t.title.contains(trimmedQuery, ignoreCase = true) ||
                    t.artist.contains(trimmedQuery, ignoreCase = true) ||
                    t.album.contains(trimmedQuery, ignoreCase = true) ||
                    t.fileName.contains(trimmedQuery, ignoreCase = true)
            }
        }
    }

    val isLocalFilesActive = uiState.queueState.context?.type == PlaybackContextType.ALL_TRACKS
    val isLocalFilesPlaying = isLocalFilesActive && uiState.playbackState.isPlaying
    val totalDurationMs = remember(uiState.allTracks) { uiState.allTracks.sumOf { it.durationMs } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundBase),
        contentPadding = PaddingValues(bottom = bottomContentPadding),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                RgPlayerColors.LocalFilesAccent,
                                RgPlayerColors.LocalFilesAccent.copy(alpha = 0.45f),
                                RgPlayerColors.BackgroundBase,
                            ),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(bottom = 12.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = RgPlayerColors.EssentialBase,
                        )
                    }
                    Row {
                        IconButton(onClick = onOpenBatchMetadataFixer) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "Batch Fix Tags",
                                tint = RgPlayerColors.EssentialBase,
                            )
                        }
                        IconButton(onClick = onAddFolder) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = "Add folder",
                                tint = RgPlayerColors.EssentialBase,
                            )
                        }
                        IconButton(onClick = onRescan) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Rescan library",
                                tint = RgPlayerColors.EssentialBase,
                            )
                        }
                    }
                }

                InCollectionSearchAndSortRow(
                    placeholder = "Find in Local Files",
                    query = filterQuery,
                    onQueryChange = { filterQuery = it },
                    onSortClick = { showSortDialog = true },
                    modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin, vertical = 6.dp),
                )

                Spacer(Modifier.height(14.dp))

                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(200.dp)
                            .shadow(elevation = 20.dp, shape = RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF28468B), RgPlayerColors.LocalFilesAccent),
                                ),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(86.dp),
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))

                Column(modifier = Modifier.padding(horizontal = RgPlayerDimens.LayoutMargin)) {
                    Text(
                        text = "Local Files",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = buildCollectionSubtitle(
                            trackCount = uiState.allTracks.size,
                            totalDurationMs = totalDurationMs,
                            sortOrder = uiState.allTracksSortOrder,
                        ),
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 13.sp,
                    )
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = RgPlayerDimens.LayoutMargin),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${uiState.libraryRoots.size} ${if (uiState.libraryRoots.size == 1) "folder" else "folders"} linked",
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 12.sp,
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ShuffleToggleIconButton(
                            enabled = uiState.queueState.shuffleEnabled,
                            onClick = onToggleShuffle,
                        )
                        Spacer(Modifier.width(10.dp))
                        PlayerPlayButton(
                            isPlaying = isLocalFilesPlaying,
                            onClick = {
                                if (isLocalFilesActive) {
                                    onTogglePlayPause()
                                } else {
                                    onPlayAll(uiState.queueState.shuffleEnabled)
                                }
                            },
                            size = RgPlayerDimens.PlayButtonLarge,
                        )
                    }
                }
            }
        }

        if (filteredTracks.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (trimmedQuery.isNotEmpty()) {
                            "No tracks match \"$trimmedQuery\""
                        } else {
                            "No local audio files scanned yet"
                        },
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                    )
                    if (trimmedQuery.isEmpty()) {
                        Spacer(Modifier.height(14.dp))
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
            items(filteredTracks, key = { it.id }) { track ->
                SwipeableTrackRow(
                    track = track,
                    isPlaying = uiState.playbackState.isPlaying,
                    isCurrentTrack = uiState.queueState.currentTrack?.id == track.id,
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

    if (showSortDialog) {
        SortOrderDialog(
            currentOrder = uiState.allTracksSortOrder,
            currentDirection = uiState.allTracksSortDirection,
            onSelect = { order, dir ->
                onChangeSort(order, dir)
                showSortDialog = false
            },
            onDismiss = { showSortDialog = false },
        )
    }
}

@Composable
private fun InCollectionSearchAndSortRow(
    placeholder: String,
    query: String,
    onQueryChange: (String) -> Unit,
    onSortClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Surface(
            color = RgPlayerColors.BackgroundTintedBase,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .weight(1f)
                .height(38.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = RgPlayerColors.EssentialBase.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = RgPlayerColors.EssentialBase.copy(alpha = 0.72f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        cursorBrush = SolidColor(RgPlayerColors.BrightAccent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(26.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                            tint = RgPlayerColors.EssentialBase,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        Surface(
            color = RgPlayerColors.BackgroundTintedBase,
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .height(38.dp)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onSortClick),
        ) {
            Box(
                modifier = Modifier.padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Sort",
                    color = RgPlayerColors.EssentialBase,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ============================================================================
// FLOATING MINI-PLAYER BAR & BOTTOM NAVIGATION BAR
// ============================================================================

@Composable
private fun FloatingMiniPlayerBar(
    track: Track,
    playbackStateFlow: StateFlow<PlaybackState>,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val livePlayback by playbackStateFlow.collectAsState()
    val isPlaying = livePlayback.isPlaying
    val durationMs = livePlayback.durationMs.takeIf { it > 0L } ?: track.durationMs
    val progress = if (durationMs > 0L) (livePlayback.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Surface(
        color = RgPlayerColors.MiniPlayerSurface,
        shape = RoundedCornerShape(RgPlayerDimens.MiniPlayerCornerRadius),
        shadowElevation = 6.dp,
        modifier = modifier
            .height(RgPlayerDimens.MiniPlayerHeight)
            .clip(RoundedCornerShape(RgPlayerDimens.MiniPlayerCornerRadius))
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TrackArtwork(
                    artworkPath = track.artworkPath,
                    title = track.title,
                    size = RgPlayerDimens.MiniPlayerCoverSize,
                    cornerRadius = RgPlayerDimens.CoverCornerRadius,
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = livePlayback.errorMessage ?: track.artist,
                        color = if (livePlayback.errorMessage != null) RgPlayerColors.Negative else RgPlayerColors.EssentialSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (livePlayback.errorMessage != null) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = RgPlayerColors.EssentialBase,
                        modifier = Modifier.size(26.dp),
                    )
                }
                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        tint = RgPlayerColors.EssentialBase,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            // 2dp Hairline Progress Bar Along Bottom Edge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp)
                    .height(2.dp)
                    .background(Color(0x33FFFFFF)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(if (isPlaying) RgPlayerColors.EssentialBase else RgPlayerColors.BrightAccent),
                )
            }
        }
    }
}

@Composable
private fun PlayerBottomNavigationBar(
    activeTab: MobileTab,
    onSelectTab: (MobileTab) -> Unit,
    onCreateClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(60.dp)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayerNavItem(
            label = MobileTab.HOME.label,
            icon = if (activeTab == MobileTab.HOME) Icons.Filled.Home else Icons.Outlined.Home,
            selected = activeTab == MobileTab.HOME,
            onClick = { onSelectTab(MobileTab.HOME) },
            modifier = Modifier.weight(1f),
        )
        PlayerNavItem(
            label = MobileTab.SEARCH.label,
            icon = Icons.Rounded.Search,
            selected = activeTab == MobileTab.SEARCH,
            onClick = { onSelectTab(MobileTab.SEARCH) },
            modifier = Modifier.weight(1f),
        )
        PlayerNavItem(
            label = MobileTab.LIBRARY.label,
            icon = if (activeTab == MobileTab.LIBRARY) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic,
            selected = activeTab == MobileTab.LIBRARY,
            onClick = { onSelectTab(MobileTab.LIBRARY) },
            modifier = Modifier.weight(1f),
        )
        PlayerNavItem(
            label = "Create",
            icon = Icons.Rounded.Add,
            selected = false,
            onClick = onCreateClick,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PlayerNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val isPressed by interaction.collectIsPressedAsState()
    val tint by animateColorAsState(
        targetValue = if (selected) RgPlayerColors.EssentialBase else RgPlayerColors.EssentialSecondary,
        animationSpec = tween(150),
        label = "navTint",
    )
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.88f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "navScale",
    )
    Column(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(8.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

// ============================================================================
// FULL-SCREEN NOW PLAYING SHEET (MOBILE)
// ============================================================================

@Composable
private fun NowPlayingFullScreenSheet(
    track: Track,
    uiState: RgPlayerUiState,
    playbackStateFlow: StateFlow<PlaybackState>,
    isInPlaylist: Boolean,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onRetryPlayback: () -> Unit,
    onPickMusicFolder: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenMetadataFixer: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSpeedDialog: () -> Unit,
    onFetchLyrics: (Boolean) -> Unit,
    onSaveManualLyrics: (String?, String?) -> Unit,
) {
    val livePlayback by playbackStateFlow.collectAsState()
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    var lyricsExpanded by remember { mutableStateOf(false) }
    var showRemainingTime by remember { mutableStateOf(true) }

    val durationMs = (livePlayback.durationMs.takeIf { it > 0L } ?: track.durationMs).coerceAtLeast(1L)
    var isDraggingSlider by remember(track.id) { mutableStateOf(false) }
    var sliderDragFraction by remember(track.id) { mutableFloatStateOf(0f) }

    val liveFraction = (livePlayback.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val displayFraction = if (isDraggingSlider) sliderDragFraction else liveFraction
    val displayPositionMs = (displayFraction * durationMs).toLong().coerceIn(0L, durationMs)
    val remainingMs = (durationMs - displayPositionMs).coerceAtLeast(0L)

    val topAtmosphere = remember(track.id, track.album) {
        deriveAtmosphereColor(track.album.ifBlank { track.title })
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to topAtmosphere,
                        0.45f to Color(0xFF161616),
                        1.0f to RgPlayerColors.AppFrameBase,
                    ),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 22.dp),
    ) {
        // Header: Close chevron + PLAYING FROM context + Metadata Fixer icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Close Now Playing",
                    tint = RgPlayerColors.EssentialBase,
                    modifier = Modifier.size(30.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "PLAYING FROM",
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = uiState.queueState.context?.title ?: "Local Files",
                    color = RgPlayerColors.EssentialBase,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onOpenMetadataFixer) {
                Icon(
                    imageVector = Icons.Rounded.AutoFixHigh,
                    contentDescription = "Edit track metadata",
                    tint = if (!track.metadataVerified) RgPlayerColors.Warning else RgPlayerColors.EssentialBase,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Large Centered Square Album Artwork (up to 320dp, 8dp radius)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            val artSize = minOf(maxWidth, 320.dp)
            Box(
                modifier = Modifier
                    .size(artSize)
                    .shadow(elevation = 24.dp, shape = RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                TrackArtwork(
                    artworkPath = track.artworkPath,
                    title = track.title,
                    size = artSize,
                    cornerRadius = 8.dp,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // Track Title + Artist + Add to Playlist (+) & Fix Tags Quick Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    color = RgPlayerColors.EssentialBase,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (track.album.isNotBlank()) "${track.artist} • ${track.album}" else track.artist,
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = onAddToPlaylist) {
                Icon(
                    imageVector = if (isInPlaylist) Icons.Rounded.CheckCircle else Icons.Rounded.AddCircleOutline,
                    contentDescription = "Add to playlist",
                    tint = if (isInPlaylist) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        // Visible Playback Error Banner with Retry / Skip / Reconnect Folder actions
        val playbackError = livePlayback.errorMessage ?: uiState.playbackState.errorMessage
        if (!playbackError.isNullOrBlank()) {
            Surface(
                color = RgPlayerColors.Negative.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, RgPlayerColors.Negative.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Playback error",
                        color = RgPlayerColors.Negative,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = playbackError,
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Button(
                            onClick = onRetryPlayback,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.BrightAccent,
                                contentColor = RgPlayerColors.OnBrightAccent,
                            ),
                        ) {
                            Text("Retry", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onSkipNext,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RgPlayerColors.EssentialBase),
                        ) {
                            Text("Skip", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = onPickMusicFolder,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            border = BorderStroke(1.dp, RgPlayerColors.EssentialSubdued),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RgPlayerColors.EssentialBase),
                        ) {
                            Text("Add Folder", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Seekbar + Elapsed / Remaining Timestamps
        PlayerSlimSlider(
            value = displayFraction,
            onValueChange = { fraction ->
                isDraggingSlider = true
                sliderDragFraction = fraction
            },
            onValueChangeFinished = {
                val targetMs = (sliderDragFraction * durationMs).toLong().coerceIn(0L, durationMs)
                isDraggingSlider = false
                onSeekTo(targetMs)
            },
            alwaysShowThumb = true,
            touchHeight = 40.dp,
            contentDescription = "Seek playback position",
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDurationMs(displayPositionMs),
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
            )
            Text(
                text = if (showRemainingTime) "-${formatDurationMs(remainingMs)}" else formatDurationMs(durationMs),
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { showRemainingTime = !showRemainingTime }
                    .padding(horizontal = 2.dp),
            )
        }

        Spacer(Modifier.height(14.dp))

        // Transport Controls: Shuffle / Prev / Big White Circle Play-Pause / Next / Repeat
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ShuffleToggleIconButton(
                enabled = uiState.queueState.shuffleEnabled,
                onClick = onToggleShuffle,
            )
            IconButton(
                onClick = onSkipPrevious,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous",
                    tint = RgPlayerColors.EssentialBase,
                    modifier = Modifier.size(36.dp),
                )
            }
            Surface(
                onClick = onTogglePlayPause,
                shape = CircleShape,
                color = RgPlayerColors.EssentialBase,
                modifier = Modifier.size(64.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (uiState.playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (uiState.playbackState.isPlaying) "Pause" else "Play",
                        tint = RgPlayerColors.AppFrameBase,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }
            IconButton(
                onClick = onSkipNext,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next",
                    tint = RgPlayerColors.EssentialBase,
                    modifier = Modifier.size(36.dp),
                )
            }
            RepeatToggleIconButton(
                mode = uiState.queueState.repeatMode,
                onClick = onCycleRepeat,
            )
        }

        Spacer(Modifier.height(22.dp))

        // Bottom Actions Row: Lyrics / Queue / Fix Tags
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NowPlayingActionPill(
                icon = Icons.Rounded.Lyrics,
                label = "Lyrics",
                highlighted = lyricsExpanded,
                onClick = {
                    lyricsExpanded = !lyricsExpanded
                    if (lyricsExpanded) {
                        coroutineScope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
                    }
                },
            )
            NowPlayingActionPill(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = if (uiState.queueState.userQueue.isNotEmpty()) {
                    "Queue (${uiState.queueState.userQueue.size})"
                } else {
                    "Queue"
                },
                highlighted = uiState.queueState.userQueue.isNotEmpty(),
                onClick = onOpenQueue,
            )
            NowPlayingActionPill(
                icon = Icons.Rounded.Speed,
                label = formatPlaybackSpeed(uiState.playbackSpeed),
                highlighted = abs(uiState.playbackSpeed - 1.0f) >= 0.02f,
                onClick = onOpenSpeedDialog,
            )
            NowPlayingActionPill(
                icon = Icons.Rounded.AutoFixHigh,
                label = "Fix Tags",
                highlighted = !track.metadataVerified,
                highlightColor = RgPlayerColors.Warning,
                onClick = onOpenMetadataFixer,
            )
        }

        Spacer(Modifier.height(22.dp))

        // Inline Expandable Synced Lyrics Card
        Surface(
            color = RgPlayerColors.LyricsCardDefault,
            shape = RoundedCornerShape(RgPlayerDimens.SheetCornerRadius),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { lyricsExpanded = !lyricsExpanded }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Lyrics",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Surface(
                        color = Color(0x33000000),
                        shape = CircleShape,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (lyricsExpanded) "Collapse" else "Expand",
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                imageVector = if (lyricsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = RgPlayerColors.EssentialBase,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (lyricsExpanded) 380.dp else 210.dp, max = if (lyricsExpanded) 520.dp else 240.dp)
                        .padding(horizontal = 8.dp)
                        .padding(bottom = 12.dp),
                ) {
                    SyncedLyricsContent(
                        track = track,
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
            }
        }
    }
}

@Composable
private fun NowPlayingActionPill(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    highlightColor: Color = RgPlayerColors.BrightAccent,
    onClick: () -> Unit,
) {
    val tint = if (highlighted) highlightColor else RgPlayerColors.EssentialSecondary
    Surface(
        color = RgPlayerColors.BackgroundTintedBase,
        shape = CircleShape,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = if (highlighted) RgPlayerColors.EssentialBase else RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

// ============================================================================
// SHARED INTERNAL UI HELPERS
// ============================================================================

@Composable
private fun SyncHeaderActionButton(
    isConnected: Boolean,
    isSyncing: Boolean,
    onClick: () -> Unit,
) {
    Box(contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = Icons.Rounded.CloudSync,
                contentDescription = "Sync and Library Settings",
                tint = if (isSyncing) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                modifier = Modifier.size(24.dp),
            )
        }
        if (isConnected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 10.dp, end = 10.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(RgPlayerColors.BrightAccent),
            )
        }
    }
}

@Composable
private fun ShuffleToggleIconButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Shuffle",
                tint = if (enabled) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                modifier = Modifier.size(24.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(if (enabled) RgPlayerColors.BrightAccent else Color.Transparent),
        )
    }
}

@Composable
private fun RepeatToggleIconButton(
    mode: RepeatMode,
    onClick: () -> Unit,
) {
    val active = mode != RepeatMode.OFF
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = if (mode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDescription = "Repeat mode",
                tint = if (active) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                modifier = Modifier.size(24.dp),
            )
        }
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(if (active) RgPlayerColors.BrightAccent else Color.Transparent),
        )
    }
}

@Composable
private fun ScanProgressCard(
    scanned: Int,
    total: Int,
    currentFile: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = RgPlayerColors.BackgroundElevated,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Scanning local library…",
                    color = RgPlayerColors.EssentialBase,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (total > 0) {
                    Text(
                        text = "$scanned / $total",
                        color = RgPlayerColors.BrightAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { (scanned.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    color = RgPlayerColors.BrightAccent,
                    trackColor = RgPlayerColors.Divider,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                )
            } else {
                LinearProgressIndicator(
                    color = RgPlayerColors.BrightAccent,
                    trackColor = RgPlayerColors.Divider,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                )
            }
            if (currentFile.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = currentFile,
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = title,
        color = RgPlayerColors.EssentialBase,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier,
    )
}

private fun timeOfDayGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
}

private fun deriveAtmosphereColor(seed: String): Color {
    val palette = listOf(
        Color(0xFF1F4E5F),
        Color(0xFF5A2A3B),
        Color(0xFF2C3E50),
        Color(0xFF1E4D3B),
        Color(0xFF4A355C),
        Color(0xFF5C3D2E),
        Color(0xFF1E3264),
    )
    return palette[abs(seed.hashCode()) % palette.size]
}

private fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}

private fun buildFolderSubtitle(
    trackCount: Int,
    totalDurationMs: Long,
): String {
    val songLabel = if (trackCount == 1) "1 song" else "$trackCount songs"
    val totalMinutes = (totalDurationMs / 60_000L).coerceAtLeast(0L)
    val durationLabel = when {
        totalMinutes >= 60L -> {
            val hrs = totalMinutes / 60L
            val mins = totalMinutes % 60L
            if (mins > 0L) "$hrs hr $mins min" else "$hrs hr"
        }
        totalMinutes > 0L -> "$totalMinutes min"
        else -> formatDurationMs(totalDurationMs)
    }
    return "$songLabel • $durationLabel"
}

private fun buildCollectionSubtitle(
    trackCount: Int,
    totalDurationMs: Long,
    sortOrder: PlaylistSortOrder,
): String {
    val songLabel = if (trackCount == 1) "1 song" else "$trackCount songs"
    val totalMinutes = (totalDurationMs / 60_000L).coerceAtLeast(0L)
    val durationLabel = when {
        totalMinutes >= 60L -> {
            val hrs = totalMinutes / 60L
            val mins = totalMinutes % 60L
            if (mins > 0L) "${hrs} hr ${mins} min" else "${hrs} hr"
        }
        totalMinutes > 0L -> "$totalMinutes min"
        else -> null
    }
    return buildString {
        append(songLabel)
        if (durationLabel != null) {
            append(" • ")
            append(durationLabel)
        }
        append(" • ")
        append(sortOrder.label)
    }
}

// ============================================================================
// TOP-LEFT PROFILE AVATAR, SIDE DRAWER & ANDROID SETTINGS SHEET
// ============================================================================

@Composable
private fun ProfileAvatarButton(
    profile: UserProfile,
    onClick: () -> Unit,
) {
    UserProfileAvatar(
        profile = profile,
        size = 34.dp,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Image(
            painter = painterResource(R.drawable.rg_player_logo_transparent),
            contentDescription = "Open profile & settings",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun ProfileDrawerContent(
    uiState: RgPlayerUiState,
    hasAudioPermission: Boolean,
    hasNotificationPermission: Boolean,
    onOpenProfile: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBatchFixer: () -> Unit,
    onRescanLibrary: () -> Unit,
    onToggleAccent: () -> Unit,
) {
    val accountEmail = uiState.syncStatus.accountEmail?.takeIf { it.isNotBlank() }
    val profile = uiState.userProfile
    val displayTitle = profile.displayName.ifBlank { accountEmail ?: "RG Player Local Profile" }
    val missingPerms = (!hasAudioPermission || !hasNotificationPermission)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Profile Header (shows custom synced avatar + display name; tap to edit profile)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenProfile)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UserProfileAvatar(
                profile = profile,
                size = 48.dp,
            ) {
                Image(
                    painter = painterResource(R.drawable.rg_player_logo_transparent),
                    contentDescription = "RG Player",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayTitle,
                    color = RgPlayerColors.EssentialBase,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = when {
                        profile.bio.isNotBlank() -> profile.bio
                        accountEmail != null -> "Google Drive synced • Tap to edit profile"
                        else -> "${uiState.allTracks.size} songs • ${uiState.playlists.size} playlists"
                    },
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Edit profile",
                tint = RgPlayerColors.EssentialSecondary,
                modifier = Modifier.size(18.dp),
            )
        }

        HorizontalDivider(color = RgPlayerColors.Divider)
        Spacer(Modifier.height(8.dp))

        DrawerMenuItem(
            icon = Icons.Rounded.Person,
            title = "Edit Profile",
            subtitle = "Customize display name & avatar (syncs with Drive)",
            onClick = onOpenProfile,
        )

        DrawerMenuItem(
            icon = Icons.Rounded.CloudSync,
            title = "Sync & Cloud Backup",
            subtitle = accountEmail ?: "Google Drive & local .rgplayer transfer",
            badgeText = if (accountEmail != null) "Connected" else null,
            onClick = onOpenSync,
        )

        DrawerMenuItem(
            icon = Icons.Rounded.AutoFixHigh,
            title = "Batch Fix Tags & Covers",
            subtitle = "Bulk confidence-checked tags & link cleaner",
            onClick = onOpenBatchFixer,
        )

        DrawerMenuItem(
            icon = Icons.Rounded.Refresh,
            title = "Rescan Local Library",
            subtitle = "${uiState.libraryRoots.size} music folders configured",
            onClick = onRescanLibrary,
        )

        DrawerMenuItem(
            icon = Icons.Rounded.Settings,
            title = "Settings and privacy",
            subtitle = "Notifications, lock screen, permissions & theme",
            badgeText = if (missingPerms) "Action" else null,
            badgeWarning = missingPerms,
            onClick = onOpenSettings,
        )

        Spacer(Modifier.weight(1f))
        HorizontalDivider(color = RgPlayerColors.Divider)

        // Quick Theme Switcher Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleAccent)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(RgPlayerColors.BrightAccent),
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = uiState.accentTheme.label,
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Tap to switch RG Blue ↔ Emerald Green",
                        color = RgPlayerColors.EssentialSubdued,
                        fontSize = 11.sp,
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = "Switch accent",
                tint = RgPlayerColors.BrightAccent,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun DrawerMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String? = null,
    badgeWarning: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RgPlayerColors.EssentialBase,
            modifier = Modifier.size(23.dp),
        )
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = RgPlayerColors.EssentialBase,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (badgeText != null) {
            Surface(
                shape = CircleShape,
                color = if (badgeWarning) Color(0x33FFA42B) else RgPlayerColors.BrightAccent.copy(alpha = 0.18f),
            ) {
                Text(
                    text = badgeText,
                    color = if (badgeWarning) Color(0xFFFFA42B) else RgPlayerColors.BrightAccent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
    }
}

private fun detectAndroidUpdatePlatform(): UpdatePlatform {
    val abis = Build.SUPPORTED_ABIS.orEmpty().map { it.lowercase() }
    return when {
        "arm64-v8a" in abis -> UpdatePlatform.ANDROID_ARM64
        "armeabi-v7a" in abis -> UpdatePlatform.ANDROID_ARMV7
        else -> UpdatePlatform.ANDROID_UNIVERSAL
    }
}

@Composable
private fun AndroidSettingsSheetContent(
    uiState: RgPlayerUiState,
    hasAudioPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasBluetoothPermission: Boolean,
    watermarkedCount: Int,
    onSelectAccentTheme: (AccentTheme) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onSelectResumeBehavior: (ContextResumeBehavior) -> Unit,
    onOpenProfile: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onOpenAppSystemSettings: () -> Unit,
    onReviewPermissions: () -> Unit,
    onPickMusicFolder: () -> Unit,
    onAddMediaStore: () -> Unit,
    onRescanLibrary: () -> Unit,
    onToggleSmartAutoplay: () -> Unit,
    onAnalyzeAudio: () -> Unit,
    onCleanWatermarks: () -> Unit,
    onOpenBatchFixer: () -> Unit,
    onOpenSyncAndBackup: () -> Unit,
    onCheckUpdates: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundElevated)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Pinned top header with Back button (scrolling content below never closes Settings)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = RgPlayerColors.EssentialBase,
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "Settings",
                color = RgPlayerColors.EssentialBase,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(color = RgPlayerColors.Divider)

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
        // 0. Profile Card (synced with Google Drive)
        item(key = "settings_profile") {
            Column {
                SettingsSectionHeader("Profile")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RgPlayerColors.BackgroundBase,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenProfile),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(14.dp),
                    ) {
                        UserProfileAvatar(
                            profile = uiState.userProfile,
                            size = 44.dp,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.rg_player_logo_transparent),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.userProfile.displayName.ifBlank {
                                    uiState.syncStatus.accountEmail ?: "Set up your profile"
                                },
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = uiState.userProfile.bio.ifBlank {
                                    "Customize name & photo • Syncs with Google Drive"
                                },
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit profile",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        // 1. Appearance / Accent Theme
        item(key = "settings_appearance") {
            Column {
                SettingsSectionHeader("Appearance")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AccentTheme.entries.forEach { theme ->
                        val selected = uiState.accentTheme == theme
                        val swatchColor = if (theme == AccentTheme.RG_BLUE) Color(0xFF1D9BF0) else Color(0xFF1ED760)
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) swatchColor.copy(alpha = 0.16f) else RgPlayerColors.BackgroundBase,
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) swatchColor else RgPlayerColors.Divider,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectAccentTheme(theme) },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor),
                                )
                                Text(
                                    text = if (theme == AccentTheme.RG_BLUE) "Electric Azure" else "Emerald Green",
                                    color = RgPlayerColors.EssentialBase,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Playback Speed & Per-Playlist / Per-Folder Resume
        item(key = "settings_speed_and_resume") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SettingsSectionHeader("Playback Speed & Resume")
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RgPlayerColors.BackgroundBase,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speed,
                                    contentDescription = null,
                                    tint = RgPlayerColors.BrightAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(
                                        text = "Playback Speed",
                                        color = RgPlayerColors.EssentialBase,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "Pitch-preserved • natural voice at any speed",
                                        color = RgPlayerColors.EssentialSecondary,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                            Text(
                                text = formatPlaybackSpeed(uiState.playbackSpeed),
                                color = RgPlayerColors.BrightAccent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        PlaybackSpeedSelectorRow(
                            currentSpeed = uiState.playbackSpeed,
                            onSelectSpeed = onSelectPlaybackSpeed,
                        )
                    }
                }

                ContextResumeSettingsCard(
                    selectedBehavior = uiState.resumeBehavior,
                    onSelectBehavior = onSelectResumeBehavior,
                    containerColor = RgPlayerColors.BackgroundBase,
                )
            }
        }

        // 3. Notifications, Lock Screen & Live Media Pill
        item(key = "settings_notifications") {
            Column {
                SettingsSectionHeader("Notifications, Lock Screen & Live Pill")
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RgPlayerColors.BackgroundBase,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Notifications,
                        contentDescription = null,
                        tint = if (hasNotificationPermission) RgPlayerColors.BrightAccent else Color(0xFFFFA42B),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Playback Notifications",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (hasNotificationPermission) {
                                "Enabled • Active for Lock Screen, Now Bar & Live Pill"
                            } else {
                                "Required on Android 13+ for Lock Screen & Media Pill"
                            },
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    if (!hasNotificationPermission) {
                        Button(
                            onClick = onRequestNotificationPermission,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.BrightAccent,
                                contentColor = RgPlayerColors.OnBrightAccent,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text("Allow", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onOpenNotificationSettings,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text("Channel", fontSize = 12.sp)
                        }
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = RgPlayerColors.EssentialSecondary,
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Media3 MediaSession is configured with public lock-screen visibility, full-res album artwork, seek scrubber, and monochrome status-bar icon for Android 13–16 Media Pill, Samsung OneUI Now Bar, Dynamic Island, and Bluetooth controls.",
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }
        }
            }
        }

        // 4. Storage & Audio Permissions
        item(key = "settings_storage") {
            Column {
                SettingsSectionHeader("Storage & Music Library")
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RgPlayerColors.BackgroundBase,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Storage,
                        contentDescription = null,
                        tint = if (hasAudioPermission) RgPlayerColors.BrightAccent else Color(0xFFFFA42B),
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Audio & Storage Access",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (hasAudioPermission) {
                                "Granted • ${uiState.allTracks.size} tracks indexed locally"
                            } else {
                                "Grant audio permission to scan songs on this phone"
                            },
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    if (!hasAudioPermission) {
                        Button(
                            onClick = onRequestAudioPermission,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.BrightAccent,
                                contentColor = RgPlayerColors.OnBrightAccent,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text("Grant", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = onOpenAppSystemSettings,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text("App Info", fontSize = 12.sp)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onPickMusicFolder,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("Add Folder", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onAddMediaStore,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("Scan Audio", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onRescanLibrary,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text("Rescan", fontSize = 12.sp, maxLines = 1)
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        tint = if (hasBluetoothPermission) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Bluetooth & Connected Devices",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (hasBluetoothPermission) {
                                "Allowed • Seamless headphone & car audio controls"
                            } else {
                                "Optional • Allow for Bluetooth device detection"
                            },
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    if (!hasBluetoothPermission) {
                        OutlinedButton(
                            onClick = onRequestBluetoothPermission,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text("Allow", fontSize = 12.sp)
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Allowed",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                OutlinedButton(
                    onClick = onReviewPermissions,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Review Permission Setup", fontSize = 12.sp)
                }
            }
        }
            }
        }

        // 5. Playback & Local Smart Radio
        item(key = "settings_smart_radio") {
            Column {
                SettingsSectionHeader("Local Smart Radio")
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RgPlayerColors.BackgroundBase,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = RgPlayerColors.BrightAccent,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Smart Autoplay",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Queue matching songs offline using BPM, key & genre",
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 12.sp,
                        )
                    }
                    Switch(
                        checked = uiState.smartAutoplayEnabled,
                        onCheckedChange = { onToggleSmartAutoplay() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = RgPlayerColors.OnBrightAccent,
                            checkedTrackColor = RgPlayerColors.BrightAccent,
                        ),
                    )
                }

                OutlinedButton(
                    onClick = onAnalyzeAudio,
                    enabled = !uiState.isAnalyzingAudio,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (uiState.isAnalyzingAudio) "Analyzing BPM & Energy…" else "Analyze Local BPM & Vibe",
                        fontSize = 12.sp,
                    )
                }
            }
        }
            }
        }

        // 6. Metadata Hygiene & Sync Shortcuts
        item(key = "settings_tags_sync") {
            Column {
                SettingsSectionHeader("Tags & Cloud Sync")
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RgPlayerColors.BackgroundBase,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                SettingsNavRow(
                    icon = Icons.Rounded.CleaningServices,
                    title = "Clean Website Links from Tags",
                    subtitle = if (watermarkedCount > 0) {
                        "$watermarkedCount tracks contain site URLs or watermarks"
                    } else {
                        "No website watermarks detected"
                    },
                    onClick = onCleanWatermarks,
                )
                HorizontalDivider(color = RgPlayerColors.Divider)
                SettingsNavRow(
                    icon = Icons.Rounded.AutoFixHigh,
                    title = "Batch Fix Tags & Covers",
                    subtitle = "Manual-approval lookup with confidence guardrails",
                    onClick = onOpenBatchFixer,
                )
                HorizontalDivider(color = RgPlayerColors.Divider)
                SettingsNavRow(
                    icon = Icons.Rounded.CloudSync,
                    title = "Sync & Portable Backup",
                    subtitle = uiState.syncStatus.accountEmail ?: "Google Drive OAuth2 & .rgplayer Export/Import",
                    onClick = onOpenSyncAndBackup,
                )
            }
        }
            }
        }

        // 7. About RG Player (Creator & GitHub Repository)
        item(key = "settings_about") {
            Column {
                SettingsSectionHeader("About")
        val uriHandler = LocalUriHandler.current
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = RgPlayerColors.BackgroundBase,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Image(
                        painter = painterResource(R.drawable.rg_player_logo_transparent),
                        contentDescription = RgPlayerAppInfo.APP_NAME,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(38.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${RgPlayerAppInfo.APP_NAME} v${RgPlayerAppInfo.VERSION_NAME}",
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = RgPlayerAppInfo.TAGLINE,
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Creator: @${RgPlayerAppInfo.GITHUB_OWNER}",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "GitHub Profile",
                        color = RgPlayerColors.BrightAccent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { runCatching { uriHandler.openUri(RgPlayerAppInfo.GITHUB_PROFILE_URL) } }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                val updateState = uiState.updateCheckState
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = onCheckUpdates,
                        enabled = updateState.status != UpdateCheckStatus.CHECKING,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        if (updateState.status == UpdateCheckStatus.CHECKING) {
                            CircularProgressIndicator(
                                color = RgPlayerColors.BrightAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Checking…", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Check Updates", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = { runCatching { uriHandler.openUri(RgPlayerAppInfo.GITHUB_REPO_URL) } },
                        shape = CircleShape,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("Repository", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }

                when (updateState.status) {
                    UpdateCheckStatus.UP_TO_DATE -> {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RgPlayerColors.BrightAccent.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "You're up to date (v${updateState.currentVersion}).",
                                color = RgPlayerColors.BrightAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                    UpdateCheckStatus.UPDATE_AVAILABLE -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RgPlayerColors.BrightAccent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, RgPlayerColors.BrightAccent.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "New version available: v${updateState.latestVersion}",
                                    color = RgPlayerColors.EssentialBase,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                if (updateState.releaseNotes.isNotBlank()) {
                                    Text(
                                        text = updateState.releaseNotes,
                                        color = RgPlayerColors.EssentialSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Button(
                                        onClick = { runCatching { uriHandler.openUri(updateState.directDownloadUrl) } },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RgPlayerColors.BrightAccent,
                                            contentColor = RgPlayerColors.OnBrightAccent,
                                        ),
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text("Download Update", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = { runCatching { uriHandler.openUri(updateState.releaseUrl) } },
                                        shape = CircleShape,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    ) {
                                        Text("Details", fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                    UpdateCheckStatus.ERROR -> {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RgPlayerColors.Warning.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = updateState.errorMessage ?: "Unable to check for updates.",
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                    else -> Unit
                }
            }
        }
        }
        }
        item(key = "settings_bottom_spacer") {
            Spacer(Modifier.height(16.dp))
        }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        color = RgPlayerColors.EssentialSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(bottom = 8.dp, start = 4.dp),
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RgPlayerColors.EssentialBase,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = RgPlayerColors.EssentialBase,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                color = RgPlayerColors.EssentialSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = RgPlayerColors.EssentialSubdued,
            modifier = Modifier.size(20.dp),
        )
    }
}

// ============================================================================
// FULL-SCREEN PERMISSION ONBOARDING
// ============================================================================

@Composable
private fun PermissionOnboardingScreen(
    hasAudioPermission: Boolean,
    hasNotificationPermission: Boolean,
    hasBluetoothPermission: Boolean,
    alreadyAttempted: Boolean,
    onContinue: () -> Unit,
    onOpenSystemSettings: () -> Unit,
    onNotNow: () -> Unit,
) {
    val accent = RgPlayerColors.BrightAccent
    val allGranted = hasAudioPermission && hasNotificationPermission && hasBluetoothPermission

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E0E0E))
            .navigationBarsPadding(),
    ) {
        // Top modern luminous hero illustration area
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.40f)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.28f),
                            accent.copy(alpha = 0.10f),
                            Color(0xFF0E0E0E),
                        ),
                    ),
                )
                .statusBarsPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(R.drawable.rg_player_logo_transparent),
                        contentDescription = "RG Player",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(82.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PermissionHeroBadge(
                        icon = Icons.Rounded.MusicNote,
                        label = "Audio",
                        granted = hasAudioPermission,
                    )
                    PermissionHeroBadge(
                        icon = Icons.Rounded.Notifications,
                        label = "Lock Screen",
                        granted = hasNotificationPermission,
                    )
                    PermissionHeroBadge(
                        icon = Icons.Rounded.Bluetooth,
                        label = "Bluetooth",
                        granted = hasBluetoothPermission,
                    )
                }
            }
        }

        // Bottom modern rationale + Continue pill button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.60f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Allow RG Player to access your music & playback controls",
                color = RgPlayerColors.EssentialBase,
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                lineHeight = 29.sp,
            )

            Spacer(Modifier.height(24.dp))

            // Exact RG Player "Why do you need this?" row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = null,
                    tint = RgPlayerColors.EssentialBase,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Why do you need this?",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "To scan your local audio library, save approved tags & cover art, and show lock-screen, Now Bar & Bluetooth controls.",
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            // Exact RG Player "You're in control" row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = RgPlayerColors.EssentialBase,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp),
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "You're in control",
                        color = RgPlayerColors.EssentialBase,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "Your audio files stay 100% private on this device. Change permissions any time in Settings.",
                        color = RgPlayerColors.EssentialSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                    )
                }
            }

            Spacer(Modifier.weight(1f, fill = true))
            Spacer(Modifier.height(24.dp))

            // RG Player signature rounded pill CTA ("Continue")
            Button(
                onClick = onContinue,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = RgPlayerColors.OnBrightAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .height(50.dp),
            ) {
                Text(
                    text = if (allGranted) "Done" else "Continue",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (alreadyAttempted && !allGranted) {
                    Text(
                        text = "Open Settings",
                        color = accent,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenSystemSettings)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                Text(
                    text = if (allGranted) "Close" else "Not now",
                    color = RgPlayerColors.EssentialSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onNotNow)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PermissionHeroBadge(
    icon: ImageVector,
    label: String,
    granted: Boolean,
) {
    Surface(
        shape = CircleShape,
        color = if (granted) RgPlayerColors.BrightAccent.copy(alpha = 0.22f) else Color(0xFF1E1E1E),
        border = BorderStroke(
            1.dp,
            if (granted) RgPlayerColors.BrightAccent else Color(0xFF333333),
        ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                contentDescription = null,
                tint = if (granted) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                modifier = Modifier.size(15.dp),
            )
            Text(
                text = label,
                color = RgPlayerColors.EssentialBase,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
