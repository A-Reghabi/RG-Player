package com.rgplayer.desktop.audio

import com.rgplayer.shared.model.PlaybackState
import com.rgplayer.shared.model.Track
import com.rgplayer.shared.playback.AudioPlayerEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.BooleanControl
import javax.sound.sampled.DataLine
import javax.sound.sampled.FloatControl
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.UnsupportedAudioFileException
import kotlin.math.log10

/**
 * Native Windows / macOS / Linux JVM audio engine built on JavaSound ([AudioSystem] + [SourceDataLine]),
 * supporting WAV, AIFF, MP3 (mp3spi), OGG Vorbis (vorbisspi), and FLAC (JavaSound SPI + direct
 * `org.jflac.FLACDecoder` fallback for 16-bit and 24-bit streams).
 */
class DesktopAudioPlayerEngine : AudioPlayerEngine {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val released = AtomicBoolean(false)
    private val playbackGeneration = AtomicLong(0L)
    private val stateLock = Any()
    private val pauseLock = ReentrantLock()
    private val pauseCondition = pauseLock.newCondition()

    private val _playbackState = MutableStateFlow(PlaybackState())
    override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    override var onTrackCompleted: (() -> Unit)? = null
    override var onNextRequested: (() -> Unit)? = null
    override var onPreviousRequested: (() -> Unit)? = null

    @Volatile
    private var currentTrack: Track? = null

    @Volatile
    private var playbackJob: Job? = null

    @Volatile
    private var activeLine: SourceDataLine? = null

    @Volatile
    private var isPaused: Boolean = false

    @Volatile
    private var currentVolume: Float = 1.0f

    @Volatile
    private var currentSpeed: Float = 1.0f

    @Volatile
    private var usingHardwareGain: Boolean = false

    private val macDecodeCacheLock = Any()
    private var macCachedSourceKey: String? = null
    private var macCachedWavFile: File? = null

    override fun play(track: Track) {
        play(track, 0L)
    }

    override fun play(track: Track, startPositionMs: Long) {
        if (released.get()) return
        startPlayback(track = track, startPositionMs = startPositionMs.coerceAtLeast(0L), startPaused = false)
    }

    override fun pause() {
        synchronized(stateLock) {
            if (currentTrack == null || isPaused) return
            isPaused = true
            runCatching { activeLine?.stop() }
            _playbackState.update { it.copy(isPlaying = false, isBuffering = false) }
        }
    }

    override fun resume() {
        if (released.get()) return
        val trackToRestart: Track?
        val resumePositionMs: Long
        synchronized(stateLock) {
            val track = currentTrack ?: return
            val jobActive = playbackJob?.isActive == true
            if (jobActive) {
                isPaused = false
                runCatching { activeLine?.start() }
                signalPauseLock()
                _playbackState.update { it.copy(isPlaying = true, errorMessage = null) }
                return
            } else {
                trackToRestart = track
                val st = _playbackState.value
                resumePositionMs = if (st.durationMs > 0L && st.positionMs >= st.durationMs - 500L) {
                    0L
                } else {
                    st.positionMs.coerceAtLeast(0L)
                }
            }
        }
        if (trackToRestart != null) {
            startPlayback(track = trackToRestart, startPositionMs = resumePositionMs, startPaused = false)
        }
    }

    override fun togglePlayPause() {
        if (_playbackState.value.isPlaying) {
            pause()
        } else {
            resume()
        }
    }

