package com.rgplayer.shared.db

import com.rgplayer.shared.model.*
import java.text.Collator
import java.util.Locale
import java.util.UUID

class RgPlayerRepository(val db: SqlDatabase) {
    init {
        RgPlayerSchema.initialize(db)
    }

    // ---- Library Roots ----

    fun getLibraryRoots(): List<Pair<String, String>> =
        db.query("SELECT uri, display_name FROM library_roots ORDER BY added_at ASC") { row ->
            (row.getString("uri") ?: "") to (row.getString("display_name") ?: "")
        }

    fun addLibraryRoot(uri: String, displayName: String) {
        db.execute(
            "INSERT OR IGNORE INTO library_roots(id, uri, display_name, added_at) VALUES (?, ?, ?, ?)",
            listOf(UUID.randomUUID().toString(), uri, displayName, System.currentTimeMillis()),
        )
    }

    fun removeLibraryRoot(uri: String) {
        db.execute("DELETE FROM library_roots WHERE uri = ?", listOf(uri))
    }

    // ---- Tracks (Zero-Duplication Canonical Store) ----

    fun getAllTracks(): List<Track> =
        db.query("SELECT * FROM tracks ORDER BY added_at DESC", mapper = ::mapTrack)

    fun getTrackById(id: String): Track? =
        db.query("SELECT * FROM tracks WHERE id = ?", listOf(id), ::mapTrack).firstOrNull()

    fun findTrackByContentHash(contentHash: String): Track? =
        db.query(
            "SELECT * FROM tracks WHERE content_hash = ? OR previous_content_hash = ?",
            listOf(contentHash, contentHash),
            ::mapTrack,
        ).firstOrNull()

    fun findTrackByRelativePath(relativePath: String): Track? =
        db.query(
            "SELECT * FROM tracks WHERE LOWER(relative_path) = LOWER(?)",
            listOf(relativePath),
            ::mapTrack,
        ).firstOrNull()

    /**
     * Fallback lookup by exact filename (case-insensitive) when audio files are moved or
     * flattened from multiple subfolders into one directory.
     *
     * Safety guardrails (prevents colliding two distinct files that happen to share a common
     * filename like `Intro.mp3` or `Track 01.mp3`):
     *  - Never relinks to a track already matched in the current scan ([excludeTrackIds]).
     *  - Requires duration proximity (±5s) when both durations are known, or file-size proximity
     *    when duration is missing.
     *  - Never steals a track that is still live on disk at a different filesystem path.
     */
    fun findTrackByFileNameForRelink(
        fileName: String,
        preferredSize: Long = 0L,
        preferredDurationMs: Long = 0L,
        excludeTrackIds: Set<String> = emptySet(),
        incomingRelativePath: String = "",
        onlyUnavailable: Boolean = false,
    ): Track? {
        if (fileName.isBlank()) return null
        val candidates = db.query(
            "SELECT * FROM tracks WHERE LOWER(file_name) = LOWER(?)",
            listOf(fileName),
            ::mapTrack,
        ).filter { candidate ->
            if (candidate.id in excludeTrackIds) return@filter false
            if (onlyUnavailable && candidate.isAvailableLocally) return@filter false

            // If this candidate is currently available at a real file path that STILL exists
            // on disk and differs from the incoming path, it was NOT moved — do not overwrite it!
            if (
                candidate.isAvailableLocally &&
                candidate.localUri.isNotBlank() &&
                !candidate.localUri.startsWith("content://", ignoreCase = true) &&
                !candidate.relativePath.equals(incomingRelativePath, ignoreCase = true)
            ) {
                val existingFile = runCatching {
                    if (candidate.localUri.startsWith("file://", ignoreCase = true)) {
                        java.io.File(java.net.URI(candidate.localUri))
                    } else {
                        java.io.File(candidate.localUri)
                    }
                }.getOrNull()
                if (existingFile != null && existingFile.exists()) {
                    return@filter false
                }
            }

            // Acoustic/file identity compatibility check
            val durationCompatible = if (preferredDurationMs > 0L && candidate.durationMs > 0L) {
                kotlin.math.abs(candidate.durationMs - preferredDurationMs) <= 5_000L
            } else {
                true
            }
            if (!durationCompatible) return@filter false

            val sizeCompatible = if (preferredDurationMs <= 0L || candidate.durationMs <= 0L) {
                if (preferredSize > 0L && candidate.fileSize > 0L) {
                    val maxSize = maxOf(preferredSize, candidate.fileSize)
                    val allowedDelta = maxOf(1_500_000L, (maxSize * 0.25).toLong())
                    kotlin.math.abs(candidate.fileSize - preferredSize) <= allowedDelta
                } else {
                    true
                }
            } else {
                true
            }
            sizeCompatible
        }
        if (candidates.isEmpty()) return null
        if (candidates.size == 1) return candidates.first()

        // Prefer unlinked/moved tracks, then closest duration, then closest file size
        return candidates
            .sortedWith(
                compareBy<Track>(
                    { if (it.isAvailableLocally) 1 else 0 },
                    {
                        if (preferredDurationMs > 0L && it.durationMs > 0L) {
                            kotlin.math.abs(it.durationMs - preferredDurationMs)
                        } else {
                            Long.MAX_VALUE
                        }
                    },
                    {
                        if (preferredSize > 0L && it.fileSize > 0L) {
                            kotlin.math.abs(it.fileSize - preferredSize)
                        } else {
                            Long.MAX_VALUE
                        }
                    },
                ),
            )
            .firstOrNull()
    }

