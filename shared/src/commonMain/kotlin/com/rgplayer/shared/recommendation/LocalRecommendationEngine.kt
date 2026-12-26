package com.rgplayer.shared.recommendation

import com.rgplayer.shared.model.RecommendedTrack
import com.rgplayer.shared.model.Track
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * 100% local, zero-API multi-signal Music Information Retrieval (MIR) & personal-taste
 * recommendation engine for RG Player Autoplay and "Up Next" suggestions.
 */
object LocalRecommendationEngine {

    private const val WEIGHT_BPM = 0.22f
    private const val WEIGHT_KEY = 0.16f
    private const val WEIGHT_AUDIO_BOTH = 0.16f
    private const val WEIGHT_AUDIO_SINGLE = 0.10f
    private const val WEIGHT_GENRE = 0.18f
    private const val WEIGHT_PLAYLIST = 0.20f
    private const val WEIGHT_ARTIST = 0.08f
    private const val WEIGHT_ERA = 0.08f

    private const val RECENT_PLAY_WINDOW_MS = 30L * 60L * 1000L // 30 minutes

    private val GENERIC_ARTISTS = setOf(
        "",
        "unknown",
        "unknown artist",
        "various",
        "various artists",
        "va",
    )

    private val GENRE_SPLIT_REGEX = Regex("[/,;&|•]+")
    private val ARTIST_SPLIT_REGEX = Regex(
        """(?i)\s*(?:feat\.?|ft\.?|featuring|with|&|,|;|\+|\bx\b|×|\band\b|\sو\s)\s*""",
    )
    private val CAMELOT_REGEX = Regex("""^0?([1-9]|1[0-2])\s*([AaBb])$""")
    private val STANDARD_KEY_REGEX = Regex(
        """^([A-Ga-g])\s*([#b]?)\s*([A-Za-z-]+)?$""",
    )

    internal data class CamelotKey(val number: Int, val isMajor: Boolean) {
        val code: String get() = "$number${if (isMajor) "B" else "A"}"
    }

    private data class ScoredReason(val priority: Float, val label: String)

    private enum class GenreFamily {
        ROCK,
        ELECTRONIC,
        POP,
        HIPHOP_RNB,
        CLASSICAL_ACOUSTIC,
        PERSIAN_TRADITIONAL,
    }

    private val GENRE_FAMILY_KEYWORDS: Map<GenreFamily, Set<String>> = mapOf(
        GenreFamily.ROCK to setOf(
            "rock", "alt-rock", "alt rock", "alternative", "alternative rock", "indie", "indie rock",
            "indie pop", "grunge", "metal", "heavy metal", "hard rock", "punk", "post-punk",
            "post-rock", "progressive rock", "prog rock", "classic rock", "shoegaze", "britpop",
            "psychedelic", "psychedelic rock", "garage rock", "emo", "nu metal", "pop rock",
            "persian rock", "iranian rock", "راک",
        ),
        GenreFamily.ELECTRONIC to setOf(
            "electronic", "electro", "electronica", "house", "deep house", "tech house", "techno",
            "synthwave", "retrowave", "darksynth", "vaporwave", "edm", "trance", "drum and bass",
            "dnb", "dubstep", "ambient", "idm", "chillwave", "downtempo", "lo-fi", "lofi",
            "trip-hop", "club", "synthpop", "synth-pop", "electro-pop", "electropop", "nu-disco",
            "الکترونیک",
        ),
        GenreFamily.POP to setOf(
            "pop", "synthpop", "synth-pop", "dance", "dance-pop", "electro-pop", "electropop",
            "indie pop", "dream pop", "k-pop", "kpop", "art pop", "chamber pop", "teen pop",
            "disco", "nu-disco", "pop rock", "persian pop", "iranian pop", "پاپ", "پاپ ایرانی",
            "پاپ فارسی",
        ),
        GenreFamily.HIPHOP_RNB to setOf(
            "hip-hop", "hip hop", "hiphop", "rap", "trap", "r&b", "rnb", "soul", "neo-soul",
            "funk", "boom bap", "drill", "grime", "afrobeats", "persian rap", "iranian rap",
            "رپ", "رپ فارسی", "هیپ هاپ",
        ),
        GenreFamily.CLASSICAL_ACOUSTIC to setOf(
            "classical", "soundtrack", "ost", "score", "film score", "instrumental", "acoustic",
            "folk", "singer-songwriter", "piano", "neoclassical", "orchestral", "jazz", "blues",
            "bossa nova", "chamber", "کلاسیک", "بی کلام",
        ),
        GenreFamily.PERSIAN_TRADITIONAL to setOf(
            "persian", "iranian", "persian pop", "iranian pop", "persian traditional",
            "traditional", "sonati", "sonnati", "dastgah", "persian rock", "iranian rock",
            "persian classical", "persian rap", "iranian rap", "farsi", "tar", "setar", "santur",
            "sufi", "persian fusion", "سنتی", "موسیقی سنتی", "پاپ ایرانی", "پاپ فارسی",
            "رپ فارسی", "ایرانی", "فارسی",
        ),
    )

