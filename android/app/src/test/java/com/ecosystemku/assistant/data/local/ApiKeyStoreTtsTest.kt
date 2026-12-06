package com.ecosystemku.assistant.data.local

import com.ecosystemku.assistant.data.audio.TtsLanguagePreset
import com.ecosystemku.assistant.data.audio.TtsProviderId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class InMemoryTtsPrefsStorage(
    initial: Map<String, String> = emptyMap()
) : TtsPrefsStorage {
    val data: MutableMap<String, String> = initial.toMutableMap()

    override fun getString(key: String): String? = data[key]

    override fun putString(key: String, value: String?) {
        if (value == null) data.remove(key) else data[key] = value
    }
}

class ApiKeyStoreTtsTest {

    private val fakeEncrypt: (String) -> String = { "enc:$it" }
    private val fakeDecrypt: (String) -> String = { raw ->
        if (raw.startsWith("enc:")) raw.removePrefix("enc:") else raw
    }

    @Test
    fun perProviderCredentialsAndLanguageAreIsolated() {
        val storage = InMemoryTtsPrefsStorage()

        TtsConfigStoreLogic.setField(TtsProviderId.ELEVENLABS, TtsFieldKind.API_KEY, "el_secret_1234", storage, fakeEncrypt)
        TtsConfigStoreLogic.setField(TtsProviderId.ELEVENLABS, TtsFieldKind.VOICE_ID, "el_voice_1", storage, fakeEncrypt)
        TtsConfigStoreLogic.setField(TtsProviderId.ELEVENLABS, TtsFieldKind.MODEL, "eleven_turbo_v2_5", storage, fakeEncrypt)
        TtsConfigStoreLogic.setField(TtsProviderId.ELEVENLABS, TtsFieldKind.BASE_URL, "https://custom.el/v1", storage, fakeEncrypt)
        TtsConfigStoreLogic.setField(TtsProviderId.ELEVENLABS, TtsFieldKind.LANGUAGE, "en", storage, fakeEncrypt)

        TtsConfigStoreLogic.setField(TtsProviderId.FISH_AUDIO, TtsFieldKind.API_KEY, "fish_secret_9876", storage, fakeEncrypt)
        TtsConfigStoreLogic.setField(TtsProviderId.FISH_AUDIO, TtsFieldKind.VOICE_ID, "fish_voice_2", storage, fakeEncrypt)
        TtsConfigStoreLogic.setField(TtsProviderId.FISH_AUDIO, TtsFieldKind.MODEL, "s2.1-pro", storage, fakeEncrypt)
        TtsConfigStoreLogic.setField(TtsProviderId.FISH_AUDIO, TtsFieldKind.BASE_URL, "https://custom.fish/v1/tts", storage, fakeEncrypt)
        TtsConfigStoreLogic.setField(TtsProviderId.FISH_AUDIO, TtsFieldKind.LANGUAGE, "ja", storage, fakeEncrypt)

        val elCfg = TtsConfigStoreLogic.getProviderConfig(TtsProviderId.ELEVENLABS, storage, fakeDecrypt)
        assertEquals("el_secret_1234", elCfg.apiKey)
        assertEquals("el_voice_1", elCfg.voiceId)
        assertEquals("eleven_turbo_v2_5", elCfg.model)
        assertEquals("https://custom.el/v1", elCfg.baseUrl)
        assertEquals("en", elCfg.languageCode)

        val fishCfg = TtsConfigStoreLogic.getProviderConfig(TtsProviderId.FISH_AUDIO, storage, fakeDecrypt)
        assertEquals("fish_secret_9876", fishCfg.apiKey)
        assertEquals("fish_voice_2", fishCfg.voiceId)
        assertEquals("s2.1-pro", fishCfg.model)
        assertEquals("https://custom.fish/v1/tts", fishCfg.baseUrl)
        assertEquals("ja", fishCfg.languageCode)

        // Updating Fish Audio must not mutate ElevenLabs
        TtsConfigStoreLogic.setField(TtsProviderId.FISH_AUDIO, TtsFieldKind.LANGUAGE, "ko", storage, fakeEncrypt)
        assertEquals("en", TtsConfigStoreLogic.getField(TtsProviderId.ELEVENLABS, TtsFieldKind.LANGUAGE, storage, fakeDecrypt))
        assertEquals("ko", TtsConfigStoreLogic.getField(TtsProviderId.FISH_AUDIO, TtsFieldKind.LANGUAGE, storage, fakeDecrypt))
    }

    @Test
    fun legacyElevenLabsAndFishAudioKeysMigrateOnReadAndCleanOnClear() {
        val storage = InMemoryTtsPrefsStorage(
            mapOf(
                "enc_elevenlabs_api_key" to "enc:legacy_el_key",
                "cfg_elevenlabs_voice_id" to "legacy_el_voice",
                "cfg_elevenlabs_model" to "eleven_flash_v2_5",
                "cfg_elevenlabs_base_url" to "https://api.elevenlabs.io/v1",
                "enc_fish_audio" to "enc:legacy_fish_key",
                "cfg_tts_voice_id" to "legacy_fish_voice",
                "cfg_tts_model" to "s2.1-pro-free",
                "cfg_tts_base_url" to "https://api.fish.audio/v1/tts"
            )
        )

        val elCfg = TtsConfigStoreLogic.getProviderConfig(TtsProviderId.ELEVENLABS, storage, fakeDecrypt)
        assertEquals("legacy_el_key", elCfg.apiKey)
        assertEquals("legacy_el_voice", elCfg.voiceId)
        assertEquals(TtsLanguagePreset.INDONESIAN, elCfg.languageCode)

        val fishCfg = TtsConfigStoreLogic.getProviderConfig(TtsProviderId.FISH_AUDIO, storage, fakeDecrypt)
        assertEquals("legacy_fish_key", fishCfg.apiKey)
        assertEquals("legacy_fish_voice", fishCfg.voiceId)
        assertEquals(TtsLanguagePreset.JAPANESE, fishCfg.languageCode)

        TtsConfigStoreLogic.setField(TtsProviderId.FISH_AUDIO, TtsFieldKind.API_KEY, "", storage, fakeEncrypt)
        assertNull(storage.getString("enc_fish_audio"))
        assertNull(storage.getString("enc_tts_api_key"))
        assertEquals("", TtsConfigStoreLogic.getField(TtsProviderId.FISH_AUDIO, TtsFieldKind.API_KEY, storage, fakeDecrypt))
    }

    @Test
    fun defaultsAndMaskedDisplayBehaveProperlyWhenFieldsBlank() {
        val storage = InMemoryTtsPrefsStorage()
        assertEquals(TtsLanguagePreset.INDONESIAN, TtsConfigStoreLogic.getField(TtsProviderId.ELEVENLABS, TtsFieldKind.LANGUAGE, storage, fakeDecrypt))
        assertEquals(TtsLanguagePreset.JAPANESE, TtsConfigStoreLogic.getField(TtsProviderId.FISH_AUDIO, TtsFieldKind.LANGUAGE, storage, fakeDecrypt))
        assertEquals("Belum diisi", TtsConfigStoreLogic.displayField(TtsProviderId.ELEVENLABS, TtsFieldKind.API_KEY, storage, fakeDecrypt))
        assertTrue(TtsConfigStoreLogic.displayField(TtsProviderId.ELEVENLABS, TtsFieldKind.MODEL, storage, fakeDecrypt).contains("eleven_flash_v2_5"))
        assertFalse(TtsConfigStoreLogic.snapshotFor(TtsProviderId.ELEVENLABS, storage, fakeDecrypt).isConfigured)
    }
}
