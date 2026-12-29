package com.rgplayer.desktop.library

import com.rgplayer.shared.library.ArtworkCache
import com.rgplayer.shared.library.AudioFileHasher
import com.rgplayer.shared.library.AudioTagEditor
import com.rgplayer.shared.library.FileTagWriteResult
import com.rgplayer.shared.library.LibraryDeltaEvent
import com.rgplayer.shared.library.PlatformLibraryBridge
import com.rgplayer.shared.metadata.AudioFileNamer
import com.rgplayer.shared.model.MetadataPatch
import com.rgplayer.shared.model.ScanProgress
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.recommendation.ExtractedAudioFeatures
import com.rgplayer.shared.recommendation.LocalAudioAnalyzer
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.nio.file.ClosedWatchServiceException
import java.nio.file.FileSystems
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchKey
import java.nio.file.attribute.BasicFileAttributes
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem

/**
 * Windows / macOS / Linux desktop implementation of [PlatformLibraryBridge].
 * Recursively discovers local audio files, fingerprints content with [AudioFileHasher],
 * extracts embedded tags and cover art via [AudioTagEditor], and normalizes relative paths
 * using forward slashes so libraries stay consistent across desktop and Android.
 */
class DesktopLibraryBridge : PlatformLibraryBridge {

    override val appDataDir: File = resolveAppDataDir().apply { mkdirs() }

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

        val discovered = ArrayList<Pair<File, File>>()
        val seenCanonicalPaths = HashSet<String>()

        for (rawRoot in roots) {
            currentCoroutineContext().ensureActive()
            val rootFile = resolveFile(rawRoot)
            if (!rootFile.exists() || !rootFile.canRead()) {
                onRootInaccessible?.invoke(rawRoot)
                continue
            }

            if (rootFile.isFile) {
                if (AudioTagEditor.isSupportedAudioFile(rootFile.name)) {
                    val canonical = runCatching { rootFile.canonicalPath }.getOrDefault(rootFile.absolutePath)
                    if (seenCanonicalPaths.add(canonical)) {
                        discovered.add((rootFile.parentFile ?: rootFile) to rootFile)
                    }
                }
            } else if (rootFile.isDirectory) {
                if (rootFile.listFiles() == null) {
                    onRootInaccessible?.invoke(rawRoot)
                    continue
                }
                rootFile.walkTopDown()
                    .onEnter { dir -> !dir.isHidden && !dir.name.startsWith(".") }
                    .forEach { file ->
                        if (file.isFile && AudioTagEditor.isSupportedAudioFile(file.name)) {
                            val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                            if (seenCanonicalPaths.add(canonical)) {
                                discovered.add(rootFile to file)
                            }
                        }
                    }
            }
        }

        val totalFiles = discovered.size
        onProgress(
            ScanProgress(
                isScanning = true,
                scannedFiles = 0,
                totalFiles = totalFiles,
                currentFile = "",
            ),
        )

        // Incremental index: reuse unchanged files without re-hashing or re-parsing tags
        val existingByUri = HashMap<String, Track>(existingTracks.size * 2)
        val existingByRelPath = HashMap<String, Track>(existingTracks.size * 2)
        for (track in existingTracks) {
            if (track.localUri.isNotBlank()) existingByUri[track.localUri] = track
            if (track.relativePath.isNotBlank()) existingByRelPath[track.relativePath.lowercase()] = track
        }

        val workers = Runtime.getRuntime().availableProcessors().coerceIn(4, 8)
        val semaphore = Semaphore(workers)
        val batchMutex = Mutex()
        val pendingBatch = ArrayList<Track>(BATCH_SIZE)
        val allTracks = ArrayList<Track>(totalFiles)
        val scannedCounter = AtomicInteger(0)
        val lastProgressEmitMs = AtomicLong(0L)

