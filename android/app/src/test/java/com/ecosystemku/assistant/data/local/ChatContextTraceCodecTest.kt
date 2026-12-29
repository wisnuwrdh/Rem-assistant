package com.ecosystemku.assistant.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatContextTraceCodecTest {

    @Test
    fun encodeAndDecodeRoundTripDeduplicatesAndCapsItems() {
        val rawItems = (1..12).map { i ->
            ChatContextTraceItem(
                kind = if (i % 2 == 0) "KRONIK" else "skill",
                label = "Item $i",
                detail = "Detail $i"
            )
        } + listOf(
            ChatContextTraceItem(kind = "kronik", label = "item 2", detail = "Duplicate"),
            ChatContextTraceItem(kind = "", label = "Ignored"),
            ChatContextTraceItem(kind = "skill", label = "   ")
        )

        val encoded = ChatContextTraceCodec.encodeItems(rawItems)
        assertTrue(!encoded.isNullOrBlank())

        val decoded = ChatContextTraceCodec.decode(encoded)
        assertEquals(ChatContextTraceCodec.MAX_ITEMS, decoded?.items?.size)
        assertEquals("skill", decoded?.items?.first()?.kind)
        assertEquals("Item 1", decoded?.items?.first()?.label)
    }

    @Test
    fun decodeReturnsNullOnBlankOrInvalidJson() {
        assertNull(ChatContextTraceCodec.decode(null))
        assertNull(ChatContextTraceCodec.decode("   "))
        assertNull(ChatContextTraceCodec.decode("{invalid"))
        assertNull(ChatContextTraceCodec.encodeItems(emptyList()))
    }

    @Test
    fun summarizeHeaderAndModuleRoutingMatchTraceKinds() {
        val single = listOf(
            ChatContextTraceItem(kind = "kronik", label = "Malam yang berat", detail = "2026-12-05 · Lelah")
        )
        assertEquals("Dipakai · Kronik: Malam yang berat", ChatContextTraceCodec.summarizeHeader(single))

        val multi = single + listOf(
            ChatContextTraceItem(kind = "skill", label = "Kronik Reflection Therapist", detail = "kronik-reflection-therapist"),
            ChatContextTraceItem(kind = "ref", label = "cbt-reframing.md", detail = "Kronik Reflection Therapist")
        )
        assertEquals("Dipakai · Kronik: Malam yang berat +2", ChatContextTraceCodec.summarizeHeader(multi))

        assertEquals("kronik", ChatContextTraceCodec.moduleRoute("kronik"))
        assertNull(ChatContextTraceCodec.moduleRoute("konten"))
        assertEquals("KontenKu", ChatContextTraceCodec.kindLabel("konten"))
        assertEquals("cucimoney", ChatContextTraceCodec.moduleRoute("cuci"))
        assertEquals("kg", ChatContextTraceCodec.moduleRoute("kg"))
        assertNull(ChatContextTraceCodec.moduleRoute("skill"))
        assertNull(ChatContextTraceCodec.moduleRoute("url"))
        assertEquals("Referensi", ChatContextTraceCodec.kindLabel("ref"))
        assertEquals("Memori", ChatContextTraceCodec.kindLabel("memory"))
    }

    @Test
    fun actionReceiptsRoundTripWithoutItemsAndSupportUndoFlags() {
        val actions = listOf(
            ChatActionReceiptItem(
                kind = "CUCI",
                action = "ADD",
                label = "Kopi (-Rp 25.000)",
                detail = "SeaBank · Makan",
                targetId = "101"
            ),
            ChatActionReceiptItem(
                kind = "cuci",
                action = "add",
                label = "Kopi (-Rp 25.000)",
                detail = "Duplicate",
                targetId = "101"
            ),
            ChatActionReceiptItem(
                kind = "dailyos",
                action = "del_todo",
                label = "Hapus lama",
                targetId = "todo_1"
            )
        )

        val encoded = ChatContextTraceCodec.encode(ChatContextTraceData(items = emptyList(), actions = actions))
        assertTrue(!encoded.isNullOrBlank())

        val decoded = ChatContextTraceCodec.decode(encoded)
        assertEquals(0, decoded?.items?.size)
        assertEquals(2, decoded?.actions?.size)

        val first = decoded!!.actions[0]
        val second = decoded.actions[1]
        assertTrue(ChatContextTraceCodec.canUndo(first))
        assertTrue(!ChatContextTraceCodec.canUndo(second))
        val legacyKonten = ChatActionReceiptItem(kind = "konten", action = "add_draft", label = "Draf lama", targetId = "1")
        assertTrue(!ChatContextTraceCodec.canUndo(legacyKonten))

        val undoneJson = ChatContextTraceCodec.markActionUndone(encoded, first.id)
        val undoneDecoded = ChatContextTraceCodec.decode(undoneJson)
        assertTrue(undoneDecoded!!.actions[0].undone)
        assertTrue(!ChatContextTraceCodec.canUndo(undoneDecoded.actions[0]))
    }
}
