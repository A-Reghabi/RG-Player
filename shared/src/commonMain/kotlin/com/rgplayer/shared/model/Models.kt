package com.rgplayer.shared.model

import kotlinx.serialization.Serializable

@Serializable
data class Track(
    val id: String,
    val contentHash: String,
    val previousContentHash: String? = null,
    val relativePath: String,
    val localUri: String,
    val fileName: String,
    val fileSize: Long,
    val fileModifiedAt: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val year: Int? = null,
    val genre: String = "",
    val trackNumber: Int? = null,
    val durationMs: Long = 0L,
    val artworkPath: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isAvailableLocally: Boolean = true,
    val metadataVerified: Boolean = false,
    val bpm: Float? = null,
    val musicalKey: String? = null,
    val energy: Float? = null,
    val brightness: Float? = null,
    val playCount: Int = 0,
    val skipCount: Int = 0,
    val lastPlayedAt: Long? = null,
)

@Serializable
data class RecommendedTrack(
    val track: Track,
    val score: Float,
    val reasons: List<String>,
)

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val description: String = "",
    val coverPath: String? = null,
    val coverBase64: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val sortOrder: PlaylistSortOrder = PlaylistSortOrder.CUSTOM,
    val sortDirection: SortDirection = SortDirection.ASC,
    val trackCount: Int = 0,
    val totalDurationMs: Long = 0L,
    val isPinned: Boolean = false,
)

@Serializable
data class PlaylistTrackEntry(
    val playlistId: String,
    val trackId: String,
    val position: Int,
    val addedAt: Long,
    val track: Track,
)

@Serializable
enum class PlaylistSortOrder(val label: String) {
    CUSTOM("Custom order"),
    TITLE("Title"),
    ARTIST("Artist"),
    ALBUM("Album"),
    RECENTLY_ADDED("Recently added"),
    FILE_DATE("File date"),
    DURATION("Duration"),
}

@Serializable
enum class LibrarySortOrder(val label: String) {
    RECENTS("Recents"),
    RECENTLY_ADDED("Recently added"),
    ALPHABETICAL("Alphabetical"),
    CUSTOM("Custom order"),
}

@Serializable
enum class SortDirection {
    ASC,
    DESC,
}

@Serializable
enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

@Serializable
data class PlaybackContext(
    val id: String,
    val title: String,
    val type: PlaybackContextType,
)

@Serializable
enum class PlaybackContextType {
    ALL_TRACKS,
    PLAYLIST,
    FOLDER,
    ALBUM,
    ARTIST,
    SEARCH,
}

data class FolderGroup(
    val path: String,
    val displayName: String,
    val tracks: List<Track>,
    val totalDurationMs: Long,
)

@Serializable
data class QueueState(
    val currentTrack: Track? = null,
    val context: PlaybackContext? = null,
    val isCurrentTrackFromUserQueue: Boolean = false,
    val userQueue: List<Track> = emptyList(),
    val contextUpcoming: List<Track> = emptyList(),
    val history: List<Track> = emptyList(),
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
)

@Serializable
data class PlaybackState(
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 1.0f,
    val playbackSpeed: Float = 1.0f,
    val isBuffering: Boolean = false,
    val errorMessage: String? = null,
)

@Serializable
data class LyricLine(
    val timestampMs: Long,
    val text: String,
)

