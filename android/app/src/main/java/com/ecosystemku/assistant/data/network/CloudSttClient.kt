package com.ecosystemku.assistant.data.network

import com.ecosystemku.assistant.data.local.AiConfigField
import com.ecosystemku.assistant.data.local.ApiKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream

data class SttConfig(
    val url: String,
    val model: String,
    val key: String
)

/**
 * Klien STT OpenAI-compatible (`/audio/transcriptions`) untuk Mode Telepon layar-mati.
 * Jika field STT khusus dikosongkan di Setelan, otomatis memakai Base URL & API Key LLM utama.
 */
object CloudSttClient {
    const val DEFAULT_STT_MODEL = "whisper-1"
    const val STT_MISSING_MESSAGE =
        "Cloud STT belum terkonfigurasi. Isi Base URL & API Key LLM atau kolom STT di Setelan."

    private val json = Json { ignoreUnknownKeys = true }
    private val wavMediaType = "audio/wav".toMediaType()

    fun resolveConfig(): SttConfig? {
        val base = ApiKeyStore.getValue(AiConfigField.STT_BASE_URL).trim()
            .ifEmpty { ApiKeyStore.getValue(AiConfigField.LLM_BASE_URL).trim() }
        val model = ApiKeyStore.getValue(AiConfigField.STT_MODEL).trim()
            .ifEmpty { DEFAULT_STT_MODEL }
        val key = ApiKeyStore.getValue(AiConfigField.STT_API_KEY).trim()
            .ifEmpty { ApiKeyStore.getValue(AiConfigField.LLM_API_KEY).trim() }
        return buildConfig(base = base, model = model, key = key)
    }

    fun buildConfig(base: String, model: String, key: String): SttConfig? {
        val cleanBase = base.trim()
        val cleanKey = key.trim()
        if (cleanBase.isEmpty() || cleanKey.isEmpty()) return null
        if (!cleanBase.startsWith("http://", ignoreCase = true) &&
            !cleanBase.startsWith("https://", ignoreCase = true)
        ) {
            return null
        }
        val cleanModel = model.trim().ifEmpty { DEFAULT_STT_MODEL }
        val trimmed = cleanBase.trimEnd('/')
        val url = when {
            trimmed.endsWith("/audio/transcriptions", ignoreCase = true) -> trimmed
            trimmed.endsWith("/chat/completions", ignoreCase = true) ->
                trimmed.removeSuffix("/chat/completions") + "/audio/transcriptions"
            else -> "$trimmed/audio/transcriptions"
        }
        return SttConfig(url = url, model = cleanModel, key = cleanKey)
    }

    fun encodePcm16ToWav(samples: ShortArray, sampleRate: Int = 16_000): ByteArray {
        val dataSize = samples.size * 2
        val byteRate = sampleRate * 2 // 16-bit mono = 2 bytes per sample
        val out = ByteArrayOutputStream(44 + dataSize)

        fun writeAscii(str: String) {
            for (ch in str) out.write(ch.code)
        }

        fun writeIntLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
            out.write((v ushr 16) and 0xFF)
            out.write((v ushr 24) and 0xFF)
        }

        fun writeShortLE(v: Int) {
            out.write(v and 0xFF)
            out.write((v ushr 8) and 0xFF)
        }

        writeAscii("RIFF")
        writeIntLE(36 + dataSize)
        writeAscii("WAVE")
        writeAscii("fmt ")
        writeIntLE(16) // PCM subchunk size
        writeShortLE(1) // PCM format
        writeShortLE(1) // Mono
        writeIntLE(sampleRate)
        writeIntLE(byteRate)
        writeShortLE(2) // Block align
        writeShortLE(16) // Bits per sample
        writeAscii("data")
        writeIntLE(dataSize)

        for (sample in samples) {
            val s = sample.toInt()
            out.write(s and 0xFF)
            out.write((s ushr 8) and 0xFF)
        }
        return out.toByteArray()
    }

    suspend fun transcribeWav(
        httpClient: OkHttpClient,
        wavBytes: ByteArray,
        language: String = "id"
    ): Result<String> = withContext(Dispatchers.IO) {
        val cfg = resolveConfig() ?: return@withContext Result.failure(
            IllegalStateException(STT_MISSING_MESSAGE)
        )
        if (wavBytes.size <= 44) {
            return@withContext Result.success("")
        }
        runCatching {
            val body = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart(
                    "file",
                    "speech.wav",
                    wavBytes.toRequestBody(wavMediaType)
                )
                .addFormDataPart("model", cfg.model)
                .apply {
                    val cleanLang = language.trim()
                    if (cleanLang.isNotEmpty() && !cleanLang.equals("auto", ignoreCase = true)) {
                        addFormDataPart("language", cleanLang)
                    }
                }
                .build()

            val request = Request.Builder()
                .url(cfg.url)
                .header("Authorization", "Bearer ${cfg.key}")
                .post(body)
                .build()

            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errSummary = runCatching {
                        json.parseToJsonElement(rawBody).jsonObject["error"]
                            ?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    val msg = errSummary?.takeIf { it.isNotBlank() }
                        ?: "HTTP ${response.code} saat memanggil STT"
                    throw IllegalStateException(msg)
                }
                val parsedText = runCatching {
                    json.parseToJsonElement(rawBody).jsonObject["text"]?.jsonPrimitive?.contentOrNull
                }.getOrNull()
                (parsedText ?: rawBody).trim()
            }
        }
    }
}
