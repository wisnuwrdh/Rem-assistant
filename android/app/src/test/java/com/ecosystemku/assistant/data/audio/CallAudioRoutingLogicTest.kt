package com.ecosystemku.assistant.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAudioRoutingLogicTest {

    @Test
    fun bluetoothModeFromKeyParsesAndDefaultsToClearPhoneMic() {
        assertEquals(
            BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC,
            BluetoothCallAudioMode.fromKey("clear_phone_mic")
        )
        assertEquals(
            BluetoothCallAudioMode.TWS_MIC_SCO,
            BluetoothCallAudioMode.fromKey("tws_mic_sco")
        )
        assertEquals(
            BluetoothCallAudioMode.HYBRID_AUTO_SWITCH,
            BluetoothCallAudioMode.fromKey(" HYBRID_AUTO_SWITCH ")
        )
        assertEquals(
            BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC,
            BluetoothCallAudioMode.fromKey(null)
        )
        assertEquals(
            BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC,
            BluetoothCallAudioMode.fromKey("unknown")
        )
    }

    @Test
    fun clearAudioModeUsesA2dpNormalModeWhenAvailableAndFallsBackToScoOnlyWhenNoA2dp() {
        val a2dpDecision = CallAudioRoutingLogic.decide(
            forceSpeaker = false,
            bluetoothMode = BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC,
            phase = CallAudioPhase.LISTENING,
            hasA2dp = true,
            hasSco = true,
            hasBleHeadset = false,
            hasWired = false
        )
        assertEquals(CallAudioRoute.BLUETOOTH, a2dpDecision.route)
        assertFalse(a2dpDecision.useCommunicationMode)
        assertFalse(a2dpDecision.useSco)
        assertFalse(a2dpDecision.requiresCommunicationUsage)
        assertEquals(CallTransportKind.BLUETOOTH_A2DP, a2dpDecision.transportKind)

        val scoOnlyDecision = CallAudioRoutingLogic.decide(
            forceSpeaker = false,
            bluetoothMode = BluetoothCallAudioMode.CLEAR_AUDIO_PHONE_MIC,
            phase = CallAudioPhase.LISTENING,
            hasA2dp = false,
            hasSco = true,
            hasBleHeadset = false,
            hasWired = false
        )
        assertEquals(CallAudioRoute.BLUETOOTH, scoOnlyDecision.route)
        assertTrue(scoOnlyDecision.useCommunicationMode)
        assertTrue(scoOnlyDecision.useSco)
        assertTrue(scoOnlyDecision.requiresCommunicationUsage)
        assertEquals(CallTransportKind.BLUETOOTH_SCO, scoOnlyDecision.transportKind)
    }

    @Test
    fun twsMicScoModeKeepsScoAndCommunicationActiveDuringBothListeningAndSpeaking() {
        for (phase in listOf(CallAudioPhase.LISTENING, CallAudioPhase.SPEAKING)) {
            val decision = CallAudioRoutingLogic.decide(
                forceSpeaker = false,
                bluetoothMode = BluetoothCallAudioMode.TWS_MIC_SCO,
                phase = phase,
                hasA2dp = true,
                hasSco = true,
                hasBleHeadset = false,
                hasWired = false
            )
            assertEquals(CallAudioRoute.BLUETOOTH, decision.route)
            assertTrue(decision.useCommunicationMode)
            assertTrue(decision.useSco)
            assertTrue(decision.requiresCommunicationUsage)
            assertEquals(CallTransportKind.BLUETOOTH_SCO, decision.transportKind)
        }
    }

    @Test
    fun hybridModeSwitchesBetweenScoWhileListeningAndA2dpWhileSpeaking() {
        val listeningDecision = CallAudioRoutingLogic.decide(
            forceSpeaker = false,
            bluetoothMode = BluetoothCallAudioMode.HYBRID_AUTO_SWITCH,
            phase = CallAudioPhase.LISTENING,
            hasA2dp = true,
            hasSco = true,
            hasBleHeadset = false,
            hasWired = false
        )
        assertEquals(CallAudioRoute.BLUETOOTH, listeningDecision.route)
        assertTrue(listeningDecision.useCommunicationMode)
        assertTrue(listeningDecision.useSco)
        assertTrue(listeningDecision.requiresCommunicationUsage)
        assertEquals(CallTransportKind.BLUETOOTH_SCO, listeningDecision.transportKind)

        val speakingDecision = CallAudioRoutingLogic.decide(
            forceSpeaker = false,
            bluetoothMode = BluetoothCallAudioMode.HYBRID_AUTO_SWITCH,
            phase = CallAudioPhase.SPEAKING,
            hasA2dp = true,
            hasSco = true,
            hasBleHeadset = false,
            hasWired = false
        )
        assertEquals(CallAudioRoute.BLUETOOTH, speakingDecision.route)
        assertFalse(speakingDecision.useCommunicationMode)
        assertFalse(speakingDecision.useSco)
        assertFalse(speakingDecision.requiresCommunicationUsage)
        assertEquals(CallTransportKind.BLUETOOTH_A2DP, speakingDecision.transportKind)
    }

    @Test
    fun forceSpeakerWiredAndEarpieceFallbacksBehaveConsistently() {
        val speakerNoExternal = CallAudioRoutingLogic.decide(
            forceSpeaker = true,
            bluetoothMode = BluetoothCallAudioMode.TWS_MIC_SCO,
            phase = CallAudioPhase.LISTENING,
            hasA2dp = false,
            hasSco = false,
            hasBleHeadset = false,
            hasWired = false
        )
        assertEquals(CallAudioRoute.SPEAKER, speakerNoExternal.route)
        assertFalse(speakerNoExternal.requiresCommunicationUsage)

        val speakerWithBt = CallAudioRoutingLogic.decide(
            forceSpeaker = true,
            bluetoothMode = BluetoothCallAudioMode.TWS_MIC_SCO,
            phase = CallAudioPhase.LISTENING,
            hasA2dp = true,
            hasSco = true,
            hasBleHeadset = false,
            hasWired = false
        )
        assertEquals(CallAudioRoute.SPEAKER, speakerWithBt.route)
        assertTrue(speakerWithBt.requiresCommunicationUsage)

        val wired = CallAudioRoutingLogic.decide(
            forceSpeaker = false,
            bluetoothMode = BluetoothCallAudioMode.TWS_MIC_SCO,
            phase = CallAudioPhase.LISTENING,
            hasA2dp = false,
            hasSco = false,
            hasBleHeadset = false,
            hasWired = true
        )
        assertEquals(CallAudioRoute.WIRED_HEADSET, wired.route)
        assertFalse(wired.requiresCommunicationUsage)

        val earpiece = CallAudioRoutingLogic.decide(
            forceSpeaker = false,
            bluetoothMode = BluetoothCallAudioMode.TWS_MIC_SCO,
            phase = CallAudioPhase.LISTENING,
            hasA2dp = false,
            hasSco = false,
            hasBleHeadset = false,
            hasWired = false
        )
        assertEquals(CallAudioRoute.EARPIECE, earpiece.route)
        assertTrue(earpiece.requiresCommunicationUsage)
    }

    @Test
    fun cueToneGeneratorProducesNonZeroPcm16Buffers() {
        val micBeep = CallAudioRouter.buildCueTonePcm16(sampleRate = 16_000, isConnectChime = false)
        val connectChime = CallAudioRouter.buildCueTonePcm16(sampleRate = 16_000, isConnectChime = true)
        assertTrue(micBeep.isNotEmpty())
        assertTrue(micBeep.size % 2 == 0)
        assertTrue(connectChime.size > micBeep.size)
        assertTrue(connectChime.any { it.toInt() != 0 })
    }
}
