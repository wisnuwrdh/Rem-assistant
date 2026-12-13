package com.ecosystemku.assistant.data.local

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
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

    fun extractText(context: Context, inputStream: InputStream): Result<String> {
        return runCatching {
            ensureInitialized(context)
            PDDocument.load(inputStream).use { document ->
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
                formatted
            }
        }
    }

    /**
     * Memformat hasil ekstraksi per halaman menjadi markdown bersih dengan penanda `## Halaman N`
     * agar pemecahan bagian di [ChatDocumentProcessor] tetap rapi dan mudah dinavigasi.
     */
    fun formatExtractedPages(pages: List<Pair<Int, String>>): String {
        val sb = StringBuilder()
        for ((pageNumber, rawPageText) in pages) {
            val cleaned = cleanPageText(rawPageText)
            if (cleaned.isBlank()) continue
            if (sb.isNotEmpty()) sb.append("\n\n")
            sb.append("## Halaman ").append(pageNumber).append("\n\n")
            sb.append(cleaned)
        }
        return sb.toString().trim()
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
}
