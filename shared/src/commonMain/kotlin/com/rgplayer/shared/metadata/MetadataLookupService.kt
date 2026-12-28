package com.rgplayer.shared.metadata

import com.rgplayer.shared.model.MetadataProposal
import com.rgplayer.shared.model.Track
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/**
 * On-demand metadata lookup across free, keyless public music databases:
 *  - iTunes Search API (upgraded 600x600 cover art)
 *  - MusicBrainz Recording API + Cover Art Archive
 *  - Deezer Public Search API
 *
 * Every provider fails gracefully so a single outage never breaks lookup.
 */
class MetadataLookupService(
    private val client: HttpClient = createDefaultHttpClient(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun lookupForTrack(track: Track): List<MetadataProposal> {
        val sanitized = MetadataSanitizer.sanitizeTrack(track)
        val rawTitle = cleanTrackTitle(sanitized.title, track.fileName)
        val rawArtist = cleanPlaceholder(sanitized.artist)
        val rawAlbum = cleanPlaceholder(sanitized.album)

        // If artist is missing but title looks like "Artist - Title", split it heuristically
        val (title, artist) = if (rawArtist.isBlank() && rawTitle.contains(" - ")) {
            val parts = rawTitle.split(" - ", limit = 2)
            parts[1].trim() to parts[0].trim()
        } else {
            rawTitle to rawArtist
        }

        return lookup(title = title, artist = artist, album = rawAlbum)
    }

    suspend fun lookup(
        title: String,
        artist: String = "",
        album: String = "",
    ): List<MetadataProposal> {
        val cleanTitle = MetadataSanitizer.sanitizeField(title).first.trim()
        val cleanArtist = MetadataSanitizer.sanitizeField(artist).first.trim()
        val cleanAlbum = MetadataSanitizer.sanitizeField(album).first.trim()
        if (cleanTitle.isBlank() && cleanArtist.isBlank() && cleanAlbum.isBlank()) {
            return emptyList()
        }

        val combined = coroutineScope {
            val itunesDeferred = async {
                runCatching { queryItunes(cleanTitle, cleanArtist, cleanAlbum) }.getOrDefault(emptyList())
            }
            val musicBrainzDeferred = async {
                runCatching { queryMusicBrainz(cleanTitle, cleanArtist, cleanAlbum) }.getOrDefault(emptyList())
            }
            val deezerDeferred = async {
                runCatching { queryDeezer(cleanTitle, cleanArtist, cleanAlbum) }.getOrDefault(emptyList())
            }

            itunesDeferred.await() + deezerDeferred.await() + musicBrainzDeferred.await()
        }

        return deduplicateAndRank(combined)
    }

    /**
     * Downloads remote artwork bytes for previewing and writing approved artwork into DB & audio files.
     * Returns (bytes, mimeType) or null on any network/HTTP error.
     */
    suspend fun downloadArtworkBytes(url: String): Pair<ByteArray, String>? {
        if (url.isBlank()) return null
        return runCatching {
            val response = client.get(url) {
                header(HttpHeaders.UserAgent, USER_AGENT)
            }
            if (!response.status.isSuccess()) return@runCatching null
            val bytes = response.body<ByteArray>()
            if (bytes.isEmpty()) return@runCatching null
            val headerMime = response.contentType()?.let { "${it.contentType}/${it.contentSubtype}" }
            val mimeType = detectImageMimeType(bytes, headerMime)
            bytes to mimeType
        }.getOrNull()
    }

    fun close() {
        client.close()
    }

    // ---- Provider 1: iTunes Search API ----

    private suspend fun queryItunes(
        title: String,
        artist: String,
        album: String,
    ): List<MetadataProposal> {
        val term = listOf(artist, title, album.takeIf { artist.isBlank() })
            .filterNotNull()
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (term.isBlank()) return emptyList()

        val response = client.get("https://itunes.apple.com/search") {
            parameter("media", "music")
            parameter("entity", "song")
            parameter("limit", "6")
            parameter("term", term)
            header(HttpHeaders.UserAgent, USER_AGENT)
        }
        if (!response.status.isSuccess()) return emptyList()

        val payload = json.decodeFromString<ItunesSearchResponse>(response.bodyAsText())
        return payload.results.mapNotNull { item ->
            val candidateTitle = item.trackName?.trim().takeIf { !it.isNullOrBlank() } ?: return@mapNotNull null
            val candidateArtist = item.artistName?.trim()
            val candidateAlbum = item.collectionName?.trim()
            val upgradedArt = upgradeItunesArtworkUrl(item.artworkUrl100 ?: item.artworkUrl60)
            val year = parseYear(item.releaseDate)
            val confidence = scoreCandidate(
                queryTitle = title,
                queryArtist = artist,
                queryAlbum = album,
                candidateTitle = candidateTitle,
                candidateArtist = candidateArtist,
                candidateAlbum = candidateAlbum,
                hasArtwork = !upgradedArt.isNullOrBlank(),
            )
            MetadataProposal(
                source = "iTunes",
                confidence = confidence,
                title = candidateTitle,
                artist = candidateArtist,
                album = candidateAlbum,
                albumArtist = item.collectionArtistName?.trim()?.takeIf { it.isNotBlank() } ?: candidateArtist,
                year = year,
                genre = item.primaryGenreName?.trim()?.takeIf { it.isNotBlank() },
                trackNumber = item.trackNumber,
                artworkUrl = upgradedArt,
            )
        }
    }

    // ---- Provider 2: MusicBrainz + Cover Art Archive ----

    private suspend fun queryMusicBrainz(
        title: String,
        artist: String,
        album: String,
    ): List<MetadataProposal> {
        val luceneParts = mutableListOf<String>()
        if (title.isNotBlank()) luceneParts += "recording:\"${escapeLucene(title)}\""
        if (artist.isNotBlank()) luceneParts += "artist:\"${escapeLucene(artist)}\""
        if (album.isNotBlank()) luceneParts += "release:\"${escapeLucene(album)}\""
        val query = luceneParts.joinToString(" AND ").ifBlank { escapeLucene("$artist $title".trim()) }
        if (query.isBlank()) return emptyList()

        val response = client.get("https://musicbrainz.org/ws/2/recording/") {
            parameter("fmt", "json")
            parameter("limit", "5")
            parameter("query", query)
            header(HttpHeaders.UserAgent, USER_AGENT)
            header(HttpHeaders.Accept, "application/json")
        }
        if (!response.status.isSuccess()) return emptyList()

        val payload = json.decodeFromString<MusicBrainzResponse>(response.bodyAsText())
        return payload.recordings.mapNotNull { rec ->
            val candidateTitle = rec.title?.trim().takeIf { !it.isNullOrBlank() } ?: return@mapNotNull null
            val candidateArtist = rec.artistCredit
                .joinToString("") { credit ->
                    val name = credit.name ?: credit.artist?.name.orEmpty()
                    name + credit.joinphrase.orEmpty()
                }
                .trim()
                .takeIf { it.isNotBlank() }

            val bestRelease = selectBestRelease(rec.releases, album)
            val candidateAlbum = bestRelease?.title?.trim()?.takeIf { it.isNotBlank() }
            val releaseId = bestRelease?.id?.trim()?.takeIf { it.isNotBlank() }
            val artworkUrl = releaseId?.let { "https://coverartarchive.org/release/$it/front-500" }
            val year = parseYear(bestRelease?.date ?: rec.firstReleaseDate)
            val trackNumber = bestRelease?.media
                ?.firstOrNull()
                ?.track
                ?.firstOrNull()
                ?.let { it.position ?: it.number?.toIntOrNull() }
            val genre = rec.tags
                .maxByOrNull { it.count ?: 0 }
                ?.name
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?.replaceFirstChar { it.uppercaseChar() }

            val baseScore = scoreCandidate(
                queryTitle = title,
                queryArtist = artist,
                queryAlbum = album,
                candidateTitle = candidateTitle,
                candidateArtist = candidateArtist,
                candidateAlbum = candidateAlbum,
                hasArtwork = artworkUrl != null,
            )
            // Blend with MusicBrainz Lucene score if present
            val mbWeight = (rec.score?.coerceIn(0, 100)?.div(100f)) ?: baseScore
            val confidence = ((baseScore * 0.75f) + (mbWeight * 0.25f)).coerceIn(0f, 1f)

            MetadataProposal(
                source = "MusicBrainz",
                confidence = confidence,
                title = candidateTitle,
                artist = candidateArtist,
                album = candidateAlbum,
                albumArtist = candidateArtist,
                year = year,
                genre = genre,
                trackNumber = trackNumber,
                artworkUrl = artworkUrl,
            )
        }
    }

    // ---- Provider 3: Deezer Public Search API ----

    private suspend fun queryDeezer(
        title: String,
        artist: String,
        album: String,
    ): List<MetadataProposal> {
        val qParts = mutableListOf<String>()
        if (artist.isNotBlank()) qParts += "artist:\"${artist.replace("\"", "")}\""
        if (title.isNotBlank()) qParts += "track:\"${title.replace("\"", "")}\""
        if (album.isNotBlank() && artist.isBlank()) qParts += "album:\"${album.replace("\"", "")}\""
        val query = qParts.joinToString(" ").ifBlank { listOf(artist, title, album).filter { it.isNotBlank() }.joinToString(" ") }
        if (query.isBlank()) return emptyList()

        val response = client.get("https://api.deezer.com/search") {
            parameter("limit", "5")
            parameter("q", query)
            header(HttpHeaders.UserAgent, USER_AGENT)
        }
        if (!response.status.isSuccess()) return emptyList()

        val payload = json.decodeFromString<DeezerSearchResponse>(response.bodyAsText())
        return payload.data.mapNotNull { item ->
            val candidateTitle = item.title?.trim().takeIf { !it.isNullOrBlank() } ?: return@mapNotNull null
            val candidateArtist = item.artist?.name?.trim()?.takeIf { it.isNotBlank() }
            val candidateAlbum = item.album?.title?.trim()?.takeIf { it.isNotBlank() }
            val artworkUrl = item.album?.coverXl?.takeIf { it.isNotBlank() }
                ?: item.album?.coverBig?.takeIf { it.isNotBlank() }
                ?: item.album?.coverMedium?.takeIf { it.isNotBlank() }

            val confidence = scoreCandidate(
                queryTitle = title,
                queryArtist = artist,
                queryAlbum = album,
                candidateTitle = candidateTitle,
                candidateArtist = candidateArtist,
                candidateAlbum = candidateAlbum,
                hasArtwork = artworkUrl != null,
            )

            MetadataProposal(
                source = "Deezer",
                confidence = confidence,
                title = candidateTitle,
                artist = candidateArtist,
                album = candidateAlbum,
                albumArtist = candidateArtist,
                year = null,
                genre = null,
                trackNumber = item.trackPosition,
                artworkUrl = artworkUrl,
            )
        }
    }

    // ---- Ranking, Deduplication & Helpers ----

    private fun deduplicateAndRank(proposals: List<MetadataProposal>): List<MetadataProposal> {
        if (proposals.isEmpty()) return emptyList()

        val deduped = linkedMapOf<String, MetadataProposal>()
        val sorted = proposals.sortedWith(
            compareByDescending<MetadataProposal> { it.confidence }
                .thenByDescending { if (!it.artworkUrl.isNullOrBlank()) 1 else 0 }
                .thenByDescending { completenessScore(it) },
        )

        for (proposal in sorted) {
            val key = listOf(
                normalizeForComparison(proposal.title.orEmpty()),
                normalizeForComparison(proposal.artist.orEmpty()),
                normalizeForComparison(proposal.album.orEmpty()),
            ).joinToString("|")

            val existing = deduped[key]
            if (existing == null) {
                deduped[key] = proposal
            } else {
                // Merge missing fields (such as year/genre/artwork/trackNumber) from lower-ranked duplicate
                deduped[key] = existing.copy(
                    year = existing.year ?: proposal.year,
                    genre = existing.genre ?: proposal.genre,
                    trackNumber = existing.trackNumber ?: proposal.trackNumber,
                    albumArtist = existing.albumArtist ?: proposal.albumArtist,
                    artworkUrl = existing.artworkUrl ?: proposal.artworkUrl,
                )
            }
        }

        return deduped.values.sortedWith(
            compareByDescending<MetadataProposal> { it.confidence }
                .thenByDescending { if (!it.artworkUrl.isNullOrBlank()) 1 else 0 },
        )
    }

    private fun completenessScore(p: MetadataProposal): Int {
        var score = 0
        if (!p.title.isNullOrBlank()) score++
        if (!p.artist.isNullOrBlank()) score++
        if (!p.album.isNullOrBlank()) score++
        if (p.year != null) score++
        if (!p.genre.isNullOrBlank()) score++
        if (p.trackNumber != null) score++
        if (!p.artworkUrl.isNullOrBlank()) score += 2
        return score
    }

    private fun selectBestRelease(
        releases: List<MusicBrainzRelease>,
        queryAlbum: String,
    ): MusicBrainzRelease? {
        if (releases.isEmpty()) return null
        if (queryAlbum.isNotBlank()) {
            val normAlbum = normalizeForComparison(queryAlbum)
            val bestMatch = releases.maxByOrNull { rel ->
                stringSimilarity(normAlbum, normalizeForComparison(rel.title.orEmpty()))
            }
            if (bestMatch != null && stringSimilarity(normAlbum, normalizeForComparison(bestMatch.title.orEmpty())) >= 0.5f) {
                return bestMatch
            }
        }
        return releases.firstOrNull { !it.date.isNullOrBlank() } ?: releases.first()
    }

    companion object {
        const val USER_AGENT = "RGPlayer/1.0 (https://rgplayer.local)"

        private val ITUNES_SIZE_REGEX = Regex("\\d+x\\d+bb")
        private val BRACKET_NOISE_REGEX = Regex("[\\[(](?:official|lyrics?|audio|hd|hq|320\\s*kbps|128\\s*kbps|video|visualizer|remaster(?:ed)?).*?[\\])]", RegexOption.IGNORE_CASE)
        private val FILE_EXT_REGEX = Regex("\\.(mp3|flac|m4a|m4b|mp4|aac|ogg|oga|opus|wav|wma|alac|aiff|mka|webm)$", RegexOption.IGNORE_CASE)
        private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
        private val WHITESPACE_REGEX = Regex("\\s+")
        private val YEAR_REGEX = Regex("\\b(19\\d{2}|20\\d{2})\\b")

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

        fun upgradeItunesArtworkUrl(url: String?): String? {
            if (url.isNullOrBlank()) return null
            return url.replace(ITUNES_SIZE_REGEX, "600x600bb")
        }

        internal fun scoreCandidate(
            queryTitle: String,
            queryArtist: String,
            queryAlbum: String,
            candidateTitle: String?,
            candidateArtist: String?,
            candidateAlbum: String?,
            hasArtwork: Boolean,
        ): Float {
            val qTitle = normalizeForComparison(queryTitle)
            val qArtist = normalizeForComparison(queryArtist)
            val qAlbum = normalizeForComparison(queryAlbum)

            val cTitle = normalizeForComparison(candidateTitle.orEmpty())
            val cArtist = normalizeForComparison(candidateArtist.orEmpty())
            val cAlbum = normalizeForComparison(candidateAlbum.orEmpty())

            var totalWeight = 0f
            var weightedSum = 0f

            if (qTitle.isNotBlank()) {
                val w = if (qArtist.isNotBlank()) 0.55f else 0.85f
                weightedSum += stringSimilarity(qTitle, cTitle) * w
                totalWeight += w
            }
            if (qArtist.isNotBlank()) {
                val w = if (qTitle.isNotBlank()) 0.35f else 0.85f
                weightedSum += stringSimilarity(qArtist, cArtist) * w
                totalWeight += w
            }
            if (qAlbum.isNotBlank()) {
                val w = 0.10f
                weightedSum += stringSimilarity(qAlbum, cAlbum) * w
                totalWeight += w
            }

            val base = if (totalWeight > 0f) weightedSum / totalWeight else 0.4f
            val artBonus = if (hasArtwork) 0.03f else 0f
            return (base + artBonus).coerceIn(0f, 1f)
        }

        internal fun normalizeForComparison(input: String): String {
            if (input.isBlank()) return ""
            val stripped = BRACKET_NOISE_REGEX.replace(input, " ")
            val decomposed = Normalizer.normalize(stripped, Normalizer.Form.NFKC)
            return NON_ALNUM_REGEX.replace(decomposed.lowercase(), " ")
                .replace(WHITESPACE_REGEX, " ")
                .trim()
        }

        internal fun stringSimilarity(a: String, b: String): Float {
            if (a.isBlank() || b.isBlank()) return 0f
            if (a == b) return 1f

            val levenshteinSim = 1f - (levenshteinDistance(a, b).toFloat() / max(a.length, b.length).toFloat())

            val tokensA = a.split(' ').filter { it.isNotBlank() }.toSet()
            val tokensB = b.split(' ').filter { it.isNotBlank() }.toSet()
            val intersection = tokensA.intersect(tokensB).size
            val union = tokensA.union(tokensB).size
            val jaccardSim = if (union == 0) 0f else intersection.toFloat() / union.toFloat()

            val containsBonus = if (a.contains(b) || b.contains(a)) 0.12f else 0f
            return ((levenshteinSim * 0.55f) + (jaccardSim * 0.45f) + containsBonus).coerceIn(0f, 1f)
        }

        private fun levenshteinDistance(a: String, b: String): Int {
            val m = a.length
            val n = b.length
            if (m == 0) return n
            if (n == 0) return m

            var prev = IntArray(n + 1) { it }
            var curr = IntArray(n + 1)
            for (i in 1..m) {
                curr[0] = i
                val ca = a[i - 1]
                for (j in 1..n) {
                    val cost = if (ca == b[j - 1]) 0 else 1
                    curr[j] = min(
                        min(curr[j - 1] + 1, prev[j] + 1),
                        prev[j - 1] + cost,
                    )
                }
                val tmp = prev
                prev = curr
                curr = tmp
            }
            return prev[n]
        }

        private fun cleanTrackTitle(title: String, fileName: String): String {
            val cleanedTitle = cleanPlaceholder(title)
            val base = cleanedTitle.ifBlank { fileName }
            return FILE_EXT_REGEX.replace(base, "")
                .replace('_', ' ')
                .replace(WHITESPACE_REGEX, " ")
                .trim()
        }

        private fun cleanPlaceholder(value: String): String {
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

        private fun escapeLucene(value: String): String =
            value.replace("\\", "\\\\").replace("\"", "\\\"")

        private fun parseYear(dateStr: String?): Int? {
            if (dateStr.isNullOrBlank()) return null
            return YEAR_REGEX.find(dateStr)?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        private fun detectImageMimeType(bytes: ByteArray, headerMime: String?): String {
            if (bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            ) {
                return "image/png"
            }
            if (bytes.size >= 12 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() &&
                bytes[11] == 'P'.code.toByte()
            ) {
                return "image/webp"
            }
            if (bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte()
            ) {
                return "image/jpeg"
            }
            return headerMime?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
        }
    }
}

// ---- Provider DTOs ----

@Serializable
private data class ItunesSearchResponse(
    val resultCount: Int = 0,
    val results: List<ItunesTrackItem> = emptyList(),
)

@Serializable
private data class ItunesTrackItem(
    val trackName: String? = null,
    val artistName: String? = null,
    val collectionName: String? = null,
    val collectionArtistName: String? = null,
    val releaseDate: String? = null,
    val primaryGenreName: String? = null,
    val trackNumber: Int? = null,
    val artworkUrl100: String? = null,
    val artworkUrl60: String? = null,
)

@Serializable
private data class MusicBrainzResponse(
    val recordings: List<MusicBrainzRecording> = emptyList(),
)

@Serializable
private data class MusicBrainzRecording(
    val id: String? = null,
    val score: Int? = null,
    val title: String? = null,
    @SerialName("first-release-date")
    val firstReleaseDate: String? = null,
    @SerialName("artist-credit")
    val artistCredit: List<MusicBrainzArtistCredit> = emptyList(),
    val releases: List<MusicBrainzRelease> = emptyList(),
    val tags: List<MusicBrainzTag> = emptyList(),
)

@Serializable
private data class MusicBrainzArtistCredit(
    val name: String? = null,
    val joinphrase: String? = null,
    val artist: MusicBrainzArtist? = null,
)

@Serializable
private data class MusicBrainzArtist(
    val name: String? = null,
)

@Serializable
private data class MusicBrainzRelease(
    val id: String? = null,
    val title: String? = null,
    val date: String? = null,
    val media: List<MusicBrainzMedia> = emptyList(),
)

@Serializable
private data class MusicBrainzMedia(
    val track: List<MusicBrainzTrack> = emptyList(),
)

@Serializable
private data class MusicBrainzTrack(
    val number: String? = null,
    val position: Int? = null,
)

@Serializable
private data class MusicBrainzTag(
    val count: Int? = null,
    val name: String? = null,
)

@Serializable
private data class DeezerSearchResponse(
    val data: List<DeezerTrackItem> = emptyList(),
)

@Serializable
private data class DeezerTrackItem(
    val title: String? = null,
    val artist: DeezerArtist? = null,
    val album: DeezerAlbum? = null,
    @SerialName("track_position")
    val trackPosition: Int? = null,
)

@Serializable
private data class DeezerArtist(
    val name: String? = null,
)

@Serializable
private data class DeezerAlbum(
    val title: String? = null,
    @SerialName("cover_xl")
    val coverXl: String? = null,
    @SerialName("cover_big")
    val coverBig: String? = null,
    @SerialName("cover_medium")
    val coverMedium: String? = null,
)
