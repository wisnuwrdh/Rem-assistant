package com.ecosystemku.assistant.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryLlmPrefsStorage(
    initial: Map<String, String> = emptyMap()
) : TtsPrefsStorage {
    val data: MutableMap<String, String> = initial.toMutableMap()

    override fun getString(key: String): String? = data[key]

    override fun putString(key: String, value: String?) {
        if (value == null) data.remove(key) else data[key] = value
    }
}

class ApiKeyStoreLlmProfileTest {

    private val fakeDecrypt: (String) -> String = { raw ->
        if (raw.startsWith("enc:")) raw.removePrefix("enc:") else raw
    }

    @Test
    fun defaultsToPrimaryProfileAndLegacyKeysMapToPrimary() {
        val storage = InMemoryLlmPrefsStorage(
            mapOf(
                "cfg_llm_base_url" to "https://paket.example/v1",
                "cfg_llm_model" to "model-paket-170m",
                "enc_llm_api_key" to "enc:sk-primary-123"
            )
        )

        assertEquals(LlmProfileSlot.PRIMARY, LlmProfileConfigStoreLogic.getActiveChatProfile(storage, fakeDecrypt))
        assertEquals("Utama", LlmProfileConfigStoreLogic.getProfileLabel(LlmProfileSlot.PRIMARY, storage))
        assertEquals("Alternatif", LlmProfileConfigStoreLogic.getProfileLabel(LlmProfileSlot.ALT, storage))
        assertTrue(LlmProfileConfigStoreLogic.isProfileConfigured(LlmProfileSlot.PRIMARY, storage, fakeDecrypt))
        assertFalse(LlmProfileConfigStoreLogic.isProfileConfigured(LlmProfileSlot.ALT, storage, fakeDecrypt))
    }

    @Test
    fun cannotSwitchToAltWhenUnconfiguredAndFallsBackSafely() {
        val storage = InMemoryLlmPrefsStorage(
            mapOf(
                "cfg_llm_alt_base_url" to "https://router.ariaseta.com/v1",
                "cfg_llm_alt_model" to "deepseek-v4.1-flash:uncensored"
                // API key intentionally missing
            )
        )

        assertFalse(LlmProfileConfigStoreLogic.setActiveChatProfile(LlmProfileSlot.ALT, storage, fakeDecrypt))
        assertEquals(LlmProfileSlot.PRIMARY, LlmProfileConfigStoreLogic.getActiveChatProfile(storage, fakeDecrypt))

        // Even if pref was manually written as "alt", resolution falls back to PRIMARY
        storage.putString(LlmProfileConfigStoreLogic.PREF_ACTIVE_PROFILE, LlmProfileSlot.ALT.key)
        assertEquals(LlmProfileSlot.PRIMARY, LlmProfileConfigStoreLogic.getActiveChatProfile(storage, fakeDecrypt))
    }

    @Test
    fun altProfileSwitchesCleanlyAndResetsWhenRequiredFieldCleared() {
        val storage = InMemoryLlmPrefsStorage(
            mapOf(
                "cfg_llm_base_url" to "https://paket.example/v1",
                "cfg_llm_model" to "model-paket-170m",
                "enc_llm_api_key" to "enc:sk-primary-123",
                "cfg_llm_alt_base_url" to "https://router.ariaseta.com/v1",
                "cfg_llm_alt_model" to "deepseek-v4.1-flash:uncensored",
                "enc_llm_alt_api_key" to "enc:sk-alt-999",
                "cfg_llm_primary_label" to "  Paket 170M  ",
                "cfg_llm_alt_label" to "  Cadangan  "
            )
        )

        assertEquals("Paket 170M", LlmProfileConfigStoreLogic.getProfileLabel(LlmProfileSlot.PRIMARY, storage))
        assertEquals("Cadangan", LlmProfileConfigStoreLogic.getProfileLabel(LlmProfileSlot.ALT, storage))
        assertTrue(LlmProfileConfigStoreLogic.setActiveChatProfile(LlmProfileSlot.ALT, storage, fakeDecrypt))
        assertEquals(LlmProfileSlot.ALT, LlmProfileConfigStoreLogic.getActiveChatProfile(storage, fakeDecrypt))

        // Editing primary must not disturb active ALT profile
        storage.putString("cfg_llm_model", "model-paket-v2")
        LlmProfileConfigStoreLogic.sanitizeActiveProfileAfterEdit(AiConfigField.LLM_MODEL, storage, fakeDecrypt)
        assertEquals(LlmProfileSlot.ALT, LlmProfileConfigStoreLogic.getActiveChatProfile(storage, fakeDecrypt))

        // Clearing ALT API key automatically falls back to PRIMARY
        storage.putString("enc_llm_alt_api_key", null)
        LlmProfileConfigStoreLogic.sanitizeActiveProfileAfterEdit(AiConfigField.LLM_ALT_API_KEY, storage, fakeDecrypt)
        assertEquals(LlmProfileSlot.PRIMARY, LlmProfileConfigStoreLogic.getActiveChatProfile(storage, fakeDecrypt))
        assertEquals(LlmProfileSlot.PRIMARY.key, storage.getString(LlmProfileConfigStoreLogic.PREF_ACTIVE_PROFILE))
    }

    @Test
    fun rejectsNonHttpBaseUrlAndCapsLongLabels() {
        val storage = InMemoryLlmPrefsStorage(
            mapOf(
                "cfg_llm_alt_base_url" to "ftp://invalid.example/v1",
                "cfg_llm_alt_model" to "some-model",
                "enc_llm_alt_api_key" to "enc:sk-123",
                "cfg_llm_alt_label" to "A".repeat(45)
            )
        )

        assertFalse(LlmProfileConfigStoreLogic.isProfileConfigured(LlmProfileSlot.ALT, storage, fakeDecrypt))
        assertEquals(28, LlmProfileConfigStoreLogic.getProfileLabel(LlmProfileSlot.ALT, storage).length)
    }
}
