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
}
