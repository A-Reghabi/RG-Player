package com.rgplayer.shared.library

import com.rgplayer.shared.model.MetadataPatch
import com.rgplayer.shared.model.ScanProgress
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.recommendation.ExtractedAudioFeatures
import java.io.File
import java.security.MessageDigest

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
     * Writes user-approved tags and artwork directly into the audio file on disk / storage.
     * Returns updated content hash on success.
     */
    suspend fun writeTagsToLocalFile(track: Track, patch: MetadataPatch): Result<String>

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
