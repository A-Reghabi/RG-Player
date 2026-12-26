package com.rgplayer.shared.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.ui.theme.RgPlayerColors
import com.rgplayer.shared.ui.theme.RgPlayerDimens
import com.rgplayer.shared.ui.util.formatDuration
import com.rgplayer.shared.ui.util.loadImageBitmapFromFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Collections
import java.util.LinkedHashMap
import kotlin.math.abs
import kotlin.math.roundToInt

object ArtworkBitmapCache {
    private const val MAX_ENTRIES = 240
    private val cache: MutableMap<String, ImageBitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
                size > MAX_ENTRIES
        },
    )

    fun get(path: String): ImageBitmap? = cache[path]

    fun put(path: String, bitmap: ImageBitmap) {
        cache[path] = bitmap
    }

    fun prewarm(paths: Collection<String>, maxSizePx: Int = 256) {
        for (raw in paths) {
            val path = raw.trim()
            if (path.isEmpty() || cache.containsKey(path)) continue
            val loaded = loadImageBitmapFromFile(path, maxSizePx)
            if (loaded != null) {
                cache[path] = loaded
            }
        }
    }
}

private val PlaceholderBrushes: List<Brush> = listOf(
    Brush.linearGradient(listOf(Color(0xFF2B2B2B), Color(0xFF181818))),
    Brush.linearGradient(listOf(Color(0xFF1E3264), Color(0xFF121A2F))),
    Brush.linearGradient(listOf(Color(0xFF2F3D36), Color(0xFF161D1A))),
    Brush.linearGradient(listOf(Color(0xFF3E2A3B), Color(0xFF1A1419))),
    Brush.linearGradient(listOf(Color(0xFF3A3528), Color(0xFF1B1914))),
    Brush.linearGradient(listOf(Color(0xFF283845), Color(0xFF131B22))),
)

private val RowClipShape = RoundedCornerShape(6.dp)

private fun placeholderGradientFor(seed: String): Brush {
    val index = (seed.hashCode() and 0x7FFFFFFF) % PlaceholderBrushes.size
    return PlaceholderBrushes[index]
}

@Composable
fun TrackArtwork(
    artworkPath: String?,
    title: String,
    size: Dp = 48.dp,
    cornerRadius: Dp = 4.dp,
    modifier: Modifier = Modifier,
) {
    val cached = remember(artworkPath) {
        artworkPath?.takeIf { it.isNotBlank() }?.let { ArtworkBitmapCache.get(it) }
    }
    val targetDecodePx = if (size.value <= 80f) 192 else 320
    val bitmap by produceState<ImageBitmap?>(initialValue = cached, key1 = artworkPath) {
        val path = artworkPath?.takeIf { it.isNotBlank() }
        if (path == null) {
            value = null
            return@produceState
        }
        val existing = ArtworkBitmapCache.get(path)
        if (existing != null) {
            value = existing
            return@produceState
        }
        val loaded = withContext(Dispatchers.IO) { loadImageBitmapFromFile(path, targetDecodePx) }
        if (loaded != null) {
            ArtworkBitmapCache.put(path, loaded)
        }
        value = loaded
    }

    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(placeholderGradientFor(title)),
        contentAlignment = Alignment.Center,
    ) {
        val img = bitmap
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = title,
                tint = RgPlayerColors.EssentialSecondary.copy(alpha = 0.85f),
                modifier = Modifier.size((size.value * 0.46f).coerceIn(16f, 64f).dp),
            )
        }
    }
}

@Composable
fun PlaylistCollageArtwork(
    coverPaths: List<String?>,
    fallbackTitle: String,
    size: Dp,
    cornerRadius: Dp = 4.dp,
    modifier: Modifier = Modifier,
) {
    val distinctCovers = remember(coverPaths) {
        coverPaths.asSequence()
            .filterNotNull()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(4)
            .toList()
    }

    val shape = RoundedCornerShape(cornerRadius)
    when {
        distinctCovers.size >= 4 -> {
            val tileSize = size / 2f
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(RgPlayerColors.BackgroundElevated),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        TrackArtwork(
                            artworkPath = distinctCovers[0],
                            title = fallbackTitle,
                            size = tileSize,
                            cornerRadius = 0.dp,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        TrackArtwork(
                            artworkPath = distinctCovers[1],
                            title = fallbackTitle,
                            size = tileSize,
                            cornerRadius = 0.dp,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        TrackArtwork(
                            artworkPath = distinctCovers[2],
                            title = fallbackTitle,
                            size = tileSize,
                            cornerRadius = 0.dp,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                        TrackArtwork(
                            artworkPath = distinctCovers[3],
                            title = fallbackTitle,
                            size = tileSize,
                            cornerRadius = 0.dp,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }

        distinctCovers.isNotEmpty() -> {
            TrackArtwork(
                artworkPath = distinctCovers.first(),
                title = fallbackTitle,
                size = size,
                cornerRadius = cornerRadius,
                modifier = modifier,
            )
        }

        else -> {
            Box(
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                RgPlayerColors.LocalFilesAccent,
                                RgPlayerColors.BackgroundElevated,
                            ),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.LibraryMusic,
                    contentDescription = fallbackTitle,
                    tint = RgPlayerColors.EssentialBase.copy(alpha = 0.9f),
                    modifier = Modifier.size((size.value * 0.44f).coerceIn(18f, 68f).dp),
                )
            }
        }
    }
}

@Composable
fun PlayerPlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    size: Dp = 52.dp,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = RgPlayerColors.BrightAccent,
        contentColor = RgPlayerColors.OnBrightAccent,
        shadowElevation = 4.dp,
        modifier = modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = RgPlayerColors.OnBrightAccent,
                modifier = Modifier.size((size.value * 0.52f).coerceIn(18f, 36f).dp),
            )
        }
    }
}

