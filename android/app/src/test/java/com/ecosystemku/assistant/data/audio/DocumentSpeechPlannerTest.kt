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
}
