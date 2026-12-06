package com.ecosystemku.assistant.data.audio

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient

data class TtsProviderConfig(
    val apiKey: String = "",
    val voiceId: String = "",
    val model: String = "",
    val baseUrl: String = "",
    val languageCode: String = ""
)

data class TtsSynthesisRequest(
    val text: String,
    val languageCode: String,
    val config: TtsProviderConfig
)

data class TtsAudioPayload(
    val bytes: ByteArray,
    val extension: String = "mp3"
)

data class TtsProviderSpec(
    val id: TtsProviderId,
    val displayName: String,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val defaultVoiceId: String,
    val defaultLanguageCode: String,
    val requiresVoiceId: Boolean,
    val apiKeyPlaceholder: String,
    val apiKeyHelper: String,
    val voiceIdPlaceholder: String,
    val voiceIdHelper: String,
    val modelPlaceholder: String,
    val modelHelper: String,
    val baseUrlPlaceholder: String,
    val baseUrlHelper: String
)

interface TtsProvider {
    val id: TtsProviderId
    val spec: TtsProviderSpec

    fun isConfigured(config: TtsProviderConfig): Boolean

    fun supportsLanguageCode(model: String): Boolean

    suspend fun synthesize(
        httpClient: OkHttpClient,
        request: TtsSynthesisRequest
    ): Result<TtsAudioPayload>

    fun buildTestSampleText(languageCode: String, profileName: String): String {
        val norm = TtsLanguagePreset.normalizeCode(languageCode, spec.defaultLanguageCode)
        val cleanName = profileName.trim()
        return when (norm) {
            TtsLanguagePreset.JAPANESE ->
                "こんにちは、ご主人様。${spec.displayName}の音声テストです。今日も頑張りましょう。"
            TtsLanguagePreset.ENGLISH ->
                if (cleanName.isNotBlank()) {
                    "Hello $cleanName, ${spec.displayName} voice is active and ready to assist you."
                } else {
                    "Hello Master, ${spec.displayName} voice is active and ready to assist you."
                }
            TtsLanguagePreset.AUTO ->
                if (cleanName.isNotBlank()) {
                    "Halo Tuan $cleanName, mode campuran ${spec.displayName} aktif. Nice to meet you!"
                } else {
                    "Halo Tuan, mode campuran ${spec.displayName} aktif. Nice to meet you!"
                }
            else ->
                if (cleanName.isNotBlank()) {
                    "Halo Tuan $cleanName, suara ${spec.displayName} Rem aktif dan siap menemani."
                } else {
                    "Halo Tuan, suara ${spec.displayName} Rem aktif dan siap menemani."
                }
        }
    }
}

internal object TtsHttpHelpers {
    private val whitespaceRegex = Regex("""\s+""")

    fun isHttpUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.startsWith("http://", ignoreCase = true) ||
            clean.startsWith("https://", ignoreCase = true)
    }

    fun isCloudTtsErrorBanner(message: String): Boolean {
        val m = message.trim()
        if (m.isEmpty()) return false
        return m.contains("Gagal", ignoreCase = true) ||
            m.contains("belum", ignoreCase = true) ||
            m.contains("ditolak", ignoreCase = true) ||
            m.contains("salah", ignoreCase = true) ||
            m.contains("diperlukan", ignoreCase = true) ||
            m.contains("berakhir", ignoreCase = true) ||
            m.contains("HTTP ", ignoreCase = false) ||
            m.contains("audio kosong", ignoreCase = true) ||
            m.contains("dibatalkan", ignoreCase = true) ||
            m.contains("timeout", ignoreCase = true)
    }

    fun formatHttpError(providerName: String, statusCode: Int, rawBody: String): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return "$providerName HTTP $statusCode"
        val parsed = extractJsonErrorReason(trimmed)
        val reason = (parsed ?: trimmed).replace(whitespaceRegex, " ").take(160)
        return "$providerName HTTP $statusCode: $reason"
    }

    private fun extractJsonErrorReason(rawJson: String): String? = runCatching {
        val root = Json.parseToJsonElement(rawJson) as? JsonObject ?: return@runCatching null
        val detail = root["detail"]
        when (detail) {
            is JsonObject -> {
                val msg = (detail["message"] as? JsonPrimitive)?.content?.trim()
                val st = (detail["status"] as? JsonPrimitive)?.content?.trim()
                msg?.takeIf { it.isNotEmpty() } ?: st?.takeIf { it.isNotEmpty() }
            }
            is JsonPrimitive -> detail.content.trim().takeIf { it.isNotEmpty() }
            else -> {
                val msg = (root["message"] as? JsonPrimitive)?.content?.trim()
                val err = when (val e = root["error"]) {
                    is JsonObject -> (e["message"] as? JsonPrimitive)?.content?.trim()
                    is JsonPrimitive -> e.content.trim()
                    else -> null
                }
                msg?.takeIf { it.isNotEmpty() } ?: err?.takeIf { it.isNotEmpty() }
            }
        }
    }.getOrNull()

    fun truncateText(text: String, max: Int): String {
        if (text.length <= max) return text
        val cut = text.take(max)
        val lastPunct = maxOf(
            cut.lastIndexOf('.'),
            cut.lastIndexOf('?'),
            cut.lastIndexOf('!'),
            cut.lastIndexOf(','),
            cut.lastIndexOf('。'),
            cut.lastIndexOf('？'),
            cut.lastIndexOf('！'),
            cut.lastIndexOf('、')
        )
        return if (lastPunct > max * 0.5) cut.substring(0, lastPunct + 1) else "$cut…"
    }
}
