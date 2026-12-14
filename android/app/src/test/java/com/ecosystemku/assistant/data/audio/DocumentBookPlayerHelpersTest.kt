package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentBookPlayerHelpersTest {

    @Test
    fun previousAndNextTargetNavigationBehavesAsExpected() {
        assertEquals(2 to 0, DocumentBookPlayerHelpers.resolvePreviousTarget(chunkIndex = 2, sentenceIndex = 3))
        assertEquals(1 to 0, DocumentBookPlayerHelpers.resolvePreviousTarget(chunkIndex = 2, sentenceIndex = 1))
        assertEquals(0 to 0, DocumentBookPlayerHelpers.resolvePreviousTarget(chunkIndex = 0, sentenceIndex = 0))

        assertEquals(2 to 0, DocumentBookPlayerHelpers.resolveNextTarget(chunkIndex = 1, totalChunks = 4))
        assertNull(DocumentBookPlayerHelpers.resolveNextTarget(chunkIndex = 3, totalChunks = 4))
    }

    @Test
    fun sleepTimerCountdownAndSpeedCycleWorkCleanly() {
        val (rem1, expired1) = DocumentBookPlayerHelpers.computeSleepTimerTick(
            preset = SleepTimerPreset.MIN_15,
            remainingMs = 5_000L,
            deltaMs = 2_000L
        )
        assertEquals(3_000L, rem1)
        assertFalse(expired1)

        val (rem2, expired2) = DocumentBookPlayerHelpers.computeSleepTimerTick(
            preset = SleepTimerPreset.MIN_15,
            remainingMs = 1_500L,
            deltaMs = 2_000L
        )
        assertEquals(0L, rem2)
        assertTrue(expired2)

        assertEquals(1.2f, DocumentBookPlayerHelpers.nextSpeedPreset(1.0f), 0.01f)
        assertEquals(0.8f, DocumentBookPlayerHelpers.nextSpeedPreset(1.5f), 0.01f)
    }

    @Test
    fun audioFocusActionPausesTransientlyAndAutoResumesOnGain() {
        assertEquals(
            BookAudioFocusAction.PAUSE_TRANSIENT,
            DocumentBookPlayerHelpers.resolveAudioFocusAction(
                focusChange = -2, // AUDIOFOCUS_LOSS_TRANSIENT
                isPlaying = true,
                pausedByTransientFocusLoss = false
            )
        )
        assertEquals(
            BookAudioFocusAction.PAUSE_TRANSIENT,
            DocumentBookPlayerHelpers.resolveAudioFocusAction(
                focusChange = -3, // AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
                isPlaying = true,
                pausedByTransientFocusLoss = false
            )
        )
        assertEquals(
            BookAudioFocusAction.RESUME_FROM_TRANSIENT,
            DocumentBookPlayerHelpers.resolveAudioFocusAction(
                focusChange = 1, // AUDIOFOCUS_GAIN
                isPlaying = false,
                pausedByTransientFocusLoss = true
            )
        )
        assertEquals(
            BookAudioFocusAction.NONE,
            DocumentBookPlayerHelpers.resolveAudioFocusAction(
                focusChange = 1, // AUDIOFOCUS_GAIN when user manually paused
                isPlaying = false,
                pausedByTransientFocusLoss = false
            )
        )
        assertEquals(
            BookAudioFocusAction.PAUSE_PERMANENT,
            DocumentBookPlayerHelpers.resolveAudioFocusAction(
                focusChange = -1, // AUDIOFOCUS_LOSS
                isPlaying = true,
                pausedByTransientFocusLoss = false
            )
        )
    }

    @Test
    fun artworkSampleSizeAndZeroWriteLimitBehaveCorrectly() {
        assertEquals(1, DocumentBookPlayerHelpers.computeArtworkInSampleSize(256, 256, 256))
        assertEquals(8, DocumentBookPlayerHelpers.computeArtworkInSampleSize(2048, 2048, 256))
        assertFalse(DocumentBookPlayerHelpers.isZeroWriteLimitExceeded(5))
        assertTrue(DocumentBookPlayerHelpers.isZeroWriteLimitExceeded(DocumentBookPlayerHelpers.MAX_ZERO_WRITES + 1))
    }
}
