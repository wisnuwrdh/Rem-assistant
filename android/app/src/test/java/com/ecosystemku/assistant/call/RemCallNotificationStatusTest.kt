package com.ecosystemku.assistant.call

import com.ecosystemku.assistant.data.audio.BluetoothCallAudioMode
import com.ecosystemku.assistant.data.audio.CallAudioRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class RemCallNotificationStatusTest {

    @Test
    fun notificationStatusTextReflectsPhaseAndBluetoothMode() {
        assertEquals(
            "Mendengarkan… · TWS (Mic SCO)",
            RemCallForegroundService.buildNotificationStatusText(
                RemCallSessionState(
                    isCallActive = true,
                    isRecognizerListening = true,
                    callAudioRoute = CallAudioRoute.BLUETOOTH,
                    bluetoothAudioMode = BluetoothCallAudioMode.TWS_MIC_SCO
                )
            )
        )
        assertEquals(
            "Rem berbicara… · TWS (Hybrid)",
            RemCallForegroundService.buildNotificationStatusText(
                RemCallSessionState(
                    isCallActive = true,
                    isSpeaking = true,
                    callAudioRoute = CallAudioRoute.BLUETOOTH,
                    bluetoothAudioMode = BluetoothCallAudioMode.HYBRID_AUTO_SWITCH
                )
            )
        )
        assertEquals(
            "Mikrofon dibisukan · Speaker",
            RemCallForegroundService.buildNotificationStatusText(
                RemCallSessionState(
                    isCallActive = true,
                    isMicMuted = true,
                    callAudioRoute = CallAudioRoute.SPEAKER
                )
            )
        )
        assertEquals(
            "Berpikir… · TWS (Suara Jernih)",
            RemCallForegroundService.buildNotificationStatusText(
                RemCallSessionState(
                    isCallActive = true,
                    isThinking = true,
                    callAudioRoute = CallAudioRoute.BLUETOOTH,
                    bluetoothAudioMode = BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC
                )
            )
        )
    }
}
