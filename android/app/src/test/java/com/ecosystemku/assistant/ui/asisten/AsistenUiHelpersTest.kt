package com.ecosystemku.assistant.ui.asisten

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AsistenUiHelpersTest {

    @Test
    fun computeStageDragOutcomeTriggersAutoHideBelowThresholdWithoutShrinkingBelowMin() {
        val hidden = AsistenSessionModeHelpers.computeStageDragOutcome(
            currentFraction = 0.36f,
            deltaFraction = -0.18f
        )
        assertTrue(hidden is StageDragOutcome.HideStage)

        val clampedMin = AsistenSessionModeHelpers.computeStageDragOutcome(
            currentFraction = 0.36f,
            deltaFraction = -0.05f
        )
        assertEquals(StageDragOutcome.Resize(0.35f), clampedMin)

        val clampedMax = AsistenSessionModeHelpers.computeStageDragOutcome(
            currentFraction = 0.65f,
            deltaFraction = 0.15f
        )
        assertEquals(StageDragOutcome.Resize(0.70f), clampedMax)
    }

    @Test
    fun temporaryGreetingMessageUsesNonDbSessionAndNegativeId() {
        val msg = AsistenSessionModeHelpers.buildTemporaryGreetingMessage(id = -5L)
        assertEquals(-5L, msg.id)
        assertEquals(0L, msg.sessionId)
        assertEquals("assistant", msg.role)
        assertTrue(msg.content.contains("Temporary", ignoreCase = true))
        assertTrue(msg.content.contains("Read-Only", ignoreCase = true))
    }

    @Test
    fun stageBubbleClipPolicyMutesOnlyAutoIdleWhileTyping() {
        assertTrue(
            AsistenSessionModeHelpers.shouldPlayStageBubbleClip(
                isAutoIdle = true,
                isImeVisible = false,
                hasInputText = false
            )
        )
        assertFalse(
            AsistenSessionModeHelpers.shouldPlayStageBubbleClip(
                isAutoIdle = true,
                isImeVisible = true,
                hasInputText = false
            )
        )
        assertFalse(
            AsistenSessionModeHelpers.shouldPlayStageBubbleClip(
                isAutoIdle = true,
                isImeVisible = false,
                hasInputText = true
            )
        )
        assertTrue(
            AsistenSessionModeHelpers.shouldPlayStageBubbleClip(
                isAutoIdle = false,
                isImeVisible = true,
                hasInputText = true
            )
        )
    }

    @Test
    fun miniBarProgressClampsAndHandlesZeroDuration() {
        assertEquals(0f, computeMiniBarProgress(elapsedMs = 5_000L, totalMs = 0L), 0.0001f)
        assertEquals(0f, computeMiniBarProgress(elapsedMs = -1_000L, totalMs = 10_000L), 0.0001f)
        assertEquals(0.5f, computeMiniBarProgress(elapsedMs = 5_000L, totalMs = 10_000L), 0.0001f)
        assertEquals(1f, computeMiniBarProgress(elapsedMs = 15_000L, totalMs = 10_000L), 0.0001f)
    }
}
