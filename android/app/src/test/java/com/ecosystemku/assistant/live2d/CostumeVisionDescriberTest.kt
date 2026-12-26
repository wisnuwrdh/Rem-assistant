package com.ecosystemku.assistant.live2d

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CostumeVisionDescriberTest {

    @Test
    fun isValidSnapshotDataUrlChecksPrefixBase64AndLength() {
        assertFalse(CostumeVisionDescriber.isValidSnapshotDataUrl(null))
        assertFalse(CostumeVisionDescriber.isValidSnapshotDataUrl(""))
        assertFalse(CostumeVisionDescriber.isValidSnapshotDataUrl("https://example.com/a.jpg"))
        assertFalse(CostumeVisionDescriber.isValidSnapshotDataUrl("data:image/jpeg;base64,short"))

        val valid = "data:image/jpeg;base64," + "A".repeat(120)
        assertTrue(CostumeVisionDescriber.isValidSnapshotDataUrl(valid))
    }

    @Test
    fun cleanDescriptionOutputStripsThinkBlocksQuotesAndWhitespace() {
        val raw = """
            <think>checking dress color and ribbons</think>
            "Gaun putih panjang
            dengan renda biru   muda dan pita kecil di dada."
        """.trimIndent()
        assertEquals(
            "Gaun putih panjang dengan renda biru muda dan pita kecil di dada.",
            CostumeVisionDescriber.cleanDescriptionOutput(raw)
        )
        assertEquals("", CostumeVisionDescriber.cleanDescriptionOutput("<think>only thought</think>"))
        assertEquals("", CostumeVisionDescriber.cleanDescriptionOutput("<think>truncated reasoning without closing tag"))
        assertEquals(
            "Gaun biru tua.",
            CostumeVisionDescriber.cleanDescriptionOutput("Gaun biru tua. <think>partial")
        )
    }

    @Test
    fun extractEmptyCompletionHintExplainsLengthFilterAndRefusal() {
        val lengthWithReasoning = """{"choices":[{"finish_reason":"length","message":{"content":"","reasoning_content":"analyzing lace dress"}}]}"""
        assertTrue(
            com.ecosystemku.assistant.data.network.DirectLlmClient
                .extractEmptyCompletionHint(lengthWithReasoning)
                .contains("reasoning")
        )

        val contentFilter = """{"choices":[{"finish_reason":"content_filter","message":{"content":""}}]}"""
        assertTrue(
            com.ecosystemku.assistant.data.network.DirectLlmClient
                .extractEmptyCompletionHint(contentFilter)
                .contains("keamanan")
        )

        val refusal = """{"choices":[{"finish_reason":"stop","message":{"content":"","refusal":"Cannot describe image"}}]}"""
        assertTrue(
            com.ecosystemku.assistant.data.network.DirectLlmClient
                .extractEmptyCompletionHint(refusal)
                .contains("Cannot describe image")
        )

        val unexpectedReason = """{"choices":[{"finish_reason":"recitation","message":{"content":""}}]}"""
        assertEquals(
            "Respons AI kosong (recitation)",
            com.ecosystemku.assistant.data.network.DirectLlmClient
                .extractEmptyCompletionHint(unexpectedReason)
        )
    }
}
