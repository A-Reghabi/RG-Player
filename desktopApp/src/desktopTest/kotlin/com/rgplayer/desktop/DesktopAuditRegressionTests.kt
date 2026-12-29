package com.rgplayer.desktop

import com.rgplayer.desktop.audio.DesktopAudioPlayerEngine
import com.rgplayer.desktop.audio.PitchPreservingTimeStretcher
import com.rgplayer.desktop.library.DesktopLibraryBridge
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

class DesktopAuditRegressionTests {
    @get:Rule
    val tempFolder = TemporaryFolder()

    // Audit #6: Software volume scaling at 100% must return original non-zero PCM (not uninitialized scratch buffer)
    @Test
    fun scalePcm16LeAtUnityGainReturnsNonZeroAudio() {
        val engine = DesktopAudioPlayerEngine()
        try {
            val pcm = ByteArray(64) { i -> ((i + 1) * 7).toByte() }
            val zeroScratch = ByteArray(64)
            val result = engine.scalePcm16Le(pcm, pcm.size, gain = 1.0f, out = zeroScratch)
            assertArrayEquals("Unity gain must return original PCM samples", pcm, result)

            val half = engine.scalePcm16Le(pcm, pcm.size, gain = 0.5f, out = zeroScratch)
            assertTrue("50% gain must produce non-zero scaled PCM", half.any { it.toInt() != 0 })
        } finally {
            engine.release()
        }
    }

    // Audit #7: WSOLA switching 1.5x -> 1.0x must not replay already-emitted frames, and flush() must emit short clip tail
    @Test
    fun wsolaSpeedReturnDoesNotDuplicateFramesAndFlushEmitsShortClip() {
        val sampleRate = 44100
        val channels = 2
        val frameBytes = channels * 2
        val stretcher = PitchPreservingTimeStretcher(sampleRate, channels)

        // Build 0.5s sine wave chunk
        val totalInputFrames = sampleRate / 2
        val inputPcm = ByteArray(totalInputFrames * frameBytes)
        for (f in 0 until totalInputFrames) {
            val v = (sin(2.0 * PI * 440.0 * f / sampleRate) * 20000.0).roundToInt().coerceIn(-32768, 32767)
            val base = f * frameBytes
            for (c in 0 until channels) {
                inputPcm[base + c * 2] = (v and 0xFF).toByte()
                inputPcm[base + c * 2 + 1] = ((v shr 8) and 0xFF).toByte()
            }
        }

        // Feed first 0.25s at 1.5x speed
        val chunkBytes = (sampleRate / 4) * frameBytes
        val (_, fastOutBytes) = stretcher.process(inputPcm.copyOfRange(0, chunkBytes), chunkBytes, 1.5f)
        assertTrue("1.5x chunk must produce stretched output", fastOutBytes > 0)

        // Switch back to 1.0x with the second 0.25s chunk; output must NOT include already-consumed frames from the first chunk
        val (_, returnOutBytes) = stretcher.process(inputPcm.copyOfRange(chunkBytes, chunkBytes * 2), chunkBytes, 1.0f)
        val maxExpectedReturnBytes = chunkBytes + (sampleRate / 10) * frameBytes // second chunk + small unconsumed lookahead (<100ms)
        assertTrue(
            "Returning to 1.0x emitted too many bytes ($returnOutBytes > $maxExpectedReturnBytes), indicating replayed audio",
            returnOutBytes in chunkBytes..maxExpectedReturnBytes,
        )

        // Short clip (< windowFrames) at 1.5x must still produce audio when flush() is called
        val shortStretcher = PitchPreservingTimeStretcher(sampleRate, channels)
        val shortBytes = 400 * frameBytes
        val (_, preFlushLen) = shortStretcher.process(inputPcm.copyOfRange(0, shortBytes), shortBytes, 1.5f)
        val (flushedBuf, flushedLen) = shortStretcher.flush()
        assertEquals(0, preFlushLen)
        assertEquals(shortBytes, flushedLen)
        assertTrue("Flushed short clip must contain non-zero audio", flushedBuf.take(flushedLen).any { it.toInt() != 0 })
    }

