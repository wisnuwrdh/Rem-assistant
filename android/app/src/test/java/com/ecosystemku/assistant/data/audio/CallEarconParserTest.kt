package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

class CallEarconParserTest {

    @Test
    fun parseReadsExtraChunksAndComputesDurationAccurately() {
        val pcmSamples = ByteArray(16_000 * 2) // 1 second @ 16kHz mono 16-bit
        val wavBytes = buildWavWithJunkChunk(
            sampleRate = 16_000,
            channels = 1,
            bitsPerSample = 16,
            pcmData = pcmSamples
        )

        val parsed = WavPcmParser.parse(wavBytes)
        assertNotNull(parsed)
        assertEquals(16_000, parsed!!.sampleRate)
        assertEquals(1, parsed.channels)
        assertEquals(16, parsed.bitsPerSample)
        assertEquals(pcmSamples.size, parsed.pcmBytes.size)
        assertEquals(1_000L, parsed.durationMs)
    }

    @Test
    fun parseRejectsInvalidOrNonPcmHeaders() {
        assertNull(WavPcmParser.parse(ByteArray(12)))
        assertNull(WavPcmParser.parse("NOT_RIFF_DATA".repeat(5).toByteArray()))
    }

    @Test
    fun bundledCallStartListeningWavAssetIsValidPcm() {
        val candidates = listOf(
            File("src/main/res/raw/call_start_listening.wav"),
            File("android/app/src/main/res/raw/call_start_listening.wav")
        )
        val wavFile = candidates.firstOrNull { it.exists() }
        assertNotNull("Expected call_start_listening.wav in res/raw", wavFile)

        val parsed = WavPcmParser.parse(wavFile!!.readBytes())
        assertNotNull("Bundled call_start_listening.wav should be valid PCM WAV", parsed)
        assertEquals(2, parsed!!.channels)
        assertEquals(48_000, parsed.sampleRate)
        assertTrue(parsed.durationMs in 200L..600L)

        val monoBytes = WavPcmParser.prepareMonoPcm16(parsed, targetPeakFraction = 0.85f)
        val expectedMonoBytes = (parsed.pcmBytes.size / parsed.channels)
        assertEquals(expectedMonoBytes, monoBytes.size)
        val peak = peakAbs16(monoBytes)
        assertTrue("Expected normalized peak near 0.85 * 32767, got $peak", peak in 27_000..28_500)
    }

    @Test
    fun prepareMonoPcm16PreservesSignalWhenStereoChannelsAreAntiPhase() {
        val sampleCount = 100
        val stereoBytes = ByteArray(sampleCount * 4)
        for (i in 0 until sampleCount) {
            val l = if (i % 2 == 0) 2000 else -2000
            val r = -l
            val base = i * 4
            stereoBytes[base] = (l and 0xFF).toByte()
            stereoBytes[base + 1] = ((l ushr 8) and 0xFF).toByte()
            stereoBytes[base + 2] = (r and 0xFF).toByte()
            stereoBytes[base + 3] = ((r ushr 8) and 0xFF).toByte()
        }
        val wav = WavPcmData(sampleRate = 48_000, channels = 2, bitsPerSample = 16, pcmBytes = stereoBytes)

        val monoBytes = WavPcmParser.prepareMonoPcm16(wav, targetPeakFraction = 0.85f)
        assertEquals(sampleCount * 2, monoBytes.size)
        val peak = peakAbs16(monoBytes)
        assertTrue("Expected anti-phase stereo to avoid cancellation, peak=$peak", peak >= 27_000)
    }

    private fun peakAbs16(pcmBytes: ByteArray): Int {
        var peak = 0
        var i = 0
        while (i + 1 < pcmBytes.size) {
            val sample = (((pcmBytes[i + 1].toInt() and 0xFF) shl 8) or
                (pcmBytes[i].toInt() and 0xFF)).toShort().toInt()
            val absVal = kotlin.math.abs(sample)
            if (absVal > peak) peak = absVal
            i += 2
        }
        return peak
    }

    private fun buildWavWithJunkChunk(
        sampleRate: Int,
        channels: Int,
        bitsPerSample: Int,
        pcmData: ByteArray
    ): ByteArray {
        val junkPayload = byteArrayOf(1, 2, 3) // odd size to test 2-byte RIFF padding
        val fmtChunkSize = 16
        val dataChunkSize = pcmData.size
        val riffPayloadSize = 4 + (8 + fmtChunkSize) + (8 + 4) + (8 + dataChunkSize)

        val out = ByteArrayOutputStream()
        fun writeAscii(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
        fun writeLeInt(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }
        fun writeLeShort(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeLeInt(riffPayloadSize)
        writeAscii("WAVE")

        writeAscii("fmt ")
        writeLeInt(fmtChunkSize)
        writeLeShort(1) // PCM
        writeLeShort(channels)
        writeLeInt(sampleRate)
        writeLeInt(sampleRate * channels * (bitsPerSample / 8))
        writeLeShort(channels * (bitsPerSample / 8))
        writeLeShort(bitsPerSample)

        writeAscii("JUNK")
        writeLeInt(junkPayload.size)
        out.write(junkPayload)
        out.write(0) // RIFF even padding byte

        writeAscii("data")
        writeLeInt(dataChunkSize)
        out.write(pcmData)
        return out.toByteArray()
    }
}
