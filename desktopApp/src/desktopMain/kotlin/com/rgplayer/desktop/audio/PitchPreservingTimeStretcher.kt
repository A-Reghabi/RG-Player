package com.rgplayer.desktop.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin WSOLA (Waveform Similarity Overlap-Add) pitch-preserving time-stretcher
 * for 16-bit signed little-endian PCM (mono or stereo).
 *
 * Preserves original vocal/instrument pitch at any playback speed in [0.5x .. 2.5x]
 * with zero external native dependencies and instant live speed switching.
 */
class PitchPreservingTimeStretcher(
    private val sampleRate: Int,
    private val channels: Int,
) {
    private val ch = channels.coerceIn(1, 2)
    // ~24 ms analysis/synthesis window (even number of frames)
    private val windowFrames: Int = ((sampleRate * 24) / 1000).coerceIn(512, 2048).let { it - (it % 2) }
    private val hopOutFrames: Int = windowFrames / 2
    private val searchRadius: Int = (hopOutFrames / 2).coerceAtLeast(64)

    private val hannWindow = FloatArray(windowFrames) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i.toDouble() / windowFrames.toDouble()))).toFloat()
    }

    // Sliding input PCM ring-style buffer (interleaved floats in [-1f, 1f])
    private var inBuf = FloatArray(windowFrames * 8 * ch)
    private var inFrames = 0
    private var readPosFrames = 0.0

    // Overlap-add tail from the previous synthesis window
    private val overlapTail = FloatArray(hopOutFrames * ch)
    // Reference waveform expected immediately after the previous chosen input window
    private val expectedNextRef = FloatArray(hopOutFrames)
    private var hasInitialized = false

    private var outByteBuf = ByteArray(hopOutFrames * ch * 2 * 4)

    fun reset() {
        inFrames = 0
        readPosFrames = 0.0
        overlapTail.fill(0f)
        expectedNextRef.fill(0f)
        hasInitialized = false
    }

    /**
     * Feeds a chunk of 16-bit little-endian PCM bytes and returns pitch-preserved output bytes
     * stretched to [speed] (e.g. 1.5f plays 50% faster at original pitch).
     * At 1.0x speed, returns [pcmBytes] directly with zero copy/overhead.
     */
    fun process(pcmBytes: ByteArray, length: Int, speed: Float): Pair<ByteArray, Int> {
        val clampedSpeed = speed.coerceIn(0.5f, 2.5f)
        if (abs(clampedSpeed - 1.0f) < 0.005f && !hasInitialized && inFrames == 0) {
            return pcmBytes to length
        }

        val frameBytes = ch * 2
        val newFrames = length / frameBytes
        if (newFrames <= 0) return outByteBuf to 0

        ensureInputCapacity(inFrames + newFrames)
        var byteIdx = 0
        var dstIdx = inFrames * ch
        for (f in 0 until newFrames) {
            for (c in 0 until ch) {
                val lo = pcmBytes[byteIdx].toInt() and 0xFF
                val hi = pcmBytes[byteIdx + 1].toInt()
                val sample = (hi shl 8) or lo
                inBuf[dstIdx++] = sample / 32768f
                byteIdx += 2
            }
        }
        inFrames += newFrames

        if (abs(clampedSpeed - 1.0f) < 0.005f) {
            // Drain ONLY unconsumed frames starting from readPosFrames so audio never repeats!
            val startFrame = readPosFrames.toInt().coerceIn(0, inFrames)
            val remainingFrames = (inFrames - startFrame).coerceAtLeast(0)
            val outBytesNeeded = remainingFrames * frameBytes
            ensureOutCapacity(outBytesNeeded)
            var outIdx = 0
            for (f in 0 until remainingFrames) {
                val inBase = (startFrame + f) * ch
                for (c in 0 until ch) {
                    val sample = if (hasInitialized && f < hopOutFrames) {
                        val w = hannWindow[f]
                        overlapTail[f * ch + c] + inBuf[inBase + c] * w
                    } else {
                        inBuf[inBase + c]
                    }
                    val v = (sample.coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767)
                    outByteBuf[outIdx++] = (v and 0xFF).toByte()
                    outByteBuf[outIdx++] = ((v shr 8) and 0xFF).toByte()
                }
            }
            reset()
            return outByteBuf to outIdx
        }

        val hopInFrames = hopOutFrames.toDouble() * clampedSpeed.toDouble()
        var outByteCount = 0

        val minRequiredFrames = windowFrames + searchRadius + 4
        while (inFrames - readPosFrames.toInt() >= minRequiredFrames) {
            val nominalPos = readPosFrames.toInt().coerceAtLeast(0)
            val bestPos = if (!hasInitialized) {
                nominalPos
            } else {
                findBestCorrelationOffset(nominalPos)
            }

            ensureOutCapacity(outByteCount + hopOutFrames * frameBytes)

            // Overlap-add first half of Hann-windowed new frame with previous tail
            for (f in 0 until hopOutFrames) {
                val w = hannWindow[f]
                val inBase = (bestPos + f) * ch
                val tailBase = f * ch
                for (c in 0 until ch) {
                    val sample = if (hasInitialized) {
                        overlapTail[tailBase + c] + inBuf[inBase + c] * w
                    } else {
                        inBuf[inBase + c]
                    }
                    val pcm = (sample.coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767)
                    outByteBuf[outByteCount++] = (pcm and 0xFF).toByte()
                    outByteBuf[outByteCount++] = ((pcm shr 8) and 0xFF).toByte()
                }
            }

            // Store second half as overlap tail for next iteration
            for (f in 0 until hopOutFrames) {
                val w = hannWindow[hopOutFrames + f]
                val inBase = (bestPos + hopOutFrames + f) * ch
                val tailBase = f * ch
                for (c in 0 until ch) {
                    overlapTail[tailBase + c] = inBuf[inBase + c] * w
                }
            }

            // Capture mono natural continuation waveform immediately after bestPos + hopOutFrames
            val refStart = bestPos + hopOutFrames
            val availableRef = (inFrames - refStart).coerceAtLeast(0)
            val refLen = min(hopOutFrames, availableRef)
            for (f in 0 until refLen) {
                val base = (refStart + f) * ch
                expectedNextRef[f] = if (ch == 2) {
                    0.5f * (inBuf[base] + inBuf[base + 1])
                } else {
                    inBuf[base]
                }
            }
            for (f in refLen until hopOutFrames) {
                expectedNextRef[f] = 0f
            }

            hasInitialized = true
            readPosFrames += hopInFrames

            // Compact consumed input buffer periodically to keep memory tiny
            val safeDrop = (readPosFrames.toInt() - searchRadius).coerceAtLeast(0)
            if (safeDrop >= windowFrames * 2) {
                val remaining = inFrames - safeDrop
                if (remaining > 0) {
                    inBuf.copyInto(inBuf, destinationOffset = 0, startIndex = safeDrop * ch, endIndex = inFrames * ch)
                }
                inFrames = remaining.coerceAtLeast(0)
                readPosFrames -= safeDrop
            }
        }

        return outByteBuf to outByteCount
    }

    /**
     * Flushes any buffered unconsumed input frames and overlap-add tail at end-of-stream so
     * short clips and track endings are never clipped.
     */
    fun flush(): Pair<ByteArray, Int> {
        val frameBytes = ch * 2
        val startFrame = readPosFrames.toInt().coerceIn(0, inFrames)
        val remainingFrames = (inFrames - startFrame).coerceAtLeast(0)
        val framesToEmit = if (hasInitialized) maxOf(remainingFrames, hopOutFrames) else remainingFrames
        if (framesToEmit <= 0) {
            reset()
            return outByteBuf to 0
        }
        val outBytesNeeded = framesToEmit * frameBytes
        ensureOutCapacity(outBytesNeeded)
        var outIdx = 0
        for (f in 0 until framesToEmit) {
            val hasInput = f < remainingFrames
            val inBase = (startFrame + f) * ch
            for (c in 0 until ch) {
                val sample = when {
                    hasInitialized && f < hopOutFrames && hasInput ->
                        overlapTail[f * ch + c] + inBuf[inBase + c] * hannWindow[f]
                    hasInitialized && f < hopOutFrames ->
                        overlapTail[f * ch + c]
                    hasInput ->
                        inBuf[inBase + c]
                    else -> 0f
                }
                val v = (sample.coerceIn(-1f, 1f) * 32767f).roundToInt().coerceIn(-32768, 32767)
                outByteBuf[outIdx++] = (v and 0xFF).toByte()
                outByteBuf[outIdx++] = ((v shr 8) and 0xFF).toByte()
            }
        }
        reset()
        return outByteBuf to outIdx
    }

    private fun findBestCorrelationOffset(nominalPos: Int): Int {
        val minPos = (nominalPos - searchRadius).coerceAtLeast(0)
        val maxPos = (nominalPos + searchRadius).coerceAtMost(inFrames - windowFrames - 1)
        if (maxPos <= minPos) return nominalPos.coerceIn(0, (inFrames - windowFrames).coerceAtLeast(0))

        // Stride-2 coarse search followed by fine local refinement for fast real-time CPU usage
        val compareLen = min(hopOutFrames, 384)
        var bestOffset = nominalPos.coerceIn(minPos, maxPos)
        var bestScore = Float.NEGATIVE_INFINITY

        var pos = minPos
        while (pos <= maxPos) {
            val score = correlationScore(pos, compareLen)
            if (score > bestScore) {
                bestScore = score
                bestOffset = pos
            }
            pos += 2
        }

        val refineStart = (bestOffset - 2).coerceAtLeast(minPos)
        val refineEnd = (bestOffset + 2).coerceAtMost(maxPos)
        for (p in refineStart..refineEnd) {
            val score = correlationScore(p, compareLen)
            if (score > bestScore) {
                bestScore = score
                bestOffset = p
            }
        }
        return bestOffset
    }

    private fun correlationScore(pos: Int, len: Int): Float {
        var dot = 0f
        var energyA = 1e-6f
        var energyB = 1e-6f
        var i = 0
        while (i < len) {
            val ref = expectedNextRef[i]
            val idx = (pos + i) * ch
            val cand = if (ch == 2) 0.5f * (inBuf[idx] + inBuf[idx + 1]) else inBuf[idx]
            dot += ref * cand
            energyA += ref * ref
            energyB += cand * cand
            i += 2
        }
        return dot / kotlin.math.sqrt(energyA * energyB)
    }

    private fun ensureInputCapacity(requiredFrames: Int) {
        val requiredFloats = requiredFrames * ch
        if (requiredFloats <= inBuf.size) return
        var newSize = inBuf.size * 2
        while (newSize < requiredFloats) newSize *= 2
        inBuf = inBuf.copyOf(newSize)
    }

    private fun ensureOutCapacity(requiredBytes: Int) {
        if (requiredBytes <= outByteBuf.size) return
        var newSize = outByteBuf.size * 2
        while (newSize < requiredBytes) newSize *= 2
        outByteBuf = outByteBuf.copyOf(newSize)
    }
}
