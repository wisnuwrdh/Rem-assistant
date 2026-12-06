package com.ecosystemku.assistant.data.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.util.Locale

object ElevenLabsTtsProvider : TtsProvider {
    private const val DEFAULT_BASE = "https://api.elevenlabs.io/v1"
    private const val DEFAULT_MODEL = "eleven_flash_v2_5"
    private const val MAX_CHARS = 1200

    override val id: TtsProviderId = TtsProviderId.ELEVENLABS

    override val spec: TtsProviderSpec = TtsProviderSpec(
        id = TtsProviderId.ELEVENLABS,
        displayName = "ElevenLabs",
        defaultBaseUrl = DEFAULT_BASE,
        defaultModel = DEFAULT_MODEL,
        defaultVoiceId = "",
        defaultLanguageCode = TtsLanguagePreset.INDONESIAN,
        requiresVoiceId = true,
        apiKeyPlaceholder = "sk_...",
        apiKeyHelper = "Disimpan terenkripsi AES-256-GCM di Android Keystore perangkat ini.",
        voiceIdPlaceholder = "21m00Tcm4TlvDq8ikWAM",
        voiceIdHelper = "Masukkan Voice ID dari ElevenLabs Voice Library atau suara kustom Anda.",
        modelPlaceholder = DEFAULT_MODEL,
        modelHelper = "Kosongkan untuk memakai $DEFAULT_MODEL (cepat & mendukung parameter bahasa).",
        baseUrlPlaceholder = DEFAULT_BASE,
        baseUrlHelper = "Kosongkan untuk memakai endpoint bawaan ElevenLabs."
    )

    override fun isConfigured(config: TtsProviderConfig): Boolean {
        val base = config.baseUrl.trim().ifBlank { DEFAULT_BASE }
        return config.apiKey.isNotBlank() &&
            config.voiceId.isNotBlank() &&
            TtsHttpHelpers.isHttpUrl(base)
    }

    override fun supportsLanguageCode(model: String): Boolean {
        val normalized = model.trim().ifBlank { DEFAULT_MODEL }.lowercase(Locale.ROOT)
        return normalized.startsWith("eleven_flash") ||
            normalized.startsWith("eleven_turbo_v2_5")
    }

    override suspend fun synthesize(
        httpClient: OkHttpClient,
        request: TtsSynthesisRequest
    ): Result<TtsAudioPayload> {
        val apiKey = request.config.apiKey.trim()
        val voiceId = request.config.voiceId.trim()
        if (apiKey.isBlank() || voiceId.isBlank()) {
            return Result.failure(IllegalStateException("API Key atau Voice ID ElevenLabs belum lengkap."))
        }

        val rawBase = request.config.baseUrl.trim().ifBlank { DEFAULT_BASE }
        if (!TtsHttpHelpers.isHttpUrl(rawBase)) {
            return Result.failure(IllegalStateException("Base URL ElevenLabs harus diawali http:// atau https://"))
        }

        val modelId = request.config.model.trim().ifBlank { DEFAULT_MODEL }
        val finalText = TtsHttpHelpers.truncateText(request.text.trim(), MAX_CHARS)
        if (finalText.isEmpty()) {
            return Result.failure(IllegalStateException("Teks sintesis ElevenLabs kosong."))
        }

        val url = buildStreamUrl(rawBase, voiceId)
        val bodyJson = buildRequestJson(
            text = finalText,
            modelId = modelId,
            languageCode = request.languageCode.ifBlank { request.config.languageCode }
        )

        return withContext(Dispatchers.IO) {
            runCatching {
                val httpReq = Request.Builder()
                    .url(url)
                    .header("xi-api-key", apiKey)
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
                        throw IllegalStateException("ElevenLabs mengembalikan audio kosong.")
                    }
                    TtsAudioPayload(bytes = bytes, extension = "mp3")
                }
            }
        }
    }

    internal fun buildStreamUrl(rawBase: String, voiceId: String): String {
        var base = rawBase.trim().ifBlank { DEFAULT_BASE }.trimEnd('/')
        val ttsIdx = base.indexOf("/text-to-speech", ignoreCase = true)
        if (ttsIdx > 0) {
            base = base.substring(0, ttsIdx).trimEnd('/')
        }
        val apiBase = if (base.endsWith("/v1")) base else "$base/v1"
        val encodedVoice = URLEncoder.encode(voiceId.trim(), "UTF-8").replace("+", "%20")
        return "$apiBase/text-to-speech/$encodedVoice/stream?output_format=mp3_44100_128"
    }

    internal fun buildRequestJson(text: String, modelId: String, languageCode: String): String {
        val resolvedModel = modelId.trim().ifBlank { DEFAULT_MODEL }
        val lang = TtsLanguagePreset.normalizeCode(languageCode, "")
        val includeLanguage = supportsLanguageCode(resolvedModel) &&
            lang.isNotEmpty() &&
            lang != TtsLanguagePreset.AUTO
        return buildJsonObject {
            put("text", text)
            put("model_id", resolvedModel)
            if (includeLanguage) {
                put("language_code", lang)
            }
        }.toString()
    }

    internal fun parseErrorMessage(statusCode: Int, rawBody: String): String =
        TtsHttpHelpers.formatHttpError("ElevenLabs", statusCode, rawBody)
}
