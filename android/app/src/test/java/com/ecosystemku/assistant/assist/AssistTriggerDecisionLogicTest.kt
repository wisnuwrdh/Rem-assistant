package com.ecosystemku.assistant.assist

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistTriggerDecisionLogicTest {

    @Test
    fun assistTriggerActionFromKeyParsesAndDefaultsToQuickOverlay() {
        assertEquals(AssistTriggerAction.QUICK_OVERLAY, AssistTriggerAction.fromKey("quick_overlay"))
        assertEquals(AssistTriggerAction.CALL_IF_TWS_CONNECTED, AssistTriggerAction.fromKey("call_if_tws"))
        assertEquals(AssistTriggerAction.ALWAYS_CALL, AssistTriggerAction.fromKey(" ALWAYS_CALL "))
        assertEquals(AssistTriggerAction.QUICK_OVERLAY, AssistTriggerAction.fromKey(null))
        assertEquals(AssistTriggerAction.QUICK_OVERLAY, AssistTriggerAction.fromKey("invalid"))
    }

    @Test
    fun quickOverlayAlwaysOpensDefaultOverlay() {
        assertEquals(
            AssistLaunchOutcome.OPEN_OVERLAY_DEFAULT,
            AssistTriggerDecisionLogic.decide(
                action = AssistTriggerAction.QUICK_OVERLAY,
                isBluetoothConnected = true,
                hasMicPermission = true,
                isLlmConfigured = true
            )
        )
    }

    @Test
    fun callIfTwsConnectedChecksBluetoothMicAndLlm() {
        assertEquals(
            AssistLaunchOutcome.OPEN_OVERLAY_DEFAULT,
            AssistTriggerDecisionLogic.decide(
                action = AssistTriggerAction.CALL_IF_TWS_CONNECTED,
                isBluetoothConnected = false,
                hasMicPermission = true,
                isLlmConfigured = true
            )
        )
        assertEquals(
            AssistLaunchOutcome.OPEN_OVERLAY_NEED_MIC_PERMISSION,
            AssistTriggerDecisionLogic.decide(
                action = AssistTriggerAction.CALL_IF_TWS_CONNECTED,
                isBluetoothConnected = true,
                hasMicPermission = false,
                isLlmConfigured = true
            )
        )
        assertEquals(
            AssistLaunchOutcome.OPEN_OVERLAY_NEED_LLM_SETUP,
            AssistTriggerDecisionLogic.decide(
                action = AssistTriggerAction.CALL_IF_TWS_CONNECTED,
                isBluetoothConnected = true,
                hasMicPermission = true,
                isLlmConfigured = false
            )
        )
        assertEquals(
            AssistLaunchOutcome.START_BACKGROUND_CALL,
            AssistTriggerDecisionLogic.decide(
                action = AssistTriggerAction.CALL_IF_TWS_CONNECTED,
                isBluetoothConnected = true,
                hasMicPermission = true,
                isLlmConfigured = true
            )
        )
    }

    @Test
    fun alwaysCallStartsBackgroundCallEvenWithoutBluetoothWhenReady() {
        assertEquals(
            AssistLaunchOutcome.START_BACKGROUND_CALL,
            AssistTriggerDecisionLogic.decide(
                action = AssistTriggerAction.ALWAYS_CALL,
                isBluetoothConnected = false,
                hasMicPermission = true,
                isLlmConfigured = true
            )
        )
        assertEquals(
            AssistLaunchOutcome.OPEN_OVERLAY_NEED_MIC_PERMISSION,
            AssistTriggerDecisionLogic.decide(
                action = AssistTriggerAction.ALWAYS_CALL,
                isBluetoothConnected = false,
                hasMicPermission = false,
                isLlmConfigured = true
            )
        )
    }
}
