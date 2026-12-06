package com.ecosystemku.assistant.data.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
private data class FishAudioTtsRequestDto(
    val text: String,
    val reference_id: String,
    val format: String = "mp3"
)

object FishAudioTtsProvider : TtsProvider {
    private const val DEFAULT_BASE = "https://api.fish.audio/v1/tts"
    private const val DEFAULT_MODEL = "s2.1-pro-free"
    internal const val DEFAULT_VOICE_ID = "eb79df9571014449b42bcd869f86fe0a"
    private const val MAX_CHARS = 500
    private val json = Json { ignoreUnknownKeys = true }

    override val id: TtsProviderId = TtsProviderId.FISH_AUDIO

    override val spec: TtsProviderSpec = TtsProviderSpec(
        id = TtsProviderId.FISH_AUDIO,
        displayName = "Fish Audio",
        defaultBaseUrl = DEFAULT_BASE,
        defaultModel = DEFAULT_MODEL,
        defaultVoiceId = DEFAULT_VOICE_ID,
        defaultLanguageCode = TtsLanguagePreset.JAPANESE,
        requiresVoiceId = false,
        apiKeyPlaceholder = "Masukkan API Key Fish Audio...",
        apiKeyHelper = "Disimpan terenkripsi AES-256-GCM di Android Keystore perangkat ini.",
        voiceIdPlaceholder = DEFAULT_VOICE_ID,
        voiceIdHelper = "Kosongkan untuk memakai Voice ID bawaan Fish Audio.",
        modelPlaceholder = DEFAULT_MODEL,
        modelHelper = "Kosongkan untuk memakai model bawaan Fish Audio ($DEFAULT_MODEL).",
        baseUrlPlaceholder = DEFAULT_BASE,
        baseUrlHelper = "Kosongkan untuk memakai endpoint bawaan Fish Audio."
    )

    override fun isConfigured(config: TtsProviderConfig): Boolean {
        val base = config.baseUrl.trim().ifBlank { DEFAULT_BASE }
        return config.apiKey.isNotBlank() && TtsHttpHelpers.isHttpUrl(base)
    }

    override fun supportsLanguageCode(model: String): Boolean = false

    override suspend fun synthesize(
        httpClient: OkHttpClient,
        request: TtsSynthesisRequest
    ): Result<TtsAudioPayload> {
        val apiKey = request.config.apiKey.trim()
        if (apiKey.isBlank()) {
            return Result.failure(IllegalStateException("API Key Fish Audio belum diisi."))
        }
        val baseUrl = request.config.baseUrl.trim().ifBlank { DEFAULT_BASE }
        if (!TtsHttpHelpers.isHttpUrl(baseUrl)) {
            return Result.failure(IllegalStateException("Base URL Fish Audio harus diawali http:// atau https://"))
        }
        val model = request.config.model.trim().ifBlank { DEFAULT_MODEL }
        val voiceId = request.config.voiceId.trim().ifBlank { DEFAULT_VOICE_ID }
        val finalText = TtsHttpHelpers.truncateText(request.text.trim(), MAX_CHARS)
        if (finalText.isEmpty()) {
            return Result.failure(IllegalStateException("Teks sintesis Fish Audio kosong."))
        }

        val bodyJson = buildRequestJson(finalText, voiceId)

        return withContext(Dispatchers.IO) {
            runCatching {
                val httpReq = Request.Builder()
                    .url(baseUrl)
                    .header("Authorization", "Bearer $apiKey")
                    .header("model", model)
                    .header("Accept", "audio/mpeg")
                    .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()

                httpClient.newCall(httpReq).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val errBody = runCatching { resp.body?.string().orEmpty() }.getOrDefault("")
                        throw IllegalStateException(parseErrorMessage(resp.code, errBody))
                    }
                    val bytes = resp.body?.bytes()
                    if (bytes == null || bytes.isEmpty()) {
                        throw IllegalStateException("Fish Audio mengembalikan audio kosong.")
                    }
                    TtsAudioPayload(bytes = bytes, extension = "mp3")
                }
            }
        }
    }

    internal fun buildRequestJson(text: String, voiceId: String): String {
        val resolvedVoice = voiceId.trim().ifBlank { DEFAULT_VOICE_ID }
        return json.encodeToString(
            FishAudioTtsRequestDto(
                text = text,
                reference_id = resolvedVoice,
                format = "mp3"
            )
        )
    }

    internal fun parseErrorMessage(statusCode: Int, rawBody: String): String =
        TtsHttpHelpers.formatHttpError("Fish Audio", statusCode, rawBody)
}
