package com.rgplayer.shared.search

import com.rgplayer.shared.model.Playlist
import com.rgplayer.shared.model.Track

/**
 * Shared multi-token, cross-field search engine with Persian/Arabic script normalization
 * and relevance ranking. Ensures queries like "Mira Orbit" match title "Orbit" by artist "Mira",
 * and Arabic/Persian character variants (ي/ی, ك/ک, ة/ه, أ/ا, ZWNJ) match seamlessly.
 */
object TrackSearchEngine {
    private val diacriticsRegex = Regex("[\u064B-\u065F\u0670\u0640]")
    private val whitespaceRegex = Regex("\\s+")

    fun normalize(text: String): String {
        if (text.isBlank()) return ""
        val sb = StringBuilder(text.length)
        for (ch in text.lowercase()) {
            when (ch) {
                '\u064A', '\u0626', '\u0649' -> sb.append('\u06CC') // Arabic Yeh / Alef Maksura -> Persian Yeh (ی)
                '\u0643' -> sb.append('\u06A9') // Arabic Kaf -> Persian Kaf (ک)
                '\u0629' -> sb.append('\u0647') // Teh Marbuta -> Heh (ه)
                '\u0622', '\u0623', '\u0625', '\u0671' -> sb.append('\u0627') // Alef variants -> Alef (ا)
                '\u200C', '\u200D', '_', '-', '/', '\\', '.', ',', '(', ')', '[', ']' -> sb.append(' ')
                else -> sb.append(ch)
            }
        }
        return diacriticsRegex.replace(sb.toString(), "")
            .replace(whitespaceRegex, " ")
            .trim()
    }

    fun tokenize(query: String): List<String> =
        normalize(query).split(' ').filter { it.isNotBlank() }

    fun searchTracks(tracks: List<Track>, rawQuery: String): List<Track> {
        val normalizedQuery = normalize(rawQuery)
        if (normalizedQuery.isEmpty()) return tracks
        val tokens = normalizedQuery.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return tracks

        return tracks.mapNotNull { track ->
            val score = scoreTrack(track, normalizedQuery, tokens)
            if (score > 0) track to score else null
        }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    fun searchPlaylists(playlists: List<Playlist>, rawQuery: String): List<Playlist> {
        val normalizedQuery = normalize(rawQuery)
        if (normalizedQuery.isEmpty()) return playlists
        val tokens = normalizedQuery.split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return playlists

        return playlists.mapNotNull { playlist ->
            val name = normalize(playlist.name)
            val desc = normalize(playlist.description)
            val combined = "$name $desc"
            if (tokens.all { token -> combined.contains(token) }) {
                val score = when {
                    name == normalizedQuery -> 100
                    name.startsWith(normalizedQuery) -> 80
                    name.contains(normalizedQuery) -> 60
                    else -> 30
                }
                playlist to score
            } else {
                null
            }
        }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun scoreTrack(track: Track, normalizedQuery: String, tokens: List<String>): Int {
        val title = normalize(track.title)
        val artist = normalize(track.artist)
        val album = normalize(track.album)
        val albumArtist = normalize(track.albumArtist)
        val genre = normalize(track.genre)
        val fileName = normalize(track.fileName)
        val combined = "$title $artist $album $albumArtist $genre $fileName"

        if (!tokens.all { token -> combined.contains(token) }) return 0

        var score = 10
        when {
            title == normalizedQuery -> score += 120
            title.startsWith(normalizedQuery) -> score += 90
            title.contains(normalizedQuery) -> score += 65
        }
        when {
            artist == normalizedQuery -> score += 85
            artist.startsWith(normalizedQuery) -> score += 60
            artist.contains(normalizedQuery) -> score += 45
        }
        if (album.contains(normalizedQuery)) score += 30

        val primaryCombined = "$title $artist"
        if (tokens.all { token -> primaryCombined.contains(token) }) {
            score += 35
        }
        if (track.isAvailableLocally) score += 2
        return score
    }
}
