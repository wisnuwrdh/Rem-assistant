package com.ecosystemku.assistant.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolCallMapperTest {

    @Test
    fun mapToolCallsParsesSearchAndCuciAndDailyOsCalls() {
        val calls = listOf(
            LlmToolCallDto(
                id = "call_1",
                function = LlmToolCallFunctionDto(
                    name = "search_archive",
                    arguments = """{"scope":"cuci","query":"book=Personal;month=2026-10;dir=out"}"""
                )
            ),
            LlmToolCallDto(
                id = "call_2",
                function = LlmToolCallFunctionDto(
                    name = "manage_cucimoney",
                    arguments = """{"action":"add","direction":"out","amount":25000,"title":"Kopi Susu","category":"Makan","account":"BCA"}"""
                )
            ),
            LlmToolCallDto(
                id = "call_3",
                function = LlmToolCallFunctionDto(
                    name = "manage_dailyos",
                    arguments = """{"action":"check","target":"Minum Air","item":"Gelaspagi"}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertEquals(1, mapped.searchActions.size)
        assertEquals("cuci", mapped.searchActions.first().scope)
        assertEquals("book=Personal;month=2026-10;dir=out", mapped.searchActions.first().query)

        assertEquals(1, mapped.cuciActions.size)
        val trx = mapped.cuciActions.first() as SseTagParser.CuciChatAction.AddTransaction
        assertEquals(25000L, trx.amount)
        assertEquals("Kopi Susu", trx.title)
        assertEquals("out", trx.direction)

        assertEquals(1, mapped.dailyOsActions.size)
        val chk = mapped.dailyOsActions.first() as SseTagParser.DailyOsChatAction.CheckItem
        assertEquals("Minum Air", chk.query)
        assertEquals("Gelaspagi", chk.item)
    }

    @Test
    fun mapToolCallsHandlesMemoryKgIdekuAndMalformedJsonGracefully() {
        val calls = listOf(
            LlmToolCallDto(
                id = "bad",
                function = LlmToolCallFunctionDto(name = "manage_cucimoney", arguments = "{broken json")
            ),
            LlmToolCallDto(
                id = "mem",
                function = LlmToolCallFunctionDto(
                    name = "manage_memory_kg",
                    arguments = """{"action":"memory_set","category":"preferensi","fact_key":"Minuman Favorit","fact_value":"Kopi hitam"}"""
                )
            ),
            LlmToolCallDto(
                id = "ide",
                function = LlmToolCallFunctionDto(
                    name = "manage_ideku",
                    arguments = """{"action":"add","type":"Wishlist","title":"Headphone","price":"1500000","priority":"Penting"}"""
                )
            )
        )

        val mapped = ToolCallMapper.mapToolCalls(calls)
        assertTrue(mapped.cuciActions.isEmpty())
        assertEquals(1, mapped.memoryActions.size)
        val mem = mapped.memoryActions.first() as SseTagParser.MemoryChatAction.SetMemory
        assertEquals("minuman_favorit", mem.factKey)
        assertEquals("Kopi hitam", mem.factValue)

        assertEquals(1, mapped.idekuActions.size)
        val wish = mapped.idekuActions.first() as SseTagParser.IdekuChatAction.AddItem
        assertEquals("Wishlist", wish.type)
        assertEquals(1500000L, wish.price)
        assertEquals("Penting", wish.priority)
    }

    @Test
    fun mergeIntoParsedFinalPreservesUiExpressionAndChoicesAlongsideNativeTools() {
        val base = SseTagParser.parseFinal("Siap Tuan, sudah Rem catat! [CHOICES:single|Lihat Ringkasan|Tutup] [EXPR:happy]")
        val mapped = ToolCallMapper.mapToolCalls(
            listOf(
                LlmToolCallDto(
                    id = "call_link",
                    function = LlmToolCallFunctionDto(
                        name = "manage_linkku",
                        arguments = """{"url":"kotlinlang.org","title":"Kotlin Docs","tags":"dev,android"}"""
                    )
                )
            )
        )

        val merged = ToolCallMapper.mergeIntoParsedFinal(base, mapped)
        assertEquals("happy", merged.expression)
        assertEquals(listOf("Lihat Ringkasan", "Tutup"), merged.choices?.options)
        assertEquals(1, merged.linkkuActions.size)
        val link = merged.linkkuActions.first() as SseTagParser.LinkkuChatAction.AddLink
        assertEquals("https://kotlinlang.org", link.url)
        assertEquals(listOf("dev", "android"), link.tags)
    }
}
