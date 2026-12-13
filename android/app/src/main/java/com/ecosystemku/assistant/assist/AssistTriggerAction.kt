package com.ecosystemku.assistant.assist

/**
 * Perilaku saat Asisten Rem dipanggil lewat tombol/gesture Asisten Digital sistem atau TWS.
 */
enum class AssistTriggerAction(
    val key: String,
    val label: String,
    val description: String
) {
    QUICK_OVERLAY(
        key = "quick_overlay",
        label = "Buka Tanya Cepat (Default)",
        description = "Membuka jendela Tanya Rem ringkas untuk mengetik atau bertanya cepat."
    ),
    CALL_IF_TWS_CONNECTED(
        key = "call_if_tws",
        label = "Langsung Telepon jika TWS Terhubung",
        description = "Otomatis memulai Mode Telepon Rem di latar belakang saat TWS/Bluetooth tersambung; jika tidak, buka Tanya Cepat."
    ),
    ALWAYS_CALL(
        key = "always_call",
        label = "Selalu Langsung Telepon",
        description = "Langsung memulai Mode Telepon Rem di latar belakang setiap kali dipanggil lewat Asisten/TWS."
    );

    companion object {
        const val PREF_KEY = "asisten_assist_trigger_action"

        fun fromKey(raw: String?): AssistTriggerAction {
            val clean = raw?.trim().orEmpty()
            return entries.firstOrNull { it.key.equals(clean, ignoreCase = true) }
                ?: QUICK_OVERLAY
        }
    }
}

internal enum class AssistLaunchOutcome {
    START_BACKGROUND_CALL,
    OPEN_OVERLAY_NEED_MIC_PERMISSION,
    OPEN_OVERLAY_NEED_LLM_SETUP,
    OPEN_OVERLAY_DEFAULT
}

internal object AssistTriggerDecisionLogic {
    fun decide(
        action: AssistTriggerAction,
        isBluetoothConnected: Boolean,
        hasMicPermission: Boolean,
        isLlmConfigured: Boolean
    ): AssistLaunchOutcome {
        val wantsCall = when (action) {
            AssistTriggerAction.QUICK_OVERLAY -> false
            AssistTriggerAction.CALL_IF_TWS_CONNECTED -> isBluetoothConnected
            AssistTriggerAction.ALWAYS_CALL -> true
        }
        if (!wantsCall) return AssistLaunchOutcome.OPEN_OVERLAY_DEFAULT
        if (!hasMicPermission) return AssistLaunchOutcome.OPEN_OVERLAY_NEED_MIC_PERMISSION
        if (!isLlmConfigured) return AssistLaunchOutcome.OPEN_OVERLAY_NEED_LLM_SETUP
        return AssistLaunchOutcome.START_BACKGROUND_CALL
    }
}
