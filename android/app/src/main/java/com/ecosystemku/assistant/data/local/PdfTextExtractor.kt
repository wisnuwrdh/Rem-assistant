package com.ecosystemku.assistant.data.local

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import java.io.InputStream

object PdfTextExtractor {
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    fun extractText(context: Context, pdfFile: File): Result<String> {
        return runCatching {
            ensureInitialized(context)
            PDDocument.load(pdfFile).use { document ->
                extractTextFromDocument(document)
            }
        }
    }

    fun extractText(context: Context, inputStream: InputStream): Result<String> {
        return runCatching {
            ensureInitialized(context)
            PDDocument.load(inputStream).use { document ->
                extractTextFromDocument(document)
            }
        }
    }

    private fun extractTextFromDocument(document: PDDocument): String {
        val pageCount = document.numberOfPages
        if (pageCount <= 0) {
            throw IllegalStateException("PDF tidak memiliki halaman.")
        }
        val stripper = PDFTextStripper().apply {
            sortByPosition = true
        }
        val pages = ArrayList<Pair<Int, String>>(pageCount)
        for (page in 1..pageCount) {
            stripper.startPage = page
            stripper.endPage = page
            val raw = stripper.getText(document).orEmpty()
            pages.add(page to raw)
        }
        val formatted = formatExtractedPages(pages)
        if (formatted.isBlank()) {
            throw IllegalStateException(
                "PDF tidak memiliki teks yang dapat dibaca (kemungkinan hasil scan gambar)."
            )
        }
        return formatted
    }

    /**
     * Memformat hasil ekstraksi per halaman menjadi markdown bersih dengan penanda `## Halaman N`
     * agar pemecahan bagian di [ChatDocumentProcessor] tetap rapi dan mudah dinavigasi.
     */
    fun formatExtractedPages(pages: List<Pair<Int, String>>): String {
        val cleanedPages = pages.mapNotNull { (pageNumber, rawPageText) ->
            val cleaned = cleanPageText(rawPageText)
            if (cleaned.isBlank()) null else (pageNumber to cleaned)
        }
        val filteredPages = stripRepeatedHeadersAndFooters(cleanedPages)

        val sb = StringBuilder()
        for ((pageNumber, pageText) in filteredPages) {
            if (pageText.isBlank()) continue
            if (sb.isNotEmpty()) sb.append("\n\n")
            sb.append("## Halaman ").append(pageNumber).append("\n\n")
            sb.append(pageText)
        }
        return sb.toString().trim()
    }

    private fun stripRepeatedHeadersAndFooters(pages: List<Pair<Int, String>>): List<Pair<Int, String>> {
        if (pages.size < 3) return pages

        val minRepeatThreshold = maxOf(3, (pages.size * 2 + 4) / 5)
        val firstSigCounts = HashMap<String, Int>()
        val lastSigCounts = HashMap<String, Int>()
        val pageLinesList = pages.map { (num, text) -> num to text.lines().toMutableList() }

        for ((_, lines) in pageLinesList) {
            val first = lines.firstOrNull()?.trim().orEmpty()
            val last = lines.lastOrNull()?.trim().orEmpty()
            if (first.isNotEmpty() && first.length <= MAX_HEADER_FOOTER_CHARS) {
                val sig = headerFooterSignature(first)
                if (sig.isNotEmpty()) firstSigCounts[sig] = (firstSigCounts[sig] ?: 0) + 1
            }
            if (lines.size > 1 && last.isNotEmpty() && last.length <= MAX_HEADER_FOOTER_CHARS) {
                val sig = headerFooterSignature(last)
                if (sig.isNotEmpty()) lastSigCounts[sig] = (lastSigCounts[sig] ?: 0) + 1
            }
        }

        val repeatedHeaders = firstSigCounts.filterValues { it >= minRepeatThreshold }.keys
        val repeatedFooters = lastSigCounts.filterValues { it >= minRepeatThreshold }.keys

        return pageLinesList.mapNotNull { (pageNum, lines) ->
            if (lines.isNotEmpty()) {
                val first = lines.first().trim()
                if (first.length <= MAX_HEADER_FOOTER_CHARS &&
                    (headerFooterSignature(first) in repeatedHeaders || PAGE_NUMBER_LINE_REGEX.matches(first))
                ) {
                    lines.removeAt(0)
                }
            }
            if (lines.isNotEmpty()) {
                val last = lines.last().trim()
                if (last.length <= MAX_HEADER_FOOTER_CHARS &&
                    (headerFooterSignature(last) in repeatedFooters || PAGE_NUMBER_LINE_REGEX.matches(last))
                ) {
                    lines.removeAt(lines.lastIndex)
                }
            }
            val joined = lines.joinToString("\n").replace(Regex("""\n{3,}"""), "\n\n").trim()
            if (joined.isBlank()) null else (pageNum to joined)
        }
    }

    private fun headerFooterSignature(line: String): String {
        return line.lowercase()
            .replace(DIGIT_RUN_REGEX, "#")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    private fun cleanPageText(raw: String): String {
        val normalized = raw
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')
        // Gabungkan kata terpotong tanda hubung di akhir baris (contoh: "pemba-\nngunan" -> "pembangunan")
        val dehyphenated = normalized.replace(Regex("""([A-Za-zÀ-ÖØ-öø-ÿ])-\n([A-Za-zÀ-ÖØ-öø-ÿ])"""), "$1$2")
        return dehyphenated
            .lines()
            .map { it.trimEnd() }
            .joinToString("\n")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
    }

    private const val MAX_HEADER_FOOTER_CHARS = 100
    private val DIGIT_RUN_REGEX = Regex("""\d+""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")
    private val PAGE_NUMBER_LINE_REGEX = Regex(
        """^(?:[-–—]\s*\d{1,4}\s*[-–—]|(?:halaman|hal\.?|page|p\.?)\s*\d{1,4}(?:\s*(?:dari|of|/)\s*\d{1,4})?|\d{1,3})$""",
        RegexOption.IGNORE_CASE
    )
}