    // Pitch class (C=0..B=11) -> Major Camelot Wheel number (B ring)
    private val MAJOR_PC_TO_CAMELOT = intArrayOf(
        8,  // C  -> 8B
        3,  // C#/Db -> 3B
        10, // D  -> 10B
        5,  // D#/Eb -> 5B
        12, // E  -> 12B
        7,  // F  -> 7B
        2,  // F#/Gb -> 2B
        9,  // G  -> 9B
        4,  // G#/Ab -> 4B
        11, // A  -> 11B
        6,  // A#/Bb -> 6B
        1,  // B  -> 1B
    )

    fun recommendNext(
        seedTrack: Track,
        candidates: List<Track>,
        recentHistory: List<Track> = emptyList(),
        playlistMemberships: Map<String, Set<String>> = emptyMap(),
        limit: Int = 10,
        excludedTrackIds: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis(),
    ): List<RecommendedTrack> {
        if (limit <= 0 || candidates.isEmpty()) return emptyList()

        val seedKey = parseCamelotKey(seedTrack.musicalKey)
        val seedGenreTokens = parseGenreTokens(seedTrack.genre)
        val seedGenreFamilies = resolveGenreFamilies(seedGenreTokens)
        val seedPlaylists = playlistMemberships[seedTrack.id].orEmpty()
        val seedArtists = parseArtistTokens(seedTrack.artist)
        val seedPrimaryArtist = seedArtists.firstOrNull().orEmpty()

        // Chronological history (newest at end, matching QueueManager.history)
        val recentArtistCooldownSet = recentHistory
            .takeLast(2)
            .mapNotNull { parseArtistTokens(it.artist).firstOrNull() }
            .filter { it !in GENERIC_ARTISTS }
            .toSet()

        val recentHistoryLastIndex = HashMap<String, Int>(recentHistory.size)
        recentHistory.forEachIndexed { index, track ->
            recentHistoryLastIndex[track.id] = index
        }

        val scored = ArrayList<RecommendedTrack>(candidates.size)
        val seenIds = HashSet<String>(candidates.size)

        for (candidate in candidates) {
            if (candidate.id == seedTrack.id) continue
            if (candidate.id in excludedTrackIds) continue
            if (!candidate.isAvailableLocally) continue
            if (!seenIds.add(candidate.id)) continue

            val rec = scoreCandidate(
                seedTrack = seedTrack,
                candidate = candidate,
                seedKey = seedKey,
                seedGenreTokens = seedGenreTokens,
                seedGenreFamilies = seedGenreFamilies,
                seedPlaylists = seedPlaylists,
                seedArtists = seedArtists,
                seedPrimaryArtist = seedPrimaryArtist,
                candidatePlaylists = playlistMemberships[candidate.id].orEmpty(),
                recentArtistCooldownSet = recentArtistCooldownSet,
                recentHistoryLastIndex = recentHistoryLastIndex,
                recentHistorySize = recentHistory.size,
                nowMs = nowMs,
            )
            scored.add(rec)
        }

        return scored
            .sortedWith(
                compareByDescending<RecommendedTrack> { it.score }
                    .thenByDescending { it.track.playCount - it.track.skipCount }
                    .thenBy { it.track.id },
            )
            .take(limit)
    }