@Serializable
data class LyricsRecord(
    val trackId: String,
    val contentHash: String,
    val syncedLrc: String? = null,
    val plainLyrics: String? = null,
    val source: String = "manual",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Serializable
data class MetadataProposal(
    val source: String,
    val confidence: Float,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val trackNumber: Int? = null,
    val artworkUrl: String? = null,
)

@Serializable
data class MetadataPatch(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val albumArtist: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val trackNumber: Int? = null,
    val artworkBytes: ByteArray? = null,
    val artworkMimeType: String = "image/jpeg",
    val writeToAudioFile: Boolean = true,
    val renameAudioFile: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is MetadataPatch) return false
        return title == other.title &&
            artist == other.artist &&
            album == other.album &&
            albumArtist == other.albumArtist &&
            year == other.year &&
            genre == other.genre &&
            trackNumber == other.trackNumber &&
            artworkBytes.contentEquals(other.artworkBytes) &&
            artworkMimeType == other.artworkMimeType &&
            writeToAudioFile == other.writeToAudioFile &&
            renameAudioFile == other.renameAudioFile
    }

    override fun hashCode(): Int {
        var result = title?.hashCode() ?: 0
        result = 31 * result + (artist?.hashCode() ?: 0)
        result = 31 * result + (album?.hashCode() ?: 0)
        result = 31 * result + (albumArtist?.hashCode() ?: 0)
        result = 31 * result + (year ?: 0)
        result = 31 * result + (genre?.hashCode() ?: 0)
        result = 31 * result + (trackNumber ?: 0)
        result = 31 * result + (artworkBytes?.contentHashCode() ?: 0)
        result = 31 * result + artworkMimeType.hashCode()
        result = 31 * result + writeToAudioFile.hashCode()
        return result
    }
}

@Serializable
data class ScanProgress(
    val isScanning: Boolean = false,
    val scannedFiles: Int = 0,
    val totalFiles: Int = 0,
    val newlyAdded: Int = 0,
    val relinked: Int = 0,
    val currentFile: String = "",
)

@Serializable
enum class AccentTheme(val label: String, val subtitle: String) {
    RG_BLUE("RG Blue", "Electric Azure (#1D9BF0)"),
    EMERALD_GREEN("Emerald Green", "Classic Green (#1ED760)"),
}

@Serializable
enum class ContextResumeBehavior(val label: String, val subtitle: String) {
    ASK("Ask every time", "Ask whether to resume from the last position or skip"),
    AUTO_RESUME("Always resume", "Automatically continue from the last track and timestamp"),
    OFF("Do nothing", "Open playlists and folders normally without resuming"),
}

@Serializable
data class ContextResumePoint(
    val contextKey: String,
    val contextType: PlaybackContextType,
    val contextId: String,
    val trackId: String,
    val trackContentHash: String = "",
    val trackRelativePath: String = "",
    val trackFileName: String = "",
    val trackTitle: String = "",
    val positionMs: Long = 0L,
    val updatedAt: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null,
)

data class PendingResumePrompt(
    val contextKey: String,
    val contextType: PlaybackContextType,
    val contextId: String,
    val contextTitle: String,
    val track: Track,
    val positionMs: Long,
)

@Serializable
data class UserProfile(
    val displayName: String = "",
    val bio: String = "",
    val avatarPath: String? = null,
    val avatarBase64: String? = null,
    val updatedAt: Long = 0L,
) {
    val isCustomized: Boolean
        get() = displayName.isNotBlank() || bio.isNotBlank() || !avatarPath.isNullOrBlank() || !avatarBase64.isNullOrBlank()
}

enum class BatchMetadataAction {
    APPLY_MATCH,
    CLEAN_SITE_LINKS_ONLY,
    SKIP,
}

data class BatchMetadataItem(
    val track: Track,
    val bestProposal: MetadataProposal?,
    val confidencePercent: Int,
    val hasWebsiteWatermarks: Boolean,
    val detectedWatermarks: List<String>,
    val cleanedTitle: String,
    val cleanedArtist: String,
    val cleanedAlbum: String,
    val action: BatchMetadataAction,
    val statusNote: String,
)

data class BatchMetadataState(
    val isOpen: Boolean = false,
    val scopeLabel: String = "All Library Tracks",
    val initialPlaylistId: String? = null,
    val initialFolderPrefix: String? = null,
    val isScanning: Boolean = false,
    val scannedCount: Int = 0,
    val totalCount: Int = 0,
    val isApplying: Boolean = false,
    val appliedCount: Int = 0,
    val items: List<BatchMetadataItem> = emptyList(),
)

@Serializable
data class SyncStatus(
    val isSyncing: Boolean = false,
    val lastSyncedAt: Long? = null,
    val provider: String = "Google Drive",
    val accountEmail: String? = null,
    val message: String = "",
    val error: String? = null,
)
