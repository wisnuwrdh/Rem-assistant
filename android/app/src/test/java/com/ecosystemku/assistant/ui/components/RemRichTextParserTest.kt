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
}
