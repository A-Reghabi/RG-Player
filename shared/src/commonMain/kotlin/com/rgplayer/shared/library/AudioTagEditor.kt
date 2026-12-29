package com.rgplayer.shared.library

import com.rgplayer.shared.model.MetadataPatch
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.audio.mp4.Mp4FileReader
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.StandardArtwork
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.logging.Level
import java.util.logging.Logger

data class AudioTagSnapshot(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val year: Int?,
    val genre: String,
    val trackNumber: Int?,
    val durationMs: Long,
    val artworkBytes: ByteArray?,
    val artworkMimeType: String?,
    val bpm: Float? = null,
    val musicalKey: String? = null,
)

object AudioFileHasher {
    private const val SAMPLE_CHUNK_BYTES = 128 * 1024 // 128 KiB head + middle + tail for fast stable hashing

    /**
     * Computes a fast, deterministic content fingerprint for an audio file based on size + sampled
     * head/middle/tail bytes. Identical files copied between Windows, Android, and macOS always
     * produce the exact same hash so playlists auto-relink with zero duplication.
     */
    fun hashFile(file: File): String {
        val size = file.length()
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(size.toString().toByteArray())
        RandomAccessFile(file, "r").use { raf ->
            if (size <= SAMPLE_CHUNK_BYTES * 3L) {
                val buf = ByteArray(16384)
                var read: Int
                while (raf.read(buf).also { read = it } != -1) {
                    digest.update(buf, 0, read)
                }
            } else {
                val buf = ByteArray(SAMPLE_CHUNK_BYTES)

                raf.seek(0L)
                val firstRead = readFullyUpTo(raf, buf)
                if (firstRead > 0) digest.update(buf, 0, firstRead)

                val midOffset = ((size / 2L) - (SAMPLE_CHUNK_BYTES / 2L)).coerceAtLeast(0L)
                raf.seek(midOffset)
                val midRead = readFullyUpTo(raf, buf)
                if (midRead > 0) digest.update(buf, 0, midRead)

                val tailOffset = (size - SAMPLE_CHUNK_BYTES).coerceAtLeast(0L)
                raf.seek(tailOffset)
                val tailRead = readFullyUpTo(raf, buf)
                if (tailRead > 0) digest.update(buf, 0, tailRead)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readFullyUpTo(raf: RandomAccessFile, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val read = raf.read(buf, total, buf.size - total)
            if (read == -1) break
            total += read
        }
        return total
    }

    /**
     * Computes the exact same size + head/middle/tail SHA-256 fingerprint as [hashFile] from a
     * sequential [InputStream] (including non-seekable Android content providers and streams that
     * perform short reads).
     */
    fun hashStream(stream: InputStream, knownSize: Long): String {
        if (knownSize <= 0L) {
            val tmp = File.createTempFile("rgplayer_hash_", ".bin")
            return try {
                tmp.outputStream().use { out -> stream.copyTo(out) }
                hashFile(tmp)
            } finally {
                runCatching { tmp.delete() }
            }
        }

        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(knownSize.toString().toByteArray())

        if (knownSize <= SAMPLE_CHUNK_BYTES * 3L) {
            val buf = ByteArray(16384)
            var remaining = knownSize
            while (remaining > 0L) {
                val toRead = minOf(buf.size.toLong(), remaining).toInt()
                val read = stream.read(buf, 0, toRead)
                if (read == -1) break
                if (read > 0) {
                    digest.update(buf, 0, read)
                    remaining -= read
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        val chunkBuf = ByteArray(SAMPLE_CHUNK_BYTES)
        var cursor = 0L

        // 1. Head [0 .. SAMPLE_CHUNK_BYTES)
        val firstRead = readStreamExact(stream, chunkBuf, SAMPLE_CHUNK_BYTES)
        if (firstRead > 0) {
            digest.update(chunkBuf, 0, firstRead)
            cursor += firstRead
        }

        // 2. Middle [midOffset .. midOffset + SAMPLE_CHUNK_BYTES)
        val midOffset = ((knownSize / 2L) - (SAMPLE_CHUNK_BYTES / 2L)).coerceAtLeast(cursor)
        val skippedToMid = skipStreamExact(stream, midOffset - cursor)
        cursor += skippedToMid
        val midRead = readStreamExact(stream, chunkBuf, SAMPLE_CHUNK_BYTES)
        if (midRead > 0) {
            digest.update(chunkBuf, 0, midRead)
            cursor += midRead
        }

        // 3. Tail [tailOffset .. knownSize)
        val tailOffset = (knownSize - SAMPLE_CHUNK_BYTES).coerceAtLeast(cursor)
        val skippedToTail = skipStreamExact(stream, tailOffset - cursor)
        cursor += skippedToTail
        val tailToRead = (knownSize - cursor).coerceIn(0L, SAMPLE_CHUNK_BYTES.toLong()).toInt()
        val tailRead = readStreamExact(stream, chunkBuf, tailToRead)
        if (tailRead > 0) {
            digest.update(chunkBuf, 0, tailRead)
        }

        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun readStreamExact(stream: InputStream, buf: ByteArray, count: Int): Int {
        var total = 0
        while (total < count) {
            val read = stream.read(buf, total, count - total)
            if (read == -1) break
            if (read > 0) total += read
        }
        return total
    }

    private fun skipStreamExact(stream: InputStream, bytesToSkip: Long): Long {
        if (bytesToSkip <= 0L) return 0L
        var remaining = bytesToSkip
        val discard = ByteArray(16384)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = stream.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                if (read == -1) break
                if (read > 0) remaining -= read
            }
        }
        return bytesToSkip - remaining
    }
}

object AudioTagEditor {
    val SUPPORTED_EXTENSIONS = setOf(
        "mp3", "flac", "m4a", "m4b", "mp4", "aac",
        "ogg", "oga", "opus", "wav", "wma", "aiff", "mka", "webm",
    )

    init {
        // Silence jaudiotagger's noisy java.util.logging output
        Logger.getLogger("org.jaudiotagger").level = Level.OFF
    }

    fun isSupportedAudioFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_EXTENSIONS
    }

    private fun readAudioFile(file: File) = runCatching {
        AudioFileIO.read(file)
    }.getOrElse { primaryError ->
        if (file.extension.lowercase() in setOf("m4b", "m4a", "mp4")) {
            Mp4FileReader().read(file)
        } else {
            throw primaryError
        }
    }

    fun readTags(file: File): AudioTagSnapshot {
        val fallbackTitle = file.nameWithoutExtension
        return runCatching {
            val audioFile = readAudioFile(file)
            val tag = audioFile.tag
            val durationMs = (audioFile.audioHeader?.trackLength ?: 0) * 1000L
            val title = tag?.getFirst(FieldKey.TITLE)?.trim().orEmpty().ifBlank { fallbackTitle }
            val artist = tag?.getFirst(FieldKey.ARTIST)?.trim().orEmpty().ifBlank { "Unknown Artist" }
            val album = tag?.getFirst(FieldKey.ALBUM)?.trim().orEmpty()
            val albumArtist = tag?.getFirst(FieldKey.ALBUM_ARTIST)?.trim().orEmpty()
            val year = tag?.getFirst(FieldKey.YEAR)?.trim()?.take(4)?.toIntOrNull()
            val genre = tag?.getFirst(FieldKey.GENRE)?.trim().orEmpty()
            val trackNum = tag?.getFirst(FieldKey.TRACK)?.trim()?.substringBefore('/')?.toIntOrNull()
            val bpm = tag?.getFirst(FieldKey.BPM)?.trim()?.toFloatOrNull()?.takeIf { it in 40f..240f }
            val musicalKey = tag?.getFirst(FieldKey.KEY)?.trim()?.takeIf { it.isNotBlank() }
            val art = tag?.firstArtwork
            AudioTagSnapshot(
                title = title,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                year = year,
                genre = genre,
                trackNumber = trackNum,
                durationMs = durationMs,
                artworkBytes = art?.binaryData,
                artworkMimeType = art?.mimeType,
                bpm = bpm,
                musicalKey = musicalKey,
            )
        }.getOrElse {
            AudioTagSnapshot(
                title = fallbackTitle,
                artist = "Unknown Artist",
                album = "",
                albumArtist = "",
                year = null,
                genre = "",
                trackNumber = null,
                durationMs = 0L,
                artworkBytes = null,
                artworkMimeType = null,
            )
        }
    }

    /**
     * Safely writes user-approved metadata and artwork into the actual audio file (ID3v2 / FLAC Vorbis / MP4).
     * Creates a temporary backup before committing so unique/rare files cannot be corrupted on failure.
     */
    fun writeTags(file: File, patch: MetadataPatch): Result<Unit> = runCatching {
        require(file.exists() && file.canWrite()) { "Audio file is not writable: ${file.absolutePath}" }
        val backup = File(file.parentFile, ".${file.name}.rgplayer.bak")
        file.copyTo(backup, overwrite = true)
        try {
            val audioFile = AudioFileIO.read(file)
            val tag = audioFile.tagOrCreateAndSetDefault

            patch.title?.takeIf { it.isNotBlank() }?.let { tag.setField(FieldKey.TITLE, it) }
            patch.artist?.takeIf { it.isNotBlank() }?.let { tag.setField(FieldKey.ARTIST, it) }
            patch.album?.let { tag.setField(FieldKey.ALBUM, it) }
            patch.albumArtist?.let { tag.setField(FieldKey.ALBUM_ARTIST, it) }
            patch.year?.let { tag.setField(FieldKey.YEAR, it.toString()) }
            patch.genre?.let { tag.setField(FieldKey.GENRE, it) }
            patch.trackNumber?.let { tag.setField(FieldKey.TRACK, it.toString()) }

            patch.artworkBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
                tag.deleteArtworkField()
                val artwork = StandardArtwork().apply {
                    binaryData = bytes
                    mimeType = patch.artworkMimeType
                    pictureType = 3 // Front Cover
                }
                tag.setField(artwork)
            }

            audioFile.commit()
            backup.delete()
        } catch (t: Throwable) {
            if (backup.exists()) {
                backup.copyTo(file, overwrite = true)
                backup.delete()
            }
            throw t
        }
    }
}
