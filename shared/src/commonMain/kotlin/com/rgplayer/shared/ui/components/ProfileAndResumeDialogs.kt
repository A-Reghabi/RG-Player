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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rgplayer.shared.model.ContextResumeBehavior
import com.rgplayer.shared.model.PendingResumePrompt
import com.rgplayer.shared.model.PlaybackContextType
import com.rgplayer.shared.model.UserProfile
import com.rgplayer.shared.ui.theme.RgPlayerColors
import com.rgplayer.shared.ui.theme.RgPlayerDimens
import com.rgplayer.shared.ui.util.decodeImageBitmap
import com.rgplayer.shared.ui.util.formatDuration
import com.rgplayer.shared.ui.util.loadImageBitmapFromFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

val PLAYBACK_SPEED_PRESETS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

fun formatPlaybackSpeed(speed: Float): String {
    val rounded = (kotlin.math.round(speed * 100f) / 100f)
    return when {
        abs(rounded - rounded.toInt().toFloat()) < 0.005f -> "${rounded.toInt()}x"
        abs(rounded * 10f - kotlin.math.round(rounded * 10f)) < 0.05f -> "${"%.1f".format(java.util.Locale.US, rounded)}x"
        else -> "${"%.2f".format(java.util.Locale.US, rounded)}x"
    }
}

@Composable
private fun rememberProfileAvatarBitmap(avatarPath: String?, maxSizePx: Int): ImageBitmap? {
    val cached = remember(avatarPath) {
        avatarPath?.takeIf { it.isNotBlank() }?.let { ArtworkBitmapCache.get(it) }
    }
    val bitmap by produceState<ImageBitmap?>(initialValue = cached, key1 = avatarPath, key2 = maxSizePx) {
        val path = avatarPath?.takeIf { it.isNotBlank() }
        if (path == null) {
            value = null
            return@produceState
        }
        val existing = ArtworkBitmapCache.get(path)
        if (existing != null) {
            value = existing
            return@produceState
        }
        val loaded = withContext(Dispatchers.IO) { loadImageBitmapFromFile(path, maxSizePx) }
        if (loaded != null) {
            ArtworkBitmapCache.put(path, loaded)
        }
        value = loaded
    }
    return bitmap
}

@Composable
fun UserProfileAvatar(
    profile: UserProfile,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier,
    fallbackContent: @Composable () -> Unit,
) {
    val bitmap = rememberProfileAvatarBitmap(profile.avatarPath, maxSizePx = (size.value * 3).toInt().coerceIn(96, 384))
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(RgPlayerColors.BackgroundElevatedHighlight),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = profile.displayName.ifBlank { "Profile" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            fallbackContent()
        }
    }
}

