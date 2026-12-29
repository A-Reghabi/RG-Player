package com.rgplayer.shared.library

import com.rgplayer.shared.model.MetadataPatch
import com.rgplayer.shared.model.ScanProgress
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.recommendation.ExtractedAudioFeatures
import java.io.File
import java.security.MessageDigest

data class LibraryDeltaEvent(
    val changedPaths: Set<String> = emptySet(),
    val requiresFullDiff: Boolean = false,
)

data class QuickDeltaResult(
    val changedTracks: List<Track> = emptyList(),
    val removedTrackIds: Set<String> = emptySet(),
    val newToken: String? = null,
    val handledAllRoots: Boolean = false,
)

data class FileTagWriteResult(
    val contentHash: String,
    val newLocalUri: String? = null,
    val newFileName: String? = null,
    val newRelativePath: String? = null,
    val newFileSize: Long? = null,
    val newFileModifiedAt: Long? = null,
    val renamed: Boolean = false,
)

interface PlatformLibraryBridge {
    val appDataDir: File
    val artworkCacheDir: File

    /**
     * Scans configured library roots (folder paths on Desktop, tree URIs or folder paths on Android)
     * and returns discovered local Track entries with content hashes and embedded tags read.
     *
     * Supports incremental scanning (reusing unchanged files from [existingTracks] without disk I/O)
     * and progressive batch callbacks ([onBatchScanned]) so massive libraries (64 GB+) appear live.
     */
    suspend fun scanRoots(
        roots: List<String>,
        existingTracks: List<Track> = emptyList(),
        onBatchScanned: (suspend (List<Track>) -> Unit)? = null,
        onRootInaccessible: ((String) -> Unit)? = null,
        onProgress: (ScanProgress) -> Unit,
    ): List<Track>

    /**
     * Starts an OS-native filesystem / MediaStore watcher for configured [roots].
     * Returns an idempotent stop callback to unregister watchers cleanly.
     */
    fun startLibraryWatcher(
        roots: List<String>,
        onDelta: (LibraryDeltaEvent) -> Unit,
    ): () -> Unit = { }

    /**
     * Scans ONLY the exact newly created or modified audio files reported by the OS watcher,
     * skipping unchanged files without walking the full directory tree.
     */
    suspend fun scanDeltaFiles(
        filePaths: Set<String>,
        roots: List<String>,
        existingTracks: List<Track>,
    ): List<Track>? = null

    /**
     * Fast OS-level delta check (e.g. Android MediaStore GENERATION_MODIFIED > lastGen)
     * that returns ONLY added/modified tracks and deleted track IDs in milliseconds.
     */
    suspend fun checkQuickDelta(
        roots: List<String>,
        existingTracks: List<Track>,
        lastToken: String?,
    ): QuickDeltaResult? = null

    /**
     * Returns the current OS media-index token (e.g. Android MediaStore version + generation)
     * to store after a full scan so future delta checks skip unchanged libraries in 0ms.
     */
    fun currentLibraryDeltaToken(): String? = null

    /**
     * Writes user-approved tags and artwork directly into the audio file on disk / storage,
     * and optionally renames the file to standard `Artist - Title.ext` when [MetadataPatch.renameAudioFile] is true.
     */
    suspend fun writeTagsToLocalFile(track: Track, patch: MetadataPatch): Result<FileTagWriteResult>

    /**
     * Decodes a bounded PCM slice locally on-device and extracts BPM, RMS energy, and spectral brightness.
     */
    suspend fun analyzeAudioFeatures(track: Track): ExtractedAudioFeatures? = null

    /**
     * Reads the portable sync archive from a user-selected Sync Folder (works with Syncthing,
     * Google Drive Desktop, OneDrive, Dropbox, iCloud, or any shared folder — zero login required).
     */
    suspend fun readSyncFolderFile(
        folderUri: String,
        fileName: String = "rgplayer-sync.rgplayer",
    ): Result<ByteArray?> = Result.success(null)

    /**
     * Atomically writes the portable sync archive into a user-selected Sync Folder.
     */
    suspend fun writeSyncFolderFile(
        folderUri: String,
        fileName: String = "rgplayer-sync.rgplayer",
        bytes: ByteArray,
    ): Result<Unit> = Result.failure(UnsupportedOperationException("Sync folder is not supported on this platform"))
}

object ArtworkCache {
    fun saveArtworkBytes(cacheDir: File, bytes: ByteArray, mimeType: String? = "image/jpeg"): String {
        cacheDir.mkdirs()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            .take(12).joinToString("") { "%02x".format(it) }
        val ext = when {
            mimeType?.contains("png", ignoreCase = true) == true -> "png"
            mimeType?.contains("webp", ignoreCase = true) == true -> "webp"
            else -> "jpg"
        }
        val out = File(cacheDir, "$digest.$ext")
        if (!out.exists()) {
            out.writeBytes(bytes)
        }
        return out.absolutePath
    }
}
