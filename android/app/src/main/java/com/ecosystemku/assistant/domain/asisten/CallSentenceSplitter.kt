package com.ecosystemku.assistant.domain.asisten

/**
 * Memecah teks respons streaming SSE menjadi potongan kalimat lengkap secara inkremental
 * agar Mode Telepon Rem bisa langsung mensintesis & memutar kalimat pertama sebelum
 * seluruh respons LLM selesai di-stream.
 */
class CallSentenceSplitter(
    private val minChunkChars: Int = 14
) {
    private var consumedLength: Int = 0
    private var consumedPrefix: String = ""

    fun reset() {
        consumedLength = 0
        consumedPrefix = ""
    }

    fun appendVisible(visibleText: String): List<String> {
        if (visibleText.isEmpty()) return emptyList()
        if (visibleText.length < consumedLength || !visibleText.startsWith(consumedPrefix)) {
            reset()
        }

        val emitted = mutableListOf<String>()
        var cursor = consumedLength
        var idx = cursor
        while (idx < visibleText.length) {
            val ch = visibleText[idx]
            val isNewline = ch == '\n'
            val isSentencePunct = ch == '.' || ch == '!' || ch == '?' ||
                ch == '。' || ch == '！' || ch == '？'

            if (isNewline) {
                val candidate = visibleText.substring(cursor, idx).trim()
                if (candidate.length >= minChunkChars) {
                    emitted.add(candidate)
                    cursor = idx + 1
                    while (cursor < visibleText.length && visibleText[cursor].isWhitespace()) {
                        cursor++
                    }
                    idx = cursor
                    continue
                }
            } else if (isSentencePunct && idx + 1 < visibleText.length && visibleText[idx + 1].isWhitespace()) {
                val candidate = visibleText.substring(cursor, idx + 1).trim()
                val endsWithAbbrev = ch == '.' && isCommonAbbreviation(candidate)
                if (!endsWithAbbrev && candidate.length >= minChunkChars) {
                    emitted.add(candidate)
                    cursor = idx + 1
                    while (cursor < visibleText.length && visibleText[cursor].isWhitespace()) {
                        cursor++
                    }
                    idx = cursor
                    continue
                }
            }
            idx++
        }

        if (cursor > consumedLength) {
            consumedLength = cursor
            consumedPrefix = visibleText.substring(0, cursor)
        }
        return emitted
    }

    fun flushTail(finalCleanText: String): String? {
        val tail = when {
            consumedLength == 0 -> finalCleanText
            finalCleanText.startsWith(consumedPrefix) -> finalCleanText.substring(consumedLength)
            finalCleanText.length > consumedLength -> finalCleanText.substring(consumedLength)
            else -> ""
        }.trim()

        consumedLength = finalCleanText.length
        consumedPrefix = finalCleanText
        return tail.takeIf { it.isNotEmpty() }
    }

    private fun isCommonAbbreviation(segment: String): Boolean {
        val lastToken = segment.trimEnd('.').substringAfterLast(' ').lowercase()
        return lastToken in ABBREVIATIONS
    }

    private companion object {
        val ABBREVIATIONS = setOf(
            "rp", "no", "dr", "jl", "mr", "mrs", "ms", "prof", "dll", "dsb", "dst", "hal", "tgl"
        )
    }
}