    override fun seekTo(positionMs: Long) {
        if (released.get()) return
        val track: Track
        val clampedPos: Long
        val keepPaused: Boolean
        synchronized(stateLock) {
            track = currentTrack ?: return
            val dur = _playbackState.value.durationMs.takeIf { it > 0L } ?: track.durationMs
            clampedPos = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
            keepPaused = isPaused || (!_playbackState.value.isPlaying && playbackJob?.isActive != true)
            _playbackState.update { it.copy(positionMs = clampedPos, errorMessage = null) }
        }
        startPlayback(track = track, startPositionMs = clampedPos, startPaused = keepPaused)
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        currentVolume = clamped
        activeLine?.let { applyVolumeToLine(it, clamped) }
        _playbackState.update { it.copy(volume = clamped) }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.5f)
        currentSpeed = clamped
        _playbackState.update { it.copy(playbackSpeed = clamped) }
    }

    override fun stop() {
        synchronized(stateLock) {
            playbackGeneration.incrementAndGet()
            isPaused = false
            abortActiveLine()
            playbackJob?.cancel()
            playbackJob = null
            signalPauseLock()
            _playbackState.update {
                it.copy(
                    isPlaying = false,
                    positionMs = 0L,
                    isBuffering = false,
                    errorMessage = null,
                )
            }
        }
    }

    override fun release() {
        if (!released.compareAndSet(false, true)) return
        stop()
        clearMacDecodeCache()
        currentTrack = null
        onTrackCompleted = null
        onNextRequested = null
        onPreviousRequested = null
        scope.cancel()
    }

    private fun startPlayback(track: Track, startPositionMs: Long, startPaused: Boolean) {
        val generation: Long
        synchronized(stateLock) {
            generation = playbackGeneration.incrementAndGet()
            abortActiveLine()
            playbackJob?.cancel()
            currentTrack = track
            isPaused = startPaused
            signalPauseLock()
            _playbackState.value = PlaybackState(
                currentTrack = track,
                isPlaying = !startPaused,
                positionMs = startPositionMs,
                durationMs = track.durationMs.coerceAtLeast(0L),
                volume = currentVolume,
                playbackSpeed = currentSpeed,
                isBuffering = true,
                errorMessage = null,
            )
            playbackJob = scope.launch {
                runPlaybackLoop(
                    track = track,
                    startPositionMs = startPositionMs,
                    startPaused = startPaused,
                    generation = generation,
                )
            }
        }
    }

    private suspend fun runPlaybackLoop(
        track: Track,
        startPositionMs: Long,
        startPaused: Boolean,
        generation: Long,
    ) {
        val file = resolveTrackFile(track.localUri)
        if (!file.exists() || !file.isFile) {
            reportError(generation, "Audio file not found: ${file.name}")
            return
        }

        val ext = file.extension.lowercase()
        val preferFfmpeg = ext in setOf("m4a", "m4b", "mp4", "aac", "opus", "wma", "webm", "mka")
        try {
            val completedNaturally = when {
                preferFfmpeg -> playWithFfmpeg(file, track, startPositionMs, startPaused, generation)
                ext == "flac" -> {
                    try {
                        playWithAudioSystem(file, track, startPositionMs, startPaused, generation)
                    } catch (e: Throwable) {
                        if (e is CancellationException || e is PlaybackInterruptedException || !isCurrentGeneration(generation)) {
                            throw e
                        }
                        try {
                            playWithJFlac(file, track, startPositionMs, startPaused, generation)
                        } catch (_: Throwable) {
                            playWithFfmpeg(file, track, startPositionMs, startPaused, generation)
                        }
                    }
                }
                else -> {
                    try {
                        playWithAudioSystem(file, track, startPositionMs, startPaused, generation)
                    } catch (e: Throwable) {
                        if (e is CancellationException || e is PlaybackInterruptedException || !isCurrentGeneration(generation)) {
                            throw e
                        }
                        playWithFfmpeg(file, track, startPositionMs, startPaused, generation)
                    }
                }
            }

            if (completedNaturally && isCurrentGeneration(generation)) {
                val finalDuration = _playbackState.value.durationMs
                _playbackState.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = if (finalDuration > 0L) finalDuration else it.positionMs,
                    )
                }
                onTrackCompleted?.invoke()
            }
        } catch (_: PlaybackInterruptedException) {
            // Normal interruption due to stop(), seekTo(), or play(otherTrack)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: UnsupportedAudioFileException) {
            reportError(
                generation,
                "Unsupported audio format (${ext.uppercase().ifBlank { "unknown" }}): ${e.message ?: "codec unavailable"}",
            )
        } catch (e: LineUnavailableException) {
            reportError(generation, "Audio output device unavailable: ${e.message ?: "line busy"}")
        } catch (t: Throwable) {
            if (isCurrentGeneration(generation)) {
                reportError(generation, "Playback error: ${t.message ?: t::class.simpleName}")
            }
        } finally {
            if (isCurrentGeneration(generation)) {
                abortActiveLine()
            }
        }
    }

    private fun playWithFfmpeg(
        file: File,
        track: Track,
        startPositionMs: Long,
        startPaused: Boolean,
        generation: Long,
    ): Boolean {
        val seekBaseMs = startPositionMs.coerceAtLeast(0L)
        val seekSec = String.format(java.util.Locale.US, "%.3f", seekBaseMs / 1000.0)
        val targetFormat = AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            44100f,
            16,
            2,
            4,
            44100f,
            false,
        )
        val cmd = mutableListOf("ffmpeg", "-v", "error", "-nostdin")
        if (seekBaseMs > 0L) {
            cmd += listOf("-ss", seekSec)
        }
        cmd += listOf(
            "-i", file.absolutePath,
            "-vn",
            "-f", "s16le",
            "-acodec", "pcm_s16le",
            "-ar", "44100",
            "-ac", "2",
            "pipe:1",
        )
        val process = try {
            ProcessBuilder(cmd).redirectErrorStream(false).start()
        } catch (e: Throwable) {
            // macOS fallback: decode MP4/M4B/M4A/AAC natively with built-in /usr/bin/afconvert when ffmpeg is absent
            val isMac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
            if (isMac && file.extension.lowercase() in setOf("m4b", "m4a", "mp4", "aac")) {
                return playWithMacAfconvert(file, track, startPositionMs, startPaused, generation)
            }
            val isWin = System.getProperty("os.name").orEmpty().lowercase().contains("win")
            val installHint = if (isWin) {
                "Install FFmpeg with: winget install Gyan.FFmpeg (then restart RG Player)"
            } else {
                "Install FFmpeg on PATH (e.g. brew install ffmpeg or apt install ffmpeg)"
            }
            throw UnsupportedAudioFileException(
                "${file.extension.uppercase()} playback requires FFmpeg on PATH. $installHint",
            )
        }

        var line: SourceDataLine? = null
        var tickerJob: Job? = null
        try {
            if (!isCurrentGeneration(generation)) return false
            line = openSourceDataLine(targetFormat, generation)
            if (isCurrentGeneration(generation)) {
                _playbackState.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = !isPaused && !startPaused,
                        positionMs = seekBaseMs,
                        durationMs = track.durationMs.coerceAtLeast(it.durationMs),
                        errorMessage = null,
                    )
                }
            }
            if (!isPaused) {
                line.start()
            }
            tickerJob = launchPositionTicker(
                line = line,
                seekBaseMs = seekBaseMs,
                generation = generation,
            )

            val input = process.inputStream
            val buffer = ByteArray(16384)
            var scaledBuffer = ByteArray(16384)
            val stretcher = PitchPreservingTimeStretcher(sampleRate = 44100, channels = 2)
            var totalBytesWritten = 0L
            while (isCurrentGeneration(generation)) {
                waitWhilePaused(generation, line)
                if (!isCurrentGeneration(generation)) return false
                val bytesRead = input.read(buffer)
                if (bytesRead == -1) break
                if (bytesRead <= 0) continue

                val aligned = bytesRead - (bytesRead % 4)
                if (aligned <= 0) continue
                val (stretchedBuf, stretchedLen) = stretcher.process(buffer, aligned, currentSpeed)
                if (stretchedLen <= 0) continue
                if (scaledBuffer.size < stretchedLen) scaledBuffer = ByteArray(stretchedLen)
                writePcmChunkWithVolume(line, stretchedBuf, stretchedLen, scaledBuffer, generation)
                totalBytesWritten += stretchedLen
            }

            if (isCurrentGeneration(generation)) {
                val (tailBuf, tailLen) = stretcher.flush()
                if (tailLen > 0) {
                    if (scaledBuffer.size < tailLen) scaledBuffer = ByteArray(tailLen)
                    writePcmChunkWithVolume(line, tailBuf, tailLen, scaledBuffer, generation)
                    totalBytesWritten += tailLen
                }
            }

            if (!isCurrentGeneration(generation)) return false
            if (totalBytesWritten == 0L) {
                val errText = runCatching { process.errorStream.bufferedReader().readText().trim() }.getOrDefault("")
                throw UnsupportedAudioFileException(errText.ifBlank { "ffmpeg produced no audio for ${file.name}" })
            }
            line.drain()
            return isCurrentGeneration(generation)
        } finally {
            tickerJob?.cancel()
            runCatching { process.destroyForcibly() }
            closeQuietly(line)
        }
    }

    private fun playWithMacAfconvert(
        file: File,
        track: Track,
        startPositionMs: Long,
        startPaused: Boolean,
        generation: Long,
    ): Boolean {
        // Avoid converting multi-hour audiobooks (>3h) into multi-gigabyte uncompressed WAV files
        if (track.durationMs > MAX_MAC_AFCONVERT_DURATION_MS) {
            throw UnsupportedAudioFileException(
                "Long ${file.extension.uppercase()} audiobooks (>3h) require FFmpeg on macOS for streaming playback (run: brew install ffmpeg).",
            )
        }
        val sourceKey = "${file.absolutePath}|${file.lastModified()}|${file.length()}"
        val cachedWav = synchronized(macDecodeCacheLock) {
            val existing = macCachedWavFile
            if (macCachedSourceKey == sourceKey && existing != null && existing.exists() && existing.length() > 44L) {
                existing
            } else {
                null
            }
        }
        val wavToPlay = cachedWav ?: run {
            val tempWav = File.createTempFile("rgplayer_mac_decode_", ".wav").apply { deleteOnExit() }
            val convert = ProcessBuilder(
                "/usr/bin/afconvert",
                "-f", "WAVE",
                "-d", "LEI16@44100",
                file.absolutePath,
                tempWav.absolutePath,
            ).redirectErrorStream(true).start()
            val exitCode = convert.waitFor()
            if (exitCode != 0 || !tempWav.exists() || tempWav.length() <= 44L) {
                runCatching { tempWav.delete() }
                throw UnsupportedAudioFileException("macOS afconvert failed for ${file.name} (exit $exitCode)")
            }
            synchronized(macDecodeCacheLock) {
                if (macCachedWavFile != null && macCachedWavFile != tempWav) {
                    runCatching { macCachedWavFile?.delete() }
                }
                macCachedSourceKey = sourceKey
                macCachedWavFile = tempWav
            }
            tempWav
        }
        return playWithAudioSystem(wavToPlay, track, startPositionMs, startPaused, generation)
    }

    private fun clearMacDecodeCache() {
        synchronized(macDecodeCacheLock) {
            runCatching { macCachedWavFile?.delete() }
            macCachedWavFile = null
            macCachedSourceKey = null
        }
    }

    private fun playWithAudioSystem(
        file: File,
        track: Track,
        startPositionMs: Long,
        startPaused: Boolean,
        generation: Long,
    ): Boolean {
        var rawStream: AudioInputStream? = null
        var pcmStream: AudioInputStream? = null
        var line: SourceDataLine? = null
        var tickerJob: Job? = null

        try {
            rawStream = AudioSystem.getAudioInputStream(file)
            val baseFormat = rawStream.format
            val sampleRate = if (baseFormat.sampleRate == AudioSystem.NOT_SPECIFIED.toFloat() || baseFormat.sampleRate <= 0f) {
                44100f
            } else {
                baseFormat.sampleRate
            }
            val channels = if (baseFormat.channels == AudioSystem.NOT_SPECIFIED || baseFormat.channels <= 0) {
                2
            } else {
                baseFormat.channels
            }
            val targetFormat = AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                sampleRate,
                16,
                channels,
                channels * 2,
                sampleRate,
                false,
            )

            val needsConversion = baseFormat.encoding != AudioFormat.Encoding.PCM_SIGNED ||
                baseFormat.sampleSizeInBits != 16 ||
                baseFormat.isBigEndian ||
                baseFormat.channels != channels ||
                baseFormat.sampleRate != sampleRate

            pcmStream = if (needsConversion) {
                AudioSystem.getAudioInputStream(targetFormat, rawStream)
            } else {
                rawStream
            }

            val resolvedDurationMs = resolveDurationMs(file, track, rawStream, baseFormat)
            if (isCurrentGeneration(generation)) {
                _playbackState.update {
                    it.copy(durationMs = resolvedDurationMs.coerceAtLeast(it.durationMs))
                }
            }

            val frameSize = targetFormat.frameSize.coerceAtLeast(2)
            val seekBaseMs = startPositionMs.coerceAtLeast(0L)
            if (seekBaseMs > 0L) {
                val targetBytes = ((seekBaseMs / 1000.0) * targetFormat.sampleRate * frameSize).toLong()
                val alignedTargetBytes = targetBytes - (targetBytes % frameSize)
                val reachedEofWhileSkipping = skipDecodedBytes(pcmStream, alignedTargetBytes, frameSize, generation)
                if (reachedEofWhileSkipping) {
                    return isCurrentGeneration(generation)
                }
            }

            if (!isCurrentGeneration(generation)) return false

            line = openSourceDataLine(targetFormat, generation)
            if (isCurrentGeneration(generation)) {
                _playbackState.update {
                    it.copy(
                        isBuffering = false,
                        isPlaying = !isPaused && !startPaused,
                        positionMs = seekBaseMs,
                    )
                }
            }

            if (!isPaused) {
                line.start()
            }

            tickerJob = launchPositionTicker(
                line = line,
                seekBaseMs = seekBaseMs,
                generation = generation,
            )

            val chunkSize = ((4096 / frameSize).coerceAtLeast(1)) * frameSize
            val readBuffer = ByteArray(chunkSize)
            var scaledBuffer = ByteArray(chunkSize)
            val stretcher = PitchPreservingTimeStretcher(
                sampleRate = targetFormat.sampleRate.toInt().coerceAtLeast(8000),
                channels = targetFormat.channels.coerceIn(1, 2),
            )

            while (isCurrentGeneration(generation)) {
                waitWhilePaused(generation, line)
                if (!isCurrentGeneration(generation)) return false

                val bytesRead = pcmStream.read(readBuffer, 0, readBuffer.size)
                if (bytesRead == -1) {
                    if (isCurrentGeneration(generation)) {
                        val (tailBuf, tailLen) = stretcher.flush()
                        if (tailLen > 0) {
                            if (scaledBuffer.size < tailLen) scaledBuffer = ByteArray(tailLen)
                            writePcmChunkWithVolume(line, tailBuf, tailLen, scaledBuffer, generation)
                        }
                        line.drain()
                    }
                    return isCurrentGeneration(generation)
                }
                if (bytesRead <= 0) continue

                val alignedLength = bytesRead - (bytesRead % frameSize)
                if (alignedLength <= 0) continue

                val (stretchedBuf, stretchedLen) = stretcher.process(readBuffer, alignedLength, currentSpeed)
                if (stretchedLen <= 0) continue

                if (scaledBuffer.size < stretchedLen) scaledBuffer = ByteArray(stretchedLen)
                writePcmChunkWithVolume(line, stretchedBuf, stretchedLen, scaledBuffer, generation)
            }
            return false
        } finally {
            tickerJob?.cancel()
            closeQuietly(line)
            if (pcmStream != null && pcmStream !== rawStream) {
                runCatching { pcmStream.close() }
            }
            runCatching { rawStream?.close() }
        }
    }

    /**
     * Decodes FLAC via `org.jflac.FLACDecoder` using runtime reflection + dynamic proxy for
     * `org.jflac.PCMProcessor`, so it works reliably with `jflac-codec` on the runtime classpath
     * and handles 8-bit, 16-bit, 24-bit, and 32-bit FLAC files cleanly.
     */
    private fun playWithJFlac(
        file: File,
        track: Track,
        startPositionMs: Long,
        startPaused: Boolean,
        generation: Long,
    ): Boolean {
        val decoderClass = try {
            Class.forName("org.jflac.FLACDecoder")
        } catch (e: ClassNotFoundException) {
            throw UnsupportedAudioFileException("FLAC decoder (jflac-codec) is not available on classpath")
        }
        val pcmProcessorInterface = Class.forName("org.jflac.PCMProcessor")

        var inputStream: InputStream? = null
        var line: SourceDataLine? = null
        var tickerJob: Job? = null

        try {
            inputStream = BufferedInputStream(FileInputStream(file), 65536)
            val decoder = decoderClass.getConstructor(InputStream::class.java).newInstance(inputStream)

            var sampleRate = 44100f
            var channels = 2
            var bitsPerSample = 16
            var frameSize = 4
            var targetFormat: AudioFormat? = null
            var targetSkipBytes = 0L
            var skippedBytes = 0L
            val seekBaseMs = startPositionMs.coerceAtLeast(0L)
            var scaledBuffer = ByteArray(8192)
            var conversionBuffer = ByteArray(8192)

            var jflacStretcher: PitchPreservingTimeStretcher? = null
            val sliceBuf = ByteArray(8192)
            val proxy = Proxy.newProxyInstance(
                pcmProcessorInterface.classLoader,
                arrayOf(pcmProcessorInterface),
            ) { proxyInstance, method, args ->
                when (method.name) {
                    "hashCode" -> return@newProxyInstance System.identityHashCode(proxyInstance)
                    "equals" -> return@newProxyInstance (proxyInstance === args?.firstOrNull())
                    "toString" -> return@newProxyInstance "DesktopFlacPCMProcessor@${Integer.toHexString(System.identityHashCode(proxyInstance))}"
                    "processStreamInfo" -> {
                        if (!isCurrentGeneration(generation)) throw PlaybackInterruptedException()
                        val streamInfo = args?.firstOrNull() ?: return@newProxyInstance null
                        val infoClass = streamInfo.javaClass
                        sampleRate = (infoClass.getMethod("getSampleRate").invoke(streamInfo) as Number).toFloat()
                            .takeIf { it > 0f } ?: 44100f
                        channels = (infoClass.getMethod("getChannels").invoke(streamInfo) as Number).toInt()
                            .coerceAtLeast(1)
                        bitsPerSample = (infoClass.getMethod("getBitsPerSample").invoke(streamInfo) as Number).toInt()
                            .takeIf { it > 0 } ?: 16
                        val totalSamples = (infoClass.getMethod("getTotalSamples").invoke(streamInfo) as Number).toLong()

                        if (track.durationMs <= 0L && totalSamples > 0L) {
                            val computedDurationMs = (totalSamples * 1000.0 / sampleRate).toLong()
                            if (isCurrentGeneration(generation)) {
                                _playbackState.update { it.copy(durationMs = computedDurationMs) }
                            }
                        }

                        frameSize = channels * 2
                        targetFormat = AudioFormat(
                            AudioFormat.Encoding.PCM_SIGNED,
                            sampleRate,
                            16,
                            channels,
                            frameSize,
                            sampleRate,
                            false,
                        )
                        val rawSkipBytes = ((seekBaseMs / 1000.0) * sampleRate * frameSize).toLong()
                        targetSkipBytes = rawSkipBytes - (rawSkipBytes % frameSize)
                    }

                    "processPCM" -> {
                        if (!isCurrentGeneration(generation)) throw PlaybackInterruptedException()
                        val byteData = args?.firstOrNull() ?: return@newProxyInstance null
                        val dataClass = byteData.javaClass
                        val rawBytes = dataClass.getMethod("getData").invoke(byteData) as ByteArray
                        val rawLen = (dataClass.getMethod("getLen").invoke(byteData) as Number).toInt()
                        if (rawLen <= 0) return@newProxyInstance null

                        val (pcm16Bytes, pcm16Len) = convertToPcm16Le(
                            rawBytes = rawBytes,
                            rawLen = rawLen,
                            bitsPerSample = bitsPerSample,
                            reuseBuffer = conversionBuffer,
                        ).also { (buf, _) ->
                            if (buf !== rawBytes && buf.size > conversionBuffer.size) {
                                conversionBuffer = buf
                            }
                        }

                        if (pcm16Len <= 0) return@newProxyInstance null

                        var offset = 0
                        var length = pcm16Len - (pcm16Len % frameSize)
                        if (length <= 0) return@newProxyInstance null

                        if (skippedBytes < targetSkipBytes) {
                            val remainingToSkip = targetSkipBytes - skippedBytes
                            if (length.toLong() <= remainingToSkip) {
                                skippedBytes += length.toLong()
                                return@newProxyInstance null
                            } else {
                                val skipNow = remainingToSkip.toInt()
                                val alignedSkip = skipNow - (skipNow % frameSize)
                                offset = alignedSkip
                                length -= alignedSkip
                                skippedBytes = targetSkipBytes
                            }
                        }

                        val activeOutLine = line ?: run {
                            val fmt = targetFormat ?: AudioFormat(
                                AudioFormat.Encoding.PCM_SIGNED,
                                sampleRate,
                                16,
                                channels,
                                frameSize,
                                sampleRate,
                                false,
                            )
                            val opened = openSourceDataLine(fmt, generation)
                            line = opened
                            if (isCurrentGeneration(generation)) {
                                _playbackState.update {
                                    it.copy(
                                        isBuffering = false,
                                        isPlaying = !isPaused && !startPaused,
                                        positionMs = seekBaseMs,
                                    )
                                }
                            }
                            if (!isPaused) {
                                opened.start()
                            }
                            tickerJob = launchPositionTicker(
                                line = opened,
                                seekBaseMs = seekBaseMs,
                                generation = generation,
                            )
                            opened
                        }

                        val sliceSize = ((4096 / frameSize).coerceAtLeast(1)) * frameSize
                        var cursor = offset
                        val end = offset + length
                        while (cursor < end && isCurrentGeneration(generation)) {
                            waitWhilePaused(generation, activeOutLine)
                            if (!isCurrentGeneration(generation)) throw PlaybackInterruptedException()

                            val count = minOf(sliceSize, end - cursor)
                            val stretcher = jflacStretcher ?: PitchPreservingTimeStretcher(
                                sampleRate = activeOutLine.format.sampleRate.toInt().coerceAtLeast(8000),
                                channels = activeOutLine.format.channels.coerceIn(1, 2),
                            ).also { jflacStretcher = it }
                            val chunkBytes = if (cursor == 0 && count == pcm16Bytes.size) {
                                pcm16Bytes
                            } else {
                                if (count <= sliceBuf.size) {
                                    pcm16Bytes.copyInto(sliceBuf, 0, cursor, cursor + count)
                                    sliceBuf
                                } else {
                                    pcm16Bytes.copyOfRange(cursor, cursor + count)
                                }
                            }
                            val (stretchedBuf, stretchedLen) = stretcher.process(chunkBytes, count, currentSpeed)
                            if (stretchedLen > 0) {
                                if (scaledBuffer.size < stretchedLen) {
                                    scaledBuffer = ByteArray(stretchedLen)
                                }
                                writePcmChunkWithVolume(activeOutLine, stretchedBuf, stretchedLen, scaledBuffer, generation)
                            }
                            cursor += count
                        }
                    }
                }
                null
            }

            decoderClass.getMethod("addPCMProcessor", pcmProcessorInterface).invoke(decoder, proxy)
            try {
                decoderClass.getMethod("decode").invoke(decoder)
            } catch (ite: InvocationTargetException) {
                val cause = ite.targetException ?: ite
                if (cause is PlaybackInterruptedException) {
                    throw cause
                }
                throw cause
            }

            if (isCurrentGeneration(generation)) {
                val activeLineForFlush = line
                val activeStretcher = jflacStretcher
                if (activeLineForFlush != null && activeStretcher != null) {
                    val (tailBuf, tailLen) = activeStretcher.flush()
                    if (tailLen > 0) {
                        if (scaledBuffer.size < tailLen) scaledBuffer = ByteArray(tailLen)
                        writePcmChunkWithVolume(activeLineForFlush, tailBuf, tailLen, scaledBuffer, generation)
                    }
                }
                line?.drain()
                return isCurrentGeneration(generation)
            }
            return false
        } finally {
            tickerJob?.cancel()
            closeQuietly(line)
            runCatching { inputStream?.close() }
        }
    }

    private fun openSourceDataLine(format: AudioFormat, generation: Long): SourceDataLine {
        val info = DataLine.Info(SourceDataLine::class.java, format)
        val line = AudioSystem.getLine(info) as SourceDataLine
        val frameSize = format.frameSize.coerceAtLeast(2)
        val approx150ms = (format.sampleRate * frameSize * 0.15f).toInt()
        val alignedBufferSize = ((approx150ms / frameSize).coerceAtLeast(1) * frameSize).coerceIn(8192, 65536)
        line.open(format, alignedBufferSize)
        applyVolumeToLine(line, currentVolume)

        synchronized(stateLock) {
            if (!isCurrentGeneration(generation)) {
                runCatching { line.close() }
                throw PlaybackInterruptedException()
            }
            activeLine = line
        }
        return line
    }

    private fun launchPositionTicker(
        line: SourceDataLine,
        seekBaseMs: Long,
        generation: Long,
    ): Job = scope.launch {
        var lastLineUs = line.microsecondPosition
        var audioPosMs = seekBaseMs.toDouble()
        while (isActive && isCurrentGeneration(generation)) {
            delay(POSITION_UPDATE_INTERVAL_MS)
            if (!isCurrentGeneration(generation)) break
            val nowLineUs = line.microsecondPosition
            val deltaMs = ((nowLineUs - lastLineUs).coerceAtLeast(0L)) / 1000.0
            lastLineUs = nowLineUs
            if (!isPaused && deltaMs > 0.0) {
                audioPosMs += deltaMs * currentSpeed.toDouble()
                val playedMs = audioPosMs.toLong()
                _playbackState.update { state ->
                    val clamped = if (state.durationMs > 0L) {
                        playedMs.coerceIn(0L, state.durationMs)
                    } else {
                        playedMs.coerceAtLeast(0L)
                    }
                    state.copy(positionMs = clamped)
                }
            }
        }
    }

    private fun skipDecodedBytes(
        stream: AudioInputStream,
        bytesToSkip: Long,
        frameSize: Int,
        generation: Long,
    ): Boolean {
        val discardSize = ((16384 / frameSize).coerceAtLeast(1)) * frameSize
        val discardBuffer = ByteArray(discardSize)
        var skipped = 0L
        while (skipped < bytesToSkip) {
            if (!isCurrentGeneration(generation)) throw PlaybackInterruptedException()
            val remaining = bytesToSkip - skipped
            val toRead = minOf(discardBuffer.size.toLong(), remaining).toInt()
            val read = stream.read(discardBuffer, 0, toRead)
            if (read == -1) return true
            if (read > 0) skipped += read
        }
        return false
    }

    private fun writePcmChunkWithVolume(
        line: SourceDataLine,
        pcm: ByteArray,
        length: Int,
        scratchBuffer: ByteArray,
        generation: Long,
    ) {
        val toWrite = if (usingHardwareGain) {
            pcm
        } else {
            scalePcm16Le(pcm, length, currentVolume, scratchBuffer)
        }
        writeAllToLine(line, toWrite, length, generation)
    }

    private fun writeAllToLine(
        line: SourceDataLine,
        buffer: ByteArray,
        length: Int,
        generation: Long,
    ) {
        var offset = 0
        while (offset < length && isCurrentGeneration(generation)) {
            val written = line.write(buffer, offset, length - offset)
            if (written <= 0) break
            offset += written
        }
    }

    private fun waitWhilePaused(generation: Long, line: SourceDataLine) {
        if (!isPaused) return
        pauseLock.withLock {
            while (isPaused && isCurrentGeneration(generation)) {
                try {
                    pauseCondition.await(200L, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    throw PlaybackInterruptedException()
                }
            }
        }
        if (isCurrentGeneration(generation) && !isPaused && !line.isRunning) {
            runCatching { line.start() }
        }
    }

    private fun signalPauseLock() {
        pauseLock.withLock {
            pauseCondition.signalAll()
        }
    }

    private fun applyVolumeToLine(line: SourceDataLine, volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        if (line.isControlSupported(BooleanControl.Type.MUTE)) {
            runCatching {
                val mute = line.getControl(BooleanControl.Type.MUTE) as BooleanControl
                mute.value = clamped <= 0.0001f
            }
        }
        if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            val applied = runCatching {
                val gainControl = line.getControl(FloatControl.Type.MASTER_GAIN) as FloatControl
                val targetDb = if (clamped <= 0.0001f) {
                    gainControl.minimum
                } else {
                    (20.0 * log10(clamped.toDouble())).toFloat()
                }
                gainControl.value = targetDb.coerceIn(gainControl.minimum, gainControl.maximum)
                true
            }.getOrDefault(false)
            usingHardwareGain = applied
        } else {
            usingHardwareGain = false
        }
    }

    internal fun scalePcm16Le(buffer: ByteArray, length: Int, gain: Float, out: ByteArray): ByteArray {
        val g = gain.coerceIn(0f, 1f)
        if (g >= 0.999f) return buffer
        scalePcm16LeRange(buffer, 0, length, g, out)
        return out
    }

    private fun scalePcm16LeRange(
        src: ByteArray,
        srcOffset: Int,
        length: Int,
        gain: Float,
        dst: ByteArray,
    ) {
        val g = gain.coerceIn(0f, 1f)
        var i = 0
        while (i + 1 < length) {
            val lo = src[srcOffset + i].toInt() and 0xFF
            val hi = src[srcOffset + i + 1].toInt()
            val sample = (hi shl 8) or lo
            val scaled = (sample * g).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            dst[i] = (scaled and 0xFF).toByte()
            dst[i + 1] = ((scaled shr 8) and 0xFF).toByte()
            i += 2
        }
    }

    private fun convertToPcm16Le(
        rawBytes: ByteArray,
        rawLen: Int,
        bitsPerSample: Int,
        reuseBuffer: ByteArray,
    ): Pair<ByteArray, Int> {
        return when (bitsPerSample) {
            16 -> rawBytes to rawLen
            24 -> {
                val sampleCount = rawLen / 3
                val outLen = sampleCount * 2
                val out = if (reuseBuffer.size >= outLen) reuseBuffer else ByteArray(outLen)
                var srcIdx = 0
                var dstIdx = 0
                while (srcIdx + 2 < rawLen) {
                    // 24-bit signed LE -> take the top 16 bits (bytes 1 and 2)
                    out[dstIdx] = rawBytes[srcIdx + 1]
                    out[dstIdx + 1] = rawBytes[srcIdx + 2]
                    srcIdx += 3
                    dstIdx += 2
                }
                out to outLen
            }
            8 -> {
                val outLen = rawLen * 2
                val out = if (reuseBuffer.size >= outLen) reuseBuffer else ByteArray(outLen)
                for (i in 0 until rawLen) {
                    out[i * 2] = 0
                    out[i * 2 + 1] = rawBytes[i]
                }
                out to outLen
            }
            32 -> {
                val sampleCount = rawLen / 4
                val outLen = sampleCount * 2
                val out = if (reuseBuffer.size >= outLen) reuseBuffer else ByteArray(outLen)
                var srcIdx = 0
                var dstIdx = 0
                while (srcIdx + 3 < rawLen) {
                    out[dstIdx] = rawBytes[srcIdx + 2]
                    out[dstIdx + 1] = rawBytes[srcIdx + 3]
                    srcIdx += 4
                    dstIdx += 2
                }
                out to outLen
            }
            else -> rawBytes to rawLen
        }
    }

    private fun resolveDurationMs(
        file: File,
        track: Track,
        rawStream: AudioInputStream,
        baseFormat: AudioFormat,
    ): Long {
        if (track.durationMs > 0L) return track.durationMs

        val fileFormatDurationUs = runCatching {
            AudioSystem.getAudioFileFormat(file).properties()["duration"] as? Number
        }.getOrNull()?.toLong()
        if (fileFormatDurationUs != null && fileFormatDurationUs > 0L) {
            return fileFormatDurationUs / 1000L
        }

        val formatDurationUs = (baseFormat.properties()["duration"] as? Number)?.toLong()
        if (formatDurationUs != null && formatDurationUs > 0L) {
            return formatDurationUs / 1000L
        }

        val frameLength = rawStream.frameLength
        val frameRate = baseFormat.frameRate
        if (frameLength != AudioSystem.NOT_SPECIFIED.toLong() && frameLength > 0L && frameRate > 0f) {
            return (frameLength * 1000.0 / frameRate).toLong()
        }

        return 0L
    }

    private fun resolveTrackFile(localUri: String): File {
        if (localUri.startsWith("file:", ignoreCase = true)) {
            return runCatching { File(URI(localUri)) }.getOrElse { File(localUri) }
        }
        return File(localUri)
    }

    private fun abortActiveLine() {
        val line = activeLine
        activeLine = null
        closeQuietly(line)
    }

    private fun closeQuietly(line: SourceDataLine?) {
        if (line == null) return
        runCatching { line.stop() }
        runCatching { line.flush() }
        runCatching { line.close() }
        if (activeLine === line) {
            activeLine = null
        }
    }

    private fun reportError(generation: Long, message: String) {
        if (!isCurrentGeneration(generation)) return
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                errorMessage = message,
            )
        }
    }

    private fun isCurrentGeneration(generation: Long): Boolean =
        !released.get() && playbackGeneration.get() == generation

    private class PlaybackInterruptedException : RuntimeException()

    companion object {
        private const val POSITION_UPDATE_INTERVAL_MS = 200L
        private const val MAX_MAC_AFCONVERT_DURATION_MS = 3L * 60L * 60L * 1000L
    }
}
