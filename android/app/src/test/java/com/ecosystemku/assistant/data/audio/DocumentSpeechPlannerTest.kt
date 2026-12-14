package com.ecosystemku.assistant.data.audio

import com.ecosystemku.assistant.data.local.DocumentChunk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentSpeechPlannerTest {

    @Test
    fun splitsLongChunkIntoBoundedSpeakableSentencesAndDropsDecorativeLines() {
        val longClause = "Analisis strategi produk digital tahun ini menekankan kecepatan iterasi, " +
            "kualitas pengalaman pengguna yang konsisten, serta efisiensi biaya infrastruktur lokal " +
            "yang dapat berjalan sepenuhnya tanpa koneksi internet maupun server pihak ketiga."
        val chunk = DocumentChunk(
            index = 1,
            title = "Bab 1",
            content = """
                ## Bab 1 Pendahuluan
                ---
                Baca [panduan lengkap](https://example.com/guide) berikut.
                | Kolom A | Kolom B |
                $longClause Kalimat penutup singkat!
            """.trimIndent()
        )

        val sections = DocumentSpeechPlanner.plan(listOf(chunk))
        assertEquals(1, sections.size)
        val sentences = sections.first().sentences
        assertTrue(sentences.size >= 3)
        assertTrue(sentences.all { it.length <= DocumentSpeechPlanner.MAX_SENTENCE_CHARS })
        assertFalse(sentences.any { it.contains("https://example.com") })
        assertFalse(sentences.any { it.contains("---") })
        assertTrue(sentences.any { it.contains("panduan lengkap") })
        assertTrue(sentences.last().contains("Kalimat penutup singkat!"))
    }

    @Test
    fun estimateRemainingMsScalesWithSpeed() {
        val sections = listOf(
            PlannedSection(
                chunkIndex = 0,
                title = "Bagian 1",
                sentences = listOf("Kalimat pertama cukup panjang.", "Kalimat kedua juga lumayan."),
                totalChars = 56
            ),
            PlannedSection(
                chunkIndex = 1,
                title = "Bagian 2",
                sentences = listOf("Kalimat ketiga di bagian berikutnya."),
                totalChars = 36
            )
        )

        val at1x = DocumentSpeechPlanner.estimateRemainingMs(sections, 0, 0, speed = 1.0f)
        val at15x = DocumentSpeechPlanner.estimateRemainingMs(sections, 0, 0, speed = 1.5f)
        val afterPartial = DocumentSpeechPlanner.estimateRemainingMs(sections, 1, 0, speed = 1.0f)
        val pastEnd = DocumentSpeechPlanner.estimateRemainingMs(sections, 2, 0, speed = 1.0f)

        assertTrue(at1x > at15x)
        assertTrue(at1x > afterPartial)
        assertTrue(afterPartial > 0L)
        assertEquals(0L, pastEnd)
    }

    @Test
    fun unwrapsHardWrappedParagraphsAndPreservesListAndHeadingBoundaries() {
        val chunk = DocumentChunk(
            index = 1,
            title = "Halaman 2",
            content = """
                ## Ringkasan Arsitektur
                Sistem operasi Android modern
                menggunakan arsitektur berlapis
                yang memisahkan aplikasi dari kernel.

                - Komponen pertama menangani
                  audio fokus secara otomatis.
                - Komponen kedua mengelola sesi media.
            """.trimIndent()
        )

        val sentences = DocumentSpeechPlanner.splitChunkToSentences(chunk.content)
        assertEquals(
            listOf(
                "Ringkasan Arsitektur",
                "Sistem operasi Android modern menggunakan arsitektur berlapis yang memisahkan aplikasi dari kernel.",
                "Komponen pertama menangani audio fokus secara otomatis.",
                "Komponen kedua mengelola sesi media."
            ),
            sentences
        )
    }

    @Test
    fun doesNotSplitOnAbbreviationsOrLeadingListNumbersAndReplacesLongBareUrls() {
        val longUrl = "https://example.com/" + "segment/".repeat(40)
        val raw = """
            1. Menurut Dr. Budi pada Hal. 12 No. 5, biaya naik 1.5 kali (lihat $longUrl).
            Prof. Ani setuju e.g. pada tahap kedua.
        """.trimIndent()

        val sentences = DocumentSpeechPlanner.splitChunkToSentences(raw)
        assertEquals(2, sentences.size)
        assertTrue(sentences[0].contains("Dr. Budi"))
        assertTrue(sentences[0].contains("Hal. 12 No. 5"))
        assertTrue(sentences[0].contains("tautan"))
        assertFalse(sentences[0].contains("https://"))
        assertTrue(sentences[1].contains("Prof. Ani"))
        assertTrue(sentences[1].contains("e.g."))
    }

    @Test
    fun planAnnouncesMeaningfulSectionTitlesAndSkipsGenericPageLabels() {
        val mdChunk = DocumentChunk(
            index = 1,
            title = "Bab 1 > Latar Belakang",
            content = "Pembahasan dimulai dari kebutuhan pengguna."
        )
        val pdfChunk = DocumentChunk(
            index = 2,
            title = "Halaman 4",
            content = "Isi halaman keempat berlanjut di sini."
        )

        val planned = DocumentSpeechPlanner.plan(listOf(mdChunk, pdfChunk))
        assertEquals(2, planned.size)
        assertEquals("Latar Belakang", planned[0].sentences.first())
        assertEquals("Pembahasan dimulai dari kebutuhan pengguna.", planned[0].sentences[1])
        assertEquals(listOf("Isi halaman keempat berlanjut di sini."), planned[1].sentences)
    }
}
