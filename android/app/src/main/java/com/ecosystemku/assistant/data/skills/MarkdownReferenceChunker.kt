package com.ecosystemku.assistant.data.skills

data class ReferenceChunkDraft(
    val sectionTitle: String,
    val chunkIndex: Int,
    val content: String,
    val charCount: Int
)

object MarkdownReferenceChunker {
    private const val STUB_THRESHOLD_CHARS = 80
    private val HEADING_REGEX = Regex("""^(#{1,3})\s+(.+?)\s*$""")

    fun chunk(
        rawMarkdown: String,
        fileName: String,
        maxChunkChars: Int = 1100
    ): List<ReferenceChunkDraft> {
        val normalized = rawMarkdown.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return emptyList()

        val defaultTitle = fileName.removeSuffix(".md").ifBlank { "Referensi" }
        val headingStack = arrayOfNulls<String>(3)
        val sections = mutableListOf<Pair<String, String>>()
        val currentLines = mutableListOf<String>()
        var currentTitle = defaultTitle
        var inFence = false
        var fenceMarker = ""

        fun flushSection() {
            val body = currentLines.joinToString("\n").trim()
            currentLines.clear()
            if (body.isNotEmpty()) {
                sections.add(currentTitle to body)
            }
        }

        normalized.lines().forEach { line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val marker = trimmed.take(3)
                if (!inFence) {
                    inFence = true
                    fenceMarker = marker
                } else if (marker == fenceMarker) {
                    inFence = false
                    fenceMarker = ""
                }
                currentLines.add(line)
                return@forEach
            }

            if (!inFence) {
                val headingMatch = HEADING_REGEX.matchEntire(trimmed)
                if (headingMatch != null) {
                    val level = headingMatch.groupValues[1].length
                    val titleText = headingMatch.groupValues[2].trim().trimEnd('#').trim()
                    val bodySoFar = currentLines.joinToString("\n").trim()
                    if (bodySoFar.length >= STUB_THRESHOLD_CHARS) {
                        flushSection()
                    } else if (bodySoFar.isNotEmpty() && sections.isEmpty() && level == 1) {
                        flushSection()
                    } else if (bodySoFar.isNotEmpty()) {
                        // Tiny intro stub under parent heading: keep only if substantial; otherwise fold header path
                        if (bodySoFar.length >= 20) {
                            flushSection()
                        } else {
                            currentLines.clear()
                        }
                    } else {
                        currentLines.clear()
                    }

                    val idx = (level - 1).coerceIn(0, 2)
                    headingStack[idx] = titleText
                    for (clearIdx in (idx + 1)..2) {
                        headingStack[clearIdx] = null
                    }
                    val breadcrumb = headingStack.filterNotNull().filter { it.isNotBlank() }
                    currentTitle = if (breadcrumb.isNotEmpty()) breadcrumb.joinToString(" > ") else defaultTitle
                    return@forEach
                }
            }

            currentLines.add(line)
        }
        flushSection()

        if (sections.isEmpty()) return emptyList()

        val result = mutableListOf<ReferenceChunkDraft>()
        var chunkIndex = 0
        sections.forEach { (sectionTitle, body) ->
            splitBodyIntoChunks(body, maxChunkChars).forEach { part ->
                val cleanPart = part.trim()
                if (cleanPart.isNotEmpty()) {
                    result.add(
                        ReferenceChunkDraft(
                            sectionTitle = sectionTitle,
                            chunkIndex = chunkIndex++,
                            content = cleanPart,
                            charCount = cleanPart.length
                        )
                    )
                }
            }
        }
        return result
    }

    private fun splitBodyIntoChunks(body: String, maxChunkChars: Int): List<String> {
        if (body.length <= maxChunkChars) return listOf(body)

        val blocks = splitPreservingCodeBlocks(body)
        val out = mutableListOf<String>()
        val acc = StringBuilder()

        fun flushAcc() {
            val s = acc.toString().trim()
            if (s.isNotEmpty()) out.add(s)
            acc.clear()
        }

        blocks.forEach { block ->
            val cleanBlock = block.trim()
            if (cleanBlock.isEmpty()) return@forEach

            if (cleanBlock.length > maxChunkChars) {
                flushAcc()
                hardSplitBlock(cleanBlock, maxChunkChars).forEach { out.add(it) }
                return@forEach
            }

            val separatorLen = if (acc.isEmpty()) 0 else 2
            if (acc.length + separatorLen + cleanBlock.length <= maxChunkChars) {
                if (acc.isNotEmpty()) acc.append("\n\n")
                acc.append(cleanBlock)
            } else {
                flushAcc()
                acc.append(cleanBlock)
            }
        }
        flushAcc()
        return out
    }

    private fun splitPreservingCodeBlocks(body: String): List<String> {
        val blocks = mutableListOf<String>()
        val buf = StringBuilder()
        var inFence = false
        var fenceMarker = ""

        fun flushBuf() {
            val s = buf.toString().trim()
            if (s.isNotEmpty()) blocks.add(s)
            buf.clear()
        }

        body.lines().forEach { line ->
            val trimmed = line.trimStart()
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                val marker = trimmed.take(3)
                if (!inFence) {
                    inFence = true
                    fenceMarker = marker
                } else if (marker == fenceMarker) {
                    inFence = false
                    fenceMarker = ""
                }
                if (buf.isNotEmpty()) buf.append('\n')
                buf.append(line)
            } else if (!inFence && line.isBlank()) {
                flushBuf()
            } else {
                if (buf.isNotEmpty()) buf.append('\n')
                buf.append(line)
            }
        }
        flushBuf()
        return blocks
    }

    private fun hardSplitBlock(block: String, maxChunkChars: Int): List<String> {
        val out = mutableListOf<String>()
        var start = 0
        while (start < block.length) {
            var end = (start + maxChunkChars).coerceAtMost(block.length)
            if (end < block.length) {
                val lastNewline = block.lastIndexOf('\n', end - 1)
                val lastSpace = block.lastIndexOf(' ', end - 1)
                val cut = maxOf(lastNewline, lastSpace)
                if (cut > start + (maxChunkChars / 3)) {
                    end = cut
                }
            }
            val piece = block.substring(start, end).trim()
            if (piece.isNotEmpty()) out.add(piece)
            start = end
            while (start < block.length && block[start].isWhitespace()) start++
        }
        return out
    }
}
