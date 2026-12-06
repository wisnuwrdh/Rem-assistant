package com.ecosystemku.assistant.domain.asisten

/**
 * Memecah teks respons streaming SSE menjadi potongan kalimat lengkap secara inkremental
 * dengan ambang karakter bertingkat (`minFirstChunkChars` / `minFollowupChunkChars`)
 * agar TTS Mode Telepon & Chat Rem tidak memotong di setiap tanda titik yang membuat jeda lama,
 * serta menjaga tag `[TTS_SEG:...]` tetap utuh hingga tag penutup `[/TTS_SEG]` diterima.
 */
class CallSentenceSplitter(
    private val minFirstChunkChars: Int = 45,
    private val minFollowupChunkChars: Int = 140
) {
    private var consumedLength: Int = 0
    private var consumedPrefix: String = ""
    private var hasEmittedFirst: Boolean = false

    fun reset() {
        consumedLength = 0
        consumedPrefix = ""
        hasEmittedFirst = false
    }

    fun appendVisible(visibleText: String): List<String> {
        if (visibleText.isEmpty()) return emptyList()
        if (visibleText.length < consumedLength || !visibleText.startsWith(consumedPrefix)) {
            reset()
        }

        val emitted = mutableListOf<String>()
        var cursor = consumedLength
        var idx = cursor
        var inSegTag = false
        while (idx < visibleText.length) {
            if (visibleText.startsWith("[TTS_SEG:", idx, ignoreCase = true)) {
                val closeHeader = visibleText.indexOf(']', idx)
                if (closeHeader == -1) {
                    // Tag pembuka belum selesai diterima; tahan pemotongan di sini.
                    break
                }
                inSegTag = true
                idx = closeHeader + 1
                continue
            }
            if (inSegTag && visibleText.startsWith("[/TTS_SEG]", idx, ignoreCase = true)) {
                inSegTag = false
                idx += "[/TTS_SEG]".length
                continue
            }

            if (inSegTag) {
                idx++
                continue
            }

            val ch = visibleText[idx]
            val minTarget = if (hasEmittedFirst) minFollowupChunkChars else minFirstChunkChars
            val isNewline = ch == '\n'
            val isSentencePunct = ch == '.' || ch == '!' || ch == '?' ||
                ch == '。' || ch == '！' || ch == '？'

            if (isNewline) {
                val candidate = visibleText.substring(cursor, idx).trim()
                if (candidate.length >= minTarget) {
                    emitted.add(candidate)
                    hasEmittedFirst = true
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
                if (!endsWithAbbrev && candidate.length >= minTarget) {
                    emitted.add(candidate)
                    hasEmittedFirst = true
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