    fun pickNextAutoplayTrack(
        seedTrack: Track,
        candidates: List<Track>,
        recentHistory: List<Track> = emptyList(),
        playlistMemberships: Map<String, Set<String>> = emptyMap(),
        excludedTrackIds: Set<String> = emptySet(),
        diversityTopK: Int = 1,
        random: Random = Random.Default,
        nowMs: Long = System.currentTimeMillis(),
    ): RecommendedTrack? {
        val topK = diversityTopK.coerceAtLeast(1)
        val ranked = recommendNext(
            seedTrack = seedTrack,
            candidates = candidates,
            recentHistory = recentHistory,
            playlistMemberships = playlistMemberships,
            limit = topK,
            excludedTrackIds = excludedTrackIds,
            nowMs = nowMs,
        )
        if (ranked.isEmpty()) return null
        if (topK == 1 || ranked.size == 1) return ranked.first()

        // Weighted sampling across top-K using squared scores so top matches dominate while staying fresh
        var totalWeight = 0.0
        val weights = DoubleArray(ranked.size) { idx ->
            val s = ranked[idx].score.toDouble().coerceAtLeast(0.01)
            val w = s * s
            totalWeight += w
            w
        }
        var target = random.nextDouble() * totalWeight
        for (i in ranked.indices) {
            target -= weights[i]
            if (target <= 0.0) return ranked[i]
        }
        return ranked.first()
    }

