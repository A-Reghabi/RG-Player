package com.rgplayer.shared.recommendation

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ExtractedAudioFeatures(
    val bpm: Float?,
    val energy: Float,
    val brightness: Float,
)

/**
 * Pure-Kotlin local MIR (Music Information Retrieval) audio-feature DSP analyzer.
 * Operates completely offline on mono normalized float PCM buffers (`-1f..1f`).
 */
object LocalAudioAnalyzer {
    private const val MIN_BPM = 65.0
    private const val MAX_BPM = 185.0
    private const val HOP_SECONDS = 0.0116 // ~512 samples @ 44.1 kHz, ~256 @ 22.05 kHz
    private const val MIN_SECONDS_FOR_BPM = 2.5

    fun analyzePcm(samples: FloatArray, sampleRate: Int): ExtractedAudioFeatures {
        if (samples.isEmpty() || sampleRate <= 0) {
            return ExtractedAudioFeatures(bpm = null, energy = 0f, brightness = 0f)
        }

        // Remove DC offset so RMS and zero-crossing rate remain unbiased
        var meanSum = 0.0
        for (i in samples.indices) {
            meanSum += samples[i].toDouble()
        }
        val dcOffset = (meanSum / samples.size).toFloat()

        // 1. Frame-wise RMS loudness + short-time energy envelope
        val hopSize = (sampleRate * HOP_SECONDS).roundToInt().coerceAtLeast(16)
        val frameSize = (hopSize * 2).coerceAtLeast(32)
        val numFrames = if (samples.size >= frameSize) {
            ((samples.size - frameSize) / hopSize) + 1
        } else {
            1
        }

        val frameRms = DoubleArray(numFrames)
        var sumSqFrameRms = 0.0
        if (samples.size >= frameSize) {
            for (f in 0 until numFrames) {
                val start = f * hopSize
                val end = start + frameSize
                var acc = 0.0
                for (i in start until end) {
                    val v = (samples[i] - dcOffset).toDouble()
                    acc += v * v
                }
                val rms = sqrt(acc / frameSize)
                frameRms[f] = rms
                sumSqFrameRms += rms * rms
            }
        } else {
            var acc = 0.0
            for (i in samples.indices) {
                val v = (samples[i] - dcOffset).toDouble()
                acc += v * v
            }
            val rms = sqrt(acc / samples.size)
            frameRms[0] = rms
            sumSqFrameRms = rms * rms
        }

        val overallRms = sqrt(sumSqFrameRms / numFrames).toFloat()
        val energy = (overallRms * 3.2f).coerceIn(0f, 1f)

        // 2. Spectral Brightness: normalized Zero-Crossing Rate + high-frequency first-difference energy ratio
        val brightness = computeBrightness(samples, dcOffset, sampleRate)

        // 3. Tempo (BPM) estimation via half-wave rectified onset strength autocorrelation
        val bpm = estimateBpm(frameRms, sampleRate, hopSize)

        return ExtractedAudioFeatures(
            bpm = bpm,
            energy = energy,
            brightness = brightness,
        )
    }

    /**
     * Decodes interleaved signed 16-bit little-endian PCM bytes into a mono normalized float array (`-1f..1f`),
     * capped at [maxSamples] frames (~30 seconds at 44.1 kHz by default).
     */
    fun decode16BitLeToMonoFloat(
        pcmBytes: ByteArray,
        channels: Int,
        maxSamples: Int = 44100 * 30,
    ): FloatArray {
        val ch = channels.coerceAtLeast(1)
        val bytesPerFrame = ch * 2
        if (pcmBytes.size < bytesPerFrame || maxSamples <= 0) {
            return FloatArray(0)
        }
        val totalFrames = pcmBytes.size / bytesPerFrame
        val outFrames = min(totalFrames, maxSamples)
        val output = FloatArray(outFrames)
        val invScale = 1.0f / 32768.0f

        for (frame in 0 until outFrames) {
            val base = frame * bytesPerFrame
            var sum = 0f
            for (c in 0 until ch) {
                val offset = base + c * 2
                val lo = pcmBytes[offset].toInt() and 0xFF
                val hi = pcmBytes[offset + 1].toInt() // preserve sign bit
                val sample16 = (hi shl 8) or lo
                sum += sample16 * invScale
            }
            output[frame] = (sum / ch).coerceIn(-1f, 1f)
        }
        return output
    }

    private fun computeBrightness(
        samples: FloatArray,
        dcOffset: Float,
        sampleRate: Int,
    ): Float {
        if (samples.size < 2) return 0f

        var zeroCrossings = 0
        var totalEnergy = 0.0
        var diffEnergy = 0.0

        var prev = (samples[0] - dcOffset).toDouble()
        totalEnergy += prev * prev

        for (i in 1 until samples.size) {
            val curr = (samples[i] - dcOffset).toDouble()
            totalEnergy += curr * curr
            val diff = curr - prev
            diffEnergy += diff * diff
            if ((prev >= 0.0 && curr < 0.0) || (prev < 0.0 && curr >= 0.0)) {
                zeroCrossings++
            }
            prev = curr
        }

        if (totalEnergy <= 1e-12) return 0f

        // Convert both ZCR and first-difference energy ratio into sample-rate-invariant effective Hz
        val zcrPerSample = zeroCrossings.toDouble() / (samples.size - 1)
        val zcrHz = zcrPerSample * sampleRate * 0.5
        val zcrNorm = (zcrHz / 4000.0).coerceIn(0.0, 1.0)

        val hfRatio = sqrt(diffEnergy / totalEnergy)
        val hfEffectiveHz = hfRatio * (sampleRate / (2.0 * PI))
        val hfNorm = (hfEffectiveHz / 4000.0).coerceIn(0.0, 1.0)

        return (0.45 * zcrNorm + 0.55 * hfNorm).toFloat().coerceIn(0f, 1f)
    }

