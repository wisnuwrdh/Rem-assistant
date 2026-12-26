package com.ecosystemku.assistant.live2d

import com.ecosystemku.assistant.data.network.ChatTurnDto
import com.ecosystemku.assistant.data.network.DirectLlmClient
import okhttp3.OkHttpClient

/**
 * Menghasilkan deskripsi visual ringkas untuk satu kostum Live2D dari snapshot render model
 * menggunakan konfigurasi LLM Vision (fallback ke LLM utama bila khusus Vision belum diisi).
 */
object CostumeVisionDescriber {

    const val VISION_PROMPT =
        "Lihat gambar karakter ini. Deskripsikan HANYA pakaian/kostum, warna dominan, motif, " +
            "dan aksesori (seperti pita, topi, bunga, kalung, sepatu) yang benar-benar terlihat " +
            "dalam 1-2 kalimat singkat bahasa Indonesia (maksimal 220 karakter). " +
            "Jangan sebut nama karakter, pose, ekspresi wajah, atau latar belakang. " +
            "Jika ada bagian yang tidak terlihat, jangan ditebak."

    fun isValidSnapshotDataUrl(dataUrl: String?): Boolean {
        val trimmed = dataUrl?.trim().orEmpty()
        return trimmed.startsWith("data:image/", ignoreCase = true) &&
            trimmed.contains(";base64,", ignoreCase = true) &&
            trimmed.length > 100
    }

    fun cleanDescriptionOutput(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val withoutClosedThink = DirectLlmClient.unwrapThinkAndCodeFence(raw)
        val withoutOpenThink = withoutClosedThink
            .replace(UNCLOSED_THINK_REGEX, "")
            .trim()
        return CostumeStore.normalizeDescription(withoutOpenThink)
    }

    private val UNCLOSED_THINK_REGEX = Regex("""<think>[\s\S]*$""", RegexOption.IGNORE_CASE)

    suspend fun describe(
        httpClient: OkHttpClient,
        imageDataUrl: String
    ): Result<String> {
        if (!isValidSnapshotDataUrl(imageDataUrl)) {
            return Result.failure(IllegalArgumentException("Snapshot kostum tidak valid atau kosong."))
        }
        return DirectLlmClient.complete(
            httpClient = httpClient,
            messages = listOf(
                ChatTurnDto(
                    role = "user",
                    content = VISION_PROMPT,
                    imageDataUrls = listOf(imageDataUrl.trim())
                )
            ),
            temperature = 0.2,
            maxTokens = 2048,
            forVision = true,
            reasoningEffort = "low"
        ).mapCatching { raw ->
            val cleaned = cleanDescriptionOutput(raw)
            if (cleaned.isEmpty()) {
                error("Deskripsi kostum dari AI kosong.")
            }
            cleaned
        }
    }
}