    private fun scoreCandidate(
        seedTrack: Track,
        candidate: Track,
        seedKey: CamelotKey?,
        seedGenreTokens: List<Pair<String, String>>,
        seedGenreFamilies: Set<GenreFamily>,
        seedPlaylists: Set<String>,
        seedArtists: List<String>,
        seedPrimaryArtist: String,
        candidatePlaylists: Set<String>,
        recentArtistCooldownSet: Set<String>,
        recentHistoryLastIndex: Map<String, Int>,
        recentHistorySize: Int,
        nowMs: Long,
    ): RecommendedTrack {
        var weightedSum = 0f
        var activeWeight = 0f
        val reasons = ArrayList<ScoredReason>(6)

        // 1. BPM / Tempo Continuity (Gaussian + half-time / double-time harmonic folding)
        val seedBpm = seedTrack.bpm
        val candBpm = candidate.bpm
        if (seedBpm != null && candBpm != null && seedBpm > 0f && candBpm > 0f) {
            val directDiff = abs(seedBpm - candBpm).toDouble()
            val directSim = exp(-0.5 * (directDiff / 12.0) * (directDiff / 12.0)).toFloat()

            val doubleFoldDiff = abs(seedBpm - candBpm * 0.5f).toDouble()
            val doubleSim = 0.85f * exp(-0.5 * (doubleFoldDiff / 12.0) * (doubleFoldDiff / 12.0)).toFloat()

            val halfFoldDiff = abs(seedBpm * 0.5f - candBpm).toDouble()
            val halfSim = 0.85f * exp(-0.5 * (halfFoldDiff / 12.0) * (halfFoldDiff / 12.0)).toFloat()

            val foldedSim = max(doubleSim, halfSim)
            val bpmSim = max(directSim, foldedSim)

            weightedSum += bpmSim * WEIGHT_BPM
            activeWeight += WEIGHT_BPM

            if (bpmSim >= 0.72f) {
                val label = if (directSim >= foldedSim) {
                    "Similar BPM (${candBpm.roundToInt()})"
                } else {
                    "Half/double-time BPM (${candBpm.roundToInt()})"
                }
                reasons.add(ScoredReason(bpmSim * WEIGHT_BPM, label))
            }
        }

        // 2. Harmonic Musical Key Compatibility (Camelot Wheel)
        val candKey = parseCamelotKey(candidate.musicalKey)
        if (seedKey != null && candKey != null) {
            val keySim = camelotCompatibility(seedKey, candKey)
            weightedSum += keySim * WEIGHT_KEY
            activeWeight += WEIGHT_KEY

            if (keySim >= 0.80f) {
                reasons.add(ScoredReason(keySim * WEIGHT_KEY, "Harmonic key (${candKey.code})"))
            }
        }

        // 3. Audio Energy & Brightness Continuity
        val energySim = if (seedTrack.energy != null && candidate.energy != null) {
            val d = (seedTrack.energy - candidate.energy).toDouble()
            exp(-0.5 * (d / 0.28) * (d / 0.28)).toFloat()
        } else {
            null
        }
        val brightnessSim = if (seedTrack.brightness != null && candidate.brightness != null) {
            val d = (seedTrack.brightness - candidate.brightness).toDouble()
            exp(-0.5 * (d / 0.30) * (d / 0.30)).toFloat()
        } else {
            null
        }
        if (energySim != null && brightnessSim != null) {
            val audioSim = 0.60f * energySim + 0.40f * brightnessSim
            weightedSum += audioSim * WEIGHT_AUDIO_BOTH
            activeWeight += WEIGHT_AUDIO_BOTH
            if (audioSim >= 0.78f) {
                reasons.add(ScoredReason(audioSim * WEIGHT_AUDIO_BOTH, "Similar energy"))
            }
        } else if (energySim != null) {
            weightedSum += energySim * WEIGHT_AUDIO_SINGLE
            activeWeight += WEIGHT_AUDIO_SINGLE
            if (energySim >= 0.78f) {
                reasons.add(ScoredReason(energySim * WEIGHT_AUDIO_SINGLE, "Similar energy"))
            }
        } else if (brightnessSim != null) {
            weightedSum += brightnessSim * WEIGHT_AUDIO_SINGLE
            activeWeight += WEIGHT_AUDIO_SINGLE
            if (brightnessSim >= 0.78f) {
                reasons.add(ScoredReason(brightnessSim * WEIGHT_AUDIO_SINGLE, "Similar tone"))
            }
        }

        // 4. Genre & Genre-Family Affinity
        val candGenreTokens = parseGenreTokens(candidate.genre)
        if (seedGenreTokens.isNotEmpty() && candGenreTokens.isNotEmpty()) {
            val seedNormSet = seedGenreTokens.map { it.first }.toSet()
            val candNormSet = candGenreTokens.map { it.first }.toSet()
            val exactOverlap = seedNormSet.intersect(candNormSet)
            val genreSim: Float
            if (exactOverlap.isNotEmpty()) {
                val unionSize = seedNormSet.union(candNormSet).size
                val jaccard = exactOverlap.size.toFloat() / unionSize.toFloat()
                genreSim = (0.85f + 0.15f * jaccard).coerceIn(0f, 1f)
                val displayGenre = candGenreTokens.firstOrNull { it.first in exactOverlap }?.second
                    ?: candidate.genre.trim()
                reasons.add(ScoredReason(genreSim * WEIGHT_GENRE, "Genre: $displayGenre"))
            } else {
                val candFamilies = resolveGenreFamilies(candGenreTokens)
                val sharedFamilies = seedGenreFamilies.intersect(candFamilies)
                if (sharedFamilies.isNotEmpty()) {
                    val unionSize = seedGenreFamilies.union(candFamilies).size
                    val famJaccard = sharedFamilies.size.toFloat() / unionSize.toFloat()
                    genreSim = (0.60f + 0.20f * famJaccard).coerceIn(0f, 1f)
                    reasons.add(ScoredReason(genreSim * WEIGHT_GENRE, "Genre: ${candGenreTokens.first().second}"))
                } else {
                    genreSim = 0.08f
                }
            }
            weightedSum += genreSim * WEIGHT_GENRE
            activeWeight += WEIGHT_GENRE
        }

        // 5. Playlist Co-occurrence (Local Collaborative Filtering via Jaccard similarity)
        if (seedPlaylists.isNotEmpty()) {
            val sharedPlaylists = seedPlaylists.intersect(candidatePlaylists)
            val playlistSim = if (sharedPlaylists.isNotEmpty()) {
                val unionSize = seedPlaylists.union(candidatePlaylists).size
                val jaccard = sharedPlaylists.size.toFloat() / unionSize.toFloat()
                0.45f + 0.55f * jaccard
            } else {
                0f
            }
            weightedSum += playlistSim * WEIGHT_PLAYLIST
            activeWeight += WEIGHT_PLAYLIST

            if (sharedPlaylists.isNotEmpty()) {
                reasons.add(ScoredReason(playlistSim * WEIGHT_PLAYLIST + 0.01f, "Same playlist vibe"))
            }
        }

        // 6. Artist & Collaborator Affinity + Anti-Repetition Cooldown
        val candArtists = parseArtistTokens(candidate.artist)
        val candPrimaryArtist = candArtists.firstOrNull().orEmpty()
        val isExactSamePrimaryAsSeed =
            seedPrimaryArtist !in GENERIC_ARTISTS && candPrimaryArtist == seedPrimaryArtist
        val isInRecentArtistCooldown =
            candPrimaryArtist !in GENERIC_ARTISTS && candPrimaryArtist in recentArtistCooldownSet

        val sharedCollaborators = seedArtists
            .filter { it !in GENERIC_ARTISTS }
            .toSet()
            .intersect(candArtists.filter { it !in GENERIC_ARTISTS }.toSet())

        if (!isInRecentArtistCooldown && sharedCollaborators.isNotEmpty()) {
            if (!isExactSamePrimaryAsSeed) {
                // Featured / collaborator artist — strong affinity without artist repetition!
                weightedSum += 0.92f * WEIGHT_ARTIST
                activeWeight += WEIGHT_ARTIST
                reasons.add(ScoredReason(0.92f * WEIGHT_ARTIST, "Related artist"))
            } else {
                // Exact same primary artist as seed (not in recent history): modest affinity, cooled below
                weightedSum += 0.55f * WEIGHT_ARTIST
                activeWeight += WEIGHT_ARTIST
            }
        } else if (
            seedTrack.album.isNotBlank() &&
            candidate.album.isNotBlank() &&
            seedTrack.album.equals(candidate.album, ignoreCase = true) &&
            !isInRecentArtistCooldown
        ) {
            weightedSum += 0.65f * WEIGHT_ARTIST
            activeWeight += WEIGHT_ARTIST
        }

        // 7. Release Era / Decade Proximity
        val seedYear = seedTrack.year
        val candYear = candidate.year
        if (seedYear != null && candYear != null && seedYear in 1900..2100 && candYear in 1900..2100) {
            val yearDiff = abs(seedYear - candYear).toDouble()
            val effectiveDiff = max(0.0, yearDiff - 2.0)
            val eraSim = exp(-0.5 * (effectiveDiff / 13.0) * (effectiveDiff / 13.0)).toFloat()
            weightedSum += eraSim * WEIGHT_ERA
            activeWeight += WEIGHT_ERA

            if (yearDiff <= 6.0) {
                val decade = (candYear / 10) * 10
                reasons.add(ScoredReason(eraSim * WEIGHT_ERA, "Same era (${decade}s)"))
            }
        }

        // Normalized content/vibe base score in 0..1 (only dividing by active available weights!)
        var baseScore = if (activeWeight > 0f) {
            (weightedSum / activeWeight).coerceIn(0f, 1f)
        } else {
            0.45f
        }

        // 8. Behavioral & Anti-Repetition Modifiers
        var modifier = 1.0f

        // Artist anti-repetition cooldown: prevents Autoplay from looping one artist back-to-back
        modifier *= when {
            isInRecentArtistCooldown -> 0.32f
            isExactSamePrimaryAsSeed -> 0.72f
            else -> 1.0f
        }

        // Listening completion / skip preference
        val totalInteractions = candidate.playCount + candidate.skipCount
        if (totalInteractions > 0) {
            if (candidate.skipCount > candidate.playCount) {
                val excessSkipRatio = (candidate.skipCount - candidate.playCount).toFloat() /
                    (totalInteractions + 1).toFloat()
                modifier *= (1.0f - 0.60f * excessSkipRatio).coerceIn(0.35f, 1.0f)
            } else if (candidate.playCount > candidate.skipCount) {
                // Soft ceiling-preserving completion boost so top candidates never saturate and tie at 1.0
                val netCompletion = (candidate.playCount - candidate.skipCount).toFloat() /
                    (totalInteractions + 2).toFloat()
                baseScore += (1.0f - baseScore) * (0.22f * netCompletion)
            }
        }

        // Recency penalty (recentHistory membership + played within last 30 minutes)
        var recencyMult = 1.0f
        val histIdx = recentHistoryLastIndex[candidate.id]
        if (histIdx != null) {
            val stepsAgo = recentHistorySize - histIdx
            recencyMult = when {
                stepsAgo <= 5 -> 0.15f
                stepsAgo <= 15 -> 0.30f
                else -> 0.50f
            }
        }
        val lastPlayed = candidate.lastPlayedAt
        if (lastPlayed != null) {
            val elapsed = nowMs - lastPlayed
            if (elapsed in 0L until RECENT_PLAY_WINDOW_MS) {
                val timeMult = 0.20f + 0.55f * (elapsed.toFloat() / RECENT_PLAY_WINDOW_MS.toFloat())
                recencyMult = min(recencyMult, timeMult)
            }
        }
        modifier *= recencyMult

        val finalScore = (baseScore * modifier).coerceIn(0f, 1f)

        // 9. Select 1–3 concise, transparent human-readable reason badges
        val topReasons = reasons
            .sortedByDescending { it.priority }
            .map { it.label }
            .distinct()
            .take(3)
            .ifEmpty {
                when {
                    candidate.playCount > candidate.skipCount && candidate.playCount >= 2 ->
                        listOf("Frequently played")
                    seedTrack.album.isNotBlank() && candidate.album.equals(seedTrack.album, ignoreCase = true) ->
                        listOf("Same album")
                    else ->
                        listOf("Library match")
                }
            }

        return RecommendedTrack(
            track = candidate,
            score = finalScore,
            reasons = topReasons,
        )
    }

