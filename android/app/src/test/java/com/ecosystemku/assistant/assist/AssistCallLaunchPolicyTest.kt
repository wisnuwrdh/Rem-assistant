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
    fun twsVoiceCommandActionsExcludeHomeAssistIntent() {
        assertFalse(AssistCallLaunchPolicy.isTwsVoiceCommandAction("android.intent.action.ASSIST"))
        assertTrue(AssistCallLaunchPolicy.isTwsVoiceCommandAction("android.intent.action.VOICE_COMMAND"))
        assertTrue(AssistCallLaunchPolicy.isTwsVoiceCommandAction("android.intent.action.SEARCH_LONG_PRESS"))
        assertTrue(AssistCallLaunchPolicy.isTwsVoiceCommandAction("android.speech.action.VOICE_SEARCH_HANDS_FREE"))
        assertFalse(AssistCallLaunchPolicy.isTwsVoiceCommandAction(null))
        assertFalse(AssistCallLaunchPolicy.isTwsVoiceCommandAction("android.intent.action.MAIN"))
    }
}
