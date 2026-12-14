package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CloudSttClientTest {

    @Test
    fun buildConfigResolvesTranscriptionEndpointFromOpenAiBaseUrl() {
        val cfg = CloudSttClient.buildConfig(
            base = "https://api.openai.com/v1/",
            model = "",
            key = "sk-test"
        )
        assertNotNull(cfg)
        assertEquals("https://api.openai.com/v1/audio/transcriptions", cfg!!.url)
        assertEquals(CloudSttClient.DEFAULT_STT_MODEL, cfg.model)

        val fromChatUrl = CloudSttClient.buildConfig(
            base = "https://api.groq.com/openai/v1/chat/completions",
            model = "whisper-large-v3-turbo",
            key = "gsk-test"
        )
        assertEquals("https://api.groq.com/openai/v1/audio/transcriptions", fromChatUrl!!.url)
        assertEquals("whisper-large-v3-turbo", fromChatUrl.model)

        assertNull(CloudSttClient.buildConfig(base = "", model = "whisper-1", key = "sk-test"))
        assertNull(CloudSttClient.buildConfig(base = "https://api.openai.com/v1", model = "whisper-1", key = ""))
    }

    @Test
    fun encodePcm16ToWavProducesValidRiffHeaderAndPayloadSize() {
        val samples = shortArrayOf(0, 1000, -1000, 32767)
        val wav = CloudSttClient.encodePcm16ToWav(samples, sampleRate = 16_000)
        assertEquals(44 + samples.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
        assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
        // Sample 1000 = 0x03E8 little-endian -> E8, 03
        assertEquals(0xE8.toByte(), wav[46])
        assertEquals(0x03.toByte(), wav[47])
    }
}
