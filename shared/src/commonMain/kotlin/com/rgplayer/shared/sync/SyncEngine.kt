package com.rgplayer.shared.sync

import com.rgplayer.shared.db.RgPlayerRepository
import com.rgplayer.shared.db.RgPlayerSchema
import com.rgplayer.shared.db.SqlDatabase
import com.rgplayer.shared.library.ArtworkCache
import com.rgplayer.shared.model.ContextResumePoint
import com.rgplayer.shared.model.LyricsRecord
import com.rgplayer.shared.model.PlaybackContextType
import com.rgplayer.shared.model.Playlist
import com.rgplayer.shared.model.PlaylistSortOrder
import com.rgplayer.shared.model.SortDirection
import com.rgplayer.shared.model.SyncStatus
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.model.UserProfile
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

// ---- Portable Sync Snapshot Schema (Metadata & Structure ONLY — NEVER Audio Bytes) ----

@Serializable
data class SyncSnapshot(
    val schemaVersion: Int = RgPlayerSchema.SCHEMA_VERSION,
    val exportedAt: Long = System.currentTimeMillis(),
    val deviceName: String = "",
    val tracks: List<PortableTrack> = emptyList(),
    val playlists: List<PortablePlaylist> = emptyList(),
    val playlistTracks: List<PortablePlaylistTrack> = emptyList(),
    val lyrics: List<PortableLyrics> = emptyList(),
    val userProfile: PortableUserProfile? = null,
    val resumePoints: List<PortableResumePoint> = emptyList(),
)

@Serializable
data class PortableUserProfile(
    val displayName: String = "",
    val bio: String = "",
    val avatarBase64: String? = null,
    val updatedAt: Long = 0L,
)

@Serializable
data class PortableResumePoint(
    val contextKey: String,
    val contextType: PlaybackContextType,
    val contextId: String,
    val trackContentHash: String = "",
    val trackRelativePath: String = "",
    val trackFileName: String = "",
    val trackTitle: String = "",
    val positionMs: Long = 0L,
    val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
)

@Serializable
data class PortableTrack(
    val id: String,
    val contentHash: String,
    val previousContentHash: String? = null,
    val relativePath: String,
    val fileName: String,
    val fileSize: Long = 0L,
    val fileModifiedAt: Long = 0L,
    val title: String,
    val artist: String,
    val album: String = "",
    val albumArtist: String = "",
    val year: Int? = null,
    val genre: String = "",
    val trackNumber: Int? = null,
    val durationMs: Long = 0L,
    val artworkFileName: String? = null,
    val addedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val metadataVerified: Boolean = false,
)

@Serializable
data class PortablePlaylist(
    val id: String,
    val name: String,
    val description: String = "",
    val coverFileName: String? = null,
    val coverBase64: String? = null,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
    val sortOrder: PlaylistSortOrder = PlaylistSortOrder.CUSTOM,
    val sortDirection: SortDirection = SortDirection.ASC,
    val isPinned: Boolean = false,
    val deletedAt: Long? = null,
)

@Serializable
data class PortablePlaylistTrack(
    val playlistId: String,
    val trackContentHash: String,
    val trackRelativePath: String = "",
    val position: Int,
    val addedAt: Long,
)

@Serializable
data class PortableLyrics(
    val contentHash: String,
    val syncedLrc: String? = null,
    val plainLyrics: String? = null,
    val source: String = "manual",
    val updatedAt: Long = 0L,
)

@Serializable
data class SyncMergeReport(
    val tracksMerged: Int = 0,
    val tracksRelinked: Int = 0,
    val tracksCreatedAsPlaceholder: Int = 0,
    val playlistsMerged: Int = 0,
    val playlistEntriesMerged: Int = 0,
    val lyricsMerged: Int = 0,
    val artworkRestored: Int = 0,
    val sourceDevice: String = "",
) {
    val summary: String
        get() = buildString {
            append("Merged $tracksMerged tracks ($tracksRelinked relinked locally, $tracksCreatedAsPlaceholder pending scan), ")
            append("$playlistsMerged playlists ($playlistEntriesMerged entries), $lyricsMerged lyrics")
            if (artworkRestored > 0) append(", $artworkRestored artworks restored")
            if (sourceDevice.isNotBlank()) append(" from $sourceDevice")
        }
}

// ---- Local Portable Backup (.rgplayer ZIP & raw .db) + Conflict-Safe Smart Merge ----

object LocalBackupManager {
    private const val SNAPSHOT_ENTRY = "snapshot.json"
    private const val DB_ENTRY = "rgplayer.db"
    private const val ARTWORK_PREFIX = "artwork/"

