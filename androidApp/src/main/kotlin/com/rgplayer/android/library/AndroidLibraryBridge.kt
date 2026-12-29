package com.rgplayer.android.library

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Size
import androidx.documentfile.provider.DocumentFile
import com.rgplayer.shared.library.ArtworkCache
import com.rgplayer.shared.library.AudioFileHasher
import com.rgplayer.shared.library.AudioTagEditor
import com.rgplayer.shared.library.AudioTagSnapshot
import com.rgplayer.shared.library.FileTagWriteResult
import com.rgplayer.shared.library.LibraryDeltaEvent
import com.rgplayer.shared.library.PlatformLibraryBridge
import com.rgplayer.shared.library.QuickDeltaResult
import com.rgplayer.shared.metadata.AudioFileNamer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import com.rgplayer.shared.model.MetadataPatch
import com.rgplayer.shared.model.ScanProgress
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.recommendation.ExtractedAudioFeatures
import com.rgplayer.shared.recommendation.LocalAudioAnalyzer
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class AndroidLibraryBridge(context: Context) : PlatformLibraryBridge {

    private val appContext: Context = context.applicationContext

    override val appDataDir: File = File(appContext.filesDir, "rgplayer").apply { mkdirs() }
    override val artworkCacheDir: File = File(appDataDir, "artwork").apply { mkdirs() }

    override suspend fun scanRoots(
        roots: List<String>,
        existingTracks: List<Track>,
        onBatchScanned: (suspend (List<Track>) -> Unit)?,
        onRootInaccessible: ((String) -> Unit)?,
        onProgress: (ScanProgress) -> Unit,
    ): List<Track> = withContext(Dispatchers.IO) {
        onProgress(
            ScanProgress(
                isScanning = true,
                scannedFiles = 0,
                totalFiles = 0,
                currentFile = "Discovering audio files...",
            ),
        )

        val candidates = mutableListOf<ScanCandidate>()
        val seenUris = LinkedHashSet<String>()

        for (rawRoot in roots) {
            currentCoroutineContext().ensureActive()
            val root = rawRoot.trim()
            if (root.isEmpty()) continue
            val discovered = when {
                root.equals(MEDIA_STORE_AUDIO_ROOT, ignoreCase = true) -> discoverMediaStoreAudio()
                root.startsWith("content://", ignoreCase = true) -> discoverSafTreeFast(root)
                else -> discoverFileSystemFolder(File(root))
            }
            if (discovered == null) {
                onRootInaccessible?.invoke(root)
                continue
            }
            for (candidate in discovered) {
                if (seenUris.add(candidate.localUri)) {
                    candidates.add(candidate)
                }
            }
        }

        val total = candidates.size
        onProgress(
            ScanProgress(
                isScanning = true,
                scannedFiles = 0,
                totalFiles = total,
                currentFile = if (total > 0) "Indexing $total songs..." else "",
            ),
        )

        // Incremental index: reuse unchanged files in O(1) with ZERO disk/tag/hash I/O!
        val existingByUri = HashMap<String, Track>(existingTracks.size * 2)
        val existingByRelPath = HashMap<String, Track>(existingTracks.size * 2)
        for (track in existingTracks) {
            if (track.localUri.isNotBlank()) existingByUri[track.localUri] = track
            if (track.relativePath.isNotBlank()) existingByRelPath[track.relativePath.lowercase()] = track
        }

        val albumArtCache = ConcurrentHashMap<Long, String>()
        val seenHashes = ConcurrentHashMap.newKeySet<String>(maxOf(total, 64))
        val allTracks = ArrayList<Track>(total)
        val pendingBatch = ArrayList<Track>(BATCH_SIZE)
        val batchMutex = Mutex()
        val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(SCAN_WORKERS, 10)
        val semaphore = Semaphore(workerCount)
        val scannedCounter = AtomicInteger(0)
        val lastProgressEmitMs = AtomicLong(0L)
        val now = System.currentTimeMillis()

        suspend fun recordTrack(track: Track, isUnchangedCacheHit: Boolean) {
            if (!seenHashes.add(track.contentHash)) return
            var toFlush: List<Track>? = null
            batchMutex.withLock {
                allTracks.add(track)
                if (onBatchScanned != null && !isUnchangedCacheHit) {
                    pendingBatch.add(track)
                    if (pendingBatch.size >= BATCH_SIZE) {
                        toFlush = ArrayList(pendingBatch)
                        pendingBatch.clear()
                    }
                }
            }
            if (toFlush != null) {
                onBatchScanned?.invoke(toFlush!!)
            }
        }

        coroutineScope {
            candidates.map { candidate ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        currentCoroutineContext().ensureActive()
                        val cached = existingByUri[candidate.localUri]
                            ?: existingByRelPath[candidate.relativePath.lowercase()]

                        val mtimeMatches = cached != null && (
                            cached.fileModifiedAt == candidate.fileModifiedAt ||
                                (cached.fileModifiedAt > 0L && candidate.fileModifiedAt > 0L &&
                                    abs(cached.fileModifiedAt - candidate.fileModifiedAt) <= 2_000L)
                            )
                        val cacheHit = cached != null &&
                            candidate.fileSize > 0L &&
                            cached.fileSize == candidate.fileSize &&
                            mtimeMatches &&
                            cached.contentHash.isNotBlank()

                        val isUnchangedInDb = cacheHit &&
                            cached!!.isAvailableLocally &&
                            cached.localUri == candidate.localUri &&
                            cached.relativePath == candidate.relativePath.ifBlank { cached.relativePath }

                        val track = if (cacheHit) {
                            cached!!.copy(
                                localUri = candidate.localUri,
                                relativePath = candidate.relativePath.ifBlank { cached.relativePath },
                                fileName = candidate.fileName,
                                isAvailableLocally = true,
                            )
                        } else {
                            runCatching { buildTrackFromCandidate(candidate, now, albumArtCache) }.getOrNull()
                        }

                        if (track != null) {
                            recordTrack(track, isUnchangedCacheHit = isUnchangedInDb)
                        }

                        val done = scannedCounter.incrementAndGet()
                        val nowMs = System.currentTimeMillis()
                        val prev = lastProgressEmitMs.get()
                        if (done == 1 || done == total || (nowMs - prev >= PROGRESS_THROTTLE_MS && lastProgressEmitMs.compareAndSet(prev, nowMs))) {
                            onProgress(
                                ScanProgress(
                                    isScanning = true,
                                    scannedFiles = done,
                                    totalFiles = total,
                                    currentFile = candidate.fileName,
                                ),
                            )
                        }
                    }
                }
            }.awaitAll()
        }

        val remaining = batchMutex.withLock {
            val copy = ArrayList(pendingBatch)
            pendingBatch.clear()
            copy
        }
        if (remaining.isNotEmpty()) {
            onBatchScanned?.invoke(remaining)
        }

        onProgress(
            ScanProgress(
                isScanning = false,
                scannedFiles = total,
                totalFiles = total,
                currentFile = "",
            ),
        )

        allTracks
    }

    override fun startLibraryWatcher(
        roots: List<String>,
        onDelta: (LibraryDeltaEvent) -> Unit,
    ): () -> Unit {
        if (roots.isEmpty()) return { }
        val stopped = AtomicBoolean(false)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                if (!stopped.get()) {
                    onDelta(LibraryDeltaEvent(requiresFullDiff = true))
                }
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                if (!stopped.get()) {
                    onDelta(LibraryDeltaEvent(requiresFullDiff = true))
                }
            }
        }
        val registered = runCatching {
            appContext.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
            true
        }.getOrDefault(false)
        if (!registered) return { }
        return {
            if (stopped.compareAndSet(false, true)) {
                runCatching { appContext.contentResolver.unregisterContentObserver(observer) }
            }
        }
    }

    override fun currentLibraryDeltaToken(): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return runCatching {
            val version = MediaStore.getVersion(appContext)
            val generation = MediaStore.getGeneration(appContext, MediaStore.VOLUME_EXTERNAL_PRIMARY)
            "$version:$generation"
        }.getOrNull()
    }

    override suspend fun checkQuickDelta(
        roots: List<String>,
        existingTracks: List<Track>,
        lastToken: String?,
    ): QuickDeltaResult? = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext null
        val normalizedRoots = roots.map { it.trim() }.filter { it.isNotEmpty() }
        val hasMediaStoreRoot = normalizedRoots.any { it.equals(MEDIA_STORE_AUDIO_ROOT, ignoreCase = true) }
        if (!hasMediaStoreRoot) return@withContext null

        val currentToken = currentLibraryDeltaToken() ?: return@withContext null
        val parts = lastToken?.split(':')
        val prevVersion = parts?.getOrNull(0)
        val prevGeneration = parts?.getOrNull(1)?.toLongOrNull()
        val curParts = currentToken.split(':')
        val curVersion = curParts.getOrNull(0)
        val curGeneration = curParts.getOrNull(1)?.toLongOrNull()

        if (prevVersion == null || prevGeneration == null || curVersion == null || curGeneration == null) {
            return@withContext null
        }
        if (prevVersion != curVersion || curGeneration < prevGeneration) {
            // MediaStore volume was rebuilt or reset — fall back to fast incremental scan
            return@withContext null
        }

        val onlyMediaStore = normalizedRoots.all { it.equals(MEDIA_STORE_AUDIO_ROOT, ignoreCase = true) }
        if (curGeneration == prevGeneration) {
            // Zero audio changes in MediaStore since last scan — instant 0ms no-op!
            return@withContext QuickDeltaResult(
                changedTracks = emptyList(),
                removedTrackIds = emptySet(),
                newToken = currentToken,
                handledAllRoots = onlyMediaStore,
            )
        }

        // Generation advanced: query ONLY rows whose GENERATION_MODIFIED > prevGeneration!
        val deltaCandidates = discoverMediaStoreAudio(minGenerationExclusive = prevGeneration)
            ?: return@withContext null
        val liveMediaStoreUris = queryLiveMediaStoreAudioUris() ?: return@withContext null

        val existingByUri = HashMap<String, Track>(existingTracks.size * 2)
        val removedIds = LinkedHashSet<String>()
        for (track in existingTracks) {
            if (track.localUri.isNotBlank()) existingByUri[track.localUri] = track
            if (
                track.isAvailableLocally &&
                track.localUri.startsWith("content://media/external/audio", ignoreCase = true) &&
                track.localUri !in liveMediaStoreUris
            ) {
                removedIds.add(track.id)
            }
        }

        val albumArtCache = ConcurrentHashMap<Long, String>()
        val now = System.currentTimeMillis()
        val workerCount = Runtime.getRuntime().availableProcessors().coerceIn(4, 8)
        val semaphore = Semaphore(workerCount)
        val changedTracks = coroutineScope {
            deltaCandidates.map { candidate ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        val cached = existingByUri[candidate.localUri]
                        val mtimeMatches = cached != null && (
                            cached.fileModifiedAt == candidate.fileModifiedAt ||
                                (cached.fileModifiedAt > 0L && candidate.fileModifiedAt > 0L &&
                                    abs(cached.fileModifiedAt - candidate.fileModifiedAt) <= 2_000L)
                            )
                        if (
                            cached != null &&
                            cached.isAvailableLocally &&
                            candidate.fileSize > 0L &&
                            cached.fileSize == candidate.fileSize &&
                            mtimeMatches &&
                            cached.contentHash.isNotBlank()
                        ) {
                            null
                        } else {
                            runCatching { buildTrackFromCandidate(candidate, now, albumArtCache) }.getOrNull()
                        }
                    }
                }
            }.awaitAll().filterNotNull()
        }

        QuickDeltaResult(
            changedTracks = changedTracks,
            removedTrackIds = removedIds,
            newToken = currentToken,
            handledAllRoots = onlyMediaStore,
        )
    }

    override suspend fun writeTagsToLocalFile(track: Track, patch: MetadataPatch): Result<FileTagWriteResult> =
        withContext(Dispatchers.IO) {
            if (!track.localUri.startsWith("content://", ignoreCase = true)) {
                return@withContext writeTagsToDirectFile(track, patch)
            }

            val uri = Uri.parse(track.localUri)
            val ext = track.fileName.substringAfterLast('.', "").lowercase().ifBlank { "mp3" }
            val backupDir = File(appDataDir, "tag_backups").apply { mkdirs() }
            val backupFile = File(backupDir, "${track.id}_${System.currentTimeMillis()}.orig.$ext")
            val tmpFile = File(appContext.cacheDir, "tag_edit_${UUID.randomUUID()}.$ext")
            var overwriteStarted = false

            try {
                // 1. Copy untouched original bytes to a persistent recovery backup BEFORE modifying or truncating anything
                val inputStream = appContext.contentResolver.openInputStream(uri)
                    ?: return@withContext Result.failure(
                        IOException("Unable to open audio file for reading: ${track.fileName}"),
                    )

                inputStream.use { input ->
                    backupFile.outputStream().use { out ->
                        input.copyTo(out)
                        out.flush()
                    }
                }
                if (!backupFile.exists() || backupFile.length() <= 0L) {
                    return@withContext Result.failure(
                        IOException("Original audio file '${track.fileName}' could not be backed up safely; write aborted."),
                    )
                }

                // 2. Stage copy in cache and write tags cleanly offline
                backupFile.copyTo(tmpFile, overwrite = true)
                AudioTagEditor.writeTags(tmpFile, patch).getOrThrow()
                val expectedSize = tmpFile.length()
                if (expectedSize <= 0L) {
                    return@withContext Result.failure(
                        IOException("Tagged output for '${track.fileName}' was empty; original file untouched."),
                    )
                }
                val expectedHash = AudioFileHasher.hashFile(tmpFile)

                // 3. Stream verified tagged bytes back to content:// URI
                val outputStream = openWritableOutputStream(uri, track.fileName)
                overwriteStarted = true
                outputStream.use { out ->
                    tmpFile.inputStream().use { input ->
                        input.copyTo(out)
                        out.flush()
                    }
                }

                // 4. Re-open and verify written URI before discarding recovery backup
                val verifiedHash = runCatching { hashSeekableContentUri(uri, expectedSize) }.getOrNull()
                    ?: runCatching {
                        appContext.contentResolver.openInputStream(uri)?.use { stream ->
                            AudioFileHasher.hashStream(stream, expectedSize)
                        }
                    }.getOrNull()

                if (verifiedHash != expectedHash) {
                    throw IOException(
                        "Post-write verification failed for '${track.fileName}' (written content did not match expected tags).",
                    )
                }

                // Write & verification succeeded — remove recovery backup
                runCatching { backupFile.delete() }

                // 5. Optional standard filename rename (`Artist - Title.ext`) via SAF or MediaStore
                var newUriString: String? = null
                var newFileName: String? = null
                var newRelPath: String? = null
                var didRename = false
                if (patch.renameAudioFile) {
                    val effectiveTitle = patch.title?.takeIf { it.isNotBlank() } ?: track.title
                    val effectiveArtist = patch.artist?.takeIf { it.isNotBlank() } ?: track.artist
                    val effectiveAlbumArtist = patch.albumArtist?.takeIf { it.isNotBlank() } ?: track.albumArtist
                    val targetName = AudioFileNamer.buildStandardFileName(
                        title = effectiveTitle,
                        artist = effectiveArtist,
                        originalFileName = track.fileName,
                        albumArtist = effectiveAlbumArtist,
                    )
                    if (targetName != track.fileName) {
                        val renamedPair = renameContentUriSafely(uri, targetName)
                        if (renamedPair != null) {
                            newUriString = renamedPair.first.toString()
                            newFileName = renamedPair.second
                            newRelPath = AudioFileNamer.replaceRelativePathFileName(track.relativePath, renamedPair.second)
                            didRename = true
                        }
                    }
                }

                Result.success(
                    FileTagWriteResult(
                        contentHash = expectedHash,
                        newLocalUri = newUriString,
                        newFileName = newFileName,
                        newRelativePath = newRelPath,
                        newFileSize = expectedSize,
                        newFileModifiedAt = System.currentTimeMillis(),
                        renamed = didRename,
                    ),
                )
            } catch (se: SecurityException) {
                if (!overwriteStarted) runCatching { backupFile.delete() }
                Result.failure(
                    SecurityException(
                        "Write permission denied for '${track.fileName}'. " +
                            "On Android 11+, add the music folder via Storage Access Framework (SAF) " +
                            "or re-grant write access to edit audio tags in place.",
                        se,
                    ),
                )
            } catch (t: Throwable) {
                if (overwriteStarted && backupFile.exists() && backupFile.length() > 0L) {
                    val restored = runCatching {
                        openWritableOutputStream(uri, track.fileName).use { out ->
                            backupFile.inputStream().use { input ->
                                input.copyTo(out)
                                out.flush()
                            }
                        }
                    }.isSuccess
                    if (restored) {
                        runCatching { backupFile.delete() }
                        return@withContext Result.failure(
                            IOException(
                                "Writing tags to '${track.fileName}' failed; original audio file was automatically restored. (${t.message})",
                                t,
                            ),
                        )
                    } else {
                        // Keep recovery backup on disk so user never loses audio data!
                        return@withContext Result.failure(
                            IOException(
                                "Writing tags to '${track.fileName}' was interrupted. Original backup preserved at: ${backupFile.absolutePath} (${t.message})",
                                t,
                            ),
                        )
                    }
                } else {
                    runCatching { backupFile.delete() }
                    Result.failure(t)
                }
            } finally {
                runCatching { tmpFile.delete() }
            }
        }

    private fun renameContentUriSafely(uri: Uri, targetName: String): Pair<Uri, String>? {
        val uriText = uri.toString()
        if (uriText.startsWith("content://media/", ignoreCase = true)) {
            return runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, targetName)
                }
                val updated = appContext.contentResolver.update(uri, values, null, null)
                if (updated > 0) {
                    // Read back actual display name in case MediaStore appended a disambiguation suffix
                    val actualName = appContext.contentResolver.query(
                        uri,
                        arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { c ->
                        if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
                    } ?: targetName
                    uri to actualName
                } else {
                    null
                }
            }.getOrNull()
        }

        // SAF document URI (DocumentsContract.renameDocument)
        for (attempt in 1..20) {
            val candidateName = if (attempt == 1) targetName else AudioFileNamer.withCollisionSuffix(targetName, attempt)
            val renamedUri = runCatching {
                DocumentsContract.renameDocument(appContext.contentResolver, uri, candidateName)
            }.getOrNull()
            if (renamedUri != null) {
                val actualName = appContext.contentResolver.query(
                    renamedUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c ->
                    if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
                } ?: candidateName
                return renamedUri to actualName
            }
        }
        return null
    }

    private fun writeTagsToDirectFile(track: Track, patch: MetadataPatch): Result<FileTagWriteResult> {
        return try {
            val file = if (track.localUri.startsWith("file://", ignoreCase = true)) {
                File(Uri.parse(track.localUri).path ?: track.localUri)
            } else {
                File(track.localUri)
            }
            if (!file.exists()) {
                return Result.failure(IOException("Audio file not found: ${file.absolutePath}"))
            }
            if (!file.canWrite()) {
                return Result.failure(
                    SecurityException(
                        "Audio file is not writable: ${file.absolutePath}. " +
                            "Grant folder access via SAF to edit tags.",
                    ),
                )
            }
            AudioTagEditor.writeTags(file, patch).getOrThrow()
            var activeFile = file
            var didRename = false
            if (patch.renameAudioFile) {
                val effectiveTitle = patch.title?.takeIf { it.isNotBlank() } ?: track.title
                val effectiveArtist = patch.artist?.takeIf { it.isNotBlank() } ?: track.artist
                val effectiveAlbumArtist = patch.albumArtist?.takeIf { it.isNotBlank() } ?: track.albumArtist
                val targetName = AudioFileNamer.buildStandardFileName(
                    title = effectiveTitle,
                    artist = effectiveArtist,
                    originalFileName = file.name,
                    albumArtist = effectiveAlbumArtist,
                )
                val renamed = AudioFileNamer.renameLocalFileSafely(file, targetName)
                if (renamed != null && renamed.exists()) {
                    didRename = renamed.name != file.name
                    activeFile = renamed
                }
            }
            Result.success(
                FileTagWriteResult(
                    contentHash = AudioFileHasher.hashFile(activeFile),
                    newLocalUri = if (didRename) activeFile.absolutePath else null,
                    newFileName = if (didRename) activeFile.name else null,
                    newRelativePath = if (didRename) {
                        AudioFileNamer.replaceRelativePathFileName(track.relativePath, activeFile.name)
                    } else {
                        null
                    },
                    newFileSize = activeFile.length().takeIf { it > 0L },
                    newFileModifiedAt = activeFile.lastModified().takeIf { it > 0L },
                    renamed = didRename,
                ),
            )
        } catch (se: SecurityException) {
            Result.failure(
                SecurityException(
                    "Write permission denied for '${track.fileName}': ${se.localizedMessage ?: "access denied"}",
                    se,
                ),
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun openWritableOutputStream(uri: Uri, fileName: String): OutputStream {
        val modes = listOf("wt", "w", "rwt")
        var lastError: Throwable? = null
        for (mode in modes) {
            try {
                val stream = appContext.contentResolver.openOutputStream(uri, mode)
                if (stream != null) return stream
            } catch (se: SecurityException) {
                throw se
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw IOException(
            "Unable to open '$fileName' for writing via ContentResolver",
            lastError,
        )
    }

    override suspend fun readSyncFolderFile(
        folderUri: String,
        fileName: String,
    ): Result<ByteArray?> = withContext(Dispatchers.IO) {
        runCatching {
            if (folderUri.startsWith("content://", ignoreCase = true)) {
                val rootDoc = DocumentFile.fromTreeUri(appContext, Uri.parse(folderUri))
                    ?: throw IOException("Sync folder is not accessible")
                if (!rootDoc.exists() || !rootDoc.isDirectory || !rootDoc.canRead()) {
                    throw IOException("Sync folder access was revoked — please select the folder again")
                }
                val existing = rootDoc.findFile(fileName) ?: return@runCatching null
                val stream = appContext.contentResolver.openInputStream(existing.uri)
                    ?: throw IOException("Failed to open existing sync file '$fileName' for reading")
                stream.use { it.readBytes() }
            } else {
                val dir = File(folderUri)
                if (!dir.exists() || !dir.isDirectory) {
                    throw IOException("Sync folder not found: ${dir.absolutePath}")
                }
                val file = File(dir, fileName)
                if (!file.exists()) return@runCatching null
                if (!file.isFile || !file.canRead()) {
                    throw IOException("Existing sync file is not readable: ${file.absolutePath}")
                }
                if (file.length() == 0L) null else file.readBytes()
            }
        }
    }

    override suspend fun writeSyncFolderFile(
        folderUri: String,
        fileName: String,
        bytes: ByteArray,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(bytes.isNotEmpty()) { "Refusing to write empty sync archive" }
            if (folderUri.startsWith("content://", ignoreCase = true)) {
                val rootDoc = DocumentFile.fromTreeUri(appContext, Uri.parse(folderUri))
                    ?: throw IOException("Sync folder is not accessible")
                if (!rootDoc.exists() || !rootDoc.isDirectory || !rootDoc.canWrite()) {
                    throw IOException("Sync folder is not writable — please re-grant folder permission")
                }
                val existingTarget = rootDoc.findFile(fileName)
                val backupBytes = existingTarget?.let { doc ->
                    runCatching {
                        appContext.contentResolver.openInputStream(doc.uri)?.use { it.readBytes() }
                    }.getOrNull()?.takeIf { it.isNotEmpty() }
                }
                val target = existingTarget
                    ?: rootDoc.createFile("application/octet-stream", fileName)
                    ?: throw IOException("Could not create $fileName inside sync folder")
                try {
                    openWritableOutputStream(target.uri, fileName).use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                } catch (writeErr: Throwable) {
                    if (backupBytes != null) {
                        runCatching {
                            openWritableOutputStream(target.uri, fileName).use { out ->
                                out.write(backupBytes)
                                out.flush()
                            }
                        }
                    }
                    throw writeErr
                }
            } else {
                val dir = File(folderUri)
                if (!dir.exists() && !dir.mkdirs()) {
                    throw IOException("Cannot access sync folder: ${dir.absolutePath}")
                }
                val target = File(dir, fileName)
                val tmp = File(dir, ".$fileName.${UUID.randomUUID()}.tmp")
                try {
                    tmp.outputStream().use { out ->
                        out.write(bytes)
                        out.fd.sync()
                    }
                    try {
                        java.nio.file.Files.move(
                            tmp.toPath(),
                            target.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        )
                    } catch (_: Throwable) {
                        java.nio.file.Files.move(
                            tmp.toPath(),
                            target.toPath(),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        )
                    }
                } finally {
                    if (tmp.exists()) runCatching { tmp.delete() }
                }
            }
            Unit
        }
    }

    // ---- Root Discovery (High-Speed SAF DocumentsContract + MediaStore) ----

    /**
     * Fast SAF tree traversal using direct [DocumentsContract.buildChildDocumentsUriUsingTree] queries
     * (15x-30x faster than DocumentFile.listFiles() on large 64 GB / 10,000+ song folders).
     * Returns `null` if the SAF tree is inaccessible (unmounted SD card, revoked permission, etc.)
     * so the scanner preserves existing tracks for that root instead of marking them unavailable.
     */
    private fun discoverSafTreeFast(treeUriString: String): List<ScanCandidate>? {
        val treeUri = runCatching { Uri.parse(treeUriString) }.getOrNull() ?: return null
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
            ?: return discoverSafTreeFallback(treeUriString)

        val results = ArrayList<ScanCandidate>()
        // Pre-fetch MediaStore metadata once (~40ms) so first-time SAF folder scans avoid
        // thousands of slow MediaMetadataRetriever Binder IPC calls when files are already indexed by Android.
        val mediaStoreLookup = buildMediaStoreLookupByNameAndSize()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        val queue = ArrayDeque<Pair<String, String>>()
        queue.add(rootDocId to "")
        var rootAccessible = false

        while (queue.isNotEmpty()) {
            val (parentDocId, prefix) = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
            val queried = runCatching {
                appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    if (parentDocId == rootDocId) rootAccessible = true
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val docId = if (idCol >= 0) cursor.getString(idCol) else null
                        val name = if (nameCol >= 0) cursor.getString(nameCol) else null
                        if (docId.isNullOrBlank() || name.isNullOrBlank() || name.startsWith(".")) continue
                        val mime = if (mimeCol >= 0) cursor.getString(mimeCol) else null
                        val rel = if (prefix.isEmpty()) name else "$prefix/$name"

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.add(docId to rel)
                        } else if (AudioTagEditor.isSupportedAudioFile(name)) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                            val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L
                            val mod = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol).coerceAtLeast(0L) else 0L
                            val matchedMediaStoreMeta = if (size > 0L) {
                                mediaStoreLookup[name.lowercase() to size]
                            } else {
                                null
                            }
                            results.add(
                                ScanCandidate(
                                    localUri = docUri.toString(),
                                    fileName = name,
                                    relativePath = normalizeRelativePath(rel),
                                    fileSize = size,
                                    fileModifiedAt = mod,
                                    directFile = null,
                                    contentUri = docUri,
                                    fallbackMeta = matchedMediaStoreMeta,
                                ),
                            )
                        }
                    }
                    true
                } ?: false
            }.getOrDefault(false)
            if (parentDocId == rootDocId && !queried) {
                return discoverSafTreeFallback(treeUriString)
            }
        }

        if (!rootAccessible) return discoverSafTreeFallback(treeUriString)
        return results
    }

    private fun discoverSafTreeFallback(treeUriString: String): List<ScanCandidate>? {
        val rootDoc = runCatching {
            DocumentFile.fromTreeUri(appContext, Uri.parse(treeUriString))
        }.getOrNull() ?: return null

        if (!rootDoc.exists() || !rootDoc.isDirectory || !rootDoc.canRead()) return null

        val results = mutableListOf<ScanCandidate>()
        walkDocumentTree(rootDoc, prefixSegments = emptyList(), out = results)
        return results
    }

    private fun walkDocumentTree(
        dir: DocumentFile,
        prefixSegments: List<String>,
        out: MutableList<ScanCandidate>,
    ) {
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            val name = child.name ?: continue
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                walkDocumentTree(child, prefixSegments + name, out)
            } else if (child.isFile && AudioTagEditor.isSupportedAudioFile(name)) {
                val relativePath = normalizeRelativePath((prefixSegments + name).joinToString("/"))
                out.add(
                    ScanCandidate(
                        localUri = child.uri.toString(),
                        fileName = name,
                        relativePath = relativePath,
                        fileSize = child.length().coerceAtLeast(0L),
                        fileModifiedAt = child.lastModified().coerceAtLeast(0L),
                        directFile = null,
                        contentUri = child.uri,
                    ),
                )
            }
        }
    }

    private fun discoverFileSystemFolder(rootDir: File): List<ScanCandidate>? {
        if (!rootDir.exists() || !rootDir.isDirectory || !rootDir.canRead()) return null
        if (rootDir.listFiles() == null) return null
        val results = mutableListOf<ScanCandidate>()
        runCatching {
            rootDir.walkTopDown()
                .onEnter { !it.name.startsWith(".") }
                .filter { it.isFile && !it.name.startsWith(".") && AudioTagEditor.isSupportedAudioFile(it.name) }
                .forEach { file ->
                    val rel = runCatching { file.relativeTo(rootDir).path }.getOrElse { file.name }
                    results.add(
                        ScanCandidate(
                            localUri = file.absolutePath,
                            fileName = file.name,
                            relativePath = normalizeRelativePath(rel),
                            fileSize = file.length().coerceAtLeast(0L),
                            fileModifiedAt = file.lastModified().coerceAtLeast(0L),
                            directFile = file,
                            contentUri = null,
                        ),
                    )
                }
        }
        return results
    }

    @Suppress("DEPRECATION")
    private fun discoverMediaStoreAudio(minGenerationExclusive: Long? = null): List<ScanCandidate>? {
        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_MODIFIED)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.YEAR)
            add(MediaStore.Audio.Media.TRACK)
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.ALBUM_ARTIST)
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val baseSelection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.IS_AUDIOBOOK} != 0 OR ${MediaStore.Audio.Media.IS_PODCAST} != 0)"
        } else {
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR LOWER(${MediaStore.Audio.Media.DISPLAY_NAME}) LIKE '%.m4b')"
        }
        val (selection, selectionArgs) = if (minGenerationExclusive != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            "$baseSelection AND ${MediaStore.Audio.Media.GENERATION_MODIFIED} > ?" to arrayOf(minGenerationExclusive.toString())
        } else {
            baseSelection to null
        }
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        val results = mutableListOf<ScanCandidate>()

        val queried = runCatching {
            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val durCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val yearCol = cursor.getColumnIndex(MediaStore.Audio.Media.YEAR)
                val trackCol = cursor.getColumnIndex(MediaStore.Audio.Media.TRACK)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                val albumArtistCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ARTIST)
                } else {
                    -1
                }
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val dataPath = if (dataCol >= 0) cursor.getString(dataCol) else null
                    val fileName = (if (nameCol >= 0) cursor.getString(nameCol) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: dataPath?.substringAfterLast('/')?.substringAfterLast('\\')
                        ?: continue

                    if (!AudioTagEditor.isSupportedAudioFile(fileName)) continue

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id,
                    )
                    val directFile = dataPath
                        ?.takeIf { it.isNotBlank() }
                        ?.let(::File)
                        ?.takeIf { it.exists() && it.isFile && it.canRead() }

                    val size = (if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L)
                        .takeIf { it > 0L }
                        ?: directFile?.length()
                        ?: 0L
                    val modifiedSeconds = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val modifiedAt = if (modifiedSeconds > 0L) {
                        modifiedSeconds * 1000L
                    } else {
                        directFile?.lastModified() ?: 0L
                    }

                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol) else null
                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol) else null
                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol) else null
                    val rawAlbumId = if (albumIdCol >= 0 && !cursor.isNull(albumIdCol)) cursor.getLong(albumIdCol).takeIf { it > 0L } else null
                    val rawAlbumArtist = if (albumArtistCol >= 0) cursor.getString(albumArtistCol) else null
                    val rawGenre = if (genreCol >= 0) cursor.getString(genreCol) else null
                    val rawYear = if (yearCol >= 0) cursor.getInt(yearCol).takeIf { it > 0 } else null
                    val rawTrack = if (trackCol >= 0) parseMediaStoreTrackNumber(cursor.getInt(trackCol)) else null
                    val rawDuration = if (durCol >= 0) cursor.getLong(durCol).coerceAtLeast(0L) else 0L
                    val mediaStoreRelDir = if (relPathCol >= 0) cursor.getString(relPathCol) else null

                    val relativePath = computeMediaStoreRelativePath(
                        mediaStoreRelDir = mediaStoreRelDir,
                        dataPath = dataPath,
                        album = cleanMediaStoreString(rawAlbum),
                        artist = cleanMediaStoreString(rawArtist),
                        fileName = fileName,
                    )

                    results.add(
                        ScanCandidate(
                            localUri = contentUri.toString(),
                            fileName = fileName,
                            relativePath = relativePath,
                            fileSize = size,
                            fileModifiedAt = modifiedAt,
                            directFile = directFile,
                            contentUri = contentUri,
                            fallbackMeta = MediaStoreFallbackMeta(
                                title = cleanMediaStoreString(rawTitle),
                                artist = cleanMediaStoreString(rawArtist),
                                album = cleanMediaStoreString(rawAlbum),
                                albumArtist = cleanMediaStoreString(rawAlbumArtist),
                                year = rawYear,
                                genre = cleanMediaStoreString(rawGenre),
                                trackNumber = rawTrack,
                                durationMs = rawDuration,
                                albumId = rawAlbumId,
                            ),
                        ),
                    )
                }
                true
            } ?: false
        }.getOrDefault(false)

        return if (queried) results else null
    }

    private fun queryLiveMediaStoreAudioUris(): Set<String>? {
        val selection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR ${MediaStore.Audio.Media.IS_AUDIOBOOK} != 0 OR ${MediaStore.Audio.Media.IS_PODCAST} != 0)"
        } else {
            "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR LOWER(${MediaStore.Audio.Media.DISPLAY_NAME}) LIKE '%.m4b')"
        }
        val uris = HashSet<String>(512)
        val ok = runCatching {
            appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID),
                selection,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    uris.add(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id).toString())
                }
                true
            } ?: false
        }.getOrDefault(false)
        return if (ok) uris else null
    }

    private fun buildMediaStoreLookupByNameAndSize(): Map<Pair<String, Long>, MediaStoreFallbackMeta> {
        val candidates = runCatching { discoverMediaStoreAudio() }.getOrNull().orEmpty()
        if (candidates.isEmpty()) return emptyMap()
        val map = HashMap<Pair<String, Long>, MediaStoreFallbackMeta>(candidates.size * 2)
        for (c in candidates) {
            val meta = c.fallbackMeta ?: continue
            if (c.fileSize > 0L && meta.title.isNotBlank() && meta.durationMs > 0L) {
                map.putIfAbsent(c.fileName.lowercase() to c.fileSize, meta)
            }
        }
        return map
    }

    // ---- Tag Reading, Hashing & Track Construction ----

    private fun buildTrackFromCandidate(
        candidate: ScanCandidate,
        now: Long,
        albumArtCache: ConcurrentHashMap<Long, String>,
    ): Track? {
        val contentHash = computeContentHash(candidate) ?: return null
        val msFallback = candidate.fallbackMeta

        // Turbo Fast-Path for Android MediaStore: Android's native media scanner already indexed
        // title, artist, album, duration & shared album artwork! Avoid opening 10,000 files with
        // jaudiotagger / MediaMetadataRetriever when MediaStore metadata is already populated.
        if (msFallback != null && msFallback.title.isNotBlank() && msFallback.durationMs > 0L) {
            val sharedAlbumArtPath = msFallback.albumId?.let { albumId ->
                resolveMediaStoreAlbumArt(albumId, candidate.contentUri, albumArtCache)
            }
            val resolvedRelativePath = candidate.relativePath.ifBlank {
                buildPortableRelativePath(msFallback.album, msFallback.artist, candidate.fileName)
            }
            return Track(
                id = UUID.randomUUID().toString(),
                contentHash = contentHash,
                relativePath = resolvedRelativePath,
                localUri = candidate.localUri,
                fileName = candidate.fileName,
                fileSize = candidate.fileSize,
                fileModifiedAt = candidate.fileModifiedAt,
                title = msFallback.title,
                artist = msFallback.artist.ifBlank { "Unknown Artist" },
                album = msFallback.album,
                albumArtist = msFallback.albumArtist,
                year = msFallback.year,
                genre = msFallback.genre,
                trackNumber = msFallback.trackNumber,
                durationMs = msFallback.durationMs,
                artworkPath = sharedAlbumArtPath,
                addedAt = now,
                updatedAt = now,
                isAvailableLocally = true,
                metadataVerified = false,
            )
        }

        val tags = readTagsForCandidate(candidate)

        val artworkPath = tags.artworkBytes
            ?.takeIf { it.isNotEmpty() }
            ?.let { bytes ->
                ArtworkCache.saveArtworkBytes(
                    cacheDir = artworkCacheDir,
                    bytes = bytes,
                    mimeType = tags.artworkMimeType ?: detectImageMimeType(bytes),
                )
            }

        val resolvedRelativePath = candidate.relativePath.ifBlank {
            buildPortableRelativePath(tags.album, tags.artist, candidate.fileName)
        }

        return Track(
            id = UUID.randomUUID().toString(),
            contentHash = contentHash,
            relativePath = resolvedRelativePath,
            localUri = candidate.localUri,
            fileName = candidate.fileName,
            fileSize = candidate.fileSize,
            fileModifiedAt = candidate.fileModifiedAt,
            title = tags.title,
            artist = tags.artist,
            album = tags.album,
            albumArtist = tags.albumArtist,
            year = tags.year,
            genre = tags.genre,
            trackNumber = tags.trackNumber,
            durationMs = tags.durationMs,
            artworkPath = artworkPath,
            addedAt = now,
            updatedAt = now,
            isAvailableLocally = true,
            metadataVerified = false,
            bpm = tags.bpm,
            musicalKey = tags.musicalKey,
        )
    }

    private fun resolveMediaStoreAlbumArt(
        albumId: Long,
        sampleTrackUri: Uri?,
        albumArtCache: ConcurrentHashMap<Long, String>,
    ): String? {
        albumArtCache[albumId]?.let { cached ->
            return cached.ifEmpty { null }
        }
        val albumArtUri = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId,
        )
        var savedPath = runCatching {
            appContext.contentResolver.openInputStream(albumArtUri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.isNotEmpty()) {
                    ArtworkCache.saveArtworkBytes(
                        cacheDir = artworkCacheDir,
                        bytes = bytes,
                        mimeType = detectImageMimeType(bytes),
                    )
                } else {
                    null
                }
            }
        }.getOrNull()

        if (savedPath == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && sampleTrackUri != null) {
            savedPath = runCatching {
                val bmp = appContext.contentResolver.loadThumbnail(sampleTrackUri, Size(320, 320), null)
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 85, baos)
                bmp.recycle()
                val bytes = baos.toByteArray()
                if (bytes.isNotEmpty()) {
                    ArtworkCache.saveArtworkBytes(artworkCacheDir, bytes, "image/jpeg")
                } else {
                    null
                }
            }.getOrNull()
        }

        albumArtCache[albumId] = savedPath.orEmpty()
        return savedPath
    }

    override suspend fun analyzeAudioFeatures(track: Track): ExtractedAudioFeatures? =
        withContext(Dispatchers.IO) {
            runCatching {
                val extractor = MediaExtractor()
                var codec: MediaCodec? = null
                try {
                    if (track.localUri.startsWith("content://", ignoreCase = true)) {
                        extractor.setDataSource(appContext, Uri.parse(track.localUri), null)
                    } else {
                        extractor.setDataSource(track.localUri)
                    }
                    var audioTrackIdx = -1
                    var audioFormat: MediaFormat? = null
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                        if (mime.startsWith("audio/")) {
                            audioTrackIdx = i
                            audioFormat = fmt
                            break
                        }
                    }
                    if (audioTrackIdx < 0 || audioFormat == null) return@runCatching null

                    extractor.selectTrack(audioTrackIdx)
                    if (track.durationMs > 45_000L) {
                        extractor.seekTo(15_000_000L, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                    }

                    val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return@runCatching null
                    val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    val channels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

                    codec = MediaCodec.createDecoderByType(mime)
                    codec.configure(audioFormat, null, null, 0)
                    codec.start()

                    val targetBytes = (sampleRate.toLong() * channels * 2L * 18L).coerceAtMost(6L * 1024L * 1024L).toInt()
                    val pcmOut = ByteArrayOutputStream(minOf(targetBytes, 2 * 1024 * 1024))
                    val bufferInfo = MediaCodec.BufferInfo()
                    var inputDone = false
                    var iterations = 0

                    while (pcmOut.size() < targetBytes && iterations < 1200) {
                        iterations++
                        if (!inputDone) {
                            val inIdx = codec.dequeueInputBuffer(10_000L)
                            if (inIdx >= 0) {
                                val inBuf = codec.getInputBuffer(inIdx)
                                val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                                if (sampleSize < 0) {
                                    codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                    inputDone = true
                                } else {
                                    codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                                    extractor.advance()
                                }
                            }
                        }
                        val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                        if (outIdx >= 0) {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                val chunk = ByteArray(bufferInfo.size)
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                outBuf.get(chunk)
                                val remaining = targetBytes - pcmOut.size()
                                pcmOut.write(chunk, 0, minOf(chunk.size, remaining))
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }

                    val pcmBytes = pcmOut.toByteArray()
                    if (pcmBytes.size < 4096) return@runCatching null
                    val mono = LocalAudioAnalyzer.decode16BitLeToMonoFloat(pcmBytes, channels)
                    LocalAudioAnalyzer.analyzePcm(mono, sampleRate)
                } finally {
                    runCatching { codec?.stop() }
                    runCatching { codec?.release() }
                    runCatching { extractor.release() }
                }
            }.getOrNull()
        }

    private fun computeContentHash(candidate: ScanCandidate): String? {
        candidate.directFile?.let { file ->
            if (file.exists() && file.canRead()) {
                return runCatching { AudioFileHasher.hashFile(file) }.getOrNull()
            }
        }

        val uri = candidate.contentUri ?: return null

        // Prefer a seekable ParcelFileDescriptor hash matching AudioFileHasher.hashFile byte-for-byte
        // so cross-device playlists between Desktop and Android auto-relink by contentHash.
        val fdHash = runCatching { hashSeekableContentUri(uri, candidate.fileSize) }.getOrNull()
        if (fdHash != null) return fdHash

        // Fallback to streaming hash when the provider does not expose a seekable file descriptor.
        return runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                AudioFileHasher.hashStream(stream, candidate.fileSize)
            }
        }.getOrNull()
    }

    private fun hashSeekableContentUri(uri: Uri, knownSize: Long): String? {
        val pfd = appContext.contentResolver.openFileDescriptor(uri, "r") ?: return null
        return pfd.use { descriptor ->
            val statSize = descriptor.statSize
            val size = if (statSize > 0L) statSize else knownSize
            if (size <= 0L) return@use null

            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(size.toString().toByteArray())

            FileInputStream(descriptor.fileDescriptor).use { fis ->
                if (size <= SAMPLE_CHUNK_BYTES * 3L) {
                    val buf = ByteArray(16384)
                    var read: Int
                    while (fis.read(buf).also { read = it } != -1) {
                        digest.update(buf, 0, read)
                    }
                } else {
                    val channel = fis.channel
                    val buf = ByteArray(SAMPLE_CHUNK_BYTES)

                    channel.position(0L)
                    val firstRead = readChunk(fis, buf)
                    if (firstRead > 0) digest.update(buf, 0, firstRead)

                    val midOffset = (size / 2L) - (SAMPLE_CHUNK_BYTES / 2L)
                    channel.position(midOffset.coerceAtLeast(0L))
                    val midRead = readChunk(fis, buf)
                    if (midRead > 0) digest.update(buf, 0, midRead)

                    val tailOffset = (size - SAMPLE_CHUNK_BYTES).coerceAtLeast(0L)
                    channel.position(tailOffset)
                    val tailRead = readChunk(fis, buf)
                    if (tailRead > 0) digest.update(buf, 0, tailRead)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    private fun readChunk(input: FileInputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val read = input.read(buf, total, buf.size - total)
            if (read == -1) break
            total += read
        }
        return total
    }

    private fun readTagsForCandidate(candidate: ScanCandidate): AudioTagSnapshot {
        val fallbackTitle = candidate.fileName.substringBeforeLast('.')
        val msFallback = candidate.fallbackMeta

        val directFile = candidate.directFile
        if (directFile != null && directFile.exists() && directFile.canRead()) {
            val tagSnapshot = AudioTagEditor.readTags(directFile)
            val missingUsefulTags = tagSnapshot.durationMs <= 0L ||
                (tagSnapshot.artist.equals("Unknown Artist", ignoreCase = true) && tagSnapshot.artworkBytes == null)
            if (missingUsefulTags) {
                readTagsWithRetriever(
                    directFile = directFile,
                    uri = candidate.contentUri,
                    fallbackTitle = fallbackTitle,
                    msFallback = msFallback,
                )?.let { retrieved ->
                    return tagSnapshot.copy(
                        title = if (tagSnapshot.title == fallbackTitle && retrieved.title.isNotBlank()) retrieved.title else tagSnapshot.title,
                        artist = if (tagSnapshot.artist.equals("Unknown Artist", ignoreCase = true) && retrieved.artist.isNotBlank()) retrieved.artist else tagSnapshot.artist,
                        album = tagSnapshot.album.ifBlank { retrieved.album },
                        albumArtist = tagSnapshot.albumArtist.ifBlank { retrieved.albumArtist },
                        year = tagSnapshot.year ?: retrieved.year,
                        genre = tagSnapshot.genre.ifBlank { retrieved.genre },
                        trackNumber = tagSnapshot.trackNumber ?: retrieved.trackNumber,
                        durationMs = tagSnapshot.durationMs.takeIf { it > 0L } ?: retrieved.durationMs,
                        artworkBytes = tagSnapshot.artworkBytes ?: retrieved.artworkBytes,
                        artworkMimeType = tagSnapshot.artworkMimeType ?: retrieved.artworkMimeType,
                    )
                }
            }
            val durationMs = if (tagSnapshot.durationMs > 0L) {
                tagSnapshot.durationMs
            } else {
                msFallback?.durationMs?.takeIf { it > 0L }
                    ?: candidate.contentUri?.let(::readDurationWithRetriever)
                    ?: 0L
            }
            return tagSnapshot.copy(durationMs = durationMs)
        }

        val uri = candidate.contentUri
        if (uri != null) {
            readTagsWithRetriever(
                directFile = null,
                uri = uri,
                fallbackTitle = fallbackTitle,
                msFallback = msFallback,
            )?.let { return it }
        }

        return AudioTagSnapshot(
            title = msFallback?.title?.ifBlank { null } ?: fallbackTitle,
            artist = msFallback?.artist?.ifBlank { null } ?: "Unknown Artist",
            album = msFallback?.album.orEmpty(),
            albumArtist = msFallback?.albumArtist.orEmpty(),
            year = msFallback?.year,
            genre = msFallback?.genre.orEmpty(),
            trackNumber = msFallback?.trackNumber,
            durationMs = msFallback?.durationMs ?: 0L,
            artworkBytes = null,
            artworkMimeType = null,
        )
    }

    private fun readTagsWithRetriever(
        directFile: File?,
        uri: Uri?,
        fallbackTitle: String,
        msFallback: MediaStoreFallbackMeta?,
    ): AudioTagSnapshot? {
        val retriever = MediaMetadataRetriever()
        return try {
            when {
                directFile != null -> retriever.setDataSource(directFile.absolutePath)
                uri != null -> retriever.setDataSource(appContext, uri)
                else -> return null
            }
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim().orEmpty()
                .ifBlank { msFallback?.title.orEmpty() }
                .ifBlank { fallbackTitle }
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim().orEmpty()
                .ifBlank { msFallback?.artist.orEmpty() }
                .ifBlank { "Unknown Artist" }
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim().orEmpty()
                .ifBlank { msFallback?.album.orEmpty() }
            val albumArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
                ?.trim().orEmpty()
                .ifBlank { msFallback?.albumArtist.orEmpty() }
            val year = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                ?.trim()?.take(4)?.toIntOrNull()
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)
                    ?.trim()?.take(4)?.toIntOrNull()
                ?: msFallback?.year
            val genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                ?.trim().orEmpty()
                .ifBlank { msFallback?.genre.orEmpty() }
            val trackNum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
                ?.trim()?.substringBefore('/')?.trim()?.toIntOrNull()
                ?: msFallback?.trackNumber
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.trim()?.toLongOrNull()?.coerceAtLeast(0L)
                ?.takeIf { it > 0L }
                ?: msFallback?.durationMs
                ?: 0L
            val artBytes = runCatching { retriever.embeddedPicture }.getOrNull()

            AudioTagSnapshot(
                title = title,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                year = year,
                genre = genre,
                trackNumber = trackNum,
                durationMs = durationMs,
                artworkBytes = artBytes,
                artworkMimeType = artBytes?.let(::detectImageMimeType),
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun readDurationWithRetriever(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    // ---- Path & Metadata Normalization Helpers ----

    private fun computeMediaStoreRelativePath(
        mediaStoreRelDir: String?,
        dataPath: String?,
        album: String,
        artist: String,
        fileName: String,
    ): String {
        val fromRelDir = mediaStoreRelDir
            ?.replace('\\', '/')
            ?.trim('/')
            ?.let(::stripCommonMusicPrefix)
            ?.takeIf { it.isNotBlank() }

        if (fromRelDir != null) {
            return normalizeRelativePath("$fromRelDir/$fileName")
        }

        val fromDataPath = dataPath
            ?.replace('\\', '/')
            ?.let { path ->
                val lower = path.lowercase()
                val markers = listOf("/music/", "/audio/", "/download/", "/downloads/")
                val idx = markers.firstNotNullOfOrNull { marker ->
                    val found = lower.indexOf(marker)
                    if (found >= 0) found + marker.length else null
                }
                when {
                    idx != null && idx < path.length -> path.substring(idx)
                    else -> {
                        val parent = File(path).parentFile?.name?.takeIf { it.isNotBlank() }
                        if (parent != null) "$parent/$fileName" else fileName
                    }
                }
            }
            ?.takeIf { it.isNotBlank() }

        if (fromDataPath != null) {
            return normalizeRelativePath(fromDataPath)
        }

        return buildPortableRelativePath(album, artist, fileName)
    }

    private fun buildPortableRelativePath(album: String, artist: String, fileName: String): String {
        val folder = album.ifBlank { artist.takeUnless { it.equals("Unknown Artist", ignoreCase = true) }.orEmpty() }
            .replace('\\', '/')
            .trim('/')
        return if (folder.isNotBlank()) {
            normalizeRelativePath("$folder/$fileName")
        } else {
            normalizeRelativePath(fileName)
        }
    }

    private fun stripCommonMusicPrefix(dir: String): String {
        val lower = dir.lowercase()
        return when {
            lower == "music" || lower == "audio" -> ""
            lower.startsWith("music/") -> dir.substring("music/".length)
            lower.startsWith("audio/") -> dir.substring("audio/".length)
            else -> dir
        }
    }

    private fun normalizeRelativePath(raw: String): String {
        return raw.replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." }
            .joinToString("/")
    }

    private fun cleanMediaStoreString(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.equals("<unknown>", ignoreCase = true)) "" else trimmed
    }

    private fun parseMediaStoreTrackNumber(raw: Int): Int? {
        if (raw <= 0) return null
        val normalized = if (raw >= 1000) raw % 1000 else raw
        return normalized.takeIf { it > 0 }
    }

    private fun detectImageMimeType(bytes: ByteArray): String {
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) {
            return "image/png"
        }
        if (bytes.size >= 12 &&
            bytes[0] == 0x52.toByte() &&
            bytes[1] == 0x49.toByte() &&
            bytes[2] == 0x46.toByte() &&
            bytes[3] == 0x46.toByte() &&
            bytes[8] == 0x57.toByte() &&
            bytes[9] == 0x45.toByte() &&
            bytes[10] == 0x42.toByte() &&
            bytes[11] == 0x50.toByte()
        ) {
            return "image/webp"
        }
        return "image/jpeg"
    }

    private data class ScanCandidate(
        val localUri: String,
        val fileName: String,
        val relativePath: String,
        val fileSize: Long,
        val fileModifiedAt: Long,
        val directFile: File?,
        val contentUri: Uri?,
        val fallbackMeta: MediaStoreFallbackMeta? = null,
    )

    private data class MediaStoreFallbackMeta(
        val title: String,
        val artist: String,
        val album: String,
        val albumArtist: String,
        val year: Int?,
        val genre: String,
        val trackNumber: Int?,
        val durationMs: Long,
        val albumId: Long? = null,
    )

    companion object {
        const val MEDIA_STORE_AUDIO_ROOT = "media_store://audio"
        private const val SAMPLE_CHUNK_BYTES = 128 * 1024
        private const val SCAN_WORKERS = 6
        private const val BATCH_SIZE = 80
        private const val PROGRESS_THROTTLE_MS = 100L
    }
}
