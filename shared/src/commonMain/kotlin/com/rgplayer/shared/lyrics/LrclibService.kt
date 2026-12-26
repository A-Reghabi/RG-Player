package com.rgplayer.shared.lyrics

import com.rgplayer.shared.metadata.MetadataLookupService
import com.rgplayer.shared.model.LyricLine
import com.rgplayer.shared.model.LyricsRecord
import com.rgplayer.shared.model.Track
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Parser and active-line resolver for standard & enhanced LRC synced lyrics.
 * Supports `[mm:ss.xx]`, `[mm:ss.xxx]`, `[mm:ss]`, multi-timestamp lines (`[00:12.00][01:02.00]Chorus`),
 * and optional `[offset:...]` tags.
 */
object LrcParser {
    private val TIMESTAMP_REGEX = Regex("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val OFFSET_REGEX = Regex("^\\[offset:\\s*([+-]?\\d+)\\s*]$", RegexOption.IGNORE_CASE)
    private val METADATA_TAG_REGEX = Regex("^\\[[a-zA-Z]+:.*]$")

    fun parse(lrcText: String?): List<LyricLine> {
        if (lrcText.isNullOrBlank()) return emptyList()

        val lines = mutableListOf<LyricLine>()
        var offsetMs = 0L

        for (rawLine in lrcText.lineSequence()) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val offsetMatch = OFFSET_REGEX.matchEntire(trimmed)
            if (offsetMatch != null) {
                offsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                continue
            }

            val matches = TIMESTAMP_REGEX.findAll(trimmed).toList()
            if (matches.isEmpty()) {
                // Skip non-timestamp metadata lines like [ar:Artist], [ti:Title], [al:Album]
                if (METADATA_TAG_REGEX.matches(trimmed)) continue
                continue
            }

            // Text content is everything remaining after stripping all timestamp tags
            val lyricText = TIMESTAMP_REGEX.replace(trimmed, "").trim()

            for (match in matches) {
                val minutes = match.groupValues[1].toLongOrNull() ?: continue
                val seconds = match.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = match.groupValues.getOrNull(3).orEmpty()
                val millis = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                // In LRC specification, positive offset means lyrics appear earlier (subtract offset),
                // negative offset shifts lyrics later. Clamp to >= 0.
                val timestampMs = ((minutes * 60_000L) + (seconds * 1_000L) + millis - offsetMs).coerceAtLeast(0L)
                lines += LyricLine(timestampMs = timestampMs, text = lyricText)
            }
        }

        return lines.sortedBy { it.timestampMs }
    }

    /**
     * Returns the index of the active lyric line at [positionMs], or `-1` if [lines] is empty
     * or playback has not yet reached the first timestamp.
     * Assumes [lines] is sorted ascending by [LyricLine.timestampMs] (as returned by [parse]).
     */
    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty() || positionMs < lines.first().timestampMs) return -1

        var low = 0
        var high = lines.lastIndex
        var result = -1

        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= positionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    fun formatTimestamp(timestampMs: Long): String {
        val safe = timestampMs.coerceAtLeast(0L)
        val minutes = safe / 60_000L
        val seconds = (safe % 60_000L) / 1_000L
        val centis = (safe % 1_000L) / 10L
        return "[%02d:%02d.%02d]".format(minutes, seconds, centis)
    }
}

/**
 * Client for LRCLIB (https://lrclib.net) — free, keyless synced + plain lyrics database.
 * Attempts exact match via `/api/get` first, then falls back to `/api/search`.
 */
