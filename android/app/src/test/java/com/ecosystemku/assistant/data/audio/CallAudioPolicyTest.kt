package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAudioPolicyTest {

    @Test
    fun twsMicModeAndSttModeFallBackToDefaults() {
        assertEquals(TwsMicMode.PHONE_MIC, TwsMicMode.fromKey(null))
        assertEquals(TwsMicMode.PHONE_MIC, TwsMicMode.fromKey("unknown"))
        assertEquals(TwsMicMode.TWS_HYBRID, TwsMicMode.fromKey(TwsMicMode.TWS_HYBRID.key))
        assertEquals(TwsMicMode.TWS_SCO_INSTANT, TwsMicMode.fromKey(TwsMicMode.TWS_SCO_INSTANT.key))

        assertEquals(CallSttMode.SYSTEM_SPEECH, CallSttMode.fromKey(null))
        assertEquals(CallSttMode.SYSTEM_SPEECH, CallSttMode.fromKey("unknown"))
        assertEquals(CallSttMode.CLOUD_WHISPER, CallSttMode.fromKey(CallSttMode.CLOUD_WHISPER.key))
    }

    @Test
    fun scoPreferenceRespectsModeAndTurnPhase() {
        assertFalse(CallAudioPolicyHelpers.shouldPreferBluetoothSco(TwsMicMode.PHONE_MIC, isListeningTurnActive = true))
        assertFalse(CallAudioPolicyHelpers.shouldPreferBluetoothSco(TwsMicMode.PHONE_MIC, isListeningTurnActive = false))

        assertTrue(CallAudioPolicyHelpers.shouldPreferBluetoothSco(TwsMicMode.TWS_SCO_INSTANT, isListeningTurnActive = true))
        assertTrue(CallAudioPolicyHelpers.shouldPreferBluetoothSco(TwsMicMode.TWS_SCO_INSTANT, isListeningTurnActive = false))

        assertTrue(CallAudioPolicyHelpers.shouldPreferBluetoothSco(TwsMicMode.TWS_HYBRID, isListeningTurnActive = true))
        assertFalse(CallAudioPolicyHelpers.shouldPreferBluetoothSco(TwsMicMode.TWS_HYBRID, isListeningTurnActive = false))
    }

    @Test
    fun vadThresholdAndRmsNormalizationStayWithinBounds() {
        assertTrue(CallVadStateHelpers.computeSpeechThreshold(0.001f) >= 0.028f)
        assertTrue(CallVadStateHelpers.computeSpeechThreshold(0.05f) > 0.028f)
        assertEquals(0f, CallVadStateHelpers.normalizeUiRms(0f), 0.0001f)
        assertEquals(1f, CallVadStateHelpers.normalizeUiRms(1f), 0.0001f)
    }
}
