package com.ecosystemku.assistant.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDocumentProcessorTest {

    @Test
    fun attachmentClassificationAndFilenameRoundTrip() {
        val storedMd = ChatDocumentProcessor.buildDocumentStorageFilename(
            originalName = "Analisis Q4 2026.markdown",
            resolvedExt = "md",
            nowMs = 1700000000000L,
            uuid8 = "abcd1234"
        )
        assertEquals("doc_1700000000000_abcd1234__Analisis Q4 2026.md", storedMd)
        assertTrue(ChatDocumentProcessor.isDocumentAttachment(storedMd))
        assertFalse(ChatDocumentProcessor.isImageAttachment(storedMd))
        assertEquals("Analisis Q4 2026.md", ChatDocumentProcessor.displayNameForAttachment(storedMd))

        assertTrue(ChatDocumentProcessor.isImageAttachment("att_123_abc.jpg"))
        assertFalse(ChatDocumentProcessor.isDocumentAttachment("att_123_abc.jpg"))

        assertEquals("json", ChatDocumentProcessor.normalizeExtensionFromNameOrMime("data.JSON", null))
        assertEquals("md", ChatDocumentProcessor.normalizeExtensionFromNameOrMime("notes.markdown", "text/plain"))
        assertEquals("json", ChatDocumentProcessor.normalizeExtensionFromNameOrMime("export", "application/json"))
        assertEquals("pdf", ChatDocumentProcessor.normalizeExtensionFromNameOrMime("report.pdf", "application/pdf"))
        assertEquals("txt", ChatDocumentProcessor.normalizeExtensionFromNameOrMime("catatan.txt", "text/plain"))
        assertNull(ChatDocumentProcessor.normalizeExtensionFromNameOrMime("archive.zip", "application/zip"))

        val storedPdf = ChatDocumentProcessor.buildDocumentStorageFilename(
            originalName = "Buku Panduan.pdf",
            resolvedExt = "pdf",
            nowMs = 1700000000001L,
            uuid8 = "ef567890"
        )
        assertEquals("doc_1700000000001_ef567890__Buku Panduan.pdf", storedPdf)
        assertTrue(ChatDocumentProcessor.isDocumentAttachment(storedPdf))
        assertEquals("pdf", ChatDocumentProcessor.documentExtension(storedPdf))
    }

    @Test
    fun formatExtractedPagesSkipsBlankPagesAndPreparesPdfChunks() {
        val formatted = PdfTextExtractor.formatExtractedPages(
            listOf(
                1 to "   \n  ",
                2 to "Pendahu-\nluan buku ini sangat penting.",
                3 to "Bab selanjutnya membahas praktik."
            )
        )
        assertFalse(formatted.contains("Halaman 1"))
        assertTrue(formatted.contains("## Halaman 2"))
        assertTrue(formatted.contains("Pendahuluan buku ini sangat penting."))
        assertTrue(formatted.contains("## Halaman 3"))

        val prepared = ChatDocumentProcessor.prepareDocument(
            storageFilename = "doc_1_ab__ebook.pdf",
            rawText = formatted,
            maxChunkChars = 60
        )
        assertEquals("pdf", prepared.extension)
        assertTrue(prepared.chunks.size >= 2)
    }

    @Test
    fun decodeUtf8TextStripsBomAndRejectsBinary() {
        val bomBytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
            "# Judul\r\nIsi analisis".toByteArray(Charsets.UTF_8)
        assertEquals("# Judul\nIsi analisis", ChatDocumentProcessor.decodeUtf8Text(bomBytes))

        val binaryBytes = byteArrayOf(0x41, 0x00, 0x42, 0x43)
        assertNull(ChatDocumentProcessor.decodeUtf8Text(binaryBytes))
        assertNull(ChatDocumentProcessor.decodeUtf8Text("   \n\t ".toByteArray(Charsets.UTF_8)))
    }

    @Test
    fun prepareJsonDocumentPrettyPrintsAndChunksLargeArrays() {
        val items = (0 until 60).joinToString(",") { i ->
            """{"id":$i,"metric":"revenue_$i","value":${i * 100},"notes":"Analisis segmen pasar ke-$i yang cukup panjang untuk memecah chunk"}"""
        }
        val minifiedJson = """{"summary":{"total":60,"status":"ok"},"records":[$items]}"""

        val prepared = ChatDocumentProcessor.prepareDocument(
            storageFilename = "doc_1_ab__metrics.json",
            rawText = minifiedJson,
            maxChunkChars = 1200
        )

        assertTrue(prepared.isValidJson)
        assertEquals("json", prepared.extension)
        assertTrue(prepared.lineCount > 20)
        assertTrue("Expected multiple chunks for large JSON array", prepared.chunks.size >= 4)
        assertTrue(prepared.chunks.any { it.title.contains("records") })
    }

    @Test
    fun prepareMalformedJsonFallsBackGracefully() {
        val badJson = "{\"a\": 1,\n\"b\": 2,\n" // trailing comma / incomplete
        val prepared = ChatDocumentProcessor.prepareDocument(
            storageFilename = "doc_1_ab__broken.json",
            rawText = badJson,
            maxChunkChars = 1000
        )
        assertFalse(prepared.isValidJson)
        assertEquals(1, prepared.chunks.size)
        assertTrue(prepared.formattedText.contains("\"a\": 1"))
    }

    @Test
    fun adaptiveTurnSectionInjectsSmallDirectlyAndOutlinesLarge() {
        val smallDoc = ChatDocumentProcessor.prepareDocument(
            storageFilename = "doc_1_ab__ringkas.md",
            rawText = "# Ringkasan\nOmzet naik 22% di kuartal 4."
        )
        val directSection = ChatDocumentProcessor.buildActiveTurnDocumentSection(listOf(smallDoc))
        assertTrue(directSection.contains("[LAMPIRAN DOKUMEN: ringkas.md"))
        assertTrue(directSection.contains("Omzet naik 22%"))

        val hugeBody = buildString {
            for (i in 1..100) {
                append("## Bagian $i\n")
                append("Analisis mendalam untuk segmen $i. ".repeat(40))
                append("\n\n")
            }
        }
        val hugeDoc = ChatDocumentProcessor.prepareDocument(
            storageFilename = "doc_2_cd__laporan_besar.md",
            rawText = hugeBody
        )
        val overviewSection = ChatDocumentProcessor.buildActiveTurnDocumentSection(listOf(hugeDoc))
        assertTrue(overviewSection.contains("[LAMPIRAN DOKUMEN PANJANG: laporan_besar.md"))
        assertTrue(overviewSection.contains("Daftar Bagian:"))
        assertTrue(overviewSection.contains("[bagian=1]"))
        assertTrue(overviewSection.contains("read_document"))
        assertTrue(overviewSection.length < hugeBody.length / 2)

        val compactSection = ChatDocumentProcessor.buildActiveTurnDocumentSection(
            docs = listOf(hugeDoc),
            maxDirectTotalChars = ChatDocumentProcessor.COMPACT_FALLBACK_MAX_CHARS
        )
        assertTrue(compactSection.contains("[LAMPIRAN DOKUMEN PANJANG: laporan_besar.md"))
    }

    @Test
    fun queryDocumentsSupportsChunksKeywordsAndNaturalEquals() {
        val mdBody = """
            # Pendahuluan
            Ringkasan eksekutif bisnis tahun 2026.

            # Metrik Keuangan
            Customer Acquisition Cost (CAC) turun menjadi Rp 45.000 sedangkan LTV naik ke Rp 420.000.

            # Rekomendasi
            Fokus pada retensi pelanggan kuartal depan.
        """.trimIndent()

        val doc = ChatDocumentProcessor.prepareDocument(
            storageFilename = "doc_3_ef__audit.md",
            rawText = mdBody,
            maxChunkChars = 120
        )

        val chunkRes = ChatDocumentProcessor.queryDocuments(listOf(doc), "file=audit.md;chunk=2")
        assertTrue(chunkRes.output.contains("Bagian 2"))
        assertNotNull(chunkRes.matches.firstOrNull())

        val keywordRes = ChatDocumentProcessor.queryDocuments(listOf(doc), "CAC LTV")
        assertTrue(keywordRes.output.contains("45.000"))
        assertEquals(listOf("audit.md"), keywordRes.matchedFiles)

        val naturalEqualsRes = ChatDocumentProcessor.queryDocuments(listOf(doc), "CAC = 45.000")
        assertFalse(naturalEqualsRes.output.contains("Daftar Bagian:"))
    }

    @Test
    fun formatExtractedPagesStripsRepeatedHeadersFootersAndPageNumbers() {
        val formatted = PdfTextExtractor.formatExtractedPages(
            listOf(
                1 to "Laporan Tahunan 2026\nParagraf pembuka halaman pertama.\nHalaman 1",
                2 to "Laporan Tahunan 2026\nPembahasan inti pada halaman kedua.\nHalaman 2",
                3 to "Laporan Tahunan 2026\nKesimpulan penting halaman ketiga.\nHalaman 3",
                4 to "Laporan Tahunan 2026\nLampiran data halaman keempat.\n- 4 -"
            )
        )

        assertFalse(formatted.contains("Laporan Tahunan 2026"))
        assertFalse(formatted.contains("\nHalaman 1"))
        assertFalse(formatted.contains("- 4 -"))
        assertTrue(formatted.contains("## Halaman 1"))
        assertTrue(formatted.contains("Paragraf pembuka halaman pertama."))
        assertTrue(formatted.contains("Kesimpulan penting halaman ketiga."))
    }
}