    fun markAllTracksUnavailable() {
        db.execute("UPDATE tracks SET is_available_locally = 0")
    }

    /**
     * Marks any track NOT present in [availableTrackIds] as unavailable locally, keeping
     * currently available tracks playable throughout progressive batch scans.
     * If [protectedTrackIds] is provided (e.g., tracks belonging to temporarily disconnected roots),
     * those tracks are NOT marked unavailable.
     */
    fun markTracksUnavailableExcept(
        availableTrackIds: Set<String>,
        protectedTrackIds: Set<String> = emptySet(),
    ) {
        if (availableTrackIds.isEmpty() && protectedTrackIds.isEmpty()) {
            markAllTracksUnavailable()
            return
        }
        val allIds = db.query("SELECT id FROM tracks WHERE is_available_locally = 1") { it.getString("id") ?: "" }
        val toMarkUnavailable = allIds.filter {
            it.isNotBlank() && it !in availableTrackIds && it !in protectedTrackIds
        }
        if (toMarkUnavailable.isEmpty()) return
        db.transaction {
            for (id in toMarkUnavailable) {
                db.execute("UPDATE tracks SET is_available_locally = 0 WHERE id = ?", listOf(id))
            }
        }
    }

    fun markTrackIdsUnavailable(trackIds: Set<String>) {
        if (trackIds.isEmpty()) return
        db.transaction {
            for (id in trackIds) {
                if (id.isNotBlank()) {
                    db.execute("UPDATE tracks SET is_available_locally = 0 WHERE id = ?", listOf(id))
                }
            }
        }
    }

    /**
     * Upserts a locally scanned track. Relinks by:
     * 1) contentHash / previousContentHash (survives moves, renames & cross-device sync)
     * 2) relativePath (survives in-place tag edits)
     * 3) guarded fileName fallback (survives flattening subfolders into one folder even after tag edits,
     *    without colliding distinct live files that share a filename!)
     * Preserves canonical Track ID, all playlist memberships, verified metadata & lyrics with zero duplication.
     */
    fun upsertOrRelinkScannedTrack(
        scanned: Track,
        excludeTrackIds: Set<String> = emptySet(),
        allowFilenameFallback: Boolean = true,
        onlyUnavailableForFilenameFallback: Boolean = false,
    ): Pair<Track, Boolean> {
        val existing = findTrackByContentHash(scanned.contentHash)?.takeIf { it.id !in excludeTrackIds }
            ?: findTrackByRelativePath(scanned.relativePath)?.takeIf { it.id !in excludeTrackIds }
            ?: if (allowFilenameFallback) {
                findTrackByFileNameForRelink(
                    fileName = scanned.fileName,
                    preferredSize = scanned.fileSize,
                    preferredDurationMs = scanned.durationMs,
                    excludeTrackIds = excludeTrackIds,
                    incomingRelativePath = scanned.relativePath,
                    onlyUnavailable = onlyUnavailableForFilenameFallback,
                )
            } else {
                null
            }

        return if (existing != null) {
            // Audio file on disk is the source of truth for tags!
            // When the file's contentHash or modified timestamp changes (e.g. fixed on another device),
            // we refresh tags from the audio file while keeping playlist links & Track ID intact.
            val fileUpdated = existing.contentHash != scanned.contentHash || scanned.fileModifiedAt > existing.fileModifiedAt
            val merged = existing.copy(
                previousContentHash = if (existing.contentHash != scanned.contentHash) existing.contentHash else existing.previousContentHash,
                contentHash = scanned.contentHash,
                relativePath = scanned.relativePath,
                localUri = scanned.localUri,
                fileName = scanned.fileName,
                fileSize = scanned.fileSize,
                fileModifiedAt = scanned.fileModifiedAt,
                durationMs = if (scanned.durationMs > 0) scanned.durationMs else existing.durationMs,
                title = if (fileUpdated || !existing.metadataVerified) scanned.title.ifBlank { existing.title } else existing.title,
                artist = if (fileUpdated || !existing.metadataVerified) scanned.artist.ifBlank { existing.artist } else existing.artist,
                album = if (fileUpdated || !existing.metadataVerified) scanned.album.ifBlank { existing.album } else existing.album,
                albumArtist = if (fileUpdated || !existing.metadataVerified) scanned.albumArtist.ifBlank { existing.albumArtist } else existing.albumArtist,
                year = if (fileUpdated || !existing.metadataVerified) scanned.year ?: existing.year else existing.year,
                genre = if (fileUpdated || !existing.metadataVerified) scanned.genre.ifBlank { existing.genre } else existing.genre,
                trackNumber = if (fileUpdated || !existing.metadataVerified) scanned.trackNumber ?: existing.trackNumber else existing.trackNumber,
                artworkPath = if (fileUpdated) (scanned.artworkPath ?: existing.artworkPath) else (existing.artworkPath ?: scanned.artworkPath),
                bpm = existing.bpm ?: scanned.bpm,
                musicalKey = existing.musicalKey ?: scanned.musicalKey,
                energy = existing.energy ?: scanned.energy,
                brightness = existing.brightness ?: scanned.brightness,
                isAvailableLocally = true,
                updatedAt = System.currentTimeMillis(),
            )
            saveTrack(merged)
            merged to true
        } else {
            saveTrack(scanned)
            scanned to false
        }
    }