@Composable
fun PlaybackSpeedSelectorRow(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        items(PLAYBACK_SPEED_PRESETS) { speed ->
            val selected = abs(currentSpeed - speed) < 0.02f
            Surface(
                shape = CircleShape,
                color = if (selected) RgPlayerColors.BrightAccent else RgPlayerColors.BackgroundElevatedHighlight,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onSelectSpeed(speed) },
            ) {
                Text(
                    text = formatPlaybackSpeed(speed),
                    color = if (selected) RgPlayerColors.OnBrightAccent else RgPlayerColors.EssentialBase,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
}

@Composable
fun PlaybackSpeedDialog(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = RgPlayerColors.BackgroundElevated,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 420.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(
                                text = "Playback Speed",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = RgPlayerColors.EssentialBase,
                            )
                            Text(
                                text = "Pitch-preserved • natural voice at any speed",
                                style = MaterialTheme.typography.bodySmall,
                                color = RgPlayerColors.EssentialSecondary,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = RgPlayerColors.EssentialSecondary,
                        )
                    }
                }

                PlaybackSpeedSelectorRow(
                    currentSpeed = currentSpeed,
                    onSelectSpeed = { onSelectSpeed(it) },
                )

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = { onSelectSpeed(1.0f) }) {
                        Text("Reset to 1x", color = RgPlayerColors.EssentialSecondary)
                    }
                    Button(
                        onClick = onDismiss,
                        shape = CircleShape,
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
fun ContextResumeSettingsCard(
    selectedBehavior: ContextResumeBehavior,
    onSelectBehavior: (ContextResumeBehavior) -> Unit,
    containerColor: Color = RgPlayerColors.BackgroundBase,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = RgPlayerColors.BrightAccent,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "Playlist & Folder Resume",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = RgPlayerColors.EssentialBase,
                )
            }
            Text(
                text = "When entering a playlist or folder, choose what to do with the last played song and timestamp:",
                style = MaterialTheme.typography.bodySmall,
                color = RgPlayerColors.EssentialSecondary,
            )
            Spacer(Modifier.height(2.dp))

            ContextResumeBehavior.entries.forEach { option ->
                val selected = option == selectedBehavior
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) RgPlayerColors.BrightAccent.copy(alpha = 0.12f) else Color.Transparent,
                        )
                        .clickable { onSelectBehavior(option) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelectBehavior(option) },
                        colors = RadioButtonDefaults.colors(
                            selectedColor = RgPlayerColors.BrightAccent,
                            unselectedColor = RgPlayerColors.EssentialSecondary,
                        ),
                    )
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = option.label,
                            color = RgPlayerColors.EssentialBase,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                        Text(
                            text = option.subtitle,
                            color = RgPlayerColors.EssentialSecondary,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ContextResumePromptDialog(
    prompt: PendingResumePrompt,
    onContinue: () -> Unit,
    onStartFresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val contextLabel = if (prompt.contextType == PlaybackContextType.FOLDER) "Folder" else "Playlist"
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = RgPlayerColors.BackgroundElevated,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .widthIn(max = 440.dp),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = RgPlayerColors.BrightAccent,
                        modifier = Modifier.size(22.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Continue where you left off?",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = RgPlayerColors.EssentialBase,
                        )
                        Text(
                            text = "$contextLabel • ${prompt.contextTitle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = RgPlayerColors.EssentialSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RgPlayerColors.BackgroundBase,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        TrackArtwork(
                            artworkPath = prompt.track.artworkPath,
                            title = prompt.track.title,
                            size = 52.dp,
                            cornerRadius = 6.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prompt.track.title,
                                color = RgPlayerColors.EssentialBase,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = prompt.track.artist.ifBlank { "Unknown Artist" },
                                color = RgPlayerColors.EssentialSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Last position: ${formatDuration(prompt.positionMs)}",
                                color = RgPlayerColors.BrightAccent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TextButton(onClick = onStartFresh) {
                        Text("Ignore", color = RgPlayerColors.EssentialSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onContinue,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RgPlayerColors.BrightAccent,
                            contentColor = RgPlayerColors.OnBrightAccent,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Continue", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun UserProfileEditorDialog(
    profile: UserProfile,
    connectedEmail: String?,
    onPickAvatarImage: (suspend () -> ByteArray?)? = null,
    onSave: (displayName: String, bio: String, avatarBytes: ByteArray?, clearAvatar: Boolean) -> Unit,
    onDismiss: () -> Unit,
    fullScreen: Boolean = false,
    fullScreenModifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    var displayName by remember(profile.updatedAt, profile.displayName) { mutableStateOf(profile.displayName) }
    var bio by remember(profile.updatedAt, profile.bio) { mutableStateOf(profile.bio) }
    var pendingAvatarBytes by remember(profile.updatedAt) { mutableStateOf<ByteArray?>(null) }
    var clearAvatar by remember(profile.updatedAt) { mutableStateOf(false) }

    val pendingBitmap = remember(pendingAvatarBytes) {
        pendingAvatarBytes?.let { decodeImageBitmap(it) }
    }
    val existingBitmap = rememberProfileAvatarBitmap(
        if (clearAvatar) null else profile.avatarPath,
        maxSizePx = 320,
    )

    val hostContent: @Composable () -> Unit = {
        Column(modifier = if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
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
                        text = "Edit Profile",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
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
                    .weight(1f, fill = fullScreen)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Avatar picker preview
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clip(CircleShape)
                        .background(RgPlayerColors.BackgroundBase)
                        .clickable(enabled = onPickAvatarImage != null) {
                            coroutineScope.launch {
                                val bytes = onPickAvatarImage?.invoke()
                                if (bytes != null && bytes.isNotEmpty()) {
                                    pendingAvatarBytes = bytes
                                    clearAvatar = false
                                }
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val activeBitmap = pendingBitmap ?: existingBitmap
                    if (activeBitmap != null) {
                        Image(
                            bitmap = activeBitmap,
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = RgPlayerColors.EssentialSecondary,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onPickAvatarImage != null) {
                        OutlinedButton(
                            onClick = {
                                coroutineScope.launch {
                                    val bytes = onPickAvatarImage.invoke()
                                    if (bytes != null && bytes.isNotEmpty()) {
                                        pendingAvatarBytes = bytes
                                        clearAvatar = false
                                    }
                                }
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Choose Photo", fontSize = 12.sp)
                        }
                    }
                    if (pendingBitmap != null || existingBitmap != null) {
                        OutlinedButton(
                            onClick = {
                                pendingAvatarBytes = null
                                clearAvatar = true
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Remove", fontSize = 12.sp)
                        }
                    }
                }

                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    placeholder = { Text(connectedEmail ?: "Your Name") },
                    singleLine = true,
                    colors = rgPlayerTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Status / Bio (optional)") },
                    placeholder = { Text("Listening offline on RG Player") },
                    maxLines = 2,
                    colors = rgPlayerTextFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RgPlayerColors.BackgroundBase,
                    border = BorderStroke(1.dp, RgPlayerColors.Divider),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (!connectedEmail.isNullOrBlank()) {
                            "Signed in as $connectedEmail • Your profile name and photo sync with Google Drive on next sync."
                        } else {
                            "Saved locally now and automatically included whenever you sync via Google Drive, Sync Folder, or .rgplayer backup."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = RgPlayerColors.EssentialSecondary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            HorizontalDivider(color = RgPlayerColors.Divider)

            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = RgPlayerColors.EssentialSecondary)
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = {
                        onSave(displayName, bio, pendingAvatarBytes, clearAvatar)
                        onDismiss()
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RgPlayerColors.BrightAccent,
                        contentColor = RgPlayerColors.OnBrightAccent,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Save Profile", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (fullScreen) {
        Surface(
            color = RgPlayerColors.BackgroundElevated,
            modifier = Modifier
                .fillMaxSize()
                .then(fullScreenModifier),
        ) {
            hostContent()
        }
    } else {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                shape = RoundedCornerShape(RgPlayerDimens.SheetCornerRadius),
                color = RgPlayerColors.BackgroundElevated,
                tonalElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 520.dp)
                    .heightIn(max = 680.dp),
            ) {
                hostContent()
            }
        }
    }
}
