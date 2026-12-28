package com.rgplayer.desktop.library

import com.rgplayer.shared.library.ArtworkCache
import com.rgplayer.shared.library.AudioFileHasher
import com.rgplayer.shared.library.AudioTagEditor
import com.rgplayer.shared.library.PlatformLibraryBridge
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
import java.util.UUID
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

        suspend fun recordTrack(track: Track) {
            var toFlush: List<Track>? = null
            batchMutex.withLock {
                allTracks.add(track)
                if (onBatchScanned != null) {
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
                            runCatching {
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
                                Track(
                                    id = UUID.randomUUID().toString(),
                                    contentHash = contentHash,
                                    relativePath = relativePath,
                                    localUri = absPath,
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
                            }.getOrNull()
                        }

                        if (track != null) {
                            recordTrack(track)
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

    override suspend fun writeTagsToLocalFile(
        track: Track,
        patch: MetadataPatch,
    ): Result<String> = withContext(Dispatchers.IO) {
        val file = resolveFile(track.localUri)
        AudioTagEditor.writeTags(file, patch).map {
            AudioFileHasher.hashFile(file)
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
            if (file.exists() && file.isFile && file.length() > 0L) file.readBytes() else null
        }
    }

    override suspend fun writeSyncFolderFile(
        folderUri: String,
        fileName: String,
        bytes: ByteArray,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = resolveFile(folderUri)
            if (!dir.exists() && !dir.mkdirs()) {
                throw java.io.IOException("Cannot access or create sync folder: ${dir.absolutePath}")
            }
            val target = File(dir, fileName)
            val tmp = File(dir, "$fileName.tmp")
            tmp.writeBytes(bytes)
            if (target.exists() && !target.delete()) {
                // Fallback direct overwrite when cloud sync client holds a brief handle
                target.writeBytes(bytes)
                tmp.delete()
            } else if (!tmp.renameTo(target)) {
                target.writeBytes(bytes)
                tmp.delete()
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