    // Audit #9: Sync Folder read error must return failure (not null/missing), and write must be atomic
    @Test
    fun syncFolderWriteIsAtomicAndReadFailureIsNotTreatedAsMissing() = runBlocking {
        val bridge = DesktopLibraryBridge()
        val syncDir = tempFolder.newFolder("sync-folder-atomic")
        val payload1 = "archive-version-1".toByteArray()
        val payload2 = "archive-version-2-updated".toByteArray()

        assertTrue(bridge.writeSyncFolderFile(syncDir.absolutePath, "rgplayer-sync.rgplayer", payload1).isSuccess)
        val read1 = bridge.readSyncFolderFile(syncDir.absolutePath, "rgplayer-sync.rgplayer")
        assertTrue(read1.isSuccess)
        assertArrayEquals(payload1, read1.getOrNull())

        // Overwrite atomically and confirm no leftover .tmp files
        assertTrue(bridge.writeSyncFolderFile(syncDir.absolutePath, "rgplayer-sync.rgplayer", payload2).isSuccess)
        assertArrayEquals(payload2, bridge.readSyncFolderFile(syncDir.absolutePath, "rgplayer-sync.rgplayer").getOrNull())
        assertTrue("No temporary files should remain after atomic move", syncDir.listFiles().orEmpty().none { it.name.endsWith(".tmp") })

        // Missing file legitimately returns Result.success(null)
        val missing = bridge.readSyncFolderFile(syncDir.absolutePath, "does-not-exist.rgplayer")
        assertTrue(missing.isSuccess)
        assertEquals(null, missing.getOrNull())

        // Directory at the exact target file path causes an I/O read failure (must NOT masquerade as missing/null)
        val badDir = File(syncDir, "corrupt-target.rgplayer").apply { mkdirs() }
        assertTrue(badDir.isDirectory)
        val readFailure = bridge.readSyncFolderFile(syncDir.absolutePath, "corrupt-target.rgplayer")
        assertTrue("Unreadable existing target must return Result.failure", readFailure.isFailure)
    }

    // Live Desktop WatchService detects newly created audio files and scanDeltaFiles indexes only the new file
    @Test
    fun desktopWatcherDetectsNewAudioFileAndScanDeltaIndexesOnlyIt() = runBlocking {
        val bridge = DesktopLibraryBridge()
        val musicDir = tempFolder.newFolder("watched-music")
        val detectedPath = AtomicReference<String?>()
        val latch = CountDownLatch(1)

        val stopWatcher = bridge.startLibraryWatcher(listOf(musicDir.absolutePath)) { event ->
            val match = event.changedPaths.firstOrNull { it.endsWith("new_track.wav", ignoreCase = true) }
            if (match != null) {
                detectedPath.set(match)
                latch.countDown()
            }
        }
        try {
            // Write a tiny valid 44-byte WAV header + 160 bytes of PCM
            val wavFile = File(musicDir, "new_track.wav")
            val dataLen = 160
            val totalLen = 36 + dataLen
            val header = byteArrayOf(
                'R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte(),
                (totalLen and 0xFF).toByte(), ((totalLen shr 8) and 0xFF).toByte(), 0, 0,
                'W'.code.toByte(), 'A'.code.toByte(), 'V'.code.toByte(), 'E'.code.toByte(),
                'f'.code.toByte(), 'm'.code.toByte(), 't'.code.toByte(), ' '.code.toByte(),
                16, 0, 0, 0, 1, 0, 1, 0,
                0x44, 0xAC.toByte(), 0, 0, 0x88.toByte(), 0x58, 1, 0,
                2, 0, 16, 0,
                'd'.code.toByte(), 'a'.code.toByte(), 't'.code.toByte(), 'a'.code.toByte(),
                (dataLen and 0xFF).toByte(), ((dataLen shr 8) and 0xFF).toByte(), 0, 0,
            )
            wavFile.writeBytes(header + ByteArray(dataLen) { (it % 127).toByte() })

            assertTrue("WatchService should detect new_track.wav within 4s", latch.await(4, TimeUnit.SECONDS))
            val path = detectedPath.get()
            assertTrue(path != null && File(path).exists())

            val scanned = bridge.scanDeltaFiles(setOf(path!!), listOf(musicDir.absolutePath), emptyList())
            assertEquals(1, scanned.size)
            assertEquals("new_track.wav", scanned.single().fileName)
            assertTrue(scanned.single().contentHash.isNotBlank())

            // Re-calling scanDeltaFiles with the already-indexed unchanged file must skip it (0 work)
            val secondPass = bridge.scanDeltaFiles(setOf(path), listOf(musicDir.absolutePath), scanned)
            assertTrue("Unchanged file must be skipped on subsequent delta scan", secondPass.isEmpty())
        } finally {
            stopWatcher()
        }
    }
}
