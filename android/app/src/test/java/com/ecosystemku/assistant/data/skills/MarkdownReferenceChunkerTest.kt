package com.ecosystemku.assistant.data.skills

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownReferenceChunkerTest {

    @Test
    fun chunkSplitsByHeadingsWithHierarchyBreadcrumbsAndFoldsStubs() {
        val md = """
            # Copywriting Playbook

            ## Hook Formula

            ### Curiosity Gap
            Mulai dengan kesenjangan rasa ingin tahu tanpa membocorkan hasil akhir terlalu cepat.

            ### Pain Agitation
            Sebutkan masalah harian yang paling sering membuat pembaca frustrasi.
        """.trimIndent()

        val chunks = MarkdownReferenceChunker.chunk(md, "playbook.md")
        assertEquals(2, chunks.size)
        assertEquals("Copywriting Playbook > Hook Formula > Curiosity Gap", chunks[0].sectionTitle)
        assertTrue(chunks[0].content.contains("kesenjangan rasa ingin tahu"))
        assertEquals("Copywriting Playbook > Hook Formula > Pain Agitation", chunks[1].sectionTitle)
        assertTrue(chunks[1].content.contains("masalah harian"))
    }

    @Test
    fun chunkSplitsOversizedSectionOnParagraphBoundariesAndKeepsFencedCodeIntact() {
        val p1 = "Paragraf pertama membahas struktur penawaran bernilai tinggi. ".repeat(10).trim()
        val code = "```kotlin\nval margin = (price - cost) / price\nprintln(margin)\n```"
        val p2 = "Paragraf penutup menjelaskan cara menguji dua variasi judul iklan. ".repeat(10).trim()

        val md = """
            ## Formula Margin

            $p1

            $code

            $p2
        """.trimIndent()

        val chunks = MarkdownReferenceChunker.chunk(md, "margin.md", maxChunkChars = 750)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.charCount <= 750 })
        assertTrue(chunks.all { it.sectionTitle == "Formula Margin" })
        // Fenced code block must appear complete inside a single chunk, never split mid-fence
        val codeChunk = chunks.first { it.content.contains("```kotlin") }
        assertTrue(codeChunk.content.contains("println(margin)\n```"))
    }

    @Test
    fun chunkIgnoresHeadingsInsideFencedCodeBlocks() {
        val md = """
            ## Contoh Template

            ```markdown
            # Bukan Heading Chunk
            ## Juga Bukan Heading
            ```

            Gunakan template di atas untuk catatan ringkas.
        """.trimIndent()

        val chunks = MarkdownReferenceChunker.chunk(md, "template.md")
        assertEquals(1, chunks.size)
        assertEquals("Contoh Template", chunks[0].sectionTitle)
        assertFalse(chunks.any { it.sectionTitle.contains("Bukan Heading") })
    }
}
