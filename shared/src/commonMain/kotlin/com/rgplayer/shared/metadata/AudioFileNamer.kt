package com.rgplayer.shared.metadata

import java.io.File
import java.nio.file.Files
import java.util.UUID

/**
 * Industry-standard audio filename formatter (MusicBrainz Picard / Spotify / Apple Music convention).
 *
 * Keeps embedded ID3/FLAC/MP4 tags clean and separate (Title, Artist, Album, etc.), while formatting
 * the on-disk filename as:
 * - Standard single artist: `ABBA - Money, Money, Money.mp3`
 * - Featured artist(s):     `Eminem - Love the Way You Lie (feat. Rihanna).mp3`
 * - Multi-artist collab:    `Queen & David Bowie - Under Pressure.flac`
 * - 3+ co-primary artists:  `Artist A, Artist B & Artist C - Title.mp3`
 * - Unknown/missing artist: `Title.mp3`
 *
 * Safely sanitizes forbidden characters for Windows, macOS, and Android (FAT32/exFAT/ext4)
 * and enforces UTF-8 byte-length limits for Persian/Unicode filenames.
 */
object AudioFileNamer {

    private val ARTIST_FEAT_SPLIT_REGEX = Regex(
        """(?i)^(.+?)\s*(?:[\(\[\{]\s*)?(?:\bfeat\.?|\bft\.?|\bfeaturing|\bf/)\s+(.+?)\s*[\)\]\}]?\s*$""",
    )

    // Matches existing "(feat. X)", "[ft. X]", "(featuring X)" inside a title
    private val TITLE_BRACKET_FEAT_REGEX = Regex(
        """(?i)[\(\[\{]\s*(?:feat\.?|ft\.?|featuring)\s+([^)\]}]+?)\s*[\)\]\}]""",
    )

    // Matches trailing unbracketed " feat. X" / " ft. X" at end of title
    private val TITLE_TRAILING_FEAT_REGEX = Regex(
        """(?i)\s+(?:feat\.?|ft\.?|featuring)\s+([^(\[\{]+?)\s*$""",
    )

    // Unambiguous multi-artist tag separators (never blindly splits commas like "Earth, Wind & Fire" or "Tyler, The Creator")
    private val MULTI_ARTIST_DELIMITER_REGEX = Regex("""\s*(?:;|/|\||\\)\s*""")