        suspend fun recordTrack(track: Track, isUnchangedCacheHit: Boolean) {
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
            discovered.map { (rootDir, file) ->
                async(Dispatchers.IO) {
                    semaphore.withPermit {
                        currentCoroutineContext().ensureActive()
                        val absPath = file.absolutePath
                        val relativePath = normalizeRelativePath(rootDir, file)
                        val fileSize = file.length()
                        val fileMod = file.lastModified()

                        val cached = existingByUri[absPath] ?: existingByRelPath[relativePath.lowercase()]
                        val isUnchanged = cached != null &&
                            cached.isAvailableLocally &&
                            cached.localUri == absPath &&
                            cached.relativePath == relativePath &&
                            fileSize > 0L &&
                            cached.fileSize == fileSize &&
                            cached.fileModifiedAt == fileMod &&
                            cached.contentHash.isNotBlank()

                        val track = if (
                            cached != null &&
                            fileSize > 0L &&
                            cached.fileSize == fileSize &&
                            cached.fileModifiedAt == fileMod &&
                            cached.contentHash.isNotBlank()
                        ) {
                            cached.copy(
                                localUri = absPath,
                                relativePath = relativePath,
                                fileName = file.name,
                                isAvailableLocally = true,
                            )
                        } else {
                            runCatching { buildTrackFromFile(rootDir, file, relativePath, fileSize, fileMod) }.getOrNull()
                        }

                        if (track != null) {
                            recordTrack(track, isUnchangedCacheHit = isUnchanged)
                        }

                        val done = scannedCounter.incrementAndGet()
                        val nowMs = System.currentTimeMillis()
                        val prevEmit = lastProgressEmitMs.get()
                        if (done == 1 || done == totalFiles || (nowMs - prevEmit >= PROGRESS_THROTTLE_MS && lastProgressEmitMs.compareAndSet(prevEmit, nowMs))) {
                            onProgress(
                                ScanProgress(
                                    isScanning = true,
                                    scannedFiles = done,
                                    totalFiles = totalFiles,
                                    currentFile = file.name,
                                ),
                            )
                        }
                    }
                }
            }.awaitAll()
        }

