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
        assertEquals("kontenku", ChatContextTraceCodec.moduleRoute("konten"))
        assertEquals("cucimoney", ChatContextTraceCodec.moduleRoute("cuci"))
        assertEquals("kg", ChatContextTraceCodec.moduleRoute("kg"))
        assertNull(ChatContextTraceCodec.moduleRoute("skill"))
        assertNull(ChatContextTraceCodec.moduleRoute("url"))
        assertEquals("Referensi", ChatContextTraceCodec.kindLabel("ref"))
    }
}
