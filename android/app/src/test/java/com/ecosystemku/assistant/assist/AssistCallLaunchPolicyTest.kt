package com.ecosystemku.assistant.assist

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistCallLaunchPolicyTest {

    @Test
    fun directCallRequiresBothPreferenceAndConnectedBluetoothAudio() {
        assertFalse(
            AssistCallLaunchPolicy.shouldLaunchDirectCall(
                directCallEnabled = false,
                bluetoothAudioConnected = false
            )
        )
        assertFalse(
            AssistCallLaunchPolicy.shouldLaunchDirectCall(
                directCallEnabled = false,
                bluetoothAudioConnected = true
            )
        )
        assertFalse(
            AssistCallLaunchPolicy.shouldLaunchDirectCall(
                directCallEnabled = true,
                bluetoothAudioConnected = false
            )
        )
        assertTrue(
            AssistCallLaunchPolicy.shouldLaunchDirectCall(
                directCallEnabled = true,
                bluetoothAudioConnected = true
            )
        )
    }

    @Test
    fun systemAssistActionsMatchTwsAndHeadsetIntents() {
        assertTrue(AssistCallLaunchPolicy.isSystemAssistAction("android.intent.action.ASSIST"))
        assertTrue(AssistCallLaunchPolicy.isSystemAssistAction("android.intent.action.VOICE_COMMAND"))
        assertTrue(AssistCallLaunchPolicy.isSystemAssistAction("android.intent.action.SEARCH_LONG_PRESS"))
        assertTrue(AssistCallLaunchPolicy.isSystemAssistAction("android.speech.action.VOICE_SEARCH_HANDS_FREE"))
        assertFalse(AssistCallLaunchPolicy.isSystemAssistAction(null))
        assertFalse(AssistCallLaunchPolicy.isSystemAssistAction("android.intent.action.MAIN"))
    }
}
