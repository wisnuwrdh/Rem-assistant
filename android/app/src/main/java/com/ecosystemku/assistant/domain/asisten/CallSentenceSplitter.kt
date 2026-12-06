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
    private var emittedNormalizedText: String = ""
    private var hasEmittedFirst: Boolean = false
    private var flushed: Boolean = false

    fun reset() {
        consumedLength = 0
        consumedPrefix = ""
        emittedNormalizedText = ""
        hasEmittedFirst = false
        flushed = false
    }

    fun appendVisible(visibleText: String): List<String> {
        if (visibleText.isEmpty()) return emptyList()
        flushed = false
        var cursor = if (consumedLength == 0) {
            0
        } else if (visibleText.length >= consumedLength && visibleText.startsWith(consumedPrefix)) {
            consumedLength
        } else {
            val aligned = realignCursor(visibleText)
            consumedLength = aligned
            consumedPrefix = visibleText.substring(0, aligned)
            aligned
        }

        val emitted = mutableListOf<String>()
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
                    recordEmitted(candidate)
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
                    recordEmitted(candidate)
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
        if (flushed) return null
        val tail = when {
            consumedLength == 0 -> finalCleanText
            finalCleanText.startsWith(consumedPrefix) -> finalCleanText.substring(consumedLength)
            else -> finalCleanText.substring(realignCursor(finalCleanText))
        }.trim()

        consumedLength = finalCleanText.length
        consumedPrefix = finalCleanText
        flushed = true
        return tail.takeIf { it.isNotEmpty() }
    }

    private fun recordEmitted(chunk: String) {
        val norm = normalizeForAlignment(chunk)
        if (norm.isEmpty()) return
        emittedNormalizedText = if (emittedNormalizedText.isEmpty()) norm else "$emittedNormalizedText $norm"
    }

    private fun normalizeForAlignment(text: String): String {
        return text
            .replace("*", "")
            .replace("`", "")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun realignCursor(visibleText: String): Int {
        if (emittedNormalizedText.isEmpty()) return 0
        var p = 0
        var v = 0
        while (v < visibleText.length && (visibleText[v].isWhitespace() || visibleText[v] == '*' || visibleText[v] == '`')) {
            v++
        }
        while (p < emittedNormalizedText.length && v < visibleText.length) {
            val vc = visibleText[v]
            if (vc == '*' || vc == '`') {
                v++
                continue
            }
            val pc = emittedNormalizedText[p]
            if (pc == ' ') {
                if (vc.isWhitespace()) {
                    while (v < visibleText.length && visibleText[v].isWhitespace()) {
                        v++
                    }
                    p++
                } else {
                    // Tolerate missing space around punctuation/formatting edits
                    p++
                }
                continue
            }
            if (vc == pc) {
                v++
                p++
            } else {
                // Alignment diverged; keep monotonic progress to avoid re-speaking earlier sentences
                return consumedLength.coerceAtMost(visibleText.length)
            }
        }
        if (p == emittedNormalizedText.length) {
            while (v < visibleText.length && (visibleText[v].isWhitespace() || visibleText[v] == '*' || visibleText[v] == '`')) {
                v++
            }
            return v.coerceIn(0, visibleText.length)
        }
        return consumedLength.coerceAtMost(visibleText.length)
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