    fun saveTrack(track: Track) {
        val exists = db.query("SELECT 1 AS x FROM tracks WHERE id = ?", listOf(track.id)) { it.getInt("x") }.isNotEmpty()
        if (exists) {
            db.execute(
                """
                UPDATE tracks SET
                    content_hash = ?, previous_content_hash = ?, relative_path = ?, local_uri = ?, file_name = ?, file_size = ?,
                    file_modified_at = ?, title = ?, artist = ?, album = ?, album_artist = ?,
                    year = ?, genre = ?, track_number = ?, duration_ms = ?, artwork_path = ?,
                    added_at = ?, updated_at = ?, is_available_locally = ?, metadata_verified = ?,
                    bpm = ?, musical_key = ?, energy = ?, brightness = ?,
                    play_count = ?, skip_count = ?, last_played_at = ?
                WHERE id = ?
                """.trimIndent(),
                listOf(
                    track.contentHash,
                    track.previousContentHash,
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
                    track.bpm?.toDouble(),
                    track.musicalKey,
                    track.energy?.toDouble(),
                    track.brightness?.toDouble(),
                    track.playCount,
                    track.skipCount,
                    track.lastPlayedAt,
                    track.id,
                ),
            )
        } else {
            db.execute(
                """
                INSERT INTO tracks (
                    id, content_hash, previous_content_hash, relative_path, local_uri, file_name, file_size, file_modified_at,
                    title, artist, album, album_artist, year, genre, track_number, duration_ms,
                    artwork_path, added_at, updated_at, is_available_locally, metadata_verified,
                    bpm, musical_key, energy, brightness, play_count, skip_count, last_played_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                listOf(
                    track.id,
                    track.contentHash,
                    track.previousContentHash,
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
                    track.bpm?.toDouble(),
                    track.musicalKey,
                    track.energy?.toDouble(),
                    track.brightness?.toDouble(),
                    track.playCount,
                    track.skipCount,
                    track.lastPlayedAt,
                ),
            )
        }
    }

    fun updateTrackMetadata(
        trackId: String,
        patch: MetadataPatch,
        newArtworkPath: String?,
        newContentHash: String? = null,
        newLocalUri: String? = null,
        newFileName: String? = null,
        newRelativePath: String? = null,
        newFileSize: Long? = null,
        newFileModifiedAt: Long? = null,
    ): Track? {
        val current = getTrackById(trackId) ?: return null
        val hashChanged = newContentHash != null && newContentHash != current.contentHash
        val updated = current.copy(
            previousContentHash = if (hashChanged) current.contentHash else current.previousContentHash,
            contentHash = newContentHash ?: current.contentHash,
            localUri = newLocalUri?.takeIf { it.isNotBlank() } ?: current.localUri,
            fileName = newFileName?.takeIf { it.isNotBlank() } ?: current.fileName,
            relativePath = newRelativePath?.takeIf { it.isNotBlank() } ?: current.relativePath,
            fileSize = newFileSize?.takeIf { it > 0L } ?: current.fileSize,
            fileModifiedAt = newFileModifiedAt?.takeIf { it > 0L } ?: current.fileModifiedAt,
            title = patch.title?.takeIf { it.isNotBlank() } ?: current.title,
            artist = patch.artist?.takeIf { it.isNotBlank() } ?: current.artist,
            album = patch.album ?: current.album,
            albumArtist = patch.albumArtist ?: current.albumArtist,
            year = patch.year ?: current.year,
            genre = patch.genre ?: current.genre,
            trackNumber = patch.trackNumber ?: current.trackNumber,
            artworkPath = newArtworkPath ?: current.artworkPath,
            metadataVerified = true,
            updatedAt = System.currentTimeMillis(),
        )
        saveTrack(updated)
        if (hashChanged) {
            db.execute("UPDATE lyrics SET content_hash = ? WHERE track_id = ?", listOf(newContentHash, trackId))
        }
        return updated
    }

    // ---- Playlists (Zero-Duplication Many-to-Many) ----

    fun getAllPlaylists(): List<Playlist> =
        db.query(
            """
            SELECT p.*,
                   COUNT(pt.track_id) AS track_count,
                   COALESCE(SUM(t.duration_ms), 0) AS total_duration_ms
            FROM playlists p
            LEFT JOIN playlist_tracks pt ON pt.playlist_id = p.id
            LEFT JOIN tracks t ON t.id = pt.track_id
            WHERE p.deleted_at IS NULL
            GROUP BY p.id
            ORDER BY p.is_pinned DESC, p.updated_at DESC
            """.trimIndent(),
            mapper = ::mapPlaylist,
        )

    fun getPlaylistById(playlistId: String): Playlist? =
        db.query(
            """
            SELECT p.*,
                   COUNT(pt.track_id) AS track_count,
                   COALESCE(SUM(t.duration_ms), 0) AS total_duration_ms
            FROM playlists p
            LEFT JOIN playlist_tracks pt ON pt.playlist_id = p.id
            LEFT JOIN tracks t ON t.id = pt.track_id
            WHERE p.id = ? AND p.deleted_at IS NULL
            GROUP BY p.id
            """.trimIndent(),
            listOf(playlistId),
            ::mapPlaylist,
        ).firstOrNull()

    fun createPlaylist(
        name: String,
        description: String = "",
        coverPath: String? = null,
        coverBase64: String? = null,
    ): Playlist {
        val now = System.currentTimeMillis()
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            description = description.trim(),
            coverPath = coverPath,
            coverBase64 = coverBase64,
            createdAt = now,
            updatedAt = now,
        )
        savePlaylist(playlist)
        return playlist
    }

    fun createPlaylistFromTracks(
        name: String,
        description: String = "",
        trackIds: List<String>,
        coverPath: String? = null,
        coverBase64: String? = null,
    ): Playlist {
        val now = System.currentTimeMillis()
        val uniqueTrackIds = trackIds.filter { it.isNotBlank() }.distinct()
        val playlist = Playlist(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            description = description.trim(),
            coverPath = coverPath,
            coverBase64 = coverBase64,
            createdAt = now,
            updatedAt = now,
            trackCount = uniqueTrackIds.size,
        )
        db.transaction {
            savePlaylist(playlist)
            uniqueTrackIds.forEachIndexed { idx, trackId ->
                db.execute(
                    "INSERT OR IGNORE INTO playlist_tracks(playlist_id, track_id, position, added_at) VALUES (?, ?, ?, ?)",
                    listOf(playlist.id, trackId, idx, now),
                )
            }
        }
        return getPlaylistById(playlist.id) ?: playlist
    }

    fun savePlaylist(playlist: Playlist) {
        val exists = db.query("SELECT 1 AS x FROM playlists WHERE id = ?", listOf(playlist.id)) { it.getInt("x") }.isNotEmpty()
        if (exists) {
            db.execute(
                """
                UPDATE playlists SET
                    name = ?, description = ?, cover_path = ?, cover_data = ?, created_at = ?, updated_at = ?,
                    sort_order = ?, sort_direction = ?, is_pinned = ?, deleted_at = NULL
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
        } else {
            db.execute(
                """
                INSERT INTO playlists (
                    id, name, description, cover_path, cover_data, created_at, updated_at, sort_order, sort_direction, is_pinned, deleted_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL)
                """.trimIndent(),
                listOf(
                    playlist.id,
                    playlist.name,
                    playlist.description,
                    playlist.coverPath,
                    playlist.coverBase64,
                    playlist.createdAt,
                    playlist.updatedAt,
                    playlist.sortOrder.name,
                    playlist.sortDirection.name,
                    if (playlist.isPinned) 1 else 0,
                ),
            )
        }
    }

    fun renamePlaylist(playlistId: String, name: String, description: String) {
        db.execute(
            "UPDATE playlists SET name = ?, description = ?, updated_at = ? WHERE id = ?",
            listOf(name.trim(), description.trim(), System.currentTimeMillis(), playlistId),
        )
    }

    fun updatePlaylistDetails(
        playlistId: String,
        name: String,
        description: String,
        coverPath: String?,
        coverBase64: String?,
        clearCover: Boolean = false,
    ) {
        val now = System.currentTimeMillis()
        when {
            clearCover -> {
                db.execute(
                    "UPDATE playlists SET name = ?, description = ?, cover_path = NULL, cover_data = NULL, updated_at = ? WHERE id = ?",
                    listOf(name.trim(), description.trim(), now, playlistId),
                )
            }
            coverPath != null || coverBase64 != null -> {
                db.execute(
                    "UPDATE playlists SET name = ?, description = ?, cover_path = ?, cover_data = ?, updated_at = ? WHERE id = ?",
                    listOf(name.trim(), description.trim(), coverPath, coverBase64, now, playlistId),
                )
            }
            else -> {
                renamePlaylist(playlistId, name, description)
            }
        }
    }

    fun updatePlaylistCoverPath(playlistId: String, coverPath: String) {
        db.execute("UPDATE playlists SET cover_path = ? WHERE id = ?", listOf(coverPath, playlistId))
    }

    fun updatePlaylistSort(playlistId: String, sortOrder: PlaylistSortOrder, direction: SortDirection) {
        db.execute(
            "UPDATE playlists SET sort_order = ?, sort_direction = ?, updated_at = ? WHERE id = ?",
            listOf(sortOrder.name, direction.name, System.currentTimeMillis(), playlistId),
        )
    }

    fun togglePlaylistPinned(playlistId: String) {
        db.execute(
            "UPDATE playlists SET is_pinned = CASE WHEN is_pinned = 1 THEN 0 ELSE 1 END, updated_at = ? WHERE id = ?",
            listOf(System.currentTimeMillis(), playlistId),
        )
    }

    fun deletePlaylist(playlistId: String) {
        db.transaction {
            db.execute("DELETE FROM playlist_tracks WHERE playlist_id = ?", listOf(playlistId))
            db.execute("UPDATE playlists SET deleted_at = ?, updated_at = ? WHERE id = ?", listOf(System.currentTimeMillis(), System.currentTimeMillis(), playlistId))
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String): Boolean {
        val existing = db.query(
            "SELECT 1 AS x FROM playlist_tracks WHERE playlist_id = ? AND track_id = ?",
            listOf(playlistId, trackId),
        ) { it.getInt("x") }
        if (existing.isNotEmpty()) return false

        val nextPos = db.query(
            "SELECT COALESCE(MAX(position), -1) + 1 AS next_pos FROM playlist_tracks WHERE playlist_id = ?",
            listOf(playlistId),
        ) { it.getInt("next_pos") ?: 0 }.firstOrNull() ?: 0

        val now = System.currentTimeMillis()
        db.transaction {
            db.execute(
                "INSERT INTO playlist_tracks(playlist_id, track_id, position, added_at) VALUES (?, ?, ?, ?)",
                listOf(playlistId, trackId, nextPos, now),
            )
            db.execute("UPDATE playlists SET updated_at = ? WHERE id = ?", listOf(now, playlistId))
        }
        return true
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        val now = System.currentTimeMillis()
        db.transaction {
            db.execute(
                "DELETE FROM playlist_tracks WHERE playlist_id = ? AND track_id = ?",
                listOf(playlistId, trackId),
            )
            db.execute("UPDATE playlists SET updated_at = ? WHERE id = ?", listOf(now, playlistId))
        }
    }

    fun reorderPlaylistTrack(
        playlistId: String,
        fromIndex: Int,
        toIndex: Int,
        direction: SortDirection = SortDirection.ASC,
    ) {
        val visibleEntries = getPlaylistTrackEntries(playlistId, PlaylistSortOrder.CUSTOM, direction).toMutableList()
        if (fromIndex !in visibleEntries.indices || toIndex !in visibleEntries.indices || fromIndex == toIndex) return
        val moved = visibleEntries.removeAt(fromIndex)
        visibleEntries.add(toIndex, moved)
        val canonicalAsc = if (direction == SortDirection.DESC) visibleEntries.reversed() else visibleEntries
        val now = System.currentTimeMillis()
        db.transaction {
            canonicalAsc.forEachIndexed { idx, entry ->
                db.execute(
                    "UPDATE playlist_tracks SET position = ? WHERE playlist_id = ? AND track_id = ?",
                    listOf(idx, playlistId, entry.trackId),
                )
            }
            db.execute("UPDATE playlists SET updated_at = ? WHERE id = ?", listOf(now, playlistId))
        }
    }

    /**
     * Lightweight single-query cover lookup for ALL playlists in canonical CUSTOM order.
     * Avoids N+1 queries and full Track row hydration when rendering Home & Library playlist mosaics.
     */
    fun getPlaylistCoverPathsBatch(maxPerPlaylist: Int = 4): Map<String, List<String>> {
        val result = linkedMapOf<String, MutableList<String>>()
        db.query(
            """
            SELECT pt.playlist_id, t.artwork_path
            FROM playlist_tracks pt
            INNER JOIN tracks t ON t.id = pt.track_id
            WHERE t.artwork_path IS NOT NULL AND t.artwork_path != ''
            ORDER BY pt.playlist_id ASC, pt.position ASC
            """.trimIndent(),
        ) { row ->
            val playlistId = row.getString("playlist_id") ?: return@query
            val artPath = row.getString("artwork_path") ?: return@query
            val list = result.getOrPut(playlistId) { mutableListOf() }
            if (list.size < maxPerPlaylist && artPath !in list) {
                list.add(artPath)
            }
        }
        return result
    }

    fun getPlaylistsContainingTrack(trackId: String): Set<String> =
        db.query(
            "SELECT playlist_id FROM playlist_tracks WHERE track_id = ?",
            listOf(trackId),
        ) { it.getString("playlist_id") ?: "" }.toSet()

    fun getPlaylistMembershipsByTrack(): Map<String, Set<String>> {
        val map = mutableMapOf<String, MutableSet<String>>()
        db.query("SELECT track_id, playlist_id FROM playlist_tracks") { row ->
            val tId = row.getString("track_id")
            val pId = row.getString("playlist_id")
            if (!tId.isNullOrBlank() && !pId.isNullOrBlank()) {
                map.getOrPut(tId) { mutableSetOf() }.add(pId)
            }
        }
        return map
    }

    fun updateTrackAudioFeatures(
        trackId: String,
        bpm: Float?,
        musicalKey: String?,
        energy: Float?,
        brightness: Float?,
    ) {
        db.execute(
            """
            UPDATE tracks SET
                bpm = COALESCE(?, bpm),
                musical_key = COALESCE(?, musical_key),
                energy = COALESCE(?, energy),
                brightness = COALESCE(?, brightness),
                updated_at = ?
            WHERE id = ?
            """.trimIndent(),
            listOf(
                bpm?.toDouble(),
                musicalKey,
                energy?.toDouble(),
                brightness?.toDouble(),
                System.currentTimeMillis(),
                trackId,
            ),
        )
    }

    fun recordTrackPlay(trackId: String, skippedEarly: Boolean = false) {
        val now = System.currentTimeMillis()
        if (skippedEarly) {
            db.execute(
                "UPDATE tracks SET skip_count = skip_count + 1, last_played_at = ? WHERE id = ?",
                listOf(now, trackId),
            )
        } else {
            db.execute(
                "UPDATE tracks SET play_count = play_count + 1, last_played_at = ? WHERE id = ?",
                listOf(now, trackId),
            )
        }
    }

    fun getPlaylistTrackEntries(
        playlistId: String,
        sortOrder: PlaylistSortOrder,
        direction: SortDirection,
    ): List<PlaylistTrackEntry> {
        val raw = db.query(
            """
            SELECT pt.playlist_id, pt.track_id, pt.position, pt.added_at AS pt_added_at, t.*
            FROM playlist_tracks pt
            INNER JOIN tracks t ON t.id = pt.track_id
            WHERE pt.playlist_id = ?
            ORDER BY pt.position ASC
            """.trimIndent(),
            listOf(playlistId),
        ) { row ->
            PlaylistTrackEntry(
                playlistId = row.getString("playlist_id") ?: playlistId,
                trackId = row.getString("track_id") ?: "",
                position = row.getInt("position") ?: 0,
                addedAt = row.getLong("pt_added_at") ?: 0L,
                track = mapTrack(row),
            )
        }
        return sortEntries(raw, sortOrder, direction)
    }

    // ---- Lyrics ----

    fun getLyrics(trackId: String, contentHash: String? = null): LyricsRecord? {
        val direct = db.query("SELECT * FROM lyrics WHERE track_id = ?", listOf(trackId), ::mapLyrics).firstOrNull()
        if (direct != null) return direct
        if (contentHash != null) {
            return db.query("SELECT * FROM lyrics WHERE content_hash = ?", listOf(contentHash), ::mapLyrics).firstOrNull()
        }
        return null
    }

    fun saveLyrics(record: LyricsRecord) {
        db.execute(
            """
            INSERT OR REPLACE INTO lyrics(track_id, content_hash, synced_lrc, plain_lyrics, source, updated_at)
            VALUES (?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            listOf(
                record.trackId,
                record.contentHash,
                record.syncedLrc,
                record.plainLyrics,
                record.source,
                record.updatedAt,
            ),
        )
    }

    fun getAllLyrics(): List<LyricsRecord> =
        db.query("SELECT * FROM lyrics", mapper = ::mapLyrics)

    // ---- Sync Key/Value State ----

    fun getSyncValue(key: String): String? =
        db.query("SELECT value FROM sync_state WHERE key = ?", listOf(key)) { it.getString("value") }.firstOrNull()

    fun setSyncValue(key: String, value: String) {
        db.execute("INSERT OR REPLACE INTO sync_state(key, value) VALUES (?, ?)", listOf(key, value))
    }

    // ---- Per-Playlist & Per-Folder Resume Points ----

    fun saveContextResumePoint(point: ContextResumePoint) {
        db.transaction {
            val existingUpdatedAt = db.query(
                "SELECT updated_at FROM context_resume_points WHERE context_key = ?",
                listOf(point.contextKey),
            ) { it.getLong("updated_at") ?: 0L }.firstOrNull()
            if (existingUpdatedAt != null && point.updatedAt < existingUpdatedAt) {
                return@transaction
            }
            db.execute(
                """
                INSERT OR REPLACE INTO context_resume_points (
                    context_key, context_type, context_id, track_id,
                    track_content_hash, track_relative_path, track_file_name, track_title,
                    position_ms, updated_at, deleted_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent(),
                listOf(
                    point.contextKey,
                    point.contextType.name,
                    point.contextId,
                    point.trackId,
                    point.trackContentHash,
                    point.trackRelativePath,
                    point.trackFileName,
                    point.trackTitle,
                    point.positionMs.coerceAtLeast(0L),
                    point.updatedAt,
                    point.deletedAt,
                ),
            )
        }
    }

    fun getContextResumePoint(contextKey: String): ContextResumePoint? =
        db.query(
            "SELECT * FROM context_resume_points WHERE context_key = ? AND deleted_at IS NULL",
            listOf(contextKey),
            ::mapContextResumePoint,
        ).firstOrNull()

    fun getContextResumePointRaw(contextKey: String): ContextResumePoint? =
        db.query(
            "SELECT * FROM context_resume_points WHERE context_key = ?",
            listOf(contextKey),
            ::mapContextResumePoint,
        ).firstOrNull()

    fun getAllContextResumePoints(includeDeleted: Boolean = false): List<ContextResumePoint> =
        if (includeDeleted) {
            db.query("SELECT * FROM context_resume_points ORDER BY updated_at DESC", mapper = ::mapContextResumePoint)
        } else {
            db.query(
                "SELECT * FROM context_resume_points WHERE deleted_at IS NULL ORDER BY updated_at DESC",
                mapper = ::mapContextResumePoint,
            )
        }

    fun clearContextResumePoint(
        contextKey: String,
        contextType: PlaybackContextType = PlaybackContextType.PLAYLIST,
        contextId: String = "",
        clearedAt: Long = System.currentTimeMillis(),
    ) {
        db.transaction {
            val existing = getContextResumePointRaw(contextKey)
            val ts = maxOf(clearedAt, (existing?.updatedAt ?: 0L) + 1L)
            if (existing != null) {
                db.execute(
                    "UPDATE context_resume_points SET position_ms = 0, updated_at = ?, deleted_at = ? WHERE context_key = ?",
                    listOf(ts, ts, contextKey),
                )
            } else {
                db.execute(
                    """
                    INSERT OR REPLACE INTO context_resume_points (
                        context_key, context_type, context_id, track_id,
                        track_content_hash, track_relative_path, track_file_name, track_title,
                        position_ms, updated_at, deleted_at
                    ) VALUES (?, ?, ?, '', '', '', '', '', 0, ?, ?)
                    """.trimIndent(),
                    listOf(contextKey, contextType.name, contextId, ts, ts),
                )
            }
        }
    }

    // ---- User Profile (Synced with Google Drive & Portable Backups) ----

    fun getUserProfile(): UserProfile {
        val displayName = getSyncValue("profile_display_name").orEmpty()
        val bio = getSyncValue("profile_bio").orEmpty()
        val avatarPath = getSyncValue("profile_avatar_path")?.takeIf { it.isNotBlank() }
        val avatarBase64 = getSyncValue("profile_avatar_base64")?.takeIf { it.isNotBlank() }
        val updatedAt = getSyncValue("profile_updated_at")?.toLongOrNull() ?: 0L
        return UserProfile(
            displayName = displayName,
            bio = bio,
            avatarPath = avatarPath,
            avatarBase64 = avatarBase64,
            updatedAt = updatedAt,
        )
    }

    fun saveUserProfile(profile: UserProfile) {
        db.transaction {
            setSyncValue("profile_display_name", profile.displayName.trim())
            setSyncValue("profile_bio", profile.bio.trim())
            setSyncValue("profile_avatar_path", profile.avatarPath.orEmpty())
            setSyncValue("profile_avatar_base64", profile.avatarBase64.orEmpty())
            setSyncValue("profile_updated_at", profile.updatedAt.toString())
        }
    }

    private fun mapContextResumePoint(row: SqlRow): ContextResumePoint = ContextResumePoint(
        contextKey = row.getString("context_key") ?: "",
        contextType = runCatching {
            PlaybackContextType.valueOf(row.getString("context_type") ?: "PLAYLIST")
        }.getOrDefault(PlaybackContextType.PLAYLIST),
        contextId = row.getString("context_id") ?: "",
        trackId = row.getString("track_id") ?: "",
        trackContentHash = row.getString("track_content_hash") ?: "",
        trackRelativePath = row.getString("track_relative_path") ?: "",
        trackFileName = row.getString("track_file_name") ?: "",
        trackTitle = row.getString("track_title") ?: "",
        positionMs = row.getLong("position_ms") ?: 0L,
        updatedAt = row.getLong("updated_at") ?: 0L,
        deletedAt = row.getLong("deleted_at"),
    )

    // ---- Sorting Helpers (Unicode & Persian aware) ----

    companion object {
        private val collator: Collator = Collator.getInstance(Locale.getDefault()).apply {
            strength = Collator.PRIMARY
        }

        fun sortTracks(
            tracks: List<Track>,
            sortOrder: PlaylistSortOrder,
            direction: SortDirection,
        ): List<Track> {
            val sorted = when (sortOrder) {
                PlaylistSortOrder.CUSTOM -> tracks
                PlaylistSortOrder.TITLE -> tracks.sortedWith { a, b -> collator.compare(a.title, b.title) }
                PlaylistSortOrder.ARTIST -> tracks.sortedWith { a, b ->
                    val c = collator.compare(a.artist, b.artist)
                    if (c != 0) c else collator.compare(a.title, b.title)
                }
                PlaylistSortOrder.ALBUM -> tracks.sortedWith { a, b ->
                    val c = collator.compare(a.album, b.album)
                    if (c != 0) c else (a.trackNumber ?: Int.MAX_VALUE).compareTo(b.trackNumber ?: Int.MAX_VALUE)
                }
                PlaylistSortOrder.RECENTLY_ADDED -> tracks.sortedBy { it.addedAt }
                PlaylistSortOrder.FILE_DATE -> tracks.sortedBy { it.fileModifiedAt }
                PlaylistSortOrder.DURATION -> tracks.sortedBy { it.durationMs }
            }
            return if (direction == SortDirection.DESC) sorted.reversed() else sorted
        }

        fun sortEntries(
            entries: List<PlaylistTrackEntry>,
            sortOrder: PlaylistSortOrder,
            direction: SortDirection,
        ): List<PlaylistTrackEntry> {
            val sorted = when (sortOrder) {
                PlaylistSortOrder.CUSTOM -> entries.sortedBy { it.position }
                PlaylistSortOrder.TITLE -> entries.sortedWith { a, b -> collator.compare(a.track.title, b.track.title) }
                PlaylistSortOrder.ARTIST -> entries.sortedWith { a, b ->
                    val c = collator.compare(a.track.artist, b.track.artist)
                    if (c != 0) c else collator.compare(a.track.title, b.track.title)
                }
                PlaylistSortOrder.ALBUM -> entries.sortedWith { a, b ->
                    val c = collator.compare(a.track.album, b.track.album)
                    if (c != 0) c else (a.track.trackNumber ?: Int.MAX_VALUE).compareTo(b.track.trackNumber ?: Int.MAX_VALUE)
                }
                PlaylistSortOrder.RECENTLY_ADDED -> entries.sortedBy { it.addedAt }
                PlaylistSortOrder.FILE_DATE -> entries.sortedBy { it.track.fileModifiedAt }
                PlaylistSortOrder.DURATION -> entries.sortedBy { it.track.durationMs }
            }
            return if (direction == SortDirection.DESC) sorted.reversed() else sorted
        }
    }

    private fun mapTrack(row: SqlRow): Track = Track(
        id = row.getString("id") ?: "",
        contentHash = row.getString("content_hash") ?: "",
        previousContentHash = row.getString("previous_content_hash"),
        relativePath = row.getString("relative_path") ?: "",
        localUri = row.getString("local_uri") ?: "",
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
        artworkPath = row.getString("artwork_path"),
        addedAt = row.getLong("added_at") ?: 0L,
        updatedAt = row.getLong("updated_at") ?: 0L,
        isAvailableLocally = (row.getInt("is_available_locally") ?: 1) == 1,
        metadataVerified = (row.getInt("metadata_verified") ?: 0) == 1,
        bpm = row.getDouble("bpm")?.toFloat(),
        musicalKey = row.getString("musical_key"),
        energy = row.getDouble("energy")?.toFloat(),
        brightness = row.getDouble("brightness")?.toFloat(),
        playCount = row.getInt("play_count") ?: 0,
        skipCount = row.getInt("skip_count") ?: 0,
        lastPlayedAt = row.getLong("last_played_at"),
    )

    private fun mapPlaylist(row: SqlRow): Playlist = Playlist(
        id = row.getString("id") ?: "",
        name = row.getString("name") ?: "Untitled Playlist",
        description = row.getString("description") ?: "",
        coverPath = row.getString("cover_path"),
        coverBase64 = row.getString("cover_data"),
        createdAt = row.getLong("created_at") ?: 0L,
        updatedAt = row.getLong("updated_at") ?: 0L,
        sortOrder = runCatching { PlaylistSortOrder.valueOf(row.getString("sort_order") ?: "CUSTOM") }
            .getOrDefault(PlaylistSortOrder.CUSTOM),
        sortDirection = runCatching { SortDirection.valueOf(row.getString("sort_direction") ?: "ASC") }
            .getOrDefault(SortDirection.ASC),
        trackCount = row.getInt("track_count") ?: 0,
        totalDurationMs = row.getLong("total_duration_ms") ?: 0L,
        isPinned = (row.getInt("is_pinned") ?: 0) == 1,
    )

    private fun mapLyrics(row: SqlRow): LyricsRecord = LyricsRecord(
        trackId = row.getString("track_id") ?: "",
        contentHash = row.getString("content_hash") ?: "",
        syncedLrc = row.getString("synced_lrc"),
        plainLyrics = row.getString("plain_lyrics"),
        source = row.getString("source") ?: "manual",
        updatedAt = row.getLong("updated_at") ?: 0L,
    )
}
