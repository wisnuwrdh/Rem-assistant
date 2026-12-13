package com.ecosystemku.assistant.data.audio

import com.ecosystemku.assistant.data.local.DocumentChunk
import kotlin.math.roundToLong

data class PlannedSection(
    val chunkIndex: Int,
    val title: String,
    val sentences: List<String>,
    val totalChars: Int
)

object DocumentSpeechPlanner {
    const val MAX_SENTENCE_CHARS = 240
    private const val CHARS_PER_SECOND_AT_1X = 14.0f
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)]\((https?://[^)]+)\)""", RegexOption.IGNORE_CASE)
    private val DECORATIVE_LINE_REGEX = Regex("""^[\s\-_=*~`#|.:]+$""")
    private val SENTENCE_SPLIT_REGEX = Regex("""(?<=[.!?])\s+""")

    fun plan(chunks: List<DocumentChunk>): List<PlannedSection> {
        return chunks.mapIndexedNotNull { idx, chunk ->
            val sentences = splitChunkToSentences(chunk.content)
            if (sentences.isEmpty()) {
                null
            } else {
                PlannedSection(
                    chunkIndex = idx,
                    title = chunk.title.ifBlank { "Bagian ${idx + 1}" },
                    sentences = sentences,
                    totalChars = sentences.sumOf { it.length }
                )
            }
        }
    }

    fun splitChunkToSentences(rawContent: String, maxChars: Int = MAX_SENTENCE_CHARS): List<String> {
        if (rawContent.isBlank()) return emptyList()
        val safeMax = maxChars.coerceAtLeast(60)
        val result = mutableListOf<String>()

        val lines = rawContent.replace("\r\n", "\n").replace('\r', '\n').lines()
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty() || DECORATIVE_LINE_REGEX.matches(trimmed)) continue

            val withoutLinks = MARKDOWN_LINK_REGEX.replace(trimmed, "$1")
            val withoutPipes = withoutLinks.replace('|', ' ')
            val cleaned = IndonesianTtsNormalizer.stripMarkdown(withoutPipes)
            if (cleaned.isBlank() || !cleaned.any { it.isLetterOrDigit() }) continue

            val sentenceParts = SENTENCE_SPLIT_REGEX.split(cleaned)
                .map { it.trim() }
                .filter { it.isNotBlank() && it.any { ch -> ch.isLetterOrDigit() } }

            for (part in sentenceParts) {
                if (part.length <= safeMax) {
                    result.add(part)
                } else {
                    splitLongSentence(part, safeMax, result)
                }
            }
        }
        return result
    }

    fun estimateDurationMs(charCount: Int, speed: Float = 1.0f): Long {
        if (charCount <= 0) return 0L
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        val seconds = charCount.toFloat() / (CHARS_PER_SECOND_AT_1X * safeSpeed)
        return (seconds * 1000f).roundToLong().coerceAtLeast(0L)
    }

    fun estimateRemainingMs(
        sections: List<PlannedSection>,
        chunkIndex: Int,
        sentenceIndex: Int,
        speed: Float = 1.0f
    ): Long {
        if (sections.isEmpty() || chunkIndex >= sections.size) return 0L
        val safeChunk = chunkIndex.coerceAtLeast(0)
        var remainingChars = 0
        for (c in safeChunk until sections.size) {
            val sec = sections[c]
            val startSent = if (c == safeChunk) sentenceIndex.coerceAtLeast(0) else 0
            for (s in startSent until sec.sentences.size) {
                remainingChars += sec.sentences[s].length
            }
        }
        return estimateDurationMs(remainingChars, speed)
    }

    fun formatDurationLabel(durationMs: Long): String {
        val totalSec = (durationMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return if (hours > 0) {
            String.format(java.util.Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    private fun splitLongSentence(text: String, maxChars: Int, out: MutableList<String>) {
        var remaining = text.trim()
        while (remaining.length > maxChars) {
            val window = remaining.substring(0, maxChars)
            val commaCut = window.lastIndexOfAny(charArrayOf(',', ';', ':'))
            val spaceCut = window.lastIndexOf(' ')
            val cut = when {
                commaCut >= maxChars / 2 -> commaCut + 1
                spaceCut >= maxChars / 3 -> spaceCut
                else -> maxChars
            }
            val head = remaining.substring(0, cut).trim()
            if (head.isNotEmpty() && head.any { it.isLetterOrDigit() }) {
                out.add(head)
            }
            remaining = remaining.substring(cut).trim()
        }
        if (remaining.isNotEmpty() && remaining.any { it.isLetterOrDigit() }) {
            out.add(remaining)
        }
    }
}
