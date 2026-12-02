package com.ecosystemku.assistant.domain.asisten

import com.ecosystemku.assistant.data.network.SseTagParser

/**
 * Akumulator streaming teks jawaban Rem di Mode Telepon untuk memecah
 * kalimat utuh secara bertahap agar TTS mulai berbicara lebih cepat
 * tanpa memotong terlalu kecil di setiap tanda titik.
 */
class CallSentenceSplitter(
    private val minFirstChunkChars: Int = 110,
    private val minFollowupChunkChars: Int = 220
) {
    private val buffer = StringBuilder()
    private var processedVisibleLen = 0
    private var hasEmittedFirst = false

    fun appendVisible(visibleText: String): List<String> {
        if (visibleText.length <= processedVisibleLen) return emptyList()
        val delta = visibleText.substring(processedVisibleLen)
        processedVisibleLen = visibleText.length
        buffer.append(delta)
        return drainCompleteSentences()
    }

    fun flushTail(): String? {
        val cleaned = SseTagParser.stripAllTags(buffer.toString()).trim()
        buffer.clear()
        return cleaned.takeIf { it.isNotBlank() }
    }

    fun reset() {
        buffer.clear()
        processedVisibleLen = 0
        hasEmittedFirst = false
    }

    private fun drainCompleteSentences(): List<String> {
        val out = mutableListOf<String>()
        while (true) {
            val text = buffer.toString()
            val minTarget = if (hasEmittedFirst) minFollowupChunkChars else minFirstChunkChars
            val cutIdx = findSentenceBoundary(text, minTarget)
            if (cutIdx <= 0) break
            val rawChunk = text.substring(0, cutIdx)
            buffer.delete(0, cutIdx)
            val cleaned = SseTagParser.stripAllTags(rawChunk).trim()
            if (cleaned.isNotBlank()) {
                out.add(cleaned)
                hasEmittedFirst = true
            }
        }
        return out
    }

    private fun findSentenceBoundary(text: String, minChars: Int): Int {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val isTerminator = c == '.' || c == '!' || c == '?' || c == '\n'
            if (isTerminator) {
                val next = text.getOrNull(i + 1)
                val endOfWord = next == null || next.isWhitespace()
                val prev = text.getOrNull(i - 1)
                val looksLikeDecimalOrNumberList =
                    c == '.' && prev != null && prev.isDigit() && next != null && next.isDigit()
                if (endOfWord && !looksLikeDecimalOrNumberList && (i + 1) >= minChars) {
                    return if (next != null && next.isWhitespace()) i + 2 else i + 1
                }
            }
            i++
        }
        return -1
    }
}
