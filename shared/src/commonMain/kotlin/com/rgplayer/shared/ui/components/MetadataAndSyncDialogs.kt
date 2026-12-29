package com.rgplayer.shared.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.platform.LocalUriHandler
import com.rgplayer.shared.model.RgPlayerAppInfo
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rgplayer.shared.metadata.AudioFileNamer
import com.rgplayer.shared.metadata.MetadataSanitizer
import com.rgplayer.shared.model.AccentTheme
import com.rgplayer.shared.model.BatchMetadataAction
import com.rgplayer.shared.model.BatchMetadataItem
import com.rgplayer.shared.model.BatchMetadataState
import com.rgplayer.shared.model.ContextResumeBehavior
import com.rgplayer.shared.model.MetadataPatch
import com.rgplayer.shared.model.MetadataProposal
import com.rgplayer.shared.model.Playlist
import com.rgplayer.shared.model.ScanProgress
import com.rgplayer.shared.model.SyncStatus
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.model.UserProfile
import com.rgplayer.shared.ui.theme.RgPlayerColors
import com.rgplayer.shared.ui.theme.RgPlayerDimens
import com.rgplayer.shared.ui.util.decodeImageBitmap
import com.rgplayer.shared.update.UpdateCheckState
import com.rgplayer.shared.update.UpdateCheckStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
private fun DialogOrFullScreenHost(
    fullScreen: Boolean,
    dismissEnabled: Boolean,
    onDismiss: () -> Unit,
    dialogModifier: Modifier,
    fullScreenModifier: Modifier = Modifier,
    dialogCornerRadius: Dp = RgPlayerDimens.SheetCornerRadius,
    content: @Composable () -> Unit,
) {
    if (fullScreen) {
        Surface(
            color = RgPlayerColors.BackgroundElevated,
            modifier = Modifier
                .fillMaxSize()
                .then(fullScreenModifier),
        ) {
            content()
        }
    } else {
        Dialog(
            onDismissRequest = { if (dismissEnabled) onDismiss() },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = RoundedCornerShape(dialogCornerRadius),
                color = RgPlayerColors.BackgroundElevated,
                tonalElevation = 8.dp,
                modifier = dialogModifier,
            ) {
                content()
            }
        }
    }
}

