package com.ecosystemku.assistant.data.network

import okhttp3.OkHttpClient

sealed interface KronikMoodDetectResult {
    data class Success(val mood: String) : KronikMoodDetectResult
    data class Failure(val message: String) : KronikMoodDetectResult
}

class KronikMoodClient(
    private val httpClient: OkHttpClient
) {
    suspend fun detectMood(text: String): KronikMoodDetectResult {
        val clean = text.trim()
        if (clean.length < 10) {
            return KronikMoodDetectResult.Failure("Tulis dulu isi jurnalnya ya...")
        }

        val prompt =
            "Analisis teks jurnal berikut dan tentukan satu mood yang paling sesuai dari pilihan ini: " +
                "${VALID_MOODS.joinToString(", ")}. Balas hanya dengan satu kata dari pilihan tersebut " +
                "tanpa tanda baca atau penjelasan.\n\nTeks:\n${clean.take(900)}"

        val result = DirectLlmClient.complete(
            httpClient = httpClient,
            messages = listOf(ChatTurnDto("user", prompt)),
            temperature = 0.1,
            maxTokens = 40
        )

        return result.fold(
            onSuccess = { raw -> parseMoodResponse(raw) },
            onFailure = { err -> KronikMoodDetectResult.Failure(mapFailureMessage(err)) }
        )
    }

    companion object {
        private val VALID_MOODS = listOf(
            "Fokus",
            "Lelah",
            "Terinspirasi",
            "Berat",
            "Stabil",
            "Semangat",
            "Kabur"
        )

        internal fun mapFailureMessage(err: Throwable): String =
            when (err.message) {
                "quota" -> "Kuota AI habis, coba beberapa saat lagi."
                else -> err.message ?: "Gagal terhubung ke AI. Coba lagi."
            }

        internal fun parseMoodResponse(raw: String): KronikMoodDetectResult {
            val cleaned = DirectLlmClient.unwrapThinkAndCodeFence(raw)
                .trim()
                .trim { !it.isLetterOrDigit() }
            val lower = cleaned.lowercase()
            val found = VALID_MOODS.firstOrNull { lower == it.lowercase() }
                ?: VALID_MOODS.firstOrNull { lower.contains(it.lowercase()) }
            return if (found != null) {
                KronikMoodDetectResult.Success(found)
            } else {
                KronikMoodDetectResult.Failure("Mood tidak terdeteksi, pilih manual ya")
            }
        }
    }
}