    private val COLON_BETWEEN_WORDS_REGEX = Regex("""(\S)\s*:\s*(\S)""")
    private val SLASH_BETWEEN_WORDS_REGEX = Regex("""(\S)\s*[/\\]\s*(\S)""")
    private val FORBIDDEN_FS_CHARS_REGEX = Regex("""[\\/:*?"<>|\u0000-\u001F\u007F]""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

    private val WINDOWS_RESERVED_NAMES = setOf(
        "CON", "PRN", "AUX", "NUL",
        "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
        "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9",
    )

    private const val MAX_STEM_UTF8_BYTES = 200

    /**
     * Builds the standardized on-disk filename (`Artist - Title.ext`) from clean metadata.
     *
     * @param title Clean track title
     * @param artist Clean track artist (may include collaborations or `feat.` / `ft.`)
     * @param originalFileName Original file name (used to preserve extension & fallback stem)
     * @param albumArtist Optional album artist (used only if [artist] is blank/unknown)
     */
    fun buildStandardFileName(
        title: String,
        artist: String,
        originalFileName: String,
        albumArtist: String = "",
    ): String {
        val ext = originalFileName.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }
        val rawTitle = title.trim()
        val rawArtist = artist.trim().takeUnless { isPlaceholderArtist(it) }
            ?: albumArtist.trim().takeUnless { isPlaceholderArtist(it) }
            ?: ""

        var primaryArtist = rawArtist
        var artistFeatured: String? = null

        if (primaryArtist.isNotBlank()) {
            val featMatch = ARTIST_FEAT_SPLIT_REGEX.matchEntire(primaryArtist)
            if (featMatch != null) {
                val left = featMatch.groupValues[1].trim().trimEnd('-', ',', '&', ';', ' ')
                val right = featMatch.groupValues[2].trim().trimEnd(')', ']', '}')
                if (left.isNotBlank() && right.isNotBlank()) {
                    primaryArtist = left
                    artistFeatured = normalizeArtistList(right)
                }
            }
            primaryArtist = normalizeArtistList(primaryArtist)
        }

        // Normalize any existing "(ft. ...)" / "[feat. ...]" / trailing "feat. ..." in the title to "(feat. ...)"
        var normalizedTitle = rawTitle
        var titleAlreadyHasFeat = false

        val bracketFeatMatch = TITLE_BRACKET_FEAT_REGEX.find(normalizedTitle)
        if (bracketFeatMatch != null) {
            val featList = normalizeArtistList(bracketFeatMatch.groupValues[1])
            normalizedTitle = normalizedTitle.replaceRange(bracketFeatMatch.range, "(feat. $featList)")
            titleAlreadyHasFeat = true
        } else {
            val trailingFeatMatch = TITLE_TRAILING_FEAT_REGEX.find(normalizedTitle)
            if (trailingFeatMatch != null) {
                val featList = normalizeArtistList(trailingFeatMatch.groupValues[1])
                normalizedTitle = normalizedTitle.replaceRange(trailingFeatMatch.range, " (feat. $featList)")
                titleAlreadyHasFeat = true
            }
        }

        if (!titleAlreadyHasFeat && !artistFeatured.isNullOrBlank()) {
            normalizedTitle = if (normalizedTitle.isNotBlank()) {
                "$normalizedTitle (feat. $artistFeatured)"
            } else {
                "(feat. $artistFeatured)"
            }
        }

        val fallbackStem = originalFileName.substringBeforeLast('.', originalFileName).ifBlank { "Untitled" }
        val effectiveTitle = normalizedTitle.ifBlank { fallbackStem }

        val rawStem = if (primaryArtist.isNotBlank() && !isPlaceholderArtist(primaryArtist)) {
            "$primaryArtist - $effectiveTitle"
        } else {
            effectiveTitle
        }

        val safeStem = sanitizeFileNameStem(rawStem).ifBlank { sanitizeFileNameStem(fallbackStem).ifBlank { "Track" } }
        return if (ext.isNotBlank()) "$safeStem.$ext" else safeStem
    }

    /**
     * Appends a collision counter suffix before the extension: `ABBA - Money, Money, Money (2).mp3`.
     */
    fun withCollisionSuffix(fileName: String, index: Int): String {
        if (index <= 1) return fileName
        val dot = fileName.lastIndexOf('.')
        return if (dot > 0) {
            val stem = truncateUtf8(fileName.substring(0, dot), MAX_STEM_UTF8_BYTES - 8)
            val ext = fileName.substring(dot)
            "$stem ($index)$ext"
        } else {
            "${truncateUtf8(fileName, MAX_STEM_UTF8_BYTES - 8)} ($index)"
        }
    }

    /**
     * Replaces only the filename portion of a forward-slash [relativePath], keeping its parent folder intact.
     */
    fun replaceRelativePathFileName(relativePath: String, newFileName: String): String {
        val norm = relativePath.replace('\\', '/')
        val slash = norm.lastIndexOf('/')
        return if (slash >= 0) {
            "${norm.substring(0, slash + 1)}$newFileName"
        } else {
            newFileName
        }
    }

    /**
     * Safely renames a local [file] inside its parent directory to [targetFileName].
     * Handles case-only renames on case-insensitive filesystems (Windows/macOS) via a two-step temp move,
     * and disambiguates collisions against distinct existing files with ` (2)`, ` (3)`, etc.
     * Never overwrites another file.
     */
    fun renameLocalFileSafely(file: File, targetFileName: String): File? {
        val parent = file.parentFile ?: return null
        if (targetFileName.isBlank()) return null
        if (file.name == targetFileName) return file

        // Case-only rename on Windows/macOS (e.g. "abba - money.mp3" -> "ABBA - Money.mp3")
        if (file.name.equals(targetFileName, ignoreCase = true)) {
            val target = File(parent, targetFileName)
            val temp = File(parent, ".rgplayer_rename_${UUID.randomUUID()}.tmp")
            return runCatching {
                Files.move(file.toPath(), temp.toPath())
                try {
                    Files.move(temp.toPath(), target.toPath())
                    target
                } catch (err: Throwable) {
                    runCatching { Files.move(temp.toPath(), file.toPath()) }
                    throw err
                }
            }.getOrNull()
        }

        // Find first non-colliding target name (never clobber another existing track)
        var chosen: File? = null
        for (attempt in 1..99) {
            val candidateName = if (attempt == 1) targetFileName else withCollisionSuffix(targetFileName, attempt)
            val candidate = File(parent, candidateName)
            if (!candidate.exists()) {
                chosen = candidate
                break
            }
        }
        val target = chosen ?: return null
        return runCatching {
            Files.move(file.toPath(), target.toPath())
            target
        }.getOrNull() ?: if (file.renameTo(target)) target else null
    }

    private fun isPlaceholderArtist(artist: String): Boolean {
        val lower = artist.trim().lowercase()
        return lower.isEmpty() ||
            lower == "unknown" ||
            lower == "unknown artist" ||
            lower == "<unknown>" ||
            lower == "various artists" ||
            lower == "va"
    }

    /**
     * Normalizes unambiguous multi-artist separators (`;`, `/`, `|`, `\`) into standard
     * `A & B` (2 artists) or `A, B & C` (3+ artists), while preserving intact band names
     * such as `AC/DC`, `Earth, Wind & Fire`, or `Tyler, The Creator`.
     */
    internal fun normalizeArtistList(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        // Protect known slash band names like AC/DC (single short tokens without spaces around slash)
        val hasSpacedDelimiter = trimmed.contains(';') ||
            trimmed.contains('|') ||
            trimmed.contains(" / ") ||
            trimmed.contains(" \\ ")
        if (!hasSpacedDelimiter) {
            return trimmed.replace(MULTI_SPACE_REGEX, " ")
        }
        val parts = trimmed
            .split(MULTI_ARTIST_DELIMITER_REGEX)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
        return when (parts.size) {
            0 -> ""
            1 -> parts[0]
            2 -> "${parts[0]} & ${parts[1]}"
            else -> "${parts.dropLast(1).joinToString(", ")} & ${parts.last()}"
        }
    }

    internal fun sanitizeFileNameStem(raw: String): String {
        var text = raw.trim()
        // Replace colon between words with " - " (e.g. "Act I: Overture" -> "Act I - Overture")
        text = COLON_BETWEEN_WORDS_REGEX.replace(text, "$1 - $2")
        // Replace slashes between words with "-" (e.g. "AC/DC" -> "AC-DC")
        text = SLASH_BETWEEN_WORDS_REGEX.replace(text, "$1-$2")
        // Strip remaining OS-forbidden characters
        text = FORBIDDEN_FS_CHARS_REGEX.replace(text, " ")
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        // Windows forbids filenames ending with dots or spaces
        text = text.trimEnd('.', ' ').trimStart(' ')
        if (text.uppercase() in WINDOWS_RESERVED_NAMES) {
            text = "${text}_"
        }
        return truncateUtf8(text, MAX_STEM_UTF8_BYTES).trimEnd('.', ' ')
    }

    private fun truncateUtf8(value: String, maxBytes: Int): String {
        if (value.toByteArray(Charsets.UTF_8).size <= maxBytes) return value
        val sb = StringBuilder(value.length)
        var bytes = 0
        var i = 0
        while (i < value.length) {
            val cp = value.codePointAt(i)
            val charCount = Character.charCount(cp)
            val cpBytes = when {
                cp <= 0x7F -> 1
                cp <= 0x7FF -> 2
                cp <= 0xFFFF -> 3
                else -> 4
            }
            if (bytes + cpBytes > maxBytes) break
            sb.appendCodePoint(cp)
            bytes += cpBytes
            i += charCount
        }
        return sb.toString()
    }
}
