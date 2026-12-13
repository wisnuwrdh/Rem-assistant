package com.ecosystemku.assistant.data.local

import com.ecosystemku.assistant.data.search.HybridSearchScorer
import com.ecosystemku.assistant.data.skills.MarkdownReferenceChunker
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.util.Locale
import java.util.UUID
import kotlin.math.min

data class DocumentChunk(
    val index: Int, // 1-based
    val title: String,
    val content: String,
    val charCount: Int = content.length
)

data class PreparedDocument(
    val storageFilename: String,
    val displayName: String,
    val extension: String, // "json" | "md" | "txt" | "pdf"
    val formattedText: String,
    val rawByteSize: Long,
    val lineCount: Int,
    val chunks: List<DocumentChunk>,
    val isValidJson: Boolean = true
)

data class DocumentQueryMatch(
    val displayName: String,
    val chunkIndex: Int,
    val sectionTitle: String
)

data class DocumentQueryResult(
    val output: String,
    val matchedFiles: List<String> = emptyList(),
    val matches: List<DocumentQueryMatch> = emptyList()
)

object ChatDocumentProcessor {
    const val DIRECT_INJECT_MAX_CHARS = 120_000
    const val COMPACT_FALLBACK_MAX_CHARS = 16_000
    const val DEFAULT_CHUNK_CHARS = 6_000
    const val MAX_READ_OUTPUT_CHARS = 14_000
    private const val DOC_PREFIX = "doc_"
    private const val NAME_SEPARATOR = "__"

