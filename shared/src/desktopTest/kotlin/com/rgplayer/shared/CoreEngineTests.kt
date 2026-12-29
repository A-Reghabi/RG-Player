package com.rgplayer.shared

import com.rgplayer.shared.db.DesktopSqlDatabase
import com.rgplayer.shared.db.RgPlayerRepository
import com.rgplayer.shared.library.ArtworkCache
import com.rgplayer.shared.library.AudioFileHasher
import com.rgplayer.shared.library.AudioTagEditor
import com.rgplayer.shared.library.FileTagWriteResult
import com.rgplayer.shared.library.LibraryDeltaEvent
import com.rgplayer.shared.library.PlatformLibraryBridge
import com.rgplayer.shared.library.QuickDeltaResult
import com.rgplayer.shared.lyrics.LrcParser
import com.rgplayer.shared.metadata.AudioFileNamer
import com.rgplayer.shared.metadata.MetadataSanitizer
import com.rgplayer.shared.model.ContextResumeBehavior
import com.rgplayer.shared.model.ContextResumePoint
import com.rgplayer.shared.model.LyricsRecord
import com.rgplayer.shared.model.MetadataPatch
import com.rgplayer.shared.model.PlaybackContext
import com.rgplayer.shared.model.PlaybackContextType
import com.rgplayer.shared.model.PlaybackState
import com.rgplayer.shared.model.PlaylistSortOrder
import com.rgplayer.shared.model.RepeatMode
import com.rgplayer.shared.model.ScanProgress
import com.rgplayer.shared.model.SortDirection
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.model.UserProfile
import com.rgplayer.shared.playback.AudioPlayerEngine
import com.rgplayer.shared.playback.QueueManager
import com.rgplayer.shared.recommendation.LocalAudioAnalyzer
import com.rgplayer.shared.recommendation.LocalRecommendationEngine
import com.rgplayer.shared.search.TrackSearchEngine
import com.rgplayer.shared.state.RgPlayerStore
import com.rgplayer.shared.sync.GoogleDriveSyncService
import com.rgplayer.shared.sync.LocalBackupManager
import com.rgplayer.shared.update.GitHubReleaseAsset
import com.rgplayer.shared.update.UpdateCheckerService
import com.rgplayer.shared.update.UpdatePlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class CoreEngineTests {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun openRepo(name: String): Pair<DesktopSqlDatabase, RgPlayerRepository> {
        val dbFile = File(tempFolder.root, "$name.db")
        val db = DesktopSqlDatabase(dbFile.absolutePath)
        return db to RgPlayerRepository(db)
    }

    private fun sampleTrack(
        id: String,
        hash: String = "hash-$id",
        title: String = "Title $id",
        artist: String = "Artist $id",
        album: String = "Album $id",
        durationMs: Long = 180_000L,
        addedAt: Long = 1_000L,
        updatedAt: Long = 1_000L,
        relativePath: String = "music/$id.mp3",
        localUri: String = "E:/Music/$id.mp3",
        trackNumber: Int? = null,
        metadataVerified: Boolean = false,
        artworkPath: String? = null,
    ): Track = Track(
        id = id,
        contentHash = hash,
        relativePath = relativePath,
        localUri = localUri,
        fileName = "$id.mp3",
        fileSize = 4_000_000L,
        fileModifiedAt = addedAt,
        title = title,
        artist = artist,
        album = album,
        trackNumber = trackNumber,
        durationMs = durationMs,
        artworkPath = artworkPath,
        addedAt = addedAt,
        updatedAt = updatedAt,
        isAvailableLocally = true,
        metadataVerified = metadataVerified,
    )

    // 1. Zero-duplication playlist membership
    @Test
    fun zeroDuplicationPlaylistMembership() {
        val (db, repo) = openRepo("zero_dup")
        try {
            val shared = sampleTrack("t1", title = "Shared Song", durationMs = 210_000L)
            val other = sampleTrack("t2", title = "Other Song", durationMs = 150_000L)
            repo.saveTrack(shared)
            repo.saveTrack(other)

            val plA = repo.createPlaylist("Chill")
            val plB = repo.createPlaylist("Workout")

            assertTrue(repo.addTrackToPlaylist(plA.id, shared.id))
            assertFalse("Duplicate add in same playlist must return false", repo.addTrackToPlaylist(plA.id, shared.id))
            assertTrue(repo.addTrackToPlaylist(plA.id, other.id))

            // Add in opposite order to Playlist B
            assertTrue(repo.addTrackToPlaylist(plB.id, other.id))
            Thread.sleep(5)
            assertTrue(repo.addTrackToPlaylist(plB.id, shared.id))

            // Exactly 2 canonical tracks in DB (never duplicated per playlist)
            assertEquals(2, repo.getAllTracks().size)
            assertEquals(setOf(plA.id, plB.id), repo.getPlaylistsContainingTrack(shared.id))

            val entriesA = repo.getPlaylistTrackEntries(plA.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
            val entriesB = repo.getPlaylistTrackEntries(plB.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC)

            assertEquals(listOf("t1", "t2"), entriesA.map { it.trackId })
            assertEquals(listOf(0, 1), entriesA.map { it.position })

            assertEquals(listOf("t2", "t1"), entriesB.map { it.trackId })
            assertEquals(listOf(0, 1), entriesB.map { it.position })
            assertTrue(
                "Independent addedAt timestamps across playlists",
                entriesB.first { it.trackId == shared.id }.addedAt >= entriesA.first { it.trackId == shared.id }.addedAt,
            )

            // Removing from Playlist A leaves Playlist B and canonical track untouched
            repo.removeTrackFromPlaylist(plA.id, shared.id)
            assertEquals(listOf("t2"), repo.getPlaylistTrackEntries(plA.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId })
            assertEquals(listOf("t2", "t1"), repo.getPlaylistTrackEntries(plB.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId })
            assertNotNull(repo.getTrackById(shared.id))
        } finally {
            db.close()
        }
    }

    // 2. Cross-device relinking by contentHash preserves playlist memberships & verified metadata
    @Test
    fun crossDeviceRelinkingByContentHashPreservesPlaylistsAndVerifiedMetadata() {
        val (db, repo) = openRepo("relink")
        try {
            val original = sampleTrack(
                id = "canonical-1",
                hash = "sha256-same-audio",
                title = "Original Raw Tag",
                artist = "Unknown Artist",
                relativePath = "Persian/Track01.mp3",
                localUri = "E:/Music/Persian/Track01.mp3",
            )
            repo.saveTrack(original)

            // User verifies metadata via online lookup & adds to playlist + saves lyrics
            val verified = repo.updateTrackMetadata(
                trackId = original.id,
                patch = MetadataPatch(
                    title = "Verified Title",
                    artist = "Verified Artist",
                    album = "Verified Album",
                    year = 2024,
                    genre = "Indie",
                ),
                newArtworkPath = "/cache/verified_art.jpg",
            )
            assertNotNull(verified)
            assertTrue(verified!!.metadataVerified)

            val playlist = repo.createPlaylist("Favorites")
            repo.addTrackToPlaylist(playlist.id, original.id)
            repo.saveLyrics(
                LyricsRecord(
                    trackId = original.id,
                    contentHash = original.contentHash,
                    syncedLrc = "[00:05.00]Hello world",
                    plainLyrics = "Hello world",
                    source = "lrclib",
                ),
            )

            // Simulate scanning on another device where URI & folder path differ, and file has unverified raw tags
            repo.markAllTracksUnavailable()
            assertFalse(repo.getTrackById(original.id)!!.isAvailableLocally)

            val androidScan = sampleTrack(
                id = "new-random-scan-id",
                hash = "sha256-same-audio",
                title = "Messy Filename Tag",
                artist = "Messy Artist",
                album = "Messy Album",
                relativePath = "Download/Music/Track01.mp3",
                localUri = "content://com.android.externalstorage/document/primary:Music/Track01.mp3",
                metadataVerified = false,
            )

            val (relinkedTrack, wasRelinked) = repo.upsertOrRelinkScannedTrack(androidScan)

            assertTrue(wasRelinked)
            assertEquals("Canonical track ID must be preserved", "canonical-1", relinkedTrack.id)
            assertEquals("No duplicate track rows allowed", 1, repo.getAllTracks().size)
            assertEquals(androidScan.localUri, relinkedTrack.localUri)
            assertTrue(relinkedTrack.isAvailableLocally)

            // Verified metadata & artwork must NOT be overwritten by unverified scan tags
            assertEquals("Verified Title", relinkedTrack.title)
            assertEquals("Verified Artist", relinkedTrack.artist)
            assertEquals("Verified Album", relinkedTrack.album)
            assertEquals(2024, relinkedTrack.year)
            assertEquals("/cache/verified_art.jpg", relinkedTrack.artworkPath)
            assertTrue(relinkedTrack.metadataVerified)

            // Playlist membership & lyrics remain intact
            val entries = repo.getPlaylistTrackEntries(playlist.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
            assertEquals(listOf("canonical-1"), entries.map { it.trackId })
            val lyrics = repo.getLyrics("canonical-1", "sha256-same-audio")
            assertNotNull(lyrics)
            assertEquals("[00:05.00]Hello world", lyrics!!.syncedLrc)
        } finally {
            db.close()
        }
    }

    // 3. Playlist sorting (CUSTOM, TITLE, ARTIST, ALBUM, RECENTLY_ADDED, DURATION, ASC & DESC, Persian/Unicode)
    @Test
    fun playlistSortingAllOrdersAscDescAndPersianUnicode() {
        val (db, repo) = openRepo("sorting")
        try {
            val t1 = sampleTrack(
                id = "t1",
                title = "شب بارانی",
                artist = "همایون شجریان",
                album = "Album B",
                trackNumber = 2,
                durationMs = 240_000L,
            )
            val t2 = sampleTrack(
                id = "t2",
                title = "آسمان آبی",
                artist = "چارتار",
                album = "Album A",
                trackNumber = 1,
                durationMs = 180_000L,
            )
            val t3 = sampleTrack(
                id = "t3",
                title = "Zephyr",
                artist = "Alpha",
                album = "Album A",
                trackNumber = 3,
                durationMs = 300_000L,
            )
            val t4 = sampleTrack(
                id = "t4",
                title = "Aurora",
                artist = "Beta",
                album = "Album C",
                trackNumber = 1,
                durationMs = 120_000L,
            )
            listOf(t1, t2, t3, t4).forEach(repo::saveTrack)

            val pl = repo.createPlaylist("Mixed Unicode")
            // Insert with distinct addedAt timestamps in custom order: t1, t2, t3, t4
            listOf(t1, t2, t3, t4).forEachIndexed { idx, track ->
                repo.db.execute(
                    "INSERT INTO playlist_tracks(playlist_id, track_id, position, added_at) VALUES (?, ?, ?, ?)",
                    listOf(pl.id, track.id, idx, 10_000L + (idx * 1_000L)),
                )
            }

            // CUSTOM ASC & DESC + reorder
            assertEquals(
                listOf("t1", "t2", "t3", "t4"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId },
            )
            assertEquals(
                listOf("t4", "t3", "t2", "t1"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.CUSTOM, SortDirection.DESC).map { it.trackId },
            )
            repo.reorderPlaylistTrack(pl.id, 3, 0)
            assertEquals(
                listOf("t4", "t1", "t2", "t3"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId },
            )

            // TITLE ASC & DESC (Latin & Persian/Unicode ordering is consistent and reversed on DESC)
            val titleAsc = repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.TITLE, SortDirection.ASC).map { it.trackId }
            val titleDesc = repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.TITLE, SortDirection.DESC).map { it.trackId }
            assertEquals(titleAsc.reversed(), titleDesc)
            assertTrue("Aurora comes before Zephyr in ASC", titleAsc.indexOf("t4") < titleAsc.indexOf("t3"))
            assertTrue("آسمان آبی comes before شب بارانی in ASC", titleAsc.indexOf("t2") < titleAsc.indexOf("t1"))

            // ARTIST ASC & DESC
            val artistAsc = repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.ARTIST, SortDirection.ASC).map { it.trackId }
            val artistDesc = repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.ARTIST, SortDirection.DESC).map { it.trackId }
            assertEquals(artistAsc.reversed(), artistDesc)
            assertTrue("Alpha comes before Beta in ASC", artistAsc.indexOf("t3") < artistAsc.indexOf("t4"))

            // ALBUM ASC (with trackNumber tie-breaker within Album A: t2(#1) before t3(#3))
            val albumAsc = repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.ALBUM, SortDirection.ASC).map { it.trackId }
            assertEquals(listOf("t2", "t3", "t1", "t4"), albumAsc)
            assertEquals(
                albumAsc.reversed(),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.ALBUM, SortDirection.DESC).map { it.trackId },
            )

            // RECENTLY_ADDED ASC & DESC
            assertEquals(
                listOf("t1", "t2", "t3", "t4"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.RECENTLY_ADDED, SortDirection.ASC).map { it.trackId },
            )
            assertEquals(
                listOf("t4", "t3", "t2", "t1"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.RECENTLY_ADDED, SortDirection.DESC).map { it.trackId },
            )

            // DURATION ASC & DESC
            assertEquals(
                listOf("t4", "t2", "t1", "t3"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.DURATION, SortDirection.ASC).map { it.trackId },
            )
            assertEquals(
                listOf("t3", "t1", "t2", "t4"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.DURATION, SortDirection.DESC).map { it.trackId },
            )
        } finally {
            db.close()
        }
    }

    // 4. QueueManager dual-layer behavior
    @Test
    fun queueManagerDualLayerShuffleRepeatAndHistory() {
        val qm = QueueManager()
        val tracks = (1..5).map { sampleTrack("t$it", title = "Track $it") }
        val queuedA = sampleTrack("qA", title = "Queued A")
        val queuedB = sampleTrack("qB", title = "Queued B")
        val ctx = PlaybackContext(id = "pl1", title = "My Playlist", type = PlaybackContextType.PLAYLIST)

        // Start playing from track 1 (index 0)
        val first = qm.playFromContext(tracks, startIndex = 0, playbackContext = ctx)
        assertEquals("t1", first?.id)
        assertEquals(listOf("t2", "t3", "t4", "t5"), qm.state.value.contextUpcoming.map { it.id })

        // Add explicit userQueue items; they MUST play before contextUpcoming
        qm.addToQueue(queuedA)
        qm.addToQueue(queuedB)
        assertEquals(listOf("qA", "qB"), qm.state.value.userQueue.map { it.id })

        // Toggle shuffle ON: userQueue MUST stay intact and play before shuffled contextUpcoming
        assertTrue(qm.toggleShuffle())
        assertEquals(listOf("qA", "qB"), qm.state.value.userQueue.map { it.id })
        assertEquals(4, qm.state.value.contextUpcoming.size)
        assertEquals(setOf("t2", "t3", "t4", "t5"), qm.state.value.contextUpcoming.map { it.id }.toSet())

        // Consuming nextTrack drains userQueue first
        assertEquals("qA", qm.nextTrack()?.id)
        assertEquals("qB", qm.nextTrack()?.id)
        assertTrue(qm.state.value.userQueue.isEmpty())

        // Turn shuffle OFF and jump to clean sequential context at index 3 (t4)
        assertFalse(qm.toggleShuffle())
        qm.playFromContext(tracks, startIndex = 3, playbackContext = ctx)
        assertEquals("t4", qm.state.value.currentTrack?.id)

        // RepeatMode.OFF -> RepeatMode.ALL -> RepeatMode.ONE -> RepeatMode.OFF
        assertEquals(RepeatMode.ALL, qm.cycleRepeatMode())
        assertEquals("t5", qm.nextTrack()?.id)
        // At end of context, RepeatMode.ALL wraps back to t1
        assertEquals("t1", qm.nextTrack()?.id)

        // Cycle to RepeatMode.ONE
        assertEquals(RepeatMode.ONE, qm.cycleRepeatMode())
        assertEquals("t1", qm.nextTrack(autoAdvance = true)?.id)
        // Manual next advances even in RepeatMode.ONE
        assertEquals("t2", qm.nextTrack(autoAdvance = false)?.id)

        // Cycle back to RepeatMode.OFF -> reaching end returns null
        assertEquals(RepeatMode.OFF, qm.cycleRepeatMode())
        qm.playFromContext(tracks, startIndex = 4, playbackContext = ctx)
        assertNull(qm.nextTrack(autoAdvance = true))

        // History previous walks backward cleanly
        val prev = qm.previousTrack()
        assertEquals("t2", prev?.id)
        assertEquals("t1", qm.previousTrack()?.id)
    }

    // 5. LrcParser timestamp parsing & active line lookup
    @Test
    fun lrcParserMultiTimestampOffsetAndActiveLineLookup() {
        val sampleLrc = """
            [ti:Test Song]
            [ar:Test Artist]
            [al:Test Album]
            [00:05.50]First line
            [00:12.00][01:02.500]Chorus line
            [00:30.25]Second verse
        """.trimIndent()

        val lines = LrcParser.parse(sampleLrc)
        assertEquals(4, lines.size)
        assertEquals(5_500L, lines[0].timestampMs)
        assertEquals("First line", lines[0].text)
        assertEquals(12_000L, lines[1].timestampMs)
        assertEquals("Chorus line", lines[1].text)
        assertEquals(30_250L, lines[2].timestampMs)
        assertEquals("Second verse", lines[2].text)
        assertEquals(62_500L, lines[3].timestampMs)
        assertEquals("Chorus line", lines[3].text)

        // Active line lookup
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 0L))
        assertEquals(-1, LrcParser.findActiveLineIndex(lines, 5_499L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 5_500L))
        assertEquals(0, LrcParser.findActiveLineIndex(lines, 11_999L))
        assertEquals(1, LrcParser.findActiveLineIndex(lines, 12_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(lines, 45_000L))
        assertEquals(3, LrcParser.findActiveLineIndex(lines, 62_500L))
        assertEquals(3, LrcParser.findActiveLineIndex(lines, 999_999L))
        assertEquals(-1, LrcParser.findActiveLineIndex(emptyList(), 10_000L))

        // Offset tag support (+500ms shifts timestamps 500ms earlier)
        val offsetLrc = """
            [offset:500]
            [00:10.00]Shifted line
        """.trimIndent()
        val shifted = LrcParser.parse(offsetLrc)
        assertEquals(1, shifted.size)
        assertEquals(9_500L, shifted[0].timestampMs)
    }

    // 6. LocalBackupManager round-trip .rgplayer export -> import/merge on second device + raw .db import
    @Test
    fun localBackupRoundTripExportAndSmartMergeAcrossDevices() {
        val (dbA, repoA) = openRepo("device_a")
        val (dbB, repoB) = openRepo("device_b")
        val (dbC, repoC) = openRepo("device_c")
        val artDirA = tempFolder.newFolder("art_a")
        val artDirB = tempFolder.newFolder("art_b")
        val artDirC = tempFolder.newFolder("art_c")

        try {
            // Prepare cached artwork on Device A
            val coverFileA = File(artDirA, "aabbcc112233.jpg")
            coverFileA.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4))

            val track1A = sampleTrack(
                id = "devA-t1",
                hash = "hash-song-1",
                title = "Verified Night Drive",
                artist = "Synthwave Artist",
                album = "Midnight LP",
                durationMs = 215_000L,
                updatedAt = 50_000L,
                relativePath = "Synth/NightDrive.mp3",
                localUri = "E:/Music/Synth/NightDrive.mp3",
                metadataVerified = true,
                artworkPath = coverFileA.absolutePath,
            )
            val track2A = sampleTrack(
                id = "devA-t2",
                hash = "hash-song-2",
                title = "Rainy Tehran",
                artist = "Persian Band",
                album = "Autumn",
                durationMs = 195_000L,
                updatedAt = 40_000L,
                relativePath = "Persian/RainyTehran.mp3",
                localUri = "E:/Music/Persian/RainyTehran.mp3",
                metadataVerified = false,
            )
            repoA.saveTrack(track1A)
            repoA.saveTrack(track2A)

            val plA = repoA.createPlaylist("Late Night Mix", "Synced from Windows")
            repoA.addTrackToPlaylist(plA.id, track1A.id)
            repoA.addTrackToPlaylist(plA.id, track2A.id)

            repoA.saveLyrics(
                LyricsRecord(
                    trackId = track1A.id,
                    contentHash = track1A.contentHash,
                    syncedLrc = "[00:08.00]Driving through neon lights",
                    plainLyrics = "Driving through neon lights",
                    source = "lrclib",
                    updatedAt = 55_000L,
                ),
            )

            // Seed sensitive Google Drive OAuth tokens into sync_state to verify .rgplayer NEVER leaks them!
            repoA.setSyncValue("gdrive_access_token", "SECRET_ACCESS_TOKEN_DO_NOT_EXPORT")
            repoA.setSyncValue("gdrive_refresh_token", "SECRET_REFRESH_TOKEN_DO_NOT_EXPORT")
            repoA.setSyncValue("gdrive_client_secret", "SECRET_CLIENT_SECRET_DO_NOT_EXPORT")

            // Export .rgplayer backup from Device A
            val backupFile = File(tempFolder.root, "export.rgplayer")
            val exportResult = LocalBackupManager.exportPortableBackup(
                repo = repoA,
                artworkCacheDir = artDirA,
                outputFile = backupFile,
                deviceName = "Windows-Desktop",
            )
            assertTrue(exportResult.isSuccess)
            assertTrue(backupFile.exists())

            // Verify ZIP entries (snapshot.json + artwork ONLY — NO raw rgplayer.db, NO audio files, NO OAuth tokens!)
            ZipFile(backupFile).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toSet()
                assertTrue("snapshot.json" in names)
                assertFalse("Portable .rgplayer backup must NOT embed raw rgplayer.db with OAuth tokens", "rgplayer.db" in names)
                assertTrue("artwork/aabbcc112233.jpg" in names)
                assertFalse(names.any { it.endsWith(".mp3") })

                val snapshotText = zip.getInputStream(zip.getEntry("snapshot.json")).readBytes().toString(Charsets.UTF_8)
                assertFalse(snapshotText.contains("SECRET_ACCESS_TOKEN_DO_NOT_EXPORT"))
                assertFalse(snapshotText.contains("SECRET_REFRESH_TOKEN_DO_NOT_EXPORT"))
                assertFalse(snapshotText.contains("SECRET_CLIENT_SECRET_DO_NOT_EXPORT"))
            }

            // Prepare Device B (Android): already has Track 1 locally with unverified tags & Android URI, does NOT have Track 2 yet
            val track1BLocal = sampleTrack(
                id = "devB-local-t1",
                hash = "hash-song-1",
                title = "NightDrive_320kbps",
                artist = "Unknown Artist",
                album = "",
                durationMs = 215_000L,
                updatedAt = 10_000L,
                relativePath = "AndroidMusic/NightDrive.mp3",
                localUri = "content://device-b/music/NightDrive.mp3",
                metadataVerified = false,
            )
            repoB.saveTrack(track1BLocal)

            // Import .rgplayer backup into Device B
            val importResult = LocalBackupManager.importPortableBackup(
                repo = repoB,
                artworkCacheDir = artDirB,
                inputFile = backupFile,
            )
            assertTrue("Import failed: ${importResult.exceptionOrNull()}", importResult.isSuccess)
            val report = importResult.getOrThrow()
            assertEquals("Windows-Desktop", report.sourceDevice)
            assertEquals(2, report.tracksMerged)
            assertEquals(1, report.tracksRelinked)
            assertEquals(1, report.tracksCreatedAsPlaceholder)
            assertEquals(1, report.playlistsMerged)
            assertEquals(2, report.playlistEntriesMerged)
            assertEquals(1, report.lyricsMerged)
            assertEquals(1, report.artworkRestored)

            // Verify Track 1 on Device B kept its local URI, availability, and local file-authoritative tags
            // while inheriting verified flag & relinking playlists/lyrics cleanly
            val mergedTrack1B = repoB.findTrackByContentHash("hash-song-1")
            assertNotNull(mergedTrack1B)
            assertEquals("devB-local-t1", mergedTrack1B!!.id)
            assertEquals("content://device-b/music/NightDrive.mp3", mergedTrack1B.localUri)
            assertTrue(mergedTrack1B.isAvailableLocally)
            assertEquals("NightDrive_320kbps", mergedTrack1B.title)
            assertTrue(mergedTrack1B.metadataVerified)
            val restoredArtB = File(artDirB, "aabbcc112233.jpg")
            assertTrue(restoredArtB.exists())
            assertEquals(restoredArtB.absolutePath, mergedTrack1B.artworkPath)

            // Verify Track 2 on Device B was created as placeholder awaiting local scan
            val placeholderTrack2B = repoB.findTrackByContentHash("hash-song-2")
            assertNotNull(placeholderTrack2B)
            assertFalse(placeholderTrack2B!!.isAvailableLocally)
            assertEquals("Rainy Tehran", placeholderTrack2B.title)

            // Verify Playlist & ordered entries relinked properly to Device B track IDs
            val playlistsB = repoB.getAllPlaylists()
            assertEquals(1, playlistsB.size)
            assertEquals("Late Night Mix", playlistsB[0].name)
            val entriesB = repoB.getPlaylistTrackEntries(playlistsB[0].id, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
            assertEquals(listOf("devB-local-t1", placeholderTrack2B.id), entriesB.map { it.trackId })

            // Verify Lyrics migrated and linked to Device B's local track ID
            val lyricsB = repoB.getLyrics("devB-local-t1", "hash-song-1")
            assertNotNull(lyricsB)
            assertEquals("[00:08.00]Driving through neon lights", lyricsB!!.syncedLrc)

            // Also verify raw SQLite `.db` import into fresh Device C works seamlessly
            dbA.checkpoint()
            val rawDbImport = LocalBackupManager.importPortableBackup(
                repo = repoC,
                artworkCacheDir = artDirC,
                inputFile = File(dbA.dbPath),
            )
            assertTrue("Raw .db import failed: ${rawDbImport.exceptionOrNull()}", rawDbImport.isSuccess)
            assertEquals(2, repoC.getAllTracks().size)
            assertEquals(1, repoC.getAllPlaylists().size)
            assertEquals(1, repoC.getAllLyrics().size)
        } finally {
            dbA.close()
            dbB.close()
            dbC.close()
        }
    }

    // 7. Google Drive OAuth2 PKCE helper validation (offline, deterministic checks)
    @Test
    fun googleDrivePkceHelpersGenerateValidUrlAndChallenge() {
        val service = GoogleDriveSyncService()
        try {
            val verifier = service.generateCodeVerifier()
            assertTrue("PKCE verifier must be 43..128 chars", verifier.length in 43..128)
            assertFalse("PKCE verifier must be URL-safe without padding", verifier.contains('=') || verifier.contains('+') || verifier.contains('/'))

            val challenge = service.generateCodeChallenge(verifier)
            assertEquals("SHA-256 base64url without padding is always 43 chars", 43, challenge.length)
            assertEquals(challenge, service.generateCodeChallenge(verifier))

            val authUrl = service.buildAuthorizationUrl(
                clientId = "test-client-id.apps.googleusercontent.com",
                redirectUri = "http://127.0.0.1:42813/callback",
                codeChallenge = challenge,
                state = "state-123",
                useAppDataFolder = true,
            )
            assertTrue(authUrl.startsWith(GoogleDriveSyncService.OAUTH_AUTH_ENDPOINT))
            assertTrue(authUrl.contains("code_challenge=$challenge"))
            assertTrue(authUrl.contains("code_challenge_method=S256"))
            assertTrue(authUrl.contains("drive.appdata"))
            assertTrue(authUrl.contains("state=state-123"))
        } finally {
            service.close()
        }
    }

    // 8. LocalAudioAnalyzer synthetic 120 BPM detection + RMS energy / spectral brightness + 16-bit PCM decoding
    @Test
    fun localAudioAnalyzerDetectsSynthetic120BpmAndEnergyBrightness() {
        val sampleRate = 22050
        val durationSec = 12
        val totalSamples = sampleRate * durationSec
        val kick120 = FloatArray(totalSamples)

        // Synthesize a clean 120 BPM percussive kick/pulse (2 beats per second -> 0.5 s period)
        val beatPeriodSamples = sampleRate / 2 // 11025 samples = 120.0 BPM
        val pulseLen = (sampleRate * 0.08).toInt() // 80 ms decaying kick
        var beatStart = 0
        while (beatStart < totalSamples) {
            val end = minOf(totalSamples, beatStart + pulseLen)
            for (i in beatStart until end) {
                val t = (i - beatStart).toDouble() / sampleRate
                val env = kotlin.math.exp(-t / 0.025)
                val tone = kotlin.math.sin(2.0 * kotlin.math.PI * 95.0 * t)
                kick120[i] = (0.85 * env * tone).toFloat()
            }
            beatStart += beatPeriodSamples
        }

        val kickFeatures = LocalAudioAnalyzer.analyzePcm(kick120, sampleRate)
        assertNotNull("Expected BPM to be detected for synthetic 120 BPM kick", kickFeatures.bpm)
        assertTrue(
            "Expected BPM near 120 (±4), got ${kickFeatures.bpm}",
            kotlin.math.abs(kickFeatures.bpm!! - 120f) <= 4f,
        )
        assertTrue("Energy should be in 0..1", kickFeatures.energy in 0f..1f && kickFeatures.energy > 0.1f)
        assertTrue("Brightness should be in 0..1", kickFeatures.brightness in 0f..1f)

        // Compare quiet dark bass signal vs louder bright high-frequency signal
        val compSamples = sampleRate * 4
        val quietDark = FloatArray(compSamples) { i ->
            (0.10 * kotlin.math.sin(2.0 * kotlin.math.PI * 110.0 * i / sampleRate)).toFloat()
        }
        val loudBright = FloatArray(compSamples) { i ->
            (0.60 * kotlin.math.sin(2.0 * kotlin.math.PI * 3000.0 * i / sampleRate)).toFloat()
        }

        val darkFeatures = LocalAudioAnalyzer.analyzePcm(quietDark, sampleRate)
        val brightFeatures = LocalAudioAnalyzer.analyzePcm(loudBright, sampleRate)

        assertTrue(
            "Louder signal must yield higher energy (${brightFeatures.energy} vs ${darkFeatures.energy})",
            brightFeatures.energy > darkFeatures.energy + 0.3f,
        )
        assertTrue(
            "Brighter high-frequency signal must yield higher brightness (${brightFeatures.brightness} vs ${darkFeatures.brightness})",
            brightFeatures.brightness > darkFeatures.brightness + 0.4f,
        )

        // Verify signed 16-bit LE stereo -> mono float decoding and maxSamples cap
        // Frame 0: L = +16384 (+0.5), R = +16384 (+0.5) -> mono = +0.5
        // Frame 1: L = -16384 (-0.5), R = +16384 (+0.5) -> mono = 0.0
        // Frame 2: L = -32768 (-1.0), R = -32768 (-1.0) -> mono = -1.0
        val pcmBytes = byteArrayOf(
            0x00, 0x40, 0x00, 0x40,
            0x00, 0xC0.toByte(), 0x00, 0x40,
            0x00, 0x80.toByte(), 0x00, 0x80.toByte(),
        )
        val decoded = LocalAudioAnalyzer.decode16BitLeToMonoFloat(pcmBytes, channels = 2, maxSamples = 2)
        assertEquals(2, decoded.size)
        assertEquals(0.5f, decoded[0], 0.001f)
        assertEquals(0.0f, decoded[1], 0.001f)
    }

    // 9. LocalRecommendationEngine multi-signal ranking, artist cooldown, and skip penalty
    @Test
    fun localRecommendationEngineRanksByBpmHarmonicKeyGenreAndPlaylistCoOccurrence() {
        val nowMs = 10_000_000L

        val seed = sampleTrack(
            id = "seed",
            title = "Midnight Drive",
            artist = "Neon Pulse",
            album = "Afterglow",
        ).copy(
            bpm = 122f,
            musicalKey = "Am", // Camelot 8A
            energy = 0.78f,
            brightness = 0.68f,
            genre = "Synthwave",
            year = 2018,
            playCount = 10,
        )

        val recentSameArtist = sampleTrack(
            id = "prev-neon",
            title = "Earlier Neon Track",
            artist = "Neon Pulse",
        ).copy(
            bpm = 121f,
            musicalKey = "8A",
            genre = "Synthwave",
            year = 2018,
        )

        val bestMatch = sampleTrack(
            id = "best-match",
            title = "Starlight Freeway",
            artist = "Midnight Runner",
            album = "Horizon",
        ).copy(
            bpm = 124f,
            musicalKey = "C", // Camelot 8B (relative major of 8A -> 0.85 harmonic compatibility)
            energy = 0.76f,
            brightness = 0.65f,
            genre = "Synthwave",
            year = 2019,
            playCount = 8,
            skipCount = 0,
        )

        val goodFamilyMatch = sampleTrack(
            id = "good-family",
            title = "Digital Rain",
            artist = "Cyber Drift",
            album = "Neon City",
        ).copy(
            bpm = 120f,
            musicalKey = "9A", // Em (±1 Camelot step from 8A)
            energy = 0.72f,
            brightness = 0.60f,
            genre = "Electronic", // Same family as Synthwave
            year = 2020,
            playCount = 3,
            skipCount = 0,
        )

        val sameArtistSpam = sampleTrack(
            id = "same-artist-spam",
            title = "Back-to-Back Neon",
            artist = "Neon Pulse", // Same artist already in recentHistory -> strong cooldown!
            album = "Afterglow",
        ).copy(
            bpm = 122f,
            musicalKey = "8A",
            energy = 0.78f,
            brightness = 0.68f,
            genre = "Synthwave",
            year = 2018,
            playCount = 5,
            skipCount = 0,
        )

        val frequentlySkipped = sampleTrack(
            id = "frequently-skipped",
            title = "Skip Me Please",
            artist = "Skipped Artist",
            album = "Meh",
        ).copy(
            bpm = 122f,
            musicalKey = "8A",
            energy = 0.78f,
            brightness = 0.68f,
            genre = "Synthwave",
            year = 2018,
            playCount = 0,
            skipCount = 9,
        )

        val mismatched = sampleTrack(
            id = "mismatched",
            title = "Adagio in Eb Minor",
            artist = "Chamber Quartet",
            album = "Strings 1974",
        ).copy(
            bpm = 74f,
            musicalKey = "Ebm", // Camelot 2A (clashing with 8A)
            energy = 0.14f,
            brightness = 0.12f,
            genre = "Classical",
            year = 1974,
            playCount = 1,
            skipCount = 0,
        )

        val playlistMemberships = mapOf(
            seed.id to setOf("pl-night"),
            bestMatch.id to setOf("pl-night"),
            goodFamilyMatch.id to setOf("pl-night"),
            sameArtistSpam.id to setOf("pl-night"),
            frequentlySkipped.id to setOf("pl-night"),
            mismatched.id to setOf("pl-classical"),
        )

        val candidates = listOf(
            seed,
            mismatched,
            frequentlySkipped,
            sameArtistSpam,
            goodFamilyMatch,
            bestMatch,
        )

        val ranked = LocalRecommendationEngine.recommendNext(
            seedTrack = seed,
            candidates = candidates,
            recentHistory = listOf(recentSameArtist),
            playlistMemberships = playlistMemberships,
            limit = 10,
            nowMs = nowMs,
        )

        // Seed itself must never be recommended
        assertFalse(ranked.any { it.track.id == seed.id })
        assertEquals(5, ranked.size)

        // Best match must rank #1 with clear human-readable reason badges
        assertEquals("best-match", ranked[0].track.id)
        assertTrue("Top recommendation should have 1..3 reasons", ranked[0].reasons.size in 1..3)
        assertTrue("Best match score should be high: ${ranked[0].score}", ranked[0].score > 0.80f)

        // Good family + harmonic + playlist match must outrank mismatched track
        val scoreById = ranked.associate { it.track.id to it.score }
        assertTrue(
            "Best match must strongly outrank mismatched track",
            scoreById.getValue("best-match") > scoreById.getValue("mismatched") + 0.45f,
        )
        assertTrue(
            "Good family match must outrank mismatched track",
            scoreById.getValue("good-family") > scoreById.getValue("mismatched") + 0.35f,
        )

        // Artist cooldown must heavily penalize back-to-back artist spam
        assertTrue(
            "Artist cooldown must rank best-match well above same-artist-spam (${scoreById["best-match"]} vs ${scoreById["same-artist-spam"]})",
            scoreById.getValue("best-match") > scoreById.getValue("same-artist-spam") + 0.40f,
        )

        // Frequently skipped track must be penalized significantly below best match
        assertTrue(
            "Frequently skipped track must be penalized (${scoreById["best-match"]} vs ${scoreById["frequently-skipped"]})",
            scoreById.getValue("best-match") > scoreById.getValue("frequently-skipped") + 0.30f,
        )

        // Deterministic Autoplay selection picks best-match (not same-artist-spam) and respects exclusions
        val autoplayPick = LocalRecommendationEngine.pickNextAutoplayTrack(
            seedTrack = seed,
            candidates = candidates,
            recentHistory = listOf(recentSameArtist),
            playlistMemberships = playlistMemberships,
            nowMs = nowMs,
        )
        assertEquals("best-match", autoplayPick?.track?.id)

        val secondPick = LocalRecommendationEngine.pickNextAutoplayTrack(
            seedTrack = seed,
            candidates = candidates,
            recentHistory = listOf(recentSameArtist),
            playlistMemberships = playlistMemberships,
            excludedTrackIds = setOf("best-match"),
            nowMs = nowMs,
        )
        assertEquals("good-family", secondPick?.track?.id)
    }

    @Test
    fun metadataSanitizerStripsWebsiteUrlsAndPreservesSongAndArtist() {
        val downloadedPersian = sampleTrack(
            id = "dl-1",
            title = "محسن یگانه - بهت قول میدم (Nex1Music.ir) [320]",
            artist = "www.Nex1Music.ir",
            album = "Music-Fa.com | @TelegramMusic",
        )
        val cleanedPersian = MetadataSanitizer.sanitizeTrack(downloadedPersian)
        assertTrue("Expected website artifacts to be detected", cleanedPersian.hasChanges)
        assertEquals("محسن یگانه", cleanedPersian.artist)
        assertEquals("بهت قول میدم", cleanedPersian.title)
        assertEquals("", cleanedPersian.album)

        val downloadedEnglish = sampleTrack(
            id = "dl-2",
            title = "Nightcall [RadioJavan.com] (128kbps)",
            artist = "Kavinsky - https://ganja2music.co/dl",
            album = "OutRun (MusicDel.ir)",
        )
        val cleanedEnglish = MetadataSanitizer.sanitizeTrack(downloadedEnglish)
        assertTrue(cleanedEnglish.hasChanges)
        assertEquals("Nightcall", cleanedEnglish.title)
        assertEquals("Kavinsky", cleanedEnglish.artist)
        assertEquals("OutRun", cleanedEnglish.album)

        // Ensure legitimate names with dots (Mr.Kitty, Dr. Dre, R.E.M.) are NEVER corrupted
        val legitimateTrack = sampleTrack(
            id = "clean-1",
            title = "After Dark (Pt. 2)",
            artist = "Mr.Kitty",
            album = "Dr. Dre Presents R.E.M.",
        )
        val cleanedLegit = MetadataSanitizer.sanitizeTrack(legitimateTrack)
        assertFalse("Legitimate artist/title with dots must not be altered", cleanedLegit.hasChanges)
        assertEquals("Mr.Kitty", cleanedLegit.artist)
        assertEquals("After Dark (Pt. 2)", cleanedLegit.title)
        assertEquals("Dr. Dre Presents R.E.M.", cleanedLegit.album)
    }

    @Test
    fun customPlaylistCoverPhotoPersistsInDbAndSyncsAcrossDevices() {
        val tmpDir = Files.createTempDirectory("rgplayer-playlist-cover-test").toFile()
        val artDirA = File(tmpDir, "artA").apply { mkdirs() }
        val artDirB = File(tmpDir, "artB").apply { mkdirs() }
        val dbA = DesktopSqlDatabase(File(tmpDir, "deviceA.db").absolutePath)
        val dbB = DesktopSqlDatabase(File(tmpDir, "deviceB.db").absolutePath)

        try {
            val repoA = RgPlayerRepository(dbA)
            val repoB = RgPlayerRepository(dbB)

            // Fake JPEG bytes representing a custom playlist cover chosen by user
            val customCoverBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4, 5, 6, 7, 8)
            val savedCoverA = ArtworkCache.saveArtworkBytes(artDirA, customCoverBytes, "image/jpeg")
            val coverBase64 = java.util.Base64.getEncoder().encodeToString(customCoverBytes)

            val playlistA = repoA.createPlaylist(
                name = "Tehran Roadtrip",
                description = "Custom cover playlist",
                coverPath = savedCoverA,
                coverBase64 = coverBase64,
            )

            // Verify persisted in local DB A
            val loadedA = repoA.getPlaylistById(playlistA.id)
            assertNotNull(loadedA)
            assertEquals("Tehran Roadtrip", loadedA!!.name)
            assertEquals(coverBase64, loadedA.coverBase64)

            // Build JSON snapshot (same payload uploaded to Google Drive) and merge onto fresh Device B
            val snapshot = LocalBackupManager.buildSnapshot(repoA, "Android-Phone")
            assertEquals(1, snapshot.playlists.size)
            assertEquals(coverBase64, snapshot.playlists[0].coverBase64)

            val report = LocalBackupManager.mergeSnapshot(repoB, artDirB, snapshot)
            assertEquals(1, report.playlistsMerged)

            val syncedB = repoB.getPlaylistById(playlistA.id)
            assertNotNull(syncedB)
            assertEquals("Tehran Roadtrip", syncedB!!.name)
            assertEquals(coverBase64, syncedB.coverBase64)
            assertNotNull("Restored cover path on Device B should not be null", syncedB.coverPath)
            val restoredFileB = File(syncedB.coverPath!!)
            assertTrue("Restored cover file must exist on Device B", restoredFileB.exists())
            assertTrue(customCoverBytes.contentEquals(restoredFileB.readBytes()))
        } finally {
            dbA.close()
            dbB.close()
            tmpDir.deleteRecursively()
        }
    }

    @Test
    fun folderCreatedPlaylistSurvivesFlatteningFilesIntoSingleFolder() {
        val (db, repo) = openRepo("folder-flatten-relink.db")
        try {
            // Initially organized into separate folders: Chill/ and Workout/
            val chill1 = sampleTrack(
                id = "t-chill-1",
                hash = "hash-chill-1",
                relativePath = "Chill/Midnight_Drive.mp3",
                localUri = "/music/Chill/Midnight_Drive.mp3",
                title = "Midnight Drive",
                artist = "Synthwave",
                durationMs = 210_000L,
            ).copy(fileName = "Midnight_Drive.mp3", fileSize = 5_100_000L)

            val chill2 = sampleTrack(
                id = "t-chill-2",
                hash = "hash-chill-2",
                relativePath = "Chill/Rainy_Street.mp3",
                localUri = "/music/Chill/Rainy_Street.mp3",
                title = "Rainy Street",
                artist = "Lofi",
                durationMs = 195_000L,
            ).copy(fileName = "Rainy_Street.mp3", fileSize = 4_800_000L)

            val workout1 = sampleTrack(
                id = "t-work-1",
                hash = "hash-work-1",
                relativePath = "Workout/Sprint.mp3",
                localUri = "/music/Workout/Sprint.mp3",
                title = "Sprint",
                artist = "Energy",
                durationMs = 180_000L,
            ).copy(fileName = "Sprint.mp3", fileSize = 4_200_000L)

            repo.saveTrack(chill1)
            repo.saveTrack(chill2)
            repo.saveTrack(workout1)

            // User creates playlists directly from folders
            val chillPlaylist = repo.createPlaylistFromTracks(
                name = "Chill",
                description = "Created from folder Chill",
                trackIds = listOf(chill1.id, chill2.id),
            )
            val workoutPlaylist = repo.createPlaylistFromTracks(
                name = "Workout",
                description = "Created from folder Workout",
                trackIds = listOf(workout1.id),
            )
            assertEquals(2, chillPlaylist.trackCount)
            assertEquals(1, workoutPlaylist.trackCount)

            // Later, user moves ALL songs into ONE flat folder `AllSongs/`!
            // - chill1 keeps exact same bytes (same contentHash)
            // - chill2 ALSO had its tags modified (NEW contentHash!), ONLY fileName matches!
            // - workout1 moved to AllSongs/ with same contentHash
            val movedChill1 = chill1.copy(
                id = "new-scan-1",
                relativePath = "AllSongs/Midnight_Drive.mp3",
                localUri = "/music/AllSongs/Midnight_Drive.mp3",
            )
            val movedAndEditedChill2 = chill2.copy(
                id = "new-scan-2",
                contentHash = "hash-chill-2-retagged-different",
                relativePath = "AllSongs/Rainy_Street.mp3",
                localUri = "/music/AllSongs/Rainy_Street.mp3",
                fileSize = 4_850_000L,
                fileModifiedAt = chill2.fileModifiedAt + 5000L,
            )
            val movedWorkout1 = workout1.copy(
                id = "new-scan-3",
                relativePath = "AllSongs/Sprint.mp3",
                localUri = "/music/AllSongs/Sprint.mp3",
            )

            val seenIds = mutableSetOf<String>()
            repo.db.transaction {
                for (scanned in listOf(movedChill1, movedAndEditedChill2, movedWorkout1)) {
                    val (saved, wasExisting) = repo.upsertOrRelinkScannedTrack(scanned)
                    assertTrue("Moved track ${scanned.fileName} must relink to existing Track ID", wasExisting)
                    seenIds.add(saved.id)
                }
            }
            repo.markTracksUnavailableExcept(seenIds)

            // Zero track duplication: still exactly 3 canonical tracks!
            val allAfter = repo.getAllTracks()
            assertEquals(3, allAfter.size)
            assertTrue(allAfter.all { it.isAvailableLocally })
            assertTrue(allAfter.all { it.relativePath.startsWith("AllSongs/") })

            // Both folder-created playlists STILL contain all their exact songs!
            val chillEntriesAfter = repo.getPlaylistTrackEntries(chillPlaylist.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
            assertEquals(listOf("t-chill-1", "t-chill-2"), chillEntriesAfter.map { it.trackId })
            assertEquals(listOf("AllSongs/Midnight_Drive.mp3", "AllSongs/Rainy_Street.mp3"), chillEntriesAfter.map { it.track.relativePath })

            val workoutEntriesAfter = repo.getPlaylistTrackEntries(workoutPlaylist.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
            assertEquals(listOf("t-work-1"), workoutEntriesAfter.map { it.trackId })
            assertEquals("AllSongs/Sprint.mp3", workoutEntriesAfter[0].track.relativePath)
        } finally {
            db.close()
        }
    }

    // 13. Audit Blocker (`identity`): Two distinct songs named Intro.mp3 in different folders NEVER overwrite each other
    @Test
    fun sameFilenameInDifferentFoldersDoesNotOverwriteTrackOrPlaylist() {
        val (db, repo) = openRepo("audit-same-filename")
        try {
            val introA = sampleTrack(
                id = "track-a",
                hash = "hash-intro-a",
                title = "Album A Intro",
                artist = "Artist A",
                durationMs = 42_000L,
                relativePath = "AlbumA/Intro.mp3",
                localUri = "/music/AlbumA/Intro.mp3",
            ).copy(fileName = "Intro.mp3", fileSize = 2_000_000L)
            repo.saveTrack(introA)

            val favorites = repo.createPlaylist("Favorites")
            repo.addTrackToPlaylist(favorites.id, introA.id)

            val introB = sampleTrack(
                id = "track-b",
                hash = "hash-intro-b",
                title = "Album B Intro",
                artist = "Artist B",
                durationMs = 210_000L,
                relativePath = "AlbumB/Intro.mp3",
                localUri = "/music/AlbumB/Intro.mp3",
            ).copy(fileName = "Intro.mp3", fileSize = 7_000_000L)

            val (savedB, wasExisting) = repo.upsertOrRelinkScannedTrack(introB)
            assertFalse("Distinct Intro.mp3 must NOT overwrite existing Album A Intro", wasExisting)
            assertEquals("track-b", savedB.id)
            assertEquals(2, repo.getAllTracks().size)

            val favEntries = repo.getPlaylistTrackEntries(favorites.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
            assertEquals(listOf("track-a"), favEntries.map { it.trackId })
            assertEquals("Album A Intro", favEntries[0].track.title)
        } finally {
            db.close()
        }
    }

    // 14. Audit High (`merge`): Playlist track deletions and reorders propagate cleanly without resurrecting removed songs
    @Test
    fun syncMergePropagatesPlaylistDeletionsAndReordersAcrossDevices() {
        val (db1, repo1) = openRepo("audit-merge-dev1")
        val (db2, repo2) = openRepo("audit-merge-dev2")
        val artDir1 = tempFolder.newFolder("audit_merge_art1")
        val artDir2 = tempFolder.newFolder("audit_merge_art2")

        try {
            val a = sampleTrack("a", hash = "hash-a", title = "Song A")
            val b = sampleTrack("b", hash = "hash-b", title = "Song B")
            val c = sampleTrack("c", hash = "hash-c", title = "Song C")
            listOf(a, b, c).forEach {
                repo1.saveTrack(it)
                repo2.saveTrack(it)
            }

            // Initial synced playlist [A, B, C] on both devices
            val pl1 = repo1.createPlaylist("Roadtrip")
            repo1.addTrackToPlaylist(pl1.id, a.id)
            repo1.addTrackToPlaylist(pl1.id, b.id)
            repo1.addTrackToPlaylist(pl1.id, c.id)

            LocalBackupManager.mergeSnapshot(repo2, artDir2, LocalBackupManager.buildSnapshot(repo1, "Dev1"))
            assertEquals(
                listOf("a", "b", "c"),
                repo2.getPlaylistTrackEntries(pl1.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId },
            )

            // Wait briefly so updatedAt strictly increases, then Device 1 deletes B and moves C before A -> [C, A]
            Thread.sleep(15)
            repo1.removeTrackFromPlaylist(pl1.id, b.id)
            repo1.reorderPlaylistTrack(pl1.id, 1, 0, SortDirection.ASC)
            assertEquals(
                listOf("c", "a"),
                repo1.getPlaylistTrackEntries(pl1.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId },
            )

            // Sync Device 1 -> Device 2: Device 2 MUST receive [C, A]
            LocalBackupManager.mergeSnapshot(repo2, artDir2, LocalBackupManager.buildSnapshot(repo1, "Dev1"))
            assertEquals(
                listOf("c", "a"),
                repo2.getPlaylistTrackEntries(pl1.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId },
            )

            // Round-trip Device 2 -> Device 1: deleted B MUST NOT resurrect!
            LocalBackupManager.mergeSnapshot(repo1, artDir1, LocalBackupManager.buildSnapshot(repo2, "Dev2"))
            assertEquals(
                listOf("c", "a"),
                repo1.getPlaylistTrackEntries(pl1.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId },
            )
        } finally {
            db1.close()
            db2.close()
        }
    }

    // 15. Audit High (`shuffle`): Toggling shuffle ON then OFF while playing a queued track resumes at next context song
    @Test
    fun shuffleToggleDuringQueuedTrackResumesOriginalPlaylistPosition() {
        val qm = QueueManager()
        val a = sampleTrack("a", title = "A")
        val b = sampleTrack("b", title = "B")
        val c = sampleTrack("c", title = "C")
        val x = sampleTrack("x", title = "Requested X")
        val ctx = PlaybackContext("pl-1", "Playlist", PlaybackContextType.PLAYLIST)

        assertEquals("b", qm.playFromContext(listOf(a, b, c), startIndex = 1, playbackContext = ctx)?.id)
        qm.addToQueue(x)
        assertEquals("x", qm.nextTrack()?.id)

        assertTrue(qm.toggleShuffle())
        assertFalse(qm.toggleShuffle())

        // After finishing X, playlist MUST resume at C (NOT replay B!)
        assertEquals("c", qm.nextTrack()?.id)
    }

    // 16. Audit High (`order`): Reordering in CUSTOM + DESC moves the visible neighboring rows
    @Test
    fun reorderPlaylistInDescendingCustomOrderMovesVisibleNeighbor() {
        val (db, repo) = openRepo("audit-desc-order")
        try {
            val tracks = listOf("a", "b", "c", "d").map { sampleTrack(it, title = it.uppercase()) }
            tracks.forEach(repo::saveTrack)
            val pl = repo.createPlaylist("Reversed Custom")
            tracks.forEach { repo.addTrackToPlaylist(pl.id, it.id) }

            // Visible order in CUSTOM + DESC is [d, c, b, a]
            assertEquals(
                listOf("d", "c", "b", "a"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.CUSTOM, SortDirection.DESC).map { it.trackId },
            )

            // Move Down on top visible item (index 0 -> index 1) in DESC order -> expected [c, d, b, a]
            repo.reorderPlaylistTrack(pl.id, fromIndex = 0, toIndex = 1, direction = SortDirection.DESC)
            assertEquals(
                listOf("c", "d", "b", "a"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.CUSTOM, SortDirection.DESC).map { it.trackId },
            )
            // Canonical ASC order should correspondingly be [a, b, d, c]
            assertEquals(
                listOf("a", "b", "d", "c"),
                repo.getPlaylistTrackEntries(pl.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId },
            )
        } finally {
            db.close()
        }
    }

    // 17. Audit Medium (`search`): Cross-field multi-word search + Persian/Arabic character normalization
    @Test
    fun trackSearchEngineSupportsCrossFieldMultiWordAndPersianArabicVariants() {
        val orbit = sampleTrack("t1", title = "Orbit", artist = "Mira", album = "Cosmos")
        val kavir = sampleTrack("t2", title = "کویر", artist = "محسن یگانه", album = "نگاه")
        val other = sampleTrack("t3", title = "Sunrise", artist = "Nova", album = "Morning")
        val all = listOf(orbit, kavir, other)

        // Cross-field multi-word query: artist + title
        val crossField = TrackSearchEngine.searchTracks(all, "Mira Orbit")
        assertEquals(listOf("t1"), crossField.map { it.id })

        // Persian/Arabic variant query (Arabic ي & ك matching Persian ی & ک)
        val persianMatch = TrackSearchEngine.searchTracks(all, "محسن يگانه كوير")
        assertEquals(listOf("t2"), persianMatch.map { it.id })
    }

    // 18. Audit (`covers` & `scan`): Batched cover query and disconnected root track protection
    @Test
    fun batchedPlaylistCoversAndDisconnectedRootProtection() {
        val (db, repo) = openRepo("audit-covers-scan")
        try {
            val t1 = sampleTrack("t1", localUri = "E:/Music/A/one.mp3", artworkPath = "/art/1.jpg")
            val t2 = sampleTrack("t2", localUri = "E:/Music/A/two.mp3", artworkPath = "/art/2.jpg")
            val tUsb = sampleTrack("t-usb", localUri = "F:/USB_Music/three.mp3", artworkPath = "/art/3.jpg")
            listOf(t1, t2, tUsb).forEach(repo::saveTrack)

            val pl = repo.createPlaylist("Covers Test")
            repo.addTrackToPlaylist(pl.id, t1.id)
            repo.addTrackToPlaylist(pl.id, t2.id)
            repo.addTrackToPlaylist(pl.id, tUsb.id)

            val coversBatch = repo.getPlaylistCoverPathsBatch(maxPerPlaylist = 4)
            assertEquals(listOf("/art/1.jpg", "/art/2.jpg", "/art/3.jpg"), coversBatch[pl.id])

            // Simulate F:/USB_Music being unplugged during scan (only E:/Music/A/one.mp3 was seen)
            val protected = RgPlayerStore.findProtectedTrackIdsForFailedRoots(
                existingTracks = listOf(t1, t2, tUsb),
                failedRoots = setOf("F:/USB_Music"),
            )
            assertEquals(setOf("t-usb"), protected)

            repo.markTracksUnavailableExcept(availableTrackIds = setOf("t1"), protectedTrackIds = protected)
            assertTrue("Seen track remains available", repo.getTrackById("t1")!!.isAvailableLocally)
            assertFalse("Deleted track in accessible root becomes unavailable", repo.getTrackById("t2")!!.isAvailableLocally)
            assertTrue("Track on temporarily disconnected root stays protected", repo.getTrackById("t-usb")!!.isAvailableLocally)
        } finally {
            db.close()
        }
    }

    // 19. UpdateCheckerService semantic version comparison & platform-specific direct download resolution
    @Test
    fun updateCheckerComparesVersionsNumericallyAndSelectsPlatformAsset() {
        assertTrue(UpdateCheckerService.isNewerVersion("1.0.0", "1.0.1"))
        assertTrue(UpdateCheckerService.isNewerVersion("1.0.0", "v1.1.0"))
        assertTrue(UpdateCheckerService.isNewerVersion("1.2.0", "1.10.0"))
        assertTrue(UpdateCheckerService.isNewerVersion("1.9.9", "2.0.0"))
        assertFalse(UpdateCheckerService.isNewerVersion("1.0.0", "v1.0.0"))
        assertFalse(UpdateCheckerService.isNewerVersion("1.2.0", "1.1.9"))

        val assets = listOf(
            GitHubReleaseAsset("RG-Player-android-arm64-v8a.apk", "https://example.com/arm64.apk"),
            GitHubReleaseAsset("RG-Player-android-armeabi-v7a.apk", "https://example.com/armv7.apk"),
            GitHubReleaseAsset("RG-Player-android-universal.apk", "https://example.com/universal.apk"),
            GitHubReleaseAsset("RG-Player-windows-setup.exe", "https://example.com/setup.exe"),
            GitHubReleaseAsset("RG-Player-macos-arm64.dmg", "https://example.com/macos-arm64.dmg"),
            GitHubReleaseAsset("RG-Player-macos-x64.dmg", "https://example.com/macos-x64.dmg"),
        )
        val fallback = "https://github.com/A-Reghabi/RG-Player/releases/latest"

        assertEquals("https://example.com/arm64.apk", UpdateCheckerService.selectDownloadUrl(assets, UpdatePlatform.ANDROID_ARM64, fallback))
        assertEquals("https://example.com/armv7.apk", UpdateCheckerService.selectDownloadUrl(assets, UpdatePlatform.ANDROID_ARMV7, fallback))
        assertEquals("https://example.com/universal.apk", UpdateCheckerService.selectDownloadUrl(assets, UpdatePlatform.ANDROID_UNIVERSAL, fallback))
        assertEquals("https://example.com/setup.exe", UpdateCheckerService.selectDownloadUrl(assets, UpdatePlatform.WINDOWS, fallback))
        assertEquals("https://example.com/macos-arm64.dmg", UpdateCheckerService.selectDownloadUrl(assets, UpdatePlatform.MACOS_ARM64, fallback))
        assertEquals("https://example.com/macos-x64.dmg", UpdateCheckerService.selectDownloadUrl(assets, UpdatePlatform.MACOS_X64, fallback))
        assertEquals("https://example.com/macos-arm64.dmg", UpdateCheckerService.selectDownloadUrl(assets, UpdatePlatform.MACOS, fallback))
        assertEquals(fallback, UpdateCheckerService.selectDownloadUrl(assets, UpdatePlatform.LINUX, fallback))
    }

    // 20. Built-in developer Google OAuth defaults work out-of-the-box and allow custom override
    @Test
    fun googleDriveSyncServiceUsesBuiltInDefaultsAndSupportsCustomOverride() {
        val (db, repo) = openRepo("oauth-defaults")
        val service = GoogleDriveSyncService(
            defaultClientId = "builtin-client-id.apps.googleusercontent.com",
            defaultClientSecret = "builtin-desktop-secret",
        )
        try {
            assertTrue(service.hasBuiltInClientId)
            assertEquals("builtin-client-id.apps.googleusercontent.com", service.getEffectiveClientId(repo))
            assertEquals("builtin-desktop-secret", service.getEffectiveClientSecret(repo))
            assertTrue(service.getSyncStatus(repo).message.contains("Sign in with Google", ignoreCase = true))

            // User override takes precedence over built-in defaults
            service.saveClientConfig(repo, "custom-client.apps.googleusercontent.com", "custom-secret")
            assertEquals("custom-client.apps.googleusercontent.com", service.getEffectiveClientId(repo))
            assertEquals("custom-secret", service.getEffectiveClientSecret(repo))

            // Clearing override restores built-in defaults seamlessly
            service.saveClientConfig(repo, "", "")
            assertEquals("builtin-client-id.apps.googleusercontent.com", service.getEffectiveClientId(repo))
            assertEquals("builtin-desktop-secret", service.getEffectiveClientSecret(repo))
        } finally {
            service.close()
            db.close()
        }
    }

    // 21. M4B audiobook format support across scanner, sanitizer, and tag fallback
    @Test
    fun m4bAudiobookFormatSupportedAcrossScannerAndSanitizer() {
        assertTrue(AudioTagEditor.isSupportedAudioFile("The Little Prince.m4b"))
        assertTrue(AudioTagEditor.isSupportedAudioFile("Dune_Unabridged.M4B"))
        assertTrue(AudioTagEditor.isSupportedAudioFile("Podcast.aac"))
        assertTrue(AudioTagEditor.isSupportedAudioFile("Concert.mka"))
        assertTrue(AudioTagEditor.isSupportedAudioFile("Clip.webm"))

        val m4bTrack = Track(
            id = "m4b-1",
            contentHash = "hash-m4b-1",
            relativePath = "Audiobooks/The Little Prince.m4b",
            localUri = "/books/The Little Prince.m4b",
            fileName = "The Little Prince.m4b",
            fileSize = 1024L,
            fileModifiedAt = 1_700_000_000_000L,
            title = "The Little Prince (M4B 128kbps)",
            artist = "Antoine de Saint-Exupery",
            album = "Audiobooks",
        )
        val sanitized = MetadataSanitizer.sanitizeTrack(m4bTrack)
        assertEquals("The Little Prince", sanitized.title)
        assertTrue(sanitized.hasChanges)

        val tempM4b = File(tempFolder.root, "sample_book.m4b").apply { writeBytes(byteArrayOf(0, 0, 0, 8, 102, 116, 121, 112)) }
        val fallbackTags = AudioTagEditor.readTags(tempM4b)
        assertEquals("sample_book", fallbackTags.title)
    }

    // 22. Per-playlist/folder resume points and UserProfile round-trip across SyncSnapshot LWW merge
    @Test
    fun syncSnapshotMergesUserProfileAndContextResumePointsWithLww() {
        val (dbA, repoA) = openRepo("profile-sync-a")
        val (dbB, repoB) = openRepo("profile-sync-b")
        val artDirA = File(tempFolder.root, "art-a").apply { mkdirs() }
        val artDirB = File(tempFolder.root, "art-b").apply { mkdirs() }
        try {
            val trackA = Track(
                id = "tA",
                contentHash = "hash-book-1",
                relativePath = "Books/Chapter1.m4b",
                localUri = "/books/Chapter1.m4b",
                fileName = "Chapter1.m4b",
                fileSize = 2048L,
                fileModifiedAt = 1_700_000_000_000L,
                title = "Chapter 1",
                artist = "Narrator",
                album = "Books",
                durationMs = 600_000L,
            )
            val trackB = Track(
                id = "tB",
                contentHash = "hash-book-1",
                relativePath = "Audiobooks/Chapter1.m4b",
                localUri = "/audiobooks/Chapter1.m4b",
                fileName = "Chapter1.m4b",
                fileSize = 2048L,
                fileModifiedAt = 1_700_000_000_000L,
                title = "Chapter 1",
                artist = "Narrator",
                album = "Audiobooks",
                durationMs = 600_000L,
            )
            repoA.saveTrack(trackA)
            repoB.saveTrack(trackB)

            val avatarBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)
            val avatarB64 = java.util.Base64.getEncoder().encodeToString(avatarBytes)
            repoA.saveUserProfile(
                UserProfile(
                    displayName = "Alireza",
                    bio = "Audiobooks & Lo-Fi",
                    avatarBase64 = avatarB64,
                    updatedAt = 2_000L,
                ),
            )
            repoB.saveUserProfile(
                UserProfile(
                    displayName = "Old Name",
                    bio = "",
                    updatedAt = 1_000L,
                ),
            )

            val resumeKey = RgPlayerStore.buildContextResumeKey(PlaybackContextType.FOLDER, "Books")
            repoA.saveContextResumePoint(
                ContextResumePoint(
                    contextKey = resumeKey,
                    contextType = PlaybackContextType.FOLDER,
                    contextId = "Books",
                    trackId = trackA.id,
                    trackContentHash = trackA.contentHash,
                    trackRelativePath = trackA.relativePath,
                    trackFileName = trackA.fileName,
                    trackTitle = trackA.title,
                    positionMs = 142_000L,
                    updatedAt = 3_000L,
                ),
            )

            val snapshot = LocalBackupManager.buildSnapshot(repoA, "Android Phone")
            assertNotNull(snapshot.userProfile)
            assertEquals("Alireza", snapshot.userProfile?.displayName)
            assertEquals(1, snapshot.resumePoints.size)

            LocalBackupManager.mergeSnapshot(repoB, artDirB, snapshot)

            val mergedProfile = repoB.getUserProfile()
            assertEquals("Alireza", mergedProfile.displayName)
            assertEquals("Audiobooks & Lo-Fi", mergedProfile.bio)
            assertNotNull(mergedProfile.avatarPath)
            assertTrue(File(mergedProfile.avatarPath!!).exists())

            val mergedResume = repoB.getContextResumePoint(resumeKey)
            assertNotNull(mergedResume)
            assertEquals(trackB.id, mergedResume?.trackId)
            assertEquals(142_000L, mergedResume?.positionMs)
        } finally {
            dbA.close()
            dbB.close()
        }
    }

    private class FakeAudioPlayerEngine : AudioPlayerEngine {
        private val _playbackState = MutableStateFlow(PlaybackState())
        override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()
        override var onTrackCompleted: (() -> Unit)? = null
        override var onNextRequested: (() -> Unit)? = null
        override var onPreviousRequested: (() -> Unit)? = null

        override fun play(track: Track) = play(track, 0L)

        override fun play(track: Track, startPositionMs: Long) {
            _playbackState.value = _playbackState.value.copy(
                currentTrack = track,
                isPlaying = true,
                positionMs = startPositionMs,
                durationMs = track.durationMs,
            )
        }

        fun setPosition(posMs: Long) {
            _playbackState.update { it.copy(positionMs = posMs) }
        }

        override fun pause() {
            _playbackState.update { it.copy(isPlaying = false) }
        }

        override fun resume() {
            _playbackState.update { it.copy(isPlaying = true) }
        }

        override fun togglePlayPause() {
            _playbackState.update { it.copy(isPlaying = !it.isPlaying) }
        }

        override fun seekTo(positionMs: Long) {
            _playbackState.update { it.copy(positionMs = positionMs) }
        }

        override fun setVolume(volume: Float) {
            _playbackState.update { it.copy(volume = volume) }
        }

        override fun stop() {
            _playbackState.update { it.copy(isPlaying = false, positionMs = 0L) }
        }

        override fun release() {}
    }

    private class FakeLibraryBridge(
        override val appDataDir: File,
        private val tracksProvider: () -> List<Track> = { emptyList() },
        private val onSyncWrite: ((ByteArray) -> Unit)? = null,
    ) : PlatformLibraryBridge {
        override val artworkCacheDir: File = File(appDataDir, "artwork").apply { mkdirs() }
        var syncArchiveBytes: ByteArray? = null

        override suspend fun scanRoots(
            roots: List<String>,
            existingTracks: List<Track>,
            onBatchScanned: (suspend (List<Track>) -> Unit)?,
            onRootInaccessible: ((String) -> Unit)?,
            onProgress: (ScanProgress) -> Unit,
        ): List<Track> {
            val discovered = tracksProvider()
            onBatchScanned?.invoke(discovered)
            onProgress(ScanProgress(isScanning = false, scannedFiles = discovered.size, totalFiles = discovered.size))
            return discovered
        }

        override suspend fun writeTagsToLocalFile(track: Track, patch: MetadataPatch): Result<FileTagWriteResult> =
            Result.success(FileTagWriteResult(contentHash = track.contentHash))

        override suspend fun readSyncFolderFile(folderUri: String, fileName: String): Result<ByteArray?> =
            Result.success(syncArchiveBytes)

        override suspend fun writeSyncFolderFile(folderUri: String, fileName: String, bytes: ByteArray): Result<Unit> {
            syncArchiveBytes = bytes
            onSyncWrite?.invoke(bytes)
            return Result.success(Unit)
        }
    }

    private fun waitUntil(timeoutMs: Long = 4_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (predicate()) return
            Thread.sleep(20)
        }
        assertTrue("Condition was not satisfied within ${timeoutMs}ms", predicate())
    }

    // 23. Audit #1: Rescanning an edited track via onBatchScanned + return value must NOT create duplicate rows
    @Test
    fun rescanAfterFileEditDoesNotDuplicateTrackOrDropPlaylist() {
        val (db, repo) = openRepo("audit-rescan-dedup")
        val dataDir = tempFolder.newFolder("rescan-data")
        val initial = sampleTrack(
            id = "orig-1",
            hash = "hash-old",
            title = "Edited Song",
            relativePath = "Rock/Edited.mp3",
            localUri = "E:/Music/Rock/Edited.mp3",
        )
        repo.saveTrack(initial)
        val playlist = repo.createPlaylist("Rock")
        repo.addTrackToPlaylist(playlist.id, initial.id)
        repo.addLibraryRoot("E:/Music", "Music")

        val editedScan = initial.copy(
            id = "fresh-scan-uuid",
            contentHash = "hash-new-after-edit",
            fileModifiedAt = initial.fileModifiedAt + 5_000L,
        )
        val bridge = FakeLibraryBridge(dataDir, tracksProvider = { listOf(editedScan) })
        val engine = FakeAudioPlayerEngine()
        val store = RgPlayerStore(repo, engine, bridge)
        try {
            store.rescanLibrary()
            waitUntil { !store.uiState.value.scanProgress.isScanning && store.uiState.value.allTracks.any { it.contentHash == "hash-new-after-edit" } }

            // Run a second rescan to guarantee idempotence
            store.rescanLibrary()
            waitUntil { !store.uiState.value.scanProgress.isScanning }

            val allTracks = repo.getAllTracks()
            assertEquals("Rescanning edited file must keep exactly 1 track row", 1, allTracks.size)
            assertEquals("Original canonical track ID must be preserved", "orig-1", allTracks.single().id)
            assertEquals("hash-new-after-edit", allTracks.single().contentHash)
            assertTrue(allTracks.single().isAvailableLocally)
            assertEquals(
                listOf("orig-1"),
                repo.getPlaylistTrackEntries(playlist.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC).map { it.trackId },
            )
        } finally {
            store.close()
            db.close()
        }
    }

    // 24. Audit #2: Nested DesktopSqlDatabase.transaction uses SAVEPOINT so outer rollback reverts everything
    @Test
    fun nestedDesktopSqlTransactionRollsBackAtomicallyOnError() {
        val (db, repo) = openRepo("audit-savepoint")
        try {
            repo.saveUserProfile(UserProfile(displayName = "Before", bio = "Original", updatedAt = 100L))
            val plBefore = repo.createPlaylist("Existing")

            var threw = false
            try {
                db.transaction {
                    repo.saveTrack(sampleTrack("t-rollback", title = "Should Not Commit"))
                    // saveUserProfile opens an inner nested transaction
                    repo.saveUserProfile(UserProfile(displayName = "AfterNested", bio = "Temp", updatedAt = 200L))
                    throw IllegalStateException("Simulated mid-merge failure")
                }
            } catch (_: IllegalStateException) {
                threw = true
            }

            assertTrue(threw)
            assertNull("Track from aborted outer transaction must be rolled back", repo.getTrackById("t-rollback"))
            assertEquals("Before", repo.getUserProfile().displayName)
            assertEquals(listOf(plBefore.id), repo.getAllPlaylists().map { it.id })
        } finally {
            db.close()
        }
    }

    // 25. Audit #3: Playing a user-queued track must NOT overwrite the active playlist's resume point
    @Test
    fun userQueuedTrackDoesNotOverwriteActivePlaylistResumePoint() {
        val (db, repo) = openRepo("audit-queue-resume")
        val dataDir = tempFolder.newFolder("queue-resume-data")
        val t1 = sampleTrack("p1", title = "Chapter 1", durationMs = 300_000L)
        val t2 = sampleTrack("p2", title = "Chapter 2", durationMs = 300_000L)
        val queued = sampleTrack("q1", title = "Random Interlude", durationMs = 200_000L)
        listOf(t1, t2, queued).forEach(repo::saveTrack)
        val pl = repo.createPlaylist("Book")
        repo.addTrackToPlaylist(pl.id, t1.id)
        repo.addTrackToPlaylist(pl.id, t2.id)

        val engine = FakeAudioPlayerEngine()
        val store = RgPlayerStore(repo, engine, FakeLibraryBridge(dataDir))
        try {
            store.selectPlaylist(pl.id)
            waitUntil { store.uiState.value.selectedPlaylistId == pl.id }

            store.playTrackFromPlaylist(pl.id, t1.id)
            store.seekTo(65_000L)
            val resumeKey = RgPlayerStore.buildContextResumeKey(PlaybackContextType.PLAYLIST, pl.id)
            waitUntil { repo.getContextResumePoint(resumeKey)?.positionMs == 65_000L }

            // Queue an unrelated track and advance into it
            store.addToQueue(queued)
            store.skipNext()
            assertTrue("Current track must be flagged as from user queue", store.queueManager.state.value.isCurrentTrackFromUserQueue)
            assertEquals(queued.id, store.queueManager.state.value.currentTrack?.id)

            // Seeking / pausing / closing while playing queued track must NOT touch Book's resume point
            store.seekTo(120_000L)
            engine.setPosition(120_000L)
            store.togglePlayPause()
            store.close()

            // Reopen persisted DB after shutdown to verify saved resume state
            val (reopenedDb, reopenedRepo) = openRepo("audit-queue-resume")
            try {
                val saved = reopenedRepo.getContextResumePoint(resumeKey)
                assertNotNull(saved)
                assertEquals("Book resume track must stay Chapter 1", t1.id, saved!!.trackId)
                assertEquals("Book resume position must stay 65s", 65_000L, saved.positionMs)
            } finally {
                reopenedDb.close()
            }
        } finally {
            db.close()
        }
    }

    // 26. Audit #4: Natural playlist completion + close() and clear-tombstone sync must never resurrect resume point
    @Test
    fun completedPlaylistAndClearedResumeTombstoneNeverResurrect() {
        val (dbA, repoA) = openRepo("audit-resume-a")
        val (dbB, repoB) = openRepo("audit-resume-b")
        val dataDir = tempFolder.newFolder("resume-tombstone-data")
        val artDirB = tempFolder.newFolder("resume-tombstone-art-b")
        val track = sampleTrack("only-1", hash = "hash-only-1", title = "Final Chapter", durationMs = 120_000L)
        repoA.saveTrack(track)
        repoB.saveTrack(track)
        val pl = repoA.createPlaylist("Short Book")
        repoA.addTrackToPlaylist(pl.id, track.id)

        val engine = FakeAudioPlayerEngine()
        val store = RgPlayerStore(repoA, engine, FakeLibraryBridge(dataDir))
        try {
            // Turn off smart autoplay so end-of-playlist stops cleanly
            if (store.uiState.value.smartAutoplayEnabled) store.toggleSmartAutoplay()
            store.selectPlaylist(pl.id)
            waitUntil { store.uiState.value.selectedPlaylistId == pl.id }

            store.playTrackFromPlaylist(pl.id, track.id)
            store.seekTo(50_000L)
            val resumeKey = RgPlayerStore.buildContextResumeKey(PlaybackContextType.PLAYLIST, pl.id)
            waitUntil { repoA.getContextResumePoint(resumeKey)?.positionMs == 50_000L }

            // Export snapshot BEFORE completion to simulate an older remote device B still holding the 50s resume point
            val olderSnapshot = LocalBackupManager.buildSnapshot(repoA, "Device B")
            LocalBackupManager.mergeSnapshot(repoB, artDirB, olderSnapshot)
            assertEquals(50_000L, repoB.getContextResumePoint(resumeKey)?.positionMs)

            // Now track finishes naturally on Device A, then app closes
            engine.setPosition(119_500L)
            Thread.sleep(15)
            engine.onTrackCompleted?.invoke()
            waitUntil { repoA.getContextResumePoint(resumeKey) == null }
            store.close()

            // Reopen Device A DB after shutdown to verify close() did not resurrect resume point
            val (reopenedDbA, reopenedRepoA) = openRepo("audit-resume-a")
            try {
                assertNull("close() must NOT re-write cleared resume point after natural end", reopenedRepoA.getContextResumePoint(resumeKey))

                // Syncing older snapshot from Device B onto Device A must NOT resurrect cleared resume point
                LocalBackupManager.mergeSnapshot(reopenedRepoA, dataDir, olderSnapshot)
                assertNull("Older snapshot must NOT resurrect tombstoned resume point", reopenedRepoA.getContextResumePoint(resumeKey))

                // Syncing Device A's newer tombstone snapshot onto Device B MUST clear Device B's resume point
                val newerTombstoneSnapshot = LocalBackupManager.buildSnapshot(reopenedRepoA, "Device A")
                LocalBackupManager.mergeSnapshot(repoB, artDirB, newerTombstoneSnapshot)
                assertNull("Newer tombstone must propagate clear to Device B", repoB.getContextResumePoint(resumeKey))
            } finally {
                reopenedDbA.close()
            }
        } finally {
            dbA.close()
            dbB.close()
        }
    }

    // 27. Audit #8: previous_content_hash index must exist on tracks table
    @Test
    fun tracksTableHasPreviousContentHashIndex() {
        val (db, _) = openRepo("audit-index")
        try {
            val indexNames = db.query("PRAGMA index_list(tracks)") { row ->
                row.getString("name").orEmpty()
            }
            assertTrue(
                "Expected idx_tracks_previous_content_hash in $indexNames",
                indexNames.contains("idx_tracks_previous_content_hash"),
            )
        } finally {
            db.close()
        }
    }

    // 28. Audit #10: Sync must NEVER merge two different audio files that only share relativePath
    @Test
    fun syncDoesNotRelinkDifferentAudioFilesSharingRelativePath() {
        val (dbA, repoA) = openRepo("audit-sync-path-a")
        val (dbB, repoB) = openRepo("audit-sync-path-b")
        val artDirB = tempFolder.newFolder("sync-path-art-b")
        try {
            val trackA = sampleTrack(
                id = "a-track-1",
                hash = "sha256-book-alpha",
                title = "Book Alpha Ch1",
                relativePath = "Books/01.m4b",
                localUri = "E:/Books/01.m4b",
            )
            val trackB = sampleTrack(
                id = "b-track-1",
                hash = "sha256-book-beta",
                title = "Book Beta Ch1",
                relativePath = "Books/01.m4b",
                localUri = "D:/Books/01.m4b",
            )
            repoA.saveTrack(trackA)
            val plA = repoA.createPlaylist("Alpha Playlist")
            repoA.addTrackToPlaylist(plA.id, trackA.id)

            repoB.saveTrack(trackB)

            val snapA = LocalBackupManager.buildSnapshot(repoA, "Device A")
            LocalBackupManager.mergeSnapshot(repoB, artDirB, snapA)

            // Local Book Beta must remain untouched and NOT be attached to Alpha Playlist
            val localBeta = repoB.getTrackById("b-track-1")
            assertNotNull(localBeta)
            assertEquals("Book Beta Ch1", localBeta!!.title)
            assertEquals("sha256-book-beta", localBeta.contentHash)

            val plEntriesOnB = repoB.getPlaylistTrackEntries(plA.id, PlaylistSortOrder.CUSTOM, SortDirection.ASC)
            assertEquals(1, plEntriesOnB.size)
            assertFalse(
                "Alpha Playlist must NOT point to unrelated local track b-track-1",
                plEntriesOnB.single().trackId == "b-track-1",
            )
            assertFalse(
                "Unmatched remote track must remain unavailable locally",
                plEntriesOnB.single().track.isAvailableLocally,
            )
        } finally {
            dbA.close()
            dbB.close()
        }
    }

    // 29. Audit #11: AudioFileHasher.hashStream must match hashFile for >384 KB, unknown-size, and short-read streams
    @Test
    fun audioFileHasherStreamMatchesFileForLargeAndShortReadInputs() {
        val smallBytes = ByteArray(64 * 1024) { idx -> ((idx * 31) and 0xFF).toByte() }
        val largeBytes = ByteArray(1_050_000) { idx -> ((idx * 17 + (idx ushr 9)) and 0xFF).toByte() }

        val smallFile = File(tempFolder.root, "small.mp3").apply { writeBytes(smallBytes) }
        val largeFile = File(tempFolder.root, "large.m4b").apply { writeBytes(largeBytes) }

        val expectedSmall = AudioFileHasher.hashFile(smallFile)
        val expectedLarge = AudioFileHasher.hashFile(largeFile)

        assertEquals(expectedSmall, AudioFileHasher.hashStream(ByteArrayInputStream(smallBytes), smallBytes.size.toLong()))
        assertEquals(expectedLarge, AudioFileHasher.hashStream(ByteArrayInputStream(largeBytes), largeBytes.size.toLong()))
        assertEquals(expectedLarge, AudioFileHasher.hashStream(ByteArrayInputStream(largeBytes), knownSize = 0L))

        // Short-read InputStream returning at most 777 bytes per read() and skipping at most 1024 bytes per skip()
        val shortReadStream = object : InputStream() {
            private var pos = 0
            override fun read(): Int = if (pos < largeBytes.size) largeBytes[pos++].toInt() and 0xFF else -1
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= largeBytes.size) return -1
                val n = minOf(len, 777, largeBytes.size - pos)
                System.arraycopy(largeBytes, pos, b, off, n)
                pos += n
                return n
            }

            override fun skip(n: Long): Long {
                val actual = minOf(n, 1024L, (largeBytes.size - pos).toLong()).coerceAtLeast(0L)
                pos += actual.toInt()
                return actual
            }
        }
        assertEquals(
            "Short-read stream hash must match hashFile byte-for-byte",
            expectedLarge,
            AudioFileHasher.hashStream(shortReadStream, largeBytes.size.toLong()),
        )
    }

    // 30. Audit #12: Sync preference toggles allow excluding profile and/or resume points from snapshots & merges
    @Test
    fun syncPreferencesExcludeProfileAndResumePointsWhenDisabled() {
        val (dbA, repoA) = openRepo("audit-privacy-a")
        val (dbB, repoB) = openRepo("audit-privacy-b")
        val artDirB = tempFolder.newFolder("privacy-art-b")
        try {
            val track = sampleTrack("p-t1", hash = "hash-p1")
            repoA.saveTrack(track)
            repoB.saveTrack(track)
            repoA.saveUserProfile(UserProfile(displayName = "Private Name", bio = "Secret", updatedAt = 5_000L))
            val key = RgPlayerStore.buildContextResumeKey(PlaybackContextType.FOLDER, "PrivateFolder")
            repoA.saveContextResumePoint(
                ContextResumePoint(
                    contextKey = key,
                    contextType = PlaybackContextType.FOLDER,
                    contextId = "PrivateFolder",
                    trackId = track.id,
                    trackContentHash = track.contentHash,
                    trackRelativePath = track.relativePath,
                    trackFileName = track.fileName,
                    trackTitle = track.title,
                    positionMs = 42_000L,
                    updatedAt = 5_000L,
                ),
            )

            // Opt out on sender A
            repoA.setSyncValue("sync_include_profile", "0")
            repoA.setSyncValue("sync_include_resume_points", "0")
            val filteredSnapshot = LocalBackupManager.buildSnapshot(repoA, "Device A")
            assertNull("Profile must be omitted when sync_include_profile=0", filteredSnapshot.userProfile)
            assertTrue("Resume points must be omitted when sync_include_resume_points=0", filteredSnapshot.resumePoints.isEmpty())

            // Re-enable on sender A, opt out on receiver B
            repoA.setSyncValue("sync_include_profile", "1")
            repoA.setSyncValue("sync_include_resume_points", "1")
            val fullSnapshot = LocalBackupManager.buildSnapshot(repoA, "Device A")
            assertNotNull(fullSnapshot.userProfile)
            assertEquals(1, fullSnapshot.resumePoints.size)

            repoB.setSyncValue("sync_include_profile", "0")
            repoB.setSyncValue("sync_include_resume_points", "0")
            LocalBackupManager.mergeSnapshot(repoB, artDirB, fullSnapshot)
            assertEquals("", repoB.getUserProfile().displayName)
            assertNull(repoB.getContextResumePoint(key))
        } finally {
            dbA.close()
            dbB.close()
        }
    }

    // 31. Audit #14: Auto-Sync Folder writes debounced archive automatically on playlist mutations
    @Test
    fun syncFolderAutoSyncsAfterPlaylistMutations() {
        val (db, repo) = openRepo("audit-autosync")
        val dataDir = tempFolder.newFolder("autosync-data")
        val track = sampleTrack("auto-1", title = "Synced Track")
        repo.saveTrack(track)

        val writeCount = AtomicInteger(0)
        val firstWriteLatch = CountDownLatch(1)
        val secondWriteLatch = CountDownLatch(2)
        val bridge = FakeLibraryBridge(
            appDataDir = dataDir,
            onSyncWrite = {
                writeCount.incrementAndGet()
                firstWriteLatch.countDown()
                secondWriteLatch.countDown()
            },
        )
        val store = RgPlayerStore(repo, FakeAudioPlayerEngine(), bridge)
        try {
            store.configureSyncFolder("fake-sync-folder", "MySync")
            assertTrue("Initial sync folder setup must write archive", firstWriteLatch.await(4, TimeUnit.SECONDS))

            // Mutate playlists -> debounced auto-sync must trigger automatically without pressing Sync Now
            store.createPlaylist("Auto Synced Playlist")
            assertTrue("Playlist mutation must auto-write Sync Folder archive", secondWriteLatch.await(6, TimeUnit.SECONDS))
            assertTrue(writeCount.get() >= 2)
        } finally {
            store.close()
            db.close()
        }
    }

    // 32. Fast OS delta sync & live watcher add newly dropped tracks without triggering a full scanRoots
    @Test
    fun quickDeltaAndLiveWatcherAddOnlyNewTracksWithoutFullRescan() {
        val (db, repo) = openRepo("delta-watcher")
        val dataDir = tempFolder.newFolder("delta-watcher-data")
        val existing1 = sampleTrack("e1", hash = "h-e1", title = "Existing 1")
        val existingRemoved = sampleTrack("e2", hash = "h-e2", title = "Removed Song")
        repo.saveTrack(existing1)
        repo.saveTrack(existingRemoved)
        repo.addLibraryRoot("media_store://audio", "Device Audio")

        val fullScanCalls = AtomicInteger(0)
        val deltaFileCalls = AtomicInteger(0)
        var capturedListener: ((LibraryDeltaEvent) -> Unit)? = null
        val newViaDelta = sampleTrack("n1", hash = "h-n1", title = "Delta Added Song")
        val newViaWatcher = sampleTrack("n2", hash = "h-n2", title = "Watcher Dropped Song", localUri = "E:/Music/new2.mp3")

        val bridge = object : PlatformLibraryBridge {
            override val appDataDir: File = dataDir
            override val artworkCacheDir: File = File(dataDir, "artwork").apply { mkdirs() }

            override suspend fun scanRoots(
                roots: List<String>,
                existingTracks: List<Track>,
                onBatchScanned: (suspend (List<Track>) -> Unit)?,
                onRootInaccessible: ((String) -> Unit)?,
                onProgress: (ScanProgress) -> Unit,
            ): List<Track> {
                fullScanCalls.incrementAndGet()
                return existingTracks
            }

            override fun startLibraryWatcher(roots: List<String>, onDelta: (LibraryDeltaEvent) -> Unit): () -> Unit {
                capturedListener = onDelta
                return { capturedListener = null }
            }

            override suspend fun scanDeltaFiles(
                filePaths: Set<String>,
                roots: List<String>,
                existingTracks: List<Track>,
            ): List<Track> {
                deltaFileCalls.incrementAndGet()
                return if (filePaths.contains("E:/Music/new2.mp3")) listOf(newViaWatcher) else emptyList()
            }

            override suspend fun checkQuickDelta(
                roots: List<String>,
                existingTracks: List<Track>,
                lastToken: String?,
            ): QuickDeltaResult = QuickDeltaResult(
                changedTracks = listOf(newViaDelta),
                removedTrackIds = setOf(existingRemoved.id),
                newToken = "v1:42",
                handledAllRoots = true,
            )

            override suspend fun writeTagsToLocalFile(track: Track, patch: MetadataPatch): Result<FileTagWriteResult> =
                Result.success(FileTagWriteResult(contentHash = track.contentHash))
        }

        val store = RgPlayerStore(repo, FakeAudioPlayerEngine(), bridge)
        try {
            waitUntil { capturedListener != null }

            // 1) Quick delta sync handles 1 added + 1 removed track with ZERO full scanRoots calls
            store.rescanLibrary()
            waitUntil { repo.getTrackById("n1") != null && repo.getTrackById("e2")?.isAvailableLocally == false }
            assertEquals("Quick delta must bypass full scanRoots", 0, fullScanCalls.get())
            assertEquals("v1:42", repo.getSyncValue("library_delta_token"))

            // 2) Live OS watcher event for 1 newly dropped file indexes ONLY that file via scanDeltaFiles
            capturedListener!!.invoke(LibraryDeltaEvent(changedPaths = setOf("E:/Music/new2.mp3"), requiresFullDiff = false))
            waitUntil(timeoutMs = 5_000L) { repo.getTrackById("n2") != null }
            assertEquals("Targeted watcher event must call scanDeltaFiles", 1, deltaFileCalls.get())
            assertEquals("Targeted watcher event must NOT trigger full scanRoots", 0, fullScanCalls.get())
        } finally {
            store.close()
            db.close()
        }
    }

    // 33. Standard audio filename formatting (`Artist - Title.ext`) with feat., multi-artist, Unicode & collision safety
    @Test
    fun audioFileNamerFormatsStandardArtistTitleFeatAndMultiArtistNames() {
        // Basic Artist - Title
        assertEquals(
            "ABBA - Money, Money, Money.mp3",
            AudioFileNamer.buildStandardFileName(
                title = "Money, Money, Money",
                artist = "ABBA",
                originalFileName = "01_abba_site.mp3",
            ),
        )

        // Featured artist moved from Artist to normalized "(feat. ...)" on Title
        assertEquals(
            "Eminem - Love the Way You Lie (feat. Rihanna).mp3",
            AudioFileNamer.buildStandardFileName(
                title = "Love the Way You Lie",
                artist = "Eminem ft. Rihanna",
                originalFileName = "track01.mp3",
            ),
        )

        // Duplicate feat. in both Artist and Title must NOT duplicate and normalizes [ft. X] -> (feat. X)
        assertEquals(
            "Daft Punk - Get Lucky (feat. Pharrell Williams).flac",
            AudioFileNamer.buildStandardFileName(
                title = "Get Lucky [ft. Pharrell Williams]",
                artist = "Daft Punk feat. Pharrell Williams",
                originalFileName = "lucky.FLAC",
            ),
        )

        // Co-primary multi-artist delimiters (;, /, |) normalized to "&" and ", ... &"
        assertEquals(
            "Queen & David Bowie - Under Pressure.flac",
            AudioFileNamer.buildStandardFileName(
                title = "Under Pressure",
                artist = "Queen; David Bowie",
                originalFileName = "pressure.flac",
            ),
        )
        assertEquals(
            "Calvin Harris, Pharrell Williams & Katy Perry - Feels.mp3",
            AudioFileNamer.buildStandardFileName(
                title = "Feels",
                artist = "Calvin Harris; Pharrell Williams; Katy Perry",
                originalFileName = "feels.mp3",
            ),
        )

        // Band names with internal comma or ampersand or slash stay intact/clean
        assertEquals(
            "Earth, Wind & Fire - September.mp3",
            AudioFileNamer.buildStandardFileName(
                title = "September",
                artist = "Earth, Wind & Fire",
                originalFileName = "sept.mp3",
            ),
        )
        assertEquals(
            "AC-DC - Back in Black.mp3",
            AudioFileNamer.buildStandardFileName(
                title = "Back in Black",
                artist = "AC/DC",
                originalFileName = "bib.mp3",
            ),
        )

        // Forbidden OS chars & Persian/Unicode preserved cleanly
        assertEquals(
            "همایون شجریان - آهای خبردار.mp3",
            AudioFileNamer.buildStandardFileName(
                title = "آهای خبردار",
                artist = "همایون شجریان",
                originalFileName = "01.mp3",
            ),
        )
        assertEquals(
            "Hans Zimmer - Part 1 - Time.m4a",
            AudioFileNamer.buildStandardFileName(
                title = "Part 1: Time?",
                artist = "Hans Zimmer",
                originalFileName = "time.m4a",
            ),
        )

        // Unknown artist falls back to Title.ext (never "Unknown Artist - Title")
        assertEquals(
            "Solo Piano.mp3",
            AudioFileNamer.buildStandardFileName(
                title = "Solo Piano",
                artist = "Unknown Artist",
                originalFileName = "rec01.mp3",
            ),
        )

        // Safe local file rename handles collision without overwriting existing file
        val dir = tempFolder.newFolder("rename-collision")
        val existing = File(dir, "ABBA - Money, Money, Money.mp3").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val toRename = File(dir, "messy_download.mp3").apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val renamed = AudioFileNamer.renameLocalFileSafely(toRename, "ABBA - Money, Money, Money.mp3")
        assertNotNull(renamed)
        assertEquals("ABBA - Money, Money, Money (2).mp3", renamed!!.name)
        assertTrue("Original existing file must never be overwritten", existing.exists())
        assertEquals(3L, existing.length())
        assertFalse(toRename.exists())
    }
}
