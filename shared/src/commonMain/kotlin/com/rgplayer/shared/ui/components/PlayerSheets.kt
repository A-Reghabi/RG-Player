package com.rgplayer.shared.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.rgplayer.shared.ui.util.decodeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rgplayer.shared.lyrics.LrcParser
import com.rgplayer.shared.model.LyricLine
import com.rgplayer.shared.model.LyricsRecord
import com.rgplayer.shared.model.RecommendedTrack
import com.rgplayer.shared.model.PlaybackState
import com.rgplayer.shared.model.Playlist
import com.rgplayer.shared.model.PlaylistSortOrder
import com.rgplayer.shared.model.QueueState
import com.rgplayer.shared.model.SortDirection
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.ui.theme.RgPlayerColors
import com.rgplayer.shared.ui.theme.RgPlayerDimens
import com.rgplayer.shared.ui.util.formatDuration

@Composable
fun SortOrderDialog(
    currentOrder: PlaylistSortOrder,
    currentDirection: SortDirection,
    onSelect: (PlaylistSortOrder, SortDirection) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(RgPlayerDimens.SheetCornerRadius),
            color = RgPlayerColors.BackgroundElevated,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 400.dp),
        ) {
            Column(modifier = Modifier.padding(vertical = 16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                ) {
                    Text(
                        text = "Sort by",
                        style = MaterialTheme.typography.titleLarge,
                        color = RgPlayerColors.EssentialBase,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = RgPlayerColors.EssentialSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = RgPlayerColors.Divider)
                Spacer(modifier = Modifier.height(4.dp))

                PlaylistSortOrder.entries.forEach { order ->
                    val isActive = order == currentOrder
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val nextDirection = if (isActive) {
                                    if (currentDirection == SortDirection.ASC) SortDirection.DESC else SortDirection.ASC
                                } else {
                                    when (order) {
                                        PlaylistSortOrder.RECENTLY_ADDED,
                                        PlaylistSortOrder.FILE_DATE,
                                        -> SortDirection.DESC
                                        else -> SortDirection.ASC
                                    }
                                }
                                onSelect(order, nextDirection)
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = order.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isActive) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                            modifier = Modifier.weight(1f),
                        )

                        if (isActive) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = RgPlayerColors.BrightAccent.copy(alpha = 0.16f),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Icon(
                                        imageVector = if (currentDirection == SortDirection.ASC) {
                                            Icons.Rounded.ArrowUpward
                                        } else {
                                            Icons.Rounded.ArrowDownward
                                        },
                                        contentDescription = currentDirection.name,
                                        tint = RgPlayerColors.BrightAccent,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = currentDirection.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RgPlayerColors.BrightAccent,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(
    track: Track,
    playlists: List<Playlist>,
    containingPlaylistIds: Set<String>,
    onTogglePlaylist: (playlistId: String, currentlyIn: Boolean) -> Unit,
    onCreateNewPlaylist: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var showNewInput by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(RgPlayerDimens.SheetCornerRadius),
            color = RgPlayerColors.BackgroundElevated,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .heightIn(max = 620.dp),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Add to playlist",
                        style = MaterialTheme.typography.titleLarge,
                        color = RgPlayerColors.EssentialBase,
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = RgPlayerColors.EssentialSecondary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Track summary pill
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(RgPlayerColors.BackgroundElevatedHighlight)
                        .padding(10.dp),
                ) {
                    TrackArtwork(
                        artworkPath = track.artworkPath,
                        title = track.title,
                        size = 40.dp,
                        cornerRadius = 4.dp,
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title.ifBlank { track.fileName },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = RgPlayerColors.EssentialBase,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${track.artist.ifBlank { "Unknown Artist" }} • Zero file duplication",
                            style = MaterialTheme.typography.labelSmall,
                            color = RgPlayerColors.EssentialSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Quick inline "+ New Playlist" creator
                if (!showNewInput) {
                    OutlinedButton(
                        onClick = { showNewInput = true },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = RgPlayerColors.EssentialBase,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Playlist")
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = newPlaylistName,
                            onValueChange = { newPlaylistName = it },
                            placeholder = { Text("Playlist name", color = RgPlayerColors.EssentialSubdued) },
                            singleLine = true,
                            colors = rgPlayerTextFieldColors(),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                val trimmed = newPlaylistName.trim()
                                if (trimmed.isNotEmpty()) {
                                    onCreateNewPlaylist(trimmed)
                                    newPlaylistName = ""
                                    showNewInput = false
                                }
                            },
                            enabled = newPlaylistName.isNotBlank(),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.BrightAccent,
                                contentColor = RgPlayerColors.OnBrightAccent,
                            ),
                        ) {
                            Text("Create", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = RgPlayerColors.Divider)

                if (playlists.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No playlists yet. Create one above.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RgPlayerColors.EssentialSecondary,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 320.dp),
                        contentPadding = PaddingValues(vertical = 6.dp),
                    ) {
                        items(playlists, key = { it.id }) { playlist ->
                            val isInPlaylist = playlist.id in containingPlaylistIds
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onTogglePlaylist(playlist.id, isInPlaylist) }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                            ) {
                                PlaylistCollageArtwork(
                                    coverPaths = listOfNotNull(playlist.coverPath),
                                    fallbackTitle = playlist.name,
                                    size = 42.dp,
                                    cornerRadius = 4.dp,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = playlist.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = if (isInPlaylist) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isInPlaylist) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${playlist.trackCount} ${if (playlist.trackCount == 1) "track" else "tracks"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RgPlayerColors.EssentialSecondary,
                                    )
                                }
                                Icon(
                                    imageVector = if (isInPlaylist) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = if (isInPlaylist) "In playlist" else "Not in playlist",
                                    tint = if (isInPlaylist) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSubdued,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Button(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RgPlayerColors.BrightAccent,
                            contentColor = RgPlayerColors.OnBrightAccent,
                        ),
                    ) {
                        Text("Done", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CreatePlaylistDialog(
    initialName: String = "",
    initialDescription: String = "",
    initialCoverPath: String? = null,
    title: String = "Create playlist",
    confirmLabel: String = "Create",
    onPickCoverImage: (suspend () -> ByteArray?)? = null,
    onConfirmWithCover: ((name: String, description: String, coverBytes: ByteArray?, clearCover: Boolean) -> Unit)? = null,
    onConfirm: (name: String, description: String) -> Unit = { _, _ -> },
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var pickedCoverBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pickedPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var clearCover by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(RgPlayerDimens.SheetCornerRadius),
            color = RgPlayerColors.BackgroundElevated,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = RgPlayerColors.EssentialBase,
                )

                Spacer(modifier = Modifier.height(16.dp))

                if (onPickCoverImage != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(112.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(RgPlayerColors.BackgroundElevatedHighlight)
                                .border(1.dp, RgPlayerColors.Divider, RoundedCornerShape(8.dp))
                                .clickable {
                                    scope.launch {
                                        val bytes = onPickCoverImage()
                                        if (bytes != null && bytes.isNotEmpty()) {
                                            pickedCoverBytes = bytes
                                            clearCover = false
                                            pickedPreview = withContext(Dispatchers.IO) { decodeImageBitmap(bytes) }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                pickedPreview != null -> {
                                    Image(
                                        bitmap = pickedPreview!!,
                                        contentDescription = "Playlist cover",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                !clearCover && !initialCoverPath.isNullOrBlank() -> {
                                    TrackArtwork(
                                        artworkPath = initialCoverPath,
                                        title = name.ifBlank { "Playlist" },
                                        size = 112.dp,
                                        cornerRadius = 8.dp,
                                    )
                                }
                                else -> {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = "Choose cover photo",
                                            tint = RgPlayerColors.EssentialSecondary,
                                            modifier = Modifier.size(30.dp),
                                        )
                                        Text(
                                            text = "Choose photo",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RgPlayerColors.EssentialSecondary,
                                        )
                                    }
                                }
                            }
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "Playlist cover",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = RgPlayerColors.EssentialBase,
                            )
                            Text(
                                text = "Saved inside your local database & synced to Google Drive.",
                                style = MaterialTheme.typography.labelSmall,
                                color = RgPlayerColors.EssentialSecondary,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        scope.launch {
                                            val bytes = onPickCoverImage()
                                            if (bytes != null && bytes.isNotEmpty()) {
                                                pickedCoverBytes = bytes
                                                clearCover = false
                                                pickedPreview = withContext(Dispatchers.IO) { decodeImageBitmap(bytes) }
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Choose", style = MaterialTheme.typography.labelMedium)
                                }

                                val hasCover = pickedPreview != null || (!clearCover && !initialCoverPath.isNullOrBlank())
                                if (hasCover) {
                                    TextButton(
                                        onClick = {
                                            pickedCoverBytes = null
                                            pickedPreview = null
                                            clearCover = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove photo",
                                            tint = RgPlayerColors.EssentialSecondary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Remove",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RgPlayerColors.EssentialSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Playlist name") },
                    placeholder = { Text("My Playlist", color = RgPlayerColors.EssentialSubdued) },
                    singleLine = true,
                    colors = rgPlayerTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    placeholder = { Text("Add an optional description", color = RgPlayerColors.EssentialSubdued) },
                    minLines = 2,
                    maxLines = 4,
                    colors = rgPlayerTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = RgPlayerColors.EssentialSecondary)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val trimmedName = name.trim()
                            val trimmedDesc = description.trim()
                            if (onConfirmWithCover != null) {
                                onConfirmWithCover(trimmedName, trimmedDesc, pickedCoverBytes, clearCover)
                            } else {
                                onConfirm(trimmedName, trimmedDesc)
                            }
                        },
                        enabled = name.isNotBlank(),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RgPlayerColors.BrightAccent,
                            contentColor = RgPlayerColors.OnBrightAccent,
                        ),
                    ) {
                        Text(confirmLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun QueuePanelContent(
    queueState: QueueState,
    playbackState: PlaybackState,
    onJumpToUserQueue: (Int) -> Unit,
    onRemoveFromUserQueue: (Int) -> Unit,
    onMoveUserQueueItem: (Int, Int) -> Unit,
    onClearUserQueue: () -> Unit,
    onJumpToContextUpcoming: (Int) -> Unit,
    modifier: Modifier = Modifier,
    recommendedTracks: List<RecommendedTrack> = emptyList(),
    smartAutoplayEnabled: Boolean = true,
    isAnalyzingAudio: Boolean = false,
    onToggleSmartAutoplay: (() -> Unit)? = null,
    onPlayRecommended: ((Track) -> Unit)? = null,
    onQueueRecommended: ((Track) -> Unit)? = null,
    onAnalyzeLibraryAudio: (() -> Unit)? = null,
) {
    val activeTrack = queueState.currentTrack ?: playbackState.currentTrack

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(RgPlayerColors.BackgroundBase),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        // Section 1: Now playing
        item(key = "section_now_playing_header") {
            Text(
                text = "Now playing",
                style = MaterialTheme.typography.titleMedium,
                color = RgPlayerColors.EssentialBase,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        if (activeTrack != null) {
            item(key = "now_playing_${activeTrack.id}") {
                QueueTrackItemRow(
                    track = activeTrack,
                    isCurrent = true,
                    isPlaying = playbackState.isPlaying,
                    onClick = {},
                )
            }
        } else {
            item(key = "now_playing_empty") {
                Text(
                    text = "Nothing playing right now",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RgPlayerColors.EssentialSecondary,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
        }

        // Section 2: Next in queue (explicit user queue)
        if (queueState.userQueue.isNotEmpty()) {
            item(key = "section_user_queue_header") {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Next in queue",
                        style = MaterialTheme.typography.titleMedium,
                        color = RgPlayerColors.EssentialBase,
                    )
                    TextButton(onClick = onClearUserQueue) {
                        Text(
                            text = "Clear queue",
                            style = MaterialTheme.typography.labelMedium,
                            color = RgPlayerColors.EssentialSecondary,
                        )
                    }
                }
            }

            itemsIndexed(
                items = queueState.userQueue,
                key = { idx, track -> "uq_${idx}_${track.id}" },
            ) { index, track ->
                QueueTrackItemRow(
                    track = track,
                    isCurrent = false,
                    isPlaying = false,
                    onClick = { onJumpToUserQueue(index) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onMoveUserQueueItem(index, index - 1) },
                                enabled = index > 0,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = "Move up",
                                    tint = if (index > 0) RgPlayerColors.EssentialSecondary else RgPlayerColors.EssentialSubdued.copy(alpha = 0.4f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onMoveUserQueueItem(index, index + 1) },
                                enabled = index < queueState.userQueue.lastIndex,
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Move down",
                                    tint = if (index < queueState.userQueue.lastIndex) {
                                        RgPlayerColors.EssentialSecondary
                                    } else {
                                        RgPlayerColors.EssentialSubdued.copy(alpha = 0.4f)
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { onRemoveFromUserQueue(index) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove from queue",
                                    tint = RgPlayerColors.EssentialSecondary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    },
                )
            }
        }

        // Section 3: Next from: <context.title>
        val contextTitle = queueState.context?.title?.takeIf { it.isNotBlank() } ?: "Library"
        item(key = "section_context_header") {
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Next from: $contextTitle",
                style = MaterialTheme.typography.titleMedium,
                color = RgPlayerColors.EssentialBase,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }

        if (queueState.contextUpcoming.isEmpty()) {
            item(key = "context_empty") {
                Text(
                    text = "End of $contextTitle",
                    style = MaterialTheme.typography.bodySmall,
                    color = RgPlayerColors.EssentialSubdued,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        } else {
            itemsIndexed(
                items = queueState.contextUpcoming,
                key = { idx, track -> "ctx_${idx}_${track.id}" },
            ) { index, track ->
                QueueTrackItemRow(
                    track = track,
                    isCurrent = false,
                    isPlaying = false,
                    onClick = { onJumpToContextUpcoming(index) },
                )
            }
        }

        // Section 4: Local Smart Radio & Autoplay Recommendations
        if (onToggleSmartAutoplay != null || recommendedTracks.isNotEmpty()) {
            item(key = "section_local_radio_header") {
                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(color = RgPlayerColors.Divider)
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Local Smart Radio",
                            style = MaterialTheme.typography.titleMedium,
                            color = RgPlayerColors.EssentialBase,
                        )
                        Text(
                            text = "Offline next-track picks by BPM, key, genre & vibe",
                            style = MaterialTheme.typography.labelSmall,
                            color = RgPlayerColors.EssentialSecondary,
                        )
                    }
                    if (onToggleSmartAutoplay != null) {
                        Switch(
                            checked = smartAutoplayEnabled,
                            onCheckedChange = { onToggleSmartAutoplay() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = RgPlayerColors.OnBrightAccent,
                                checkedTrackColor = RgPlayerColors.BrightAccent,
                            ),
                        )
                    }
                }
                if (onAnalyzeLibraryAudio != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = onAnalyzeLibraryAudio,
                        enabled = !isAnalyzingAudio,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp),
                    ) {
                        Text(
                            text = if (isAnalyzingAudio) "Analyzing BPM & Energy…" else "Analyze Local BPM & Vibe",
                            style = MaterialTheme.typography.labelSmall,
                            color = RgPlayerColors.BrightAccent,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (recommendedTracks.isEmpty()) {
                item(key = "radio_empty") {
                    Text(
                        text = "Play a track to see local recommendations here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RgPlayerColors.EssentialSubdued,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            } else {
                itemsIndexed(
                    items = recommendedTracks,
                    key = { idx, rec -> "rec_${idx}_${rec.track.id}" },
                ) { _, rec ->
                    val scorePct = (rec.score * 100f).toInt().coerceIn(1, 99)
                    val reasonSummary = buildString {
                        append("$scorePct%")
                        if (rec.reasons.isNotEmpty()) {
                            append(" · ")
                            append(rec.reasons.take(2).joinToString(" · "))
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPlayRecommended?.invoke(rec.track) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        TrackArtwork(
                            artworkPath = rec.track.artworkPath,
                            title = rec.track.title,
                            size = 42.dp,
                            cornerRadius = 4.dp,
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = rec.track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = RgPlayerColors.EssentialBase,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = rec.track.artist,
                                style = MaterialTheme.typography.labelMedium,
                                color = RgPlayerColors.EssentialSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = reasonSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = RgPlayerColors.BrightAccent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (onQueueRecommended != null) {
                            IconButton(
                                onClick = { onQueueRecommended(rec.track) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Add recommendation to queue",
                                    tint = RgPlayerColors.EssentialBase,
                                    modifier = Modifier.size(20.dp),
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
private fun QueueTrackItemRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isCurrent) RgPlayerColors.BackgroundElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        TrackArtwork(
            artworkPath = track.artworkPath,
            title = track.title,
            size = 42.dp,
            cornerRadius = 4.dp,
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isCurrent && isPlaying) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = RgPlayerColors.BrightAccent,
                        modifier = Modifier.size(15.dp),
                    )
                }
                Text(
                    text = track.title.ifBlank { track.fileName },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isCurrent) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = track.artist.ifBlank { "Unknown Artist" },
                style = MaterialTheme.typography.bodySmall,
                color = RgPlayerColors.EssentialSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailingContent != null) {
            trailingContent()
        } else {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = formatDuration(track.durationMs),
                style = MaterialTheme.typography.labelMedium,
                color = RgPlayerColors.EssentialSecondary,
            )
        }
    }
}

@Composable
fun SyncedLyricsContent(
    track: Track?,
    lyrics: LyricsRecord?,
    parsedLines: List<LyricLine>,
    positionMs: Long,
    isLoading: Boolean,
    errorMessage: String?,
    onSeekTo: (Long) -> Unit,
    onFetchOnline: (forceRefresh: Boolean) -> Unit,
    onSaveManualLyrics: (syncedLrc: String?, plainLyrics: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isEditing by remember(track?.id) { mutableStateOf(false) }
    var editSyncedMode by remember(track?.id) { mutableStateOf(true) }
    var syncedDraft by remember(track?.id, lyrics?.syncedLrc) { mutableStateOf(lyrics?.syncedLrc.orEmpty()) }
    var plainDraft by remember(track?.id, lyrics?.plainLyrics) { mutableStateOf(lyrics?.plainLyrics.orEmpty()) }

    val lyricsCardBase = RgPlayerColors.LyricsCardDefault
    val cardGradient = remember(lyricsCardBase) {
        Brush.verticalGradient(
            colors = listOf(
                lyricsCardBase,
                Color(0xFF1A2A3B),
                Color(0xFF121A24),
            ),
        )
    }

    Surface(
        shape = RoundedCornerShape(RgPlayerDimens.SheetCornerRadius),
        color = Color.Transparent,
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(RgPlayerDimens.SheetCornerRadius))
            .background(cardGradient),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
        ) {
            // Header with actions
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
                        imageVector = Icons.Rounded.Lyrics,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                    Column {
                        Text(
                            text = "Lyrics",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                        if (track != null) {
                            val sourceLabel = lyrics?.source?.uppercase()?.let { " • $it" }.orEmpty()
                            Text(
                                text = "${track.title}$sourceLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (track != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            onClick = { if (!isLoading) onFetchOnline(lyrics != null) },
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.16f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = if (lyrics != null) "Refresh" else "Fetch Online",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (lyrics != null) "Refresh" else "Fetch Online",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                )
                            }
                        }

                        Surface(
                            onClick = { isEditing = !isEditing },
                            shape = RoundedCornerShape(999.dp),
                            color = if (isEditing) RgPlayerColors.BrightAccent else Color.White.copy(alpha = 0.16f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = "Edit lyrics",
                                    tint = if (isEditing) RgPlayerColors.OnBrightAccent else Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (isEditing) "Done" else "Edit",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isEditing) RgPlayerColors.OnBrightAccent else Color.White,
                                )
                            }
                        }
                    }
                }
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RgPlayerColors.Negative.copy(alpha = 0.25f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when {
                track == null -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Play a track to view synced lyrics",
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }

                isEditing -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = editSyncedMode,
                            onClick = { editSyncedMode = true },
                            label = { Text("Synced LRC") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RgPlayerColors.BrightAccent,
                                selectedLabelColor = RgPlayerColors.OnBrightAccent,
                                containerColor = Color.White.copy(alpha = 0.14f),
                                labelColor = Color.White,
                            ),
                        )
                        FilterChip(
                            selected = !editSyncedMode,
                            onClick = { editSyncedMode = false },
                            label = { Text("Plain Lyrics") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = RgPlayerColors.BrightAccent,
                                selectedLabelColor = RgPlayerColors.OnBrightAccent,
                                containerColor = Color.White.copy(alpha = 0.14f),
                                labelColor = Color.White,
                            ),
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = if (editSyncedMode) syncedDraft else plainDraft,
                        onValueChange = {
                            if (editSyncedMode) syncedDraft = it else plainDraft = it
                        },
                        placeholder = {
                            Text(
                                text = if (editSyncedMode) {
                                    "[00:12.40] Paste LRC timestamped lyrics here..."
                                } else {
                                    "Paste plain lyrics here..."
                                },
                                color = Color.White.copy(alpha = 0.55f),
                            )
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = RgPlayerColors.BrightAccent,
                            unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                            focusedContainerColor = Color.Black.copy(alpha = 0.24f),
                            unfocusedContainerColor = Color.Black.copy(alpha = 0.18f),
                            cursorColor = RgPlayerColors.BrightAccent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        TextButton(onClick = { isEditing = false }) {
                            Text("Cancel", color = Color.White.copy(alpha = 0.8f))
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onSaveManualLyrics(
                                    syncedDraft.takeIf { it.isNotBlank() },
                                    plainDraft.takeIf { it.isNotBlank() },
                                )
                                isEditing = false
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.BrightAccent,
                                contentColor = RgPlayerColors.OnBrightAccent,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Offline", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                            Text(
                                text = "Looking up synced lyrics…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                        }
                    }
                }

                parsedLines.isNotEmpty() -> {
                    val activeIndex = remember(parsedLines, positionMs) {
                        LrcParser.findActiveLineIndex(parsedLines, positionMs)
                    }
                    val listState = rememberLazyListState()

                    LaunchedEffect(activeIndex) {
                        if (activeIndex >= 0) {
                            listState.animateScrollToItem(index = (activeIndex - 1).coerceAtLeast(0))
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(vertical = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        itemsIndexed(
                            items = parsedLines,
                            key = { idx, line -> "${idx}_${line.timestampMs}" },
                        ) { index, line ->
                            val isActive = index == activeIndex
                            val isPast = activeIndex >= 0 && index < activeIndex
                            val textColor = when {
                                isActive -> Color.White
                                isPast -> Color.White.copy(alpha = 0.45f)
                                else -> Color.White.copy(alpha = 0.78f)
                            }
                            Text(
                                text = line.text.ifBlank { "♪  ♪  ♪" },
                                fontSize = if (isActive) 22.sp else 19.sp,
                                lineHeight = if (isActive) 30.sp else 26.sp,
                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                                color = textColor,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSeekTo(line.timestampMs) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                !lyrics?.plainLyrics.isNullOrBlank() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "These lyrics aren't time-synced",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = lyrics?.plainLyrics.orEmpty(),
                            fontSize = 19.sp,
                            lineHeight = 29.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                }

                else -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "No lyrics cached for this track",
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Text(
                                text = "Fetch synced lyrics from LRCLIB or enter your own offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.75f),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onFetchOnline(false) },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RgPlayerColors.BrightAccent,
                                        contentColor = RgPlayerColors.OnBrightAccent,
                                    ),
                                ) {
                                    Text("Fetch Online", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { isEditing = true },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                ) {
                                    Text("Add Manually")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun rgPlayerTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = RgPlayerColors.EssentialBase,
    unfocusedTextColor = RgPlayerColors.EssentialBase,
    focusedBorderColor = RgPlayerColors.BrightAccent,
    unfocusedBorderColor = RgPlayerColors.Divider,
    focusedLabelColor = RgPlayerColors.BrightAccent,
    unfocusedLabelColor = RgPlayerColors.EssentialSecondary,
    focusedContainerColor = RgPlayerColors.BackgroundElevatedHighlight,
    unfocusedContainerColor = RgPlayerColors.BackgroundBase,
    cursorColor = RgPlayerColors.BrightAccent,
)