@Composable
fun MetadataFixerDialog(
    track: Track,
    proposals: List<MetadataProposal>,
    isLookingUp: Boolean,
    isApplying: Boolean,
    errorMessage: String?,
    onLookup: (title: String, artist: String, album: String) -> Unit,
    onDownloadArtwork: suspend (String) -> Pair<ByteArray, String>?,
    onApply: (MetadataPatch) -> Unit,
    onDismiss: () -> Unit,
    fullScreen: Boolean = false,
    fullScreenModifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    val sanitizedSuggestion = remember(track) { MetadataSanitizer.sanitizeTrack(track) }

    // Search query fields (pre-cleaned of website URLs so online search gets accurate matches)
    var queryTitle by remember(track.id) { mutableStateOf(sanitizedSuggestion.title) }
    var queryArtist by remember(track.id) {
        mutableStateOf(
            if (sanitizedSuggestion.artist.equals("Unknown Artist", ignoreCase = true)) "" else sanitizedSuggestion.artist,
        )
    }
    var queryAlbum by remember(track.id) { mutableStateOf(sanitizedSuggestion.album) }

    // Selected proposal index
    var selectedProposalIndex by remember(track.id, proposals) { mutableStateOf(-1) }

    // Proposed editable values + per-field approval checkboxes
    var proposedTitle by remember(track.id) { mutableStateOf(track.title) }
    var approveTitle by remember(track.id) { mutableStateOf(false) }

    var proposedArtist by remember(track.id) { mutableStateOf(track.artist) }
    var approveArtist by remember(track.id) { mutableStateOf(false) }

    var proposedAlbum by remember(track.id) { mutableStateOf(track.album) }
    var approveAlbum by remember(track.id) { mutableStateOf(false) }

    var proposedAlbumArtist by remember(track.id) { mutableStateOf(track.albumArtist) }
    var approveAlbumArtist by remember(track.id) { mutableStateOf(false) }

    var proposedYear by remember(track.id) { mutableStateOf(track.year?.toString().orEmpty()) }
    var approveYear by remember(track.id) { mutableStateOf(false) }

    var proposedGenre by remember(track.id) { mutableStateOf(track.genre) }
    var approveGenre by remember(track.id) { mutableStateOf(false) }

    var proposedTrackNumber by remember(track.id) { mutableStateOf(track.trackNumber?.toString().orEmpty()) }
    var approveTrackNumber by remember(track.id) { mutableStateOf(false) }

    var proposedArtworkBytes by remember(track.id) { mutableStateOf<ByteArray?>(null) }
    var proposedArtworkMime by remember(track.id) { mutableStateOf("image/jpeg") }
    var proposedArtworkBitmap by remember(track.id) { mutableStateOf<ImageBitmap?>(null) }
    var isLoadingArtwork by remember(track.id) { mutableStateOf(false) }
    var approveArtwork by remember(track.id) { mutableStateOf(false) }

    var writeToAudioFile by remember(track.id) { mutableStateOf(true) }
    var renameAudioFile by remember(track.id) { mutableStateOf(true) }
    var lowConfidenceOverrideConfirmed by remember(track.id) { mutableStateOf(false) }

    val effectiveTitleForFileName = if (approveTitle && proposedTitle.isNotBlank()) proposedTitle.trim() else track.title
    val effectiveArtistForFileName = if (approveArtist && proposedArtist.isNotBlank()) proposedArtist.trim() else track.artist
    val effectiveAlbumArtistForFileName = if (approveAlbumArtist && proposedAlbumArtist.isNotBlank()) proposedAlbumArtist.trim() else track.albumArtist
    val previewFileName = remember(
        effectiveTitleForFileName,
        effectiveArtistForFileName,
        effectiveAlbumArtistForFileName,
        track.fileName,
    ) {
        AudioFileNamer.buildStandardFileName(
            title = effectiveTitleForFileName,
            artist = effectiveArtistForFileName,
            originalFileName = track.fileName,
            albumArtist = effectiveAlbumArtistForFileName,
        )
    }
    val willRenameFile = writeToAudioFile && renameAudioFile && previewFileName != track.fileName

    val selectedProposal = selectedProposalIndex?.let { proposals.getOrNull(it) }
    val selectedConfidencePct = selectedProposal?.let { (it.confidence.coerceIn(0f, 1f) * 100f).toInt() }
    val isSelectedLowConfidence = selectedProposal != null && selectedProposal.confidence < 0.55f
    val isSelectedMediumConfidence = selectedProposal != null && selectedProposal.confidence in 0.55f..0.7499f
    val bestConfidence = proposals.maxOfOrNull { it.confidence }

    val anyApproved = approveTitle ||
        approveArtist ||
        approveAlbum ||
        approveAlbumArtist ||
        approveYear ||
        approveGenre ||
        approveTrackNumber ||
        (approveArtwork && proposedArtworkBytes != null) ||
        willRenameFile

    val canApply = anyApproved && !isApplying && (!isSelectedLowConfidence || lowConfidenceOverrideConfirmed)

    DialogOrFullScreenHost(
        fullScreen = fullScreen,
        dismissEnabled = !isApplying,
        onDismiss = onDismiss,
        dialogModifier = Modifier
            .fillMaxWidth(0.94f)
            .widthIn(max = 700.dp)
            .heightIn(max = 780.dp),
        fullScreenModifier = fullScreenModifier,
    ) {
        Column(modifier = if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (fullScreen) 8.dp else 20.dp,
                            end = 12.dp,
                            top = if (fullScreen) 10.dp else 16.dp,
                            bottom = 10.dp,
                        ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (fullScreen) 4.dp else 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        if (fullScreen) {
                            IconButton(onClick = { if (!isApplying) onDismiss() }, enabled = !isApplying) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = RgPlayerColors.EssentialBase,
                                )
                            }
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = RgPlayerColors.BrightAccent,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Fix Metadata & Cover",
                                style = MaterialTheme.typography.titleLarge,
                                color = RgPlayerColors.EssentialBase,
                            )
                            Text(
                                text = track.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!fullScreen) {
                        IconButton(onClick = { if (!isApplying) onDismiss() }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        }
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Website / Promo URL watermark detection card (works even with zero online matches)
                    if (sanitizedSuggestion.hasChanges) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RgPlayerColors.BrightAccent.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, RgPlayerColors.BrightAccent.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "Website / Promo Watermarks Detected",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RgPlayerColors.EssentialBase,
                                )
                                Text(
                                    text = "Found: ${sanitizedSuggestion.detectedArtifacts.joinToString(", ")}. " +
                                        "Even if no reliable online match is found, you can strip these site links while keeping the song title & artist.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RgPlayerColors.EssentialSecondary,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Button(
                                        onClick = {
                                            selectedProposalIndex = -1
                                            lowConfidenceOverrideConfirmed = false
                                            proposedTitle = sanitizedSuggestion.title
                                            approveTitle = sanitizedSuggestion.title != track.title
                                            proposedArtist = sanitizedSuggestion.artist
                                            approveArtist = sanitizedSuggestion.artist != track.artist
                                            proposedAlbum = sanitizedSuggestion.album
                                            approveAlbum = sanitizedSuggestion.album != track.album
                                            proposedAlbumArtist = sanitizedSuggestion.albumArtist
                                            approveAlbumArtist = sanitizedSuggestion.albumArtist != track.albumArtist
                                            proposedGenre = sanitizedSuggestion.genre
                                            approveGenre = sanitizedSuggestion.genre != track.genre
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RgPlayerColors.BrightAccent,
                                            contentColor = RgPlayerColors.OnBrightAccent,
                                        ),
                                    ) {
                                        Text("Preview Site-Link Cleanup", fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        text = "→ ${sanitizedSuggestion.artist} — ${sanitizedSuggestion.title}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RgPlayerColors.EssentialBase,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    // Online search section (manual trigger only)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RgPlayerColors.BackgroundBase,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Search online metadata (manual approval only)",
                                style = MaterialTheme.typography.titleMedium,
                                color = RgPlayerColors.EssentialBase,
                            )
                            Text(
                                text = "Nothing is modified until you check fields and confirm below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSecondary,
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedTextField(
                                    value = queryTitle,
                                    onValueChange = { queryTitle = it },
                                    label = { Text("Title") },
                                    singleLine = true,
                                    colors = rgPlayerTextFieldColors(),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = queryArtist,
                                    onValueChange = { queryArtist = it },
                                    label = { Text("Artist") },
                                    singleLine = true,
                                    colors = rgPlayerTextFieldColors(),
                                    modifier = Modifier.weight(1f),
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedTextField(
                                    value = queryAlbum,
                                    onValueChange = { queryAlbum = it },
                                    label = { Text("Album (optional)") },
                                    singleLine = true,
                                    colors = rgPlayerTextFieldColors(),
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = { onLookup(queryTitle.trim(), queryArtist.trim(), queryAlbum.trim()) },
                                    enabled = !isLookingUp && (queryTitle.isNotBlank() || queryArtist.isNotBlank()),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RgPlayerColors.BrightAccent,
                                        contentColor = RgPlayerColors.OnBrightAccent,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                                ) {
                                    if (isLookingUp) {
                                        CircularProgressIndicator(
                                            color = RgPlayerColors.OnBrightAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.Search,
                                            contentDescription = null,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Search Online", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (errorMessage != null) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RgPlayerColors.Negative.copy(alpha = 0.18f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(12.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = RgPlayerColors.Negative,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RgPlayerColors.EssentialBase,
                                )
                            }
                        }
                    }

                    // Candidate selector strip
                    if (proposals.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (bestConfidence != null && bestConfidence < 0.55f) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = RgPlayerColors.Warning.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, RgPlayerColors.Warning.copy(alpha = 0.65f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.padding(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = RgPlayerColors.Warning,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Text(
                                            text = "Low confidence across all matches (best: ${(bestConfidence * 100f).toInt()}%). " +
                                                "This track may be rare or unique — RG Player has NOT touched your tags or cover.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RgPlayerColors.EssentialBase,
                                        )
                                    }
                                }
                            }

                            Text(
                                text = "Online candidates (${proposals.size}) — click to preview",
                                style = MaterialTheme.typography.titleMedium,
                                color = RgPlayerColors.EssentialBase,
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                itemsIndexed(proposals) { index, proposal ->
                                    val isSelected = index == selectedProposalIndex
                                    val confPct = (proposal.confidence.coerceIn(0f, 1f) * 100f).toInt()
                                    val isHighConf = proposal.confidence >= 0.75f
                                    val isLowConf = proposal.confidence < 0.55f
                                    val confColor = when {
                                        isHighConf -> RgPlayerColors.BrightAccent
                                        isLowConf -> RgPlayerColors.Negative
                                        else -> RgPlayerColors.Warning
                                    }
                                    val confLabel = when {
                                        isHighConf -> "$confPct% · High"
                                        isLowConf -> "$confPct% · Low"
                                        else -> "$confPct% · Check"
                                    }
                                    Surface(
                                        onClick = {
                                            selectedProposalIndex = index
                                            lowConfidenceOverrideConfirmed = false
                                            // Only pre-check changed fields when confidence is high (>= 75%).
                                            // For uncertain or low-confidence matches, preview values WITHOUT auto-selecting anything.
                                            val autoCheckChanges = proposal.confidence >= 0.75f

                                            proposal.title?.takeIf { it.isNotBlank() }?.let {
                                                proposedTitle = it
                                                approveTitle = autoCheckChanges && it != track.title
                                            } ?: run { approveTitle = false }
                                            proposal.artist?.takeIf { it.isNotBlank() }?.let {
                                                proposedArtist = it
                                                approveArtist = autoCheckChanges && it != track.artist
                                            } ?: run { approveArtist = false }
                                            proposal.album?.takeIf { it.isNotBlank() }?.let {
                                                proposedAlbum = it
                                                approveAlbum = autoCheckChanges && it != track.album
                                            } ?: run { approveAlbum = false }
                                            proposal.albumArtist?.takeIf { it.isNotBlank() }?.let {
                                                proposedAlbumArtist = it
                                                approveAlbumArtist = autoCheckChanges && it != track.albumArtist
                                            } ?: run { approveAlbumArtist = false }
                                            proposal.year?.let {
                                                proposedYear = it.toString()
                                                approveYear = autoCheckChanges && it != track.year
                                            } ?: run { approveYear = false }
                                            proposal.genre?.takeIf { it.isNotBlank() }?.let {
                                                proposedGenre = it
                                                approveGenre = autoCheckChanges && it != track.genre
                                            } ?: run { approveGenre = false }
                                            proposal.trackNumber?.let {
                                                proposedTrackNumber = it.toString()
                                                approveTrackNumber = autoCheckChanges && it != track.trackNumber
                                            } ?: run { approveTrackNumber = false }

                                            val artUrl = proposal.artworkUrl
                                            if (!artUrl.isNullOrBlank()) {
                                                isLoadingArtwork = true
                                                proposedArtworkBytes = null
                                                proposedArtworkBitmap = null
                                                approveArtwork = false
                                                coroutineScope.launch {
                                                    val downloaded = runCatching { onDownloadArtwork(artUrl) }.getOrNull()
                                                    if (downloaded != null) {
                                                        val (bytes, mime) = downloaded
                                                        val decoded = withContext(Dispatchers.IO) {
                                                            decodeImageBitmap(bytes)
                                                        }
                                                        proposedArtworkBytes = bytes
                                                        proposedArtworkMime = mime.ifBlank { "image/jpeg" }
                                                        proposedArtworkBitmap = decoded
                                                        approveArtwork = autoCheckChanges
                                                    }
                                                    isLoadingArtwork = false
                                                }
                                            } else {
                                                proposedArtworkBytes = null
                                                proposedArtworkBitmap = null
                                                approveArtwork = false
                                                isLoadingArtwork = false
                                            }
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) {
                                            RgPlayerColors.BackgroundElevatedHighlight
                                        } else {
                                            RgPlayerColors.BackgroundBase
                                        },
                                        border = BorderStroke(
                                            width = if (isSelected) 1.5.dp else 1.dp,
                                            color = if (isSelected) confColor else RgPlayerColors.Divider,
                                        ),
                                        modifier = Modifier.width(235.dp),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = RgPlayerColors.Announcement.copy(alpha = 0.2f),
                                                ) {
                                                    Text(
                                                        text = proposal.source,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = RgPlayerColors.EssentialBase,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    )
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = confColor.copy(alpha = 0.18f),
                                                ) {
                                                    Text(
                                                        text = confLabel,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = confColor,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    )
                                                }
                                            }
                                            Text(
                                                text = proposal.title ?: track.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = RgPlayerColors.EssentialBase,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = proposal.artist ?: track.artist,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = RgPlayerColors.EssentialSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (!proposal.album.isNullOrBlank()) {
                                                Text(
                                                    text = proposal.album,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = RgPlayerColors.EssentialSubdued,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Selected match confidence safety notice
                            if (isSelectedLowConfidence && selectedConfidencePct != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = RgPlayerColors.Negative.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, RgPlayerColors.Negative.copy(alpha = 0.7f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Warning,
                                                contentDescription = null,
                                                tint = RgPlayerColors.Negative,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = "Low confidence match ($selectedConfidencePct%) — Protected",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = RgPlayerColors.EssentialBase,
                                            )
                                        }
                                        Text(
                                            text = "RG Player is not confident this online match is the same song. No fields were pre-selected and nothing will be touched unless you explicitly confirm below.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RgPlayerColors.EssentialSecondary,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { lowConfidenceOverrideConfirmed = !lowConfidenceOverrideConfirmed }
                                                .padding(vertical = 2.dp),
                                        ) {
                                            Checkbox(
                                                checked = lowConfidenceOverrideConfirmed,
                                                onCheckedChange = { lowConfidenceOverrideConfirmed = it },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = RgPlayerColors.Warning,
                                                    checkmarkColor = Color.Black,
                                                ),
                                            )
                                            Text(
                                                text = "I manually verified this is the right song despite low confidence",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = RgPlayerColors.EssentialBase,
                                            )
                                        }
                                    }
                                }
                            } else if (isSelectedMediumConfidence && selectedConfidencePct != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = RgPlayerColors.Warning.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, RgPlayerColors.Warning.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Warning,
                                            contentDescription = null,
                                            tint = RgPlayerColors.Warning,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(
                                            text = "Uncertain match ($selectedConfidencePct%) — nothing was auto-checked. Tick only the fields you confirm.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RgPlayerColors.EssentialBase,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Before -> After editable approval fields
                    Text(
                        text = "Review & approve changes (Before → After)",
                        style = MaterialTheme.typography.titleMedium,
                        color = RgPlayerColors.EssentialBase,
                    )

                    MetadataFieldDiffRow(
                        label = "Title",
                        currentValue = track.title,
                        proposedValue = proposedTitle,
                        checked = approveTitle,
                        onCheckedChange = { approveTitle = it },
                        onProposedValueChange = {
                            proposedTitle = it
                            approveTitle = true
                        },
                    )
                    MetadataFieldDiffRow(
                        label = "Artist",
                        currentValue = track.artist,
                        proposedValue = proposedArtist,
                        checked = approveArtist,
                        onCheckedChange = { approveArtist = it },
                        onProposedValueChange = {
                            proposedArtist = it
                            approveArtist = true
                        },
                    )
                    MetadataFieldDiffRow(
                        label = "Album",
                        currentValue = track.album,
                        proposedValue = proposedAlbum,
                        checked = approveAlbum,
                        onCheckedChange = { approveAlbum = it },
                        onProposedValueChange = {
                            proposedAlbum = it
                            approveAlbum = true
                        },
                    )
                    MetadataFieldDiffRow(
                        label = "Album Artist",
                        currentValue = track.albumArtist,
                        proposedValue = proposedAlbumArtist,
                        checked = approveAlbumArtist,
                        onCheckedChange = { approveAlbumArtist = it },
                        onProposedValueChange = {
                            proposedAlbumArtist = it
                            approveAlbumArtist = true
                        },
                    )
                    MetadataFieldDiffRow(
                        label = "Year",
                        currentValue = track.year?.toString().orEmpty(),
                        proposedValue = proposedYear,
                        checked = approveYear,
                        onCheckedChange = { approveYear = it },
                        onProposedValueChange = { value ->
                            proposedYear = value.filter { it.isDigit() }.take(4)
                            approveYear = true
                        },
                    )
                    MetadataFieldDiffRow(
                        label = "Genre",
                        currentValue = track.genre,
                        proposedValue = proposedGenre,
                        checked = approveGenre,
                        onCheckedChange = { approveGenre = it },
                        onProposedValueChange = {
                            proposedGenre = it
                            approveGenre = true
                        },
                    )
                    MetadataFieldDiffRow(
                        label = "Track #",
                        currentValue = track.trackNumber?.toString().orEmpty(),
                        proposedValue = proposedTrackNumber,
                        checked = approveTrackNumber,
                        onCheckedChange = { approveTrackNumber = it },
                        onProposedValueChange = { value ->
                            proposedTrackNumber = value.filter { it.isDigit() }.take(4)
                            approveTrackNumber = true
                        },
                    )

                    // Cover Art Before -> After preview row
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RgPlayerColors.BackgroundBase,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Checkbox(
                                checked = approveArtwork && proposedArtworkBytes != null,
                                onCheckedChange = { approveArtwork = it },
                                enabled = proposedArtworkBytes != null,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = RgPlayerColors.BrightAccent,
                                    checkmarkColor = RgPlayerColors.OnBrightAccent,
                                    uncheckedColor = RgPlayerColors.EssentialSubdued,
                                ),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Cover Art",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RgPlayerColors.EssentialBase,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        TrackArtwork(
                                            artworkPath = track.artworkPath,
                                            title = track.title,
                                            size = 64.dp,
                                            cornerRadius = 6.dp,
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Current",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RgPlayerColors.EssentialSecondary,
                                        )
                                    }

                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = "to",
                                        tint = RgPlayerColors.EssentialSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )

                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Box(
                                            modifier = Modifier
                                                .size(64.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(RgPlayerColors.BackgroundElevatedHighlight),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val artBitmap = proposedArtworkBitmap
                                            when {
                                                isLoadingArtwork -> CircularProgressIndicator(
                                                    color = RgPlayerColors.BrightAccent,
                                                    strokeWidth = 2.dp,
                                                    modifier = Modifier.size(22.dp),
                                                )

                                                artBitmap != null -> Image(
                                                    bitmap = artBitmap,
                                                    contentDescription = "Proposed cover",
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )

                                                else -> Text(
                                                    text = "None",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = RgPlayerColors.EssentialSubdued,
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Proposed",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RgPlayerColors.EssentialSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Write directly into audio file switch
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RgPlayerColors.BackgroundBase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { writeToAudioFile = !writeToAudioFile },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Write approved tags directly into audio file (ID3 / FLAC / M4A / M4B)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = RgPlayerColors.EssentialBase,
                                )
                                Text(
                                    text = "Keeps embedded audio tags in sync with RG Player's database",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RgPlayerColors.EssentialSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = writeToAudioFile,
                                onCheckedChange = { writeToAudioFile = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = RgPlayerColors.OnBrightAccent,
                                    checkedTrackColor = RgPlayerColors.BrightAccent,
                                    uncheckedThumbColor = RgPlayerColors.EssentialSecondary,
                                    uncheckedTrackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                ),
                            )
                        }
                    }

                    // Standard file rename switch (Artist - Title.ext) with live filename preview
                    if (writeToAudioFile) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RgPlayerColors.BackgroundBase,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { renameAudioFile = !renameAudioFile },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Rename audio file (Artist - Title)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = RgPlayerColors.EssentialBase,
                                    )
                                    Text(
                                        text = if (renameAudioFile) {
                                            "File → $previewFileName"
                                        } else {
                                            "Keep current filename: ${track.fileName}"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (renameAudioFile) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = renameAudioFile,
                                    onCheckedChange = { renameAudioFile = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = RgPlayerColors.OnBrightAccent,
                                        checkedTrackColor = RgPlayerColors.BrightAccent,
                                        uncheckedThumbColor = RgPlayerColors.EssentialSecondary,
                                        uncheckedTrackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                    ),
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                // Footer action buttons
                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    TextButton(
                        onClick = onDismiss,
                        enabled = !isApplying,
                    ) {
                        Text("Cancel", color = RgPlayerColors.EssentialSecondary)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            val patch = MetadataPatch(
                                title = if (approveTitle) proposedTitle.trim() else null,
                                artist = if (approveArtist) proposedArtist.trim() else null,
                                album = if (approveAlbum) proposedAlbum.trim() else null,
                                albumArtist = if (approveAlbumArtist) proposedAlbumArtist.trim() else null,
                                year = if (approveYear) proposedYear.toIntOrNull() else null,
                                genre = if (approveGenre) proposedGenre.trim() else null,
                                trackNumber = if (approveTrackNumber) proposedTrackNumber.toIntOrNull() else null,
                                artworkBytes = if (approveArtwork) proposedArtworkBytes else null,
                                artworkMimeType = proposedArtworkMime,
                                writeToAudioFile = writeToAudioFile,
                                renameAudioFile = writeToAudioFile && renameAudioFile,
                            )
                            onApply(patch)
                        },
                        enabled = canApply,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RgPlayerColors.BrightAccent,
                            contentColor = RgPlayerColors.OnBrightAccent,
                        ),
                    ) {
                        if (isApplying) {
                            CircularProgressIndicator(
                                color = RgPlayerColors.OnBrightAccent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("Confirm & Apply", fontWeight = FontWeight.Bold)
                    }
                }
        }
    }
}