    internal fun parseCamelotKey(rawKey: String?): CamelotKey? {
        if (rawKey.isNullOrBlank()) return null
        val cleaned = rawKey.trim()
            .replace('♯', '#')
            .replace('♭', 'b')
            .replace(Regex("\\s+"), " ")

        CAMELOT_REGEX.matchEntire(cleaned)?.let { match ->
            val num = match.groupValues[1].toIntOrNull() ?: return null
            val isMajor = match.groupValues[2].equals("B", ignoreCase = true)
            return CamelotKey(num, isMajor)
        }

        STANDARD_KEY_REGEX.matchEntire(cleaned)?.let { match ->
            val note = match.groupValues[1].uppercase()
            val accidental = match.groupValues[2]
            val quality = match.groupValues[3]

            val basePc = when (note) {
                "C" -> 0
                "D" -> 2
                "E" -> 4
                "F" -> 5
                "G" -> 7
                "A" -> 9
                "B" -> 11
                else -> return null
            }
            val accOffset = when (accidental) {
                "#" -> 1
                "b" -> -1
                else -> 0
            }
            val pc = ((basePc + accOffset) % 12 + 12) % 12

            val isMinor = when {
                quality == "m" || quality == "-" -> true
                quality == "M" || quality.isEmpty() -> false
                quality.equals("min", ignoreCase = true) ||
                    quality.equals("minor", ignoreCase = true) ||
                    quality.equals("moll", ignoreCase = true) -> true
                quality.equals("maj", ignoreCase = true) ||
                    quality.equals("major", ignoreCase = true) ||
                    quality.equals("dur", ignoreCase = true) -> false
                else -> return null
            }

            val camelotNumber = if (isMinor) {
                // Minor key shares its Camelot wheel number with its relative major (+3 semitones)
                MAJOR_PC_TO_CAMELOT[(pc + 3) % 12]
            } else {
                MAJOR_PC_TO_CAMELOT[pc]
            }
            return CamelotKey(camelotNumber, isMajor = !isMinor)
        }

        return null
    }

