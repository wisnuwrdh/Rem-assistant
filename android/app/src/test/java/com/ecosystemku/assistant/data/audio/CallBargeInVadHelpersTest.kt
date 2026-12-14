package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallBargeInVadHelpersTest {

    @Test
    fun computesPcm16RmsAndAdaptiveThresholdAcrossRoutes() {
        val silence = ShortArray(320) { 0 }
        assertEquals(0f, CallBargeInVadHelpers.computePcm16Rms(silence, silence.size), 1e-5f)

        val halfScale = ShortArray(320) { 16384 }
        val rms = CallBargeInVadHelpers.computePcm16Rms(halfScale, halfScale.size)
        assertTrue(rms in 0.49f..0.51f)

        val btThreshold = CallBargeInVadHelpers.computeEffectiveThreshold(
            route = CallAudioRoute.BLUETOOTH,
            isRemVocalizing = true,
            remMouthLevel = 0.7f,
            noiseFloor = 0.01f
        )
        val speakerThreshold = CallBargeInVadHelpers.computeEffectiveThreshold(
            route = CallAudioRoute.SPEAKER,
            isRemVocalizing = true,
            remMouthLevel = 0.7f,
            noiseFloor = 0.01f
        )
        assertTrue(speakerThreshold > btThreshold)

        val thinkingThreshold = CallBargeInVadHelpers.computeEffectiveThreshold(
            route = CallAudioRoute.SPEAKER,
            isRemVocalizing = false,
            remMouthLevel = 0f,
            noiseFloor = 0.01f
        )
        assertTrue(speakerThreshold > thinkingThreshold)

        assertTrue(
            CallBargeInVadHelpers.requiredConsecutiveFrames(CallAudioRoute.SPEAKER, true) >
                CallBargeInVadHelpers.requiredConsecutiveFrames(CallAudioRoute.BLUETOOTH, true)
        )
    }

    @Test
    fun formatsInterruptedAssistantContentCleanly() {
        assertEquals(
            "Baik Tuan, langkah pertamanya… [disela]",
            CallBargeInVadHelpers.buildInterruptedAssistantContent("Baik Tuan, langkah pertamanya.")
        )
        assertEquals(
            "Sebentar Tuan… [disela]",
            CallBargeInVadHelpers.buildInterruptedAssistantContent("Sebentar Tuan...")
        )
        assertEquals(
            "",
            CallBargeInVadHelpers.buildInterruptedAssistantContent("   ")
        )
    }
}