@Composable
private fun MetadataFieldDiffRow(
    label: String,
    currentValue: String,
    proposedValue: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onProposedValueChange: (String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = RgPlayerColors.BackgroundBase,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = RgPlayerColors.BrightAccent,
                    checkmarkColor = RgPlayerColors.OnBrightAccent,
                    uncheckedColor = RgPlayerColors.EssentialSubdued,
                ),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (checked) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                    )
                    Text(
                        text = "Before: ${currentValue.ifBlank { "—" }}",
                        style = MaterialTheme.typography.labelSmall,
                        color = RgPlayerColors.EssentialSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedTextField(
                    value = proposedValue,
                    onValueChange = onProposedValueChange,
                    placeholder = { Text("Enter $label", color = RgPlayerColors.EssentialSubdued) },
                    singleLine = true,
                    colors = rgPlayerTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
fun SyncAndBackupDialog(
    syncStatus: SyncStatus,
    libraryRoots: List<Pair<String, String>>,
    scanProgress: ScanProgress,
    googleClientId: String?,
    onAddFolder: () -> Unit,
    onAddMediaStore: (() -> Unit)? = null,
    onRemoveFolder: (String) -> Unit,
    onRescan: () -> Unit,
    onExportLocalBackup: () -> Unit,
    onImportLocalBackup: () -> Unit,
    onSaveGoogleClientId: (String) -> Unit,
    onConnectGoogleDrive: () -> Unit,
    onSyncGoogleDriveNow: () -> Unit,
    onDisconnectGoogleDrive: () -> Unit,
    onDismiss: () -> Unit,
    accentTheme: AccentTheme = RgPlayerColors.activeAccentTheme,
    onSelectAccentTheme: ((AccentTheme) -> Unit)? = null,
    watermarkedTrackCount: Int = 0,
    onCleanWebsiteWatermarks: (() -> Unit)? = null,
    updateCheckState: UpdateCheckState = UpdateCheckState(),
    onCheckUpdates: (() -> Unit)? = null,
    hasBuiltInGoogleClientId: Boolean = false,
    syncFolderName: String? = null,
    syncFolderLastSyncedAt: Long? = null,
    isFolderSyncing: Boolean = false,
    onChooseSyncFolder: (() -> Unit)? = null,
    onSyncFolderNow: (() -> Unit)? = null,
    onDisconnectSyncFolder: (() -> Unit)? = null,
    userProfile: UserProfile? = null,
    onEditProfile: (() -> Unit)? = null,
    playbackSpeed: Float = 1.0f,
    onSelectPlaybackSpeed: ((Float) -> Unit)? = null,
    resumeBehavior: ContextResumeBehavior = ContextResumeBehavior.ASK,
    onSelectResumeBehavior: ((ContextResumeBehavior) -> Unit)? = null,
    syncProfileEnabled: Boolean = true,
    onToggleSyncProfile: ((Boolean) -> Unit)? = null,
    syncResumePointsEnabled: Boolean = true,
    onToggleSyncResumePoints: ((Boolean) -> Unit)? = null,
    fullScreen: Boolean = false,
    fullScreenModifier: Modifier = Modifier,
) {
    var clientIdInput by remember(googleClientId) { mutableStateOf(googleClientId.orEmpty()) }
    val isDriveConnected = !syncStatus.accountEmail.isNullOrBlank()
    val hasAnyGoogleClientId = hasBuiltInGoogleClientId || !googleClientId.isNullOrBlank()
    var showAdvancedOAuth by remember(hasAnyGoogleClientId) { mutableStateOf(!hasAnyGoogleClientId) }

    DialogOrFullScreenHost(
        fullScreen = fullScreen,
        dismissEnabled = true,
        onDismiss = onDismiss,
        dialogModifier = Modifier
            .fillMaxWidth(0.94f)
            .widthIn(max = 640.dp)
            .heightIn(max = 780.dp),
        fullScreenModifier = fullScreenModifier,
    ) {
        Column(modifier = if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (fullScreen) 8.dp else 20.dp,
                            end = 12.dp,
                            top = if (fullScreen) 10.dp else 16.dp,
                            bottom = 10.dp,
                        ),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (fullScreen) {
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back",
                                    tint = RgPlayerColors.EssentialBase,
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            text = if (fullScreen) "Sync & Cloud Backup" else "Settings, Library & Sync",
                            style = MaterialTheme.typography.titleLarge,
                            color = RgPlayerColors.EssentialBase,
                        )
                    }
                    if (!fullScreen) {
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        }
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Section -1: Synced User Profile (Name & Photo)
                    if (userProfile != null && onEditProfile != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RgPlayerColors.BackgroundBase,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                            ) {
                                UserProfileAvatar(
                                    profile = userProfile,
                                    size = 52.dp,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = null,
                                        tint = RgPlayerColors.BrightAccent,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = userProfile.displayName.ifBlank {
                                            syncStatus.accountEmail ?: "RG Player Profile"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = RgPlayerColors.EssentialBase,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = userProfile.bio.ifBlank {
                                            "Name & photo sync via Google Drive and .rgplayer backups"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RgPlayerColors.EssentialSecondary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onEditProfile,
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Edit Profile")
                                }
                            }
                        }
                    }

                    // Section 0: Accent Theme Switcher (RG Blue vs Emerald Green)
                    if (onSelectAccentTheme != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RgPlayerColors.BackgroundBase,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = "App Accent Theme",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RgPlayerColors.EssentialBase,
                                )
                                Text(
                                    text = "Switch live between RG Player Electric Azure and classic Emerald Green.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RgPlayerColors.EssentialSecondary,
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    AccentTheme.entries.forEach { option ->
                                        val isSelected = option == accentTheme
                                        val swatchColor = when (option) {
                                            AccentTheme.RG_BLUE -> RgPlayerColors.RgBlueAccent
                                            AccentTheme.EMERALD_GREEN -> RgPlayerColors.EmeraldGreenAccent
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isSelected) {
                                                swatchColor.copy(alpha = 0.16f)
                                            } else {
                                                RgPlayerColors.BackgroundElevated
                                            },
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) swatchColor else RgPlayerColors.Divider,
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onSelectAccentTheme(option) },
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(swatchColor),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (isSelected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = Color.Black,
                                                            modifier = Modifier.size(14.dp),
                                                        )
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = option.label,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.Bold,
                                                        color = RgPlayerColors.EssentialBase,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = option.subtitle,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = RgPlayerColors.EssentialSecondary,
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

                    // Website URL Cleaner Card
                    if (onCleanWebsiteWatermarks != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RgPlayerColors.BackgroundBase,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Website URL Tag Cleaner",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RgPlayerColors.EssentialBase,
                                    )
                                    Text(
                                        text = if (watermarkedTrackCount > 0) {
                                            "$watermarkedTrackCount tracks contain website URLs or promo handles in tags. Strip site links while keeping title & artist."
                                        } else {
                                            "No website URLs detected in your scanned track tags."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RgPlayerColors.EssentialSecondary,
                                    )
                                }
                                Button(
                                    onClick = onCleanWebsiteWatermarks,
                                    enabled = watermarkedTrackCount > 0,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RgPlayerColors.BrightAccent,
                                        contentColor = RgPlayerColors.OnBrightAccent,
                                    ),
                                ) {
                                    Text("Clean ($watermarkedTrackCount)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Section 0.5: Playback Speed & Playlist/Folder Resume Behavior
                    if (onSelectPlaybackSpeed != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RgPlayerColors.BackgroundBase,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Playback Speed",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = RgPlayerColors.EssentialBase,
                                        )
                                        Text(
                                            text = "Pitch-preserved playback (natural voice at faster speeds).",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RgPlayerColors.EssentialSecondary,
                                        )
                                    }
                                    Text(
                                        text = formatPlaybackSpeed(playbackSpeed),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = RgPlayerColors.BrightAccent,
                                    )
                                }
                                PlaybackSpeedSelectorRow(
                                    currentSpeed = playbackSpeed,
                                    onSelectSpeed = onSelectPlaybackSpeed,
                                )
                            }
                        }
                    }

                    if (onSelectResumeBehavior != null) {
                        ContextResumeSettingsCard(
                            selectedBehavior = resumeBehavior,
                            onSelectBehavior = onSelectResumeBehavior,
                            containerColor = RgPlayerColors.BackgroundBase,
                        )
                    }

                    // Section 1: Local Music Folders
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RgPlayerColors.BackgroundBase,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Folder,
                                    contentDescription = null,
                                    tint = RgPlayerColors.BrightAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "Local Music Folders",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RgPlayerColors.EssentialBase,
                                )
                            }
                            Text(
                                text = "Audio files stay 100% local on this device and are never uploaded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSecondary,
                            )

                            if (libraryRoots.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = RgPlayerColors.BackgroundElevated,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "No folders added yet. Add a music folder to index local tracks.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RgPlayerColors.EssentialSubdued,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    libraryRoots.forEach { (uri, displayName) ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(RgPlayerColors.BackgroundElevated)
                                                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Folder,
                                                contentDescription = null,
                                                tint = RgPlayerColors.EssentialSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = displayName.ifBlank { uri },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = RgPlayerColors.EssentialBase,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (displayName.isNotBlank() && displayName != uri) {
                                                    Text(
                                                        text = uri,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = RgPlayerColors.EssentialSubdued,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            IconButton(onClick = { onRemoveFolder(uri) }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Delete,
                                                    contentDescription = "Remove folder",
                                                    tint = RgPlayerColors.EssentialSecondary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Button(
                                    onClick = onAddFolder,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RgPlayerColors.BrightAccent,
                                        contentColor = RgPlayerColors.OnBrightAccent,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CreateNewFolder,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Folder", fontWeight = FontWeight.Bold)
                                }

                                OutlinedButton(
                                    onClick = onRescan,
                                    enabled = !scanProgress.isScanning,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = RgPlayerColors.EssentialBase,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Rescan")
                                }
                            }

                            if (onAddMediaStore != null) {
                                OutlinedButton(
                                    onClick = onAddMediaStore,
                                    enabled = !scanProgress.isScanning,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = RgPlayerColors.EssentialBase,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.LibraryMusic,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Scan Device Audio Library")
                                }
                            }

                            if (scanProgress.isScanning || scanProgress.scannedFiles > 0) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (scanProgress.isScanning) {
                                        if (scanProgress.totalFiles > 0) {
                                            val fraction = (scanProgress.scannedFiles.toFloat() / scanProgress.totalFiles.toFloat())
                                                .coerceIn(0f, 1f)
                                            LinearProgressIndicator(
                                                progress = { fraction },
                                                color = RgPlayerColors.BrightAccent,
                                                trackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(999.dp)),
                                            )
                                        } else {
                                            LinearProgressIndicator(
                                                color = RgPlayerColors.BrightAccent,
                                                trackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(4.dp)
                                                    .clip(RoundedCornerShape(999.dp)),
                                            )
                                        }
                                    }

                                    val summary = buildString {
                                        if (scanProgress.isScanning) {
                                            append("Scanning ")
                                        } else {
                                            append("Last scan: ")
                                        }
                                        append(scanProgress.scannedFiles)
                                        if (scanProgress.totalFiles > 0) {
                                            append("/${scanProgress.totalFiles}")
                                        }
                                        append(" files • +${scanProgress.newlyAdded} new • ${scanProgress.relinked} relinked")
                                    }
                                    Text(
                                        text = summary,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RgPlayerColors.BrightAccent,
                                    )
                                    if (scanProgress.isScanning && scanProgress.currentFile.isNotBlank()) {
                                        Text(
                                            text = scanProgress.currentFile,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RgPlayerColors.EssentialSubdued,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Section 2: Portable Local Database Transfer
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RgPlayerColors.BackgroundBase,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "Portable Local Database Transfer",
                                style = MaterialTheme.typography.titleMedium,
                                color = RgPlayerColors.EssentialBase,
                            )
                            Text(
                                text = "Export or merge your playlists, track metadata, offline lyrics, and optional profile or resume positions between devices without uploading audio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSecondary,
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                OutlinedButton(
                                    onClick = onExportLocalBackup,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = RgPlayerColors.EssentialBase,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Upload,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Export .rgplayer Backup",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onImportLocalBackup,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = RgPlayerColors.EssentialBase,
                                    ),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Import & Merge .rgplayer / .db",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    // Section 2B: Zero-Login Auto-Sync Folder (Google Drive Desktop, Syncthing, OneDrive, Dropbox)
                    if (onChooseSyncFolder != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RgPlayerColors.BackgroundBase,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = RgPlayerColors.BrightAccent,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = "Auto-Sync Folder (No Sign-In Needed)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RgPlayerColors.EssentialBase,
                                    )
                                }
                                Text(
                                    text = "Pick any folder synced by Google Drive Desktop, Syncthing, OneDrive, Dropbox, or iCloud. RG Player merges & updates rgplayer-sync.rgplayer automatically with zero login.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RgPlayerColors.EssentialSecondary,
                                )
                                if (!syncFolderName.isNullOrBlank()) {
                                    Text(
                                        text = "Linked folder: $syncFolderName • Last synced: ${formatSyncTimestamp(syncFolderLastSyncedAt)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RgPlayerColors.BrightAccent,
                                    )
                                }
                                if (isFolderSyncing) {
                                    LinearProgressIndicator(
                                        color = RgPlayerColors.BrightAccent,
                                        trackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    if (syncFolderName.isNullOrBlank()) {
                                        Button(
                                            onClick = onChooseSyncFolder,
                                            enabled = !isFolderSyncing,
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = RgPlayerColors.BrightAccent,
                                                contentColor = RgPlayerColors.OnBrightAccent,
                                            ),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.CreateNewFolder,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Choose Sync Folder", fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        if (onSyncFolderNow != null) {
                                            Button(
                                                onClick = onSyncFolderNow,
                                                enabled = !isFolderSyncing,
                                                shape = RoundedCornerShape(999.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = RgPlayerColors.BrightAccent,
                                                    contentColor = RgPlayerColors.OnBrightAccent,
                                                ),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Sync,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Sync Folder Now", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = onChooseSyncFolder,
                                            enabled = !isFolderSyncing,
                                            shape = RoundedCornerShape(999.dp),
                                        ) {
                                            Text("Change")
                                        }
                                        if (onDisconnectSyncFolder != null) {
                                            OutlinedButton(
                                                onClick = onDisconnectSyncFolder,
                                                enabled = !isFolderSyncing,
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, RgPlayerColors.Negative.copy(alpha = 0.6f)),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = RgPlayerColors.Negative,
                                                ),
                                            ) {
                                                Text("Remove")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Section 3: Google Drive Sync (DB, Playlists & Lyrics Only)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RgPlayerColors.BackgroundBase,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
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
                                ) {
                                    Icon(
                                        imageVector = if (isDriveConnected) {
                                            Icons.Rounded.CloudDone
                                        } else {
                                            Icons.Rounded.CloudOff
                                        },
                                        contentDescription = null,
                                        tint = if (isDriveConnected) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = "Google Drive Sync (Metadata & Preferences Only)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RgPlayerColors.EssentialBase,
                                    )
                                }
                            }

                            Text(
                                text = "Syncs playlists, covers, track metadata/hashes, offline lyrics, and—when enabled below—your profile (name, bio & photo) and playlist/folder resume positions in Drive's private appDataFolder. Audio files are never uploaded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSecondary,
                            )

                            if (onToggleSyncProfile != null || onToggleSyncResumePoints != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = RgPlayerColors.BackgroundElevated,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = "Included in Drive, Sync Folder & Backups",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = RgPlayerColors.EssentialBase,
                                        )
                                        if (onToggleSyncProfile != null) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onToggleSyncProfile(!syncProfileEnabled) },
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Sync Profile",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = RgPlayerColors.EssentialBase,
                                                    )
                                                    Text(
                                                        text = "Include display name, bio & avatar photo",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = RgPlayerColors.EssentialSecondary,
                                                    )
                                                }
                                                Switch(
                                                    checked = syncProfileEnabled,
                                                    onCheckedChange = onToggleSyncProfile,
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = RgPlayerColors.OnBrightAccent,
                                                        checkedTrackColor = RgPlayerColors.BrightAccent,
                                                    ),
                                                )
                                            }
                                        }
                                        if (onToggleSyncResumePoints != null) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { onToggleSyncResumePoints(!syncResumePointsEnabled) },
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Sync Resume Positions",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.Medium,
                                                        color = RgPlayerColors.EssentialBase,
                                                    )
                                                    Text(
                                                        text = "Include last played track & timestamp per playlist/folder",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = RgPlayerColors.EssentialSecondary,
                                                    )
                                                }
                                                Switch(
                                                    checked = syncResumePointsEnabled,
                                                    onCheckedChange = onToggleSyncResumePoints,
                                                    colors = SwitchDefaults.colors(
                                                        checkedThumbColor = RgPlayerColors.OnBrightAccent,
                                                        checkedTrackColor = RgPlayerColors.BrightAccent,
                                                    ),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Status & last sync row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isDriveConnected) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSubdued,
                                        ),
                                )
                                Text(
                                    text = if (isDriveConnected) {
                                        "Connected as ${syncStatus.accountEmail}"
                                    } else {
                                        "Not connected"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RgPlayerColors.EssentialBase,
                                )
                            }

                            Text(
                                text = "Last synced: ${formatSyncTimestamp(syncStatus.lastSyncedAt)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = RgPlayerColors.EssentialSecondary,
                            )

                            if (syncStatus.isSyncing) {
                                LinearProgressIndicator(
                                    color = RgPlayerColors.BrightAccent,
                                    trackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp)),
                                )
                            }

                            if (syncStatus.message.isNotBlank()) {
                                Text(
                                    text = syncStatus.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RgPlayerColors.Announcement,
                                )
                            }

                            if (!syncStatus.error.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = RgPlayerColors.Negative.copy(alpha = 0.18f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = syncStatus.error,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RgPlayerColors.EssentialBase,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }

                            // Connect / Sync / Disconnect actions (1-Click Sign in with Google)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (!isDriveConnected) {
                                    Button(
                                        onClick = onConnectGoogleDrive,
                                        enabled = !syncStatus.isSyncing && hasAnyGoogleClientId,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RgPlayerColors.BrightAccent,
                                            contentColor = RgPlayerColors.OnBrightAccent,
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CloudSync,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Sign in with Google", fontWeight = FontWeight.Bold)
                                    }
                                } else {
                                    Button(
                                        onClick = onSyncGoogleDriveNow,
                                        enabled = !syncStatus.isSyncing,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = RgPlayerColors.BrightAccent,
                                            contentColor = RgPlayerColors.OnBrightAccent,
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Sync Now", fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = onDisconnectGoogleDrive,
                                        enabled = !syncStatus.isSyncing,
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(1.dp, RgPlayerColors.Negative.copy(alpha = 0.6f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = RgPlayerColors.Negative,
                                        ),
                                    ) {
                                        Text("Disconnect")
                                    }
                                }
                            }

                            // Collapsible Advanced OAuth Client ID override (hidden by default when built-in ID is active)
                            TextButton(
                                onClick = { showAdvancedOAuth = !showAdvancedOAuth },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    text = if (showAdvancedOAuth) {
                                        "Hide custom Google OAuth Client ID"
                                    } else {
                                        "Advanced: Use custom Google OAuth Client ID"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RgPlayerColors.EssentialSecondary,
                                )
                            }

                            if (showAdvancedOAuth) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    OutlinedTextField(
                                        value = clientIdInput,
                                        onValueChange = { clientIdInput = it },
                                        label = { Text("Custom Google OAuth Client ID") },
                                        placeholder = {
                                            Text(
                                                "xxxx.apps.googleusercontent.com",
                                                color = RgPlayerColors.EssentialSubdued,
                                            )
                                        },
                                        singleLine = true,
                                        colors = rgPlayerTextFieldColors(),
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(
                                        onClick = { onSaveGoogleClientId(clientIdInput.trim()) },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = RgPlayerColors.EssentialBase,
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Save,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Save")
                                    }
                                }
                            }
                        }
                    }

                    // Section 4: About RG Player (Creator & GitHub Repository)
                    val uriHandler = LocalUriHandler.current
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RgPlayerColors.BackgroundBase,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = RgPlayerColors.BrightAccent,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "About ${RgPlayerAppInfo.APP_NAME}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RgPlayerColors.EssentialBase,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = RgPlayerColors.BrightAccent.copy(alpha = 0.16f),
                                ) {
                                    Text(
                                        text = "v${RgPlayerAppInfo.VERSION_NAME}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RgPlayerColors.BrightAccent,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            Text(
                                text = RgPlayerAppInfo.TAGLINE,
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSecondary,
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "Creator: @${RgPlayerAppInfo.GITHUB_OWNER}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RgPlayerColors.EssentialBase,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { runCatching { uriHandler.openUri(RgPlayerAppInfo.GITHUB_PROFILE_URL) } },
                                ) {
                                    Text(
                                        text = "GitHub Profile",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RgPlayerColors.BrightAccent,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "${RgPlayerAppInfo.GITHUB_OWNER}/${RgPlayerAppInfo.GITHUB_REPO_NAME}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RgPlayerColors.BrightAccent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                if (onCheckUpdates != null) {
                                    OutlinedButton(
                                        onClick = onCheckUpdates,
                                        enabled = updateCheckState.status != UpdateCheckStatus.CHECKING,
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = RgPlayerColors.BrightAccent,
                                        ),
                                    ) {
                                        if (updateCheckState.status == UpdateCheckStatus.CHECKING) {
                                            CircularProgressIndicator(
                                                color = RgPlayerColors.BrightAccent,
                                                strokeWidth = 2.dp,
                                                modifier = Modifier.size(14.dp),
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Checking…", fontWeight = FontWeight.SemiBold)
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Check Updates", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                OutlinedButton(
                                    onClick = { runCatching { uriHandler.openUri(RgPlayerAppInfo.GITHUB_REPO_URL) } },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        contentColor = RgPlayerColors.EssentialBase,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Repository", fontWeight = FontWeight.SemiBold)
                                }
                            }

                            when (updateCheckState.status) {
                                UpdateCheckStatus.UP_TO_DATE -> {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = RgPlayerColors.BrightAccent.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = "You're up to date (v${updateCheckState.currentVersion}).",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = RgPlayerColors.BrightAccent,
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
                                                text = "New version available: v${updateCheckState.latestVersion}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = RgPlayerColors.EssentialBase,
                                            )
                                            if (updateCheckState.releaseNotes.isNotBlank()) {
                                                Text(
                                                    text = updateCheckState.releaseNotes,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = RgPlayerColors.EssentialSecondary,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Button(
                                                    onClick = {
                                                        runCatching { uriHandler.openUri(updateCheckState.directDownloadUrl) }
                                                    },
                                                    shape = RoundedCornerShape(999.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = RgPlayerColors.BrightAccent,
                                                        contentColor = RgPlayerColors.OnBrightAccent,
                                                    ),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Download,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Download Update", fontWeight = FontWeight.Bold)
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        runCatching { uriHandler.openUri(updateCheckState.releaseUrl) }
                                                    },
                                                    shape = RoundedCornerShape(999.dp),
                                                ) {
                                                    Text("View Release")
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
                                            text = updateCheckState.errorMessage ?: "Unable to check for updates.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RgPlayerColors.EssentialBase,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        )
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }

                if (!fullScreen) {
                    HorizontalDivider(color = RgPlayerColors.Divider)

                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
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

private fun formatSyncTimestamp(epochMs: Long?): String {
    if (epochMs == null || epochMs <= 0L) return "Never"
    val formatter = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault())
    return formatter.format(Date(epochMs))
}

private enum class BatchMetadataScopeMode(val label: String) {
    ALL_LIBRARY("All Library"),
    WATERMARKED_ONLY("Watermarked Only"),
    BY_FOLDER("By Folder"),
    BY_PLAYLIST("By Playlist"),
}

@Composable
fun BatchMetadataFixerDialog(
    batchState: BatchMetadataState,
    allTracks: List<Track>,
    playlists: List<Playlist>,
    folderPrefixes: List<String>,
    onStartScan: (tracks: List<Track>, scopeLabel: String) -> Unit,
    onSetItemAction: (trackId: String, action: BatchMetadataAction) -> Unit,
    onApplyAll: (writeToAudioFiles: Boolean, renameAudioFiles: Boolean) -> Unit,
    onInspectSingleTrack: (Track) -> Unit,
    onDismiss: () -> Unit,
    playlistTracksProvider: (String) -> List<Track> = { emptyList() },
    fullScreen: Boolean = false,
    fullScreenModifier: Modifier = Modifier,
) {
    val initialMode = remember(batchState.initialPlaylistId, batchState.initialFolderPrefix) {
        when {
            !batchState.initialPlaylistId.isNullOrBlank() -> BatchMetadataScopeMode.BY_PLAYLIST
            !batchState.initialFolderPrefix.isNullOrBlank() -> BatchMetadataScopeMode.BY_FOLDER
            else -> BatchMetadataScopeMode.ALL_LIBRARY
        }
    }
    var selectedScopeMode by remember(initialMode) { mutableStateOf(initialMode) }
    var selectedFolder by remember(folderPrefixes, batchState.initialFolderPrefix) {
        mutableStateOf(
            batchState.initialFolderPrefix?.takeIf { it.isNotBlank() } ?: folderPrefixes.firstOrNull(),
        )
    }
    var selectedPlaylistId by remember(playlists, batchState.initialPlaylistId) {
        mutableStateOf(
            batchState.initialPlaylistId?.takeIf { id -> playlists.any { it.id == id } }
                ?: playlists.firstOrNull()?.id,
        )
    }
    // Default ON: update embedded tags and rename files to standard "Artist - Title.ext"
    var writeToAudioFiles by remember { mutableStateOf(true) }
    var renameAudioFiles by remember { mutableStateOf(true) }

    val watermarkedTracks = remember(allTracks) {
        allTracks.filter { MetadataSanitizer.hasWebsiteArtifacts(it) }
    }

    val selectedPlaylist = remember(playlists, selectedPlaylistId) {
        playlists.firstOrNull { it.id == selectedPlaylistId }
    }

    val scopedTracks = remember(
        selectedScopeMode,
        allTracks,
        watermarkedTracks,
        selectedFolder,
        selectedPlaylistId,
        playlistTracksProvider,
    ) {
        when (selectedScopeMode) {
            BatchMetadataScopeMode.ALL_LIBRARY -> allTracks
            BatchMetadataScopeMode.WATERMARKED_ONLY -> watermarkedTracks
            BatchMetadataScopeMode.BY_FOLDER -> {
                val folder = selectedFolder?.replace('\\', '/')?.trim('/')
                if (folder.isNullOrBlank()) {
                    emptyList()
                } else {
                    allTracks.filter { track ->
                        val rel = track.relativePath.replace('\\', '/').trim('/')
                        val uriNorm = track.localUri.replace('\\', '/').trim('/')
                        rel.equals(folder, ignoreCase = true) ||
                            rel.startsWith("$folder/", ignoreCase = true) ||
                            uriNorm.contains("/$folder/", ignoreCase = true) ||
                            uriNorm.endsWith("/$folder", ignoreCase = true)
                    }
                }
            }

            BatchMetadataScopeMode.BY_PLAYLIST -> {
                val playlistId = selectedPlaylistId
                if (playlistId.isNullOrBlank()) {
                    emptyList()
                } else {
                    playlistTracksProvider(playlistId)
                }
            }
        }
    }

    val resolvedScopeLabel = when (selectedScopeMode) {
        BatchMetadataScopeMode.ALL_LIBRARY -> "All Library"
        BatchMetadataScopeMode.WATERMARKED_ONLY -> "Watermarked Only"
        BatchMetadataScopeMode.BY_FOLDER -> selectedFolder?.let { "Folder: $it" } ?: "By Folder"
        BatchMetadataScopeMode.BY_PLAYLIST -> selectedPlaylist?.let { "Playlist: ${it.name}" } ?: "By Playlist"
    }

    val highConfidenceCount = remember(batchState.items) {
        batchState.items.count { it.bestProposal != null && it.confidencePercent >= 75 }
    }
    val siteLinkCleanupOnlyCount = remember(batchState.items) {
        batchState.items.count { it.action == BatchMetadataAction.CLEAN_SITE_LINKS_ONLY }
    }
    val protectedOrSkippedCount = remember(batchState.items) {
        batchState.items.count { it.action == BatchMetadataAction.SKIP }
    }
    val approvedCount = remember(batchState.items) {
        batchState.items.count { it.action != BatchMetadataAction.SKIP }
    }

    val isBusy = batchState.isScanning || batchState.isApplying

    DialogOrFullScreenHost(
        fullScreen = fullScreen,
        dismissEnabled = !isBusy,
        onDismiss = onDismiss,
        dialogModifier = Modifier
            .widthIn(max = 780.dp)
            .heightIn(max = 820.dp)
            .fillMaxWidth(0.95f),
        fullScreenModifier = fullScreenModifier,
        dialogCornerRadius = 16.dp,
    ) {
        Column(modifier = if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (fullScreen) 8.dp else 20.dp,
                            end = if (fullScreen) 16.dp else 20.dp,
                            top = if (fullScreen) 10.dp else 16.dp,
                            bottom = if (fullScreen) 12.dp else 16.dp,
                        ),
                ) {
                    if (fullScreen) {
                        IconButton(
                            onClick = onDismiss,
                            enabled = !isBusy,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = RgPlayerColors.EssentialBase,
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (fullScreen) "Batch Fix Tags & Covers" else "Batch Fix Metadata & Covers",
                            style = MaterialTheme.typography.titleLarge,
                            color = RgPlayerColors.EssentialBase,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Fix all tracks, a specific folder, or a playlist in one pass. Online lookup queries iTunes, MusicBrainz & Deezer; matches below 75% are protected automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RgPlayerColors.EssentialSecondary,
                        )
                    }
                    if (!fullScreen) {
                        IconButton(
                            onClick = onDismiss,
                            enabled = !isBusy,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close",
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        }
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                // Scope Selector Section
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RgPlayerColors.BackgroundBase.copy(alpha = 0.55f))
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(BatchMetadataScopeMode.entries) { mode ->
                            val selected = selectedScopeMode == mode
                            val label = when (mode) {
                                BatchMetadataScopeMode.ALL_LIBRARY -> "${mode.label} (${allTracks.size})"
                                BatchMetadataScopeMode.WATERMARKED_ONLY -> "${mode.label} (${watermarkedTracks.size})"
                                BatchMetadataScopeMode.BY_FOLDER -> mode.label
                                BatchMetadataScopeMode.BY_PLAYLIST -> mode.label
                            }
                            BatchScopeChip(
                                label = label,
                                selected = selected,
                                enabled = !isBusy,
                                onClick = { selectedScopeMode = mode },
                            )
                        }
                    }

                    if (selectedScopeMode == BatchMetadataScopeMode.BY_FOLDER) {
                        if (folderPrefixes.isEmpty()) {
                            Text(
                                text = "No scanned folders found yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSubdued,
                            )
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(folderPrefixes) { folder ->
                                    BatchScopeChip(
                                        label = folder,
                                        selected = selectedFolder == folder,
                                        enabled = !isBusy,
                                        isSecondary = true,
                                        onClick = { selectedFolder = folder },
                                    )
                                }
                            }
                        }
                    }

                    if (selectedScopeMode == BatchMetadataScopeMode.BY_PLAYLIST) {
                        if (playlists.isEmpty()) {
                            Text(
                                text = "No playlists available yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSubdued,
                            )
                        } else {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(playlists, key = { it.id }) { playlist ->
                                    BatchScopeChip(
                                        label = "${playlist.name} (${playlist.trackCount})",
                                        selected = selectedPlaylistId == playlist.id,
                                        enabled = !isBusy,
                                        isSecondary = true,
                                        onClick = { selectedPlaylistId = playlist.id },
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Button(
                            onClick = { onStartScan(scopedTracks, resolvedScopeLabel) },
                            enabled = scopedTracks.isNotEmpty() && !isBusy,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.BrightAccent,
                                contentColor = RgPlayerColors.OnBrightAccent,
                            ),
                        ) {
                            if (batchState.isScanning) {
                                CircularProgressIndicator(
                                    color = RgPlayerColors.OnBrightAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Scanning ${batchState.scannedCount} / ${batchState.totalCount}...",
                                    fontWeight = FontWeight.Bold,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Scan ${scopedTracks.size} Track${if (scopedTracks.size == 1) "" else "s"} Online",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        if (batchState.isScanning) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = "Scanning ${batchState.scannedCount} / ${batchState.totalCount}... (${batchState.scopeLabel})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RgPlayerColors.EssentialSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (batchState.totalCount > 0) {
                                    LinearProgressIndicator(
                                        progress = {
                                            (batchState.scannedCount.toFloat() / batchState.totalCount.toFloat())
                                                .coerceIn(0f, 1f)
                                        },
                                        color = RgPlayerColors.BrightAccent,
                                        trackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        color = RgPlayerColors.BrightAccent,
                                        trackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(999.dp)),
                                    )
                                }
                            }
                        } else if (batchState.items.isNotEmpty()) {
                            Text(
                                text = "Last scan: ${batchState.scopeLabel} (${batchState.items.size} reviewed)",
                                style = MaterialTheme.typography.labelSmall,
                                color = RgPlayerColors.EssentialSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                // Results Review List
                Column(
                    modifier = Modifier
                        .weight(1f, fill = fullScreen)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (batchState.items.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RgPlayerColors.BackgroundBase,
                            border = BorderStroke(1.dp, RgPlayerColors.Divider),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(18.dp),
                            ) {
                                Text(
                                    text = if (batchState.isScanning) {
                                        "Scanning selected tracks online..."
                                    } else {
                                        "Choose a scope above and run a batch scan"
                                    },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RgPlayerColors.EssentialBase,
                                )
                                Text(
                                    text = if (batchState.isScanning) {
                                        "Matching titles, artists, albums, and cover art while automatically guarding low-confidence hits."
                                    } else {
                                        "High-confidence matches (≥75%) are staged automatically, watermarked tracks without strong matches default to site-link cleanup, and uncertain tracks stay protected until you approve them."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RgPlayerColors.EssentialSecondary,
                                )
                            }
                        }
                    } else {
                        // Summary pills
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            item {
                                BatchSummaryPill(
                                    text = "High Confidence (≥75%): $highConfidenceCount",
                                    accentColor = RgPlayerColors.BrightAccent,
                                )
                            }
                            item {
                                BatchSummaryPill(
                                    text = "Site-Link Cleanup Only: $siteLinkCleanupOnlyCount",
                                    accentColor = RgPlayerColors.Warning,
                                )
                            }
                            item {
                                BatchSummaryPill(
                                    text = "Protected / Skipped: $protectedOrSkippedCount",
                                    accentColor = RgPlayerColors.EssentialSecondary,
                                )
                            }
                        }

                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 4.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            items(
                                items = batchState.items,
                                key = { it.track.id },
                            ) { item ->
                                BatchMetadataItemCard(
                                    item = item,
                                    enabled = !isBusy,
                                    showRenamedFilePreview = writeToAudioFiles && renameAudioFiles,
                                    onSetAction = { action -> onSetItemAction(item.track.id, action) },
                                    onInspectSingleTrack = { onInspectSingleTrack(item.track) },
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = RgPlayerColors.Divider)

                // Footer
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RgPlayerColors.BackgroundBase,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !batchState.isApplying) {
                                writeToAudioFiles = !writeToAudioFiles
                            },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Write directly to source audio files (ID3 / FLAC / M4A / M4B)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = RgPlayerColors.EssentialBase,
                                )
                                Text(
                                    text = "Updates embedded tags directly in your audio files rather than synced database overrides",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RgPlayerColors.EssentialSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = writeToAudioFiles,
                                onCheckedChange = { writeToAudioFiles = it },
                                enabled = !batchState.isApplying,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = RgPlayerColors.OnBrightAccent,
                                    checkedTrackColor = RgPlayerColors.BrightAccent,
                                    uncheckedThumbColor = RgPlayerColors.EssentialSecondary,
                                    uncheckedTrackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                ),
                            )
                        }
                    }

                    if (writeToAudioFiles) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RgPlayerColors.BackgroundBase,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !batchState.isApplying) {
                                    renameAudioFiles = !renameAudioFiles
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Rename audio files to Artist - Title.ext",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = RgPlayerColors.EssentialBase,
                                    )
                                    Text(
                                        text = "Uses standard naming (e.g. ABBA - Money, Money, Money.mp3, Artist - Title (feat. Guest).mp3) while keeping tags separate",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RgPlayerColors.EssentialSecondary,
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Switch(
                                    checked = renameAudioFiles,
                                    onCheckedChange = { renameAudioFiles = it },
                                    enabled = !batchState.isApplying,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = RgPlayerColors.OnBrightAccent,
                                        checkedTrackColor = RgPlayerColors.BrightAccent,
                                        uncheckedThumbColor = RgPlayerColors.EssentialSecondary,
                                        uncheckedTrackColor = RgPlayerColors.BackgroundElevatedHighlight,
                                    ),
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isBusy,
                        ) {
                            Text("Cancel", color = RgPlayerColors.EssentialSecondary)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = { onApplyAll(writeToAudioFiles, writeToAudioFiles && renameAudioFiles) },
                            enabled = approvedCount > 0 && !isBusy,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RgPlayerColors.BrightAccent,
                                contentColor = RgPlayerColors.OnBrightAccent,
                            ),
                        ) {
                            if (batchState.isApplying) {
                                CircularProgressIndicator(
                                    color = RgPlayerColors.OnBrightAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Applying ${batchState.appliedCount} / $approvedCount...",
                                    fontWeight = FontWeight.Bold,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Apply Approved ($approvedCount)",
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
        }
    }
}

@Composable
private fun BatchScopeChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    isSecondary: Boolean = false,
    onClick: () -> Unit,
) {
    val containerColor = when {
        selected && !isSecondary -> RgPlayerColors.BrightAccent
        selected && isSecondary -> RgPlayerColors.BrightAccent.copy(alpha = 0.22f)
        else -> RgPlayerColors.BackgroundElevatedHighlight
    }
    val contentColor = when {
        selected && !isSecondary -> RgPlayerColors.OnBrightAccent
        selected && isSecondary -> RgPlayerColors.BrightAccent
        else -> RgPlayerColors.EssentialBase
    }
    val border = if (selected && isSecondary) {
        BorderStroke(1.dp, RgPlayerColors.BrightAccent.copy(alpha = 0.8f))
    } else {
        null
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = border,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (enabled) contentColor else contentColor.copy(alpha = 0.5f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun BatchSummaryPill(
    text: String,
    accentColor: Color,
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun BatchMetadataItemCard(
    item: BatchMetadataItem,
    enabled: Boolean,
    showRenamedFilePreview: Boolean = false,
    onSetAction: (BatchMetadataAction) -> Unit,
    onInspectSingleTrack: () -> Unit,
) {
    val confidenceColor = when {
        item.bestProposal == null -> RgPlayerColors.Negative
        item.confidencePercent >= 75 -> RgPlayerColors.BrightAccent
        item.confidencePercent >= 55 -> RgPlayerColors.Warning
        else -> RgPlayerColors.Negative
    }
    val confidenceText = if (item.bestProposal != null) {
        "${item.confidencePercent}%"
    } else {
        "No match"
    }

    val cardBorderColor = when (item.action) {
        BatchMetadataAction.APPLY_MATCH -> if (item.confidencePercent < 55) {
            RgPlayerColors.Negative.copy(alpha = 0.65f)
        } else {
            RgPlayerColors.BrightAccent.copy(alpha = 0.45f)
        }

        BatchMetadataAction.CLEAN_SITE_LINKS_ONLY -> RgPlayerColors.Warning.copy(alpha = 0.5f)
        BatchMetadataAction.SKIP -> RgPlayerColors.Divider
    }

    val targetFilePreview = remember(item, showRenamedFilePreview) {
        if (!showRenamedFilePreview || item.action == BatchMetadataAction.SKIP) {
            null
        } else {
            val (tArtist, tTitle, tAlbumArtist) = when (item.action) {
                BatchMetadataAction.APPLY_MATCH -> {
                    val p = item.bestProposal
                    Triple(
                        p?.artist?.takeIf { it.isNotBlank() } ?: item.cleanedArtist,
                        p?.title?.takeIf { it.isNotBlank() } ?: item.cleanedTitle,
                        p?.albumArtist?.takeIf { it.isNotBlank() } ?: item.track.albumArtist,
                    )
                }
                BatchMetadataAction.CLEAN_SITE_LINKS_ONLY ->
                    Triple(item.cleanedArtist, item.cleanedTitle, item.track.albumArtist)
                BatchMetadataAction.SKIP -> Triple("", "", "")
            }
            AudioFileNamer.buildStandardFileName(
                title = tTitle,
                artist = tArtist,
                originalFileName = item.track.fileName,
                albumArtist = tAlbumArtist,
            )
        }
    }

    val previewText = when (item.action) {
        BatchMetadataAction.APPLY_MATCH -> {
            val proposal = item.bestProposal
            val targetArtist = proposal?.artist?.takeIf { it.isNotBlank() } ?: item.cleanedArtist
            val targetTitle = proposal?.title?.takeIf { it.isNotBlank() } ?: item.cleanedTitle
            val coverSuffix = if (!proposal?.artworkUrl.isNullOrBlank()) " (+Cover)" else ""
            "Apply Match: $targetArtist — $targetTitle$coverSuffix"
        }

        BatchMetadataAction.CLEAN_SITE_LINKS_ONLY ->
            "Strip Site Links Only: ${item.cleanedArtist} — ${item.cleanedTitle}"

        BatchMetadataAction.SKIP ->
            "Skipped — Untouched"
    }

    val previewColor = when (item.action) {
        BatchMetadataAction.APPLY_MATCH -> if (item.confidencePercent >= 75) {
            RgPlayerColors.BrightAccent
        } else {
            RgPlayerColors.Warning
        }

        BatchMetadataAction.CLEAN_SITE_LINKS_ONLY -> RgPlayerColors.Warning
        BatchMetadataAction.SKIP -> RgPlayerColors.EssentialSubdued
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = RgPlayerColors.BackgroundBase,
        border = BorderStroke(1.dp, cardBorderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TrackArtwork(
                    artworkPath = item.track.artworkPath,
                    title = item.track.title,
                    size = 38.dp,
                    cornerRadius = 5.dp,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${item.track.artist} — ${item.track.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = RgPlayerColors.EssentialBase,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.track.fileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = RgPlayerColors.EssentialSubdued,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = confidenceColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, confidenceColor.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = confidenceText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = confidenceColor,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                    )
                }

                IconButton(
                    onClick = onInspectSingleTrack,
                    enabled = enabled,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Inspect & edit single track",
                        tint = RgPlayerColors.EssentialSecondary,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = previewColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!targetFilePreview.isNullOrBlank() && targetFilePreview != item.track.fileName) {
                    Text(
                        text = "File → $targetFilePreview",
                        style = MaterialTheme.typography.labelSmall,
                        color = RgPlayerColors.BrightAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (item.statusNote.isNotBlank()) {
                    Text(
                        text = item.statusNote,
                        style = MaterialTheme.typography.labelSmall,
                        color = RgPlayerColors.EssentialSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (item.bestProposal != null) {
                    item(key = "apply") {
                        val isLowConfidence = item.confidencePercent < 55
                        val applyLabel = if (isLowConfidence) {
                            "Force Apply (${item.confidencePercent}%)"
                        } else {
                            "Apply Match"
                        }
                        val activeTint = when {
                            isLowConfidence -> RgPlayerColors.Warning
                            item.confidencePercent < 75 -> RgPlayerColors.Warning
                            else -> RgPlayerColors.BrightAccent
                        }
                        BatchItemActionChip(
                            label = applyLabel,
                            selected = item.action == BatchMetadataAction.APPLY_MATCH,
                            selectedColor = activeTint,
                            unselectedBorderColor = if (isLowConfidence) {
                                RgPlayerColors.Warning.copy(alpha = 0.45f)
                            } else {
                                RgPlayerColors.Divider
                            },
                            unselectedTextColor = if (isLowConfidence) {
                                RgPlayerColors.Warning
                            } else {
                                RgPlayerColors.EssentialSecondary
                            },
                            enabled = enabled,
                            onClick = { onSetAction(BatchMetadataAction.APPLY_MATCH) },
                        )
                    }
                }

                if (item.hasWebsiteWatermarks) {
                    item(key = "clean") {
                        BatchItemActionChip(
                            label = "Strip Site Links",
                            selected = item.action == BatchMetadataAction.CLEAN_SITE_LINKS_ONLY,
                            selectedColor = RgPlayerColors.Warning,
                            enabled = enabled,
                            onClick = { onSetAction(BatchMetadataAction.CLEAN_SITE_LINKS_ONLY) },
                        )
                    }
                }

                item(key = "skip") {
                    BatchItemActionChip(
                        label = "Skip",
                        selected = item.action == BatchMetadataAction.SKIP,
                        selectedColor = RgPlayerColors.EssentialSecondary,
                        enabled = enabled,
                        onClick = { onSetAction(BatchMetadataAction.SKIP) },
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchItemActionChip(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    enabled: Boolean,
    unselectedBorderColor: Color = RgPlayerColors.Divider,
    unselectedTextColor: Color = RgPlayerColors.EssentialSecondary,
    onClick: () -> Unit,
) {
    val bgColor = if (selected) {
        selectedColor.copy(alpha = 0.2f)
    } else {
        RgPlayerColors.BackgroundElevated
    }
    val borderColor = if (selected) {
        selectedColor.copy(alpha = 0.85f)
    } else {
        unselectedBorderColor
    }
    val textColor = if (selected) selectedColor else unselectedTextColor

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (enabled) textColor else textColor.copy(alpha = 0.45f),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
        )
    }
}