class LrclibService(
    private val client: HttpClient = createDefaultHttpClient(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun fetchLyrics(track: Track): LyricsRecord? = fetchLyrics(
        trackId = track.id,
        contentHash = track.contentHash,
        title = track.title,
        artist = track.artist,
        album = track.album,
        durationMs = track.durationMs,
    )

    suspend fun fetchLyrics(
        trackId: String,
        contentHash: String,
        title: String,
        artist: String,
        album: String = "",
        durationMs: Long = 0L,
    ): LyricsRecord? {
        val cleanTitle = cleanQueryField(title)
        val cleanArtist = cleanQueryField(artist)
        val cleanAlbum = cleanQueryField(album)
        if (cleanTitle.isBlank()) return null

        val durationSec = if (durationMs > 0L) (durationMs / 1000.0).roundToLong() else null

        // 1. Try exact endpoint /api/get when artist is known
        if (cleanArtist.isNotBlank()) {
            val exact = runCatching {
                queryGetEndpoint(
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = cleanAlbum,
                    durationSec = durationSec,
                )
            }.getOrNull()

            if (exact != null && hasAnyLyrics(exact)) {
                return exact.toLyricsRecord(trackId, contentHash)
            }
        }

        // 2. Fallback to /api/search?q=...
        val searchQuery = listOf(cleanArtist, cleanTitle).filter { it.isNotBlank() }.joinToString(" ")
        val candidates = runCatching { querySearchEndpoint(searchQuery) }.getOrDefault(emptyList())
        val best = selectBestCandidate(
            candidates = candidates,
            queryTitle = cleanTitle,
            queryArtist = cleanArtist,
            durationSec = durationSec,
        )
        return best?.toLyricsRecord(trackId, contentHash)
    }

    fun close() {
        client.close()
    }

    private suspend fun queryGetEndpoint(
        title: String,
        artist: String,
        album: String,
        durationSec: Long?,
    ): LrclibResponse? {
        val response = client.get("$BASE_URL/api/get") {
            parameter("track_name", title)
            parameter("artist_name", artist)
            if (album.isNotBlank()) parameter("album_name", album)
            if (durationSec != null && durationSec > 0L) parameter("duration", durationSec.toString())
            header(HttpHeaders.UserAgent, MetadataLookupService.USER_AGENT)
        }
        if (!response.status.isSuccess()) return null
        return json.decodeFromString<LrclibResponse>(response.bodyAsText())
    }

    private suspend fun querySearchEndpoint(query: String): List<LrclibResponse> {
        if (query.isBlank()) return emptyList()
        val response = client.get("$BASE_URL/api/search") {
            parameter("q", query)
            header(HttpHeaders.UserAgent, MetadataLookupService.USER_AGENT)
        }
        if (!response.status.isSuccess()) return emptyList()
        return json.decodeFromString<List<LrclibResponse>>(response.bodyAsText())
    }

    private fun selectBestCandidate(
        candidates: List<LrclibResponse>,
        queryTitle: String,
        queryArtist: String,
        durationSec: Long?,
    ): LrclibResponse? {
        val usable = candidates.filter(::hasAnyLyrics)
        if (usable.isEmpty()) return null

        val normTitle = MetadataLookupService.normalizeForComparison(queryTitle)
        val normArtist = MetadataLookupService.normalizeForComparison(queryArtist)

        return usable.maxByOrNull { item ->
            val titleSim = MetadataLookupService.stringSimilarity(
                normTitle,
                MetadataLookupService.normalizeForComparison(item.trackName.orEmpty()),
            )
            val artistSim = if (normArtist.isNotBlank()) {
                MetadataLookupService.stringSimilarity(
                    normArtist,
                    MetadataLookupService.normalizeForComparison(item.artistName.orEmpty()),
                )
            } else {
                0.5f
            }
            val durationScore = if (durationSec != null && item.duration != null) {
                val diff = abs(durationSec.toDouble() - item.duration)
                when {
                    diff <= 2.0 -> 0.20f
                    diff <= 5.0 -> 0.12f
                    diff <= 15.0 -> 0.05f
                    else -> -0.10f
                }
            } else {
                0f
            }
            val syncedBonus = if (!item.syncedLyrics.isNullOrBlank()) 0.18f else 0f
            (titleSim * 0.55f) + (artistSim * 0.35f) + durationScore + syncedBonus
        }
    }

    private fun hasAnyLyrics(resp: LrclibResponse): Boolean =
        !resp.syncedLyrics.isNullOrBlank() || !resp.plainLyrics.isNullOrBlank()

    private fun LrclibResponse.toLyricsRecord(trackId: String, contentHash: String): LyricsRecord =
        LyricsRecord(
            trackId = trackId,
            contentHash = contentHash,
            syncedLrc = syncedLyrics?.takeIf { it.isNotBlank() },
            plainLyrics = plainLyrics?.takeIf { it.isNotBlank() },
            source = SOURCE_NAME,
            updatedAt = System.currentTimeMillis(),
        )

    private fun cleanQueryField(value: String): String {
        val trimmed = value.trim()
        if (trimmed.equals("Unknown Title", ignoreCase = true) ||
            trimmed.equals("Unknown Artist", ignoreCase = true) ||
            trimmed.equals("Unknown Album", ignoreCase = true) ||
            trimmed.equals("<unknown>", ignoreCase = true)
        ) {
            return ""
        }
        return trimmed
    }

    companion object {
        const val BASE_URL = "https://lrclib.net"
        const val SOURCE_NAME = "lrclib"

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
                connectTimeoutMillis = 10_000
                requestTimeoutMillis = 15_000
                socketTimeoutMillis = 15_000
            }
            expectSuccess = false
        }
    }
}

@Serializable
private data class LrclibResponse(
    val id: Long? = null,
    val trackName: String? = null,
    val artistName: String? = null,
    val albumName: String? = null,
    val duration: Double? = null,
    val instrumental: Boolean = false,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
)
