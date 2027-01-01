package com.ecosystemku.assistant.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemRichTextParserTest {

    @Test
    fun parseSegmentsHandlesHeadingsBulletsInlineStylesAndIgnoresMathOrSnakeCase() {
        val input = """
            ### Evaluasi Mingguan
            - **Fokus:** selesaikan `IdeKu` dulu
            - Catatan *penting* dengan 2 * 3 * 4 dan fact_key_name
        """.trimIndent()

        val segments = RemRichTextParser.parseSegments(input)
        assertTrue(segments.any { it.heading && it.bold && it.text == "Evaluasi Mingguan" })
        assertTrue(segments.any { it.bold && !it.heading && it.text == "Fokus:" })
        assertTrue(segments.any { it.code && it.text == "IdeKu" })
        assertTrue(segments.any { it.italic && it.text == "penting" })

        val joined = segments.joinToString("") { it.text }
        assertTrue(joined.contains("• "))
        assertTrue(joined.contains("2 * 3 * 4"))
        assertTrue(joined.contains("fact_key_name"))
        assertFalse(joined.contains("###"))
    }

    @Test
    fun parseSegmentsLeavesUnclosedStreamingMarkersSafe() {
        val partial = "Sebentar, **masih streaming"
        val segments = RemRichTextParser.parseSegments(partial)
        assertEquals(partial, segments.joinToString("") { it.text })
        assertTrue(segments.none { it.bold })
    }

    @Test
    fun parseBlocksSeparatesProseAndCodeBlocksIncludingUnclosedStreamingFence() {
        val input = """
            Ini draf captionnya:
            ```draft
            Hook kuat baris 1
            Isi singkat baris 2
            ```
            Mau langsung simpan?
        """.trimIndent()
        val blocks = RemRichTextParser.parseBlocks(input)
        assertEquals(3, blocks.size)
        assertEquals(RemRichBlock.Prose("Ini draf captionnya:"), blocks[0])
        assertEquals(RemRichBlock.Code(language = "draft", code = "Hook kuat baris 1\nIsi singkat baris 2"), blocks[1])
        assertEquals(RemRichBlock.Prose("Mau langsung simpan?"), blocks[2])

        val streaming = "Contoh:\n```kotlin\nval x = 1"
        val streamingBlocks = RemRichTextParser.parseBlocks(streaming)
        assertEquals(2, streamingBlocks.size)
        assertEquals(RemRichBlock.Code(language = "kotlin", code = "val x = 1"), streamingBlocks[1])
    }

    @Test
    fun parseSegmentsExtractsSafeMarkdownAndBareHttpLinks() {
        val input = "Cek [Dokumentasi](https://example.com/docs) atau https://openai.com/api."
        val segments = RemRichTextParser.parseSegments(input)
        val links = segments.filter { it.linkUrl != null }
        assertEquals(2, links.size)
        assertEquals("Dokumentasi", links[0].text)
        assertEquals("https://example.com/docs", links[0].linkUrl)
        assertEquals("https://openai.com/api", links[1].text)
        assertEquals("https://openai.com/api", links[1].linkUrl)
        assertTrue(segments.any { it.linkUrl == null && it.text.endsWith(".") })
    }

    @Test
    fun shouldGlueCodeToNextGluesOnlyTrailingPunctuation() {
        assertTrue(shouldGlueCodeToNext(", ada tiga lapis"))
        assertTrue(shouldGlueCodeToNext("."))
        assertTrue(shouldGlueCodeToNext(")"))
        assertFalse(shouldGlueCodeToNext(" dan berikutnya"))
        assertFalse(shouldGlueCodeToNext(""))
        assertFalse(shouldGlueCodeToNext(null))
    }

    @Test
    fun parseBlocksExtractsMarkdownTableWithAlignmentsAndEscapedPipe() {
        val input = """
            Perbandingan singkat:
            | Komponen | Full elektrik | Hybrid |
            | :--- | :---: | ---: |
            | Penggerak | Rp800 rb | Rp400 rb |
            | Catatan \| lain | **Cepat** | `Ringan` |
            Semoga membantu.
        """.trimIndent()

        val blocks = RemRichTextParser.parseBlocks(input)
        assertEquals(3, blocks.size)
        assertEquals(RemRichBlock.Prose("Perbandingan singkat:"), blocks[0])
        val table = blocks[1] as RemRichBlock.Table
        assertEquals(listOf("Komponen", "Full elektrik", "Hybrid"), table.headers)
        assertEquals(listOf(RemTableAlign.START, RemTableAlign.CENTER, RemTableAlign.END), table.alignments)
        assertEquals(2, table.rows.size)
        assertEquals("Catatan | lain", table.rows[1][0])
        assertEquals(RemRichBlock.Prose("Semoga membantu."), blocks[2])
        assertFalse(RemMarkdownTableHelper.shouldScrollHorizontally(table.headers, table.rows))
    }

    @Test
    fun parseBlocksIgnoresIncompleteTableAndScrollsWideTables() {
        val notTable = "A | B | C\nBukan garis pemisah"
        val blocks = RemRichTextParser.parseBlocks(notTable)
        assertEquals(1, blocks.size)
        assertTrue(blocks.first() is RemRichBlock.Prose)

        assertTrue(
            RemMarkdownTableHelper.shouldScrollHorizontally(
                headers = listOf("A", "B", "C", "D"),
                rows = listOf(listOf("1", "2", "3", "4"))
            )
        )
        assertTrue(
            RemMarkdownTableHelper.shouldScrollHorizontally(
                headers = listOf("Nama", "URL"),
                rows = listOf(listOf("Link", "https://example.com/panjang"))
            )
        )
    }
}
