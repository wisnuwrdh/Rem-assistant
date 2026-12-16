package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LocalPiperAudioHelpersTest {

    @Test
    fun normalizeAudioScalesPeakToTargetAndNeverExceeds095() {
        val raw = floatArrayOf(0.5f, -1.6f, 0.2f, 0.8f)
        val normalized = LocalPiperAudioHelpers.normalizeAudio(raw, targetPeak = 0.94f)

        assertEquals(raw.size, normalized.size)
        val maxAmp = normalized.maxOf { abs(it) }
        assertEquals(0.94f, maxAmp, 1e-4f)
        assertTrue(maxAmp <= 0.95f)
        assertEquals(-0.94f, normalized[1], 1e-4f)
        assertEquals(0.47f, normalized[3], 1e-4f)

        // Even if a caller passes a higher targetPeak, safeguard caps at 0.95f
        val capped = LocalPiperAudioHelpers.normalizeAudio(raw, targetPeak = 1.2f)
        assertTrue(capped.maxOf { abs(it) } <= 0.95f)
    }

    @Test
    fun normalizeAudioHandlesEmptyAndSilentArraysWithoutAmplifyingNoise() {
        val empty = LocalPiperAudioHelpers.normalizeAudio(FloatArray(0))
        assertEquals(0, empty.size)

        val silentNoise = floatArrayOf(0f, 1e-6f, -5e-7f, 2e-5f)
        val result = LocalPiperAudioHelpers.normalizeAudio(silentNoise)
        assertEquals(silentNoise.size, result.size)
        for (i in silentNoise.indices) {
            assertEquals(silentNoise[i], result[i], 1e-9f)
        }
    }

    @Test
    fun applyDeclickEnvelopeTapersEdgesToZeroWithoutAlteringMiddleSpeech() {
        val sampleRate = 22_050
        val total = sampleRate / 5 // 200ms = 4410 samples
        val raw = FloatArray(total) { 0.6f }

        val smoothed = LocalPiperAudioHelpers.applyDeclickEnvelope(raw, sampleRate = sampleRate)
        assertEquals(total, smoothed.size)
        assertEquals(0f, smoothed.first(), 1e-5f)
        assertEquals(0f, smoothed.last(), 1e-5f)
        assertTrue(smoothed[10] in 0.001f..0.3f)
        assertTrue(smoothed[total - 20] in 0.0001f..0.2f)
        assertEquals(0.6f, smoothed[total / 2], 1e-5f)
        // Original array must remain untouched
        assertEquals(0.6f, raw.first(), 1e-5f)
        assertEquals(0.6f, raw.last(), 1e-5f)
    }

    @Test
    fun applyDeclickEnvelopeSkipsTinyOrInvalidArrays() {
        val tiny = floatArrayOf(0.5f, -0.5f, 0.25f)
        val out = LocalPiperAudioHelpers.applyDeclickEnvelope(tiny, sampleRate = 22_050)
        assertEquals(tiny.size, out.size)
        assertEquals(0.5f, out[0], 1e-6f)
        assertEquals(0.25f, out[2], 1e-6f)
    }

    @Test
    fun resolveNumThreadsClampsBetweenTwoAndFour() {
        assertEquals(2, LocalPiperAudioHelpers.resolveNumThreads(1))
        assertEquals(2, LocalPiperAudioHelpers.resolveNumThreads(2))
        assertEquals(3, LocalPiperAudioHelpers.resolveNumThreads(3))
        assertEquals(4, LocalPiperAudioHelpers.resolveNumThreads(4))
        assertEquals(4, LocalPiperAudioHelpers.resolveNumThreads(8))
    }

    @Test
    fun computeSliceMouthLevelProducesZeroForSilenceAndBoundedEnvelopeForSpeech() {
        val silence = FloatArray(512) { 0f }
        val (silentLevel, silentSmooth) = LocalPiperAudioHelpers.computeSliceMouthLevel(
            samples = silence,
            offset = 0,
            count = silence.size,
            prevSmoothed = 0.0
        )
        assertEquals(0f, silentLevel, 1e-6f)
        assertEquals(0.0, silentSmooth, 1e-6)

        val speech = FloatArray(512) { 0.4f }
        val (speechLevel, speechSmooth) = LocalPiperAudioHelpers.computeSliceMouthLevel(
            samples = speech,
            offset = 0,
            count = speech.size,
            prevSmoothed = 0.0
        )
        assertTrue(speechLevel in 0.4f..1.0f)
        assertTrue(speechSmooth > 0.4)
    }

    @Test
    fun computeSynthTimeoutScalesWithTextAndIsBounded() {
        assertEquals(20_000L, LocalPiperAudioHelpers.computeSynthTimeoutMs(0))
        assertEquals(20_000L, LocalPiperAudioHelpers.computeSynthTimeoutMs(-5))
        assertEquals(20_000L + 240L * 150L, LocalPiperAudioHelpers.computeSynthTimeoutMs(240))
        assertEquals(120_000L, LocalPiperAudioHelpers.computeSynthTimeoutMs(1_000_000))
        assertTrue(
            LocalPiperAudioHelpers.computeSynthTimeoutMs(300) >
                LocalPiperAudioHelpers.computeSynthTimeoutMs(100)
        )
    }

    @Test
    fun isIdleLongEnoughComparesElapsedAgainstThreshold() {
        assertTrue(LocalPiperAudioHelpers.isIdleLongEnough(nowMs = 10_000L, lastUsedMs = 0L, minIdleMs = 10_000L))
        assertTrue(!LocalPiperAudioHelpers.isIdleLongEnough(nowMs = 9_999L, lastUsedMs = 0L, minIdleMs = 10_000L))
        assertTrue(LocalPiperAudioHelpers.isIdleLongEnough(nowMs = 5L, lastUsedMs = 5L, minIdleMs = 0L))
    }

    @Test
    fun onlyDeadObjectAndGenericErrorAreRecoverableTrackWriteErrors() {
        assertTrue(LocalPiperAudioHelpers.isRecoverableTrackWriteError(-6)) // ERROR_DEAD_OBJECT
        assertTrue(LocalPiperAudioHelpers.isRecoverableTrackWriteError(-1)) // ERROR
        assertTrue(!LocalPiperAudioHelpers.isRecoverableTrackWriteError(-2)) // ERROR_BAD_VALUE
        assertTrue(!LocalPiperAudioHelpers.isRecoverableTrackWriteError(-3)) // ERROR_INVALID_OPERATION
        assertTrue(!LocalPiperAudioHelpers.isRecoverableTrackWriteError(0))
        assertTrue(!LocalPiperAudioHelpers.isRecoverableTrackWriteError(512))
    }
}