    internal val syncJson = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
        isLenient = true
    }

    /**
     * Builds a portable [SyncSnapshot] containing ONLY lightweight metadata, playlists,
     * playlist memberships keyed by track `contentHash`, and lyrics — never audio bytes.
     */
    fun buildSnapshot(repo: RgPlayerRepository, deviceName: String): SyncSnapshot {
        val tracks = repo.getAllTracks()
        val trackById = tracks.associateBy { it.id }

        val portableTracks = tracks.map { t ->
            PortableTrack(
                id = t.id,
                contentHash = t.contentHash,
                previousContentHash = t.previousContentHash,
                relativePath = t.relativePath,
                fileName = t.fileName,
                fileSize = t.fileSize,
                fileModifiedAt = t.fileModifiedAt,
                title = t.title,
                artist = t.artist,
                album = t.album,
                albumArtist = t.albumArtist,
                year = t.year,
                genre = t.genre,
                trackNumber = t.trackNumber,
                durationMs = t.durationMs,
                artworkFileName = t.artworkPath?.takeIf { it.isNotBlank() }?.let { File(it).name },
                addedAt = t.addedAt,
                updatedAt = t.updatedAt,
                metadataVerified = t.metadataVerified,
            )
        }

        // Read all playlists (including soft-deleted rows so deletions propagate cleanly across devices)
        val portablePlaylists = repo.db.query("SELECT * FROM playlists") { row ->
            val coverPath = row.getString("cover_path")?.takeIf { it.isNotBlank() }
            val coverData = row.getString("cover_data")?.takeIf { it.isNotBlank() }
                ?: coverPath?.let { path ->
                    runCatching {
                        val f = File(path)
                        if (f.exists() && f.isFile && f.length() in 1L..2_000_000L) {
                            Base64.getEncoder().encodeToString(f.readBytes())
                        } else {
                            null
                        }
                    }.getOrNull()
                }
            PortablePlaylist(
                id = row.getString("id") ?: "",
                name = row.getString("name") ?: "Untitled Playlist",
                description = row.getString("description") ?: "",
                coverFileName = coverPath?.let { File(it).name },
                coverBase64 = coverData,
                createdAt = row.getLong("created_at") ?: 0L,
                updatedAt = row.getLong("updated_at") ?: 0L,
                sortOrder = runCatching { PlaylistSortOrder.valueOf(row.getString("sort_order") ?: "CUSTOM") }
                    .getOrDefault(PlaylistSortOrder.CUSTOM),
                sortDirection = runCatching { SortDirection.valueOf(row.getString("sort_direction") ?: "ASC") }
                    .getOrDefault(SortDirection.ASC),
                isPinned = (row.getInt("is_pinned") ?: 0) == 1,
                deletedAt = row.getLong("deleted_at"),
            )
        }

        val activePlaylistIds = portablePlaylists.filter { it.deletedAt == null }.map { it.id }.toSet()
        val portablePlaylistTracks = mutableListOf<PortablePlaylistTrack>()
        for (playlistId in activePlaylistIds) {
            val entries = repo.getPlaylistTrackEntries(playlistId, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
            for (entry in entries) {
                val track = trackById[entry.trackId] ?: entry.track
                portablePlaylistTracks += PortablePlaylistTrack(
                    playlistId = entry.playlistId,
                    trackContentHash = track.contentHash,
                    trackRelativePath = track.relativePath,
                    position = entry.position,
                    addedAt = entry.addedAt,
                )
            }
        }

        val portableLyrics = repo.getAllLyrics().map { l ->
            PortableLyrics(
                contentHash = l.contentHash,
                syncedLrc = l.syncedLrc,
                plainLyrics = l.plainLyrics,
                source = l.source,
                updatedAt = l.updatedAt,
            )
        }

        val syncProfileEnabled = repo.getSyncValue("sync_include_profile") != "0"
        val localProfile = repo.getUserProfile()
        val portableProfile = if (syncProfileEnabled && (localProfile.isCustomized || localProfile.updatedAt > 0L)) {
            val avatarB64 = localProfile.avatarBase64?.takeIf { it.isNotBlank() }
                ?: localProfile.avatarPath?.let { path ->
                    runCatching {
                        val f = File(path)
                        if (f.exists() && f.isFile && f.length() in 1L..600_000L) {
                            Base64.getEncoder().encodeToString(f.readBytes())
                        } else {
                            null
                        }
                    }.getOrNull()
                }
            PortableUserProfile(
                displayName = localProfile.displayName,
                bio = localProfile.bio,
                avatarBase64 = avatarB64,
                updatedAt = localProfile.updatedAt,
            )
        } else {
            null
        }

        val syncResumeEnabled = repo.getSyncValue("sync_include_resume_points") != "0"
        val portableResumePoints = if (syncResumeEnabled) {
            repo.getAllContextResumePoints(includeDeleted = true).map { rp ->
                PortableResumePoint(
                    contextKey = rp.contextKey,
                    contextType = rp.contextType,
                    contextId = rp.contextId,
                    trackContentHash = rp.trackContentHash,
                    trackRelativePath = rp.trackRelativePath,
                    trackFileName = rp.trackFileName,
                    trackTitle = rp.trackTitle,
                    positionMs = rp.positionMs,
                    updatedAt = rp.updatedAt,
                    deletedAt = rp.deletedAt,
                )
            }
        } else {
            emptyList()
        }

        return SyncSnapshot(
            schemaVersion = RgPlayerSchema.SCHEMA_VERSION,
            exportedAt = System.currentTimeMillis(),
            deviceName = deviceName,
            tracks = portableTracks,
            playlists = portablePlaylists,
            playlistTracks = portablePlaylistTracks,
            lyrics = portableLyrics,
            userProfile = portableProfile,
            resumePoints = portableResumePoints,
        )
    }

    /**
     * Checkpoints the SQLite WAL and creates a credential-free portable `.rgplayer` ZIP archive containing:
     *  - `snapshot.json` (tracks, playlists, playlist order, custom covers, and lyrics — NO auth tokens)
     *  - `artwork/<filename>` for all referenced track/playlist cached artwork
     * Never packages audio files or raw `rgplayer.db` (which stores local OAuth credentials in `sync_state`).
     */
    fun exportPortableBackup(
        repo: RgPlayerRepository,
        artworkCacheDir: File,
        outputFile: File,
        deviceName: String,
    ): Result<File> = runCatching {
        repo.db.checkpoint()
        val snapshot = buildSnapshot(repo, deviceName)
        val snapshotBytes = syncJson.encodeToString(SyncSnapshot.serializer(), snapshot).toByteArray(Charsets.UTF_8)

        outputFile.parentFile?.mkdirs()

        // Collect unique referenced artwork files
        val artworkFiles = linkedMapOf<String, File>()
        for (track in repo.getAllTracks()) {
            resolveArtworkFile(track.artworkPath, artworkCacheDir)?.let { file ->
                artworkFiles.putIfAbsent(file.name, file)
            }
        }
        for (playlist in repo.getAllPlaylists()) {
            resolveArtworkFile(playlist.coverPath, artworkCacheDir)?.let { file ->
                artworkFiles.putIfAbsent(file.name, file)
            }
        }

        ZipOutputStream(FileOutputStream(outputFile)).use { zos ->
            // 1. snapshot.json (safe portable metadata only — no sync_state credentials)
            zos.putNextEntry(ZipEntry(SNAPSHOT_ENTRY))
            zos.write(snapshotBytes)
            zos.closeEntry()

            // 2. artwork/*
            for ((fileName, artFile) in artworkFiles) {
                zos.putNextEntry(ZipEntry("$ARTWORK_PREFIX$fileName"))
                FileInputStream(artFile).use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }

        outputFile
    }

    /**
     * Imports a `.rgplayer` ZIP archive, raw SQLite `.db` file, or standalone `.json` snapshot
     * and performs a conflict-safe smart merge into [repo].
     */
    fun importPortableBackup(
        repo: RgPlayerRepository,
        artworkCacheDir: File,
        inputFile: File,
    ): Result<SyncMergeReport> = runCatching {
        require(inputFile.exists() && inputFile.isFile) { "Backup file does not exist: ${inputFile.absolutePath}" }
        artworkCacheDir.mkdirs()

        when {
            isZipFile(inputFile) -> importZipArchive(repo, artworkCacheDir, inputFile)
            isSqliteFile(inputFile) -> {
                val snapshot = readSnapshotFromSqliteFile(repo.db, inputFile)
                mergeSnapshot(repo, artworkCacheDir, snapshot, artworkRestored = 0)
            }
            else -> {
                val snapshot = syncJson.decodeFromString(SyncSnapshot.serializer(), inputFile.readText(Charsets.UTF_8))
                mergeSnapshot(repo, artworkCacheDir, snapshot, artworkRestored = 0)
            }
        }
    }

    /**
     * Conflict-safe smart merge of a remote [SyncSnapshot] into the local [RgPlayerRepository]:
     *  - Preserves local `localUri` & `isAvailableLocally` of existing tracks on this device.
     *  - Merges verified metadata using newer `updatedAt`.
     *  - Merges playlists and playlist memberships by `contentHash` (relinking automatically to
     *    local tracks or creating placeholder tracks with `isAvailableLocally = false` until scanned).
     *  - Merges lyrics and attaches restored artwork paths from [artworkCacheDir].
     */
    fun mergeSnapshot(
        repo: RgPlayerRepository,
        artworkCacheDir: File,
        snapshot: SyncSnapshot,
        artworkRestored: Int = 0,
    ): SyncMergeReport {
        var tracksMerged = 0
        var tracksRelinked = 0
        var tracksCreatedAsPlaceholder = 0
        var playlistsMerged = 0
        var playlistEntriesMerged = 0
        var lyricsMerged = 0

        val hashToLocalTrackId = mutableMapOf<String, String>()
        val relPathToLocalTrackId = mutableMapOf<String, String>()

        repo.db.transaction {
            val existingTracks = repo.getAllTracks()
            val existingByHash = existingTracks.filter { it.contentHash.isNotBlank() }
                .associateByTo(mutableMapOf()) { it.contentHash }
            for (t in existingTracks) {
                t.previousContentHash?.takeIf { it.isNotBlank() }?.let { prev ->
                    existingByHash.putIfAbsent(prev, t)
                }
            }
            val existingByRelPath = existingTracks.filter { it.relativePath.isNotBlank() }
                .associateByTo(mutableMapOf()) { it.relativePath }
            val existingById = existingTracks.associateByTo(mutableMapOf()) { it.id }

            for (t in existingTracks) {
                if (t.contentHash.isNotBlank()) hashToLocalTrackId[t.contentHash] = t.id
                t.previousContentHash?.takeIf { it.isNotBlank() }?.let { hashToLocalTrackId[it] = t.id }
                if (t.relativePath.isNotBlank()) relPathToLocalTrackId[t.relativePath] = t.id
            }

            // 1. Merge Tracks (source audio files on disk are authoritative for tags;
            // sync only tracks identity/hashes for relinking playlists & lyrics, and display metadata for unlinked placeholders)
            for (remote in snapshot.tracks) {
                val restoredArtPath = remote.artworkFileName
                    ?.takeIf { it.isNotBlank() }
                    ?.let { File(artworkCacheDir, File(it).name) }
                    ?.takeIf { it.exists() }
                    ?.absolutePath

                // Content-first identity matching: NEVER merge two distinct files that happen to share
                // a relativePath or UUID when both have non-blank, incompatible contentHashes!
                fun hashesCompatible(local: Track, rem: PortableTrack): Boolean {
                    if (rem.contentHash.isBlank() || local.contentHash.isBlank()) return true
                    return local.contentHash == rem.contentHash ||
                        local.previousContentHash == rem.contentHash ||
                        (rem.previousContentHash != null &&
                            (local.contentHash == rem.previousContentHash || local.previousContentHash == rem.previousContentHash))
                }

                val existing = existingByHash[remote.contentHash]
                    ?: remote.previousContentHash?.let { existingByHash[it] }
                    ?: existingByRelPath[remote.relativePath]?.takeIf { hashesCompatible(it, remote) }
                    ?: existingById[remote.id]?.takeIf { hashesCompatible(it, remote) }

                if (existing != null) {
                    // Only overwrite metadata on unlinked placeholder rows; when the audio file exists locally,
                    // its embedded tags on disk remain authoritative (only updating identity hashes for relinking).
                    val useRemoteMetadata = !existing.isAvailableLocally && (
                        (remote.metadataVerified && !existing.metadataVerified) ||
                            remote.updatedAt > existing.updatedAt
                        )

                    val merged = existing.copy(
                        // Always preserve local URI & local availability of this device
                        localUri = existing.localUri,
                        isAvailableLocally = existing.isAvailableLocally,
                        previousContentHash = existing.previousContentHash ?: remote.previousContentHash,
                        relativePath = existing.relativePath.ifBlank { remote.relativePath },
                        fileName = existing.fileName.ifBlank { remote.fileName },
                        fileSize = if (existing.fileSize > 0L) existing.fileSize else remote.fileSize,
                        fileModifiedAt = if (existing.fileModifiedAt > 0L) existing.fileModifiedAt else remote.fileModifiedAt,
                        durationMs = if (existing.durationMs > 0L) existing.durationMs else remote.durationMs,
                        title = if (useRemoteMetadata) remote.title.ifBlank { existing.title } else existing.title,
                        artist = if (useRemoteMetadata) remote.artist.ifBlank { existing.artist } else existing.artist,
                        album = if (useRemoteMetadata) remote.album.ifBlank { existing.album } else existing.album,
                        albumArtist = if (useRemoteMetadata) remote.albumArtist.ifBlank { existing.albumArtist } else existing.albumArtist,
                        year = if (useRemoteMetadata) (remote.year ?: existing.year) else (existing.year ?: remote.year),
                        genre = if (useRemoteMetadata) remote.genre.ifBlank { existing.genre } else existing.genre,
                        trackNumber = if (useRemoteMetadata) (remote.trackNumber ?: existing.trackNumber) else (existing.trackNumber ?: remote.trackNumber),
                        artworkPath = if (useRemoteMetadata && restoredArtPath != null) restoredArtPath else (existing.artworkPath ?: restoredArtPath),
                        metadataVerified = existing.metadataVerified || remote.metadataVerified,
                        updatedAt = maxOf(existing.updatedAt, remote.updatedAt),
                    )
                    updateExistingTrack(repo.db, merged)
                    existingById[merged.id] = merged
                    if (merged.contentHash.isNotBlank()) {
                        existingByHash[merged.contentHash] = merged
                        hashToLocalTrackId[merged.contentHash] = merged.id
                    }
                    if (remote.contentHash.isNotBlank()) {
                        hashToLocalTrackId[remote.contentHash] = merged.id
                    }
                    remote.previousContentHash?.takeIf { it.isNotBlank() }?.let {
                        hashToLocalTrackId[it] = merged.id
                    }
                    if (remote.relativePath.isNotBlank() && hashesCompatible(merged, remote)) {
                        relPathToLocalTrackId[remote.relativePath] = merged.id
                    }
                    tracksMerged++
                    if (existing.isAvailableLocally) tracksRelinked++
                } else {
                    val targetId = if (existingById.containsKey(remote.id)) UUID.randomUUID().toString() else remote.id
                    val placeholder = Track(
                        id = targetId,
                        contentHash = remote.contentHash,
                        previousContentHash = remote.previousContentHash,
                        relativePath = remote.relativePath,
                        localUri = "",
                        fileName = remote.fileName,
                        fileSize = remote.fileSize,
                        fileModifiedAt = remote.fileModifiedAt,
                        title = remote.title,
                        artist = remote.artist,
                        album = remote.album,
                        albumArtist = remote.albumArtist,
                        year = remote.year,
                        genre = remote.genre,
                        trackNumber = remote.trackNumber,
                        durationMs = remote.durationMs,
                        artworkPath = restoredArtPath,
                        addedAt = if (remote.addedAt > 0L) remote.addedAt else System.currentTimeMillis(),
                        updatedAt = if (remote.updatedAt > 0L) remote.updatedAt else System.currentTimeMillis(),
                        isAvailableLocally = false,
                        metadataVerified = remote.metadataVerified,
                    )
                    repo.saveTrack(placeholder)
                    existingById[placeholder.id] = placeholder
                    if (placeholder.contentHash.isNotBlank()) {
                        existingByHash[placeholder.contentHash] = placeholder
                        hashToLocalTrackId[placeholder.contentHash] = placeholder.id
                    }
                    if (placeholder.relativePath.isNotBlank()) {
                        existingByRelPath.putIfAbsent(placeholder.relativePath, placeholder)
                        relPathToLocalTrackId.putIfAbsent(placeholder.relativePath, placeholder.id)
                    }
                    tracksMerged++
                    tracksCreatedAsPlaceholder++
                }
            }

            // 2. Merge Playlists (including custom cover images stored & synced in DB)
            val activePlaylistIds = mutableSetOf<String>()
            val playlistsToReplaceMembership = mutableSetOf<String>()
            val playlistsWithNewerLocalState = mutableSetOf<String>()
            data class LocalPlaylistMeta(
                val id: String,
                val updatedAt: Long,
                val coverPath: String?,
                val coverBase64: String?,
                val deletedAt: Long?,
            )
            val existingPlaylistRows = repo.db.query("SELECT id, updated_at, cover_path, cover_data, deleted_at FROM playlists") { row ->
                LocalPlaylistMeta(
                    id = row.getString("id") ?: "",
                    updatedAt = row.getLong("updated_at") ?: 0L,
                    coverPath = row.getString("cover_path"),
                    coverBase64 = row.getString("cover_data"),
                    deletedAt = row.getLong("deleted_at"),
                )
            }.associateBy { it.id }

            for (remotePlaylist in snapshot.playlists) {
                val localRow = existingPlaylistRows[remotePlaylist.id]
                var restoredCoverBase64 = remotePlaylist.coverBase64?.takeIf { it.isNotBlank() }
                var restoredCover = if (restoredCoverBase64 != null) {
                    runCatching {
                        val bytes = Base64.getDecoder().decode(restoredCoverBase64)
                        val mime = if (remotePlaylist.coverFileName?.endsWith(".png", ignoreCase = true) == true) {
                            "image/png"
                        } else {
                            "image/jpeg"
                        }
                        ArtworkCache.saveArtworkBytes(artworkCacheDir, bytes, mime)
                    }.getOrNull()
                } else {
                    null
                }
                if (restoredCover == null) {
                    restoredCover = remotePlaylist.coverFileName
                        ?.takeIf { it.isNotBlank() }
                        ?.let { File(artworkCacheDir, File(it).name) }
                        ?.takeIf { it.exists() }
                        ?.absolutePath
                }
                if (restoredCoverBase64 == null && restoredCover != null) {
                    restoredCoverBase64 = runCatching {
                        val f = File(restoredCover)
                        if (f.exists() && f.length() in 1L..2_000_000L) {
                            Base64.getEncoder().encodeToString(f.readBytes())
                        } else {
                            null
                        }
                    }.getOrNull()
                }

                if (remotePlaylist.deletedAt != null) {
                    if (localRow != null && localRow.deletedAt == null && remotePlaylist.updatedAt > localRow.updatedAt) {
                        repo.db.execute("DELETE FROM playlist_tracks WHERE playlist_id = ?", listOf(remotePlaylist.id))
                        repo.db.execute(
                            "UPDATE playlists SET deleted_at = ?, updated_at = ? WHERE id = ?",
                            listOf(remotePlaylist.deletedAt, remotePlaylist.updatedAt, remotePlaylist.id),
                        )
                    }
                    continue
                }

                if (localRow == null) {
                    repo.savePlaylist(
                        Playlist(
                            id = remotePlaylist.id,
                            name = remotePlaylist.name,
                            description = remotePlaylist.description,
                            coverPath = restoredCover,
                            coverBase64 = restoredCoverBase64,
                            createdAt = remotePlaylist.createdAt,
                            updatedAt = remotePlaylist.updatedAt,
                            sortOrder = remotePlaylist.sortOrder,
                            sortDirection = remotePlaylist.sortDirection,
                            isPinned = remotePlaylist.isPinned,
                        ),
                    )
                    activePlaylistIds += remotePlaylist.id
                    playlistsToReplaceMembership += remotePlaylist.id
                    playlistsMerged++
                } else {
                    val localUpdatedAt = localRow.updatedAt
                    val localCover = localRow.coverPath
                    val localCoverData = localRow.coverBase64
                    val localDeletedAt = localRow.deletedAt
                    if (localDeletedAt != null && localUpdatedAt >= remotePlaylist.updatedAt) {
                        // Local deletion is newer; do not resurrect
                        continue
                    }
                    if (remotePlaylist.updatedAt > localUpdatedAt || localDeletedAt != null) {
                        updateExistingPlaylist(
                            db = repo.db,
                            playlist = Playlist(
                                id = remotePlaylist.id,
                                name = remotePlaylist.name,
                                description = remotePlaylist.description,
                                coverPath = restoredCover ?: localCover,
                                coverBase64 = restoredCoverBase64 ?: localCoverData,
                                createdAt = remotePlaylist.createdAt,
                                updatedAt = maxOf(remotePlaylist.updatedAt, localUpdatedAt),
                                sortOrder = remotePlaylist.sortOrder,
                                sortDirection = remotePlaylist.sortDirection,
                                isPinned = remotePlaylist.isPinned,
                            ),
                        )
                        playlistsToReplaceMembership += remotePlaylist.id
                    } else {
                        if (localUpdatedAt > remotePlaylist.updatedAt) {
                            playlistsWithNewerLocalState += remotePlaylist.id
                        }
                        if (localCoverData.isNullOrBlank() && restoredCoverBase64 != null) {
                            // Fill missing custom cover on local device without clobbering newer name/sort edits
                            repo.db.execute(
                                "UPDATE playlists SET cover_path = COALESCE(cover_path, ?), cover_data = ? WHERE id = ?",
                                listOf(restoredCover, restoredCoverBase64, remotePlaylist.id),
                            )
                        }
                    }
                    activePlaylistIds += remotePlaylist.id
                    playlistsMerged++
                }
            }

            // 3. Merge Playlist Track Memberships (Zero-Duplication by contentHash)
            // When remote playlist has a strictly newer updatedAt, replace membership & order so
            // removals and reorders propagate cleanly across devices instead of resurrecting deleted songs.
            val entriesByPlaylist = snapshot.playlistTracks.groupBy { it.playlistId }
            val playlistIdsToProcess = LinkedHashSet<String>().apply {
                addAll(activePlaylistIds)
                addAll(entriesByPlaylist.keys)
            }
            for (playlistId in playlistIdsToProcess) {
                if (playlistId in playlistsWithNewerLocalState) {
                    // Local playlist edits are strictly newer; do not overwrite or resurrect removed tracks
                    continue
                }
                if (playlistId !in activePlaylistIds) {
                    // Check if playlist already existed locally even if not listed in snapshot.playlists
                    if (repo.getPlaylistById(playlistId) == null) continue
                }

                val remoteEntries = entriesByPlaylist[playlistId].orEmpty().sortedBy { it.position }

                if (playlistId in playlistsToReplaceMembership) {
                    val resolvedOrdered = mutableListOf<Pair<String, Long>>()
                    val seenResolved = hashSetOf<String>()
                    for (entry in remoteEntries) {
                        val localTrackId = resolveSyncTrackId(
                            repo = repo,
                            contentHash = entry.trackContentHash,
                            relativePath = entry.trackRelativePath,
                            hashToLocalTrackId = hashToLocalTrackId,
                            relPathToLocalTrackId = relPathToLocalTrackId,
                            existingById = existingById,
                        ) ?: continue
                        if (seenResolved.add(localTrackId)) {
                            resolvedOrdered += localTrackId to entry.addedAt
                        }
                    }
                    repo.db.execute("DELETE FROM playlist_tracks WHERE playlist_id = ?", listOf(playlistId))
                    resolvedOrdered.forEachIndexed { idx, (localTrackId, addedAt) ->
                        repo.db.execute(
                            "INSERT OR IGNORE INTO playlist_tracks(playlist_id, track_id, position, added_at) VALUES (?, ?, ?, ?)",
                            listOf(playlistId, localTrackId, idx, addedAt),
                        )
                        playlistEntriesMerged++
                    }
                } else {
                    val existingMembers = repo.db.query(
                        "SELECT track_id, position FROM playlist_tracks WHERE playlist_id = ?",
                        listOf(playlistId),
                    ) { row ->
                        (row.getString("track_id") ?: "") to (row.getInt("position") ?: 0)
                    }
                    val existingTrackIds = existingMembers.map { it.first }.toMutableSet()
                    var nextAppendPos = (existingMembers.maxOfOrNull { it.second } ?: -1) + 1
                    val preserveRemotePositions = existingTrackIds.isEmpty()

                    for (entry in remoteEntries) {
                        val localTrackId = resolveSyncTrackId(
                            repo = repo,
                            contentHash = entry.trackContentHash,
                            relativePath = entry.trackRelativePath,
                            hashToLocalTrackId = hashToLocalTrackId,
                            relPathToLocalTrackId = relPathToLocalTrackId,
                            existingById = existingById,
                        ) ?: continue

                        if (existingTrackIds.add(localTrackId)) {
                            val pos = if (preserveRemotePositions) entry.position else nextAppendPos++
                            repo.db.execute(
                                "INSERT OR IGNORE INTO playlist_tracks(playlist_id, track_id, position, added_at) VALUES (?, ?, ?, ?)",
                                listOf(playlistId, localTrackId, pos, entry.addedAt),
                            )
                            playlistEntriesMerged++
                        }
                    }
                }
            }

            // 4. Merge Lyrics (keyed by contentHash -> resolved localTrackId)
            for (remoteLyrics in snapshot.lyrics) {
                val localTrackId = hashToLocalTrackId[remoteLyrics.contentHash]
                    ?: repo.findTrackByContentHash(remoteLyrics.contentHash)?.id
                    ?: continue

                val existing = repo.getLyrics(localTrackId, remoteLyrics.contentHash)
                val shouldUpdate = when {
                    existing == null -> true
                    existing.syncedLrc.isNullOrBlank() && !remoteLyrics.syncedLrc.isNullOrBlank() -> true
                    remoteLyrics.updatedAt > existing.updatedAt -> true
                    else -> false
                }
                if (shouldUpdate) {
                    repo.saveLyrics(
                        LyricsRecord(
                            trackId = localTrackId,
                            contentHash = remoteLyrics.contentHash,
                            syncedLrc = remoteLyrics.syncedLrc ?: existing?.syncedLrc,
                            plainLyrics = remoteLyrics.plainLyrics ?: existing?.plainLyrics,
                            source = remoteLyrics.source,
                            updatedAt = maxOf(remoteLyrics.updatedAt, existing?.updatedAt ?: 0L),
                        ),
                    )
                    lyricsMerged++
                }
            }

            // 5. Merge User Profile (Last-Write-Wins by updatedAt; respects local sync opt-out)
            val allowProfileSync = repo.getSyncValue("sync_include_profile") != "0"
            if (allowProfileSync) {
                snapshot.userProfile?.let { remoteProfile ->
                    val localProfile = repo.getUserProfile()
                    if (remoteProfile.updatedAt > localProfile.updatedAt) {
                        val savedAvatarPath = remoteProfile.avatarBase64
                            ?.takeIf { it.isNotBlank() }
                            ?.let { b64 ->
                                runCatching {
                                    val bytes = Base64.getDecoder().decode(b64)
                                    ArtworkCache.saveArtworkBytes(artworkCacheDir, bytes, "image/jpeg")
                                }.getOrNull()
                            }
                        repo.saveUserProfile(
                            UserProfile(
                                displayName = remoteProfile.displayName,
                                bio = remoteProfile.bio,
                                avatarPath = savedAvatarPath,
                                avatarBase64 = remoteProfile.avatarBase64,
                                updatedAt = remoteProfile.updatedAt,
                            ),
                        )
                    }
                }
            }

            // 6. Merge Per-Playlist & Per-Folder Resume Points (LWW with tombstones + content-hash safe relinking)
            val allowResumeSync = repo.getSyncValue("sync_include_resume_points") != "0"
            if (allowResumeSync) {
                for (remoteResume in snapshot.resumePoints) {
                    val localResume = repo.getContextResumePointRaw(remoteResume.contextKey)
                    if (localResume == null || remoteResume.updatedAt > localResume.updatedAt) {
                        if (remoteResume.deletedAt != null) {
                            repo.clearContextResumePoint(
                                contextKey = remoteResume.contextKey,
                                contextType = remoteResume.contextType,
                                contextId = remoteResume.contextId,
                                clearedAt = remoteResume.updatedAt,
                            )
                        } else {
                            val resolvedTrackId = resolveSyncTrackId(
                                repo = repo,
                                contentHash = remoteResume.trackContentHash,
                                relativePath = remoteResume.trackRelativePath,
                                hashToLocalTrackId = hashToLocalTrackId,
                                relPathToLocalTrackId = relPathToLocalTrackId,
                                existingById = existingById,
                            ) ?: ""
                            if (resolvedTrackId.isNotBlank() || remoteResume.trackContentHash.isNotBlank()) {
                                repo.saveContextResumePoint(
                                    ContextResumePoint(
                                        contextKey = remoteResume.contextKey,
                                        contextType = remoteResume.contextType,
                                        contextId = remoteResume.contextId,
                                        trackId = resolvedTrackId,
                                        trackContentHash = remoteResume.trackContentHash,
                                        trackRelativePath = remoteResume.trackRelativePath,
                                        trackFileName = remoteResume.trackFileName,
                                        trackTitle = remoteResume.trackTitle,
                                        positionMs = remoteResume.positionMs,
                                        updatedAt = remoteResume.updatedAt,
                                        deletedAt = null,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }

        return SyncMergeReport(
            tracksMerged = tracksMerged,
            tracksRelinked = tracksRelinked,
            tracksCreatedAsPlaceholder = tracksCreatedAsPlaceholder,
            playlistsMerged = playlistsMerged,
            playlistEntriesMerged = playlistEntriesMerged,
            lyricsMerged = lyricsMerged,
            artworkRestored = artworkRestored,
            sourceDevice = snapshot.deviceName,
        )
    }

    private fun resolveSyncTrackId(
        repo: RgPlayerRepository,
        contentHash: String,
        relativePath: String,
        hashToLocalTrackId: Map<String, String>,
        relPathToLocalTrackId: Map<String, String>,
        existingById: Map<String, Track>,
    ): String? {
        if (contentHash.isNotBlank()) {
            hashToLocalTrackId[contentHash]?.let { return it }
            repo.findTrackByContentHash(contentHash)?.let { return it.id }
            // Never attach a different local file solely because its relativePath matches!
            val byPathId = relPathToLocalTrackId[relativePath]
            if (byPathId != null) {
                val candidate = existingById[byPathId] ?: repo.getTrackById(byPathId)
                if (candidate != null && (candidate.contentHash.isBlank() || candidate.contentHash == contentHash || candidate.previousContentHash == contentHash)) {
                    return candidate.id
                }
            }
            return null
        }
        if (relativePath.isNotBlank()) {
            return relPathToLocalTrackId[relativePath] ?: repo.findTrackByRelativePath(relativePath)?.id
        }
        return null
    }

    private fun importZipArchive(
        repo: RgPlayerRepository,
        artworkCacheDir: File,
        zipFile: File,
    ): SyncMergeReport {
        var snapshotJsonText: String? = null
        var extractedDbFile: File? = null
        var artworkRestored = 0
        val canonicalArtDir = artworkCacheDir.canonicalFile

        try {
            ZipInputStream(FileInputStream(zipFile)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        when {
                            entry.name == SNAPSHOT_ENTRY -> {
                                snapshotJsonText = zis.readBytes().toString(Charsets.UTF_8)
                            }
                            entry.name == DB_ENTRY -> {
                                val tempDb = File.createTempFile("rgplayer-import-", ".db")
                                FileOutputStream(tempDb).use { zis.copyTo(it) }
                                extractedDbFile = tempDb
                            }
                            entry.name.startsWith(ARTWORK_PREFIX) -> {
                                val safeName = File(entry.name).name
                                if (safeName.isNotBlank() && safeName != "." && safeName != "..") {
                                    val dest = File(artworkCacheDir, safeName)
                                    if (dest.canonicalFile.parentFile == canonicalArtDir) {
                                        if (!dest.exists()) {
                                            FileOutputStream(dest).use { zis.copyTo(it) }
                                        } else {
                                            // Drain entry bytes without overwriting existing content-addressed file
                                            zis.readBytes()
                                        }
                                        artworkRestored++
                                    }
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            val snapshot = when {
                snapshotJsonText != null -> syncJson.decodeFromString(SyncSnapshot.serializer(), snapshotJsonText!!)
                extractedDbFile != null -> readSnapshotFromSqliteFile(repo.db, extractedDbFile!!)
                else -> throw IllegalArgumentException("Backup archive contains neither $SNAPSHOT_ENTRY nor $DB_ENTRY")
            }

            return mergeSnapshot(repo, artworkCacheDir, snapshot, artworkRestored = artworkRestored)
        } finally {
            extractedDbFile?.delete()
        }
    }

    /**
     * Reads a [SyncSnapshot] directly from a raw SQLite `.db` file by temporarily attaching it
     * via SQLite `ATTACH DATABASE` (works on both Desktop JDBC and Android SQLiteDatabase).
     */
    private fun readSnapshotFromSqliteFile(db: SqlDatabase, dbFile: File): SyncSnapshot {
        val alias = "import_db"
        // Escape single quotes for SQLite ATTACH path
        val escapedPath = dbFile.absolutePath.replace("'", "''")
        db.execute("ATTACH DATABASE '$escapedPath' AS $alias")
        try {
            val tracks = db.query("SELECT * FROM $alias.tracks") { row ->
                PortableTrack(
                    id = row.getString("id") ?: "",
                    contentHash = row.getString("content_hash") ?: "",
                    relativePath = row.getString("relative_path") ?: "",
                    fileName = row.getString("file_name") ?: "",
                    fileSize = row.getLong("file_size") ?: 0L,
                    fileModifiedAt = row.getLong("file_modified_at") ?: 0L,
                    title = row.getString("title") ?: "Unknown Title",
                    artist = row.getString("artist") ?: "Unknown Artist",
                    album = row.getString("album") ?: "",
                    albumArtist = row.getString("album_artist") ?: "",
                    year = row.getInt("year"),
                    genre = row.getString("genre") ?: "",
                    trackNumber = row.getInt("track_number"),
                    durationMs = row.getLong("duration_ms") ?: 0L,
                    artworkFileName = row.getString("artwork_path")?.takeIf { it.isNotBlank() }?.let { File(it).name },
                    addedAt = row.getLong("added_at") ?: 0L,
                    updatedAt = row.getLong("updated_at") ?: 0L,
                    metadataVerified = (row.getInt("metadata_verified") ?: 0) == 1,
                )
            }

            val playlists = db.query("SELECT * FROM $alias.playlists") { row ->
                PortablePlaylist(
                    id = row.getString("id") ?: "",
                    name = row.getString("name") ?: "Untitled Playlist",
                    description = row.getString("description") ?: "",
                    coverFileName = row.getString("cover_path")?.takeIf { it.isNotBlank() }?.let { File(it).name },
                    coverBase64 = runCatching { row.getString("cover_data") }.getOrNull()?.takeIf { it.isNotBlank() },
                    createdAt = row.getLong("created_at") ?: 0L,
                    updatedAt = row.getLong("updated_at") ?: 0L,
                    sortOrder = runCatching { PlaylistSortOrder.valueOf(row.getString("sort_order") ?: "CUSTOM") }
                        .getOrDefault(PlaylistSortOrder.CUSTOM),
                    sortDirection = runCatching { SortDirection.valueOf(row.getString("sort_direction") ?: "ASC") }
                        .getOrDefault(SortDirection.ASC),
                    isPinned = (row.getInt("is_pinned") ?: 0) == 1,
                    deletedAt = row.getLong("deleted_at"),
                )
            }

            val playlistTracks = db.query(
                """
                SELECT pt.playlist_id, pt.position, pt.added_at, t.content_hash, t.relative_path
                FROM $alias.playlist_tracks pt
                INNER JOIN $alias.tracks t ON t.id = pt.track_id
                ORDER BY pt.playlist_id ASC, pt.position ASC
                """.trimIndent(),
            ) { row ->
                PortablePlaylistTrack(
                    playlistId = row.getString("playlist_id") ?: "",
                    trackContentHash = row.getString("content_hash") ?: "",
                    trackRelativePath = row.getString("relative_path") ?: "",
                    position = row.getInt("position") ?: 0,
                    addedAt = row.getLong("added_at") ?: 0L,
                )
            }

            val lyrics = runCatching {
                db.query("SELECT * FROM $alias.lyrics") { row ->
                    PortableLyrics(
                        contentHash = row.getString("content_hash") ?: "",
                        syncedLrc = row.getString("synced_lrc"),
                        plainLyrics = row.getString("plain_lyrics"),
                        source = row.getString("source") ?: "manual",
                        updatedAt = row.getLong("updated_at") ?: 0L,
                    )
                }
            }.getOrDefault(emptyList())

            return SyncSnapshot(
                schemaVersion = RgPlayerSchema.SCHEMA_VERSION,
                exportedAt = System.currentTimeMillis(),
                deviceName = dbFile.name,
                tracks = tracks,
                playlists = playlists,
                playlistTracks = playlistTracks,
                lyrics = lyrics,
            )
        } finally {
            runCatching { db.execute("DETACH DATABASE $alias") }
        }
    }

    private fun resolveArtworkFile(path: String?, artworkCacheDir: File): File? {
        if (path.isNullOrBlank()) return null
        val direct = File(path)
        if (direct.exists() && direct.isFile) return direct
        val inCache = File(artworkCacheDir, direct.name)
        if (inCache.exists() && inCache.isFile) return inCache
        return null
    }

    private fun updateExistingTrack(db: SqlDatabase, track: Track) {
        db.execute(
            """
            UPDATE tracks SET
                content_hash = ?,
                relative_path = ?,
                local_uri = ?,
                file_name = ?,
                file_size = ?,
                file_modified_at = ?,
                title = ?,
                artist = ?,
                album = ?,
                album_artist = ?,
                year = ?,
                genre = ?,
                track_number = ?,
                duration_ms = ?,
                artwork_path = ?,
                added_at = ?,
                updated_at = ?,
                is_available_locally = ?,
                metadata_verified = ?
            WHERE id = ?
            """.trimIndent(),
            listOf(
                track.contentHash,
                track.relativePath,
                track.localUri,
                track.fileName,
                track.fileSize,
                track.fileModifiedAt,
                track.title,
                track.artist,
                track.album,
                track.albumArtist,
                track.year,
                track.genre,
                track.trackNumber,
                track.durationMs,
                track.artworkPath,
                track.addedAt,
                track.updatedAt,
                if (track.isAvailableLocally) 1 else 0,
                if (track.metadataVerified) 1 else 0,
                track.id,
            ),
        )
    }

    private fun updateExistingPlaylist(db: SqlDatabase, playlist: Playlist) {
        db.execute(
            """
            UPDATE playlists SET
                name = ?,
                description = ?,
                cover_path = ?,
                cover_data = ?,
                created_at = ?,
                updated_at = ?,
                sort_order = ?,
                sort_direction = ?,
                is_pinned = ?,
                deleted_at = NULL
            WHERE id = ?
            """.trimIndent(),
            listOf(
                playlist.name,
                playlist.description,
                playlist.coverPath,
                playlist.coverBase64,
                playlist.createdAt,
                playlist.updatedAt,
                playlist.sortOrder.name,
                playlist.sortDirection.name,
                if (playlist.isPinned) 1 else 0,
                playlist.id,
            ),
        )
    }

    private fun isZipFile(file: File): Boolean {
        val header = ByteArray(4)
        val read = FileInputStream(file).use { it.read(header) }
        return read == 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
    }

    private fun isSqliteFile(file: File): Boolean {
        val header = ByteArray(16)
        val read = FileInputStream(file).use { it.read(header) }
        return read == 16 && header.toString(Charsets.US_ASCII) == "SQLite format 3\u0000"
    }
}

// ---- Google Drive OAuth2 PKCE + REST API v3 Cloud Metadata Sync ----

@Serializable
data class OAuthTokens(
    val accessToken: String,
    val refreshToken: String? = null,
    val expiresAtMs: Long,
    val tokenType: String = "Bearer",
    val scope: String = "",
)

/**
 * Google Drive REST API v3 sync service using OAuth 2.0 PKCE (RFC 7636).
 * Stores ONLY `rgplayer-sync.json` (portable metadata, playlists, and lyrics — NEVER audio files)
 * inside `appDataFolder` (default) or user-visible Drive storage, using a user-supplied OAuth Client ID
 * persisted in `sync_state`.
 */
class GoogleDriveSyncService(
    private val client: HttpClient = createDefaultHttpClient(),
    val defaultClientId: String? = null,
    val defaultClientSecret: String? = null,
) {
    constructor(
        defaultClientId: String?,
        defaultClientSecret: String? = null,
    ) : this(
        client = createDefaultHttpClient(),
        defaultClientId = defaultClientId,
        defaultClientSecret = defaultClientSecret,
    )

    val hasBuiltInClientId: Boolean
        get() = !defaultClientId.isNullOrBlank()
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    // ---- OAuth 2.0 PKCE Helpers ----

    fun generateCodeVerifier(): String {
        val bytes = ByteArray(64)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generateCodeChallenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun buildAuthorizationUrl(
        clientId: String,
        redirectUri: String,
        codeChallenge: String,
        state: String = UUID.randomUUID().toString(),
        useAppDataFolder: Boolean = true,
    ): String {
        val scope = if (useAppDataFolder) {
            "$SCOPE_DRIVE_APPDATA $SCOPE_USER_EMAIL"
        } else {
            "$SCOPE_DRIVE_FILE $SCOPE_USER_EMAIL"
        }
        val params = listOf(
            "client_id" to clientId.trim(),
            "redirect_uri" to redirectUri.trim(),
            "response_type" to "code",
            "scope" to scope,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "access_type" to "offline",
            "prompt" to "consent",
            "state" to state,
        )
        val query = params.joinToString("&") { (k, v) -> "${k.encodeURLParameter()}=${v.encodeURLParameter()}" }
        return "$OAUTH_AUTH_ENDPOINT?$query"
    }

    suspend fun exchangeCodeForTokens(
        clientId: String,
        code: String,
        codeVerifier: String,
        redirectUri: String,
        clientSecret: String? = null,
    ): Result<OAuthTokens> = runCatching {
        val response = client.post(OAUTH_TOKEN_ENDPOINT) {
            setBody(
                FormDataContent(
                    Parameters.build {
                        append("grant_type", "authorization_code")
                        append("client_id", clientId.trim())
                        if (!clientSecret.isNullOrBlank()) append("client_secret", clientSecret.trim())
                        append("code", code.trim())
                        append("code_verifier", codeVerifier)
                        append("redirect_uri", redirectUri.trim())
                    },
                ),
            )
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException("Google OAuth token exchange failed (${response.status.value}): $body")
        }
        val dto = json.decodeFromString<GoogleTokenResponse>(body)
        OAuthTokens(
            accessToken = dto.accessToken,
            refreshToken = dto.refreshToken,
            expiresAtMs = System.currentTimeMillis() + (dto.expiresIn * 1000L),
            tokenType = dto.tokenType,
            scope = dto.scope.orEmpty(),
        )
    }

    suspend fun refreshAccessToken(
        clientId: String,
        refreshToken: String,
        clientSecret: String? = null,
    ): Result<OAuthTokens> = runCatching {
        val response = client.post(OAUTH_TOKEN_ENDPOINT) {
            setBody(
                FormDataContent(
                    Parameters.build {
                        append("grant_type", "refresh_token")
                        append("client_id", clientId.trim())
                        if (!clientSecret.isNullOrBlank()) append("client_secret", clientSecret.trim())
                        append("refresh_token", refreshToken.trim())
                    },
                ),
            )
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException("Google OAuth token refresh failed (${response.status.value}): $body")
        }
        val dto = json.decodeFromString<GoogleTokenResponse>(body)
        OAuthTokens(
            accessToken = dto.accessToken,
            refreshToken = dto.refreshToken ?: refreshToken,
            expiresAtMs = System.currentTimeMillis() + (dto.expiresIn * 1000L),
            tokenType = dto.tokenType,
            scope = dto.scope.orEmpty(),
        )
    }

    suspend fun fetchAccountEmail(accessToken: String): String? = runCatching {
        val response = client.get(OAUTH_USERINFO_ENDPOINT) {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
        }
        if (!response.status.isSuccess()) return@runCatching null
        json.decodeFromString<GoogleUserInfoResponse>(response.bodyAsText()).email
    }.getOrNull()

    // ---- Google Drive REST API v3 ----

    suspend fun findSyncFileId(
        accessToken: String,
        useAppDataFolder: Boolean = true,
    ): Result<String?> = runCatching {
        val response = client.get("$DRIVE_API_BASE/files") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            if (useAppDataFolder) parameter("spaces", "appDataFolder")
            parameter("q", "name = '$SYNC_FILE_NAME' and trashed = false")
            parameter("fields", "files(id,name,modifiedTime)")
            parameter("orderBy", "modifiedTime desc")
            parameter("pageSize", "5")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException("Google Drive file search failed (${response.status.value}): $body")
        }
        val list = json.decodeFromString<DriveFileListResponse>(body)
        list.files.firstOrNull()?.id
    }

    suspend fun uploadSnapshot(
        accessToken: String,
        snapshot: SyncSnapshot,
        existingFileId: String? = null,
        useAppDataFolder: Boolean = true,
    ): Result<String> = runCatching {
        val payloadBytes = LocalBackupManager.syncJson
            .encodeToString(SyncSnapshot.serializer(), snapshot)
            .toByteArray(Charsets.UTF_8)

        if (!existingFileId.isNullOrBlank()) {
            val response = client.patch("$DRIVE_UPLOAD_BASE/files/$existingFileId") {
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                parameter("uploadType", "media")
                parameter("fields", "id")
                setBody(ByteArrayContent(payloadBytes, ContentType.Application.Json))
            }
            val body = response.bodyAsText()
            if (!response.status.isSuccess()) {
                throw IllegalStateException("Google Drive snapshot update failed (${response.status.value}): $body")
            }
            val updated = json.decodeFromString<DriveFileMeta>(body)
            updated.id ?: existingFileId
        } else {
            val boundary = "rgplayer-boundary-${UUID.randomUUID().toString().replace("-", "")}"
            val metadataJson = if (useAppDataFolder) {
                """{"name":"$SYNC_FILE_NAME","mimeType":"application/json","parents":["appDataFolder"]}"""
            } else {
                """{"name":"$SYNC_FILE_NAME","mimeType":"application/json"}"""
            }

            val multipartBytes = ByteArrayOutputStream().apply {
                write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
                write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
                write(metadataJson.toByteArray(Charsets.UTF_8))
                write("\r\n--$boundary\r\n".toByteArray(Charsets.UTF_8))
                write("Content-Type: application/json; charset=UTF-8\r\n\r\n".toByteArray(Charsets.UTF_8))
                write(payloadBytes)
                write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }.toByteArray()

            val response = client.post("$DRIVE_UPLOAD_BASE/files") {
                header(HttpHeaders.Authorization, "Bearer $accessToken")
                parameter("uploadType", "multipart")
                parameter("fields", "id")
                setBody(
                    ByteArrayContent(
                        bytes = multipartBytes,
                        contentType = ContentType("multipart", "related").withParameter("boundary", boundary),
                    ),
                )
            }
            val body = response.bodyAsText()
            if (!response.status.isSuccess()) {
                throw IllegalStateException("Google Drive snapshot create failed (${response.status.value}): $body")
            }
            val created = json.decodeFromString<DriveFileMeta>(body)
            created.id ?: throw IllegalStateException("Google Drive did not return a file ID")
        }
    }

    suspend fun downloadSnapshot(
        accessToken: String,
        fileId: String,
    ): Result<SyncSnapshot> = runCatching {
        val response = client.get("$DRIVE_API_BASE/files/$fileId") {
            header(HttpHeaders.Authorization, "Bearer $accessToken")
            parameter("alt", "media")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            throw IllegalStateException("Google Drive snapshot download failed (${response.status.value}): $body")
        }
        LocalBackupManager.syncJson.decodeFromString(SyncSnapshot.serializer(), body)
    }

    /**
     * Full two-way cloud metadata sync:
     *  1. Validates stored OAuth Client ID & access/refresh tokens in `sync_state`.
     *  2. Refreshes expired access tokens automatically.
     *  3. Downloads existing `rgplayer-sync.json` from Google Drive (if any) and smart-merges it locally.
     *  4. Exports the merged metadata snapshot (never audio files) back to Google Drive.
     */
    suspend fun syncWithDrive(
        repo: RgPlayerRepository,
        artworkCacheDir: File,
        deviceName: String,
        useAppDataFolder: Boolean = true,
    ): Result<SyncMergeReport> = runCatching {
        val clientId = getEffectiveClientId(repo).orEmpty()
        if (clientId.isBlank()) {
            throw IllegalStateException(SETUP_GUIDANCE)
        }
        val clientSecret = getEffectiveClientSecret(repo)

        val accessToken = resolveValidAccessToken(repo, clientId, clientSecret)
            ?: throw IllegalStateException(
                "Google Drive is configured with a Client ID, but you are not signed in yet. " +
                    "Complete the OAuth sign-in flow first to authorize Drive sync.",
            )

        val remoteFileId = findSyncFileId(accessToken, useAppDataFolder).getOrThrow()

        val mergeReport = if (remoteFileId != null) {
            val remoteSnapshot = downloadSnapshot(accessToken, remoteFileId).getOrThrow()
            LocalBackupManager.mergeSnapshot(repo, artworkCacheDir, remoteSnapshot, artworkRestored = 0)
        } else {
            SyncMergeReport(sourceDevice = "Google Drive (initial upload)")
        }

        val mergedSnapshot = LocalBackupManager.buildSnapshot(repo, deviceName)
        val savedFileId = uploadSnapshot(
            accessToken = accessToken,
            snapshot = mergedSnapshot,
            existingFileId = remoteFileId,
            useAppDataFolder = useAppDataFolder,
        ).getOrThrow()

        val now = System.currentTimeMillis()
        repo.setSyncValue(KEY_FILE_ID, savedFileId)
        repo.setSyncValue(KEY_LAST_SYNCED_AT, now.toString())

        if (repo.getSyncValue(KEY_ACCOUNT_EMAIL).isNullOrBlank()) {
            fetchAccountEmail(accessToken)?.let { email ->
                repo.setSyncValue(KEY_ACCOUNT_EMAIL, email)
            }
        }

        mergeReport
    }

    // ---- Sync State Helpers ----

    fun saveClientConfig(repo: RgPlayerRepository, clientId: String, clientSecret: String? = null) {
        repo.setSyncValue(KEY_CLIENT_ID, clientId.trim())
        if (clientSecret != null) {
            repo.setSyncValue(KEY_CLIENT_SECRET, clientSecret.trim())
        }
    }

    fun getClientId(repo: RgPlayerRepository): String? =
        repo.getSyncValue(KEY_CLIENT_ID)?.takeIf { it.isNotBlank() }

    fun getEffectiveClientId(repo: RgPlayerRepository): String? =
        getClientId(repo) ?: defaultClientId?.trim()?.takeIf { it.isNotBlank() }

    fun getEffectiveClientSecret(repo: RgPlayerRepository): String? {
        val customId = getClientId(repo)
        return if (customId != null) {
            repo.getSyncValue(KEY_CLIENT_SECRET)?.trim()?.takeIf { it.isNotBlank() }
        } else {
            defaultClientSecret?.trim()?.takeIf { it.isNotBlank() }
        }
    }

    fun saveTokens(repo: RgPlayerRepository, tokens: OAuthTokens, accountEmail: String? = null) {
        repo.setSyncValue(KEY_ACCESS_TOKEN, tokens.accessToken)
        tokens.refreshToken?.takeIf { it.isNotBlank() }?.let {
            repo.setSyncValue(KEY_REFRESH_TOKEN, it)
        }
        repo.setSyncValue(KEY_TOKEN_EXPIRES_AT, tokens.expiresAtMs.toString())
        accountEmail?.takeIf { it.isNotBlank() }?.let {
            repo.setSyncValue(KEY_ACCOUNT_EMAIL, it)
        }
    }

    fun clearAuth(repo: RgPlayerRepository) {
        repo.setSyncValue(KEY_ACCESS_TOKEN, "")
        repo.setSyncValue(KEY_REFRESH_TOKEN, "")
        repo.setSyncValue(KEY_TOKEN_EXPIRES_AT, "0")
        repo.setSyncValue(KEY_ACCOUNT_EMAIL, "")
        repo.setSyncValue(KEY_FILE_ID, "")
    }

    fun getSyncStatus(repo: RgPlayerRepository): SyncStatus {
        val clientId = getEffectiveClientId(repo)
        val accessToken = repo.getSyncValue(KEY_ACCESS_TOKEN)?.takeIf { it.isNotBlank() }
        val refreshToken = repo.getSyncValue(KEY_REFRESH_TOKEN)?.takeIf { it.isNotBlank() }
        val email = repo.getSyncValue(KEY_ACCOUNT_EMAIL)?.takeIf { it.isNotBlank() }
        val lastSynced = repo.getSyncValue(KEY_LAST_SYNCED_AT)?.toLongOrNull()

        val message = when {
            clientId == null -> "Sign in requires a Google OAuth Client ID (or use Auto-Sync Folder above with zero login)."
            accessToken == null && refreshToken == null -> "Ready — tap Sign in with Google to sync."
            lastSynced != null -> "Connected to Google Drive"
            else -> "Signed in — ready to sync"
        }
        return SyncStatus(
            isSyncing = false,
            lastSyncedAt = lastSynced,
            provider = "Google Drive",
            accountEmail = email,
            message = message,
            error = null,
        )
    }

    fun close() {
        client.close()
    }

    private suspend fun resolveValidAccessToken(
        repo: RgPlayerRepository,
        clientId: String,
        clientSecret: String?,
    ): String? {
        val existingAccess = repo.getSyncValue(KEY_ACCESS_TOKEN)?.takeIf { it.isNotBlank() }
        val expiresAt = repo.getSyncValue(KEY_TOKEN_EXPIRES_AT)?.toLongOrNull() ?: 0L
        val now = System.currentTimeMillis()

        if (existingAccess != null && expiresAt > now + TOKEN_EXPIRY_BUFFER_MS) {
            return existingAccess
        }

        val refreshToken = repo.getSyncValue(KEY_REFRESH_TOKEN)?.takeIf { it.isNotBlank() }
            ?: return existingAccess?.takeIf { expiresAt > now }

        val refreshed = refreshAccessToken(
            clientId = clientId,
            refreshToken = refreshToken,
            clientSecret = clientSecret,
        ).getOrThrow()

        saveTokens(repo, refreshed)
        return refreshed.accessToken
    }

    companion object {
        const val SYNC_FILE_NAME = "rgplayer-sync.json"

        const val OAUTH_AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        const val OAUTH_TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        const val OAUTH_USERINFO_ENDPOINT = "https://www.googleapis.com/oauth2/v2/userinfo"
        const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
        const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"

        const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
        const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
        const val SCOPE_USER_EMAIL = "https://www.googleapis.com/auth/userinfo.email"

        const val KEY_CLIENT_ID = "gdrive_client_id"
        const val KEY_CLIENT_SECRET = "gdrive_client_secret"
        const val KEY_ACCESS_TOKEN = "gdrive_access_token"
        const val KEY_REFRESH_TOKEN = "gdrive_refresh_token"
        const val KEY_TOKEN_EXPIRES_AT = "gdrive_token_expires_at"
        const val KEY_ACCOUNT_EMAIL = "gdrive_account_email"
        const val KEY_LAST_SYNCED_AT = "gdrive_last_synced_at"
        const val KEY_FILE_ID = "gdrive_file_id"

        private const val TOKEN_EXPIRY_BUFFER_MS = 60_000L

        const val SETUP_GUIDANCE =
            "Google Drive sync is not configured yet.\n" +
                "To enable free personal Drive sync (metadata & playlists only — audio files are never uploaded):\n" +
                "1. Open Google Cloud Console -> APIs & Services -> Enable 'Google Drive API'.\n" +
                "2. Create an OAuth 2.0 Client ID (Desktop App or Android) under Credentials.\n" +
                "3. Paste the Client ID into RG Player Sync Settings and complete Google sign-in."

        fun createDefaultHttpClient(): HttpClient = HttpClient(OkHttp) {
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                    },
                )
            }
            install(HttpTimeout) {
                connectTimeoutMillis = 12_000
                requestTimeoutMillis = 25_000
                socketTimeoutMillis = 25_000
            }
            expectSuccess = false
        }
    }
}

@Serializable
private data class GoogleTokenResponse(
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("refresh_token")
    val refreshToken: String? = null,
    @SerialName("expires_in")
    val expiresIn: Long = 3600L,
    @SerialName("token_type")
    val tokenType: String = "Bearer",
    val scope: String? = null,
)

@Serializable
private data class GoogleUserInfoResponse(
    val email: String? = null,
)

@Serializable
private data class DriveFileListResponse(
    val files: List<DriveFileMeta> = emptyList(),
)

@Serializable
private data class DriveFileMeta(
    val id: String? = null,
    val name: String? = null,
    val modifiedTime: String? = null,
)