@Composable
fun SwipeableTrackRow(
    track: Track,
    isPlaying: Boolean,
    isCurrentTrack: Boolean,
    indexNumber: Int? = null,
    showAlbum: Boolean = false,
    onClick: () -> Unit,
    onSwipeAddToQueue: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onEditMetadata: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val thresholdPx = with(density) { 72.dp.toPx() }
    val maxDragPx = with(density) { 128.dp.toPx() }

    val offsetX = remember(track.id) { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    val currentOnSwipeAddToQueue by rememberUpdatedState(onSwipeAddToQueue)
    var menuExpanded by remember { mutableStateOf(false) }

    val dragDistance = abs(offsetX.value)
    val reachedThreshold = dragDistance >= thresholdPx

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RgPlayerDimens.TrackRowMinHeight)
            .clip(RowClipShape),
    ) {
        // Revealed RG Player green "Add to Queue" tray behind the row (never removes the row)
        if (offsetX.value != 0f) {
            val trayColor = if (reachedThreshold) {
                RgPlayerColors.BrightAccent
            } else {
                RgPlayerColors.BrightAccentPress.copy(alpha = 0.88f)
            }
            val swipingRight = offsetX.value > 0f
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(trayColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (swipingRight) Alignment.CenterStart else Alignment.CenterEnd,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (swipingRight) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Add to Queue",
                            tint = RgPlayerColors.OnBrightAccent,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = "Add to Queue",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = RgPlayerColors.OnBrightAccent,
                        )
                    } else {
                        Text(
                            text = "Add to Queue",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = RgPlayerColors.OnBrightAccent,
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Add to Queue",
                            tint = RgPlayerColors.OnBrightAccent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }

        // Foreground track row with horizontal swipe gesture + spring snap-back
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RgPlayerDimens.TrackRowMinHeight)
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .background(
                    if (isCurrentTrack) RgPlayerColors.BackgroundElevatedPress else RgPlayerColors.BackgroundBase,
                )
                .pointerInput(track.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val target = (offsetX.value + dragAmount).coerceIn(-maxDragPx, maxDragPx)
                            coroutineScope.launch {
                                offsetX.snapTo(target)
                            }
                        },
                        onDragEnd = {
                            val triggered = abs(offsetX.value) >= thresholdPx
                            if (triggered) {
                                currentOnSwipeAddToQueue()
                            }
                            coroutineScope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                        onDragCancel = {
                            coroutineScope.launch {
                                offsetX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        },
                    )
                }
                .clickable(onClick = onClick)
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        ) {
            if (indexNumber != null) {
                Box(
                    modifier = Modifier.width(28.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isCurrentTrack && isPlaying) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Playing",
                            tint = RgPlayerColors.BrightAccent,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(
                            text = indexNumber.toString(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isCurrentTrack) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            TrackArtwork(
                artworkPath = track.artworkPath,
                title = track.title,
                size = RgPlayerDimens.TrackRowCoverSize,
                cornerRadius = RgPlayerDimens.CoverCornerRadius,
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = track.title.ifBlank { track.fileName },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isCurrentTrack) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isCurrentTrack) RgPlayerColors.BrightAccent else RgPlayerColors.EssentialBase,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (track.metadataVerified) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(RgPlayerColors.BrightAccent.copy(alpha = 0.85f)),
                        )
                    }
                    if (!track.isAvailableLocally) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = RgPlayerColors.Warning.copy(alpha = 0.18f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = "Unlinked local file",
                                    tint = RgPlayerColors.Warning,
                                    modifier = Modifier.size(11.dp),
                                )
                                Text(
                                    text = "Unlinked",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RgPlayerColors.Warning,
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                val subtitle = buildString {
                    append(track.artist.ifBlank { "Unknown Artist" })
                    if (showAlbum && track.album.isNotBlank()) {
                        append(" • ")
                        append(track.album)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = RgPlayerColors.EssentialSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = formatDuration(track.durationMs),
                style = MaterialTheme.typography.bodySmall,
                color = RgPlayerColors.EssentialSecondary,
            )

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Track options",
                        tint = RgPlayerColors.EssentialSecondary,
                    )
                }

                if (menuExpanded) {
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = RgPlayerColors.BackgroundElevated,
                ) {
                    DropdownMenuItem(
                        text = { Text("Add to Queue", color = RgPlayerColors.EssentialBase) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = null,
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToQueue()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Play Next", color = RgPlayerColors.EssentialBase) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                contentDescription = null,
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onPlayNext()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Playlist", color = RgPlayerColors.EssentialBase) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = null,
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Fix Metadata & Cover", color = RgPlayerColors.EssentialBase) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                tint = RgPlayerColors.EssentialSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onEditMetadata()
                        },
                    )
                    if (onRemoveFromPlaylist != null) {
                        HorizontalDivider(color = RgPlayerColors.Divider)
                        DropdownMenuItem(
                            text = { Text("Remove from Playlist", color = RgPlayerColors.Negative) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.RemoveCircleOutline,
                                    contentDescription = null,
                                    tint = RgPlayerColors.Negative,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRemoveFromPlaylist()
                            },
                        )
                    }
                }
                }
            }
        }
    }
}
