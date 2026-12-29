package com.rgplayer.shared.metadata

import com.rgplayer.shared.model.MetadataPatch
import com.rgplayer.shared.model.Track

data class SanitizedMetadataResult(
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val detectedArtifacts: List<String>,
) {
    val hasChanges: Boolean
        get() = detectedArtifacts.isNotEmpty()
}

/**
 * Strips website URLs, bare domain watermarks (e.g., Music-Fa.com, Nex1Music.ir, RadioJavan.com),
 * Telegram handles/links, and download bitrate tags from audio metadata while carefully preserving
 * the real song title and artist (English & Persian/Unicode) and protecting abbreviations like
 * "Mr.Kitty", "Dr. Dre", or "R.E.M.".
 */
object MetadataSanitizer {
    private const val TLD_LIST =
        "com|ir|net|org|co|io|me|info|tv|xyz|fm|cc|biz|app|site|online|top|ru|de|uk|pro|club|fun|music|download|media|audio|mp3|blog|shop|store|vip|pw|gg|ws|tk|ml|ga|cf|gq"

    private val FULL_URL_REGEX = Regex(
        """(?i)\b(?:https?://|ftp://|www\.)[^\s()\[\]{}|]+""",
    )

    private val TELEGRAM_LINK_REGEX = Regex(
        """(?i)\b(?:t\.me|telegram\.me|telegram\.dog|instagram\.com|soundcloud\.com|youtube\.com|youtu\.be)/[^\s()\[\]{}|]+""",
    )

    // Matches bare domain names like Music-Fa.com, nex1music.ir, sub.site.co.uk, even with spaces around dot
    private val BARE_DOMAIN_REGEX = Regex(
        """(?i)(?:^|(?<=[\s(\[{\-|•·/_]))(?:[a-z0-9](?:[a-z0-9\-]{0,61}[a-z0-9])?\s*\.\s*)+(?:$TLD_LIST)(?:\.[a-z]{2})?(?=$|[\s)\]}\-|•·/_,!])""",
    )

    // Telegram / social channel handles like @RadioJavan or @Music_Channel (requires >= 3 chars after @)
    private val HANDLE_REGEX = Regex(
        """(?i)(?:^|(?<=[\s(\[{\-|•·/]))@[a-z0-9_]{3,40}(?=$|[\s)\]}\-|•·/_,!])""",
    )

    // Bracketed/parenthesized download bitrate/promo markers like [320], (128kbps), [MP3 320], (Iromusic), (Downloaded from ...)
    private val BRACKET_WATERMARK_REGEX = Regex(
        """(?i)[\(\[\{]\s*(?:(?:mp3|flac|m4a|m4b|audio)?\s*(?:64|96|128|192|256|320)\s*(?:kbps|kb)?|downloaded\s+from[^)\]}]*|free\s+download|direct\s+download|promo\s+only|iromusic|music-?fa|nex1music|radiojavan|ganja2music|bia2music|upmusics|musicdel|taktaraneh|shirazsong|www\.[^)\]}]*)\s*[\)\]\}]""",
    )

    // Standalone trailing promo words like "320kbps" or "128 kbps"
    private val BITRATE_TOKEN_REGEX = Regex(
        """(?i)(?:^|(?<=[\s\-|_]))(?:64|96|128|192|256|320)\s*kbps(?=$|[\s\-|_)\\\]])""",
    )

    private val EMPTY_BRACKETS_REGEX = Regex("""[\(\[\{]\s*[\-_|•·.,:;]*\s*[\)\]\}]""")
    private val MULTI_SEPARATOR_REGEX = Regex("""(?:\s*[\-|•·]\s*){2,}""")
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")

