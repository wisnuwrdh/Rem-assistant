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
