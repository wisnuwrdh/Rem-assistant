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
    private val MARKDOWN_IMAGE_REGEX = Regex("""!\[([^\]]*)]\(([^)]+)\)""")
    private val MARKDOWN_LINK_REGEX = Regex("""\[([^\]]+)]\(([^)]+)\)""")
    private val STRIKETHROUGH_REGEX = Regex("""~~(.*?)~~""")
    private val BARE_URL_REGEX = Regex("""https?://[^\s)\]>]+""", RegexOption.IGNORE_CASE)
    private val DECORATIVE_LINE_REGEX = Regex("""^[\s\-_=*~`#|.:]+$""")
    private val TABLE_SEPARATOR_REGEX = Regex("""^\|?[\s:\-|]+\|[\s:\-|]*$""")
    private val HEADING_LINE_REGEX = Regex("""^#{1,6}\s+(.+?)\s*#*$""")
    private val LIST_ITEM_START_REGEX = Regex("""^(?:[-*•+]|\d{1,3}[.)])\s+""")
    private val BLOCKQUOTE_PREFIX_REGEX = Regex("""^>\s*""")
    private val SYNTHETIC_TITLE_REGEX = Regex("""^(?:halaman|bagian)\s+\d+$""", RegexOption.IGNORE_CASE)

    private val NON_BREAKING_ABBREV = setOf(
        "dr", "prof", "ir", "h", "hj", "no", "hal", "hlm", "dkk", "dll", "dsb", "dst",
        "yth", "sdr", "sdri", "st", "pt", "cv", "tbk", "kab", "kec", "kel", "jl",
        "mr", "mrs", "ms", "vs", "etc", "fig", "vol", "ed", "pp", "al"
    )

    fun plan(
        chunks: List<DocumentChunk>,
        announceSectionTitles: Boolean = true
    ): List<PlannedSection> {
        return chunks.mapIndexedNotNull { idx, chunk ->
            val bodySentences = splitChunkToSentences(chunk.content)
            if (bodySentences.isEmpty()) {
                null
            } else {
                val displayTitle = chunk.title.ifBlank { "Bagian ${idx + 1}" }
                val sentences = if (announceSectionTitles) {
                    prependSectionTitleIfHelpful(displayTitle, bodySentences)
                } else {
                    bodySentences
                }
                PlannedSection(
                    chunkIndex = idx,
                    title = displayTitle,
                    sentences = sentences,
                    totalChars = sentences.sumOf { it.length }
                )
            }
        }
    }

    private fun prependSectionTitleIfHelpful(
        rawTitle: String,
        bodySentences: List<String>
    ): List<String> {
        val leafTitle = rawTitle.substringAfterLast(" > ").trim()
        if (leafTitle.isBlank()) return bodySentences
        if (SYNTHETIC_TITLE_REGEX.matches(leafTitle) || leafTitle.contains("(baris ", ignoreCase = true)) {
            return bodySentences
        }
        val cleanTitle = cleanBlockForSpeech(leafTitle)
        if (cleanTitle.isBlank() || !cleanTitle.any { it.isLetterOrDigit() }) return bodySentences
        val firstSentence = bodySentences.firstOrNull().orEmpty()
        if (firstSentence.contains(cleanTitle, ignoreCase = true)) return bodySentences

        val titleParts = mutableListOf<String>()
        if (cleanTitle.length <= MAX_SENTENCE_CHARS) {
            titleParts.add(cleanTitle)
        } else {
            splitLongSentence(cleanTitle, MAX_SENTENCE_CHARS, titleParts)
        }
        return titleParts + bodySentences
    }

    fun splitChunkToSentences(rawContent: String, maxChars: Int = MAX_SENTENCE_CHARS): List<String> {
        if (rawContent.isBlank()) return emptyList()
        val safeMax = maxChars.coerceAtLeast(60)
        val result = mutableListOf<String>()

        val blocks = groupSpeakableBlocks(rawContent)
        for (block in blocks) {
            val cleaned = cleanBlockForSpeech(block)
            if (cleaned.isBlank() || !cleaned.any { it.isLetterOrDigit() }) continue

            val sentenceParts = splitSentencesSmart(cleaned)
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

    private fun groupSpeakableBlocks(rawContent: String): List<String> {
        val lines = rawContent.replace("\r\n", "\n").replace('\r', '\n').lines()
        val blocks = mutableListOf<String>()
        val paragraph = StringBuilder()
        var inFence = false
        var fenceMarker = ""

        fun flushParagraph() {
            if (paragraph.isNotEmpty()) {
                val text = paragraph.toString().trim()
                if (text.isNotEmpty()) blocks.add(text)
                paragraph.setLength(0)
            }
        }

        fun appendToParagraph(lineText: String) {
            val clean = lineText.trim()
            if (clean.isEmpty()) return
            if (paragraph.isEmpty()) {
                paragraph.append(clean)
                return
            }
            val lastIdx = paragraph.length - 1
            val endsWithDehyphenCandidate = paragraph[lastIdx] == '-' &&
                lastIdx >= 1 &&
                paragraph[lastIdx - 1].isLetter() &&
                clean.first().isLowerCase()
            if (endsWithDehyphenCandidate) {
                paragraph.setLength(lastIdx)
                paragraph.append(clean)
            } else {
                paragraph.append(' ').append(clean)
            }
        }

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val marker = trimmed.take(3)
                flushParagraph()
                if (!inFence) {
                    inFence = true
                    fenceMarker = marker
                } else if (marker == fenceMarker) {
                    inFence = false
                    fenceMarker = ""
                }
                continue
            }

            if (inFence) {
                if (trimmed.isNotEmpty() && !DECORATIVE_LINE_REGEX.matches(trimmed)) {
                    blocks.add(trimmed)
                }
                continue
            }

            if (trimmed.isEmpty() || DECORATIVE_LINE_REGEX.matches(trimmed) || TABLE_SEPARATOR_REGEX.matches(trimmed)) {
                flushParagraph()
                continue
            }

            val headingMatch = HEADING_LINE_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                val headingText = headingMatch.groupValues[1].trim()
                if (headingText.isNotEmpty()) blocks.add(headingText)
                continue
            }

            val isTableRow = trimmed.startsWith("|") || trimmed.count { it == '|' } >= 2
            if (isTableRow) {
                flushParagraph()
                blocks.add(trimmed)
                continue
            }

            val withoutQuote = BLOCKQUOTE_PREFIX_REGEX.replace(trimmed, "").trim()
            if (withoutQuote.isEmpty() || DECORATIVE_LINE_REGEX.matches(withoutQuote)) {
                flushParagraph()
                continue
            }

            if (LIST_ITEM_START_REGEX.containsMatchIn(withoutQuote)) {
                flushParagraph()
                val strippedItem = withoutQuote.replace(Regex("""^[-*•+]\s+"""), "")
                appendToParagraph(strippedItem)
                continue
            }

            appendToParagraph(withoutQuote)
        }
        flushParagraph()
        return blocks
    }

    private fun cleanBlockForSpeech(rawBlock: String): String {
        val withoutImages = MARKDOWN_IMAGE_REGEX.replace(rawBlock) { m ->
            m.groupValues[1].trim()
        }
        val withoutLinks = MARKDOWN_LINK_REGEX.replace(withoutImages, "$1")
        val withoutBareUrls = BARE_URL_REGEX.replace(withoutLinks, "tautan")
        val withoutStrike = STRIKETHROUGH_REGEX.replace(withoutBareUrls, "$1")
        val withoutPipes = withoutStrike.replace('|', ' ')
        return IndonesianTtsNormalizer.stripMarkdown(withoutPipes)
    }

    internal fun splitSentencesSmart(cleaned: String): List<String> {
        if (cleaned.isBlank()) return emptyList()
        val out = mutableListOf<String>()
        var start = 0
        var i = 0
        val len = cleaned.length

        while (i < len) {
            val ch = cleaned[i]
            if (ch == '.' || ch == '!' || ch == '?') {
                var endPunct = i + 1
                while (endPunct < len && (cleaned[endPunct] == '.' || cleaned[endPunct] == '!' || cleaned[endPunct] == '?')) {
                    endPunct++
                }
                while (endPunct < len && cleaned[endPunct] in charArrayOf('"', '\'', ')', ']', '”', '’')) {
                    endPunct++
                }
                if (endPunct < len && cleaned[endPunct].isWhitespace()) {
                    val isPeriodOnly = ch == '.' && endPunct == i + 1
                    val shouldBreak = if (!isPeriodOnly) {
                        true
                    } else {
                        !isNonBreakingPeriod(cleaned, start, i)
                    }
                    if (shouldBreak) {
                        val segment = cleaned.substring(start, endPunct).trim()
                        if (segment.isNotEmpty() && segment.any { it.isLetterOrDigit() }) {
                            out.add(segment)
                        }
                        var nextStart = endPunct
                        while (nextStart < len && cleaned[nextStart].isWhitespace()) {
                            nextStart++
                        }
                        start = nextStart
                        i = nextStart
                        continue
                    }
                }
            }
            i++
        }

        if (start < len) {
            val tail = cleaned.substring(start).trim()
            if (tail.isNotEmpty() && tail.any { it.isLetterOrDigit() }) {
                out.add(tail)
            }
        }
        return out
    }

    private fun isNonBreakingPeriod(text: String, segmentStart: Int, periodIdx: Int): Boolean {
        var tokenStart = periodIdx
        while (tokenStart > segmentStart && !text[tokenStart - 1].isWhitespace()) {
            tokenStart--
        }
        val token = text.substring(tokenStart, periodIdx)
            .trimStart('"', '\'', '(', '[', '“', '‘')
        if (token.isEmpty()) return false

        // Singkatan bertitik internal seperti "e.g", "i.e", "a.n", "s.d"
        if (token.contains('.')) return true
        // Inisial satu huruf seperti "A."
        if (token.length == 1 && token[0].isLetter()) return true
        // Nomor daftar di awal blok seperti "1. Pendahuluan"
        if (tokenStart == segmentStart && token.length <= 3 && token.all { it.isDigit() }) return true
        return token.lowercase() in NON_BREAKING_ABBREV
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