    private fun estimateBpm(
        frameRms: DoubleArray,
        sampleRate: Int,
        hopSize: Int,
    ): Float? {
        val frameRate = sampleRate.toDouble() / hopSize.toDouble()
        val n = frameRms.size
        if (n < (frameRate * MIN_SECONDS_FOR_BPM).roundToInt()) {
            return null
        }

        // Log-compressed amplitude envelope -> positive first-difference (half-wave rectified onset strength)
        val onset = DoubleArray(n)
        var prevLog = ln(1.0 + 10.0 * frameRms[0])
        for (i in 1 until n) {
            val currLog = ln(1.0 + 10.0 * frameRms[i])
            val delta = currLog - prevLog
            onset[i] = if (delta > 0.0) delta else 0.0
            prevLog = currLog
        }

        // Remove local moving average (~0.35 s window) and half-wave rectify to isolate sharp rhythmic transients
        val halfWin = (frameRate * 0.175).roundToInt().coerceAtLeast(3)
        val prefix = DoubleArray(n + 1)
        for (i in 0 until n) {
            prefix[i + 1] = prefix[i] + onset[i]
        }

        val whitened = DoubleArray(n)
        var whitenedSum = 0.0
        for (i in 0 until n) {
            val lo = max(0, i - halfWin)
            val hi = min(n, i + halfWin + 1)
            val localMean = (prefix[hi] - prefix[lo]) / (hi - lo)
            val v = max(0.0, onset[i] - localMean)
            whitened[i] = v
            whitenedSum += v
        }

        // Subtract global mean for unbiased zero-mean autocorrelation
        val globalMean = whitenedSum / n
        var varianceSum = 0.0
        for (i in 0 until n) {
            val centered = whitened[i] - globalMean
            whitened[i] = centered
            varianceSum += centered * centered
        }
        val variance = varianceSum / n
        if (variance < 1e-7) {
            return null
        }

        val minLag = floor(frameRate * 60.0 / MAX_BPM).toInt().coerceAtLeast(1)
        val maxLag = ceil(frameRate * 60.0 / MIN_BPM).toInt()
        if (maxLag >= n - 2 || minLag >= maxLag) {
            return null
        }

        val maxComputedLag = min(n - 2, maxLag * 3 + 2)
        val ac = DoubleArray(maxComputedLag + 1)
        ac[0] = 1.0
        for (lag in 1..maxComputedLag) {
            val count = n - lag
            var dot = 0.0
            for (i in 0 until count) {
                dot += whitened[i] * whitened[i + lag]
            }
            ac[lag] = dot / (count * variance)
        }

        fun acPos(lag: Int): Double = if (lag in 1..maxComputedLag) max(0.0, ac[lag]) else 0.0

        // Harmonic comb scoring + perceptual tempo prior (centered at 120 BPM) to avoid octave errors
        val scores = DoubleArray(maxLag + 1)
        var bestLag = -1
        var bestScore = Double.NEGATIVE_INFINITY
        var scoreSum = 0.0
        var lagCount = 0

        for (lag in minLag..maxLag) {
            val candidateBpm = frameRate * 60.0 / lag
            val base = acPos(lag)
            val doubleLagSupport = acPos(lag * 2)
            val tripleLagSupport = acPos(lag * 3)
            val halfLagSupport = max(acPos(lag / 2), acPos((lag + 1) / 2))

            var combined = base * 0.70 + doubleLagSupport * 0.25 + tripleLagSupport * 0.05

            // If half-lag (double BPM) also resonates strongly inside our valid tempo range,
            // attenuate this sub-harmonic so we don't mistakenly halve a fast tempo (e.g. 140 -> 70).
            if (candidateBpm * 2.0 <= MAX_BPM && base > 0.0 && halfLagSupport > 0.65 * base) {
                combined *= 0.85
            }

            // Mild log-normal perceptual tempo prior centered at 120 BPM
            val logDist = ln(candidateBpm / 120.0)
            val tempoPrior = 0.80 + 0.20 * exp(-0.5 * (logDist / 0.55) * (logDist / 0.55))
            val weighted = combined * tempoPrior

            scores[lag] = weighted
            scoreSum += weighted
            lagCount++

            if (weighted > bestScore) {
                bestScore = weighted
                bestLag = lag
            }
        }

        if (bestLag < minLag || lagCount == 0) {
            return null
        }

        // Confidence check against noise floor
        val meanScore = scoreSum / lagCount
        val rawPeakAc = ac[bestLag]
        if (rawPeakAc < 0.08 || bestScore <= meanScore * 1.22) {
            return null
        }

        // Parabolic peak interpolation around bestLag for sub-frame BPM accuracy
        var refinedLag = bestLag.toDouble()
        if (bestLag > minLag && bestLag < maxLag) {
            val yPrev = ac[bestLag - 1]
            val yCurr = ac[bestLag]
            val yNext = ac[bestLag + 1]
            val denom = yPrev - 2.0 * yCurr + yNext
            if (denom < -1e-9) {
                val shift = (0.5 * (yPrev - yNext) / denom).coerceIn(-0.5, 0.5)
                refinedLag += shift
            }
        }

        val estimatedBpm = frameRate * 60.0 / refinedLag
        if (!estimatedBpm.isFinite() || estimatedBpm < MIN_BPM - 2.0 || estimatedBpm > MAX_BPM + 2.0) {
            return null
        }

        // Round to nearest 0.5 BPM
        return ((estimatedBpm * 2.0).roundToInt() / 2.0f)
    }
}