    @OptIn(ExperimentalSerializationApi::class)
    private val prettyJson = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
        ignoreUnknownKeys = true
    }

    private val compactJson = Json {
        prettyPrint = false
        ignoreUnknownKeys = true
    }

    fun isDocumentAttachment(filename: String): Boolean {
        val ext = documentExtension(filename)
        return ext == "json" || ext == "md" || ext == "txt" || ext == "pdf"
    }

    fun isImageAttachment(filename: String): Boolean {
        return filename.isNotBlank() && !isDocumentAttachment(filename)
    }

    fun documentExtension(filename: String): String {
        val clean = filename.trim().lowercase(Locale.ROOT)
        return when {
            clean.endsWith(".json") -> "json"
            clean.endsWith(".md") || clean.endsWith(".markdown") -> "md"
            clean.endsWith(".txt") -> "txt"
            clean.endsWith(".pdf") -> "pdf"
            else -> ""
        }
    }

    fun normalizeExtensionFromNameOrMime(displayName: String?, mimeType: String?): String? {
        val nameExt = displayName?.let(::documentExtension).orEmpty()
        if (nameExt.isNotEmpty()) return nameExt
        val mime = mimeType?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            mime == "application/json" || mime.endsWith("+json") -> "json"
            mime == "text/markdown" || mime == "text/x-markdown" -> "md"
            mime == "application/pdf" -> "pdf"
            mime == "text/plain" -> "txt"
            else -> null
        }
    }

    fun displayNameForAttachment(storageFilename: String): String {
        val base = storageFilename.substringAfterLast('/').substringAfterLast('\\')
        if (base.startsWith(DOC_PREFIX) && base.contains(NAME_SEPARATOR)) {
            val extracted = base.substringAfter(NAME_SEPARATOR).trim()
            if (extracted.isNotEmpty()) return extracted
        }
        return base
    }

    fun buildDocumentStorageFilename(
        originalName: String?,
        resolvedExt: String,
        nowMs: Long = System.currentTimeMillis(),
        uuid8: String = UUID.randomUUID().toString().replace("-", "").take(8)
    ): String {
        val ext = when (resolvedExt.lowercase(Locale.ROOT)) {
            "json" -> "json"
            "pdf" -> "pdf"
            "txt" -> "txt"
            else -> "md"
        }
        val rawBase = originalName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.trim()
            .orEmpty()
        val lowerRaw = rawBase.lowercase(Locale.ROOT)
        val withoutExt = when {
            lowerRaw.endsWith(".json") -> rawBase.dropLast(5)
            lowerRaw.endsWith(".markdown") -> rawBase.dropLast(9)
            lowerRaw.endsWith(".md") -> rawBase.dropLast(3)
            lowerRaw.endsWith(".txt") -> rawBase.dropLast(4)
            lowerRaw.endsWith(".pdf") -> rawBase.dropLast(4)
            else -> rawBase
        }
        val safeBase = withoutExt
            .replace(Regex("""[^A-Za-z0-9._ -]+"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim('.', ' ', '_')
            .take(48)
            .ifBlank { "dokumen" }
        return "${DOC_PREFIX}${nowMs}_${uuid8}${NAME_SEPARATOR}${safeBase}.$ext"
    }

    fun formatFileSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            else -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
        }
    }

    fun decodeUtf8Text(bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        if (bytes.any { it == 0.toByte() }) return null
        val text = bytes.toString(Charsets.UTF_8)
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        if (text.isBlank()) return null
        val sample = text.take(4096)
        val badControlCount = sample.count { ch ->
            ch.code < 0x20 && ch != '\n' && ch != '\t'
        }
        if (sample.isNotEmpty() && badControlCount.toFloat() / sample.length.toFloat() > 0.05f) {
            return null
        }
        return text
    }

    fun prepareDocument(
        storageFilename: String,
        rawText: String,
        rawByteSize: Long = rawText.toByteArray(Charsets.UTF_8).size.toLong(),
        maxChunkChars: Int = DEFAULT_CHUNK_CHARS
    ): PreparedDocument {
        val displayName = displayNameForAttachment(storageFilename)
        val ext = documentExtension(storageFilename).ifEmpty { "md" }
        val normalized = rawText.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()

        if (ext == "json") {
            val parsedEl = runCatching { compactJson.parseToJsonElement(normalized) }.getOrNull()
            if (parsedEl != null) {
                val formatted = prettyJson.encodeToString(JsonElement.serializer(), parsedEl)
                val chunks = chunkJsonElement(parsedEl, maxChunkChars)
                return PreparedDocument(
                    storageFilename = storageFilename,
                    displayName = displayName,
                    extension = "json",
                    formattedText = formatted,
                    rawByteSize = rawByteSize,
                    lineCount = formatted.lines().size,
                    chunks = chunks,
                    isValidJson = true
                )
            }
            val fallbackChunks = chunkByLines(normalized, "Teks JSON", maxChunkChars)
            return PreparedDocument(
                storageFilename = storageFilename,
                displayName = displayName,
                extension = "json",
                formattedText = normalized,
                rawByteSize = rawByteSize,
                lineCount = normalized.lines().size,
                chunks = fallbackChunks,
                isValidJson = false
            )
        }

        val mdDrafts = MarkdownReferenceChunker.chunk(normalized, displayName, maxChunkChars)
        val fallbackBaseTitle = displayName
            .removeSuffix(".md")
            .removeSuffix(".txt")
            .removeSuffix(".pdf")
            .ifBlank { "Dokumen" }
        val chunks = if (mdDrafts.isNotEmpty()) {
            mdDrafts.mapIndexed { idx, d ->
                DocumentChunk(
                    index = idx + 1,
                    title = d.sectionTitle,
                    content = d.content,
                    charCount = d.charCount
                )
            }
        } else {
            chunkByLines(normalized, fallbackBaseTitle, maxChunkChars)
        }

        return PreparedDocument(
            storageFilename = storageFilename,
            displayName = displayName,
            extension = ext,
            formattedText = normalized,
            rawByteSize = rawByteSize,
            lineCount = normalized.lines().size,
            chunks = chunks,
            isValidJson = true
        )
    }

    fun buildActiveTurnDocumentSection(
        docs: List<PreparedDocument>,
        maxDirectTotalChars: Int = DIRECT_INJECT_MAX_CHARS
    ): String {
        if (docs.isEmpty()) return ""
        var remainingBudget = maxDirectTotalChars
        val totalChars = docs.sumOf { it.formattedText.length }
        val singleSmallDoc = docs.size == 1 && totalChars <= maxDirectTotalChars

        return buildString {
            docs.forEachIndexed { idx, doc ->
                if (idx > 0) append("\n\n")
                val canInjectFull = if (singleSmallDoc) {
                    true
                } else {
                    doc.formattedText.length <= remainingBudget && doc.formattedText.length <= 60_000
                }
                if (canInjectFull) {
                    remainingBudget -= doc.formattedText.length
                    append(buildFullDocumentBlock(doc))
                } else {
                    append(buildLargeDocumentOverview(doc))
                }
            }
        }.trim()
    }

    fun buildFullDocumentBlock(doc: PreparedDocument): String {
        val jsonNote = if (doc.extension == "json" && !doc.isValidJson) {
            " | Catatan: JSON tidak valid penuh, ditampilkan apa adanya"
        } else ""
        return buildString {
            append("[LAMPIRAN DOKUMEN: ${doc.displayName} (${doc.extension.uppercase(Locale.ROOT)}, ${doc.formattedText.length} kar, ${doc.chunks.size} bagian$jsonNote)]\n")
            append(doc.formattedText)
            append("\n[/LAMPIRAN DOKUMEN]")
        }
    }

    fun buildLargeDocumentOverview(doc: PreparedDocument): String {
        val maxOutlineChunks = 40
        val chunks = doc.chunks
        val firstChunk = chunks.firstOrNull()
        val jsonNote = if (doc.extension == "json" && !doc.isValidJson) {
            " (JSON tidak valid penuh, dipecah per baris)"
        } else ""
        return buildString {
            append("[LAMPIRAN DOKUMEN PANJANG: ${doc.displayName} (${doc.extension.uppercase(Locale.ROOT)}, ${formatFileSize(doc.rawByteSize)}, ${doc.formattedText.length} kar, ${doc.lineCount} baris, ${chunks.size} bagian)$jsonNote]\n")
            append("Daftar Bagian:\n")
            chunks.take(maxOutlineChunks).forEach { chunk ->
                append("- [bagian=${chunk.index}] ${chunk.title.take(80)} (~${chunk.charCount} kar)\n")
            }
            if (chunks.size > maxOutlineChunks) {
                append("- ... (${chunks.size - maxOutlineChunks} bagian lainnya; gunakan pencarian kata kunci untuk menemukannya)\n")
            }
            if (firstChunk != null) {
                append("\nCuplikan Bagian 1 (${firstChunk.title}):\n")
                append(firstChunk.content.take(4_000))
                if (firstChunk.content.length > 4_000) {
                    append("\n... [sisa bagian 1 dipotong; panggil read_document dengan chunk=\"1\" atau \"2\"]")
                }
                append("\n")
            }
            append("\nInstruksi: File ini panjang (${chunks.size} bagian). Gunakan tool `read_document` (atau `[SEARCH:doc|file=${doc.displayName};chunk=2]`) untuk membaca bagian lain atau mencari kata kunci (`query`) sebelum menjawab analisis secara menyeluruh.\n")
            append("[/LAMPIRAN DOKUMEN PANJANG]")
        }
    }

    fun buildHistoryDocumentStub(doc: PreparedDocument): String {
        return "[Lampiran dokumen tersimpan: ${doc.displayName} (${doc.extension.uppercase(Locale.ROOT)}, ${formatFileSize(doc.rawByteSize)}, ${doc.chunks.size} bagian) — panggil `read_document` / `[SEARCH:doc|file=${doc.displayName};...]` jika perlu membaca detail isinya lagi]"
    }

    fun queryDocuments(
        docs: List<PreparedDocument>,
        rawQuery: String
    ): DocumentQueryResult {
        if (docs.isEmpty()) {
            return DocumentQueryResult("Tidak ada dokumen .json atau .md yang terlampir di sesi obrolan ini.")
        }

        val parsed = parseDocQuery(rawQuery)
        val targetDocs = selectTargetDocs(docs, parsed.fileFilter)
        if (targetDocs.isEmpty()) {
            val available = docs.joinToString(", ") { it.displayName }
            return DocumentQueryResult("File \"${parsed.fileFilter}\" tidak ditemukan di lampiran sesi ini. File tersedia: $available")
        }

        if (parsed.chunkSpec.isNotBlank()) {
            val doc = targetDocs.first()
            return readChunkRange(doc, parsed.chunkSpec)
        }

        if (parsed.query.isNotBlank() && !parsed.isOutlineRequest) {
            return searchInsideDocuments(targetDocs, parsed.query)
        }

        val doc = targetDocs.first()
        val overview = buildLargeDocumentOverview(doc)
        return DocumentQueryResult(
            output = overview.take(MAX_READ_OUTPUT_CHARS),
            matchedFiles = listOf(doc.displayName),
            matches = listOfNotNull(
                doc.chunks.firstOrNull()?.let {
                    DocumentQueryMatch(doc.displayName, it.index, it.title)
                }
            )
        )
    }

    private fun readChunkRange(doc: PreparedDocument, chunkSpec: String): DocumentQueryResult {
        val total = doc.chunks.size
        if (total == 0) {
            return DocumentQueryResult("Dokumen ${doc.displayName} kosong.")
        }
        val rangeParts = chunkSpec.split("-", "..", ",", ":")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it >= 1 }
        val startIdx = (rangeParts.firstOrNull() ?: 1).coerceIn(1, total)
        val requestedEnd = rangeParts.getOrNull(1)?.coerceIn(startIdx, total) ?: startIdx
        val endIdx = min(requestedEnd, startIdx + 1) // maks 2 chunk per panggilan agar tetap aman

        val selected = doc.chunks.filter { it.index in startIdx..endIdx }
        val matches = selected.map { DocumentQueryMatch(doc.displayName, it.index, it.title) }
        val sb = StringBuilder()
        sb.append("Dokumen: ${doc.displayName} (Total $total bagian)\n\n")
        selected.forEach { chunk ->
            val header = "=== Bagian ${chunk.index}/$total: ${chunk.title} ===\n"
            val remaining = MAX_READ_OUTPUT_CHARS - sb.length - header.length - 80
            if (remaining <= 120) return@forEach
            sb.append(header)
            if (chunk.content.length <= remaining) {
                sb.append(chunk.content)
            } else {
                sb.append(chunk.content.take(remaining)).append("\n... [dipotong]")
            }
            sb.append("\n\n")
        }
        if (endIdx < total) {
            sb.append("(Masih ada bagian ${endIdx + 1}..$total. Panggil `read_document` dengan chunk=\"${endIdx + 1}\" jika perlu lanjut.)")
        } else {
            sb.append("(Sudah mencapai bagian akhir dokumen.)")
        }
        return DocumentQueryResult(
            output = sb.toString().trim(),
            matchedFiles = listOf(doc.displayName),
            matches = matches
        )
    }

    private fun searchInsideDocuments(docs: List<PreparedDocument>, query: String): DocumentQueryResult {
        val qLower = query.trim().lowercase(Locale.ROOT)
        data class ScoredDocChunk(
            val doc: PreparedDocument,
            val chunk: DocumentChunk,
            val score: Float
        )

        val scored = mutableListOf<ScoredDocChunk>()
        docs.forEach { doc ->
            doc.chunks.forEach { chunk ->
                val titleLower = chunk.title.lowercase(Locale.ROOT)
                val bodyLower = chunk.content.lowercase(Locale.ROOT)
                val bm25 = HybridSearchScorer.scoreDocument(
                    rawQuery = query,
                    title = "${doc.displayName} ${chunk.title}",
                    body = chunk.content,
                    avgBodyLenTokens = 120f
                )
                val exactBoost = when {
                    titleLower.contains(qLower) -> 2.5f
                    bodyLower.contains(qLower) -> 1.8f
                    else -> 0f
                }
                val totalScore = bm25 + exactBoost
                if (totalScore > 0.25f) {
                    scored.add(ScoredDocChunk(doc, chunk, totalScore))
                }
            }
        }

        val topHits = scored.sortedByDescending { it.score }.take(3)
        if (topHits.isEmpty()) {
            val fileList = docs.joinToString(", ") { "${it.displayName} (${it.chunks.size} bagian)" }
            return DocumentQueryResult(
                output = "Tidak ditemukan bagian yang cocok dengan \"$query\" di $fileList. Coba kata kunci lain atau baca berdasarkan nomor bagian (`chunk=\"1\"`, `\"2\"`, dst.)."
            )
        }

        val sb = StringBuilder()
        sb.append("Hasil pencarian \"$query\" di lampiran dokumen:\n\n")
        topHits.forEach { hit ->
            val header = "[File: ${hit.doc.displayName} | bagian=${hit.chunk.index}/${hit.doc.chunks.size} | ${hit.chunk.title}]\n"
            val budget = MAX_READ_OUTPUT_CHARS - sb.length - header.length - 40
            if (budget <= 150) return@forEach
            sb.append(header)
            val body = hit.chunk.content
            if (body.length <= budget) {
                sb.append(body)
            } else {
                sb.append(extractRelevantExcerpt(body, qLower, budget))
            }
            sb.append("\n\n")
        }
        return DocumentQueryResult(
            output = sb.toString().trim(),
            matchedFiles = topHits.map { it.doc.displayName }.distinct(),
            matches = topHits.map { DocumentQueryMatch(it.doc.displayName, it.chunk.index, it.chunk.title) }
        )
    }

    private fun extractRelevantExcerpt(text: String, qLower: String, maxChars: Int): String {
        val idx = text.lowercase(Locale.ROOT).indexOf(qLower)
        if (idx < 0) return text.take(maxChars) + "\n..."
        val start = (idx - maxChars / 3).coerceAtLeast(0)
        val end = (start + maxChars).coerceAtMost(text.length)
        val prefix = if (start > 0) "...\n" else ""
        val suffix = if (end < text.length) "\n..." else ""
        return prefix + text.substring(start, end) + suffix
    }

    private data class ParsedDocQuery(
        val fileFilter: String = "",
        val chunkSpec: String = "",
        val query: String = "",
        val isOutlineRequest: Boolean = false
    )

    private fun parseDocQuery(rawQuery: String): ParsedDocQuery {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return ParsedDocQuery(isOutlineRequest = true)

        if (trimmed.contains("=")) {
            var file = ""
            var chunk = ""
            var q = ""
            var matchedStructuredKey = false
            trimmed.split(";").forEach { part ->
                val eqIdx = part.indexOf('=')
                if (eqIdx > 0) {
                    val key = part.substring(0, eqIdx).trim().lowercase(Locale.ROOT)
                    val value = part.substring(eqIdx + 1).trim()
                    when (key) {
                        "file", "doc", "dokumen", "nama" -> {
                            file = value
                            matchedStructuredKey = true
                        }
                        "chunk", "part", "bagian", "section", "hal", "page" -> {
                            chunk = value
                            matchedStructuredKey = true
                        }
                        "q", "query", "cari", "keyword" -> {
                            q = value
                            matchedStructuredKey = true
                        }
                    }
                } else {
                    val plain = part.trim()
                    if (plain.isNotEmpty() && q.isEmpty()) q = plain
                }
            }
            if (matchedStructuredKey) {
                val isOutline = chunk.isBlank() && (q.isBlank() || q.equals("outline", true) || q.equals("daftar", true))
                return ParsedDocQuery(fileFilter = file, chunkSpec = chunk, query = q, isOutlineRequest = isOutline)
            }
        }

        if (Regex("""^\d+(?:\s*[-,:]\s*\d+)?$""").matches(trimmed)) {
            return ParsedDocQuery(chunkSpec = trimmed)
        }
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in setOf("outline", "toc", "daftar isi", "struktur")) {
            return ParsedDocQuery(isOutlineRequest = true)
        }
        return ParsedDocQuery(query = trimmed)
    }

    private fun selectTargetDocs(docs: List<PreparedDocument>, fileFilter: String): List<PreparedDocument> {
        val filter = fileFilter.trim().lowercase(Locale.ROOT)
        if (filter.isEmpty()) return docs
        val exact = docs.filter {
            it.displayName.lowercase(Locale.ROOT) == filter ||
                it.storageFilename.lowercase(Locale.ROOT) == filter
        }
        if (exact.isNotEmpty()) return exact
        return docs.filter {
            it.displayName.lowercase(Locale.ROOT).contains(filter) ||
                it.storageFilename.lowercase(Locale.ROOT).contains(filter)
        }
    }

    private fun chunkJsonElement(root: JsonElement, maxChunkChars: Int): List<DocumentChunk> {
        val rawChunks = mutableListOf<Pair<String, String>>()

        when (root) {
            is JsonObject -> {
                val bufferedKeys = mutableListOf<String>()
                val bufferText = StringBuilder()

                fun flushBuffer() {
                    val s = bufferText.toString().trim()
                    if (s.isNotEmpty()) {
                        val title = if (bufferedKeys.size == 1) {
                            "Key: ${bufferedKeys.first()}"
                        } else {
                            "Keys: ${bufferedKeys.take(3).joinToString(", ")}${if (bufferedKeys.size > 3) ", ..." else ""}"
                        }
                        rawChunks.add(title to "{\n$s\n}")
                    }
                    bufferedKeys.clear()
                    bufferText.setLength(0)
                }

                root.entries.forEach { (key, value) ->
                    val prettyVal = prettyJson.encodeToString(JsonElement.serializer(), value)
                    val entryText = "  \"$key\": ${prettyVal.replace("\n", "\n  ")}"
                    if (entryText.length <= maxChunkChars - 16) {
                        if (bufferText.isNotEmpty() && bufferText.length + entryText.length + 3 > maxChunkChars) {
                            flushBuffer()
                        }
                        if (bufferText.isNotEmpty()) bufferText.append(",\n")
                        bufferText.append(entryText)
                        bufferedKeys.add(key)
                    } else {
                        flushBuffer()
                        appendOversizedJsonEntry(key, value, prettyVal, maxChunkChars, rawChunks)
                    }
                }
                flushBuffer()
            }
            is JsonArray -> {
                appendJsonArrayChunks("Array", root, maxChunkChars, rawChunks)
            }
            else -> {
                val text = prettyJson.encodeToString(JsonElement.serializer(), root)
                rawChunks.add("JSON Root" to text)
            }
        }

        if (rawChunks.isEmpty()) {
            return listOf(DocumentChunk(index = 1, title = "JSON Kosong", content = "{}"))
        }
        return rawChunks.mapIndexed { idx, (title, content) ->
            DocumentChunk(index = idx + 1, title = title, content = content)
        }
    }

    private fun appendOversizedJsonEntry(
        key: String,
        value: JsonElement,
        prettyVal: String,
        maxChunkChars: Int,
        out: MutableList<Pair<String, String>>
    ) {
        when (value) {
            is JsonArray -> appendJsonArrayChunks("Key: $key", value, maxChunkChars, out)
            is JsonObject -> {
                val sub = chunkJsonElement(value, (maxChunkChars - 64).coerceAtLeast(600))
                sub.forEach { child ->
                    out.add("Key: $key > ${child.title}" to child.content)
                }
            }
            else -> {
                chunkByLines(prettyVal, "Key: $key", maxChunkChars).forEach { ch ->
                    out.add(ch.title to ch.content)
                }
            }
        }
    }

    private fun appendJsonArrayChunks(
        prefix: String,
        array: JsonArray,
        maxChunkChars: Int,
        out: MutableList<Pair<String, String>>
    ) {
        if (array.isEmpty()) {
            out.add("$prefix (0 item)" to "[]")
            return
        }
        val total = array.size
        var sliceStart = 0
        val acc = StringBuilder()

        fun flushSlice(endExclusive: Int) {
            if (acc.isNotEmpty()) {
                out.add("$prefix [$sliceStart..${endExclusive - 1}] (total $total)" to "[\n$acc\n]")
                acc.setLength(0)
            }
        }

        array.forEachIndexed { idx, item ->
            val prettyItem = prettyJson.encodeToString(JsonElement.serializer(), item)
            val indented = "  ${prettyItem.replace("\n", "\n  ")}"
            if (indented.length > maxChunkChars - 16) {
                flushSlice(idx)
                chunkByLines(prettyItem, "$prefix [$idx]", maxChunkChars).forEach { ch ->
                    out.add(ch.title to ch.content)
                }
                sliceStart = idx + 1
            } else {
                if (acc.isNotEmpty() && acc.length + indented.length + 3 > maxChunkChars) {
                    flushSlice(idx)
                    sliceStart = idx
                }
                if (acc.isNotEmpty()) acc.append(",\n")
                acc.append(indented)
            }
        }
        flushSlice(total)
    }

    private fun chunkByLines(
        text: String,
        baseTitle: String,
        maxChunkChars: Int
    ): List<DocumentChunk> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        if (clean.length <= maxChunkChars) {
            return listOf(DocumentChunk(index = 1, title = baseTitle, content = clean))
        }
        val lines = clean.lines()
        val out = mutableListOf<DocumentChunk>()
        val acc = StringBuilder()
        var startLine = 1

        fun flush(endLine: Int) {
            val s = acc.toString().trim()
            if (s.isNotEmpty()) {
                out.add(
                    DocumentChunk(
                        index = out.size + 1,
                        title = "$baseTitle (baris $startLine..$endLine)",
                        content = s
                    )
                )
            }
            acc.setLength(0)
        }

        lines.forEachIndexed { idx, line ->
            val lineNum = idx + 1
            if (line.length > maxChunkChars) {
                if (acc.isNotEmpty()) {
                    flush(lineNum - 1)
                    startLine = lineNum
                }
                var offset = 0
                while (offset < line.length) {
                    val end = (offset + maxChunkChars).coerceAtMost(line.length)
                    out.add(
                        DocumentChunk(
                            index = out.size + 1,
                            title = "$baseTitle (baris $lineNum)",
                            content = line.substring(offset, end)
                        )
                    )
                    offset = end
                }
                startLine = lineNum + 1
            } else {
                if (acc.isNotEmpty() && acc.length + line.length + 1 > maxChunkChars) {
                    flush(lineNum - 1)
                    startLine = lineNum
                }
                if (acc.isNotEmpty()) acc.append('\n')
                acc.append(line)
            }
        }
        if (acc.isNotEmpty()) {
            flush(lines.size)
        }
        return out
    }
}