    fun sanitizeField(raw: String): Pair<String, List<String>> {
        if (raw.isBlank()) return "" to emptyList()
        val found = mutableListOf<String>()
        var text = raw

        fun strip(regex: Regex) {
            text = regex.replace(text) { m ->
                val token = m.value.trim()
                if (token.isNotEmpty()) found += token
                " "
            }
        }

        strip(FULL_URL_REGEX)
        strip(TELEGRAM_LINK_REGEX)
        strip(BRACKET_WATERMARK_REGEX)
        strip(BARE_DOMAIN_REGEX)
        strip(HANDLE_REGEX)
        strip(BITRATE_TOKEN_REGEX)

        if (found.isEmpty()) {
            return raw.trim() to emptyList()
        }

        // Iteratively remove now-empty brackets like "()" or "[]" left behind after removing the URL
        var prev: String
        do {
            prev = text
            text = EMPTY_BRACKETS_REGEX.replace(text, " ")
        } while (text != prev)

        // Normalize leftover separators, trademark noise & whitespace
        text = MULTI_SEPARATOR_REGEX.replace(text, " - ")
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()
        text = text.trim('-', '|', '_', '•', '·', '–', '—', ':', ';', ',', '™', '®', '©', ' ')
        text = MULTI_SPACE_REGEX.replace(text, " ").trim()

        return text to found.distinct()
    }

    fun sanitizeTrack(track: Track): SanitizedMetadataResult {
        val artifacts = mutableListOf<String>()

        val (cleanTitleRaw, titleHits) = sanitizeField(track.title)
        val (cleanArtistRaw, artistHits) = sanitizeField(track.artist)
        val (cleanAlbum, albumHits) = sanitizeField(track.album)
        val (cleanAlbumArtist, albumArtistHits) = sanitizeField(track.albumArtist)
        val (cleanGenre, genreHits) = sanitizeField(track.genre)

        artifacts += titleHits
        artifacts += artistHits
        artifacts += albumHits
        artifacts += albumArtistHits
        artifacts += genreHits

        // If cleaning underscores in a filename-derived title helps when artifacts were found
        var finalTitle = cleanTitleRaw
        var finalArtist = cleanArtistRaw

        // Fallback to cleaned filename stem if title became empty after stripping a URL
        if (finalTitle.isBlank()) {
            val stem = track.fileName.substringBeforeLast('.', track.fileName)
                .replace('_', ' ')
                .replace(Regex("""^\d{1,3}[\s.\-_]+"""), "")
            val (cleanStem, stemHits) = sanitizeField(stem)
            artifacts += stemHits
            finalTitle = cleanStem.ifBlank { track.title }
        }

        // If artist was a website name (now blank or "Unknown Artist"), try splitting "Artist - Title" from finalTitle
        val artistMissing = finalArtist.isBlank() || finalArtist.equals("Unknown Artist", ignoreCase = true)
        if (artistMissing && finalTitle.contains(" - ")) {
            val parts = finalTitle.split(" - ", limit = 2)
            val candidateArtist = parts[0].trim()
            val candidateTitle = parts[1].trim()
            if (candidateArtist.isNotBlank() && candidateTitle.isNotBlank()) {
                finalArtist = candidateArtist
                finalTitle = candidateTitle
            }
        }

        if (finalArtist.isBlank()) {
            finalArtist = if (track.artist.isNotBlank() && artistHits.isEmpty()) track.artist else "Unknown Artist"
        }

        val actuallyChanged =
            finalTitle != track.title ||
                finalArtist != track.artist ||
                cleanAlbum != track.album ||
                cleanAlbumArtist != track.albumArtist ||
                cleanGenre != track.genre

        return SanitizedMetadataResult(
            title = finalTitle,
            artist = finalArtist,
            album = cleanAlbum,
            albumArtist = cleanAlbumArtist,
            genre = cleanGenre,
            detectedArtifacts = if (actuallyChanged) artifacts.distinct() else emptyList(),
        )
    }

    fun buildCleanPatch(
        track: Track,
        writeToAudioFile: Boolean = true,
        renameAudioFile: Boolean = false,
    ): MetadataPatch? {
        val result = sanitizeTrack(track)
        if (!result.hasChanges) return null
        return MetadataPatch(
            title = result.title.takeIf { it != track.title },
            artist = result.artist.takeIf { it != track.artist },
            album = result.album.takeIf { it != track.album },
            albumArtist = result.albumArtist.takeIf { it != track.albumArtist },
            genre = result.genre.takeIf { it != track.genre },
            writeToAudioFile = writeToAudioFile,
            renameAudioFile = renameAudioFile,
        )
    }

    fun hasWebsiteArtifacts(track: Track): Boolean = sanitizeTrack(track).hasChanges
}