    private fun camelotCompatibility(a: CamelotKey, b: CamelotKey): Float {
        val rawDiff = abs(a.number - b.number)
        val ringDist = min(rawDiff, 12 - rawDiff)
        val sameMode = a.isMajor == b.isMajor

        return when {
            ringDist == 0 && sameMode -> 1.00f
            ringDist == 0 && !sameMode -> 0.85f // Relative major/minor (e.g. 8A <-> 8B)
            ringDist == 1 && sameMode -> 0.85f  // Adjacent on Camelot wheel (±1 step)
            ringDist == 1 && !sameMode -> 0.65f // Diagonal adjacent
            ringDist == 2 && sameMode -> 0.55f  // Energy boost/drop (±2 steps)
            ringDist == 2 && !sameMode -> 0.40f
            else -> 0.20f                       // Clashing harmonic distance
        }
    }

    /** Returns pairs of (normalizedLowerToken, displayToken). */
    private fun parseGenreTokens(rawGenre: String): List<Pair<String, String>> {
        if (rawGenre.isBlank()) return emptyList()
        val protected = rawGenre
            .replace(Regex("(?i)\\br\\s*&\\s*b\\b"), "R_AND_B")
            .replace(Regex("(?i)\\bdrum\\s*&\\s*bass\\b"), "DRUM_AND_BASS")
        return protected
            .split(GENRE_SPLIT_REGEX)
            .map {
                it.trim()
                    .replace("R_AND_B", "R&B")
                    .replace("DRUM_AND_BASS", "Drum & Bass")
            }
            .filter { it.isNotBlank() }
            .map { display ->
                val norm = display.lowercase().replace(Regex("\\s+"), " ")
                norm to display
            }
            .distinctBy { it.first }
    }

    private fun resolveGenreFamilies(tokens: List<Pair<String, String>>): Set<GenreFamily> {
        if (tokens.isEmpty()) return emptySet()
        val families = HashSet<GenreFamily>()
        for ((norm, _) in tokens) {
            for ((family, keywords) in GENRE_FAMILY_KEYWORDS) {
                if (norm in keywords || keywords.any { kw -> kw.length >= 4 && norm.contains(kw) }) {
                    families.add(family)
                }
            }
        }
        return families
    }

    private fun parseArtistTokens(rawArtist: String): List<String> {
        if (rawArtist.isBlank()) return emptyList()
        return rawArtist
            .split(ARTIST_SPLIT_REGEX)
            .map { it.trim().lowercase().replace(Regex("\\s+"), " ") }
            .filter { it.isNotBlank() }
            .distinct()
    }
}