        // Flush final remaining progressive batch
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
                scannedFiles = totalFiles,
                totalFiles = totalFiles,
                currentFile = "",
            ),
        )

        allTracks
    }

    override fun startLibraryWatcher(
        roots: List<String>,
        onDelta: (LibraryDeltaEvent) -> Unit,
    ): () -> Unit {
        val rootDirs = roots
            .map(::resolveFile)
            .filter { it.exists() && it.isDirectory && it.canRead() }
        if (rootDirs.isEmpty()) return { }

        val watchService = runCatching { FileSystems.getDefault().newWatchService() }.getOrNull() ?: return { }
        val keyToDir = ConcurrentHashMap<WatchKey, Path>()
        val stopped = AtomicBoolean(false)

        fun registerDir(dir: Path) {
            val file = dir.toFile()
            if (file.isHidden || file.name.startsWith(".")) return
            runCatching {
                val key = dir.register(
                    watchService,
                    StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.ENTRY_MODIFY,
                    StandardWatchEventKinds.ENTRY_DELETE,
                )
                keyToDir[key] = dir
            }
        }

        fun registerTree(start: Path) {
            runCatching {
                Files.walkFileTree(
                    start,
                    object : SimpleFileVisitor<Path>() {
                        override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                            val name = dir.fileName?.toString().orEmpty()
                            if (dir != start && (name.startsWith(".") || dir.toFile().isHidden)) {
                                return FileVisitResult.SKIP_SUBTREE
                            }
                            registerDir(dir)
                            return FileVisitResult.CONTINUE
                        }
                    },
                )
            }
        }

        rootDirs.forEach { registerTree(it.toPath()) }

        val worker = Thread({
            while (!stopped.get()) {
                val key = try {
                    watchService.take()
                } catch (_: ClosedWatchServiceException) {
                    break
                } catch (_: InterruptedException) {
                    break
                } catch (_: Throwable) {
                    break
                }

                val dir = keyToDir[key]
                if (dir == null) {
                    key.reset()
                    continue
                }

                val changedFiles = LinkedHashSet<String>()
                var needsFullDiff = false

                for (event in key.pollEvents()) {
                    val kind = event.kind()
                    if (kind == StandardWatchEventKinds.OVERFLOW) {
                        needsFullDiff = true
                        continue
                    }
                    val relName = (event.context() as? Path) ?: continue
                    val child = dir.resolve(relName)
                    val fileName = child.fileName?.toString().orEmpty()
                    if (fileName.startsWith(".")) continue

                    when (kind) {
                        StandardWatchEventKinds.ENTRY_CREATE -> {
                            if (Files.isDirectory(child)) {
                                registerTree(child)
                                needsFullDiff = true
                            } else if (AudioTagEditor.isSupportedAudioFile(fileName)) {
                                changedFiles.add(child.toAbsolutePath().toString())
                            }
                        }
                        StandardWatchEventKinds.ENTRY_MODIFY -> {
                            if (!Files.isDirectory(child) && AudioTagEditor.isSupportedAudioFile(fileName)) {
                                changedFiles.add(child.toAbsolutePath().toString())
                            }
                        }
                        StandardWatchEventKinds.ENTRY_DELETE -> {
                            // Could be a deleted audio file or a deleted/renamed album folder
                            if (AudioTagEditor.isSupportedAudioFile(fileName) || !fileName.contains('.')) {
                                needsFullDiff = true
                            }
                        }
                    }
                }

                if (!key.reset()) {
                    keyToDir.remove(key)
                    needsFullDiff = true
                }

                if (needsFullDiff || changedFiles.isNotEmpty()) {
                    runCatching {
                        onDelta(
                            LibraryDeltaEvent(
                                changedPaths = changedFiles,
                                requiresFullDiff = needsFullDiff,
                            ),
                        )
                    }
                }
            }
        }, "rgplayer-fs-watcher").apply {
            isDaemon = true
            start()
        }

        return {
            if (stopped.compareAndSet(false, true)) {
                runCatching { watchService.close() }
                runCatching { worker.interrupt() }
            }
        }
    }

    override suspend fun scanDeltaFiles(
        filePaths: Set<String>,
        roots: List<String>,
        existingTracks: List<Track>,
    ): List<Track> = withContext(Dispatchers.IO) {
        if (filePaths.isEmpty()) return@withContext emptyList()
        val rootDirs = roots.map(::resolveFile).filter { it.exists() && it.isDirectory }
        val existingByUri = existingTracks.associateBy { it.localUri }
        val results = ArrayList<Track>(filePaths.size)

        for (rawPath in filePaths) {
            currentCoroutineContext().ensureActive()
            val file = resolveFile(rawPath)
            if (!file.exists() || !file.isFile || !file.canRead()) continue
            if (!AudioTagEditor.isSupportedAudioFile(file.name)) continue
            val fileSize = file.length()
            if (fileSize <= 0L) continue
            val fileMod = file.lastModified()
            val absPath = file.absolutePath

            val existing = existingByUri[absPath]
            if (
                existing != null &&
                existing.isAvailableLocally &&
                existing.fileSize == fileSize &&
                existing.fileModifiedAt == fileMod &&
                existing.contentHash.isNotBlank()
            ) {
                continue
            }

            val canonicalAbs = runCatching { file.canonicalPath }.getOrDefault(absPath)
            val matchedRoot = rootDirs.firstOrNull { root ->
                val rootCanon = runCatching { root.canonicalPath }.getOrDefault(root.absolutePath)
                canonicalAbs.startsWith(rootCanon, ignoreCase = true)
            } ?: file.parentFile ?: file

            val relativePath = normalizeRelativePath(matchedRoot, file)
            runCatching { buildTrackFromFile(matchedRoot, file, relativePath, fileSize, fileMod) }
                .getOrNull()
                ?.let(results::add)
        }
        results
    }

    private fun buildTrackFromFile(
        rootDir: File,
        file: File,
        relativePath: String,
        fileSize: Long,
        fileMod: Long,
    ): Track {
        val contentHash = AudioFileHasher.hashFile(file)
        val rawTags = AudioTagEditor.readTags(file)
        val resolvedDurationMs = if (rawTags.durationMs > 0L) {
            rawTags.durationMs
        } else {
            probeDurationWithFfprobe(file)
        }
        val tags = rawTags.copy(durationMs = resolvedDurationMs)
        val artworkPath = tags.artworkBytes
            ?.takeIf { it.isNotEmpty() }
            ?.let { bytes ->
                ArtworkCache.saveArtworkBytes(artworkCacheDir, bytes, tags.artworkMimeType)
            }
        val timestamp = System.currentTimeMillis()
        return Track(
            id = UUID.randomUUID().toString(),
            contentHash = contentHash,
            relativePath = relativePath.ifBlank { normalizeRelativePath(rootDir, file) },
            localUri = file.absolutePath,
            fileName = file.name,
            fileSize = fileSize,
            fileModifiedAt = fileMod,
            title = tags.title,
            artist = tags.artist,
            album = tags.album,
            albumArtist = tags.albumArtist,
            year = tags.year,
            genre = tags.genre,
            trackNumber = tags.trackNumber,
            durationMs = tags.durationMs,
            artworkPath = artworkPath,
            addedAt = timestamp,
            updatedAt = timestamp,
            isAvailableLocally = true,
            metadataVerified = false,
            bpm = tags.bpm,
            musicalKey = tags.musicalKey,
        )
    }

    override suspend fun writeTagsToLocalFile(
        track: Track,
        patch: MetadataPatch,
    ): Result<FileTagWriteResult> = withContext(Dispatchers.IO) {
        val file = resolveFile(track.localUri)
        AudioTagEditor.writeTags(file, patch).map {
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
            val newHash = AudioFileHasher.hashFile(activeFile)
            val newRelPath = if (didRename) {
                AudioFileNamer.replaceRelativePathFileName(track.relativePath, activeFile.name)
            } else {
                null
            }
            FileTagWriteResult(
                contentHash = newHash,
                newLocalUri = if (didRename) activeFile.absolutePath else null,
                newFileName = if (didRename) activeFile.name else null,
                newRelativePath = newRelPath,
                newFileSize = activeFile.length().takeIf { it > 0L },
                newFileModifiedAt = activeFile.lastModified().takeIf { it > 0L },
                renamed = didRename,
            )
        }
    }

    override suspend fun readSyncFolderFile(
        folderUri: String,
        fileName: String,
    ): Result<ByteArray?> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = resolveFile(folderUri)
            if (!dir.exists() || !dir.isDirectory) {
                throw java.io.IOException("Sync folder is not accessible: ${dir.absolutePath}")
            }
            val file = File(dir, fileName)
            if (!file.exists()) return@runCatching null
            if (!file.isFile || !file.canRead()) {
                throw java.io.IOException("Existing sync file is not readable: ${file.absolutePath}")
            }
            if (file.length() == 0L) null else file.readBytes()
        }
    }

    override suspend fun writeSyncFolderFile(
        folderUri: String,
        fileName: String,
        bytes: ByteArray,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(bytes.isNotEmpty()) { "Refusing to write empty sync archive" }
            val dir = resolveFile(folderUri)
            if (!dir.exists() && !dir.mkdirs()) {
                throw java.io.IOException("Cannot access or create sync folder: ${dir.absolutePath}")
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
            Unit
        }
    }

    override suspend fun analyzeAudioFeatures(track: Track): ExtractedAudioFeatures? =
        withContext(Dispatchers.IO) {
            val file = resolveFile(track.localUri)
            if (!file.exists() || !file.isFile) return@withContext null
            val ext = file.extension.lowercase()
            if (ext in setOf("m4a", "m4b", "mp4", "aac", "opus", "wma", "webm", "mka")) {
                return@withContext analyzeWithFfmpeg(file, track.durationMs)
            }
            analyzeWithAudioSystem(file, track.durationMs) ?: analyzeWithFfmpeg(file, track.durationMs)
        }

    private fun analyzeWithAudioSystem(file: File, durationMs: Long): ExtractedAudioFeatures? =
        runCatching {
            AudioSystem.getAudioInputStream(file).use { rawStream ->
                val base = rawStream.format
                val sampleRate = if (base.sampleRate > 0f) base.sampleRate else 44100f
                val channels = if (base.channels > 0) base.channels else 2
                val pcmFormat = AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    sampleRate,
                    16,
                    channels,
                    channels * 2,
                    sampleRate,
                    false,
                )
                AudioSystem.getAudioInputStream(pcmFormat, rawStream).use { pcmStream ->
                    val bytesPerSec = (sampleRate * channels * 2).toLong()
                    if (durationMs > 45_000L) {
                        var toSkip = bytesPerSec * 20L
                        val skipBuf = ByteArray(16384)
                        while (toSkip > 0L) {
                            val r = pcmStream.read(skipBuf, 0, minOf(skipBuf.size.toLong(), toSkip).toInt())
                            if (r <= 0) break
                            toSkip -= r
                        }
                    }
                    val targetBytes = (bytesPerSec * 22L).coerceAtMost(8L * 1024L * 1024L).toInt()
                    val out = ByteArrayOutputStream(minOf(targetBytes, 2 * 1024 * 1024))
                    val buf = ByteArray(16384)
                    while (out.size() < targetBytes) {
                        val r = pcmStream.read(buf, 0, minOf(buf.size, targetBytes - out.size()))
                        if (r <= 0) break
                        out.write(buf, 0, r)
                    }
                    val pcm = out.toByteArray()
                    if (pcm.size < 4096) return@runCatching null
                    val mono = LocalAudioAnalyzer.decode16BitLeToMonoFloat(pcm, channels)
                    LocalAudioAnalyzer.analyzePcm(mono, sampleRate.toInt())
                }
            }
        }.getOrNull()

    private fun analyzeWithFfmpeg(file: File, durationMs: Long): ExtractedAudioFeatures? =
        runCatching {
            val cmd = mutableListOf("ffmpeg", "-v", "error", "-nostdin")
            if (durationMs > 45_000L) {
                cmd += listOf("-ss", "20")
            }
            cmd += listOf(
                "-t", "22",
                "-i", file.absolutePath,
                "-vn",
                "-f", "s16le",
                "-acodec", "pcm_s16le",
                "-ar", "22050",
                "-ac", "1",
                "pipe:1",
            )
            val proc = ProcessBuilder(cmd).redirectErrorStream(false).start()
            try {
                val pcm = proc.inputStream.readBytes()
                if (pcm.size < 4096) return@runCatching null
                val mono = LocalAudioAnalyzer.decode16BitLeToMonoFloat(pcm, channels = 1)
                LocalAudioAnalyzer.analyzePcm(mono, 22050)
            } finally {
                runCatching { proc.destroyForcibly() }
            }
        }.getOrNull()

    private fun normalizeRelativePath(rootDir: File, file: File): String {
        val relative = runCatching {
            file.relativeTo(rootDir).path
        }.getOrElse {
            file.name
        }
        return relative
            .replace('\\', '/')
            .trimStart('/')
            .ifBlank { file.name }
    }

    private fun probeDurationWithFfprobe(file: File): Long {
        val ffprobeDuration = runCatching {
            val process = ProcessBuilder(
                "ffprobe",
                "-v", "error",
                "-show_entries", "format=duration",
                "-of", "default=noprint_wrappers=1:nokey=1",
                file.absolutePath,
            ).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val exit = process.waitFor()
            if (exit == 0) {
                output.lineSequence().firstOrNull()?.toDoubleOrNull()?.let { (it * 1000.0).toLong() } ?: 0L
            } else {
                0L
            }
        }.getOrDefault(0L)
        if (ffprobeDuration > 0L) return ffprobeDuration

        val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
        if (!isMac) return 0L
        return runCatching {
            val process = ProcessBuilder("/usr/bin/afinfo", file.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor()
            val match = Regex("""estimated duration:\s*([0-9.]+)\s*sec""", RegexOption.IGNORE_CASE).find(output)
            match?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { (it * 1000.0).toLong() } ?: 0L
        }.getOrDefault(0L)
    }

    private fun resolveFile(pathOrUri: String): File {
        if (pathOrUri.startsWith("file:", ignoreCase = true)) {
            return runCatching { File(URI(pathOrUri)) }.getOrElse { File(pathOrUri) }
        }
        return File(pathOrUri)
    }

    companion object {
        private const val PROGRESS_THROTTLE_MS = 80L
        private const val BATCH_SIZE = 80

        private fun resolveAppDataDir(): File {
            val osName = System.getProperty("os.name").orEmpty().lowercase()
            val userHome = System.getProperty("user.home").orEmpty()
            return when {
                osName.contains("win") -> {
                    val appData = System.getenv("APPDATA")?.takeIf { it.isNotBlank() }
                    if (appData != null) {
                        File(appData, "RG Player")
                    } else {
                        File(userHome, "AppData/Roaming/RG Player")
                    }
                }
                osName.contains("mac") -> {
                    File(userHome, "Library/Application Support/RG Player")
                }
                else -> {
                    val xdgDataHome = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
                    if (xdgDataHome != null) {
                        File(xdgDataHome, "RG Player")
                    } else {
                        File(userHome, ".local/share/RG Player")
                    }
                }
            }
        }
    }
}
