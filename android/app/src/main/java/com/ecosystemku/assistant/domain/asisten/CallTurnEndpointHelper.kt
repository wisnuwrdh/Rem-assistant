package com.ecosystemku.assistant.domain.asisten

import java.util.Locale

/**
 * Mengatur buffer jeda napas adaptif pada Mode Telepon agar pembicaraan tidak terpotong
 * saat pengguna mengambil napas atau menambahkan beberapa kata di akhir kalimat.
 */
object CallTurnEndpointHelper {
    const val DEFAULT_PAUSE_MS = 1500L
    const val EXTENDED_PAUSE_MS = 2050L
    const val SHORT_COMPLETE_PAUSE_MS = 900L

    private val CONTINUATION_TAIL_WORDS = setOf(
        "dan", "atau", "tapi", "tetapi", "melainkan", "soalnya", "karena", "sebab",
        "kalau", "jika", "bila", "terus", "lalu", "kemudian", "jadi", "nah",
        "eh", "ehm", "hmm", "anu", "yang", "untuk", "buat", "sama", "dengan",
        "di", "ke", "dari", "misalnya", "kayak", "kayaknya", "seperti", "maksudnya", "padahal",
        "meskipun", "walaupun", "supaya", "agar", "sambil", "serta", "atau"
    )

    fun computeTurnWaitMs(
        transcript: String,
        basePauseMs: Long = DEFAULT_PAUSE_MS
    ): Long {
        val trimmed = transcript.trim()
        if (trimmed.isEmpty()) return basePauseMs

        val lastChar = trimmed.last()
        if (lastChar == ',' || lastChar == '-' || lastChar == '–' || trimmed.endsWith("...")) {
            return maxOf(basePauseMs + 550L, EXTENDED_PAUSE_MS)
        }

        val cleanedTail = trimmed.trimEnd('.', '!', '?', '"', '\'', ')')
        val words = cleanedTail.split(Regex("""\s+""")).filter { it.isNotBlank() }
        val lastWord = words.lastOrNull()?.lowercase(Locale.ROOT).orEmpty()
        if (lastWord in CONTINUATION_TAIL_WORDS) {
            return maxOf(basePauseMs + 550L, EXTENDED_PAUSE_MS)
        }

        if (lastChar == '?' || lastChar == '!') {
            return SHORT_COMPLETE_PAUSE_MS
        }

        if (words.size <= 4) {
            return SHORT_COMPLETE_PAUSE_MS
        }

        return basePauseMs
    }

    fun appendSegment(existing: String, incoming: String): String {
        val left = existing.trim()
        val right = incoming.trim()
        if (left.isEmpty()) return right
        if (right.isEmpty()) return left
        if (left.equals(right, ignoreCase = true) || left.endsWith(right, ignoreCase = true)) {
            return left
        }
        return "$left $right"
    }
}
