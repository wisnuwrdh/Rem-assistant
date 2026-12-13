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
}
