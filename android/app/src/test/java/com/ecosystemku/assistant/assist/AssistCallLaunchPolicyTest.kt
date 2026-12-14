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
}
